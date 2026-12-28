package com.kan9774.musicapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ConnectionConfig

/**
 * Pantalla en cuadrícula con todos los elementos de una fila de Inicio.
 * Solo se dibujan los elementos visibles (LazyVerticalGrid) y "Atrás" vuelve
 * a la tarjeta "+" de la fila.
 */
@Composable
fun HomeGridScreen(
    config: ConnectionConfig,
    row: HomeRowModel,
    focusRequest: FocusRequest?,
    onBack: () -> Unit,
    onOpenCollection: (CollectionDetail) -> Unit,
    onFocusKey: (String) -> Unit = {}
) {
    val requesters = remember { HashMap<String, FocusRequester>() }
    val backRequester = remember { FocusRequester() }
    val gridState = remember { LazyGridState() }
    val items = remember(row) { row.cards.filter { it.key != plusCardKey(it.kind) } }

    LaunchedEffect(focusRequest, items) {
        val target = focusRequest?.target
        if (target is FocusTarget.Grid) {
            val key = gridInitialFocusKey(items, target.key)
            if (key != null) {
                val index = items.indexOfFirst { it.key == key }
                if (target.key != null && index > 0) {
                    gridState.scrollToItem(index)
                }
                val requester = requesters.getOrPut(key) { FocusRequester() }
                requestFocusWhenReady(requester)
            } else {
                requestFocusWhenReady(backRequester)
            }
        }
    }

    BackHandler { onBack() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TvIconButton(
                icon = TvIcon.BACK,
                contentDescription = "Atrás",
                onClick = onBack,
                focusRequester = backRequester,
                size = 48.dp
            )
            Text(
                text = "Todos los ${row.title.lowercase()}",
                color = AppText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(10.dp)
        ) {
            itemsIndexed(items, key = { _, card -> card.key }) { _, card ->
                HomeCard(
                    config = config,
                    card = card,
                    requesters = requesters,
                    onOpenCollection = onOpenCollection,
                    onOpenGrid = { },
                    onFocused = { onFocusKey(card.key) }
                )
            }
        }
    }
}
