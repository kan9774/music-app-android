package com.kan9774.musicapp.ui.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.ListWriteException
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogList
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.playback.PlaybackSession
import com.kan9774.musicapp.ui.AppError
import com.kan9774.musicapp.ui.AppOnAccent
import com.kan9774.musicapp.ui.ErrorBanner
import com.kan9774.musicapp.ui.LocalAccent
import com.kan9774.musicapp.ui.PlaylistCover
import com.kan9774.musicapp.ui.TvIcon
import com.kan9774.musicapp.ui.TvIconView
import com.kan9774.musicapp.ui.formatTrackDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class PendingUndo(val track: Track, val index: Int)

private fun writeErrorMessage(error: Throwable): String = when (error) {
    is ListWriteException -> error.message ?: "No se pudo completar la acción."
    else -> "No se pudo conectar al servidor. Verificá que la PC esté encendida y Tailscale conectado."
}

@Composable
fun MobilePlaylistScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    playback: PlaybackSession,
    listId: Int,
    startAdding: Boolean,
    onBack: () -> Unit,
    onPlayTrack: (CatalogList, Track) -> Unit,
    onPlayAll: (CatalogList) -> Unit,
    onPlayShuffle: (CatalogList) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleLike: (Track) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val list = catalog.listById(listId)
    val sourceKey = playlistSourceKey(listId)
    val playbackState = playback.state
    val isThisActive = isSourceActive(playbackState, sourceKey)
    val showPause = playButtonShowsPause(playbackState, sourceKey)
    val showNowPlaying = showsNowPlaying(playbackState, sourceKey)
    var adding by remember(listId) { mutableStateOf(startAdding) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var pendingUndo by remember(listId) { mutableStateOf<PendingUndo?>(null) }
    var undoBusy by remember { mutableStateOf(false) }

    LaunchedEffect(pendingUndo) {
        val current = pendingUndo ?: return@LaunchedEffect
        delay(6_000)
        if (pendingUndo == current) pendingUndo = null
    }

    BackHandler(enabled = adding) { adding = false }

    if (adding) {
        MobileAddTracksScreen(
            config = config,
            catalog = catalog,
            list = list,
            onDone = { result ->
                adding = false
                result.onSuccess { added ->
                    message = if (added == 0) {
                        "Los temas elegidos ya estaban en la playlist."
                    } else if (added == 1) {
                        "Se agregó 1 tema."
                    } else {
                        "Se agregaron $added temas."
                    }
                    catalog.listById(listId)?.tracks?.let {
                        playback.syncCollectionQueue(config, sourceKey, it)
                    }
                }.onFailure { actionError = writeErrorMessage(it) }
            },
            onCancel = { adding = false }
        )
        return
    }

    if (list == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                MobileBackButton(onClick = onBack)
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "La playlist ya no existe.",
                    color = MobileTextSecondary,
                    fontSize = 15.sp
                )
            }
        }
        return
    }

    val canEdit = list.canEdit

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MobileBackButton(onClick = onBack)
            Spacer(modifier = Modifier.weight(1f))
            if (canEdit) {
                Box {
                    MobileIconButton(
                        icon = TvIcon.MORE,
                        contentDescription = "Opciones de la playlist",
                        onClick = { menuExpanded = true },
                        size = 42.dp
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(text = "Agregar tema", color = MobileText, fontSize = 15.sp) },
                            leadingIcon = {
                                TvIconView(icon = TvIcon.PLUS, tint = MobileText, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuExpanded = false
                                actionError = null
                                message = null
                                adding = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (list.sharedReadonly) "Dejar de compartir" else "Compartir",
                                    color = MobileText,
                                    fontSize = 15.sp
                                )
                            },
                            leadingIcon = {
                                TvIconView(icon = TvIcon.SHARE, tint = MobileText, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuExpanded = false
                                if (!busy) {
                                    busy = true
                                    actionError = null
                                    message = null
                                    scope.launch {
                                        runCatching {
                                            catalog.setListShared(listId, !list.sharedReadonly)
                                        }.onSuccess {
                                            message = if (list.sharedReadonly) {
                                                "Se dejó de compartir."
                                            } else {
                                                "Se compartió en solo lectura."
                                            }
                                        }.onFailure { actionError = writeErrorMessage(it) }
                                        busy = false
                                    }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(text = "Editar", color = MobileText, fontSize = 15.sp) },
                            onClick = {
                                menuExpanded = false
                                renaming = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(text = "Eliminar playlist", color = AppError, fontSize = 15.sp) },
                            leadingIcon = {
                                TvIconView(icon = TvIcon.TRASH, tint = AppError, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuExpanded = false
                                deleting = true
                            }
                        )
                    }
                }
            }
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
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PlaylistCover(
                            config = config,
                            tracks = list.tracks,
                            sizeDp = 180.dp,
                            pixelSize = ApiUrls.LIST_COVER_SIZE,
                            cornerRadius = 12.dp
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = list.title,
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
                            text = if (list.tracks.size == 1) "1 tema" else "${list.tracks.size} temas",
                            color = MobileTextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.End
                        )
                    }
                    if (!canEdit) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Compartida · solo lectura",
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (list.sharedReadonly) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Compartida en solo lectura",
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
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
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        MobileIconButton(
                            icon = TvIcon.SHUFFLE,
                            contentDescription = "Aleatorio",
                            onClick = { onPlayShuffle(list) },
                            size = 48.dp,
                            enabled = list.tracks.isNotEmpty() && !busy,
                            tint = MobileText
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .clickable(enabled = list.tracks.isNotEmpty() && !busy) {
                                    if (isThisActive) playback.togglePlayPause() else onPlayAll(list)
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
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            actionError?.let { error ->
                item(key = "error") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        ErrorBanner(message = error)
                    }
                }
            }
            message?.let { text ->
                item(key = "message") {
                    Text(
                        text = text,
                        color = MobileTextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            if (list.tracks.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = if (canEdit) {
                            "Esta playlist todavía no tiene temas. Usá \"Agregar tema\" en el menú ⋯ de arriba."
                        } else {
                            "Esta playlist compartida todavía no tiene temas."
                        },
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
                    )
                }
            } else {
                itemsIndexed(list.tracks, key = { _, track -> track.id }) { index, track ->
                    PlaylistTrackRow(
                        number = index + 1,
                        trackCount = list.tracks.size,
                        track = track,
                        canEdit = canEdit && !busy,
                        onPlay = { onPlayTrack(list, track) },
                        onReorder = { from, to ->
                            val ids = moveTrackIds(list.tracks.map { it.id }, from, to)
                            if (ids != list.tracks.map { it.id }) {
                                busy = true
                                actionError = null
                                message = null
                                pendingUndo = null
                                scope.launch {
                                    runCatching { catalog.reorderListTracks(listId, ids) }
                                        .onSuccess {
                                            catalog.listById(listId)?.tracks?.let {
                                                playback.syncCollectionQueue(config, sourceKey, it)
                                            }
                                        }
                                        .onFailure { actionError = writeErrorMessage(it) }
                                    busy = false
                                }
                            }
                        },
                        onRemove = {
                            if (!busy) {
                                busy = true
                                actionError = null
                                message = null
                                val removedIndex = list.tracks.indexOfFirst { it.id == track.id }
                                    .coerceAtLeast(0)
                                scope.launch {
                                    runCatching { catalog.removeTrackFromList(listId, track.id) }
                                        .onSuccess {
                                            pendingUndo = PendingUndo(track, removedIndex)
                                            catalog.listById(listId)?.tracks?.let {
                                                playback.syncCollectionQueue(config, sourceKey, it)
                                            }
                                        }
                                        .onFailure { actionError = writeErrorMessage(it) }
                                    busy = false
                                }
                            }
                        },
                        liked = track.id in catalog.likedIds,
                        onToggleLike = if (catalog.likesSupported) {
                            { onToggleLike(track) }
                        } else {
                            null
                        }
                    )
                    if (index < list.tracks.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(1.dp)
                                .background(MobileLine)
                        )
                    }
                }
            }
        }

        pendingUndo?.let { pending ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MobileSurface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Se quitó \"${pending.track.displayTitle}\"",
                    color = MobileText,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Deshacer",
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !undoBusy) {
                            if (!undoBusy) {
                                undoBusy = true
                                actionError = null
                                message = null
                                val target = pending
                                scope.launch {
                                    runCatching {
                                        catalog.restoreTrackToList(
                                            listId,
                                            target.track.id,
                                            target.index
                                        )
                                    }.onSuccess {
                                        pendingUndo = null
                                        catalog.listById(listId)?.tracks?.let {
                                            playback.syncCollectionQueue(config, sourceKey, it)
                                        }
                                        message = "Se restauró el tema en su posición."
                                    }.onFailure {
                                        actionError = writeErrorMessage(it)
                                    }
                                    undoBusy = false
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (renaming && canEdit) {
        RenamePlaylistDialog(
            initialName = list.title,
            onDismiss = { renaming = false },
            onConfirm = { newName ->
                busy = true
                actionError = null
                scope.launch {
                    runCatching { catalog.renameList(listId, newName) }
                        .onSuccess { renaming = false; message = "Playlist renombrada." }
                        .onFailure { actionError = writeErrorMessage(it); renaming = false }
                    busy = false
                }
            }
        )
    }

    if (deleting && canEdit) {
        Dialog(onDismissRequest = { deleting = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MobileSurface)
                    .padding(20.dp)
            ) {
                Text(
                    text = "¿Eliminar \"${list.title}\"?",
                    color = MobileText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "La playlist se borra de la PC. Los temas no se eliminan de la biblioteca.",
                    color = MobileTextSecondary,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cancelar",
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !busy) { deleting = false }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (busy) "Eliminando…" else "Eliminar",
                        color = AppError,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !busy) {
                                busy = true
                                scope.launch {
                                    runCatching { catalog.deleteList(listId) }
                                        .onSuccess { deleting = false; onBack() }
                                        .onFailure {
                                            actionError = writeErrorMessage(it)
                                            deleting = false
                                        }
                                    busy = false
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

}

@Composable
private fun PlaylistTrackRow(
    number: Int,
    trackCount: Int,
    track: Track,
    canEdit: Boolean,
    onPlay: () -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
    onRemove: () -> Unit,
    liked: Boolean = false,
    onToggleLike: (() -> Unit)? = null
) {
    val density = LocalDensity.current
    val rowHeightPx = with(density) { 60.dp.toPx() }
    val removeThresholdPx = with(density) { 88.dp.toPx() }
    var swipeOffset by remember(track.id) { mutableFloatStateOf(0f) }
    var dragOffset by remember(track.id) { mutableFloatStateOf(0f) }
    var dragging by remember(track.id) { mutableStateOf(false) }
    val fromIndex = number - 1

    val swipeModifier = if (canEdit) {
        Modifier.pointerInput(track.id, canEdit) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    swipeOffset = (swipeOffset + dragAmount).coerceIn(-rowHeightPx * 3f, 0f)
                },
                onDragEnd = {
                    val shouldRemove = swipeOffset <= -removeThresholdPx
                    swipeOffset = 0f
                    if (shouldRemove) onRemove()
                },
                onDragCancel = { swipeOffset = 0f }
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .then(swipeModifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .graphicsLayer {
                    translationX = swipeOffset
                    translationY = if (dragging) dragOffset else 0f
                }
                .zIndex(if (dragging) 1f else 0f)
                .clickable(onClick = onPlay)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = number.toString(),
                color = MobileTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.displayTitle,
                    color = MobileText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val duration = formatTrackDuration(track.durationSeconds)
                Text(
                    text = if (duration.isEmpty()) track.displayArtist else "${track.displayArtist} • $duration",
                    color = MobileTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onToggleLike != null) {
                MobileLikeButton(
                    track = track,
                    liked = liked,
                    onClick = onToggleLike,
                    size = 36.dp
                )
            }
            if (canEdit) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .pointerInput(track.id, fromIndex, trackCount) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = true
                                    dragOffset = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                },
                                onDragEnd = {
                                    val target = (fromIndex + (dragOffset / rowHeightPx).roundToInt())
                                        .coerceIn(0, (trackCount - 1).coerceAtLeast(0))
                                    dragging = false
                                    dragOffset = 0f
                                    if (target != fromIndex) onReorder(fromIndex, target)
                                },
                                onDragCancel = {
                                    dragging = false
                                    dragOffset = 0f
                                }
                            )
                        }
                        .semantics { contentDescription = "Reordenar ${track.displayTitle}" },
                    contentAlignment = Alignment.Center
                ) {
                    TvIconView(
                        icon = TvIcon.DRAG,
                        tint = MobileTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RenamePlaylistDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    val accent = LocalAccent.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MobileSurface)
                .padding(20.dp)
        ) {
            Text(
                text = "Editar playlist",
                color = MobileText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(text = "Nombre", color = MobileTextSecondary) },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MobileText,
                    unfocusedTextColor = MobileText,
                    cursorColor = accent,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = MobileLine,
                    focusedPlaceholderColor = MobileTextSecondary,
                    unfocusedPlaceholderColor = MobileTextSecondary
                )
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "Cancelar",
                    color = MobileTextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Guardar",
                    color = accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = name.isNotBlank()) { onConfirm(name.trim()) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/** Selector de temas por búsqueda para agregar a una playlist. */
@Composable
fun MobileAddTracksScreen(
    config: ConnectionConfig,
    catalog: CatalogState,
    list: CatalogList?,
    onDone: (Result<Int>) -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    val keyboard = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val existing = remember(list?.tracks) { list?.tracks?.mapTo(HashSet()) { it.id } ?: emptySet() }
    val results = remember(query, catalog.tracks) {
        val filtered = if (query.isBlank()) catalog.tracks else filterTracks(catalog.tracks, query)
        filtered
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MobileIconButton(
                icon = TvIcon.CLOSE,
                contentDescription = "Cancelar",
                onClick = onCancel,
                size = 42.dp
            )
            Text(
                text = "Agregar temas",
                color = MobileText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (saving) "Agregando…" else "Agregar (${selected.size})",
                color = if (selected.isEmpty() || saving) MobileTextSecondary else accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = selected.isNotEmpty() && !saving && list != null) {
                        val currentList = list ?: return@clickable
                        saving = true
                        error = null
                        scope.launch {
                            runCatching {
                                catalog.addTracksToList(currentList.id, selected.toList())
                                selected.size
                            }.onSuccess { added ->
                                onDone(Result.success(added))
                            }.onFailure {
                                error = writeErrorMessage(it)
                                saving = false
                            }
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            )
        }
        if (list != null) {
            Text(
                text = "Para: ${list.title}",
                color = MobileTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text(text = "Buscar tema, artista o álbum", color = MobileTextSecondary, fontSize = 14.sp) },
            leadingIcon = {
                Box(modifier = Modifier.padding(start = 12.dp), contentAlignment = Alignment.Center) {
                    TvIconView(icon = TvIcon.SEARCH, tint = MobileTextSecondary, modifier = Modifier.size(18.dp))
                }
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
        Spacer(modifier = Modifier.height(8.dp))
        error?.let { text ->
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                ErrorBanner(message = text)
            }
        }
        if (results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (query.isBlank()) "No hay temas en la biblioteca." else "No se encontraron temas.",
                    color = MobileTextSecondary,
                    fontSize = 15.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(results, key = { it.id }) { track ->
                    val isSelected = track.id in selected
                    val already = track.id in existing
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !already) {
                                selected = if (isSelected) selected - track.id else selected + track.id
                            }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected || already,
                            onCheckedChange = null,
                            enabled = !already,
                            colors = CheckboxDefaults.colors(checkedColor = accent, disabledCheckedColor = MobileTextSecondary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.displayTitle,
                                color = if (already) MobileTextSecondary else MobileText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (already) "${track.displayArtist} • Ya está en la playlist" else track.displayArtist,
                                color = MobileTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val duration = formatTrackDuration(track.durationSeconds)
                        if (duration.isNotEmpty()) {
                            Text(
                                text = duration,
                                color = MobileTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MobileCreateScreen(
    catalog: CatalogState,
    onCreated: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var showDialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Crear",
            color = MobileText,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MobileSurface)
                .border(1.dp, MobileLine, RoundedCornerShape(14.dp))
                .clickable { showDialog = true }
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    TvIconView(icon = TvIcon.PLUS, tint = AppOnAccent, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = "Crear playlist",
                    color = MobileText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Poné un nombre y después elegí los temas de tu biblioteca.",
                color = MobileTextSecondary,
                fontSize = 13.sp
            )
        }
    }

    if (showDialog) {
        CreatePlaylistDialog(
            onDismiss = { showDialog = false },
            onCreate = { name, onError ->
                scope.launch {
                    runCatching { catalog.createList(name) }
                        .onSuccess { created ->
                            showDialog = false
                            onCreated(created.id)
                        }
                        .onFailure { onError(writeErrorMessage(it)) }
                }
            }
        )
    }
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String, (String) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val accent = LocalAccent.current
    Dialog(
        onDismissRequest = { if (!creating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MobileSurface)
                .padding(20.dp)
        ) {
            Text(
                text = "Crear playlist",
                color = MobileText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                singleLine = true,
                placeholder = { Text(text = "Nombre de la playlist", color = MobileTextSecondary) },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MobileText,
                    unfocusedTextColor = MobileText,
                    cursorColor = accent,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = MobileLine,
                    focusedPlaceholderColor = MobileTextSecondary,
                    unfocusedPlaceholderColor = MobileTextSecondary
                )
            )
            error?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = it, color = AppError, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cancelar",
                    color = MobileTextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !creating) { onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (creating) "Creando…" else "Crear",
                    color = if (name.isBlank() || creating) MobileTextSecondary else accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = name.isNotBlank() && !creating) {
                            creating = true
                            error = null
                            onCreate(name.trim()) { message ->
                                error = message
                                creating = false
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/** Hoja "Agregar a playlist" que se abre desde el menú ⋯ de cualquier tema. */
@Composable
fun AddToPlaylistDialog(
    catalog: CatalogState,
    track: Track,
    onDismiss: () -> Unit,
    onAdded: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val accent = LocalAccent.current
    var error by remember { mutableStateOf<String?>(null) }
    var addingTo by remember { mutableStateOf<Int?>(null) }
    var creatingNew by remember { mutableStateOf(false) }
    var createdListId by remember { mutableStateOf<Int?>(null) }
    var createdListName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MobileSurface)
                .padding(18.dp)
        ) {
            Text(
                text = "Agregar a playlist",
                color = MobileText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = track.displayTitle,
                color = MobileTextSecondary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(12.dp))
            error?.let {
                Text(text = it, color = AppError, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (creatingNew) {
                var name by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    singleLine = true,
                    placeholder = { Text(text = "Nombre de la nueva playlist", color = MobileTextSecondary) },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MobileText,
                        unfocusedTextColor = MobileText,
                        cursorColor = accent,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = MobileLine,
                        focusedPlaceholderColor = MobileTextSecondary,
                        unfocusedPlaceholderColor = MobileTextSecondary
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Volver",
                        color = MobileTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !busy) {
                                creatingNew = false
                                createdListId = null
                                createdListName = ""
                                error = null
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (busy) "Creando…" else "Crear y agregar",
                        color = if (name.isBlank() || busy) MobileTextSecondary else accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = name.isNotBlank() && !busy) {
                                busy = true
                                error = null
                                scope.launch {
                                    runCatching {
                                        val targetId = createdListId ?: catalog.createList(name.trim())
                                            .also {
                                                createdListId = it.id
                                                createdListName = it.displayName
                                            }.id
                                        catalog.addTracksToList(targetId, listOf(track.id))
                                        createdListName.ifEmpty { name.trim() }
                                    }.onSuccess { title ->
                                        busy = false
                                        onAdded(title)
                                    }.onFailure {
                                        error = writeErrorMessage(it)
                                        busy = false
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    item(key = "new") {
                        Text(
                            text = "+ Nueva playlist",
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    creatingNew = true
                                    createdListId = null
                                    createdListName = ""
                                    error = null
                                }
                                .padding(vertical = 11.dp)
                        )
                    }
                    val editableLists = catalog.lists.filter { it.canEdit }
                    if (editableLists.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = "Todavía no hay playlists propias.",
                                color = MobileTextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                    items(editableLists, key = { it.id }) { list ->
                        val isBusy = addingTo == list.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) {
                                    busy = true
                                    addingTo = list.id
                                    error = null
                                    scope.launch {
                                        runCatching {
                                            catalog.addTracksToList(list.id, listOf(track.id))
                                        }.onSuccess {
                                            busy = false
                                            onAdded(list.title)
                                        }.onFailure {
                                            error = writeErrorMessage(it)
                                            busy = false
                                            addingTo = null
                                        }
                                    }
                                }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                                    text = if (isBusy) "Agregando…" else "${list.tracks.size} temas",
                                    color = MobileTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "Cerrar",
                        color = MobileTextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !busy) { onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
