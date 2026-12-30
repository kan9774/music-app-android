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
import androidx.compose.material3.LocalTextStyle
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
import android.widget.Toast
import com.kan9774.musicapp.catalog.CatalogCacheIdentity
import com.kan9774.musicapp.catalog.CatalogDiskStore
import com.kan9774.musicapp.catalog.CatalogList
import com.kan9774.musicapp.catalog.CatalogMemoryCache
import com.kan9774.musicapp.catalog.LibraryProfile
import com.kan9774.musicapp.ui.HomeRowKind
import com.kan9774.musicapp.api.AccessClient
import com.kan9774.musicapp.api.AccessErrorKind
import com.kan9774.musicapp.api.AccessException
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.data.AppSettingsStore
import com.kan9774.musicapp.data.ConnectionStore
import com.kan9774.musicapp.data.LibraryCacheBindingStore
import com.kan9774.musicapp.data.PendingAccessStore
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.playback.PlaybackUiState
import com.kan9774.musicapp.ui.AccentOption
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.CollectionDetail
import com.kan9774.musicapp.ui.ConnectionScreen
import com.kan9774.musicapp.ui.HomeRowModel
import com.kan9774.musicapp.ui.InterFontFamily
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.PlayerCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MobileTab(val label: String, val icon: TvIcon) {
    HOME("Inicio", TvIcon.HOME),
    SEARCH("Buscar", TvIcon.SEARCH),
    LIBRARY("Biblioteca", TvIcon.LIBRARY),
    CREATE("Crear", TvIcon.PLUS)
}

sealed interface MobileRoute {
    data class Detail(
        val detail: CollectionDetail,
        val back: MobileRoute? = null
    ) : MobileRoute
    data class RowAll(val row: HomeRowModel) : MobileRoute
    data class Playlist(
        val listId: Int,
        val startAdding: Boolean = false,
        val back: MobileRoute? = null
    ) : MobileRoute
    data object Settings : MobileRoute
}

