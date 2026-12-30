package com.kan9774.musicapp.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SimpleBitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.kan9774.musicapp.MainActivity
import com.kan9774.musicapp.isTelevisionDevice
import com.kan9774.musicapp.overlay.PillLogic
import com.kan9774.musicapp.overlay.PillOverlay
import com.kan9774.musicapp.overlay.PillPermission
import com.kan9774.musicapp.data.ConnectionStore
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Fábrica de conexiones HTTP para el audio. El token se envía siempre en la
 * cabecera Authorization: Bearer (nunca en la URL) y se lee al momento de abrir
 * cada conexión, así un cambio de token no requiere reiniciar el servicio.
 */
class AuthDataSourceFactory(private val context: Context) : DataSource.Factory {
    override fun createDataSource(): DataSource {
        val token = runCatching { ConnectionStore.load(context)?.token }.getOrNull()
        val factory = DefaultHttpDataSource.Factory()
            .setUserAgent("Music-App-Android")
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
        if (!token.isNullOrBlank()) {
            factory.setDefaultRequestProperties(mapOf("Authorization" to "Bearer $token"))
        }
        return factory.createDataSource()
    }
}

/**
 * Carga portadas para la notificación con el mismo Authorization: Bearer que
 * el audio, porque /api/v1/tracks/{id}/cover no acepta el token en la URL.
 */
@UnstableApi
class AuthBitmapLoader(private val context: Context) : BitmapLoader {
    private val delegate = SimpleBitmapLoader()
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "music-app-cover").apply { isDaemon = true }
    }

    override fun supportsMimeType(mimeType: String): Boolean = delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val token = runCatching { ConnectionStore.load(context)?.token }.getOrNull()
                connection = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 12_000
                    instanceFollowRedirects = false
                    if (!token.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer $token")
                    }
                    setRequestProperty("Accept", "image/*")
                }
                val code = connection.responseCode
                if (code != 200) throw IOException("HTTP $code")
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) {
                    future.set(bitmap)
                } else {
                    future.setException(IOException("No se pudo decodificar la portada"))
                }
            } catch (t: Throwable) {
                future.setException(t)
            } finally {
                connection?.disconnect()
            }
        }
        return future
    }

    fun close() {
        executor.shutdownNow()
    }
}

