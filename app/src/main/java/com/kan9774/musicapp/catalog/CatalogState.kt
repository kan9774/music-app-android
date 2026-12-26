package com.kan9774.musicapp.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.api.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Estado observable de la biblioteca cargada del servidor. Lee los temas
 * paginados y las listas con sus ítems en orden, igual que `SyncManager.fullSync`
 * de iOS. Los álbumes y géneros se derivan localmente con [CatalogGrouping].
 */
class CatalogState(
    private val config: ConnectionConfig,
    private val client: LocalApiClient = LocalApiClient(config)
) {
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var lists by mutableStateOf<List<CatalogList>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var loaded by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var inFlight = false

    suspend fun refresh() {
        if (inFlight) return
        inFlight = true
        loading = true
        error = null
        try {
            val snapshot = withContext(Dispatchers.IO) { fetchCatalog() }
            tracks = snapshot.tracks
            lists = snapshot.lists
            loaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiFailure) {
            error = e.message ?: "No se pudo cargar la biblioteca."
        } catch (_: Exception) {
            error = "No se pudo cargar la biblioteca. Verificá la conexión con la PC."
        } finally {
            inFlight = false
            loading = false
        }
    }

    private data class Snapshot(val tracks: List<Track>, val lists: List<CatalogList>)

    private fun fetchCatalog(): Snapshot {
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
        return Snapshot(allTracks, resolvedLists)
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
    }
}
