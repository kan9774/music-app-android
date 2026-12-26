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

data class PlaybackUiState(
    val connected: Boolean = false,
    val currentTrackId: String? = null,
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
    val hasPrevious: Boolean = false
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
        pendingAction = null
        controller?.removeListener(listener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        scope.cancel()
    }

    private fun mediaItem(config: ConnectionConfig, track: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.displayTitle)
            .setArtist(track.displayArtist)
            .setAlbumTitle(track.album)
            .apply {
                if (track.hasCover != false) {
                    setArtworkUri(Uri.parse(ApiUrls.trackCoverUrl(config, track.id, 300)))
                }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(ApiUrls.trackAudioUrl(config, track.id))
            .setMediaMetadata(metadata)
            .build()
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
        hasMore: Boolean
    ) {
        val plan = QueueLogic.planFromLoaded(loadedTracks, selectedTrackId) ?: return
        val generation = ++queueGeneration

        val action = {
            val ctrl = controller
            if (ctrl != null) {
                lastError = null
                val items = plan.tracks.map { mediaItem(config, it) }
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
        random: Random = Random.Default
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
                ctrl.shuffleModeEnabled = shuffleActive
                ctrl.setMediaItems(
                    plan.tracks.map { mediaItem(config, it) },
                    plan.startIndex,
                    0L
                )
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
                ctrl.addMediaItems(toAppend.map { mediaItem(config, it) })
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
        controller?.run {
            stop()
            clearMediaItems()
        }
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
        state = PlaybackUiState(
            connected = true,
            currentTrackId = if (hasCurrent) ctrl.currentMediaItem?.mediaId else null,
            title = metadata?.title?.toString()?.trim().orEmpty().ifEmpty { "Sin título" },
            artist = metadata?.artist?.toString()?.trim().orEmpty().ifEmpty { "Artista desconocido" },
            queueSize = count,
            currentIndex = if (hasCurrent) ctrl.currentMediaItemIndex else -1,
            isPlaying = ctrl.isPlaying,
            isBuffering = ctrl.playbackState == Player.STATE_BUFFERING,
            playbackState = ctrl.playbackState,
            shuffleEnabled = ctrl.shuffleModeEnabled,
            repeatMode = repeat,
            errorMessage = lastError,
            hasNext = ctrl.hasNextMediaItem() || (repeat == RepeatMode.ALL && count > 0),
            hasPrevious = ctrl.hasPreviousMediaItem() || (repeat == RepeatMode.ALL && count > 0)
        )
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