/**
 * Servicio de reproducción en segundo plano con Media3. La cola y el reproductor
 * viven acá, separados de las pantallas; la UI se conecta con un MediaController.
 */
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var bitmapLoader: AuthBitmapLoader? = null
    private var player: Player? = null
    private var pillOverlay: PillOverlay? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refreshPill()

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                hidePillIfShowing()
            } else {
                refreshPill()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshPill()

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) = refreshPill()

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refreshPill()

        override fun onRepeatModeChanged(repeatMode: Int) = refreshPill()

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (player?.mediaItemCount == 0) {
                hidePillIfShowing()
            } else {
                refreshPill()
            }
        }

        override fun onPlayerError(error: PlaybackException) = refreshPill()
    }

    override fun onCreate() {
        super.onCreate()
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(AuthDataSourceFactory(applicationContext)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setWakeMode(C.WAKE_MODE_NETWORK)
            }
        player = exoPlayer
        exoPlayer.addListener(playerListener)

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val loader = AuthBitmapLoader(applicationContext)
        bitmapLoader = loader
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(contentIntent)
            .setBitmapLoader(loader)
            .build()

        val config = ConnectionStore.load(applicationContext)
        if (config != null) {
            QueuePersistenceStore.restoreIntoPlayer(applicationContext, exoPlayer, config)
        }

        instance = this
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        val config = ConnectionStore.load(applicationContext)
        if (currentPlayer != null && config != null) {
            runCatching {
                QueuePersistenceStore.saveFromPlayer(applicationContext, currentPlayer, config.queueConfigKey())
            }
        }
        val playing = currentPlayer != null &&
            currentPlayer.playWhenReady &&
            currentPlayer.playbackState != Player.STATE_IDLE &&
            currentPlayer.playbackState != Player.STATE_ENDED
        if (QueueLogic.shouldStopWhenTaskRemoved(playing)) {
            // En pausa y con la app cerrada: se detiene el servicio y la notificación.
            runCatching { currentPlayer?.pause() }
            runCatching { currentPlayer?.clearMediaItems() }
            hidePillIfShowing()
            stopSelf()
        } else {
            requestShowPill()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW_PILL -> requestShowPill()
            ACTION_HIDE_PILL -> hidePillIfShowing()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        hidePillIfShowing()
        pillOverlay?.release()
        pillOverlay = null
        player?.removeListener(playerListener)
        player = null
        mediaSession?.let { session ->
            val config = ConnectionStore.load(applicationContext)
            if (config != null) {
                runCatching {
                    QueuePersistenceStore.saveFromPlayer(applicationContext, session.player, config.queueConfigKey())
                }
            }
            session.player.release()
            session.release()
        }
        mediaSession = null
        bitmapLoader?.close()
        bitmapLoader = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun requestShowPill() {
        if (!applicationContext.isTelevisionDevice()) return
        val currentPlayer = player ?: return
        val hasMedia = currentPlayer.currentMediaItem != null && currentPlayer.mediaItemCount > 0
        if (!PillLogic.shouldShowPill(hasMedia, currentPlayer.playbackState)) return
        if (!PillPermission.canDrawOverlays(applicationContext)) return
        if (pillOverlay == null) {
            pillOverlay = PillOverlay(
                applicationContext,
                ::nextFromPill,
                ::previousFromPill,
                ::toggleFromPill,
                ::openAppFromPill
            )
        }
        pillOverlay?.show()
        refreshPill()
    }

    private fun hidePillIfShowing() {
        pillOverlay?.hide()
    }

    private fun refreshPill() {
        val overlay = pillOverlay ?: return
        val currentPlayer = player ?: return
        val hasMedia = currentPlayer.currentMediaItem != null && currentPlayer.mediaItemCount > 0
        if (!PillLogic.shouldShowPill(hasMedia, currentPlayer.playbackState)) {
            overlay.hide()
            return
        }
        overlay.updatePlayer(currentPlayer)
    }

    private fun nextFromPill() {
        val currentPlayer = player ?: return
        if (currentPlayer.mediaItemCount == 0) return
        when {
            currentPlayer.hasNextMediaItem() -> currentPlayer.seekToNextMediaItem()
            currentPlayer.repeatMode == Player.REPEAT_MODE_ALL -> currentPlayer.seekTo(0, 0L)
        }
    }

    private fun previousFromPill() {
        val currentPlayer = player ?: return
        if (currentPlayer.mediaItemCount == 0) return
        when {
            currentPlayer.hasPreviousMediaItem() -> currentPlayer.seekToPreviousMediaItem()
            currentPlayer.repeatMode == Player.REPEAT_MODE_ALL -> currentPlayer.seekTo(currentPlayer.mediaItemCount - 1, 0L)
            else -> currentPlayer.seekTo(0, 0L)
        }
    }

    private fun toggleFromPill() {
        val currentPlayer = player ?: return
        when {
            currentPlayer.playbackState == Player.STATE_ENDED -> {
                currentPlayer.seekTo(0, 0L)
                currentPlayer.play()
            }
            currentPlayer.isPlaying -> currentPlayer.pause()
            else -> {
                if (currentPlayer.playerError != null) currentPlayer.prepare()
                currentPlayer.play()
            }
        }
    }

    private fun openAppFromPill() {
        hidePillIfShowing()
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        startActivity(intent)
    }

    companion object {
        const val ACTION_SHOW_PILL = "com.kan9774.musicapp.action.SHOW_PILL"
        const val ACTION_HIDE_PILL = "com.kan9774.musicapp.action.HIDE_PILL"

        @Volatile
        private var instance: PlaybackService? = null

        fun showPill(context: Context) {
            val current = instance
            if (current != null) {
                current.requestShowPill()
                return
            }
            val intent = Intent(context, PlaybackService::class.java)
                .setAction(ACTION_SHOW_PILL)
            runCatching { context.startService(intent) }
        }

        fun hidePill(context: Context) {
            val current = instance
            if (current != null) current.hidePillIfShowing()
        }
    }
}
