package com.kan9774.musicapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.playback.PlaybackSession
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    config: ConnectionConfig,
    playback: PlaybackSession,
    onBack: () -> Unit
) {
    val state = playback.state
    val playFocus = remember { FocusRequester() }

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(playback, state.currentTrackId) {
        while (true) {
            positionMs = playback.positionMs()
            durationMs = playback.durationMs()
            delay(250)
        }
    }

    LaunchedEffect(Unit) {
        runCatching { playFocus.requestFocus() }
    }

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NearBlack)
            .padding(horizontal = 28.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1280.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvButton(
                    text = "Volver a la lista",
                    onClick = onBack,
                    compact = true
                )
                Text(
                    text = "Reproduciendo",
                    color = MutedText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                val queueText = if (state.queueSize > 0 && state.currentIndex >= 0) {
                    "${state.currentIndex + 1} de ${state.queueSize}"
                } else {
                    ""
                }
                Text(
                    text = queueText,
                    color = MutedText,
                    fontSize = 16.sp
                )
            }

            if (state.currentTrackId == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            state.errorMessage != null -> state.errorMessage
                            state.connected -> "Preparando…"
                            else -> "No hay ningún tema reproduciéndose."
                        },
                        color = if (state.errorMessage != null) ErrorColor else MutedText,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerCover(
                        config = config,
                        trackId = state.currentTrackId,
                        sizeDp = 280.dp,
                        pixelSize = ApiUrls.PLAYER_COVER_SIZE
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = state.title,
                            color = Color.White,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.artist,
                            color = MutedText,
                            fontSize = 22.sp,
                            modifier = Modifier.padding(top = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val status = when {
                            state.errorMessage != null -> "Error de reproducción"
                            state.isBuffering -> "Cargando…"
                            state.playbackState == Player.STATE_ENDED -> "Finalizó el tema"
                            state.isPlaying -> "Reproduciendo"
                            state.playbackState == Player.STATE_READY -> "En pausa"
                            else -> "Preparando…"
                        }
                        Text(
                            text = status,
                            color = if (state.errorMessage != null) ErrorColor else FocusedContainer,
                            fontSize = 18.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )

                        TvSeekBar(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            onSeek = { target -> playback.seekToMs(target) },
                            modifier = Modifier.padding(top = 10.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatMillis(positionMs),
                                color = MutedText,
                                fontSize = 15.sp
                            )
                            Text(
                                text = formatMillis(durationMs),
                                color = MutedText,
                                fontSize = 15.sp
                            )
                        }

                        state.errorMessage?.let { message ->
                            ErrorBanner(
                                message = message,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TvButton(
                                    text = "Reintentar",
                                    onClick = { playback.retry() },
                                    compact = true
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TvButton(
                                text = "Aleatorio: ${if (state.shuffleEnabled) "Sí" else "No"}",
                                onClick = { playback.toggleShuffle() },
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                text = "Repetir: ${state.repeatMode.label}",
                                onClick = { playback.cycleRepeat() },
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                text = "Anterior",
                                onClick = { playback.previous() },
                                enabled = state.hasPrevious,
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                text = if (state.isPlaying) "Pausar" else "Reproducir",
                                onClick = { playback.togglePlayPause() },
                                modifier = Modifier.weight(1.2f),
                                focusRequester = playFocus
                            )
                            TvButton(
                                text = "Siguiente",
                                onClick = { playback.next() },
                                enabled = state.hasNext,
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val outer = modifier
        .fillMaxWidth()
        .onFocusChanged { focused = it.isFocused }
        .border(
            width = if (focused) 3.dp else 0.dp,
            color = if (focused) FocusedBorder else Color.Transparent,
            shape = RoundedCornerShape(10.dp)
        )
        .padding(horizontal = 6.dp, vertical = 8.dp)
        .focusable()
        .onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                    Key.DirectionLeft -> {
                        onSeek((positionMs - 5_000L).coerceAtLeast(0L))
                        true
                    }
                    Key.DirectionRight -> {
                        val upper = if (durationMs > 0L) durationMs else positionMs + 5_000L
                        onSeek((positionMs + 5_000L).coerceAtMost(upper))
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        }

    BoxWithConstraints(
        modifier = outer,
        contentAlignment = Alignment.CenterStart
    ) {
        val trackHeight = 10.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF3A3A3A))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(trackHeight)
                .clip(RoundedCornerShape(5.dp))
                .background(if (focused) Color.White else FocusedContainer)
        )
        Box(
            modifier = Modifier
                .offset(x = (maxWidth - 18.dp) * fraction)
                .size(18.dp)
                .align(Alignment.CenterStart)
                .clip(CircleShape)
                .background(if (focused) Color.White else FocusedContainer)
        )
    }
}
