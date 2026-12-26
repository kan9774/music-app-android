package com.kan9774.musicapp.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.playback.PlaybackSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PAGE_SIZE = 50

@Composable
fun TrackListScreen(
    config: ConnectionConfig,
    playback: PlaybackSession,
    onChangeConnection: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val client = remember(config) { LocalApiClient(config) }
    val scope = rememberCoroutineScope()

    var tracks by remember(config) { mutableStateOf<List<Track>>(emptyList()) }
    var nextOffset by remember(config) { mutableStateOf(0) }
    var hasMore by remember(config) { mutableStateOf(true) }
    var total by remember(config) { mutableStateOf<Int?>(null) }
    var loading by remember(config) { mutableStateOf(false) }
    var loadError by remember(config) { mutableStateOf<String?>(null) }
    var pageError by remember(config) { mutableStateOf<String?>(null) }

    val firstItemFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    var didRequestInitialFocus by remember(config) { mutableStateOf(false) }

    fun loadNext() {
        if (loading || !hasMore) return
        loading = true
        pageError = null
        val offset = nextOffset
        scope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    client.fetchTracks(limit = PAGE_SIZE, offset = offset)
                }
                tracks = tracks + page.items
                total = page.total
                nextOffset = page.nextOffset ?: (page.offset + page.items.size)
                hasMore = page.hasMore && page.items.isNotEmpty()
                loadError = null
                pageError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiFailure) {
                if (tracks.isEmpty()) loadError = e.message else pageError = e.message
            } catch (_: Exception) {
                val message = "No se pudo cargar la lista de temas. Verificá la conexión con la PC."
                if (tracks.isEmpty()) loadError = message else pageError = message
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(config) {
        loadNext()
    }

    LaunchedEffect(tracks.isNotEmpty(), loadError) {
        if (tracks.isEmpty() && loadError != null) {
            runCatching { retryFocus.requestFocus() }
        }
    }

    LaunchedEffect(tracks.size) {
        if (tracks.isNotEmpty() && !didRequestInitialFocus) {
            didRequestInitialFocus = true
            runCatching { firstItemFocus.requestFocus() }
        }
    }

    val playbackState = playback.state

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Music-App",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = when {
                    total != null -> "Temas: ${tracks.size} de $total"
                    tracks.isNotEmpty() -> "Temas: ${tracks.size}"
                    else -> "Biblioteca de la PC"
                }
                Text(text = subtitle, color = MutedText, fontSize = 17.sp)
            }
            TvButton(
                text = "Cambiar conexión",
                onClick = onChangeConnection,
                compact = true
            )
        }

        if (playbackState.currentTrackId != null) {
            NowPlayingBar(
                config = config,
                playbackState = playbackState,
                onClick = onOpenPlayer
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 12.dp)
        ) {
            when {
                tracks.isEmpty() && loading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = FocusedContainer)
                        Text(
                            text = "Cargando temas…",
                            color = MutedText,
                            fontSize = 18.sp,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                }

                tracks.isEmpty() && loadError != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        ErrorBanner(message = loadError.orEmpty())
                        TvButton(
                            text = "Reintentar",
                            onClick = { loadNext() },
                            modifier = Modifier.padding(top = 16.dp),
                            focusRequester = retryFocus
                        )
                    }
                }

                tracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "La biblioteca de la PC está vacía.",
                            color = MutedText,
                            fontSize = 20.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                            TrackRow(
                                config = config,
                                track = track,
                                focusRequester = if (index == 0) firstItemFocus else null,
                                onFocused = {
                                    if (index == tracks.lastIndex && hasMore && !loading) {
                                        loadNext()
                                    }
                                },
                                onClick = {
                                    // La cola se arma con toda la biblioteca: lo cargado
                                    // arranca ya y el resto se agrega en segundo plano.
                                    playback.playFromLibrary(
                                        config = config,
                                        loadedTracks = tracks,
                                        selectedTrackId = track.id,
                                        nextOffset = nextOffset,
                                        hasMore = hasMore
                                    )
                                    onOpenPlayer()
                                }
                            )
                        }

                        if (hasMore) {
                            item(key = "load-more") {
                                TvButton(
                                    text = if (loading) "Cargando…" else "Cargar más temas",
                                    onClick = { loadNext() },
                                    enabled = !loading,
                                    compact = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                )
                            }
                        }

                        pageError?.let { message ->
                            item(key = "page-error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ErrorBanner(message = message)
                                    TvButton(
                                        text = "Reintentar",
                                        onClick = { loadNext() },
                                        compact = true,
                                        enabled = !loading
                                    )
                                }
                            }
                        }

                        if (loading && tracks.isNotEmpty()) {
                            item(key = "loading-more") {
                                Text(
                                    text = "Cargando más temas…",
                                    color = MutedText,
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingBar(
    config: ConnectionConfig,
    playbackState: com.kan9774.musicapp.playback.PlaybackUiState,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val modifier = Modifier
        .fillMaxWidth()
        .padding(top = 10.dp)
        .onFocusChanged { focused = it.isFocused }
        .border(
            width = if (focused) 3.dp else 0.dp,
            color = if (focused) FocusedBorder else Color.Transparent,
            shape = shape
        )
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) FocusedContainer else Color(0xFF16242E),
            contentColor = if (focused) Color.Black else Color.White
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlayerCover(
                config = config,
                trackId = playbackState.currentTrackId,
                sizeDp = 46.dp,
                pixelSize = ApiUrls.LIST_COVER_SIZE,
                modifier = Modifier
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sonando ahora",
                    fontSize = 13.sp,
                    color = if (focused) Color(0xFF1A1A1A) else FocusedContainer,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${playbackState.title} — ${playbackState.artist}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val status = when {
                playbackState.errorMessage != null -> "Error"
                playbackState.isPlaying -> "Reproduciendo"
                else -> "En pausa"
            }
            Text(
                text = "$status · Volver al reproductor",
                fontSize = 14.sp,
                color = if (focused) Color(0xFF1A1A1A) else MutedText
            )
        }
    }
}

@Composable
private fun TrackRow(
    config: ConnectionConfig,
    track: Track,
    focusRequester: FocusRequester?,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "trackScale")
    val shape = RoundedCornerShape(12.dp)

    var modifier = Modifier
        .fillMaxWidth()
        .onFocusChanged { state ->
            focused = state.isFocused
            if (state.isFocused) onFocused()
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin.Center
        }
        .border(
            width = if (focused) 3.dp else 0.dp,
            color = if (focused) FocusedBorder else Color.Transparent,
            shape = shape
        )
    if (focusRequester != null) {
        modifier = modifier.focusRequester(focusRequester)
    }

    Button(
        onClick = onClick,
        modifier = modifier,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (focused) FocusedContainer else UnfocusedContainer,
            contentColor = if (focused) Color.Black else Color.White
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TrackCover(
                track = track,
                config = config,
                sizeDp = 54.dp,
                pixelSize = ApiUrls.LIST_COVER_SIZE
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.displayTitle,
                    fontSize = 21.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.displayArtist,
                    fontSize = 16.sp,
                    color = if (focused) Color(0xFF1A1A1A) else MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val duration = formatTrackDuration(track.durationSeconds)
            if (duration.isNotEmpty()) {
                Text(
                    text = duration,
                    fontSize = 16.sp,
                    color = if (focused) Color(0xFF1A1A1A) else MutedText
                )
            }
            if (focused) {
                Text(
                    text = "OK",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}
