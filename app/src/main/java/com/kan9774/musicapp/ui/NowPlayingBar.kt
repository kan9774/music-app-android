package com.kan9774.musicapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.playback.PlaybackUiState

/** Elementos enfocables de la barra "Sonando ahora", en orden horizontal. */
enum class NowPlayingItem { INFO, PREV, PLAY, NEXT }

/**
 * Elemento vecino al moverse con izquierda/derecha dentro de la barra.
 * Devuelve null en los bordes (el evento sigue su curso normal).
 */
fun nowPlayingAdjacent(
    current: NowPlayingItem,
    moveLeft: Boolean,
    hasTrack: Boolean
): NowPlayingItem? {
    val order = if (hasTrack) {
        listOf(NowPlayingItem.INFO, NowPlayingItem.PREV, NowPlayingItem.PLAY, NowPlayingItem.NEXT)
    } else {
        listOf(NowPlayingItem.INFO)
    }
    val index = order.indexOf(current)
    if (index < 0) return null
    val nextIndex = if (moveLeft) index - 1 else index + 1
    return order.getOrNull(nextIndex)
}

@Composable
fun NowPlayingBar(
    config: ConnectionConfig,
    playbackState: PlaybackUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequest: FocusRequest? = null,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onNavigateUp: () -> Unit = {}
) {
    val accent = LocalAccent.current
    val infoFocus = remember { FocusRequester() }
    val prevFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    var infoFocused by remember { mutableStateOf(false) }

    LaunchedEffect(focusRequest) {
        if (focusRequest?.target == FocusTarget.NowPlaying) {
            requestFocusWhenReady(infoFocus)
        }
    }

    val hasTrack = playbackState.currentTrackId != null
    fun requesterFor(item: NowPlayingItem): FocusRequester = when (item) {
        NowPlayingItem.INFO -> infoFocus
        NowPlayingItem.PREV -> prevFocus
        NowPlayingItem.PLAY -> playFocus
        NowPlayingItem.NEXT -> nextFocus
    }
    fun horizontalNavigation(item: NowPlayingItem): Modifier = Modifier.onPreviewKeyEvent { event: KeyEvent ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val moveLeft = when (event.key) {
            Key.DirectionLeft -> true
            Key.DirectionRight -> false
            else -> return@onPreviewKeyEvent false
        }
        val target = nowPlayingAdjacent(item, moveLeft, hasTrack)
            ?: return@onPreviewKeyEvent false
        runCatching { requesterFor(target).requestFocus() }
        true
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NOW_PLAYING_HEIGHT_DP.dp)
            .clip(shape)
            .background(AppSurface)
            .border(1.dp, AppLine, shape)
            .padding(horizontal = 10.dp)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                    onNavigateUp()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Portada + título: un único botón independiente que abre el reproductor.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (infoFocused) AppSurfaceFocused else Color.Transparent)
                    .border(
                        width = if (infoFocused) 2.dp else 0.dp,
                        color = if (infoFocused) accent else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .then(horizontalNavigation(NowPlayingItem.INFO))
                    .onFocusChanged { infoFocused = it.isFocused }
                    .focusRequester(infoFocus)
                    .clickable { onClick() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasTrack) {
                    PlayerCover(
                        config = config,
                        trackId = playbackState.currentTrackId,
                        sizeDp = 44.dp,
                        pixelSize = ApiUrls.LIST_COVER_SIZE
                    )
                } else {
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TvIconView(
                            icon = TvIcon.MUSIC,
                            tint = AppTextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sonando ahora",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (hasTrack) {
                        Text(
                            text = "${playbackState.title} — ${playbackState.artist}",
                            color = AppText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Nada en reproducción",
                            color = AppTextSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hasTrack) {
                TvIconButton(
                    icon = TvIcon.PREVIOUS,
                    contentDescription = "Anterior",
                    onClick = onPrev,
                    modifier = horizontalNavigation(NowPlayingItem.PREV),
                    size = 44.dp,
                    enabled = playbackState.hasPrevious,
                    keepFocusWhenDisabled = true,
                    focusRequester = prevFocus
                )
                TvIconButton(
                    icon = if (playbackState.isPlaying) TvIcon.PAUSE else TvIcon.PLAY,
                    contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                    onClick = onTogglePlayPause,
                    modifier = horizontalNavigation(NowPlayingItem.PLAY),
                    size = 52.dp,
                    accent = true,
                    focusRequester = playFocus
                )
                TvIconButton(
                    icon = TvIcon.NEXT,
                    contentDescription = "Siguiente",
                    onClick = onNext,
                    modifier = horizontalNavigation(NowPlayingItem.NEXT),
                    size = 44.dp,
                    enabled = playbackState.hasNext,
                    keepFocusWhenDisabled = true,
                    focusRequester = nextFocus
                )
            }
        }
    }
}
