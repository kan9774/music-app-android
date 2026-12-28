package com.kan9774.musicapp.ui

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.playback.RepeatMode
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun PlayerScreen(
    config: ConnectionConfig,
    playback: PlaybackSession,
    focusRequest: FocusRequest?,
    onBack: () -> Unit,
    likesSupported: Boolean = false,
    liked: Boolean = false,
    onToggleLike: (com.kan9774.musicapp.api.Track) -> Unit = {}
) {
    val state = playback.state
    val context = LocalContext.current
    val trackId = state.currentTrackId

    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requesterFor(key: String): FocusRequester = requesters.getOrPut(key) { FocusRequester() }
    val playFocus = requesterFor("play")
    val backFocus = requesterFor("back")

    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Player) {
            val requester = requesters[target.key] ?: playFocus
            requestFocusWhenReady(requester)
        }
    }

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playback, trackId) {
        while (true) {
            positionMs = playback.positionMs()
            durationMs = playback.durationMs()
            delay(250)
        }
    }

    val cover by produceState<ImageBitmap?>(
        initialValue = trackId?.let { CoverRepository.memoryCached(config, it, 600) },
        key1 = trackId,
        key2 = config.baseUrl
    ) {
        value = if (trackId != null) {
            CoverRepository.load(context.applicationContext, config, trackId, 600)
        } else {
            null
        }
    }
    val averageColor = remember(cover) { cover?.let { ArtworkColor.averageColor(it) } }
    val tinted = ArtworkColor.tintedBackground(averageColor)
    val animationsEnabled = remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0.01f
        }.getOrDefault(true)
    }

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tinted, AppBackground)))
            .padding(horizontal = SIDE_MARGIN_DP.dp, vertical = VERTICAL_MARGIN_DP.dp)
    ) {
        if (trackId == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = state.errorMessage ?: if (state.connected) "No hay ningún tema reproduciéndose." else "Preparando…",
                    color = if (state.errorMessage != null) AppError else AppTextSecondary,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center
                )
                if (state.errorMessage != null) {
                    TvButton(
                        text = "Reintentar",
                        onClick = { playback.retry() },
                        modifier = Modifier.padding(top = 14.dp),
                        compact = true
                    )
                }
                TvButton(
                    text = "Volver",
                    onClick = onBack,
                    modifier = Modifier.padding(top = 12.dp),
                    compact = true,
                    focusRequester = backFocus
                )
            }
            return@Box
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(320.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppSurface)
                    .border(1.dp, AppLine, RoundedCornerShape(16.dp))
                    .padding(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppSurface),
                    contentAlignment = Alignment.Center
                ) {
                    val image = cover
                    if (image != null) {
                        Image(
                            bitmap = image,
                            contentDescription = "Portada de ${state.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        TvIconView(
                            icon = TvIcon.MUSIC,
                            tint = AppTextSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(96.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvIconButton(
                        icon = TvIcon.BACK,
                        contentDescription = "Volver",
                        onClick = onBack,
                        size = 44.dp,
                        focusRequester = backFocus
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
                        color = if (state.errorMessage != null) AppError else AppTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (state.queueSize > 0 && state.currentIndex >= 0) {
                        Text(
                            text = "${state.currentIndex + 1} de ${state.queueSize}",
                            color = AppTextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                Text(
                    text = state.title,
                    color = AppText,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    text = state.artist,
                    color = AppTextSecondary,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )

                PlayerProgress(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    equalizerActive = state.isPlaying && animationsEnabled,
                    onSeek = { target -> playback.seekToMs(target) },
                    modifier = Modifier.padding(top = 12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = formatMillis(positionMs), color = AppTextSecondary, fontSize = 12.sp)
                    Text(text = formatMillis(durationMs), color = AppTextSecondary, fontSize = 12.sp)
                }

                state.errorMessage?.let { message ->
                    ErrorBanner(message = message, modifier = Modifier.padding(top = 8.dp))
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
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (likesSupported) {
                        TvIconButton(
                            icon = if (liked) TvIcon.HEART_FILLED else TvIcon.HEART,
                            contentDescription = if (liked) "Quitar me gusta" else "Me gusta",
                            onClick = { state.currentTrack?.let(onToggleLike) },
                            size = 44.dp,
                            iconTint = if (liked) LocalAccent.current else AppTextSecondary,
                            focusRequester = requesterFor("like")
                        )
                    }
                    TvIconButton(
                        icon = TvIcon.SHUFFLE,
                        contentDescription = "Aleatorio",
                        onClick = { playback.toggleShuffle() },
                        modifier = Modifier.padding(end = 4.dp),
                        size = 44.dp,
                        accent = state.shuffleEnabled,
                        focusRequester = requesterFor("shuffle")
                    )
                    TvIconButton(
                        icon = TvIcon.PREVIOUS,
                        contentDescription = "Anterior",
                        onClick = { playback.previous() },
                        size = 52.dp,
                        enabled = state.hasPrevious,
                        focusRequester = requesterFor("prev")
                    )
                    TvIconButton(
                        icon = if (state.isPlaying) TvIcon.PAUSE else TvIcon.PLAY,
                        contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
                        onClick = { playback.togglePlayPause() },
                        size = 72.dp,
                        accent = true,
                        focusRequester = playFocus
                    )
                    TvIconButton(
                        icon = TvIcon.NEXT,
                        contentDescription = "Siguiente",
                        onClick = { playback.next() },
                        size = 52.dp,
                        enabled = state.hasNext,
                        focusRequester = requesterFor("next")
                    )
                    TvIconButton(
                        icon = TvIcon.REPEAT,
                        contentDescription = "Repetir",
                        onClick = { playback.cycleRepeat() },
                        modifier = Modifier.padding(start = 4.dp),
                        size = 44.dp,
                        accent = state.repeatMode != RepeatMode.OFF,
                        focusRequester = requesterFor("repeat")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (state.shuffleEnabled) "Aleatorio: sí" else "Aleatorio: no",
                        color = if (state.shuffleEnabled) LocalAccent.current else AppTextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Repetir: ${state.repeatMode.label}",
                        color = if (state.repeatMode != RepeatMode.OFF) LocalAccent.current else AppTextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerProgress(
    positionMs: Long,
    durationMs: Long,
    equalizerActive: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val accent = LocalAccent.current
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val shape = RoundedCornerShape(10.dp)
    val outer = modifier
        .fillMaxWidth()
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .background(if (focused) AppSurfaceFocused else Color.Transparent)
        .border(
            width = if (focused) 2.dp else 0.dp,
            color = if (focused) accent else Color.Transparent,
            shape = shape
        )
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
        .padding(horizontal = 6.dp, vertical = 10.dp)

    Box(
        modifier = outer,
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().height(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF3A3331))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
            )
            Box(
                modifier = Modifier
                    .offset(x = (maxWidth - 14.dp) * fraction)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        EqualizerBars(
            active = equalizerActive,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 2.dp)
                .width(64.dp)
                .height(18.dp)
        )
    }
}

@Composable
private fun EqualizerBars(active: Boolean, modifier: Modifier = Modifier) {
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            phase = (phase + (now - last) / 1_000_000_000f * 6.5f) % 1000f
            last = now
        }
    }
    val accent = LocalAccent.current
    androidx.compose.foundation.Canvas(modifier = modifier) {
        drawEqualizer(accent, active, phase)
    }
}

private val staticLevels = floatArrayOf(0.35f, 0.62f, 0.46f, 0.82f, 0.52f, 0.72f, 0.4f, 0.58f)

private fun DrawScope.drawEqualizer(color: Color, active: Boolean, phase: Float) {
    val count = 8
    val barWidth = size.width / (count * 2f - 1f)
    for (i in 0 until count) {
        val level = if (active) {
            val wave = abs(sin(phase * 1.35f + i * 0.82f))
            val wave2 = abs(sin(phase * 0.7f + i * 1.7f + 0.6f))
            0.22f + 0.78f * ((wave + wave2) / 2f)
        } else {
            staticLevels[i]
        }
        val h = size.height * level
        val x = i * barWidth * 2f
        drawRoundRect(
            color = color,
            topLeft = androidx.compose.ui.geometry.Offset(x, size.height - h),
            size = androidx.compose.ui.geometry.Size(barWidth, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f)
        )
    }
}
