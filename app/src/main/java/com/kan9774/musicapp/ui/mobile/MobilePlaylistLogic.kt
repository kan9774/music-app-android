package com.kan9774.musicapp.ui.mobile

import com.kan9774.musicapp.playback.PlaybackUiState

/** Clave de origen de la cola para una playlist propia. */
fun playlistSourceKey(listId: Int): String = "playlist:$listId"

/** Clave de origen de la cola para el detalle de un álbum, género, artista o lista. */
fun detailSourceKey(detailKey: String): String = "detail:$detailKey"

/** Hay reproducción activa (con tema actual) perteneciente a ese origen. */
fun isSourceActive(state: PlaybackUiState, sourceKey: String): Boolean =
    state.sourceKey == sourceKey && state.currentTrackId != null

/** Esa lista/grupo es lo que está sonando ahora mismo. */
fun isSourcePlaying(state: PlaybackUiState, sourceKey: String): Boolean =
    isSourceActive(state, sourceKey) && state.isPlaying

/** El botón grande muestra pausa solo mientras suena esa lista. */
fun playButtonShowsPause(state: PlaybackUiState, sourceKey: String): Boolean =
    isSourcePlaying(state, sourceKey)

/** «Sonando ahora» se muestra solo mientras suena esa lista, igual que el botón grande. */
fun showsNowPlaying(state: PlaybackUiState, sourceKey: String): Boolean =
    isSourcePlaying(state, sourceKey)

/** Mueve un tema de [from] a [to] dentro de la lista de ids, sin perder el resto del orden. */
fun moveTrackIds(ids: List<String>, from: Int, to: Int): List<String> {
    if (from !in ids.indices) return ids
    val target = to.coerceIn(0, ids.lastIndex)
    if (from == target) return ids
    val result = ids.toMutableList()
    val moved = result.removeAt(from)
    result.add(target, moved)
    return result
}

/** Vuelve a insertar un tema en la posición indicada (si ya estaba, lo mueve). */
fun insertTrackAt(ids: List<String>, trackId: String, index: Int): List<String> {
    val result = ids.filterNot { it == trackId }.toMutableList()
    val target = index.coerceIn(0, result.size)
    result.add(target, trackId)
    return result
}
