package com.kan9774.musicapp.catalog

import com.kan9774.musicapp.api.Track
import java.text.Normalizer
import java.util.Locale

/** Grupo del catálogo local (un álbum o un género) con sus temas en orden de biblioteca. */
data class CatalogCollection(
    val id: String,
    val title: String,
    val tracks: List<Track>
)

/** Lista propia del servidor resuelta contra la biblioteca cargada. */
data class CatalogList(
    val id: Int,
    val title: String,
    val tracks: List<Track>,
    val etag: String? = null,
    val revision: Int? = null,
    val trackCount: Int? = null,
    val sharedReadonly: Boolean = false,
    val canEdit: Boolean = true
)

/**
 * Agrupación local equivalente a `CatalogGrouping` de iOS:
 * - álbumes por `displayAlbum` ("Sin álbum" si falta),
 * - géneros ignorando los vacíos,
 * - los grupos se ordenan de forma natural sin distinguir mayúsculas/acentos,
 * - dentro de cada grupo se conserva el orden de la biblioteca.
 */
object CatalogGrouping {
    fun albums(tracks: List<Track>): List<CatalogCollection> =
        grouped(tracks) { it.displayAlbum }

    fun artists(tracks: List<Track>): List<CatalogCollection> =
        grouped(tracks) { it.displayArtist }

    fun genres(tracks: List<Track>): List<CatalogCollection> {
        val withGenre = tracks.filter { !it.genre.orEmpty().trim().isEmpty() }
        return grouped(withGenre) { it.genre.orEmpty() }
    }

    private fun grouped(
        tracks: List<Track>,
        key: (Track) -> String
    ): List<CatalogCollection> {
        val buckets = LinkedHashMap<String, MutableList<Track>>()
        for (track in tracks) {
            val name = key(track).trim()
            if (name.isEmpty()) continue
            buckets.getOrPut(name) { ArrayList() }.add(track)
        }
        return buckets.entries
            .sortedWith { a, b -> compareNatural(a.key, b.key) }
            .map { entry ->
                CatalogCollection(
                    id = entry.key,
                    title = entry.key,
                    tracks = entry.value
                )
            }
    }

    /** Orden natural tipo Finder/iOS: ignora mayúsculas y acentos y compara números por valor. */
    fun compareNatural(left: String, right: String): Int {
        val a = fold(left)
        val b = fold(right)
        val partsA = TOKEN.findAll(a).map { it.value }.toList()
        val partsB = TOKEN.findAll(b).map { it.value }.toList()
        val common = minOf(partsA.size, partsB.size)
        for (i in 0 until common) {
            val pa = partsA[i]
            val pb = partsB[i]
            val result = if (pa[0].isDigit() && pb[0].isDigit()) {
                compareNumber(pa, pb)
            } else {
                pa.compareTo(pb)
            }
            if (result != 0) return result
        }
        if (partsA.size != partsB.size) return partsA.size - partsB.size
        return left.compareTo(right)
    }

    private fun compareNumber(a: String, b: String): Int {
        val trimmedA = a.trimStart('0').ifEmpty { "0" }
        val trimmedB = b.trimStart('0').ifEmpty { "0" }
        if (trimmedA.length != trimmedB.length) return trimmedA.length - trimmedB.length
        return trimmedA.compareTo(trimmedB)
    }

    private val TOKEN = Regex("\\d+|\\D+")
    private val MARKS = Regex("\\p{M}+")

    internal fun fold(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        return decomposed.replace(MARKS, "").lowercase(Locale.ROOT)
    }
}
