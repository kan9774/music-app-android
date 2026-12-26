package com.kan9774.musicapp.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogGrouping
import com.kan9774.musicapp.catalog.CatalogState
import kotlinx.coroutines.launch

private data class HomeCardData(
    val key: String,
    val title: String,
    val tracks: List<Track>,
    val kind: HomeRowKind
)

private data class HomeRowData(
    val title: String,
    val cards: List<HomeCardData>
)

private fun countLabel(count: Int): String =
    if (count == 1) "1 tema" else "$count temas"

private fun buildHomeRows(catalog: CatalogState): List<HomeRowData> {
    val listCards = catalog.lists.map { list ->
        HomeCardData(
            key = "list:${list.id}",
            title = list.title,
            tracks = list.tracks,
            kind = HomeRowKind.LISTS
        )
    }
    val albumCards = CatalogGrouping.albums(catalog.tracks).map { collection ->
        HomeCardData(
            key = "album:${collection.title}",
            title = collection.title,
            tracks = collection.tracks,
            kind = HomeRowKind.ALBUMS
        )
    }
    val genreCards = CatalogGrouping.genres(catalog.tracks).map { collection ->
        HomeCardData(
            key = "genre:${collection.title}",
            title = collection.title,
            tracks = collection.tracks,
            kind = HomeRowKind.GENRES
        )
    }
    return listOf(
        HomeRowData("Listas", listCards),
        HomeRowData("Álbumes", albumCards),
        HomeRowData("Géneros", genreCards)
    )
}

@Composable
fun HomeScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    focusRequest: FocusRequest?,
    onOpenCollection: (CollectionDetail) -> Unit
) {
    val requesters = remember { HashMap<String, FocusRequester>() }
    val retryFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val rows = remember(catalog) { buildHomeRows(catalog) }

    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Home) {
            val key = target.key
            val focusKey = if (key != null) key else rows.firstOrNull()?.cards?.firstOrNull()?.key
            val requester = focusKey?.let { requesters.getOrPut(it) { FocusRequester() } }
            if (requester != null) {
                requestFocusWhenReady(requester)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (catalog.loading && catalog.tracks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = LocalAccent.current)
            }
        } else if (catalog.error != null && catalog.tracks.isEmpty()) {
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
        } else {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = row.title,
                        color = AppText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (row.cards.isEmpty()) "0" else if (row.cards.size == 1) "1 grupo" else "${row.cards.size} grupos",
                        color = AppTextSecondary,
                        fontSize = 13.sp
                    )
                }
                if (row.cards.isEmpty()) {
                    Text(
                        text = "Todavía no hay ${row.title.lowercase()}.",
                        color = AppTextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 48.dp, vertical = 6.dp)
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(row.cards) { card ->
                            HomeCard(
                                config = config,
                                card = card,
                                requesters = requesters,
                                onOpenCollection = onOpenCollection
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCard(
    config: ConnectionConfig,
    card: HomeCardData,
    requesters: MutableMap<String, FocusRequester>,
    onOpenCollection: (CollectionDetail) -> Unit
) {
    val requester = requesters.getOrPut(card.key) { FocusRequester() }
    var focused by remember(card.key) { mutableStateOf(false) }
    TvFocusCard(
        onClick = {
            onOpenCollection(
                CollectionDetail(
                    key = card.key,
                    title = card.title,
                    kind = card.kind,
                    tracks = card.tracks
                )
            )
        },
        focusRequester = requester,
        onFocused = { focused = true },
        modifier = Modifier.width(if (card.kind == HomeRowKind.LISTS) 220.dp else 150.dp)
    ) { isFocused ->
        when (card.kind) {
            HomeRowKind.LISTS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlaylistCover(
                        config = config,
                        tracks = card.tracks,
                        sizeDp = 56.dp,
                        pixelSize = ApiUrls.LIST_COVER_SIZE
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.title,
                            color = AppText,
                            fontSize = 14.sp,
                            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = countLabel(card.tracks.size),
                            color = AppTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CollectionArtwork(
                        config = config,
                        kind = card.kind,
                        tracks = card.tracks,
                        sizeDp = 150.dp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = card.title,
                        color = AppText,
                        fontSize = 13.sp,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
