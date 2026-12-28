package com.kan9774.musicapp.ui.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.data.AppSettingsStore
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.playback.PlaybackUiState
import com.kan9774.musicapp.ui.AccentOption
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.CollectionDetail
import com.kan9774.musicapp.ui.ConnectionScreen
import com.kan9774.musicapp.ui.HomeRowModel
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.PlayerCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import kotlinx.coroutines.launch

enum class MobileTab(val label: String, val icon: TvIcon) {
    HOME("Inicio", TvIcon.HOME),
    SEARCH("Buscar", TvIcon.SEARCH),
    LIBRARY("Biblioteca", TvIcon.LIBRARY)
}

sealed interface MobileRoute {
    data class Detail(
        val detail: CollectionDetail,
        val back: MobileRoute? = null
    ) : MobileRoute
    data class RowAll(val row: HomeRowModel) : MobileRoute
    data object Settings : MobileRoute
}

@Composable
fun MobileMusicAppRoot(playback: PlaybackSession) {
    val context = LocalContext.current
    var connection by remember { mutableStateOf(ConnectionStore.load(context)) }
    var editingConnection by remember { mutableStateOf(connection == null) }
    var accent by remember { mutableStateOf(AppSettingsStore.loadAccent(context)) }

    val catalog = remember(connection) { connection?.let { CatalogState(it) } }

    DisposableEffect(playback) {
        playback.connect()
        onDispose { }
    }

    LaunchedEffect(connection, editingConnection) {
        val current = connection
        val cat = catalog
        if (current != null && !editingConnection && cat != null && !cat.loaded) {
            cat.refresh()
        }
    }

    CompositionLocalProvider(LocalAccent provides accent.color) {
        val current = connection
        when {
            current == null || editingConnection -> {
                if (current != null) {
                    BackHandler { editingConnection = false }
                }
                ConnectionScreen(
                    initial = current,
                    canCancel = current != null,
                    onCancel = { editingConnection = false },
                    onConnected = { config ->
                        val previous = connection
                        ConnectionStore.save(context, config)
                        if (previous != null && previous != config) {
                            playback.clearPlayback()
                        }
                        connection = config
                        editingConnection = false
                    }
                )
            }

            else -> {
                val state = catalog
                if (state != null) {
                    MobileApp(
                        config = current,
                        catalog = state,
                        playback = playback,
                        accent = accent,
                        onAccentChange = { option ->
                            accent = option
                            AppSettingsStore.saveAccent(context, option)
                        },
                        onChangeConnection = { editingConnection = true }
                    )
                }
            }
        }
    }
}

