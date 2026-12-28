package com.kan9774.musicapp.api

import java.net.URLEncoder
import java.util.Locale

/** Datos de conexión guardados en el dispositivo. */
data class ConnectionConfig(
    val host: String,
    val port: Int = ApiUrls.DEFAULT_PORT,
    val token: String
) {
    val baseUrl: String
        get() = ApiUrls.baseUrl(host, port)
}

/**
 * Armado de URLs del contrato /api/v1. Sin dependencias de Android para poder
 * probarlo en tests JVM.
 */
object ApiUrls {
    const val DEFAULT_PORT = 8787
    const val API_PREFIX = "/api/v1"

    fun normalizeHost(raw: String): String? {
        var text = raw.trim()
        if (text.isEmpty()) return null

        val lower = text.lowercase(Locale.ROOT)
        if (lower.startsWith("http://")) {
            text = text.substring("http://".length)
        } else if (lower.startsWith("https://")) {
            text = text.substring("https://".length)
        } else if (text.contains("://")) {
            return null
        }

        text = text.trimEnd('/')
        if (text.isEmpty()) return null
        if (text.any { it.isWhitespace() || it == '/' || it == '?' || it == '#' || it == '@' }) return null
        // Se acepta IPv6 entre corchetes o un host sin puerto embebido.
        if (text.startsWith("[") && text.endsWith("]")) {
            val inner = text.substring(1, text.length - 1)
            if (inner.isEmpty() || inner.any { it != ':' && !it.isLetterOrDigit() && it != '.' }) return null
            return text
        }
        if (text.contains(':')) return null
        return text
    }

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun baseUrl(host: String, port: Int): String = "http://$host:$port"

    fun pingUrl(host: String, port: Int): String = "${baseUrl(host, port)}$API_PREFIX/ping"

    fun infoUrl(host: String, port: Int): String = "${baseUrl(host, port)}$API_PREFIX/info"

    fun tracksUrl(host: String, port: Int, limit: Int, offset: Int): String {
        require(limit > 0) { "limit debe ser positivo" }
        require(offset >= 0) { "offset no puede ser negativo" }
        return "${baseUrl(host, port)}$API_PREFIX/tracks?limit=$limit&offset=$offset"
    }

    fun listsUrl(host: String, port: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/lists"

    fun likesUrl(host: String, port: Int, limit: Int, offset: Int): String {
        require(limit > 0) { "limit debe ser positivo" }
        require(offset >= 0) { "offset no puede ser negativo" }
        return "${baseUrl(host, port)}$API_PREFIX/likes?limit=$limit&offset=$offset"
    }

    fun likeUrl(host: String, port: Int, trackId: String): String =
        "${baseUrl(host, port)}$API_PREFIX/likes/${encodePathSegment(trackId)}"

    fun listItemsUrl(host: String, port: Int, listId: Int, limit: Int, offset: Int): String {
        require(limit > 0) { "limit debe ser positivo" }
        require(offset >= 0) { "offset no puede ser negativo" }
        return "${listItemsBaseUrl(host, port, listId)}?limit=$limit&offset=$offset"
    }

    fun listUrl(host: String, port: Int, listId: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/lists/$listId"

    fun listItemsBaseUrl(host: String, port: Int, listId: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/lists/$listId/items"

    fun listItemUrl(host: String, port: Int, listId: Int, trackId: String): String =
        "${listItemsBaseUrl(host, port, listId)}/${encodePathSegment(trackId)}"

    fun listOrderUrl(host: String, port: Int, listId: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/lists/$listId/order"

    fun accessRequestUrl(host: String, port: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/access/request"

    fun accessClaimUrl(host: String, port: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/access/claim"

    fun profileMeUrl(host: String, port: Int): String =
        "${baseUrl(host, port)}$API_PREFIX/profiles/me"

    fun invitePageUrl(host: String, port: Int): String =
        "${baseUrl(host, port)}/invite"

    fun trackAudioUrl(config: ConnectionConfig, trackId: String): String {
        val encodedId = encodePathSegment(trackId)
        return "${config.baseUrl}$API_PREFIX/tracks/$encodedId/audio"
    }

    const val MIN_COVER_SIZE = 1
    const val MAX_COVER_SIZE = 1200
    const val LIST_COVER_SIZE = 96
    const val PLAYER_COVER_SIZE = 600

    fun trackCoverUrl(config: ConnectionConfig, trackId: String, size: Int = 300): String {
        require(size in MIN_COVER_SIZE..MAX_COVER_SIZE) { "size de portada fuera de rango" }
        val encodedId = encodePathSegment(trackId)
        return "${config.baseUrl}$API_PREFIX/tracks/$encodedId/cover?size=$size"
    }

    fun encodePathSegment(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
