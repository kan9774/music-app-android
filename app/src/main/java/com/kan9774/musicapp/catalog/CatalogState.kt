package com.kan9774.musicapp.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kan9774.musicapp.api.ApiFailure
import com.kan9774.musicapp.api.ApiFailureKind
import com.kan9774.musicapp.api.ApiTimingRecorder
import com.kan9774.musicapp.api.ApiTimingSnapshot
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.ListWriteClient
import com.kan9774.musicapp.api.ListWriteErrorKind
import com.kan9774.musicapp.api.ListWriteException
import com.kan9774.musicapp.api.LikesException
import com.kan9774.musicapp.api.LikesWriter
import com.kan9774.musicapp.api.LikesWriteClient
import com.kan9774.musicapp.api.LikedTrack
import com.kan9774.musicapp.api.LikesPage
import com.kan9774.musicapp.api.ListsResponse
import com.kan9774.musicapp.api.ListItem
import com.kan9774.musicapp.api.ListItemsPage
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.api.TracksPage
import com.kan9774.musicapp.api.UserList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Tiempo máximo que Inicio espera por la carga inicial antes de ofrecer "Reintentar". */
const val CATALOG_LOAD_TIMEOUT_MILLIS = 15_000L

data class CatalogSnapshot(
    val tracks: List<Track>,
    val lists: List<CatalogList>,
    val likesCapability: Boolean? = null,
    val likedTracks: List<Track> = emptyList(),
    /** ETag por URL/página de `/api/v1` para pedir 304 al servidor. */
    val etags: Map<String, String> = emptyMap()
)

/**
 * Conserva el último catálogo cargado mientras el proceso siga vivo (la música puede
 * seguir sonando aunque la Activity se recree). Al volver a Inicio se muestran los
 * datos ya cargados sin volver a pedir todo al servidor.
 */
internal object CatalogMemoryCache {
    private var cachedKey: String? = null
    private var cachedSnapshot: CatalogSnapshot? = null
    private var cachedDiagnostics: LibraryDiagnostics? = null

    private fun key(config: ConnectionConfig, scopeKey: String?): String =
        "${config.baseUrl}|${config.token}|${scopeKey.orEmpty()}"

    @Synchronized
    fun get(config: ConnectionConfig, scopeKey: String? = null): CatalogSnapshot? =
        if (cachedKey == key(config, scopeKey)) cachedSnapshot else null

    @Synchronized
    fun put(config: ConnectionConfig, snapshot: CatalogSnapshot, scopeKey: String? = null) {
        cachedKey = key(config, scopeKey)
        cachedSnapshot = snapshot
    }

    @Synchronized
    fun getDiagnostics(config: ConnectionConfig, scopeKey: String? = null): LibraryDiagnostics? =
        if (cachedKey == key(config, scopeKey)) cachedDiagnostics else null

    @Synchronized
    fun putDiagnostics(
        config: ConnectionConfig,
        diagnostics: LibraryDiagnostics?,
        scopeKey: String? = null
    ) {
        if (cachedKey == key(config, scopeKey)) cachedDiagnostics = diagnostics
    }

