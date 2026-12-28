package com.kan9774.musicapp.ui

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogCollection
import com.kan9774.musicapp.catalog.CatalogGrouping
import com.kan9774.musicapp.catalog.CatalogList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Título de la tarjeta "Sencillos" que agrupa los temas que quedan fuera de álbumes con 2 o más temas. */
const val SINGLES_TITLE = "Sencillos"

/** Máximo de elementos mostrados por cada fila de Inicio (además de la tarjeta "+"). */
const val HOME_ROW_ITEM_LIMIT = 8

/** Un álbum solo entra a la fila de Álbols si tiene 2 temas o más. */
const val MIN_ALBUM_TRACKS = 2

/** Tarjeta de cada fila: los elementos seleccionados más la tarjeta "+". */
data class HomeCardModel(
    val key: String,
    val title: String,
    val tracks: List<Track>,
    val kind: HomeRowKind
)

data class HomeRowModel(
    val kind: HomeRowKind,
    val title: String,
    val cards: List<HomeCardModel>
)

fun plusCardKey(kind: HomeRowKind): String = "plus:${kind.name}"

/**
 * Cache de las filas ya armadas para el catálogo actual. Se conserva mientras la
 * Activity se recrea o se navega a otra pantalla, así Inicio no vuelve a agrupar
 * toda la biblioteca (ni a mostrar el cargando) al volver.
 */
object HomeRowsMemory {
    private var tracksRef: List<Track>? = null
    private var listsRef: List<CatalogList>? = null
    private var rows: List<HomeRowModel>? = null

    @Synchronized
    fun get(tracks: List<Track>, lists: List<CatalogList>): List<HomeRowModel>? =
        if (tracksRef === tracks && listsRef === lists) rows else null

    @Synchronized
    fun put(tracks: List<Track>, lists: List<CatalogList>, built: List<HomeRowModel>) {
        tracksRef = tracks
        listsRef = lists
        rows = built
    }

    @Synchronized
    fun clear() {
        tracksRef = null
        listsRef = null
        rows = null
    }
}

/** Devuelve como máximo [limit] tarjetas de la fila. */
fun selectUpToLimit(cards: List<HomeCardModel>, limit: Int = HOME_ROW_ITEM_LIMIT): List<HomeCardModel> {
    if (limit <= 0) return emptyList()
    return cards.take(limit)
}

/** Álboles con 2 temas o más (los demás van a "Sencillos"). */
fun multiAlbums(tracks: List<Track>): List<CatalogCollection> =
    CatalogGrouping.albums(tracks).filter { it.tracks.size >= MIN_ALBUM_TRACKS }

/** Temas que no pertenecen a ningún álbum con 2 temas o más. */
fun singles(tracks: List<Track>): List<Track> {
    val multiIds = multiAlbums(tracks).flatMap { it.tracks }.map { it.id }.toSet()
    return tracks.filter { it.id !in multiIds }
}

fun listCards(lists: List<CatalogList>): List<HomeCardModel> =
    lists.map { list ->
        HomeCardModel(
            key = "list:${list.id}",
            title = list.title,
            tracks = list.tracks,
            kind = HomeRowKind.LISTS
        )
    }

fun albumCards(tracks: List<Track>): List<HomeCardModel> =
    multiAlbums(tracks).map { collection ->
        HomeCardModel(
            key = "album:${collection.title}",
            title = collection.title,
            tracks = collection.tracks,
            kind = HomeRowKind.ALBUMS
        )
    }

/**
 * Construye las filas de Inicio: Listas, Álbols (solo los de 2+ temas) y Géneros.
 * Los temas que quedan fuera de los álbumes con 2+ temas van a la tarjeta "Sencillos".
 * Si [shuffle] es true, las filas de Álboles y Géneros salen al azar.
 *
 * El agrupación se calcula fuera del hilo principal (`Dispatchers.IO`).
 */
suspend fun buildHomeRows(
    tracks: List<Track>,
    lists: List<CatalogList>,
    shuffle: Boolean = false
): List<HomeRowModel> {
    val (allAlbums, allGenres) = withContext(Dispatchers.IO) {
        Pair(CatalogGrouping.albums(tracks), CatalogGrouping.genres(tracks))
    }
    val albumCollections = allAlbums.filter { it.tracks.size >= MIN_ALBUM_TRACKS }
    val singleTracks = tracks.filter { track ->
        !albumCollections.any { collection -> collection.tracks.any { it.id == track.id } }
    }
    val albumRowCards = albumCollections.map { collection ->
        HomeCardModel(
            key = "album:${collection.title}",
            title = collection.title,
            tracks = collection.tracks,
            kind = HomeRowKind.ALBUMS
        )
    }.let { cards ->
        if (singleTracks.isEmpty()) cards else cards.plus(
            HomeCardModel(
                key = "singles",
                title = SINGLES_TITLE,
                tracks = singleTracks,
                kind = HomeRowKind.ALBUMS
            )
        )
    }
    val rows = listOf(
        HomeRowModel(HomeRowKind.LISTS, "Listas", listCards(lists)),
        HomeRowModel(HomeRowKind.ALBUMS, "Álbumes", albumRowCards),
        HomeRowModel(
            HomeRowKind.GENRES,
            "Géneros",
            allGenres.map { collection ->
                HomeCardModel(
                    key = "genre:${collection.title}",
                    title = collection.title,
                    tracks = collection.tracks,
                    kind = HomeRowKind.GENRES
                )
            }
        )
    )
    return if (shuffle) {
        rows.map { row ->
            row.copy(
                cards = if (row.kind == HomeRowKind.ALBUMS || row.kind == HomeRowKind.GENRES) {
                    row.cards.shuffled()
                } else {
                    row.cards
                }
            )
        }
    } else {
        rows
    }
}
