package com.kan9774.musicapp.ui.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.playback.RepeatMode
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.ErrorBanner
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.PlayerCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import com.kan9774.musicapp.ui.formatMillis
import kotlinx.coroutines.delay

@Composable
fun MobilePlayerScreen(
    config: ConnectionConfig,
    playback: PlaybackSession,
    onClose: () -> Unit,
    likesSupported: Boolean = false,
    liked: Boolean = false,
    onToggleLike: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {}
) {
    val state = playback.state
    val trackId = state.currentTrackId
    val accent = LocalAccent.current

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var dragMs by remember(trackId) { mutableStateOf<Long?>(null) }
    var showQueue by remember { mutableStateOf(false) }

    LaunchedEffect(playback, trackId) {
        if (trackId == null) return@LaunchedEffect
        while (true) {
            positionMs = playback.positionMs()
            durationMs = playback.durationMs()
            delay(250)
        }
    }

    BackHandler {
        if (showQueue) showQueue = false else onClose()
    }

    if (showQueue) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MobileBackground)
                .padding(horizontal = 4.dp)
        ) {
            MobileQueueScreen(
                entries = state.queueEntries,
                currentIndex = state.currentIndex,
                onBack = { showQueue = false },
                onPlayIndex = { playback.playQueueIndex(it) },
                onRemoveIndex = { playback.removeQueueIndex(it) },
                onMoveIndex = { index, direction -> playback.moveQueueIndex(index, direction) }
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MobileIconButton(
                icon = TvIcon.CLOSE,
                contentDescription = "Cerrar",
                onClick = onClose,
                size = 44.dp
            )
            Spacer(modifier = Modifier.weight(1f))
            state.currentTrack?.let { track ->
                MobileTrackOverflowMenu(
                    trackTitle = track.displayTitle,
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
            MobileIconButton(
                icon = TvIcon.QUEUE,
                contentDescription = "Cola",
                onClick = { showQueue = true },
                size = 44.dp
            )
        }

        if (trackId == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = state.errorMessage
                        ?: if (state.connected) "No hay ningún tema reproduciéndose." else "Preparando…",
                    color = if (state.errorMessage != null) {
                        com.kan9774.musicapp.ui.AppError
                    } else {
                        MobileTextSecondary
                    },
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center
                )
                if (state.errorMessage != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    MobilePrimaryButton(
                        text = "Reintentar",
                        onClick = { playback.retry() }
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                MobileSecondaryButton(
                    text = "Volver",
                    onClick = onClose
                )
            }
            return@Column
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val coverSize = minOf(maxWidth * 0.78f, maxHeight * 0.48f).coerceAtLeast(160.dp)
            val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
            val sliderValue = (dragMs ?: positionMs).toFloat().coerceIn(0f, sliderMax)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                PlayerCover(
                    config = config,
                    trackId = trackId,
                    sizeDp = coverSize,
                    pixelSize = ApiUrls.PLAYER_COVER_SIZE
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.title,
                            color = MobileText,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.artist,
                            color = MobileTextSecondary,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (likesSupported) {
                        state.currentTrack?.let { track ->
                            Spacer(modifier = Modifier.width(8.dp))
                            MobileLikeButton(
                                track = track,
                                liked = liked,
                                onClick = { onToggleLike(track) },
                                size = 48.dp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Slider(
                    value = sliderValue,
                    onValueChange = { dragMs = it.toLong() },
                    onValueChangeFinished = {
                        val target = dragMs
                        dragMs = null
                        if (target != null) playback.seekToMs(target)
                    },
                    enabled = durationMs > 0L,
                    valueRange = 0f..sliderMax,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Barra de avance" },
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = MobileLine,
                        disabledThumbColor = MobileTextSecondary,
                        disabledActiveTrackColor = MobileTextSecondary,
                        disabledInactiveTrackColor = MobileLine
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMillis(dragMs ?: positionMs),
                        color = MobileTextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = formatMillis(durationMs),
                        color = MobileTextSecondary,
                        fontSize = 12.sp
                    )
                }

                state.errorMessage?.let { message ->
                    Spacer(modifier = Modifier.height(10.dp))
                    ErrorBanner(message = message)
                    Spacer(modifier = Modifier.height(8.dp))
                    MobileSecondaryButton(
                        text = "Reintentar",
                        onClick = { playback.retry() }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MobileIconButton(
                        icon = TvIcon.SHUFFLE,
                        contentDescription = if (state.shuffleEnabled) {
                            "Aleatorio activado"
                        } else {
                            "Aleatorio desactivado"
                        },
                        onClick = { playback.toggleShuffle() },
                        size = 48.dp,
                        tint = if (state.shuffleEnabled) accent else MobileText
                    )
                    MobileIconButton(
                        icon = TvIcon.PREVIOUS,
                        contentDescription = "Anterior",
                        onClick = { playback.previous() },
                        size = 52.dp,
                        enabled = state.hasPrevious
                    )
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { playback.togglePlayPause() }
                            .semantics {
                                contentDescription = if (state.isPlaying) "Pausar" else "Reproducir"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        TvIconView(
                            icon = if (state.isPlaying) TvIcon.PAUSE else TvIcon.PLAY,
                            tint = AppOnAccent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    MobileIconButton(
                        icon = TvIcon.NEXT,
                        contentDescription = "Siguiente",
                        onClick = { playback.next() },
                        size = 52.dp,
                        enabled = state.hasNext
                    )
                    MobileIconButton(
                        icon = TvIcon.REPEAT,
                        contentDescription = "Repetir: ${state.repeatMode.label}",
                        onClick = { playback.cycleRepeat() },
                        size = 48.dp,
                        tint = if (state.repeatMode != RepeatMode.OFF) accent else MobileText
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                MobileSecondaryButton(
                    text = "Ver cola (${state.queueSize})",
                    onClick = { showQueue = true }
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
