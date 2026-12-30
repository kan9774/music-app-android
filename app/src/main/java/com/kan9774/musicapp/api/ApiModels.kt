package com.kan9774.musicapp.api

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class ApiParseException(message: String) : Exception(message)

data class PingInfo(
    val ok: Boolean,
    val api: String,
    val appName: String?,
    val appVersion: String?,
    val serverName: String?,
    val time: String?
)

data class ServerInfo(
    val serverName: String?,
    val appName: String?,
    val appVersion: String?,
    val apiVersion: String,
    val libraryCapability: Boolean?,
    val pageMax: Int?,
    val likesCapability: Boolean? = null
)

data class Track(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String? = null,
    val durationSeconds: Double? = null,
    val hasCover: Boolean? = null,
    val genre: String? = null,
    val trackNumber: Int? = null
) {
    val displayTitle: String
        get() = title.trim().ifEmpty { "Sin título" }

    val displayArtist: String
        get() = artist?.trim().orEmpty().ifEmpty { "Artista desconocido" }

    val displayAlbum: String
        get() = album?.trim().orEmpty().ifEmpty { "Sin álbum" }
}

data class UserList(
    val id: Int,
    val name: String,
    val trackCount: Int,
    val revision: Int? = null,
    val etag: String? = null,
    val sharedReadonly: Boolean = false,
    val canEdit: Boolean = true
) {
    val displayName: String
        get() = name.trim().ifEmpty { "Lista sin nombre" }
}

data class AddTracksResult(
    val listId: Int,
    val revision: Int,
    val etag: String,
    val added: List<String>,
    val skipped: List<String>,
    val trackCount: Int,
    val libraryRevision: Int?
)

data class RemoveTrackResult(
    val listId: Int,
    val revision: Int,
    val etag: String,
    val removed: Boolean,
    val trackCount: Int,
    val libraryRevision: Int?
)

data class ReorderResult(
    val listId: Int,
    val revision: Int,
    val etag: String,
    val trackIds: List<String>,
    val trackCount: Int
)

data class ListsResponse(
    val items: List<UserList>,
    val total: Int?,
    val libraryRevision: Int?,
    val etag: String? = null
)

data class ListItem(
    val position: Int,
    val available: Boolean?,
    val track: Track
)

data class ListItemsPage(
    val items: List<ListItem>,
    val limit: Int,
    val offset: Int,
    val total: Int,
    val nextOffset: Int?,
    val hasMore: Boolean,
    val etag: String? = null
)

data class TracksPage(
    val items: List<Track>,
    val limit: Int,
    val offset: Int,
    val total: Int,
    val nextOffset: Int?,
    val hasMore: Boolean,
    val etag: String? = null
)

data class LikedTrack(
    val likedAt: String?,
    val track: Track
)

data class LikesPage(
    val items: List<LikedTrack>,
    val limit: Int,
    val offset: Int,
    val total: Int,
    val nextOffset: Int?,
    val hasMore: Boolean,
    val libraryRevision: Int?,
    val etag: String? = null
)

data class LikeResult(
    val id: String,
    val liked: Boolean,
    val likedAt: String?
)

data class ApiErrorBody(
    val code: String?,
    val message: String?
)

data class AccessRequestResult(
    val requestId: String,
    val claimToken: String,
    val status: String,
    val deviceName: String,
    val message: String?
)

data class AccessClaimResult(
    val status: String,
    val requestId: String,
    val alreadyClaimed: Boolean,
    val token: String?,
    val deviceId: Int?,
    val deviceName: String,
    val profileName: String,
    val profileRole: String
)

data class ProfileMe(
    val profileId: Int?,
    val profileName: String,
    val role: String,
    val isAdmin: Boolean,
    val deviceName: String,
    val legacyToken: Boolean
)

object ApiParser {
    fun parsePing(body: String): PingInfo {
        val json = parseObject(body)
        val ok = optBoolean(json, "ok")
            ?: throw ApiParseException("Falta el campo 'ok'.")
        if (!ok) throw ApiParseException("El servidor no respondió ok=true.")
        val api = optString(json, "api")
            ?: throw ApiParseException("Falta el campo 'api'.")
        if (api != "v1") throw ApiParseException("La API no es v1.")
        return PingInfo(
            ok = true,
            api = api,
            appName = optString(json, "app_name"),
            appVersion = optString(json, "app_version"),
            serverName = optString(json, "server_name"),
            time = optString(json, "time")
        )
    }

