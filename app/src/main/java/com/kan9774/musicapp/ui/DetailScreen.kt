package com.kan9774.musicapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.Track

private fun countLabel(count: Int): String =
    if (count == 1) "1 tema" else "$count temas"

@Composable
fun DetailScreen(
    config: ConnectionConfig,
    detail: CollectionDetail,
    focusRequest: FocusRequest?,
    onBack: () -> Unit,
    onPlay: (tracks: List<Track>, selectedTrackId: String?, shuffleAll: Boolean) -> Unit
) {
    val requesters = remember { HashMap<String, FocusRequester>() }
    val backRequester = remember { FocusRequester() }
    val playRequester = remember { FocusRequester() }
    val shuffleRequester = remember { FocusRequester() }
    var selected by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(focusRequest) {
        val target = focusRequest?.target
        if (target is FocusTarget.Detail) {
            requestFocusWhenReady(backRequester)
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
            Column {
                Text(
                    text = detail.title,
                    color = AppText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = countLabel(detail.tracks.size),
                    color = AppTextSecondary,
                    fontSize = 13.sp
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            CollectionArtwork(
                config = config,
                kind = detail.kind,
                tracks = detail.tracks,
                sizeDp = 150.dp
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TvButton(
                text = "Reproducir",
                onClick = {
                    val selectedId = selected ?: detail.tracks.firstOrNull()?.id
                    onPlay(detail.tracks, selectedId, false)
                },
                focusRequester = playRequester
            )
            TvButton(
                text = "Aleatorio",
                onClick = { onPlay(detail.tracks, null, true) },
                focusRequester = shuffleRequester
            )
        }
        if (detail.tracks.isEmpty()) {
            Text(
                text = "Este grupo no tiene temas.",
                color = AppTextSecondary,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 16.dp)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(detail.tracks) { track ->
                    val requester = requesters.getOrPut(track.id) { FocusRequester() }
                    TrackRow(
                        config = config,
                        track = track,
                        focusRequester = requester,
                        onFocused = { selected = track.id },
                        onClick = { selected = track.id }
                    )
                }
            }
        }
    }
}
