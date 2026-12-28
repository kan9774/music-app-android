package com.kan9774.musicapp.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.api.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Tiempo máximo que Inicio espera por la carga inicial antes de ofrecer "Reintentar". */
const val CATALOG_LOAD_TIMEOUT_MILLIS = 15_000L

internal data class CatalogSnapshot(val tracks: List<Track>, val lists: List<CatalogList>)

/**
 * Conserva el último catálogo cargado mientras el proceso siga vivo (la música puede
 * seguir sonando aunque la Activity se recree). Al volver a Inicio se muestran los
 * datos ya cargados sin volver a pedir todo al servidor.
 */
internal object CatalogMemoryCache {
    private var cachedConfig: ConnectionConfig? = null
    private var cachedSnapshot: CatalogSnapshot? = null

    @Synchronized
    fun get(config: ConnectionConfig): CatalogSnapshot? =
        if (cachedConfig == config) cachedSnapshot else null

    @Synchronized
    fun put(config: ConnectionConfig, snapshot: CatalogSnapshot) {
        cachedConfig = config
        cachedSnapshot = snapshot
    }

    @Synchronized
    fun clear() {
        cachedConfig = null
        cachedSnapshot = null
    }
}

/**
 * Estado observable de la biblioteca cargada del servidor. Lee los temas
 * paginados y las listas con sus ítems en orden, igual que `SyncManager.fullSync`
 * de iOS. Los álbumes y géneros se derivan localmente con [CatalogGrouping].
 */
class CatalogState(
    private val config: ConnectionConfig,
    private val client: LocalApiClient = LocalApiClient(config),
    private val timeoutMillis: Long = CATALOG_LOAD_TIMEOUT_MILLIS
) {
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var lists by mutableStateOf<List<CatalogList>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var inFlight = false
    private var requestGeneration = 0
    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        val cached = CatalogMemoryCache.get(config)
        if (cached != null) {
            tracks = cached.tracks
            lists = cached.lists
            loaded = true
            loading = false
        }
    }

    suspend fun refresh() {
        if (inFlight) return
        inFlight = true
        loading = true
        error = null
        val generation = ++requestGeneration
        // La descarga corre en un scope aparte para que el timeout de 15 s pueda
        // liberar la UI aunque una conexión HTTP bloqueada tarde en responder.
        val deferred = fetchScope.async {
            try {
                val snapshot = fetchCatalog()
                ensureActive()
                CatalogMemoryCache.put(config, snapshot)
                Result.success(snapshot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
        try {
            val result = withTimeoutOrNull(timeoutMillis) { deferred.await() }
            if (generation != requestGeneration) return
            if (result == null) {
                deferred.cancel()
                error = "La carga tardó más de 15 segundos. Verificá la conexión con la PC."
                return
            }
            result.fold(
                onSuccess = { snapshot ->
                    tracks = snapshot.tracks
                    lists = snapshot.lists
                    loaded = true
                    error = null
                },
                onFailure = { e ->
                    error = when (e) {
                        is ApiFailure -> e.message ?: DEFAULT_ERROR
                        else -> DEFAULT_ERROR
                    }
                }
            )
        } finally {
            if (generation == requestGeneration) {
                inFlight = false
                loading = false
            }
        }
    }

    private fun fetchCatalog(): CatalogSnapshot {
        val allTracks = fetchAllTracks()
        val listsResponse = client.fetchLists()
        val tracksById = allTracks.associateBy { it.id }
        val resolvedLists = listsResponse.items.map { userList ->
            val orderedIds = fetchAllListTrackIds(userList.id)
            CatalogList(
                id = userList.id,
                title = userList.displayName,
                tracks = orderedIds.mapNotNull { tracksById[it] }
            )
        }
        return CatalogSnapshot(allTracks, resolvedLists)
    }

    private fun fetchAllTracks(): List<Track> {
        val result = ArrayList<Track>()
        val seen = HashSet<String>()
        var offset = 0
        while (true) {
            val page = client.fetchTracks(limit = TRACKS_PAGE_SIZE, offset = offset)
            for (track in page.items) {
                if (seen.add(track.id)) result.add(track)
            }
            if (!page.hasMore || page.items.isEmpty()) break
            val next = page.nextOffset ?: (page.offset + page.items.size)
            if (next <= offset) break
            offset = next
        }
        return result
    }

    private fun fetchAllListTrackIds(listId: Int): List<String> {
        val result = ArrayList<String>()
        val seen = HashSet<String>()
        var offset = 0
        while (true) {
            val page = client.fetchListItems(
                listId = listId,
                limit = LIST_ITEMS_PAGE_SIZE,
                offset = offset
            )
            for (item in page.items) {
                if (seen.add(item.track.id)) result.add(item.track.id)
            }
            if (!page.hasMore || page.items.isEmpty()) break
            val next = page.nextOffset ?: (page.offset + page.items.size)
            if (next <= offset) break
            offset = next
        }
        return result
    }

    private companion object {
        const val TRACKS_PAGE_SIZE = 200
        const val LIST_ITEMS_PAGE_SIZE = 500
        const val DEFAULT_ERROR = "No se pudo cargar la biblioteca. Verificá la conexión con la PC."
    }
}
