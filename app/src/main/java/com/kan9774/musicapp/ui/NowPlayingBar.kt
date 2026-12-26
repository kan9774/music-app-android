package com.kan9774.musicapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.playback.PlaybackUiState

@Composable
fun NowPlayingBar(
    config: ConnectionConfig,
    playbackState: PlaybackUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequest: FocusRequest? = null
) {
    val accent = LocalAccent.current
    val barFocus = remember { FocusRequester() }
    LaunchedEffect(focusRequest) {
        if (focusRequest?.target == FocusTarget.NowPlaying) {
            requestFocusWhenReady(barFocus)
        }
    }

    val hasTrack = playbackState.currentTrackId != null
    TvFocusCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(NOW_PLAYING_HEIGHT_DP.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        focusRequester = barFocus
    ) { focused ->
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                androidx.compose.foundation.layout.Box(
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
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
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

            if (hasTrack) {
                val status = when {
                    playbackState.errorMessage != null -> "Error"
                    playbackState.isBuffering -> "Cargando…"
                    playbackState.isPlaying -> "Reproduciendo"
                    else -> "En pausa"
                }
                Text(
                    text = status,
                    color = if (playbackState.errorMessage != null) AppError else AppTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}