@Composable
fun MobileMusicAppRoot(
    playback: PlaybackSession,
    inviteLink: String? = null,
    onInviteConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val initialConnection = remember { ConnectionStore.load(context) }
    val initialBinding = remember {
        initialConnection?.let { LibraryCacheBindingStore.load(context, it) }
    }
    var connection by remember { mutableStateOf(initialConnection) }
    var editingConnection by remember { mutableStateOf(false) }
    var addingDevice by remember { mutableStateOf(false) }
    var accessLink by remember { mutableStateOf<String?>(null) }
    var pendingResume by remember { mutableStateOf(PendingAccessStore.load(context)) }
    var profileIdentity by remember { mutableStateOf(initialBinding) }
    var profileName by remember {
        mutableStateOf(initialBinding?.name?.takeIf { it.isNotBlank() })
    }
    var accent by remember { mutableStateOf(AppSettingsStore.loadAccent(context)) }

    fun diskStoreFor(config: ConnectionConfig, profile: LibraryProfile): CatalogDiskStore =
        CatalogDiskStore(
            context.applicationContext,
            CatalogCacheIdentity(host = config.host, port = config.port, profile = profile)
        )

    val catalog = remember(connection, profileIdentity) {
        val current = connection
        if (current == null) {
            null
        } else {
            val profile = profileIdentity
            CatalogState(
                config = current,
                diskCache = profile?.let { diskStoreFor(current, it) },
                loadCacheAsync = true
            )
        }
    }

    DisposableEffect(playback) {
        playback.connect()
        onDispose { }
    }

    LaunchedEffect(inviteLink) {
        val raw = inviteLink?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            accessLink = raw
            onInviteConsumed()
        }
    }

    LaunchedEffect(connection) {
        val current = connection
        if (current == null) {
            profileIdentity = null
            profileName = null
            return@LaunchedEffect
        }
        try {
            val me = withContext(Dispatchers.IO) {
                AccessClient().fetchProfileMe(current)
            }
            val fetched = LibraryProfile(id = me.profileId, name = me.profileName)
            val previous = profileIdentity
            if (previous != null && previous.key != fetched.key) {
                diskStoreFor(current, previous).clear()
                CatalogMemoryCache.clear()
            }
            LibraryCacheBindingStore.save(context, current, fetched)
            if (previous == null || previous.key != fetched.key) {
                profileIdentity = fetched
            }
            profileName = fetched.name.takeIf { it.isNotBlank() }
        } catch (e: AccessException) {
            if (e.kind == AccessErrorKind.UNAUTHORIZED ||
                e.httpCode == 401 ||
                e.httpCode == 403
            ) {
                val previous = profileIdentity
                if (previous != null) {
                    diskStoreFor(current, previous).clear()
                } else {
                    CatalogDiskStore.clearServer(context, current.host, current.port)
                }
                LibraryCacheBindingStore.clear(context, current)
                CatalogMemoryCache.clear()
                catalog?.revokeAccess()
                profileName = null
            }
        } catch (_: Throwable) {
            // Sin red: se conserva la copia guardada y el aviso discreto.
        }
    }

    LaunchedEffect(
        connection,
        catalog,
        editingConnection,
        addingDevice,
        accessLink,
        pendingResume
    ) {
        val current = connection
        val cat = catalog
        val showAccess = addingDevice || accessLink != null || pendingResume != null
        if (current != null && !editingConnection && !showAccess && cat != null) {
            // La copia en disco ya se muestra al instante; se actualiza por detrás.
            launch { cat.refresh() }
            launch { cat.refreshLikes() }
        }
    }

    LaunchedEffect(catalog?.accessRevoked, connection) {
        val current = connection
        if (catalog?.accessRevoked == true && current != null) {
            LibraryCacheBindingStore.clear(context, current)
            profileName = null
        }
    }

    fun replaceConnection(config: ConnectionConfig, newProfileName: String) {
        val previous = connection
        val previousProfile = profileIdentity ?: previous?.let {
            LibraryCacheBindingStore.load(context, it)
        }
        val profileChanged = profileName != null &&
            newProfileName.isNotBlank() &&
            profileName != newProfileName
        if (previous != null && (previous != config || profileChanged)) {
            if (previousProfile != null) {
                diskStoreFor(previous, previousProfile).clear()
            } else {
                CatalogDiskStore.clearServer(context, previous.host, previous.port)
            }
            LibraryCacheBindingStore.clear(context, previous)
            playback.clearPlayback()
            CatalogMemoryCache.clear()
        }
        ConnectionStore.save(context, config)
        connection = config
        editingConnection = false
        addingDevice = false
        accessLink = null
        pendingResume = null
        if (previous != config) {
            val binding = LibraryCacheBindingStore.load(context, config)
            profileIdentity = binding
            profileName = binding?.name?.takeIf { it.isNotBlank() }
                ?: newProfileName.takeIf { it.isNotBlank() }
        } else {
            profileName = newProfileName.takeIf { it.isNotBlank() } ?: profileName
        }
    }

    CompositionLocalProvider(
        LocalAccent provides accent.color,
        LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = InterFontFamily)
    ) {
        val current = connection
        val showAccess = current == null || addingDevice || accessLink != null || pendingResume != null
        when {
            current == null && !editingConnection -> {
                MobileAccessScreen(
                    initialLink = accessLink,
                    pendingResume = pendingResume,
                    canCancel = false,
                    onCancel = {},
                    onApproved = ::replaceConnection
                )
            }

            showAccess && current != null -> {
                BackHandler {
                    addingDevice = false
                    accessLink = null
                    pendingResume = null
                }
                MobileAccessScreen(
                    initialLink = accessLink,
                    pendingResume = pendingResume,
                    canCancel = true,
                    onCancel = {
                        addingDevice = false
                        accessLink = null
                        pendingResume = null
                    },
                    onApproved = ::replaceConnection
                )
            }

            current != null && editingConnection -> {
                BackHandler { editingConnection = false }
                ConnectionScreen(
                    initial = current,
                    canCancel = true,
                    onCancel = { editingConnection = false },
                    onConnected = { config ->
                        replaceConnection(config, profileName.orEmpty())
                    }
                )
            }

            else -> {
                val state = catalog
                if (state != null && current != null) {
                    MobileApp(
                        config = current,
                        catalog = state,
                        playback = playback,
                        accent = accent,
                        currentProfileName = profileName,
                        onAddDevice = { addingDevice = true },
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
    currentProfileName: String?,
    onAddDevice: () -> Unit,
    onAccentChange: (AccentOption) -> Unit,
    onChangeConnection: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var tab by remember(config) { mutableStateOf(MobileTab.HOME) }
    var route by remember(config) { mutableStateOf<MobileRoute?>(null) }
    var showPlayer by remember(config) { mutableStateOf(false) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    val playbackState = playback.state

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun addToQueue(track: Track) {
        playback.addToQueue(config, track)
        toast("Agregado a la cola")
    }

    fun toggleLike(track: Track) {
        scope.launch {
            catalog.toggleLike(track)?.let { message -> toast(message) }
        }
    }

    fun openCollectionOrPlaylist(opened: CollectionDetail): MobileRoute {
        if (opened.kind == HomeRowKind.LISTS) {
            val id = opened.key.removePrefix("list:").toIntOrNull()
            if (id != null && catalog.listById(id) != null) {
                return MobileRoute.Playlist(listId = id)
            }
        }
        return MobileRoute.Detail(opened)
    }

    fun playFromLibrary(track: Track) {
        playback.playFromLibrary(
            config = config,
            loadedTracks = catalog.tracks,
            selectedTrackId = track.id,
            nextOffset = catalog.tracks.size,
            hasMore = false,
            sourceKey = "library"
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
            route is MobileRoute.Playlist -> route = (route as MobileRoute.Playlist).back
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
                    onClose = { showPlayer = false },
                    likesSupported = catalog.likesSupported,
                    liked = playbackState.currentTrackId?.let { it in catalog.likedIds } == true,
                    onToggleLike = ::toggleLike,
                    onAddToQueue = ::addToQueue,
                    onAddToPlaylist = { addToPlaylistTrack = it }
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
                            currentRoute is MobileRoute.Detail -> {
                                val sourceKey = detailSourceKey(currentRoute.detail.key)
                                MobileDetailScreen(
                                    config = config,
                                    catalog = catalog,
                                    playback = playback,
                                    detail = currentRoute.detail,
                                    onBack = { route = currentRoute.back },
                                    onPlay = { tracks, selectedTrackId, shuffleAll ->
                                        playback.playCollection(
                                            config = config,
                                            tracks = tracks,
                                            selectedTrackId = selectedTrackId,
                                            shuffleAll = shuffleAll,
                                            sourceKey = sourceKey
                                        )
                                    },
                                    onToggleLike = ::toggleLike,
                                    onAddToQueue = ::addToQueue,
                                    onAddToPlaylist = { addToPlaylistTrack = it }
                                )
                            }

                            currentRoute is MobileRoute.Playlist -> {
                                val sourceKey = playlistSourceKey(currentRoute.listId)
                                MobilePlaylistScreen(
                                    config = config,
                                    catalog = catalog,
                                    playback = playback,
                                    listId = currentRoute.listId,
                                    startAdding = currentRoute.startAdding,
                                    onBack = { route = currentRoute.back },
                                    onPlayTrack = { list: CatalogList, track: Track ->
                                        playback.playCollection(
                                            config = config,
                                            tracks = list.tracks,
                                            selectedTrackId = track.id,
                                            shuffleAll = false,
                                            sourceKey = sourceKey
                                        )
                                    },
                                    onPlayAll = { list: CatalogList ->
                                        playback.playCollection(
                                            config = config,
                                            tracks = list.tracks,
                                            selectedTrackId = list.tracks.firstOrNull()?.id,
                                            shuffleAll = false,
                                            sourceKey = sourceKey
                                        )
                                    },
                                    onPlayShuffle = { list: CatalogList ->
                                        playback.playCollection(
                                            config = config,
                                            tracks = list.tracks,
                                            selectedTrackId = null,
                                            shuffleAll = true,
                                            sourceKey = sourceKey
                                        )
                                    },
                                    onAddToQueue = ::addToQueue,
                                    onAddToPlaylist = { addToPlaylistTrack = it },
                                    onToggleLike = ::toggleLike
                                )
                            }

                            currentRoute is MobileRoute.RowAll -> MobileRowAllScreen(
                                config = config,
                                row = currentRoute.row,
                                onBack = { route = null },
                                onOpenCollection = { opened ->
                                    route = openCollectionOrPlaylist(opened).let { target ->
                                        when (target) {
                                            is MobileRoute.Playlist -> target.copy(back = currentRoute)
                                            is MobileRoute.Detail -> target.copy(back = currentRoute)
                                            else -> target
                                        }
                                    }
                                }
                            )

                            currentRoute == MobileRoute.Settings -> MobileSettingsScreen(
                                config = config,
                                accent = accent,
                                currentProfileName = currentProfileName,
                                diagnostics = catalog.diagnostics,
                                onAddDevice = onAddDevice,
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
                                        route = openCollectionOrPlaylist(opened)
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
                                    onAddToQueue = ::addToQueue,
                                    onAddToPlaylist = { addToPlaylistTrack = it },
                                    onToggleLike = ::toggleLike,
                                    onOpenSettings = { route = MobileRoute.Settings }
                                )

                                MobileTab.LIBRARY -> MobileLibraryScreen(
                                    config = config,
                                    catalog = catalog,
                                    onPlayTrack = ::playFromLibrary,
                                    onAddToQueue = ::addToQueue,
                                    onAddToPlaylist = { addToPlaylistTrack = it },
                                    onToggleLike = ::toggleLike,
                                    onPlayLikedTrack = { track ->
                                        playback.playCollection(
                                            config = config,
                                            tracks = catalog.likedTracks,
                                            selectedTrackId = track.id,
                                            shuffleAll = false,
                                            sourceKey = "likes"
                                        )
                                    },
                                    onPlayLikes = { selectedTrackId, shuffleAll ->
                                        playback.playCollection(
                                            config = config,
                                            tracks = catalog.likedTracks,
                                            selectedTrackId = selectedTrackId,
                                            shuffleAll = shuffleAll,
                                            sourceKey = "likes"
                                        )
                                    },
                                    onOpenPlaylist = { id -> route = MobileRoute.Playlist(id) },
                                    onOpenCollection = { opened ->
                                        route = openCollectionOrPlaylist(opened)
                                    },
                                    onOpenSettings = { route = MobileRoute.Settings }
                                )

                                MobileTab.CREATE -> MobileCreateScreen(
                                    catalog = catalog,
                                    onCreated = { id ->
                                        tab = MobileTab.LIBRARY
                                        route = MobileRoute.Playlist(listId = id, startAdding = true)
                                    }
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
                            onSelect = { nextTab ->
                                if (nextTab == MobileTab.LIBRARY && tab != MobileTab.LIBRARY) {
                                    catalog.markLibraryEntry()
                                }
                                tab = nextTab
                            }
                        )
                    }
                }
            }
        }

        addToPlaylistTrack?.let { track ->
            AddToPlaylistDialog(
                catalog = catalog,
                track = track,
                onDismiss = { addToPlaylistTrack = null },
                onAdded = { listTitle ->
                    addToPlaylistTrack = null
                    toast("Agregado a $listTitle")
                }
            )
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
                val tint = if (isSelected) MobileText else MobileTextSecondary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { onSelect(item) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    MobileTabIcon(
                        tab = item,
                        selected = isSelected,
                        tint = tint,
                        modifier = Modifier.size(26.dp)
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
