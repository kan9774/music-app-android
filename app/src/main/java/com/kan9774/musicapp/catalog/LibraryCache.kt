package com.kan9774.musicapp.catalog

import android.content.Context
import com.kan9774.musicapp.api.Track
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Identidad del perfil dueño de una copia local de la biblioteca. */
data class LibraryProfile(
    val id: Int?,
    val name: String
) {
    /** Clave estable para separar cachés por perfil (id si existe, si no el nombre). */
    val key: String
        get() = if (id != null) "id:$id" else "name:${name.trim()}"

    val displayName: String
        get() = name.trim()
}

/** Servidor + perfil: separa la caché en disco de cada combinación. */
data class CatalogCacheIdentity(
    val host: String,
    val port: Int,
    val profile: LibraryProfile
) {
    val serverKey: String
        get() = "$host:$port"

    val scopeKey: String
        get() = "$serverKey|${profile.key}"
}

/** Copia local leída del disco junto con el tiempo que tardó en mostrarse. */
data class CatalogCacheLoad(
    val snapshot: CatalogSnapshot,
    val diagnostics: LibraryDiagnostics?,
    val loadMs: Long = 0L,
    val savedAtMillis: Long = 0L
)

/** Backend de caché de biblioteca; desacoplado de Android para poder probarlo. */
interface CatalogCache {
    val scopeKey: String
    fun load(): CatalogCacheLoad?
    fun save(snapshot: CatalogSnapshot, diagnostics: LibraryDiagnostics?)
    fun clear()
}

internal fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/**
 * Código JSON de la biblioteca guardada en disco. No incluye el token ni datos
 * de conexión sensibles: solo identidad de servidor/perfil y el catálogo.
 */
object CatalogCacheCodec {
    const val VERSION = 2

    fun encode(
        identity: CatalogCacheIdentity,
        snapshot: CatalogSnapshot,
        diagnostics: LibraryDiagnostics?,
        savedAtMillis: Long = System.currentTimeMillis()
    ): String = JSONObject().apply {
        put("version", VERSION)
        put("saved_at_ms", savedAtMillis)
        put("server", JSONObject().apply {
            put("host", identity.host)
            put("port", identity.port)
        })
        put("profile", JSONObject().apply {
            if (identity.profile.id != null) put("id", identity.profile.id) else put("id", JSONObject.NULL)
            put("name", identity.profile.name)
        })
        put("likes_capability", snapshot.likesCapability ?: JSONObject.NULL)
        put("tracks", JSONArray().also { array ->
            snapshot.tracks.forEach { array.put(encodeTrack(it)) }
        })
        put("lists", JSONArray().also { array ->
            snapshot.lists.forEach { list ->
                array.put(JSONObject().apply {
                    put("id", list.id)
                    put("title", list.title)
                    putNullable("etag", list.etag)
                    putNullable("revision", list.revision)
                    putNullable("track_count", list.trackCount)
                    put("shared_readonly", list.sharedReadonly)
                    put("can_edit", list.canEdit)
                    put("tracks", JSONArray().also { tracks ->
                        list.tracks.forEach { tracks.put(encodeTrack(it)) }
                    })
                })
            }
        })
        put("liked_tracks", JSONArray().also { array ->
            snapshot.likedTracks.forEach { array.put(encodeTrack(it)) }
        })
        put("etags", JSONObject().also { etags ->
            snapshot.etags.forEach { (key, value) -> etags.put(key, value) }
        })
        diagnostics?.let { d ->
            put("diagnostics", JSONObject().apply {
                put("server_response_ms", d.serverResponseMs)
                put("download_ms", d.downloadMs)
                put("downloaded_bytes", d.downloadedBytes)
                put("json_parse_ms", d.jsonParseMs)
                putNullable("build_list_ms", d.buildListMs)
                put("track_count", d.trackCount)
                put("request_count", d.requestCount)
                put("not_modified_count", d.notModifiedCount)
                put("full_download_count", d.fullDownloadCount)
                put("timestamp_ms", d.timestampMillis)
                putNullable("from_disk_ms", d.fromDiskMs)
                putNullable("library_visible_ms", d.libraryVisibleMs)
            })
        }
    }.toString()