@Composable
fun MobileApp(
    config: ConnectionConfig,
    catalog: CatalogState,
    playback: PlaybackSession,
    accent: AccentOption,
    onAccentChange: (AccentOption) -> Unit,
    onChangeConnection: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tab by remember(config) { mutableStateOf(MobileTab.HOME) }
    var route by remember(config) { mutableStateOf<MobileRoute?>(null) }
    var showPlayer by remember(config) { mutableStateOf(false) }
    val playbackState = playback.state

    fun playFromLibrary(track: Track) {
        playback.playFromLibrary(
            config = config,
            loadedTracks = catalog.tracks,
            selectedTrackId = track.id,
            nextOffset = catalog.tracks.size,
            hasMore = false
        )
    }

    fun playDetail(
        detail: CollectionDetail,
        selectedTrackId: String?,
        shuffleAll: Boolean
    ) {
        playback.playCollection(
            config = config,
            tracks = detail.tracks,
            selectedTrackId = selectedTrackId,
            shuffleAll = shuffleAll
        )
    }

    BackHandler(enabled = showPlayer || route != null || tab != MobileTab.HOME) {
        when {
            showPlayer -> showPlayer = false
            route is MobileRoute.Detail -> route = (route as MobileRoute.Detail).back
            route != null -> route = null
            tab != MobileTab.HOME -> tab = MobileTab.HOME
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            if (showPlayer) {
                MobilePlayerScreen(
                    config = config,
                    playback = playback,
                    onClose = { showPlayer = false }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        val currentRoute = route
                        when {
                            currentRoute is MobileRoute.Detail -> MobileDetailScreen(
                                config = config,
                                detail = currentRoute.detail,
                                onBack = { route = currentRoute.back },
                                onPlay = { tracks, selectedTrackId, shuffleAll ->
                                    playback.playCollection(
                                        config = config,
                                        tracks = tracks,
                                        selectedTrackId = selectedTrackId,
                                        shuffleAll = shuffleAll
                                    )
                                }
                            )

                            currentRoute is MobileRoute.RowAll -> MobileRowAllScreen(
                                config = config,
                                row = currentRoute.row,
                                onBack = { route = null },
                                onOpenCollection = { opened ->
                                    route = MobileRoute.Detail(opened, back = currentRoute)
                                }
                            )

                            currentRoute == MobileRoute.Settings -> MobileSettingsScreen(
                                config = config,
                                accent = accent,
                                onAccentChange = onAccentChange,
                                onChangeConnection = onChangeConnection,
                                onRefreshLibrary = { scope.launch { catalog.refresh() } },
                                onBack = { route = null }
                            )

                            else -> when (tab) {
                                MobileTab.HOME -> MobileHomeScreen(
                                    config = config,
                                    catalog = catalog,
                                    onOpenCollection = { opened ->
                                        route = MobileRoute.Detail(opened)
                                    },
                                    onOpenRowAll = { row ->
                                        route = MobileRoute.RowAll(row)
                                    },
                                    onOpenSettings = { route = MobileRoute.Settings }
                                )

                                MobileTab.SEARCH -> MobileSearchScreen(
                                    config = config,
                                    catalog = catalog,
                                    onPlayTrack = ::playFromLibrary,
                                    onOpenSettings = { route = MobileRoute.Settings }
                                )

                                MobileTab.LIBRARY -> MobileLibraryScreen(
                                    config = config,
                                    catalog = catalog,
                                    onPlayTrack = ::playFromLibrary,
                                    onOpenSettings = { route = MobileRoute.Settings }
                                )
                            }
                        }
                    }

                    if (playbackState.currentTrackId != null) {
                        MobileNowPlayingBar(
                            config = config,
                            state = playbackState,
                            onOpenPlayer = { showPlayer = true },
                            onTogglePlayPause = { playback.togglePlayPause() },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    if (route == null) {
                        MobileBottomBar(
                            selected = tab,
                            onSelect = { tab = it }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileNowPlayingBar(
    config: ConnectionConfig,
    state: PlaybackUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccent.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MobileSurface)
            .clickable(onClick = onOpenPlayer)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PlayerCover(
            config = config,
            trackId = state.currentTrackId,
            sizeDp = 42.dp,
            pixelSize = ApiUrls.LIST_COVER_SIZE
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Sonando ahora",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = "${state.title} • ${state.artist}",
                color = MobileText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        MobileIconButton(
            icon = if (state.isPlaying) TvIcon.PAUSE else TvIcon.PLAY,
            contentDescription = if (state.isPlaying) "Pausar" else "Reproducir",
            onClick = onTogglePlayPause,
            size = 40.dp,
            tint = AppOnAccent,
            background = accent
        )
    }
}

@Composable
private fun MobileBottomBar(
    selected: MobileTab,
    onSelect: (MobileTab) -> Unit
) {
    val accent = LocalAccent.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MobileLine)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MobileTab.entries.forEach { item ->
                val isSelected = item == selected
                val tint = if (isSelected) accent else MobileTextSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(item) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    TvIconView(
                        icon = item.icon,
                        tint = tint,
                        modifier = Modifier.size(23.dp)
                    )
                    Text(
                        text = item.label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
