package com.kan9774.musicapp.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.playback.QueueItem
import com.kan9774.musicapp.playback.QueueLogic
import com.kan9774.musicapp.playback.QueueEntryUi
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.TvIcon

/** Pantalla de cola: tema actual, manuales pendientes y resto del álbum/playlist. */
@Composable
fun MobileQueueScreen(
    entries: List<QueueEntryUi>,
    currentIndex: Int,
    onBack: () -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onMoveIndex: (index: Int, direction: Int) -> Unit
) {
    val accent = LocalAccent.current
    val logicItems = entries.map {
        QueueItem(
            track = Track(id = it.trackId, title = it.title, artist = it.artist),
            isManual = it.isManual
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MobileBackButton(onClick = onBack)
            Text(
                text = "Cola",
                color = MobileText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (entries.size == 1) "1 tema" else "${entries.size} temas",
                color = MobileTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        if (entries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "La cola está vacía.",
                    color = MobileTextSecondary,
                    fontSize = 15.sp
                )
            }
            return@Column
        }

        val upcoming = if (currentIndex in entries.indices) {
            entries.drop(currentIndex + 1)
        } else {
            entries
        }
        val upcomingStart = if (currentIndex in entries.indices) currentIndex + 1 else 0

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (currentIndex in entries.indices) {
                item(key = "current-header") {
                    SectionLabel("Reproduciendo")
                }
                item(key = "current") {
                    val current = entries[currentIndex]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = current.title,
                                color = accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current.artist,
                                color = MobileTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            if (upcoming.isNotEmpty()) {
                item(key = "upcoming-header") {
                    SectionLabel("A continuación")
                }
                itemsIndexed(upcoming, key = { index, _ -> "$upcomingStart-$index-${entries.getOrNull(upcomingStart + index)?.trackId}" }) { offset, entry ->
                    val index = upcomingStart + offset
                    val canUp = QueueLogic.swapTarget(logicItems, currentIndex, index, -1) != null
                    val canDown = QueueLogic.swapTarget(logicItems, currentIndex, index, 1) != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayIndex(index) }
                            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                color = MobileText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (entry.isManual) "${entry.artist} • Agregada a mano" else entry.artist,
                                color = MobileTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        MobileIconButton(
                            icon = TvIcon.UP,
                            contentDescription = "Subir ${entry.title}",
                            onClick = { onMoveIndex(index, -1) },
                            size = 34.dp,
                            enabled = canUp,
                            tint = MobileTextSecondary
                        )
                        MobileIconButton(
                            icon = TvIcon.DOWN,
                            contentDescription = "Bajar ${entry.title}",
                            onClick = { onMoveIndex(index, 1) },
                            size = 34.dp,
                            enabled = canDown,
                            tint = MobileTextSecondary
                        )
                        MobileIconButton(
                            icon = TvIcon.CLOSE,
                            contentDescription = "Quitar ${entry.title}",
                            onClick = { onRemoveIndex(index) },
                            size = 34.dp,
                            tint = MobileTextSecondary
                        )
                    }
                }
            } else if (currentIndex in entries.indices) {
                item(key = "no-upcoming") {
                    Text(
                        text = "No hay más temas en la cola.",
                        color = MobileTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = MobileTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
    )
}