    fun decode(raw: String, expected: CatalogCacheIdentity? = null): CatalogCacheLoad? {
        return try {
            val root = JSONObject(raw)
            val version = root.optInt("version", -1)
            if (version < 1 || version > VERSION) return null

            val server = root.getJSONObject("server")
            val host = server.getString("host")
            val port = server.getInt("port")
            val profileObject = root.getJSONObject("profile")
            val profileId = profileObject.nullableInt("id")
            val profileName = profileObject.nullableString("name").orEmpty()
            val profile = LibraryProfile(id = profileId, name = profileName)

            if (expected != null) {
                if (host != expected.host || port != expected.port) return null
                if (profile.key != expected.profile.key) return null
            }

            val tracksArray = root.getJSONArray("tracks")
            val tracks = ArrayList<Track>(tracksArray.length())
            for (i in 0 until tracksArray.length()) {
                tracks.add(decodeTrack(tracksArray.getJSONObject(i)))
            }

            val listsArray = root.getJSONArray("lists")
            val lists = ArrayList<CatalogList>(listsArray.length())
            for (i in 0 until listsArray.length()) {
                val listObject = listsArray.getJSONObject(i)
                val listTracksArray = listObject.getJSONArray("tracks")
                val listTracks = ArrayList<Track>(listTracksArray.length())
                for (j in 0 until listTracksArray.length()) {
                    listTracks.add(decodeTrack(listTracksArray.getJSONObject(j)))
                }
                lists.add(
                    CatalogList(
                        id = listObject.getInt("id"),
                        title = listObject.getString("title"),
                        tracks = listTracks,
                        etag = listObject.nullableString("etag"),
                        revision = listObject.nullableInt("revision"),
                        trackCount = listObject.nullableInt("track_count"),
                        sharedReadonly = listObject.optBoolean("shared_readonly", false),
                        canEdit = listObject.optBoolean("can_edit", true)
                    )
                )
            }

            val likedArray = root.getJSONArray("liked_tracks")
            val likedTracks = ArrayList<Track>(likedArray.length())
            for (i in 0 until likedArray.length()) {
                likedTracks.add(decodeTrack(likedArray.getJSONObject(i)))
            }

            val etags = HashMap<String, String>()
            root.optJSONObject("etags")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.nullableString(key)
                    if (!value.isNullOrBlank()) etags[key] = value
                }
            }

            val diagnostics = root.optJSONObject("diagnostics")?.let { d ->
                LibraryDiagnostics(
                    serverResponseMs = d.optLong("server_response_ms", 0L),
                    downloadMs = d.optLong("download_ms", 0L),
                    downloadedBytes = d.optLong("downloaded_bytes", 0L),
                    jsonParseMs = d.optLong("json_parse_ms", 0L),
                    buildListMs = d.nullableLong("build_list_ms"),
                    trackCount = d.optInt("track_count", tracks.size),
                    requestCount = d.optInt("request_count", 0),
                    notModifiedCount = d.optInt("not_modified_count", 0),
                    fullDownloadCount = d.optInt("full_download_count", 0),
                    timestampMillis = d.optLong("timestamp_ms", 0L),
                    fromDiskMs = d.nullableLong("from_disk_ms"),
                    libraryVisibleMs = d.nullableLong("library_visible_ms")
                )
            }