    fun parseInfo(body: String): ServerInfo {
        val json = parseObject(body)
        val apiObject = json.optJSONObject("api")
            ?: throw ApiParseException("Falta el objeto 'api'.")
        val version = optString(apiObject, "version")
            ?: throw ApiParseException("Falta 'api.version'.")
        if (version != "v1") throw ApiParseException("La API no es v1.")
        val capabilities = json.optJSONObject("capabilities")
        val limits = json.optJSONObject("limits")
        return ServerInfo(
            serverName = optString(json, "server_name"),
            appName = optString(json, "app_name"),
            appVersion = optString(json, "app_version"),
            apiVersion = version,
            libraryCapability = capabilities?.let { optBoolean(it, "library") },
            pageMax = limits?.let { optInt(it, "page_max") },
            likesCapability = capabilities?.let { optBoolean(it, "likes") }
        )
    }

    fun parseLikesPage(body: String): LikesPage {
        val json = parseObject(body)
        val itemsArray = json.optJSONArray("items")
            ?: throw ApiParseException("Falta el arreglo 'items'.")
        val items = ArrayList<LikedTrack>(itemsArray.length())
        for (i in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(i)
                ?: throw ApiParseException("El elemento $i no es un objeto.")
            val track = item.optJSONObject("track")
                ?: throw ApiParseException("El elemento $i no tiene 'track'.")
            items.add(
                LikedTrack(
                    likedAt = optString(item, "liked_at"),
                    track = parseTrack(track)
                )
            )
        }
        val page = json.optJSONObject("page")
            ?: throw ApiParseException("Falta el objeto 'page'.")
        val limit = optInt(page, "limit") ?: throw ApiParseException("Falta 'page.limit'.")
        val offset = optInt(page, "offset") ?: throw ApiParseException("Falta 'page.offset'.")
        val total = optInt(page, "total") ?: throw ApiParseException("Falta 'page.total'.")
        val hasMore = optBoolean(page, "has_more")
            ?: throw ApiParseException("Falta 'page.has_more'.")
        return LikesPage(
            items = items,
            limit = limit,
            offset = offset,
            total = total,
            nextOffset = optInt(page, "next_offset"),
            hasMore = hasMore,
            libraryRevision = optInt(json, "library_revision"),
            etag = optString(json, "etag")
        )
    }

    fun parseLikeResult(body: String): LikeResult {
        val json = parseObject(body)
        val id = optString(json, "id") ?: throw ApiParseException("Falta el campo 'id'.")
        val liked = optBoolean(json, "liked") ?: throw ApiParseException("Falta el campo 'liked'.")
        return LikeResult(
            id = id,
            liked = liked,
            likedAt = optString(json, "liked_at")
        )
    }

    fun parseTracksPage(body: String): TracksPage {
        val json = parseObject(body)
        val itemsArray = json.optJSONArray("items")
            ?: throw ApiParseException("Falta el arreglo 'items'.")
        val items = ArrayList<Track>(itemsArray.length())
        for (i in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(i)
                ?: throw ApiParseException("El ítem $i no es un objeto.")
            items.add(parseTrack(item))
        }
        val page = json.optJSONObject("page")
            ?: throw ApiParseException("Falta el objeto 'page'.")
        val limit = optInt(page, "limit") ?: throw ApiParseException("Falta 'page.limit'.")
        val offset = optInt(page, "offset") ?: throw ApiParseException("Falta 'page.offset'.")
        val total = optInt(page, "total") ?: throw ApiParseException("Falta 'page.total'.")
        val hasMore = optBoolean(page, "has_more")
            ?: throw ApiParseException("Falta 'page.has_more'.")
        val nextOffset = optInt(page, "next_offset")
        return TracksPage(
            items = items,
            limit = limit,
            offset = offset,
            total = total,
            nextOffset = nextOffset,
            hasMore = hasMore,
            etag = optString(json, "etag")
        )
    }

