package com.kan9774.musicapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.playback.PlaybackService
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.ui.ConnectionScreen
import com.kan9774.musicapp.ui.PlayerScreen
import com.kan9774.musicapp.ui.TrackListScreen

class MainActivity : ComponentActivity() {
    private lateinit var playback: PlaybackSession

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playback = PlaybackSession(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                MusicAppRoot(playback)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (::playback.isInitialized && handleMediaKey(keyCode)) return true
        return super.onKeyDown(keyCode, event)
    }

    private fun handleMediaKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                playback.togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                playback.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> {
                playback.pause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                playback.next()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                playback.previous()
                true
            }
            else -> false
        }
    }

    override fun onDestroy() {
        if (::playback.isInitialized) {
            // Al cerrar la app (p. ej. con Atrás) estando en pausa, el servicio se
            // detiene; si sigue reproduciendo o cargando, sigue en segundo plano.
            val s = playback.state
            if (isFinishing && !s.isPlaying && s.playbackState != Player.STATE_BUFFERING) {
                stopService(Intent(applicationContext, PlaybackService::class.java))
            }
            playback.release()
        }
        super.onDestroy()
    }
}

@Composable
fun MusicAppRoot(playback: PlaybackSession) {
    val context = LocalContext.current
    var connection by remember { mutableStateOf(ConnectionStore.load(context)) }
    var editingConnection by remember { mutableStateOf(connection == null) }
    var showPlayer by remember { mutableStateOf(false) }

    DisposableEffect(playback) {
        playback.connect()
        onDispose { }
    }

    val current = connection
    when {
        current == null || editingConnection -> {
            if (current != null) {
                BackHandler { editingConnection = false }
            }
            ConnectionScreen(
                initial = current,
                canCancel = current != null,
                onCancel = { editingConnection = false },
                onConnected = { config ->
                    val previous = connection
                    ConnectionStore.save(context, config)
                    if (previous != null && previous != config) {
                        playback.clearPlayback()
                        showPlayer = false
                    }
                    connection = config
                    editingConnection = false
                }
            )
        }

        showPlayer -> {
            PlayerScreen(
                config = current,
                playback = playback,
                onBack = { showPlayer = false }
            )
        }

        else -> {
            key(current) {
                TrackListScreen(
                    config = current,
                    playback = playback,
                    onChangeConnection = {
                        showPlayer = false
                        editingConnection = true
                    },
                    onOpenPlayer = { showPlayer = true }
                )
            }
        }
    }
}