    @Synchronized
    fun clear() {
        cachedKey = null
        cachedSnapshot = null
        cachedDiagnostics = null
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
    private val timeoutMillis: Long = CATALOG_LOAD_TIMEOUT_MILLIS,
    private val likesWriter: LikesWriter = LikesWriteClient(config),
    private val diskCache: CatalogCache? = null,
    /**
     * En la app se activa para leer/escribir la caché de disco fuera del hilo
     * principal. Los tests y llamadas simples conservan la carga síncrona.
     */
    private val loadCacheAsync: Boolean = false,
    private val asyncDiskWrites: Boolean = loadCacheAsync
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
    /** Datos de la última carga de biblioteca terminada (solo medición). */
    var diagnostics by mutableStateOf<LibraryDiagnostics?>(null)
        private set

    /** null = todavía no se consultó /info; false = el servidor no anuncia likes. */
    var likesCapability by mutableStateOf<Boolean?>(null)
        private set
    val likesSupported: Boolean
        get() = likesCapability == true
    var likedIds by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Temas con me gusta, del más reciente al más antiguo (orden del servidor). */
    var likedTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var likesLoading by mutableStateOf(false)
        private set
    var likesLoaded by mutableStateOf(false)
        private set
    var likesError by mutableStateOf<String?>(null)
        private set
    /** Aviso discreto cuando se muestra la copia guardada y falló la actualización. */
    var offlineNotice by mutableStateOf(false)
        private set
    /** El servidor rechazó el token/acceso: se borró lo guardado de este perfil. */
    var accessRevoked by mutableStateOf(false)
        private set

    private val memoryScope = diskCache?.scopeKey
    private var etags: MutableMap<String, String> = HashMap()
    private var hasCachedData = false
    private var diskSaved = false
    private var inFlight = false
    private var likesInFlight = false
    private var pendingDiagnosticsBase: LibraryDiagnostics? = null
    private var pendingVisibleStartNanos = 0L
    private var libraryEntryStartNanos: Long? = null
    private val pendingLikes = HashSet<String>()
    private var requestGeneration = 0
    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeClient = ListWriteClient(config)
    private var cacheLoadJob: Job? = null
    private val diskSaveLock = Any()
    private var pendingDiskSnapshot: CatalogSnapshot? = null
    private var pendingDiskDiagnostics: LibraryDiagnostics? = null
    private var pendingDiskVersion = 0
    private var writtenDiskVersion = 0
    private var diskSaveRunning = false

    init {
        val cached = CatalogMemoryCache.get(config, memoryScope)
        if (cached != null) {
            applyCachedSnapshot(cached)
            diskSaved = diskCache == null
            diagnostics = CatalogMemoryCache.getDiagnostics(config, memoryScope)
        } else if (diskCache != null) {
            val cache = diskCache
            if (loadCacheAsync) {
                loading = true
                cacheLoadJob = fetchScope.launch {
                    val disk = runCatching { cache.load() }.getOrNull()
                    if (disk != null) {
                        withContext(Dispatchers.Main.immediate) { applyDiskLoad(disk) }
                    } else {
                        withContext(Dispatchers.Main.immediate) { loading = false }
                    }
                }
            } else {
                val disk = runCatching { cache.load() }.getOrNull()
                if (disk != null) applyDiskLoad(disk)
            }
        }
    }

    private fun applyCachedSnapshot(snapshot: CatalogSnapshot) {
        tracks = snapshot.tracks
        lists = snapshot.lists
        likesCapability = snapshot.likesCapability
        likedTracks = snapshot.likedTracks
        likedIds = snapshot.likedTracks.mapTo(HashSet()) { it.id }
        etags = snapshot.etags.toMutableMap()
        likesLoaded = snapshot.likedTracks.isNotEmpty() || snapshot.likesCapability == true
        loaded = true
        hasCachedData = true
    }

    private fun applyDiskLoad(disk: CatalogCacheLoad) {
        val snapshot = disk.snapshot
        applyCachedSnapshot(snapshot)
        loading = false
        diskSaved = true
        val savedDiagnostics = disk.diagnostics
        diagnostics = savedDiagnostics?.copy(fromDiskMs = disk.loadMs)
            ?: LibraryDiagnostics.fromDiskCache(
                trackCount = snapshot.tracks.size,
                fromDiskMs = disk.loadMs,
                timestampMillis = disk.savedAtMillis
            )
    }

    /** Borra el acceso guardado (caché y estado) cuando el servidor revocó el token. */
    fun revokeAccess() {
        clearForRevokedAccess()
    }

    private fun clearForRevokedAccess() {
        tracks = emptyList()
        lists = emptyList()
        likedTracks = emptyList()
        likedIds = emptySet()
        etags = HashMap()
        likesCapability = null
        likesLoaded = false
        loaded = false
        hasCachedData = false
        diskSaved = false
        offlineNotice = false
        diagnostics = null
        libraryEntryStartNanos = null
        error = REVOKED_ERROR
        accessRevoked = true
        CatalogMemoryCache.clear()
        runCatching { diskCache?.clear() }
    }

    private fun isAccessRevoked(error: Throwable): Boolean {
        if (error !is ApiFailure) return false
        return error.kind == ApiFailureKind.INVALID_TOKEN ||
            error.httpCode == 401 ||
            error.httpCode == 403
    }

    suspend fun refresh() {
        if (inFlight) return
        inFlight = true
        cacheLoadJob?.join()
        val hadCachedData = loaded && (tracks.isNotEmpty() || lists.isNotEmpty())
        if (!hadCachedData) loading = true
        if (error != null) error = null
        pendingDiagnosticsBase = null
        val generation = ++requestGeneration
        // La descarga corre en un scope aparte para que el timeout de 15 s pueda
        // liberar la UI aunque una conexión HTTP bloqueada tarde en responder.
        val deferred = fetchScope.async {
            try {
                val timing = ApiTimingRecorder()
                val fetched = fetchCatalog(timing)
                val parsedAtNanos = System.nanoTime()
                ensureActive()
                Result.success(
                    CatalogFetch(
                        snapshot = fetched.snapshot,
                        notModifiedOnly = fetched.notModifiedOnly,
                        timing = timing.snapshot(),
                        parsedAtNanos = parsedAtNanos
                    )
                )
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
                if (hasCachedData) offlineNotice = true
                return
            }
            result.fold(
                onSuccess = { fetch ->
                    val snapshot = fetch.snapshot
                    val notModifiedOnly = fetch.notModifiedOnly && snapshot.etags == etags
                    val capabilityChanged = snapshot.likesCapability != null &&
                        snapshot.likesCapability != likesCapability
                    val tracksChanged = !notModifiedOnly && snapshot.tracks != tracks
                    val listsChanged = !notModifiedOnly && snapshot.lists != lists
                    val etagsChanged = !notModifiedOnly && snapshot.etags != etags
                    val changed = tracksChanged || listsChanged || capabilityChanged
                    if (tracksChanged) tracks = snapshot.tracks
                    if (listsChanged) lists = snapshot.lists
                    if (etagsChanged) etags = snapshot.etags.toMutableMap()
                    if (snapshot.likesCapability != null) {
                        if (likesCapability != snapshot.likesCapability) {
                            likesCapability = snapshot.likesCapability
                        }
                        if (snapshot.likesCapability != true &&
                            (likedIds.isNotEmpty() || likedTracks.isNotEmpty())
                        ) {
                            likedIds = emptySet()
                            likedTracks = emptyList()
                        }
                    }
                    if (!loaded) loaded = true
                    if (error != null) error = null
                    if (offlineNotice) offlineNotice = false
                    if (accessRevoked) accessRevoked = false
                    hasCachedData = hasCachedData || tracks.isNotEmpty() || lists.isNotEmpty()
                    if (changed || etagsChanged || (!notModifiedOnly && !diskSaved)) {
                        persistSnapshot()
                    }
                    val base = LibraryDiagnostics(
                        serverResponseMs = fetch.timing.serverResponseMs,
                        downloadMs = fetch.timing.downloadMs,
                        downloadedBytes = fetch.timing.downloadedBytes,
                        jsonParseMs = fetch.timing.parseMs,
                        buildListMs = null,
                        trackCount = snapshot.tracks.size,
                        requestCount = fetch.timing.requestCount,
                        notModifiedCount = fetch.timing.notModifiedCount,
                        fullDownloadCount = fetch.timing.fullDownloadCount,
                        timestampMillis = System.currentTimeMillis(),
                        fromDiskMs = diagnostics?.fromDiskMs,
                        libraryVisibleMs = diagnostics?.libraryVisibleMs
                    )
                    // Un 304 puro no cambia el catálogo visible ni vuelve a armar la lista.
                    if (!notModifiedOnly) {
                        pendingDiagnosticsBase = base
                        pendingVisibleStartNanos = fetch.parsedAtNanos
                    }
                    diagnostics = base
                    CatalogMemoryCache.putDiagnostics(config, base, memoryScope)
                },
                onFailure = { e ->
                    error = when (e) {
                        is ApiFailure -> e.message ?: DEFAULT_ERROR
                        else -> DEFAULT_ERROR
                    }
                    if (isAccessRevoked(e)) {
                        clearForRevokedAccess()
                        error = e.message ?: REVOKED_ERROR
                    } else if (hasCachedData) {
                        offlineNotice = true
                    }
                }
            )
        } finally {
            if (generation == requestGeneration) {
                inFlight = false
                if (loading) loading = false
            }
        }
    }

    /** La marca la pantalla cuando la lista ya se compuso y quedó visible. */
    fun markCatalogListVisible() {
        val base = pendingDiagnosticsBase ?: return
        pendingDiagnosticsBase = null
        val buildMs = ((System.nanoTime() - pendingVisibleStartNanos) / 1_000_000L)
            .coerceAtLeast(0L)
        val updated = base.copy(buildListMs = buildMs)
        diagnostics = updated
        CatalogMemoryCache.putDiagnostics(config, updated, memoryScope)
    }

    /** Marca el instante en que el usuario toca Biblioteca. */
    fun markLibraryEntry() {
        libraryEntryStartNanos = System.nanoTime()
    }

    /** Marca el primer cuadro con filas de Biblioteca y guarda el tiempo desde el toque. */
    fun markLibraryRowsVisible() {
        val started = libraryEntryStartNanos ?: return
        libraryEntryStartNanos = null
        val elapsed = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(0L)
        val base = diagnostics ?: LibraryDiagnostics.fromDiskCache(
            trackCount = tracks.size,
            fromDiskMs = 0L,
            timestampMillis = System.currentTimeMillis()
        )
        val updated = base.copy(libraryVisibleMs = elapsed)
        diagnostics = updated
        CatalogMemoryCache.putDiagnostics(config, updated, memoryScope)
    }

    private data class CatalogFetch(
        val snapshot: CatalogSnapshot,
        val notModifiedOnly: Boolean,
        val timing: ApiTimingSnapshot,
        val parsedAtNanos: Long
    )

    private data class CatalogSnapshotFetch(
        val snapshot: CatalogSnapshot,
        val notModifiedOnly: Boolean
    )

    private fun fetchCatalog(timing: ApiTimingRecorder): CatalogSnapshotFetch {
        val previousTracks = tracks
        val previousLists = lists
        val requestEtags = etags.toMap()
        val newEtags = HashMap(requestEtags)
        val tracksFetch = fetchAllTracks(timing, requestEtags, newEtags, previousTracks)
        val allTracks = tracksFetch.first
        var notModifiedOnly = tracksFetch.second

        val listsResult = client.fetchListsConditional(
            ifNoneMatch = requestEtags[LISTS_ETAG_KEY],
            timing = timing
        )
        notModifiedOnly = notModifiedOnly && listsResult.notModified
        val userLists: List<UserList>
        if (listsResult.notModified) {
            listsResult.etag?.let { newEtags[LISTS_ETAG_KEY] = it }
            userLists = previousLists.map { existing ->
                UserList(
                    id = existing.id,
                    name = existing.title,
                    trackCount = existing.trackCount ?: existing.tracks.size,
                    revision = existing.revision,
                    etag = existing.etag,
                    sharedReadonly = existing.sharedReadonly,
                    canEdit = existing.canEdit
                )
            }
        } else {
            val response = listsResult.data
                ?: ListsResponse(items = emptyList(), total = 0, libraryRevision = null)
            val listEtag = response.etag
            if (listEtag != null) newEtags[LISTS_ETAG_KEY] = listEtag else newEtags.remove(LISTS_ETAG_KEY)
            userLists = response.items
        }

        val tracksById = if (userLists.isEmpty()) emptyMap() else allTracks.associateBy { it.id }
        val previousListsById = previousLists.associateBy { it.id }
        val resolvedLists = userLists.map { userList ->
            val listFetch = fetchAllListTrackIds(
                listId = userList.id,
                timing = timing,
                requestEtags = requestEtags,
                newEtags = newEtags,
                previousTracks = previousListsById[userList.id]?.tracks.orEmpty()
            )
            notModifiedOnly = notModifiedOnly && listFetch.second
            val orderedIds = listFetch.first
            CatalogList(
                id = userList.id,
                title = userList.displayName,
                tracks = orderedIds.mapNotNull { tracksById[it] },
                etag = userList.etag,
                revision = userList.revision,
                trackCount = userList.trackCount,
                sharedReadonly = userList.sharedReadonly,
                canEdit = userList.canEdit
            )
        }
        val info = runCatching { client.fetchInfo(timing) }.getOrNull()
        return CatalogSnapshotFetch(
            snapshot = CatalogSnapshot(
                tracks = allTracks,
                lists = resolvedLists,
                likesCapability = info?.likesCapability,
                likedTracks = likedTracks,
                etags = newEtags
            ),
            notModifiedOnly = notModifiedOnly
        )
    }

    /** Recarga la lista completa de "Tus me gusta" y la capacidad anunciada por /info. */
    suspend fun refreshLikes() {
        if (likesInFlight) return
        likesInFlight = true
        cacheLoadJob?.join()
        val hadCachedLikes = likedTracks.isNotEmpty() || likesCapability != null
        if (!hadCachedLikes) likesLoading = true
        if (likesError != null) likesError = null
        try {
            if (likesCapability == null) {
                val info = withContext(Dispatchers.IO) { client.fetchInfo() }
                val changedCapability = info.likesCapability != likesCapability
                if (changedCapability) likesCapability = info.likesCapability
                if (changedCapability || !diskSaved) persistSnapshot()
            }
            if (likesCapability != true) {
                if (!likesLoaded) likesLoaded = true
                return
            }
            val requestEtags = etags.toMap()
            val fetched = withContext(Dispatchers.IO) {
                fetchAllLikes(requestEtags, likedTracks)
            }
            val result = fetched.likes
            val updatedEtags = fetched.etags
            val notModifiedOnly = fetched.notModifiedOnly && updatedEtags == etags
            val etagsChanged = !notModifiedOnly && updatedEtags != etags
            if (etagsChanged) etags = updatedEtags.toMutableMap()
            val changed = !notModifiedOnly && result != likedTracks
            if (changed) {
                likedTracks = result
                likedIds = result.mapTo(HashSet()) { it.id }
            }
            if (!likesLoaded) likesLoaded = true
            if (likesError != null) likesError = null
            if (offlineNotice) offlineNotice = false
            hasCachedData = hasCachedData || likedTracks.isNotEmpty()
            if (changed || etagsChanged || (!notModifiedOnly && !diskSaved)) persistSnapshot()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiFailure) {
            if (isAccessRevoked(e)) {
                clearForRevokedAccess()
                error = e.message ?: REVOKED_ERROR
            } else {
                likesError = e.message ?: DEFAULT_LIKES_ERROR
                if (hasCachedData) offlineNotice = true
            }
        } catch (_: Throwable) {
            likesError = DEFAULT_LIKES_ERROR
            if (hasCachedData) offlineNotice = true
        } finally {
            likesInFlight = false
            if (likesLoading) likesLoading = false
        }
    }

    private data class LikesFetch(
        val likes: List<Track>,
        val etags: Map<String, String>,
        val notModifiedOnly: Boolean
    )

    private fun fetchAllLikes(
        requestEtags: Map<String, String>,
        previousLikes: List<Track>
    ): LikesFetch {
        val result = ArrayList<Track>()
        val seen = HashSet<String>()
        val newEtags = HashMap(requestEtags)
        var notModifiedOnly = true
        var offset = 0
        while (true) {
            val key = likesEtagKey(offset)
            val fetched = client.fetchLikesConditional(
                limit = LIKES_PAGE_SIZE,
                offset = offset,
                ifNoneMatch = requestEtags[key]
            )
            val page: LikesPage
            if (fetched.notModified) {
                val slice = previousLikes.drop(offset).take(LIKES_PAGE_SIZE)
                val total = previousLikes.size
                val hasMore = slice.isNotEmpty() && offset + slice.size < total
                page = LikesPage(
                    items = slice.map { LikedTrack(likedAt = null, track = it) },
                    limit = LIKES_PAGE_SIZE,
                    offset = offset,
                    total = total,
                    nextOffset = if (hasMore) offset + LIKES_PAGE_SIZE else null,
                    hasMore = hasMore,
                    libraryRevision = null,
                    etag = fetched.etag
                )
                fetched.etag?.let { newEtags[key] = it }
            } else {
                notModifiedOnly = false
                page = fetched.data
                    ?: LikesPage(emptyList(), LIKES_PAGE_SIZE, offset, 0, null, false, null)
                val etag = fetched.etag
                if (etag != null) newEtags[key] = etag else newEtags.remove(key)
            }
            for (item in page.items) {
                if (seen.add(item.track.id)) result.add(item.track)
            }
            if (!page.hasMore || page.items.isEmpty()) break
            val next = page.nextOffset ?: (page.offset + page.items.size)
            if (next <= offset) break
            offset = next
        }
        return LikesFetch(
            likes = if (notModifiedOnly) previousLikes else result,
            etags = newEtags,
            notModifiedOnly = notModifiedOnly
        )
    }

    /**
     * Cambia el estado de "Me gusta" al instante y hace PUT/DELETE en segundo plano.
     * Si la PC falla, revierte el cambio y devuelve el mensaje para mostrar; si todo
     * sale bien devuelve null.
     */
    suspend fun toggleLike(track: Track): String? {
        if (likesCapability != true) return null
        if (!pendingLikes.add(track.id)) return null
        val wasLiked = track.id in likedIds
        val previousIndex = likedTracks.indexOfFirst { it.id == track.id }
        if (wasLiked) {
            likedIds = likedIds - track.id
            likedTracks = likedTracks.filterNot { it.id == track.id }
        } else {
            likedIds = likedIds + track.id
            likedTracks = (listOf(track) + likedTracks.filterNot { it.id == track.id }).distinctBy { it.id }
        }
        persistSnapshot()
        return try {
            withContext(Dispatchers.IO) {
                if (wasLiked) likesWriter.unlike(track.id) else likesWriter.like(track.id)
            }
            null
        } catch (e: LikesException) {
            rollbackLike(track, wasLiked, previousIndex)
            e.message ?: DEFAULT_LIKE_ERROR
        } catch (e: CancellationException) {
            rollbackLike(track, wasLiked, previousIndex)
            throw e
        } catch (_: Throwable) {
            rollbackLike(track, wasLiked, previousIndex)
            DEFAULT_LIKE_ERROR
        } finally {
            pendingLikes.remove(track.id)
            persistSnapshot()
        }
    }

    private fun rollbackLike(track: Track, wasLiked: Boolean, previousIndex: Int) {
        if (wasLiked) {
            likedIds = likedIds + track.id
            val current = likedTracks.filterNot { it.id == track.id }.toMutableList()
            val index = if (previousIndex >= 0) previousIndex.coerceAtMost(current.size) else 0
            current.add(index, track)
            likedTracks = current
        } else {
            likedIds = likedIds - track.id
            likedTracks = likedTracks.filterNot { it.id == track.id }
        }
    }

    private fun fetchAllTracks(
        timing: ApiTimingRecorder,
        requestEtags: Map<String, String>,
        newEtags: MutableMap<String, String>,
        previousTracks: List<Track>
    ): Pair<List<Track>, Boolean> {
        val result = ArrayList<Track>()
        val seen = HashSet<String>()
        var notModifiedOnly = true
        var offset = 0
        while (true) {
            val key = tracksEtagKey(offset)
            val fetched = client.fetchTracksConditional(
                limit = TRACKS_PAGE_SIZE,
                offset = offset,
                ifNoneMatch = requestEtags[key],
                timing = timing
            )
            val page: TracksPage
            if (fetched.notModified) {
                val slice = previousTracks.drop(offset).take(TRACKS_PAGE_SIZE)
                val total = previousTracks.size
                val hasMore = slice.isNotEmpty() && offset + slice.size < total
                page = TracksPage(
                    items = slice,
                    limit = TRACKS_PAGE_SIZE,
                    offset = offset,
                    total = total,
                    nextOffset = if (hasMore) offset + TRACKS_PAGE_SIZE else null,
                    hasMore = hasMore,
                    etag = fetched.etag
                )
                fetched.etag?.let { newEtags[key] = it }
            } else {
                notModifiedOnly = false
                page = fetched.data
                    ?: TracksPage(emptyList(), TRACKS_PAGE_SIZE, offset, 0, null, false)
                val etag = fetched.etag
                if (etag != null) newEtags[key] = etag else newEtags.remove(key)
            }
            for (track in page.items) {
                if (seen.add(track.id)) result.add(track)
            }
            if (!page.hasMore || page.items.isEmpty()) break
            val next = page.nextOffset ?: (page.offset + page.items.size)
            if (next <= offset) break
            offset = next
        }
        return (if (notModifiedOnly) previousTracks else result) to notModifiedOnly
    }

    private fun fetchAllListTrackIds(
        listId: Int,
        timing: ApiTimingRecorder,
        requestEtags: Map<String, String>,
        newEtags: MutableMap<String, String>,
        previousTracks: List<Track>
    ): Pair<List<String>, Boolean> {
        val result = ArrayList<String>()
        val seen = HashSet<String>()
        var notModifiedOnly = true
        var offset = 0
        while (true) {
            val key = listItemsEtagKey(listId, offset)
            val fetched = client.fetchListItemsConditional(
                listId = listId,
                limit = LIST_ITEMS_PAGE_SIZE,
                offset = offset,
                ifNoneMatch = requestEtags[key],
                timing = timing
            )
            val page: ListItemsPage
            if (fetched.notModified) {
                val slice = previousTracks.drop(offset).take(LIST_ITEMS_PAGE_SIZE)
                val total = previousTracks.size
                val hasMore = slice.isNotEmpty() && offset + slice.size < total
                page = ListItemsPage(
                    items = slice.mapIndexed { index, track ->
                        ListItem(position = offset + index, available = true, track = track)
                    },
                    limit = LIST_ITEMS_PAGE_SIZE,
                    offset = offset,
                    total = total,
                    nextOffset = if (hasMore) offset + LIST_ITEMS_PAGE_SIZE else null,
                    hasMore = hasMore,
                    etag = fetched.etag
                )
                fetched.etag?.let { newEtags[key] = it }
            } else {
                notModifiedOnly = false
                page = fetched.data
                    ?: ListItemsPage(emptyList(), LIST_ITEMS_PAGE_SIZE, offset, 0, null, false)
                val etag = fetched.etag
                if (etag != null) newEtags[key] = etag else newEtags.remove(key)
            }
            for (item in page.items) {
                if (seen.add(item.track.id)) result.add(item.track.id)
            }
            if (!page.hasMore || page.items.isEmpty()) break
            val next = page.nextOffset ?: (page.offset + page.items.size)
            if (next <= offset) break
            offset = next
        }
        return (if (notModifiedOnly) previousTracks.map { it.id } else result) to notModifiedOnly
    }

    fun listById(id: Int): CatalogList? = lists.firstOrNull { it.id == id }

    suspend fun createList(name: String): UserList {
        val created = withContext(Dispatchers.IO) { writeClient.createList(name) }
        val newList = CatalogList(
            id = created.id,
            title = created.displayName,
            tracks = emptyList(),
            etag = created.etag,
            revision = created.revision,
            trackCount = created.trackCount,
            sharedReadonly = created.sharedReadonly,
            canEdit = created.canEdit
        )
        lists = (lists + newList).sortedWith { a, b -> CatalogGrouping.compareNatural(a.title, b.title) }
        persistSnapshot()
        return created
    }

    suspend fun renameList(id: Int, name: String) {
        val etag = listById(id)?.etag
        val updated = mutate { writeClient.renameList(id, name, etag) }
        lists = lists.map { list ->
            if (list.id == id) {
                list.copy(
                    title = updated.displayName,
                    etag = updated.etag,
                    revision = updated.revision,
                    trackCount = updated.trackCount,
                    sharedReadonly = updated.sharedReadonly,
                    canEdit = updated.canEdit
                )
            } else {
                list
            }
        }.sortedWith { a, b -> CatalogGrouping.compareNatural(a.title, b.title) }
        persistSnapshot()
    }

    suspend fun setListShared(id: Int, shared: Boolean) {
        val etag = listById(id)?.etag
        val updated = mutate { writeClient.setSharedReadonly(id, shared, etag) }
        lists = lists.map { list ->
            if (list.id == id) {
                list.copy(
                    title = updated.displayName,
                    etag = updated.etag,
                    revision = updated.revision,
                    trackCount = updated.trackCount,
                    sharedReadonly = updated.sharedReadonly,
                    canEdit = updated.canEdit
                )
            } else {
                list
            }
        }
        persistSnapshot()
    }

    suspend fun deleteList(id: Int) {
        val etag = listById(id)?.etag
        mutate { writeClient.deleteList(id, etag) }
        lists = lists.filterNot { it.id == id }
        persistSnapshot()
    }

    suspend fun addTracksToList(id: Int, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        val etag = listById(id)?.etag
        val result = mutate { writeClient.addTracks(id, trackIds, etag) }
        val byId = tracks.associateBy { it.id }
        lists = lists.map { list ->
            if (list.id != id) return@map list
            val existing = list.tracks.mapTo(HashSet()) { it.id }
            val addedTracks = result.added.mapNotNull { trackId ->
                if (existing.add(trackId)) byId[trackId] else null
            }
            list.copy(
                tracks = list.tracks + addedTracks,
                etag = result.etag,
                revision = result.revision,
                trackCount = result.trackCount
            )
        }
        persistSnapshot()
    }

    suspend fun removeTrackFromList(id: Int, trackId: String) {
        val etag = listById(id)?.etag
        val result = mutate { writeClient.removeTrack(id, trackId, etag) }
        lists = lists.map { list ->
            if (list.id != id) return@map list
            list.copy(
                tracks = if (result.removed) list.tracks.filterNot { it.id == trackId } else list.tracks,
                etag = result.etag,
                revision = result.revision,
                trackCount = result.trackCount
            )
        }
        persistSnapshot()
    }

    /**
     * Deshace un "quitar": vuelve a agregar el tema y lo devuelve a su posición
     * original dentro de la playlist.
     */
    suspend fun restoreTrackToList(id: Int, trackId: String, index: Int) {
        addTracksToList(id, listOf(trackId))
        val current = listById(id) ?: return
        val existing = current.tracks.map { it.id }
        val desired = existing.filterNot { it == trackId }.toMutableList()
        val target = index.coerceIn(0, desired.size)
        desired.add(target, trackId)
        if (desired != existing) {
            reorderListTracks(id, desired)
        }
    }

    suspend fun reorderListTracks(id: Int, trackIds: List<String>) {
        val etag = listById(id)?.etag
        val result = mutate { writeClient.reorderTracks(id, trackIds, etag) }
        val byId = tracks.associateBy { it.id }
        lists = lists.map { list ->
            if (list.id != id) return@map list
            val reordered = result.trackIds.mapNotNull { byId[it] }
            list.copy(
                tracks = reordered,
                etag = result.etag,
                revision = result.revision,
                trackCount = result.trackCount
            )
        }
        persistSnapshot()
    }

    private suspend fun <T> mutate(block: () -> T): T {
        return try {
            withContext(Dispatchers.IO) { block() }
        } catch (e: ListWriteException) {
            if (e.kind == ListWriteErrorKind.PRECONDITION_FAILED) {
                runCatching { refresh() }
            }
            throw e
        }
    }

    private fun persistSnapshot() {
        if (accessRevoked) return
        val snapshot = CatalogSnapshot(tracks, lists, likesCapability, likedTracks, etags.toMap())
        CatalogMemoryCache.put(config, snapshot, memoryScope)
        if (diskCache != null) {
            if (asyncDiskWrites) {
                scheduleDiskSave(snapshot, diagnostics)
            } else {
                diskCache.save(snapshot, diagnostics)
            }
            diskSaved = true
        }
        hasCachedData = hasCachedData || tracks.isNotEmpty() || lists.isNotEmpty() || likedTracks.isNotEmpty()
    }

    private fun scheduleDiskSave(snapshot: CatalogSnapshot, diagnostics: LibraryDiagnostics?) {
        val shouldStart = synchronized(diskSaveLock) {
            pendingDiskSnapshot = snapshot
            pendingDiskDiagnostics = diagnostics
            pendingDiskVersion++
            if (diskSaveRunning) {
                false
            } else {
                diskSaveRunning = true
                true
            }
        }
        if (!shouldStart) return
        fetchScope.launch {
            while (true) {
                var version = 0
                var pending: CatalogSnapshot? = null
                var pendingDiag: LibraryDiagnostics? = null
                synchronized(diskSaveLock) {
                    if (pendingDiskVersion <= writtenDiskVersion) {
                        diskSaveRunning = false
                        return@launch
                    }
                    version = pendingDiskVersion
                    pending = pendingDiskSnapshot
                    pendingDiag = pendingDiskDiagnostics
                }
                val snap = pending ?: break
                runCatching { diskCache?.save(snap, pendingDiag) }
                synchronized(diskSaveLock) {
                    writtenDiskVersion = version
                    if (pendingDiskVersion <= writtenDiskVersion) {
                        diskSaveRunning = false
                        return@launch
                    }
                }
            }
            synchronized(diskSaveLock) { diskSaveRunning = false }
        }
    }

    private companion object {
        const val TRACKS_PAGE_SIZE = 200
        const val LIST_ITEMS_PAGE_SIZE = 500
        const val LIKES_PAGE_SIZE = 200
        const val LISTS_ETAG_KEY = "lists"

        fun tracksEtagKey(offset: Int): String = "tracks:$TRACKS_PAGE_SIZE:$offset"
        fun likesEtagKey(offset: Int): String = "likes:$LIKES_PAGE_SIZE:$offset"
        fun listItemsEtagKey(listId: Int, offset: Int): String =
            "list_items:$listId:$LIST_ITEMS_PAGE_SIZE:$offset"
        const val DEFAULT_ERROR = "No se pudo cargar la biblioteca. Verificá la conexión con la PC."
        const val DEFAULT_LIKES_ERROR = "No se pudieron cargar tus me gusta. Verificá la conexión con la PC."
        const val DEFAULT_LIKE_ERROR = "No se pudo actualizar me gusta. Intentá de nuevo."
        const val REVOKED_ERROR = "El acceso ya no es válido. Vinculá este dispositivo de nuevo."
    }
}