    fun parseTrack(obj: JSONObject): Track {
        val id = optString(obj, "id") ?: throw ApiParseException("El tema no tiene 'id'.")
        val title = optString(obj, "title") ?: throw ApiParseException("El tema no tiene 'title'.")
        return Track(
            id = id,
            title = title,
            artist = optString(obj, "artist"),
            album = optString(obj, "album"),
            durationSeconds = optDouble(obj, "duration_seconds"),
            hasCover = optBoolean(obj, "has_cover"),
            genre = optString(obj, "genre"),
            trackNumber = optInt(obj, "track_number")
        )
    }

    fun parseLists(body: String): ListsResponse {
        val json = parseObject(body)
        val itemsArray = json.optJSONArray("items")
            ?: throw ApiParseException("Falta el arreglo 'items'.")
        val items = ArrayList<UserList>(itemsArray.length())
        for (i in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(i)
                ?: throw ApiParseException("La lista $i no es un objeto.")
            items.add(parseUserList(item))
        }
        return ListsResponse(
            items = items,
            total = optInt(json, "total"),
            libraryRevision = optInt(json, "library_revision"),
            etag = optString(json, "etag")
        )
    }

    fun parseListItemsPage(body: String): ListItemsPage {
        val json = parseObject(body)
        val itemsArray = json.optJSONArray("items")
            ?: throw ApiParseException("Falta el arreglo 'items'.")
        val items = ArrayList<ListItem>(itemsArray.length())
        for (i in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(i)
                ?: throw ApiParseException("El ítem $i no es un objeto.")
            val track = item.optJSONObject("track")
                ?: throw ApiParseException("El ítem $i no tiene 'track'.")
            items.add(
                ListItem(
                    position = optInt(item, "position") ?: i,
                    available = optBoolean(item, "available"),
                    track = parseTrack(track)
                )
            )
        }
        val page = json.optJSONObject("page")
            ?: throw ApiParseException("Falta el objeto 'page'.")
        val limit = optInt(page, "limit") ?: throw ApiParseException("Falta 'page.limit'.")
        val offset = optInt(page, "offset") ?: throw ApiParseException("Falta 'page.offset'.")
        val total = optInt(page, "total") ?: throw ApiParseException("Falta 'page.total'.")
        val hasMore = optBoolean(page, "has_more")
            ?: throw ApiParseException("Falta 'page.has_more'.")
        return ListItemsPage(
            items = items,
            limit = limit,
            offset = offset,
            total = total,
            nextOffset = optInt(page, "next_offset"),
            hasMore = hasMore,
            etag = optString(json, "etag")
        )
    }

    fun parseUserList(body: String): UserList = parseUserList(parseObject(body))

    fun parseAddTracksResult(body: String): AddTracksResult {
        val json = parseObject(body)
        return AddTracksResult(
            listId = optInt(json, "list_id") ?: throw ApiParseException("Falta 'list_id'."),
            revision = optInt(json, "revision") ?: throw ApiParseException("Falta 'revision'."),
            etag = optString(json, "etag") ?: throw ApiParseException("Falta 'etag'."),
            added = parseStringList(json.optJSONArray("added")),
            skipped = parseSkippedIds(json.optJSONArray("skipped")),
            trackCount = optInt(json, "track_count") ?: throw ApiParseException("Falta 'track_count'."),
            libraryRevision = optInt(json, "library_revision")
        )
    }

    fun parseRemoveTrackResult(body: String): RemoveTrackResult {
        val json = parseObject(body)
        return RemoveTrackResult(
            listId = optInt(json, "list_id") ?: throw ApiParseException("Falta 'list_id'."),
            revision = optInt(json, "revision") ?: throw ApiParseException("Falta 'revision'."),
            etag = optString(json, "etag") ?: throw ApiParseException("Falta 'etag'."),
            removed = optBoolean(json, "removed") ?: throw ApiParseException("Falta 'removed'."),
            trackCount = optInt(json, "track_count") ?: throw ApiParseException("Falta 'track_count'."),
            libraryRevision = optInt(json, "library_revision")
        )
    }

    fun parseReorderResult(body: String): ReorderResult {
        val json = parseObject(body)
        return ReorderResult(
            listId = optInt(json, "list_id") ?: throw ApiParseException("Falta 'list_id'."),
            revision = optInt(json, "revision") ?: throw ApiParseException("Falta 'revision'."),
            etag = optString(json, "etag") ?: throw ApiParseException("Falta 'etag'."),
            trackIds = parseStringList(json.optJSONArray("track_ids")),
            trackCount = optInt(json, "track_count") ?: throw ApiParseException("Falta 'track_count'.")
        )
    }

