package com.kan9774.musicapp.playback

import com.kan9774.musicapp.api.Track

/** Modo de repetición de la cola: no repetir, repetir todo o repetir uno. */
enum class RepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    val label: String
        get() = when (this) {
            OFF -> "No"
            ALL -> "Todo"
            ONE -> "Uno"
        }
}

data class QueuePlan(
    val tracks: List<Track>,
    val startIndex: Int
)

/**
 * Lógica pura de la cola. La usa el cliente para armar la cola inicial con las
 * páginas ya cargadas y completar el resto de la biblioteca en segundo plano.
 */
object QueueLogic {
    fun distinctById(tracks: List<Track>): List<Track> {
        val seen = HashSet<String>()
        val result = ArrayList<Track>(tracks.size)
        for (track in tracks) {
            if (seen.add(track.id)) result.add(track)
        }
        return result
    }

    /**
     * Arma la cola inicial con toda la biblioteca al momento de [buildFullLibraryPlan]:
     * si [remaining] ya llegó, incluye la biblioteca completa; si no, usa lo cargado.
     */
    fun planFromLoaded(loaded: List<Track>, selectedTrackId: String): QueuePlan? {
        val distinct = distinctById(loaded)
        val start = distinct.indexOfFirst { it.id == selectedTrackId }
        if (start < 0) return null
        return QueuePlan(tracks = distinct, startIndex = start)
    }

    /** Devuelve solo los temas nuevos que faltan al final de [existing]. */
    fun tracksToAppend(existing: List<Track>, incoming: List<Track>): List<Track> {
        val seen = existing.mapTo(HashSet(existing.size)) { it.id }
        val result = ArrayList<Track>()
        for (track in incoming) {
            if (seen.add(track.id)) result.add(track)
        }
        return result
    }

    /** Extiende una cola existente manteniendo el índice inicial del tema elegido. */
    fun extend(plan: QueuePlan, incoming: List<Track>): QueuePlan {
        val extra = tracksToAppend(plan.tracks, incoming)
        if (extra.isEmpty()) return plan
        return plan.copy(tracks = plan.tracks + extra)
    }

    fun appendIds(existingIds: List<String>, incoming: List<Track>): List<Track> {
        val seen = existingIds.toHashSet()
        val result = ArrayList<Track>()
        for (track in incoming) {
            if (seen.add(track.id)) result.add(track)
        }
        return result
    }

    /** Si la app se cierra desde recientes estando en pausa, el servicio se detiene. */
    fun shouldStopWhenTaskRemoved(isPlaying: Boolean): Boolean = !isPlaying
}
