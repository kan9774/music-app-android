package com.kan9774.musicapp.api

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resultado de una petición condicional: si [notModified] es true el servidor
 * respondió 304 y [data] es null (se reutiliza la copia local).
 */
data class ConditionalResult<T>(
    val notModified: Boolean,
    val etag: String?,
    val data: T?
)

/**
 * Cliente HTTP mínimo contra /api/v1 (HTTP plano en la red local/Tailscale).
 * El token viaja solo en la cabecera Authorization: Bearer y nunca se registra.
 */
class LocalApiClient(private val config: ConnectionConfig) {

    fun verifyConnection(): ServerInfo {
        val pingResult = get(ApiUrls.pingUrl(config.host, config.port), authenticated = false)
        if (pingResult.code != 200) {
            throw ApiFailure.fromHttpStatus(pingResult.code, pingResult.body)
        }
        try {
            ApiParser.parsePing(pingResult.body)
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }

        val infoResult = get(ApiUrls.infoUrl(config.host, config.port), authenticated = true)
        if (infoResult.code != 200) {
            throw ApiFailure.fromHttpStatus(infoResult.code, infoResult.body)
        }
        val info = try {
            ApiParser.parseInfo(infoResult.body)
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
        if (info.libraryCapability == false) {
            throw ApiFailure.unexpected(
                200,
                reason = "Respuesta inesperada del servidor (HTTP 200): la API no anuncia la capacidad de biblioteca."
            )
        }
        return info
    }

    fun fetchInfo(timing: ApiTimingRecorder? = null): ServerInfo {
        val result = get(ApiUrls.infoUrl(config.host, config.port), authenticated = true, timing = timing)
        if (result.code != 200) {
            throw ApiFailure.fromHttpStatus(result.code, result.body)
        }
        return try {
            parseTimed(timing) { ApiParser.parseInfo(result.body) }
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
    }

    fun fetchLikes(limit: Int, offset: Int, timing: ApiTimingRecorder? = null): LikesPage {
        return fetchLikesConditional(limit, offset, ifNoneMatch = null, timing = timing).data
            ?: throw ApiFailure.unexpected(304, reason = "Respuesta inesperada del servidor (HTTP 304).")
    }

    fun fetchLikesConditional(
        limit: Int,
        offset: Int,
        ifNoneMatch: String?,
        timing: ApiTimingRecorder? = null
    ): ConditionalResult<LikesPage> = fetchConditional(
        url = ApiUrls.likesUrl(config.host, config.port, limit, offset),
        ifNoneMatch = ifNoneMatch,
        timing = timing,
        parse = { ApiParser.parseLikesPage(it) },
        withEtag = { page, etag -> page.copy(etag = page.etag ?: etag) }
    )

    fun fetchTracks(limit: Int, offset: Int, timing: ApiTimingRecorder? = null): TracksPage {
        return fetchTracksConditional(limit, offset, ifNoneMatch = null, timing = timing).data
            ?: throw ApiFailure.unexpected(304, reason = "Respuesta inesperada del servidor (HTTP 304).")
    }

    fun fetchTracksConditional(
        limit: Int,
        offset: Int,
        ifNoneMatch: String?,
        timing: ApiTimingRecorder? = null
    ): ConditionalResult<TracksPage> = fetchConditional(
        url = ApiUrls.tracksUrl(config.host, config.port, limit, offset),
        ifNoneMatch = ifNoneMatch,
        timing = timing,
        parse = { ApiParser.parseTracksPage(it) },
        withEtag = { page, etag -> page.copy(etag = page.etag ?: etag) }
    )

    fun fetchLists(timing: ApiTimingRecorder? = null): ListsResponse {
        return fetchListsConditional(ifNoneMatch = null, timing = timing).data
            ?: throw ApiFailure.unexpected(304, reason = "Respuesta inesperada del servidor (HTTP 304).")
    }

    fun fetchListsConditional(
        ifNoneMatch: String?,
        timing: ApiTimingRecorder? = null
    ): ConditionalResult<ListsResponse> = fetchConditional(
        url = ApiUrls.listsUrl(config.host, config.port),
        ifNoneMatch = ifNoneMatch,
        timing = timing,
        parse = { ApiParser.parseLists(it) },
        withEtag = { response, etag -> response.copy(etag = response.etag ?: etag) }
    )

    fun fetchListItems(
        listId: Int,
        limit: Int,
        offset: Int,
        timing: ApiTimingRecorder? = null
    ): ListItemsPage {
        return fetchListItemsConditional(listId, limit, offset, ifNoneMatch = null, timing = timing).data
            ?: throw ApiFailure.unexpected(304, reason = "Respuesta inesperada del servidor (HTTP 304).")
    }

    fun fetchListItemsConditional(
        listId: Int,
        limit: Int,
        offset: Int,
        ifNoneMatch: String?,
        timing: ApiTimingRecorder? = null
    ): ConditionalResult<ListItemsPage> = fetchConditional(
        url = ApiUrls.listItemsUrl(config.host, config.port, listId, limit, offset),
        ifNoneMatch = ifNoneMatch,
        timing = timing,
        parse = { ApiParser.parseListItemsPage(it) },
        withEtag = { page, etag -> page.copy(etag = page.etag ?: etag) }
    )

    private fun <T> fetchConditional(
        url: String,
        ifNoneMatch: String?,
        timing: ApiTimingRecorder?,
        parse: (String) -> T,
        withEtag: (T, String?) -> T
    ): ConditionalResult<T> {
        val result = get(
            url,
            authenticated = true,
            timing = timing,
            ifNoneMatch = ifNoneMatch
        )
        if (result.code == 304) {
            return ConditionalResult(notModified = true, etag = result.etag, data = null)
        }
        if (result.code != 200) {
            throw ApiFailure.fromHttpStatus(result.code, result.body)
        }
        val parsed = try {
            parseTimed(timing) { parse(result.body) }
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
        return ConditionalResult(
            notModified = false,
            etag = result.etag,
            data = withEtag(parsed, result.etag)
        )
    }

    private inline fun <T> parseTimed(timing: ApiTimingRecorder?, block: () -> T): T {
        if (timing == null) return block()
        val start = System.nanoTime()
        return try {
            block()
        } finally {
            timing.recordParse(System.nanoTime() - start)
        }
    }

    private data class HttpResult(val code: Int, val body: String, val etag: String?)

    private fun get(
        url: String,
        authenticated: Boolean,
        timing: ApiTimingRecorder? = null,
        ifNoneMatch: String? = null
    ): HttpResult {
        var connection: HttpURLConnection? = null
        try {
            val startedAt = System.nanoTime()
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 12_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                if (authenticated) {
                    setRequestProperty("Authorization", "Bearer ${config.token}")
                }
                if (!ifNoneMatch.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = connection.responseCode
            val headersAt = System.nanoTime()
            val etag = connection.getHeaderField("ETag")
            val body = if (code == 304 || code == 204) {
                ""
            } else {
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }
            val bodyReadAt = System.nanoTime()
            if (timing != null) {
                val bodyBytes = body.toByteArray(Charsets.UTF_8).size.toLong()
                timing.recordNetwork(
                    responseNanos = headersAt - startedAt,
                    downloadNanos = bodyReadAt - headersAt,
                    bodyBytes = bodyBytes,
                    statusCode = code
                )
            }
            return HttpResult(code, body, etag)
        } catch (_: IOException) {
            throw ApiFailure.unreachable()
        } catch (_: IllegalArgumentException) {
            throw ApiFailure.unreachable()
        } catch (_: SecurityException) {
            throw ApiFailure.unreachable()
        } finally {
            connection?.disconnect()
        }
    }
}
