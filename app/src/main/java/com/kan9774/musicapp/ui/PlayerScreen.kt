package com.kan9774.musicapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track

@Composable
fun PlayerScreen(
    config: ConnectionConfig,
    track: Track,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val playFocus = remember { FocusRequester() }

    var isPlaying by remember { mutableStateOf(false) }
    var playbackState by remember { mutableIntStateOf(Player.STATE_BUFFERING) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val player = remember(track.id) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Music-App-Android")
            .setDefaultRequestProperties(
                mapOf("Authorization" to "Bearer ${config.token}")
            )
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                setMediaItem(MediaItem.fromUri(ApiUrls.trackAudioUrl(config, track.id)))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                playbackState = state
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = playbackErrorMessage(error)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { playFocus.requestFocus() }
    }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NearBlack)
            .padding(horizontal = 40.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Reproduciendo",
                color = MutedText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = track.displayTitle,
                color = Color.White,
                fontSize = 38.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.displayArtist,
                color = MutedText,
                fontSize = 24.sp,
                textAlign = TextAlign.Center
            )

            val status = when {
                errorMessage != null -> "Error de reproducción"
                playbackState == Player.STATE_BUFFERING -> "Cargando…"
                playbackState == Player.STATE_ENDED -> "Finalizó el tema"
                isPlaying -> "Reproduciendo"
                playbackState == Player.STATE_READY -> "En pausa"
                else -> "Preparando…"
            }
            Text(
                text = status,
                color = if (errorMessage != null) ErrorColor else FocusedContainer,
                fontSize = 20.sp,
                modifier = Modifier.padding(top = 8.dp)
            )

            errorMessage?.let { message ->
                ErrorBanner(message = message)
            }

            TvButton(
                text = if (isPlaying) "Pausar" else "Reproducir",
                onClick = {
                    if (errorMessage != null) {
                        errorMessage = null
                        player.prepare()
                        player.playWhenReady = true
                    } else if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(0)
                        player.play()
                    } else if (player.isPlaying) {
                        player.pause()
                    } else {
                        player.play()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                focusRequester = playFocus
            )

            TvButton(
                text = "Volver a la lista",
                onClick = onBack,
                compact = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun playbackErrorMessage(error: PlaybackException): String {
    var cause: Throwable? = error
    while (cause != null) {
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            val code = cause.responseCode
            return when (code) {
                401 -> "No se pudo reproducir: token inválido (HTTP 401). Cambiá la conexión con un token válido."
                403 -> "No se pudo reproducir: el servidor rechazó el acceso (HTTP 403)."
                404 -> "No se pudo reproducir: el audio no está disponible en la PC (HTTP 404)."
                else -> "No se pudo reproducir el tema (HTTP $code)."
            }
        }
        cause = cause.cause
    }
    val detail = error.cause?.message?.takeIf { it.isNotBlank() } ?: error.errorCodeName
    return "No se pudo reproducir el tema: $detail"
}
