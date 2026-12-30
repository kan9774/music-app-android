package com.kan9774.musicapp.api

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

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
        val result = get(
            ApiUrls.likesUrl(config.host, config.port, limit, offset),
            authenticated = true,
            timing = timing
        )
        if (result.code != 200) {
            throw ApiFailure.fromHttpStatus(result.code, result.body)
        }
        return try {
            parseTimed(timing) { ApiParser.parseLikesPage(result.body) }
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
    }

    fun fetchTracks(limit: Int, offset: Int, timing: ApiTimingRecorder? = null): TracksPage {
        val result = get(
            ApiUrls.tracksUrl(config.host, config.port, limit, offset),
            authenticated = true,
            timing = timing
        )
        if (result.code != 200) {
            throw ApiFailure.fromHttpStatus(result.code, result.body)
        }
        return try {
            parseTimed(timing) { ApiParser.parseTracksPage(result.body) }
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
    }

    fun fetchLists(timing: ApiTimingRecorder? = null): ListsResponse {
        val result = get(
            ApiUrls.listsUrl(config.host, config.port),
            authenticated = true,
            timing = timing
        )
        if (result.code != 200) {
            throw ApiFailure.fromHttpStatus(result.code, result.body)
        }
        return try {
            parseTimed(timing) { ApiParser.parseLists(result.body) }
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
    }

    fun fetchListItems(
        listId: Int,
        limit: Int,
        offset: Int,
        timing: ApiTimingRecorder? = null
    ): ListItemsPage {
        val result = get(
            ApiUrls.listItemsUrl(config.host, config.port, listId, limit, offset),
            authenticated = true,
            timing = timing
        )
        if (result.code != 200) {
            throw ApiFailure.fromHttpStatus(result.code, result.body)
        }
        return try {
            parseTimed(timing) { ApiParser.parseListItemsPage(result.body) }
        } catch (e: ApiParseException) {
            throw ApiFailure.fromParseError(200, e)
        }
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

    private data class HttpResult(val code: Int, val body: String)

    private fun get(
        url: String,
        authenticated: Boolean,
        timing: ApiTimingRecorder? = null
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
            }
            val code = connection.responseCode
            val headersAt = System.nanoTime()
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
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
            return HttpResult(code, body)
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
