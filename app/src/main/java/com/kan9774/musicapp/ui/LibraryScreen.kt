package com.kan9774.musicapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.kan9774.musicapp.catalog.CatalogState
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    gridState: LazyGridState,
    focusRequest: FocusRequest?,
    onFocusTrack: (String) -> Unit,
    onPlayTrack: (Track) -> Unit
) {
    val scope = rememberCoroutineScope()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    val retryFocus = remember { FocusRequester() }

    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Library) {
            val id = target.trackId ?: catalog.tracks.firstOrNull()?.id
            if (id != null) {
                val requester = requesters.getOrPut(id) { FocusRequester() }
                val index = catalog.tracks.indexOfFirst { it.id == id }
                val layout = gridState.layoutInfo
                val isVisible = layout.visibleItemsInfo.any { it.key == id }
                // Al volver desde el reproductor se conserva la posición: solo se
                // desplaza si el tema enfocado quedó fuera de la pantalla.
                if (index >= 0 && !isVisible && layout.visibleItemsInfo.isNotEmpty()) {
                    gridState.scrollToItem(index)
                }
                requestFocusWhenReady(requester)
            } else {
                requestFocusWhenReady(retryFocus)
            }
        }
    }

    LaunchedEffect(catalog.error, catalog.tracks.isEmpty()) {
        if (catalog.error != null && catalog.tracks.isEmpty()) {
            requestFocusWhenReady(retryFocus)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Biblioteca",
                color = AppText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            if (catalog.tracks.isNotEmpty()) {
                Text(
                    text = if (catalog.tracks.size == 1) "1 tema" else "${catalog.tracks.size} temas",
                    color = AppTextSecondary,
                    fontSize = 13.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 8.dp)
        ) {
            when {
                catalog.loading && catalog.tracks.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = LocalAccent.current)
                        Text(
                            text = "Cargando temas…",
                            color = AppTextSecondary,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                }

                catalog.error != null && catalog.tracks.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        ErrorBanner(message = catalog.error.orEmpty())
                        TvButton(
                            text = "Reintentar",
                            onClick = { scope.launch { catalog.refresh() } },
                            modifier = Modifier.padding(top = 14.dp),
                            compact = true,
                            focusRequester = retryFocus
                        )
                    }
                }

                catalog.loaded && catalog.tracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "La biblioteca de la PC está vacía.",
                            color = AppTextSecondary,
                            fontSize = 16.sp
                        )
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 4.dp)
                    ) {
                        itemsIndexed(catalog.tracks, key = { _, track -> track.id }) { _, track ->
                            val requester = requesters.getOrPut(track.id) { FocusRequester() }
                            LibraryTrackRow(
                                config = config,
                                track = track,
                                focusRequester = requester,
                                onFocused = { onFocusTrack(track.id) },
                                onClick = { onPlayTrack(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTrackRow(
    config: ConnectionConfig,
    track: Track,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    TvFocusCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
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
            Column(modifier = Modifier.weight(1f)) {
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
}
