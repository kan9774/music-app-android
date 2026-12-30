package com.kan9774.musicapp.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogCollection
import com.kan9774.musicapp.catalog.CatalogGrouping
import com.kan9774.musicapp.catalog.CatalogList
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.CollectionArtwork
import com.kan9774.musicapp.ui.CollectionDetail
import com.kan9774.musicapp.ui.ErrorBanner
import com.kan9774.musicapp.ui.HomeRowKind
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.PlaylistCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MobileLibrarySection(val label: String) {
    MUSIC("Música"),
    PLAYLISTS("Playlists"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    DOWNLOADED("Descargado"),
    LIKES("Tus me gusta")
}

private fun countLabel(count: Int): String = if (count == 1) "1 tema" else "$count temas"

/** Cache en memoria de los agrupamientos de Biblioteca por instancia de catálogo. */
private object MobileGroupingCache {
    private var albumsTracks: List<Track>? = null
    private var albumsValue: List<CatalogCollection>? = null
    private var artistsTracks: List<Track>? = null
    private var artistsValue: List<CatalogCollection>? = null

    @Synchronized
    fun albums(tracks: List<Track>): List<CatalogCollection>? =
        if (albumsTracks === tracks) albumsValue else null

    @Synchronized
    fun putAlbums(tracks: List<Track>, value: List<CatalogCollection>) {
        albumsTracks = tracks
        albumsValue = value
    }

    @Synchronized
    fun artists(tracks: List<Track>): List<CatalogCollection>? =
        if (artistsTracks === tracks) artistsValue else null

    @Synchronized
    fun putArtists(tracks: List<Track>, value: List<CatalogCollection>) {
        artistsTracks = tracks
        artistsValue = value
    }
}

/** Secciones visibles de Biblioteca: "Tus me gusta" solo si el servidor lo soporta. */
fun visibleMobileLibrarySections(likesSupported: Boolean): List<MobileLibrarySection> =
    MobileLibrarySection.entries.filter {
        it != MobileLibrarySection.LIKES || likesSupported
    }

@Composable
fun MobileLibraryScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onPlayLikedTrack: (Track) -> Unit,
    onPlayLikes: (selectedTrackId: String?, shuffleAll: Boolean) -> Unit,
    onOpenPlaylist: (Int) -> Unit,
    onOpenCollection: (CollectionDetail) -> Unit,
    onOpenSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val keyboard = LocalSoftwareKeyboardController.current
    var section by remember { mutableStateOf(MobileLibrarySection.MUSIC) }
    var query by remember { mutableStateOf("") }
    val listState = remember(section) { LazyListState() }

    val sections = visibleMobileLibrarySections(catalog.likesSupported)

    LaunchedEffect(section, catalog.likesSupported) {
        if (section == MobileLibrarySection.LIKES && catalog.likesSupported) {
            catalog.refreshLikes()
        }
    }
    LaunchedEffect(catalog.loaded, catalog.tracks, section) {
        if (catalog.loaded && catalog.tracks.isNotEmpty() && section == MobileLibrarySection.MUSIC) {
            withFrameNanos { }
            catalog.markLibraryRowsVisible()
            catalog.markCatalogListVisible()
        }
    }

    val filteredTracks = remember(query, catalog.tracks) {
        if (query.isBlank()) catalog.tracks else filterTracks(catalog.tracks, query)
    }
    val filteredPlaylists = remember(query, catalog.lists) {
        catalog.lists.filter { textMatchesQuery(it.title, query) }
    }
    val filteredLiked = remember(query, catalog.likedTracks) {
        if (query.isBlank()) catalog.likedTracks else filterTracks(catalog.likedTracks, query)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Biblioteca",
                color = MobileText,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            MobileIconButton(
                icon = MobileIcon.SETTINGS,
                contentDescription = "Ajustes",
                onClick = onOpenSettings,
                size = 44.dp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sections.forEach { item ->
                val selected = item == section
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) accent else MobileSurface)
                        .clickable {
                            section = item
                            query = ""
                            keyboard?.hide()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = item.label,
                        color = if (selected) AppOnAccent else MobileText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        if (catalog.offlineNotice) {
            Text(
                text = "Sin conexión · mostrando lo guardado",
                color = MobileTextSecondary,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        if (catalog.loaded && catalog.tracks.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = {
                    Text(
                        text = "Buscar en ${section.label}",
                        color = MobileTextSecondary,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Box(modifier = Modifier.padding(start = 12.dp), contentAlignment = Alignment.Center) {
                        TvIconView(
                            icon = TvIcon.SEARCH,
                            tint = MobileTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        MobileIconButton(
                            icon = TvIcon.CLOSE,
                            contentDescription = "Limpiar búsqueda",
                            onClick = { query = "" },
                            size = 36.dp,
                            tint = MobileTextSecondary
                        )
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MobileText,
                    unfocusedTextColor = MobileText,
                    cursorColor = accent,
                    focusedContainerColor = MobileSurface,
                    unfocusedContainerColor = MobileSurface,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = MobileLine,
                    focusedPlaceholderColor = MobileTextSecondary,
                    unfocusedPlaceholderColor = MobileTextSecondary
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                catalog.loading && catalog.tracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }

                catalog.error != null && catalog.tracks.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        ErrorBanner(message = catalog.error.orEmpty())
                        Spacer(modifier = Modifier.height(14.dp))
                        MobilePrimaryButton(
                            text = "Reintentar",
                            onClick = { scope.launch { catalog.refresh() } }
                        )
                    }
                }

                catalog.loaded && catalog.tracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "La biblioteca de la PC está vacía.",
                            color = MobileTextSecondary,
                            fontSize = 15.sp
                        )
                    }
                }

                section == MobileLibrarySection.MUSIC -> {
                    if (filteredTracks.isEmpty()) {
                        EmptyLibraryMessage("No se encontraron temas en tu biblioteca.")
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(filteredTracks, key = { it.id }) { track ->
                                MobileTrackRow(
                                    config = config,
                                    track = track,
                                    onClick = { onPlayTrack(track) },
                                    liked = track.id in catalog.likedIds,
                                    onToggleLike = if (catalog.likesSupported) {
                                        { onToggleLike(track) }
                                    } else {
                                        null
                                    },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) }
                                )
                            }
                            item(key = "music-count") {
                                Text(
                                    text = countLabel(filteredTracks.size),
                                    color = MobileTextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }

                section == MobileLibrarySection.PLAYLISTS -> {
                    if (catalog.lists.isEmpty()) {
                        EmptyLibraryMessage("Todavía no hay playlists propias.")
                    } else if (filteredPlaylists.isEmpty()) {
                        EmptyLibraryMessage("No se encontraron playlists.")
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(filteredPlaylists, key = { it.id }) { list ->
                                MobilePlaylistRow(
                                    config = config,
                                    list = list,
                                    onClick = { onOpenPlaylist(list.id) }
                                )
                            }
                        }
                    }
                }

                section == MobileLibrarySection.ALBUMS -> {
                    val albums by produceState(
                        initialValue = MobileGroupingCache.albums(catalog.tracks),
                        catalog.tracks
                    ) {
                        if (value == null) {
                            val computed = withContext(Dispatchers.Default) {
                                CatalogGrouping.albums(catalog.tracks)
                            }
                            MobileGroupingCache.putAlbums(catalog.tracks, computed)
                            value = computed
                        }
                    }
                    val loadedAlbums = albums
                    if (loadedAlbums == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accent)
                        }
                    } else {
                        val filteredAlbums = remember(query, loadedAlbums) {
                            loadedAlbums.filter { textMatchesQuery(it.title, query) }
                        }
                        MobileCollectionList(
                            config = config,
                            title = "álbumes",
                            collections = filteredAlbums,
                            kind = HomeRowKind.ALBUMS,
                            listState = listState,
                            onOpenCollection = onOpenCollection
                        )
                    }
                }

                section == MobileLibrarySection.ARTISTS -> {
                    val artists by produceState(
                        initialValue = MobileGroupingCache.artists(catalog.tracks),
                        catalog.tracks
                    ) {
                        if (value == null) {
                            val computed = withContext(Dispatchers.Default) {
                                CatalogGrouping.artists(catalog.tracks)
                            }
                            MobileGroupingCache.putArtists(catalog.tracks, computed)
                            value = computed
                        }
                    }
                    val loadedArtists = artists
                    if (loadedArtists == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accent)
                        }
                    } else {
                        val filteredArtists = remember(query, loadedArtists) {
                            loadedArtists.filter { textMatchesQuery(it.title, query) }
                        }
                        MobileCollectionList(
                            config = config,
                            title = "artistas",
                            collections = filteredArtists,
                            kind = HomeRowKind.ARTISTS,
                            listState = listState,
                            onOpenCollection = onOpenCollection
                        )
                    }
                }

                section == MobileLibrarySection.LIKES -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (catalog.likedTracks.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MobilePrimaryButton(
                                    text = "Reproducir",
                                    onClick = {
                                        val first = filteredLiked.firstOrNull()?.id
                                        if (first != null) onPlayLikes(first, false)
                                    }
                                )
                                MobileSecondaryButton(
                                    text = "Aleatorio",
                                    onClick = { onPlayLikes(null, true) }
                                )
                            }
                        }
                        when {
                            catalog.likesLoading && catalog.likedTracks.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = accent)
                                }
                            }

                            catalog.likesError != null && catalog.likedTracks.isEmpty() -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    ErrorBanner(message = catalog.likesError.orEmpty())
                                    Spacer(modifier = Modifier.height(14.dp))
                                    MobilePrimaryButton(
                                        text = "Reintentar",
                                        onClick = { scope.launch { catalog.refreshLikes() } }
                                    )
                                }
                            }

                            filteredLiked.isEmpty() -> {
                                EmptyLibraryMessage(
                                    if (catalog.likedTracks.isEmpty()) {
                                        "Todavía no te gusta ningún tema."
                                    } else {
                                        "No se encontraron temas en Tus me gusta."
                                    }
                                )
                            }

                            else -> {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 16.dp)
                                ) {
                                    items(filteredLiked, key = { it.id }) { track ->
                                        MobileTrackRow(
                                            config = config,
                                            track = track,
                                            onClick = { onPlayLikedTrack(track) },
                                            liked = true,
                                            onToggleLike = { onToggleLike(track) },
                                            onAddToQueue = { onAddToQueue(track) },
                                            onAddToPlaylist = { onAddToPlaylist(track) }
                                        )
                                    }
                                    item(key = "likes-count") {
                                        Text(
                                            text = countLabel(filteredLiked.size),
                                            color = MobileTextSecondary,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(
                                                horizontal = 16.dp,
                                                vertical = 12.dp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    EmptyLibraryMessage("No hay temas descargados.")
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryMessage(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            color = MobileTextSecondary,
            fontSize = 15.sp,
            modifier = Modifier.padding(24.dp)
        )
    }
}

@Composable
private fun MobilePlaylistRow(
    config: ConnectionConfig,
    list: CatalogList,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PlaylistCover(
            config = config,
            tracks = list.tracks,
            sizeDp = 52.dp,
            pixelSize = ApiUrls.LIST_COVER_SIZE,
            cornerRadius = 8.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = list.title,
                color = MobileText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = countLabel(list.trackCount ?: list.tracks.size),
                color = MobileTextSecondary,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MobileCollectionList(
    config: ConnectionConfig,
    title: String,
    collections: List<CatalogCollection>,
    kind: HomeRowKind,
    listState: LazyListState,
    onOpenCollection: (CollectionDetail) -> Unit
) {
    if (collections.isEmpty()) {
        EmptyLibraryMessage("No se encontraron $title.")
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        items(collections, key = { it.id }) { collection ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onOpenCollection(
                            CollectionDetail(
                                key = "library-${kind.name.lowercase()}:${collection.id}",
                                title = collection.title,
                                kind = kind,
                                tracks = collection.tracks
                            )
                        )
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CollectionArtwork(
                    config = config,
                    kind = kind,
                    tracks = collection.tracks,
                    sizeDp = 52.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = collection.title,
                        color = MobileText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = countLabel(collection.tracks.size),
                        color = MobileTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
