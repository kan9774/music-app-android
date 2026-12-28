package com.kan9774.musicapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track

/** Fila de tema para Biblioteca y detalle: 56dp de alto, portada 42dp y textos de una línea. */
@Composable
fun TrackRow(
    config: ConnectionConfig,
    track: Track,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    liked: Boolean = false,
    onToggleLike: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TvFocusCard(
            onClick = onClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 7.dp),
            focusRequester = focusRequester,
            onFocused = onFocused
        ) { focused ->
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TrackCover(
                    track = track,
                    config = config,
                    sizeDp = 42.dp,
                    pixelSize = ApiUrls.LIST_COVER_SIZE,
                    cornerRadius = 8.dp
                )
                androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.displayTitle,
                        color = AppText,
                        fontSize = 15.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.displayArtist,
                        color = AppTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (onToggleLike != null) {
            val accent = LocalAccent.current
            TvIconButton(
                icon = if (liked) TvIcon.HEART_FILLED else TvIcon.HEART,
                contentDescription = if (liked) {
                    "Quitar me gusta de ${track.displayTitle}"
                } else {
                    "Me gusta de ${track.displayTitle}"
                },
                onClick = onToggleLike,
                size = 44.dp,
                iconTint = if (liked) accent else AppTextSecondary
            )
        }
    }
}