            CatalogCacheLoad(
                snapshot = CatalogSnapshot(
                    tracks = tracks,
                    lists = lists,
                    likesCapability = root.nullableBoolean("likes_capability"),
                    likedTracks = likedTracks,
                    etags = etags
                ),
                diagnostics = diagnostics,
                savedAtMillis = root.optLong("saved_at_ms", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeTrack(track: Track): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        putNullable("artist", track.artist)
        putNullable("album", track.album)
        putNullable("duration_seconds", track.durationSeconds)
        putNullable("has_cover", track.hasCover)
        putNullable("genre", track.genre)
        putNullable("track_number", track.trackNumber)
    }

    private fun decodeTrack(obj: JSONObject): Track = Track(
        id = obj.getString("id"),
        title = obj.getString("title"),
        artist = obj.nullableString("artist"),
        album = obj.nullableString("album"),
        durationSeconds = obj.nullableDouble("duration_seconds"),
        hasCover = obj.nullableBoolean("has_cover"),
        genre = obj.nullableString("genre"),
        trackNumber = obj.nullableInt("track_number")
    )

    private fun JSONObject.putNullable(key: String, value: Any?) {
        if (value == null) put(key, JSONObject.NULL) else put(key, value)
    }

    private fun JSONObject.nullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key)

    private fun JSONObject.nullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else getInt(key)

    private fun JSONObject.nullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else getLong(key)

    private fun JSONObject.nullableDouble(key: String): Double? =
        if (!has(key) || isNull(key)) null else getDouble(key)

    private fun JSONObject.nullableBoolean(key: String): Boolean? =
        if (!has(key) || isNull(key)) null else getBoolean(key)
}

/**
 * Guarda una copia del catálogo (temas, listas, me gusta y capacidades) en
 * noBackupFilesDir, separada por servidor y perfil. Nunca escribe el token.
 */
class CatalogDiskStore(
    context: Context,
    val identity: CatalogCacheIdentity
) : CatalogCache {
    private val appContext = context.applicationContext

    override val scopeKey: String
        get() = identity.scopeKey

    fun file(): File {
        val serverDir = serverDir(appContext, identity.host, identity.port)
        val profileDir = File(serverDir, "profile-${sha256Hex(identity.profile.key)}")
        return File(profileDir, FILE_NAME)
    }

    @Synchronized
    override fun load(): CatalogCacheLoad? {
        val target = file()
        if (!target.isFile) return null
        val started = System.nanoTime()
        val raw = runCatching { target.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val payload = CatalogCacheCodec.decode(raw, identity) ?: return null
        val elapsed = ((System.nanoTime() - started) / NANOS_PER_MILLI).coerceAtLeast(0L)
        return payload.copy(loadMs = elapsed)
    }

    @Synchronized
    override fun save(snapshot: CatalogSnapshot, diagnostics: LibraryDiagnostics?) {
        runCatching {
            val target = file()
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "$FILE_NAME.tmp")
            temp.writeText(
                CatalogCacheCodec.encode(identity, snapshot, diagnostics),
                Charsets.UTF_8
            )
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                target.writeText(temp.readText(Charsets.UTF_8), Charsets.UTF_8)
                temp.delete()
            }
        }
    }

    @Synchronized
    override fun clear() {
        val profileDir = file().parentFile
        val serverDir = profileDir?.parentFile
        runCatching { profileDir?.deleteRecursively() }
        runCatching {
            if (serverDir != null && serverDir.isDirectory && serverDir.listFiles()?.isEmpty() == true) {
                serverDir.delete()
            }
        }
    }

    companion object {
        private const val CACHE_DIR = "library_cache"
        private const val FILE_NAME = "catalog.json"
        private const val NANOS_PER_MILLI = 1_000_000L

        private fun rootDir(context: Context): File =
            File(context.applicationContext.noBackupFilesDir, CACHE_DIR)

        private fun serverDir(context: Context, host: String, port: Int): File =
            File(rootDir(context), "server-${sha256Hex("$host:$port")}")

        /** Borra todas las copias guardadas de un servidor (todos sus perfiles). */
        @Synchronized
        fun clearServer(context: Context, host: String, port: Int) {
            runCatching { serverDir(context, host, port).deleteRecursively() }
        }

        /** Borra todas las copias de biblioteca del dispositivo. */
        @Synchronized
        fun clearAll(context: Context) {
            runCatching { rootDir(context).deleteRecursively() }
        }
    }
}
