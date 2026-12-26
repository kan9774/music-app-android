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
 * Estado observable de la biblioteca cargada del servidor. Lee todo paginado
 * igual que la app iOS y arma álbumes/géneros localmente.
 */
class CatalogState(
    private val config: ConnectionConfig,
    private val client: LocalApiClient = LocalApiClient(config)
) {
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun refresh() {
        if (loading) return
        loading = true
        error = null
        try {
            val allTracks = withContext(Dispatchers.IO) { fetchAllTracks() }
            tracks = allTracks
            loaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiFailure) {
            error = e.message ?: "No se pudo cargar la biblioteca."
        } catch (_: Exception) {
            error = "No se pudo cargar la biblioteca. Verificá la conexión con la PC."
        } finally {
            loading = false
        }
    }

    private fun fetchAllTracks(): List<Track> {
        val result = ArrayList<Track>()
        val seen = HashSet<String>()
        var offset = 0
        while (true) {
            val page = client.fetchTracks(limit = PAGE_SIZE, offset = offset)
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

    private companion object {
        const val PAGE_SIZE = 200
    }
}
