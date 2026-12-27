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
import androidx.compose.foundation.lazy.LazyListState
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
import com.kan9774.musicapp.catalog.CatalogState
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    focusRequest: FocusRequest?,
    onOpenCollection: (CollectionDetail) -> Unit,
    onOpenGrid: (HomeRowModel) -> Unit
) {
    val requesters = remember { HashMap<String, FocusRequester>() }
    val retryFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<HomeRowModel>?>(null) }
    LaunchedEffect(catalog) {
        rows = buildHomeRows(catalog.tracks, catalog.lists, shuffle = true)
    }
    var focusedKey by remember { mutableStateOf<String?>(null) }

    // Cada fila muestra como máximo HOME_ROW_ITEM_LIMIT elementos más la tarjeta "+".
    val displayedRows = remember(rows) {
        rows?.map { row ->
            row.copy(cards = selectUpToLimit(row.cards) + listOf(plusCard(row.kind)))
        }
    }
    val rowStates = remember { HashMap<HomeRowKind, LazyListState>() }

    // Al enfocar una tarjeta, su fila se desplaza para que quede visible entera.
    LaunchedEffect(focusedKey) {
        val key = focusedKey ?: return@LaunchedEffect
        val row = displayedRows?.firstOrNull { it.cards.any { card -> card.key == key } }
        if (row == null) return@LaunchedEffect
        val index = row.cards.indexOfFirst { it.key == key }
        val state = rowStates[row.kind]
        if (index >= 0 && state != null) {
            scope.launch { state.scrollToItem(index) }
        }
    }

    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Home) {
            val key = target.key
                ?: displayedRows?.flatMap { it.cards }?.firstOrNull()?.key
            val focusKey = key ?: (displayedRows?.firstOrNull()?.cards?.firstOrNull()?.key)
            if (focusKey != null) {
                val requester = requesters.getOrPut(focusKey) { FocusRequester() }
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
        } else if (displayedRows.isNullOrEmpty()) {
            // La biblioteca todavía no está lista: no se construye nada.
        } else {
            displayedRows.forEach { row ->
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
                    val total = rows?.firstOrNull { it.kind == row.kind }?.cards?.size
                        ?: row.cards.size
                    Text(
                        text = when (total) {
                            0 -> "0"
                            1 -> "1 grupo"
                            else -> "$total grupos"
                        },
                        color = AppTextSecondary,
                        fontSize = 13.sp
                    )
                }
                val state = rowStates.getOrPut(row.kind) { LazyListState() }
                LazyRow(
                    state = state,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(row.cards) { card ->
                        val isPlus = card.key == plusCardKey(row.kind)
                        HomeCard(
                            config = config,
                            card = card,
                            requesters = requesters,
                            onOpenCollection = onOpenCollection,
                            onOpenGrid = { onOpenGrid(row) },
                            onFocused = { key -> focusedKey = key }
                        )
                    }
                }
            }
        }
    }
}

private fun countLabel(count: Int): String =
    if (count == 1) "1 tema" else "$count temas"

/** La tarjeta "+" de cada fila: abre la cuadrícula con todos los elementos de la fila. */
fun plusCard(kind: HomeRowKind): HomeCardModel {
    return HomeCardModel(
        key = plusCardKey(kind),
        title = "+",
        tracks = emptyList(),
        kind = kind
    )
}

@Composable
fun HomeCard(
    config: ConnectionConfig,
    card: HomeCardModel,
    requesters: MutableMap<String, FocusRequester>,
    onOpenCollection: (CollectionDetail) -> Unit,
    onOpenGrid: () -> Unit,
    onFocused: (String) -> Unit
) {
    val requester = requesters.getOrPut(card.key) { FocusRequester() }
    TvFocusCard(
        onClick = {
            if (card.key == plusCardKey(card.kind)) {
                onOpenGrid()
            } else {
                onOpenCollection(
                    CollectionDetail(
                        key = card.key,
                        title = card.title,
                        kind = card.kind,
                        tracks = card.tracks
                    )
                )
            }
        },
        focusRequester = requester,
        onFocused = { onFocused(card.key) },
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
