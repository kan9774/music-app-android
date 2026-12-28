package com.kan9774.musicapp.playback

import com.kan9774.musicapp.api.Track
import kotlin.random.Random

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

/** Entrada de la cola con la marca de si se agregó a mano. */
data class QueueItem(
    val track: Track,
    val isManual: Boolean
)

/** Resultado de un movimiento dentro de la cola (a continuación del tema actual). */
data class QueueMove(
    val items: List<QueueItem>,
    val from: Int,
    val to: Int
) {
    val changed: Boolean get() = from != to
}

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

    /** Cola de un grupo (lista, álbum o género): solo esos temas, en su orden. */
    fun planForGroup(tracks: List<Track>, selectedTrackId: String): QueuePlan? {
        val distinct = distinctById(tracks)
        val start = distinct.indexOfFirst { it.id == selectedTrackId }
        if (start < 0) return null
        return QueuePlan(tracks = distinct, startIndex = start)
    }

    /** Aleatorio de un grupo: elige un tema al azar como actual y mezcla el resto. */
    fun planShuffledGroup(
        tracks: List<Track>,
        random: Random = Random.Default
    ): QueuePlan? {
        val distinct = distinctById(tracks)
        if (distinct.isEmpty()) return null
        val current = distinct[random.nextInt(distinct.size)]
        val rest = distinct.filter { it.id != current.id }.shuffled(random)
        return QueuePlan(tracks = listOf(current) + rest, startIndex = 0)
    }

    /** Empieza por [selectedTrackId] y mezcla solo el resto del grupo. */
    fun planShuffledGroupFrom(
        tracks: List<Track>,
        selectedTrackId: String,
        random: Random = Random.Default
    ): QueuePlan? {
        val distinct = distinctById(tracks)
        val current = distinct.firstOrNull { it.id == selectedTrackId } ?: return null
        val rest = distinct.filter { it.id != current.id }.shuffled(random)
        return QueuePlan(tracks = listOf(current) + rest, startIndex = 0)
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

    // --- Cola manual (misma semántica que AudioPlayerModel de iOS) ---

    /** Inserta un tema agregado a mano después del actual y de los manuales ya pendientes. */
    fun addManual(items: List<QueueItem>, currentIndex: Int, track: Track): List<QueueItem> {
        val entry = QueueItem(track, isManual = true)
        if (currentIndex !in items.indices) return listOf(entry)
        var insertion = currentIndex + 1
        while (insertion < items.size && items[insertion].isManual) insertion++
        return items.toMutableList().apply { add(insertion, entry) }
    }

    /** Manuales pendientes (después del actual, o todos si todavía no hay actual). */
    fun pendingManual(items: List<QueueItem>, currentIndex: Int): List<QueueItem> {
        val upcoming = if (currentIndex in items.indices) {
            items.drop(currentIndex + 1)
        } else {
            items
        }
        return upcoming.filter { it.isManual }
    }

    /**
     * Arma la cola de un álbum/lista/biblioteca conservando los manuales
     * pendientes justo después del tema elegido: suenan antes que el resto.
     */
    fun buildContextQueue(
        tracks: List<Track>,
        startIndex: Int,
        preservedManual: List<QueueItem>
    ): List<QueueItem> {
        val base = distinctById(tracks).map { QueueItem(it, isManual = false) }
        if (preservedManual.isEmpty()) return base
        val safeStart = startIndex.coerceIn(0, (base.size - 1).coerceAtLeast(0))
        val result = base.toMutableList()
        result.addAll((safeStart + 1).coerceAtMost(result.size), preservedManual)
        return result
    }

    /** Quita un tema de la cola solo si está a continuación del actual. */
    fun removeUpcoming(items: List<QueueItem>, currentIndex: Int, index: Int): List<QueueItem> {
        if (index <= currentIndex || index !in items.indices) return items
        return items.filterIndexed { i, _ -> i != index }
    }

    /**
     * Reordena un tema a continuación del actual. Los manuales siguen yendo antes
     * que el resto del contexto: no se cruza esa frontera (igual que en iOS).
     */
    fun moveUpcoming(
        items: List<QueueItem>,
        currentIndex: Int,
        from: Int,
        target: Int
    ): QueueMove {
        val upcomingStart = currentIndex + 1
        if (from <= currentIndex || target <= currentIndex) return QueueMove(items, from, from)
        if (from !in items.indices || target !in items.indices) return QueueMove(items, from, from)
        if (from == target) return QueueMove(items, from, from)
        val manualEnd = (upcomingStart..items.size).firstOrNull { it >= items.size || !items[it].isManual }
            ?: items.size
        val fromIsManual = from < manualEnd
        val targetIsManual = target < manualEnd
        val destination = if (fromIsManual != targetIsManual) {
            if (fromIsManual) manualEnd - 1 else manualEnd
        } else {
            target
        }
        if (from == destination) return QueueMove(items, from, from)
        val moved = items.toMutableList()
        val entry = moved.removeAt(from)
        val insertAt = destination.coerceIn(upcomingStart, moved.size)
        moved.add(insertAt, entry)
        return QueueMove(moved, from, insertAt)
    }

    /** Índice destino al subir/bajar un tema de la sección "A continuación". */
    fun swapTarget(items: List<QueueItem>, currentIndex: Int, index: Int, direction: Int): Int? {
        if (index <= currentIndex || index !in items.indices) return null
        val target = index + direction
        if (target <= currentIndex || target !in items.indices) return null
        val upcomingStart = currentIndex + 1
        val manualEnd = (upcomingStart..items.size).firstOrNull { it >= items.size || !items[it].isManual }
            ?: items.size
        val indexManual = index < manualEnd
        val targetManual = target < manualEnd
        if (indexManual != targetManual) return null
        return target
    }
}
