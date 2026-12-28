package com.kan9774.musicapp.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.catalog.CatalogState
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    focusRequest: FocusRequest?,
    onOpenCollection: (CollectionDetail) -> Unit,
    onOpenGrid: (HomeRowModel) -> Unit,
    onFocusNowPlaying: () -> Unit,
    onFocusKey: (String) -> Unit
) {
    val requesters = remember { HashMap<String, FocusRequester>() }
    val cardBringIntoView = remember { HashMap<String, BringIntoViewRequester>() }
    val rowMemory = remember { mutableStateMapOf<HomeRowKind, String>() }
    val retryFocus = remember { FocusRequester() }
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

    // Cada fila muestra como máximo HOME_ROW_ITEM_LIMIT elementos más la tarjeta "+".
    // "Tus me gusta" aparece primero en Inicio solo si el servidor anuncia la capacidad.
    val displayedRows = remember(rows, catalog.likesSupported, catalog.likedTracks) {
        rows?.let { base ->
            val mapped = base.map { row ->
                row.copy(cards = selectUpToLimit(row.cards) + listOf(plusCard(row.kind)))
            }
            homeRowsWithLikes(mapped, catalog.likesSupported, catalog.likedTracks)
        }
    }

    LaunchedEffect(focusRequest, displayedRows) {
        val target = focusRequest?.target
        if (target is FocusTarget.Home) {
            val allRows = displayedRows ?: return@LaunchedEffect
            val allKeys = allRows.flatMap { it.cards }.map { it.key }
            val key = target.key?.takeIf { it in allKeys } ?: allKeys.firstOrNull()
            if (key != null) {
                val requester = requesters.getOrPut(key) { FocusRequester() }
                requestFocusWhenReady(requester)
            }
        }
    }

    LaunchedEffect(catalog.error, catalog.tracks.isEmpty()) {
        if (catalog.error != null && catalog.tracks.isEmpty()) {
            requestFocusWhenReady(retryFocus)
        }
    }

    fun moveVertical(fromKind: HomeRowKind, fromKey: String, direction: HomeVerticalDirection) {
        val allRows = displayedRows ?: return
        when (val target = homeVerticalTarget(allRows, fromKind, fromKey, direction, rowMemory)) {
            is HomeMoveTarget.Card -> {
                val requester = requesters.getOrPut(target.key) { FocusRequester() }
                scope.launch { requestFocusWhenReady(requester) }
            }
            HomeMoveTarget.NowPlaying -> onFocusNowPlaying()
            HomeMoveTarget.None -> Unit
        }
    }

    val emptyLibrary = catalog.tracks.isEmpty()
    Column(modifier = Modifier.fillMaxSize()) {
        when {
            catalog.error != null && emptyLibrary -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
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
            }

            (catalog.loading || !catalog.loaded) && emptyLibrary || displayedRows == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = LocalAccent.current)
                }
            }

            else -> {
                val visibleRows = displayedRows.orEmpty()
                // Una sola lista vertical con las tres secciones; al ser pocas filas se
                // mantienen todas compuestas para que el control remoto siempre pueda
                // subir y bajar entre ellas.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // Margen inferior para que la última fila no quede pegada a la barra "Sonando ahora".
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    visibleRows.forEach { row ->
                        val horizontalState = remember(row.kind) { ScrollState(0) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                        ) {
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
                                    text = if (row.kind == HomeRowKind.LIKES) {
                                        countLabel(total)
                                    } else {
                                        when (total) {
                                            0 -> "0"
                                            1 -> "1 grupo"
                                            else -> "$total grupos"
                                        }
                                    },
                                    color = AppTextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            val fullRow = rows?.firstOrNull { it.kind == row.kind } ?: row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(horizontalState),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                row.cards.forEach { card ->
                                    val bringRequester = cardBringIntoView.getOrPut(card.key) {
                                        BringIntoViewRequester()
                                    }
                                    HomeCard(
                                        config = config,
                                        card = card,
                                        requesters = requesters,
                                        onOpenCollection = onOpenCollection,
                                        onOpenGrid = { onOpenGrid(fullRow) },
                                        onFocused = {
                                            rowMemory[card.kind] = card.key
                                            onFocusKey(card.key)
                                            // Un único bringIntoView: desplaza a la vez la fila
                                            // horizontal y la columna vertical, sin doble salto.
                                            scope.launch {
                                                bringRequester.bringIntoView()
                                            }
                                        },
                                        onMoveUp = {
                                            moveVertical(
                                                card.kind,
                                                card.key,
                                                HomeVerticalDirection.UP
                                            )
                                        },
                                        onMoveDown = {
                                            moveVertical(
                                                card.kind,
                                                card.key,
                                                HomeVerticalDirection.DOWN
                                            )
                                        },
                                        modifier = Modifier.bringIntoViewRequester(bringRequester)
                                    )
                                }
                            }
                        }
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
    onFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    val requester = requesters.getOrPut(card.key) { FocusRequester() }
    val isPlus = card.key == plusCardKey(card.kind)
    val navigationModifier = if (onMoveUp != null || onMoveDown != null) {
        Modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                    Key.DirectionUp -> {
                        onMoveUp?.invoke()
                        true
                    }
                    Key.DirectionDown -> {
                        onMoveDown?.invoke()
                        true
                    }
                    else -> false
                }
            } else {
                false
            }
        }
    } else {
        Modifier
    }
    TvFocusCard(
        onClick = {
            if (isPlus) {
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
        modifier = modifier
            .width(
                if (card.kind == HomeRowKind.LISTS || card.kind == HomeRowKind.LIKES) {
                    220.dp
                } else {
                    150.dp
                }
            )
            .then(navigationModifier)
    ) { isFocused ->
        if (isPlus) {
            // La tarjeta "+" no es una lista vacía: no muestra portada ni cantidad de temas.
            if (card.kind == HomeRowKind.LISTS) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "+",
                        color = LocalAccent.current,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            color = LocalAccent.current,
                            fontSize = 56.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "",
                        color = AppText,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            when (card.kind) {
                HomeRowKind.LIKES -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(AppSurface, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            TvIconView(
                                icon = if (card.tracks.isEmpty()) TvIcon.HEART else TvIcon.HEART_FILLED,
                                tint = LocalAccent.current,
                                modifier = Modifier.size(28.dp)
                            )
                        }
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
}
