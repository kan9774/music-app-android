package com.kan9774.musicapp.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.CollectionArtwork
import com.kan9774.musicapp.ui.CollectionDetail
import com.kan9774.musicapp.ui.ErrorBanner
import com.kan9774.musicapp.ui.HOME_ROW_ITEM_LIMIT
import com.kan9774.musicapp.ui.HomeCardModel
import com.kan9774.musicapp.ui.HomeRowKind
import com.kan9774.musicapp.ui.HomeRowModel
import com.kan9774.musicapp.ui.HomeRowsMemory
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.PlaylistCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import com.kan9774.musicapp.ui.buildHomeRows
import kotlinx.coroutines.launch

private fun mobileCountLabel(count: Int): String =
    if (count == 1) "1 tema" else "$count temas"

private fun collectionTypeLabel(kind: HomeRowKind): String = when (kind) {
    HomeRowKind.LIKES -> "Lista"
    HomeRowKind.LISTS -> "Lista"
    HomeRowKind.ALBUMS -> "Álbum"
    HomeRowKind.GENRES -> "Género"
    HomeRowKind.ARTISTS -> "Artista"
}

@Composable
fun MobileHomeScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    onOpenCollection: (CollectionDetail) -> Unit,
    onOpenRowAll: (HomeRowModel) -> Unit,
    onOpenSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var rows by remember {
        mutableStateOf(HomeRowsMemory.get(catalog.tracks, catalog.lists))
    }
    LaunchedEffect(catalog.tracks, catalog.lists) {
        val cached = HomeRowsMemory.get(catalog.tracks, catalog.lists)
        if (cached != null) {
            rows = cached
            return@LaunchedEffect
        }
        val built = buildHomeRows(catalog.tracks, catalog.lists, shuffle = true)
        HomeRowsMemory.put(catalog.tracks, catalog.lists, built)
        rows = built
    }
    LaunchedEffect(catalog.loaded, rows) {
        if (catalog.loaded && rows != null) {
            withFrameNanos { }
            catalog.markCatalogListVisible()
        }
    }

    val emptyLibrary = catalog.tracks.isEmpty()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Music-App",
                color = LocalAccent.current,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.weight(1f))
            MobileIconButton(
                icon = MobileIcon.SETTINGS,
                contentDescription = "Ajustes",
                onClick = onOpenSettings,
                size = 44.dp
            )
        }
        Text(
            text = "Inicio",
            color = MobileText,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)
        )

        when {
            catalog.error != null && emptyLibrary -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ErrorBanner(message = catalog.error.orEmpty())
                    MobilePrimaryButton(
                        text = "Reintentar",
                        onClick = { scope.launch { catalog.refresh() } }
                    )
                }
            }

            (catalog.loading || !catalog.loaded) && emptyLibrary || rows == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = LocalAccent.current)
                }
            }

            else -> {
                val loadedRows = rows.orEmpty()
                loadedRows.forEach { row ->
                    val preview = row.cards.take(HOME_ROW_ITEM_LIMIT)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.title,
                                color = MobileText,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (row.cards.isNotEmpty()) {
                                Text(
                                    text = "ver todos",
                                    color = LocalAccent.current,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenRowAll(row) }
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        if (preview.isEmpty()) {
                            Text(
                                text = "No hay ${row.title.lowercase()}.",
                                color = MobileTextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(preview, key = { it.key }) { card ->
                                    val detail = CollectionDetail(
                                        key = card.key,
                                        title = card.title,
                                        kind = card.kind,
                                        tracks = card.tracks
                                    )
                                    if (card.kind == HomeRowKind.LISTS) {
                                        MobileListCard(
                                            config = config,
                                            card = card,
                                            onClick = { onOpenCollection(detail) },
                                            modifier = Modifier.width(240.dp)
                                        )
                                    } else {
                                        MobileArtworkCard(
                                            config = config,
                                            card = card,
                                            coverSize = 140.dp,
                                            onClick = { onOpenCollection(detail) },
                                            modifier = Modifier.width(140.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(22.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileListCard(
    config: ConnectionConfig,
    card: HomeCardModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MobileSurface)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PlaylistCover(
            config = config,
            tracks = card.tracks,
            sizeDp = 60.dp,
            pixelSize = ApiUrls.LIST_COVER_SIZE,
            cornerRadius = 10.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.title,
                color = MobileText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mobileCountLabel(card.tracks.size),
                color = MobileTextSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MobileArtworkCard(
    config: ConnectionConfig,
    card: HomeCardModel,
    coverSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subtitle = if (card.kind == HomeRowKind.ALBUMS) {
        card.tracks.firstOrNull()?.displayArtist.orEmpty()
    } else {
        mobileCountLabel(card.tracks.size)
    }
    Column(
        modifier = modifier.clickable(onClick = onClick)
    ) {
        CollectionArtwork(
            config = config,
            kind = card.kind,
            tracks = card.tracks,
            sizeDp = coverSize
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = card.title,
            color = MobileText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                color = MobileTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MobileRowAllScreen(
    config: ConnectionConfig,
    row: HomeRowModel,
    onBack: () -> Unit,
    onOpenCollection: (CollectionDetail) -> Unit
) {
    val items = remember(row) { row.cards }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            MobileBackButton(onClick = onBack)
        }
        Text(
            text = "Todos los ${row.title.lowercase()}",
            color = MobileText,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No hay elementos.",
                    color = MobileTextSecondary,
                    fontSize = 15.sp
                )
            }
        } else if (row.kind == HomeRowKind.LISTS) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.key }) { card ->
                    val detail = CollectionDetail(card.key, card.title, card.kind, card.tracks)
                    MobileListCard(
                        config = config,
                        card = card,
                        onClick = { onOpenCollection(detail) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(items, key = { it.key }) { card ->
                    val detail = CollectionDetail(card.key, card.title, card.kind, card.tracks)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        MobileArtworkCard(
                            config = config,
                            card = card,
                            coverSize = maxWidth,
                            onClick = { onOpenCollection(detail) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MobileDetailScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    playback: PlaybackSession,
    detail: CollectionDetail,
    onBack: () -> Unit,
    onPlay: (tracks: List<Track>, selectedTrackId: String?, shuffleAll: Boolean) -> Unit,
    onToggleLike: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {}
) {
    val sourceKey = detailSourceKey(detail.key)
    val playbackState = playback.state
    val isThisActive = isSourceActive(playbackState, sourceKey)
    val showPause = playButtonShowsPause(playbackState, sourceKey)
    val showNowPlaying = showsNowPlaying(playbackState, sourceKey)
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            MobileBackButton(onClick = onBack)
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    CollectionArtwork(
                        config = config,
                        kind = detail.kind,
                        tracks = detail.tracks,
                        sizeDp = 220.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = detail.title,
                            color = MobileText,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = mobileCountLabel(detail.tracks.size),
                            color = MobileTextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.End
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showNowPlaying) {
                            Text(
                                text = "Sonando ahora",
                                color = LocalAccent.current,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        MobileIconButton(
                            icon = TvIcon.SHUFFLE,
                            contentDescription = "Aleatorio",
                            onClick = { onPlay(detail.tracks, null, true) },
                            size = 48.dp,
                            enabled = detail.tracks.isNotEmpty(),
                            tint = MobileText
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(LocalAccent.current)
                                .clickable(enabled = detail.tracks.isNotEmpty()) {
                                    if (isThisActive) {
                                        playback.togglePlayPause()
                                    } else {
                                        onPlay(detail.tracks, detail.tracks.firstOrNull()?.id, false)
                                    }
                                }
                                .semantics {
                                    contentDescription = if (showPause) "Pausar" else "Reproducir"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            TvIconView(
                                icon = if (showPause) TvIcon.PAUSE else TvIcon.PLAY,
                                tint = AppOnAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }
            if (detail.tracks.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = "Este grupo no tiene temas.",
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }
            } else {
                itemsIndexed(detail.tracks, key = { _, track -> track.id }) { index, track ->
                    MobileNumberedTrackRow(
                        number = index + 1,
                        track = track,
                        onClick = { onPlay(detail.tracks, track.id, false) },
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
            }
        }
    }
}