    private fun parseUserList(obj: JSONObject): UserList {
        val id = optInt(obj, "id") ?: throw ApiParseException("La lista no tiene 'id'.")
        val name = optString(obj, "name") ?: throw ApiParseException("La lista no tiene 'name'.")
        val trackCount = optInt(obj, "track_count")
            ?: throw ApiParseException("La lista no tiene 'track_count'.")
        return UserList(
            id = id,
            name = name,
            trackCount = trackCount,
            revision = optInt(obj, "revision"),
            etag = optString(obj, "etag"),
            sharedReadonly = optBoolean(obj, "shared_readonly") ?: false,
            canEdit = optBoolean(obj, "can_edit") ?: true
        )
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.opt(i)
            if (value is String) result.add(value)
        }
        return result
    }

    private fun parseSkippedIds(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val item = array.opt(i)
            when (item) {
                is String -> result.add(item)
                is JSONObject -> optString(item, "id")?.let { result.add(it) }
            }
        }
        return result
    }

    fun parseAccessRequest(body: String): AccessRequestResult {
        val json = parseObject(body)
        val requestId = optString(json, "request_id")
            ?: throw ApiParseException("Falta 'request_id'.")
        val claimToken = optString(json, "claim_token")
            ?: throw ApiParseException("Falta 'claim_token'.")
        return AccessRequestResult(
            requestId = requestId,
            claimToken = claimToken,
            status = optString(json, "status") ?: "pending",
            deviceName = optString(json, "device_name").orEmpty(),
            message = optString(json, "message")
        )
    }

    fun parseAccessClaim(body: String): AccessClaimResult {
        val json = parseObject(body)
        val status = optString(json, "status")
            ?: throw ApiParseException("Falta 'status'.")
        val profile = json.optJSONObject("profile")
        return AccessClaimResult(
            status = status,
            requestId = optString(json, "request_id").orEmpty(),
            alreadyClaimed = optBoolean(json, "already_claimed") ?: false,
            token = optString(json, "token"),
            deviceId = optInt(json, "device_id"),
            deviceName = optString(json, "device_name").orEmpty(),
            profileName = profile?.let { optString(it, "name") }.orEmpty(),
            profileRole = profile?.let { optString(it, "role") }.orEmpty()
        )
    }

    fun parseProfileMe(body: String): ProfileMe {
        val json = parseObject(body)
        val profile = json.optJSONObject("profile")
            ?: throw ApiParseException("Falta el objeto 'profile'.")
        val device = json.optJSONObject("device")
        return ProfileMe(
            profileId = optInt(profile, "id"),
            profileName = optString(profile, "name").orEmpty(),
            role = optString(profile, "role").orEmpty(),
            isAdmin = optBoolean(profile, "is_admin") ?: false,
            deviceName = device?.let { optString(it, "name") }.orEmpty(),
            legacyToken = optBoolean(json, "legacy_token") ?: false
        )
    }

    fun parseApiError(body: String?): ApiErrorBody? {
        if (body.isNullOrBlank()) return null
        return try {
            val root = JSONObject(body)
            val error = root.optJSONObject("error") ?: return null
            ApiErrorBody(code = optString(error, "code"), message = optString(error, "message"))
        } catch (_: JSONException) {
            null
        }
    }

    private fun parseObject(body: String): JSONObject {
        return try {
            JSONObject(body)
        } catch (e: JSONException) {
            throw ApiParseException("La respuesta no es JSON válido.")
        }
    }

    private fun optString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.get(key)
        if (value !is String) throw ApiParseException("El campo '$key' no es texto.")
        return value
    }

    private fun optInt(obj: JSONObject, key: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.get(key)
        if (value !is Number) throw ApiParseException("El campo '$key' no es un número.")
        return value.toInt()
    }

    private fun optDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.get(key)
        if (value !is Number) throw ApiParseException("El campo '$key' no es un número.")
        return value.toDouble()
    }

    private fun optBoolean(obj: JSONObject, key: String): Boolean? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.get(key)
        if (value !is Boolean) throw ApiParseException("El campo '$key' no es booleano.")
        return value
    }
}
