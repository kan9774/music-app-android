package com.kan9774.musicapp.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.data.ConnectionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.random.Random

data class QueueEntryUi(
    val trackId: String,
    val title: String,
    val artist: String,
    val isManual: Boolean,
    val isCurrent: Boolean
)

data class PlaybackUiState(
    val connected: Boolean = false,
    val currentTrackId: String? = null,
    val currentTrack: Track? = null,
    val title: String = "",
    val artist: String = "",
    val queueSize: Int = 0,
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val errorMessage: String? = null,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val queueEntries: List<QueueEntryUi> = emptyList(),
    /** Origen de la cola actual (playlist, álbum, género o biblioteca). */
    val sourceKey: String? = null
)

/**
 * Puente entre la UI y el MediaSessionService mediante MediaController.
 * Mantiene el estado observable y ejecuta las acciones del reproductor.
 */
class PlaybackSession(private val appContext: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingAction: (() -> Unit)? = null
    private var queueGeneration = 0
    private var lastError: String? = null
    private var activeSourceKey: String? = null

    var state by mutableStateOf(PlaybackUiState())
        private set

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                if (lastError != null && playbackState == Player.STATE_READY) lastError = null
            }
            refresh()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            lastError = null
            refresh()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) = refresh()
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()
        override fun onRepeatModeChanged(repeatMode: Int) = refresh()
        override fun onTimelineChanged(timeline: Timeline, reason: Int) = refresh()
        override fun onPlayerError(error: PlaybackException) {
            lastError = playbackErrorMessage(error)
            refresh()
        }
    }

    fun connect() {
        if (controllerFuture != null || controller != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val ctrl = future.get()
                controller = ctrl
                ctrl.addListener(listener)
                refresh()
                val pending = pendingAction
                pendingAction = null
                pending?.invoke()
            } catch (_: Exception) {
                controllerFuture = null
                refresh()
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun release() {
        persistQueue()
        pendingAction = null
        controller?.removeListener(listener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        scope.cancel()
    }

    private fun persistQueue() {
        val ctrl = controller ?: return
        val config = ConnectionStore.load(appContext) ?: return
        QueuePersistenceStore.saveFromPlayer(appContext, ctrl, config.queueConfigKey())
    }

    /** Manuales pendientes que hay que conservar al cambiar de álbum/lista/biblioteca. */
    private fun pendingManualItems(ctrl: MediaController): List<MediaItem> {
        if (ctrl.mediaItemCount <= 0) return emptyList()
        val all = (0 until ctrl.mediaItemCount).map { ctrl.getMediaItemAt(it) }
        val current = ctrl.currentMediaItemIndex
        val upcoming = if (current in all.indices) all.drop(current + 1) else all
        return upcoming.filter { mediaItemIsManual(it) }
    }

    /**
     * Empieza a reproducir el tema elegido con toda la biblioteca como cola:
     * primero lo ya cargado (para arrancar sin demora) y luego se agregan las
     * páginas restantes que todavía no estaban en la lista.
     */
    fun playFromLibrary(
        config: ConnectionConfig,
        loadedTracks: List<Track>,
        selectedTrackId: String,
        nextOffset: Int,
        hasMore: Boolean,
        sourceKey: String? = null
    ) {
        val plan = QueueLogic.planFromLoaded(loadedTracks, selectedTrackId) ?: return
        val generation = ++queueGeneration

        val action = {
            val ctrl = controller
            if (ctrl != null) {
                lastError = null
                activeSourceKey = sourceKey
                val pendingManual = pendingManualItems(ctrl)
                val base = plan.tracks.map { playbackMediaItem(config, it, isManual = false) }
                val items = if (pendingManual.isEmpty()) {
                    base
                } else {
                    base.toMutableList().apply {
                        addAll((plan.startIndex + 1).coerceAtMost(size), pendingManual)
                    }
                }
                ctrl.setMediaItems(items, plan.startIndex, 0L)
                ctrl.setPlayWhenReady(true)
                ctrl.prepare()
                refresh()
                if (hasMore) loadRemainingPages(config, nextOffset, generation)
            }
        }

        if (controller == null) {
            pendingAction = action
            connect()
        } else {
            action()
        }
    }

    /**
     * Reproduce un grupo (lista, álbum o género) reemplazando la cola por completo:
     * la cola resultante contiene solo los temas del grupo. Con [shuffleAll] elige
     * un inicio al azar; si el modo aleatorio ya estaba activo, empieza por el tema
     * elegido y mezcla el resto, como en iOS.
     */
    fun playCollection(
        config: ConnectionConfig,
        tracks: List<Track>,
        selectedTrackId: String?,
        shuffleAll: Boolean = false,
        random: Random = Random.Default,
        sourceKey: String? = null
    ) {
        if (tracks.isEmpty()) return
        val shuffleActive = shuffleAll || (controller?.shuffleModeEnabled ?: state.shuffleEnabled)
        val plan = when {
            shuffleAll -> QueueLogic.planShuffledGroup(tracks, random)
            shuffleActive && selectedTrackId != null ->
                QueueLogic.planShuffledGroupFrom(tracks, selectedTrackId, random)
            shuffleActive -> QueueLogic.planShuffledGroup(tracks, random)
            selectedTrackId != null -> QueueLogic.planForGroup(tracks, selectedTrackId)
            else -> QueueLogic.planForGroup(tracks, tracks.first().id)
        } ?: return
        val generation = ++queueGeneration
        pendingAction = null

        val action = {
            val ctrl = controller
            if (ctrl != null && generation == queueGeneration) {
                lastError = null
                activeSourceKey = sourceKey
                val pendingManual = pendingManualItems(ctrl)
                val base = plan.tracks.map { playbackMediaItem(config, it, isManual = false) }
                val items = if (pendingManual.isEmpty()) {
                    base
                } else {
                    base.toMutableList().apply {
                        addAll((plan.startIndex + 1).coerceAtMost(size), pendingManual)
                    }
                }
                ctrl.shuffleModeEnabled = shuffleActive
                ctrl.setMediaItems(items, plan.startIndex, 0L)
                ctrl.setPlayWhenReady(true)
                ctrl.prepare()
                refresh()
            }
        }

        if (controller == null) {
            pendingAction = action
            connect()
        } else {
            action()
        }
    }

    /**
     * Agrega un tema a mano. Suena antes que el resto del álbum o playlist:
     * se inserta después del actual y de los manuales ya pendientes.
     */
    fun addToQueue(config: ConnectionConfig, track: Track) {
        val action = {
            val ctrl = controller
            if (ctrl == null) {
                connect()
            } else {
                lastError = null
                val item = playbackMediaItem(config, track, isManual = true)
                val hasCurrent = ctrl.currentMediaItem != null && ctrl.mediaItemCount > 0
                if (!hasCurrent) {
                    activeSourceKey = null
                    ctrl.setMediaItems(listOf(item), 0, 0L)
                    ctrl.setPlayWhenReady(true)
                    ctrl.prepare()
                } else {
                    var insertion = ctrl.currentMediaItemIndex + 1
                    while (insertion < ctrl.mediaItemCount && mediaItemIsManual(ctrl.getMediaItemAt(insertion))) {
                        insertion++
                    }
                    ctrl.addMediaItem(insertion.coerceAtMost(ctrl.mediaItemCount), item)
                }
                persistQueue()
                refresh()
            }
        }
        if (controller == null) {
            pendingAction = action
            connect()
        } else {
            action()
        }
    }

    /** Quita un tema de la cola solo si está a continuación del actual. */
    fun removeQueueIndex(index: Int) {
        val ctrl = controller ?: return
        if (index <= ctrl.currentMediaItemIndex || index !in 0 until ctrl.mediaItemCount) return
        ctrl.removeMediaItem(index)
        persistQueue()
        refresh()
    }

    /** Reordena un tema pendiente una posición arriba (-1) o abajo (+1). */
    fun moveQueueIndex(index: Int, direction: Int) {
        val ctrl = controller ?: return
        val count = ctrl.mediaItemCount
        if (count <= 1) return
        val items = (0 until count).map {
            val item = ctrl.getMediaItemAt(it)
            QueueItem(
                track = Track(
                    id = item.mediaId.orEmpty(),
                    title = item.mediaMetadata.title?.toString().orEmpty(),
                    artist = item.mediaMetadata.artist?.toString()
                ),
                isManual = mediaItemIsManual(item)
            )
        }
        val current = ctrl.currentMediaItemIndex
        val target = QueueLogic.swapTarget(items, current, index, direction) ?: return
        val move = QueueLogic.moveUpcoming(items, current, index, target)
        if (!move.changed) return
        ctrl.moveMediaItem(move.from, move.to)
        persistQueue()
        refresh()
    }

    /**
     * Actualiza la cola cuando cambia el contenido de la lista que está sonando
     * (reordenar, quitar o deshacer). Conserva el tema actual, su posición y los
     * temas agregados a mano a continuación.
     */
    fun syncCollectionQueue(
        config: ConnectionConfig,
        sourceKey: String,
        tracks: List<Track>
    ) {
        if (activeSourceKey != sourceKey) return
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0 || tracks.isEmpty()) return
        val currentId = ctrl.currentMediaItem?.mediaId ?: return
        val currentIndex = tracks.indexOfFirst { it.id == currentId }
        if (currentIndex < 0) return
        val currentPosition = ctrl.currentPosition.coerceAtLeast(0L)
        val wasPlaying = ctrl.playWhenReady
        val pendingManual = pendingManualItems(ctrl)
        val base = tracks.map { playbackMediaItem(config, it, isManual = false) }
        val items = if (pendingManual.isEmpty()) {
            base
        } else {
            base.toMutableList().apply {
                addAll((currentIndex + 1).coerceAtMost(size), pendingManual)
            }
        }
        ctrl.setMediaItems(items, currentIndex, currentPosition)
        ctrl.setPlayWhenReady(wasPlaying)
        refresh()
    }

    /** Reproduce un tema de la cola desde su índice actual. */
    fun playQueueIndex(index: Int) {
        val ctrl = controller ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        lastError = null
        ctrl.seekTo(index, 0L)
        ctrl.setPlayWhenReady(true)
        refresh()
    }

    private fun loadRemainingPages(config: ConnectionConfig, startOffset: Int, generation: Int) {
        scope.launch {
            val rest = ArrayList<Track>()
            try {
                val client = LocalApiClient(config)
                var offset = startOffset
                var more = true
                while (more && generation == queueGeneration) {
                    val page = withContext(Dispatchers.IO) {
                        client.fetchTracks(limit = 200, offset = offset)
                    }
                    rest.addAll(page.items)
                    offset = page.nextOffset ?: (page.offset + page.items.size)
                    more = page.hasMore && page.items.isNotEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiFailure) {
                return@launch
            } catch (_: Exception) {
                return@launch
            }
            if (rest.isEmpty() || generation != queueGeneration) return@launch
            val ctrl = controller ?: return@launch
            val existingIds = (0 until ctrl.mediaItemCount).mapNotNull { ctrl.getMediaItemAt(it).mediaId }
            val toAppend = QueueLogic.appendIds(existingIds, rest)
            if (toAppend.isNotEmpty()) {
                ctrl.addMediaItems(toAppend.map { playbackMediaItem(config, it, isManual = false) })
                refresh()
            }
        }
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (lastError != null) {
            retry()
            return
        }
        when {
            ctrl.playbackState == Player.STATE_ENDED -> {
                ctrl.seekTo(0, 0L)
                ctrl.play()
            }
            ctrl.isPlaying -> ctrl.pause()
            else -> ctrl.play()
        }
        refresh()
    }

    fun play() {
        val ctrl = controller ?: return
        if (lastError != null) {
            retry()
            return
        }
        if (ctrl.playbackState == Player.STATE_ENDED) ctrl.seekTo(0, 0L)
        ctrl.play()
        refresh()
    }

    fun pause() {
        controller?.pause()
        refresh()
    }

    fun retry() {
        val ctrl = controller ?: return
        lastError = null
        ctrl.prepare()
        ctrl.play()
        refresh()
    }

    fun next() {
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) return
        when {
            ctrl.hasNextMediaItem() -> ctrl.seekToNextMediaItem()
            ctrl.repeatMode == Player.REPEAT_MODE_ALL -> ctrl.seekTo(0, 0L)
            else -> return
        }
        refresh()
    }

    fun previous() {
        val ctrl = controller ?: return
        if (ctrl.mediaItemCount == 0) return
        when {
            ctrl.hasPreviousMediaItem() -> ctrl.seekToPreviousMediaItem()
            ctrl.repeatMode == Player.REPEAT_MODE_ALL -> ctrl.seekTo(ctrl.mediaItemCount - 1, 0L)
            else -> ctrl.seekTo(0, 0L)
        }
        refresh()
    }

    fun toggleShuffle() {
        val ctrl = controller ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
        refresh()
    }

    fun cycleRepeat() {
        val ctrl = controller ?: return
        val nextMode = currentRepeatMode(ctrl).next()
        ctrl.repeatMode = when (nextMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        refresh()
    }

    fun seekToMs(positionMs: Long) {
        val ctrl = controller ?: return
        val duration = ctrl.duration
        val clamped = if (duration == C.TIME_UNSET || duration <= 0) {
            positionMs.coerceAtLeast(0)
        } else {
            positionMs.coerceIn(0, duration)
        }
        ctrl.seekTo(clamped)
        refresh()
    }

    fun positionMs(): Long = controller?.currentPosition?.coerceAtLeast(0) ?: 0L

    fun durationMs(): Long {
        val duration = controller?.duration ?: C.TIME_UNSET
        return if (duration == C.TIME_UNSET || duration < 0) 0L else duration
    }

    /** Al cambiar de conexión se corta lo que estuviera sonando de la anterior. */
    fun clearPlayback() {
        queueGeneration++
        pendingAction = null
        lastError = null
        activeSourceKey = null
        controller?.run {
            stop()
            clearMediaItems()
        }
        QueuePersistenceStore.clear(appContext)
        refresh()
    }

    private fun currentRepeatMode(ctrl: MediaController): RepeatMode =
        when (ctrl.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }

    private fun refresh() {
        val ctrl = controller
        if (ctrl == null) {
            state = PlaybackUiState(connected = false)
            return
        }
        val hasCurrent = ctrl.currentMediaItem != null
        val metadata = if (hasCurrent) ctrl.mediaMetadata else null
        val repeat = currentRepeatMode(ctrl)
        val count = ctrl.mediaItemCount
        val currentIndex = if (hasCurrent) ctrl.currentMediaItemIndex else -1
        val currentId = if (hasCurrent) ctrl.currentMediaItem?.mediaId else null
        val title = metadata?.title?.toString()?.trim().orEmpty().ifEmpty { "Sin título" }
        val artist = metadata?.artist?.toString()?.trim().orEmpty().ifEmpty { "Artista desconocido" }
        val queueEntries = ArrayList<QueueEntryUi>(count)
        for (i in 0 until count) {
            val item = ctrl.getMediaItemAt(i)
            val itemMeta = item.mediaMetadata
            queueEntries.add(
                QueueEntryUi(
                    trackId = item.mediaId.orEmpty(),
                    title = itemMeta.title?.toString()?.trim().orEmpty().ifEmpty { "Sin título" },
                    artist = itemMeta.artist?.toString()?.trim().orEmpty().ifEmpty { "Artista desconocido" },
                    isManual = mediaItemIsManual(item),
                    isCurrent = i == currentIndex
                )
            )
        }
        val currentTrack = if (hasCurrent && currentId != null) {
            Track(
                id = currentId,
                title = title,
                artist = artist,
                album = metadata?.albumTitle?.toString()?.trim()?.ifEmpty { null },
                durationSeconds = metadata?.durationMs?.takeIf { it > 0 }?.let { it / 1000.0 },
                hasCover = if (metadata?.artworkUri != null) true else null
            )
        } else {
            null
        }
        state = PlaybackUiState(
            connected = true,
            currentTrackId = currentId,
            currentTrack = currentTrack,
            title = title,
            artist = artist,
            queueSize = count,
            currentIndex = currentIndex,
            isPlaying = ctrl.isPlaying,
            isBuffering = ctrl.playbackState == Player.STATE_BUFFERING,
            playbackState = ctrl.playbackState,
            shuffleEnabled = ctrl.shuffleModeEnabled,
            repeatMode = repeat,
            errorMessage = lastError,
            hasNext = ctrl.hasNextMediaItem() || (repeat == RepeatMode.ALL && count > 0),
            hasPrevious = ctrl.hasPreviousMediaItem() || (repeat == RepeatMode.ALL && count > 0),
            queueEntries = queueEntries,
            sourceKey = activeSourceKey
        )
        persistQueue()
    }
}

fun playbackErrorMessage(error: PlaybackException): String {
    var cause: Throwable? = error
    while (cause != null) {
        when (cause) {
            is HttpDataSource.InvalidResponseCodeException -> {
                return when (cause.responseCode) {
                    401 -> "No se pudo reproducir: token inválido (HTTP 401). Cambiá la conexión con un token válido."
                    403 -> "No se pudo reproducir: el servidor rechazó el acceso (HTTP 403)."
                    404 -> "No se pudo reproducir: el audio no está disponible en la PC (HTTP 404)."
                    else -> "No se pudo reproducir el tema (HTTP ${cause.responseCode})."
                }
            }
            is UnknownHostException, is ConnectException, is SocketTimeoutException -> {
                return "Se perdió la conexión con la PC. Verificá que esté encendida y que el servidor siga activo."
            }
        }
        cause = cause.cause
    }
    if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
    ) {
        return "Se perdió la conexión con la PC. Verificá que esté encendida y que el servidor siga activo."
    }
    val detail = error.cause?.message?.takeIf { it.isNotBlank() } ?: error.errorCodeName
    return "No se pudo reproducir el tema: $detail"
}
