package com.kan9774.musicapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogGrouping

/**
 * Portada calculada a partir de los temas del grupo, con el mismo criterio que
 * `PlaylistCoverView` de iOS:
 * - vacía o sin portadas: nota musical;
 * - 1 a 3 portadas distintas: la del primer tema con portada;
 * - 4 o más portadas distintas: mosaico 2x2 con las primeras 4.
 *
 * Las portadas se deduplican por álbum+artista (o por tema si no hay álbum),
 * igual que la identidad de respaldo de iOS.
 */
@Composable
fun PlaylistCover(
    config: ConnectionConfig,
    tracks: List<Track>,
    sizeDp: Dp,
    pixelSize: Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp
) {
    val candidates = remember(tracks) { mosaicCandidates(tracks) }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(shape)
            .background(AppSurface),
        contentAlignment = Alignment.Center
    ) {
        when {
            candidates.isEmpty() -> CoverPlaceholder(sizeDp)
            candidates.size >= 4 -> {
                val gap = (sizeDp * 0.02f).coerceAtLeast(1.dp)
                val tile = (sizeDp - gap) / 2
                Column(
                    verticalArrangement = Arrangement.spacedBy(gap),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        CoverTile(candidates[0], config, tile, pixelSize)
                        CoverTile(candidates[1], config, tile, pixelSize)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        CoverTile(candidates[2], config, tile, pixelSize)
                        CoverTile(candidates[3], config, tile, pixelSize)
                    }
                }
            }
            else -> CoverTile(candidates[0], config, sizeDp, pixelSize)
        }
    }
}

@Composable
private fun CoverTile(
    track: Track,
    config: ConnectionConfig,
    sizeDp: Dp,
    pixelSize: Int
) {
    TrackCover(
        track = track,
        config = config,
        sizeDp = sizeDp,
        pixelSize = pixelSize,
        cornerRadius = 0.dp
    )
}

private fun mosaicCandidates(tracks: List<Track>): List<Track> {
    val seen = HashSet<String>()
    val result = ArrayList<Track>(4)
    for (track in tracks) {
        if (track.hasCover == false) continue
        val album = track.album?.trim().orEmpty()
        val identity = if (album.isNotEmpty()) {
            "album|${CatalogGrouping.fold(track.artist.orEmpty())}|${CatalogGrouping.fold(album)}"
        } else {
            "track|${track.id}"
        }
        if (seen.add(identity)) {
            result.add(track)
            if (result.size == 4) break
        }
    }
    return result
}

@Composable
fun CollectionArtwork(
    config: ConnectionConfig,
    kind: HomeRowKind,
    tracks: List<Track>,
    sizeDp: Dp,
    modifier: Modifier = Modifier
) {
    val pixelSize = coverPixelSize(sizeDp.value.toInt())
    if (kind == HomeRowKind.ALBUMS) {
        val track = tracks.firstOrNull()
        if (track != null) {
            TrackCover(
                track = track,
                config = config,
                sizeDp = sizeDp,
                pixelSize = pixelSize,
                modifier = modifier,
                cornerRadius = 12.dp
            )
        } else {
            Box(
                modifier = modifier
                    .size(sizeDp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppSurface),
                contentAlignment = Alignment.Center
            ) {
                CoverPlaceholder(sizeDp)
            }
        }
    } else {
        PlaylistCover(
            config = config,
            tracks = tracks,
            sizeDp = sizeDp,
            pixelSize = pixelSize,
            modifier = modifier,
            cornerRadius = 12.dp
        )
    }
}
