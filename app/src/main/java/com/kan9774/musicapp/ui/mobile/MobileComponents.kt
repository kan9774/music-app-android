package com.kan9774.musicapp.ui.mobile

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.TrackCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import com.kan9774.musicapp.ui.formatTrackDuration
import java.text.Normalizer
import java.util.Locale

// Paleta de la interfaz de celular: fondo casi negro, texto blanco/gris y acento elegido.
val MobileBackground = Color(0xFF0F0F0F)
val MobileSurface = Color(0xFF1A1A1A)
val MobileSurfacePressed = Color(0xFF242424)
val MobileText = Color(0xFFFFFFFF)
val MobileTextSecondary = Color(0xFFA3A3A3)
val MobileLine = Color(0x1FFFFFFF)

@Composable
fun MobileIconButton(
    icon: TvIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = MobileText,
    background: Color = Color.Transparent,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        TvIconView(
            icon = icon,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(size * 0.46f)
        )
    }
}

@Composable
fun MobileBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "‹ volver",
            color = MobileText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Menú ⋯ de un tema: dos iconos sin texto (cola y agregar a playlist). */
@Composable
fun MobileTrackOverflowMenu(
    trackTitle: String,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        MobileIconButton(
            icon = TvIcon.MORE,
            contentDescription = "Opciones de $trackTitle",
            onClick = { expanded = true },
            size = 40.dp,
            tint = MobileTextSecondary
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MobileActionIconButton(
                    icon = MobileIcon.QUEUE_PLAY,
                    contentDescription = "Agregar a la cola",
                    onClick = {
                        expanded = false
                        onAddToQueue()
                    },
                    tint = MobileText
                )
                MobileActionIconButton(
                    icon = MobileIcon.ADD_TRACK,
                    contentDescription = "Agregar a playlist",
                    onClick = {
                        expanded = false
                        onAddToPlaylist()
                    },
                    tint = MobileText
                )
            }
        }
    }
}

/** Fila de tema para Biblioteca y Buscar: portada, título, artista, duración y ⋯. */
@Composable
fun MobileTrackRow(
    config: ConnectionConfig,
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    liked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TrackCover(
            track = track,
            config = config,
            sizeDp = 44.dp,
            pixelSize = ApiUrls.LIST_COVER_SIZE,
            cornerRadius = 8.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.displayTitle,
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.displayArtist,
                color = MobileTextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val duration = formatTrackDuration(track.durationSeconds)
        if (duration.isNotEmpty()) {
            Text(
                text = duration,
                color = MobileTextSecondary,
                fontSize = 12.sp
            )
        }
        if (onToggleLike != null) {
            MobileLikeButton(track = track, liked = liked, onClick = onToggleLike, size = 36.dp)
        }
        MobileTrackActions(
            trackTitle = track.displayTitle,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist
        )
    }
}

/** Acciones de fila: solo el menú ⋯ (abre cola y agregar a playlist). */
@Composable
private fun MobileTrackActions(
    trackTitle: String,
    onAddToQueue: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?
) {
    if (onAddToQueue != null || onAddToPlaylist != null) {
        MobileTrackOverflowMenu(
            trackTitle = trackTitle,
            onAddToQueue = { onAddToQueue?.invoke() },
            onAddToPlaylist = { onAddToPlaylist?.invoke() }
        )
    }
}

/** Fila numerada de tema para el detalle de álbum,lista,género o artista. */
@Composable
fun MobileNumberedTrackRow(
    number: Int,
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    liked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = number.toString(),
            color = MobileTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.width(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.displayTitle,
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.displayArtist,
                color = MobileTextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val duration = formatTrackDuration(track.durationSeconds)
        if (duration.isNotEmpty()) {
            Text(
                text = duration,
                color = MobileTextSecondary,
                fontSize = 12.sp
            )
        }
        if (onToggleLike != null) {
            MobileLikeButton(track = track, liked = liked, onClick = onToggleLike, size = 36.dp)
        }
        MobileTrackActions(
            trackTitle = track.displayTitle,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist
        )
    }
}

/** Corazón de "Me gusta" para filas y reproductor en celular. */
@Composable
fun MobileLikeButton(
    track: Track,
    liked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val accent = LocalAccent.current
    MobileIconButton(
        icon = if (liked) TvIcon.HEART_FILLED else TvIcon.HEART,
        contentDescription = if (liked) {
            "Quitar me gusta de ${track.displayTitle}"
        } else {
            "Me gusta de ${track.displayTitle}"
        },
        onClick = onClick,
        modifier = modifier,
        size = size,
        tint = if (liked) accent else MobileTextSecondary
    )
}

@Composable
fun MobilePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(LocalAccent.current)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = AppOnAccent,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun MobileSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(MobileSurface)
            .border(1.dp, MobileLine, RoundedCornerShape(23.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MobileText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private val SEARCH_MARKS = Regex("\\p{M}+")

private fun normalizeSearch(value: String): String {
    val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
    return decomposed.replace(SEARCH_MARKS, "").lowercase(Locale.ROOT).trim()
}

/** Busca temas ya cargados por título, artista o álbum, sin distinguir acentos ni mayúsculas. */
fun filterTracks(tracks: List<Track>, query: String): List<Track> {
    val needle = normalizeSearch(query)
    if (needle.isEmpty()) return emptyList()
    return tracks.filter { track ->
        normalizeSearch(track.displayTitle).contains(needle) ||
            normalizeSearch(track.displayArtist).contains(needle) ||
            normalizeSearch(track.displayAlbum).contains(needle)
    }
}

/** Coincidencia por texto para pestañas de biblioteca (vacío = muestra todo). */
fun textMatchesQuery(text: String, query: String): Boolean {
    val needle = normalizeSearch(query)
    if (needle.isEmpty()) return true
    return normalizeSearch(text).contains(needle)
}
