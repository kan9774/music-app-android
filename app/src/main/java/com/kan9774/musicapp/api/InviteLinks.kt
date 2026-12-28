package com.kan9774.musicapp.api

import java.net.URI
import java.net.URLDecoder

/** Datos de una invitación directa `musicapp://invite?host=..&port=..#codigo`. */
data class InviteLink(
    val host: String,
    val port: Int,
    val code: String
)

/** Enlace de la página `http://<host>:<puerto>/invite` para resolver el código. */
data class InvitePageLink(
    val host: String,
    val port: Int
)

/**
 * Parser puro de enlaces de invitación. El código SIEMPRE va en el fragmento
 * (`#`); nunca se acepta en la query. También acepta la URL de la página
 * `/invite`, que se resuelve pidiendo el HTML y extrayendo el deep link.
 */
object InviteLinks {
    private val HREF_RE = Regex("href=\"(musicapp://invite[^\"]+)\"", RegexOption.IGNORE_CASE)

    fun parse(raw: String?): InviteLink? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val uri = try {
            URI(text)
        } catch (_: Exception) {
            return null
        }
        if (!"musicapp".equals(uri.scheme, ignoreCase = true)) return null
        if (!"invite".equals(uri.host ?: uri.authority, ignoreCase = true)) return null
        val params = parseParams(uri.rawQuery)
        if (params.containsKey("code")) return null
        val host = ApiUrls.normalizeHost(params["host"].orEmpty()) ?: return null
        val port = params["port"]?.toIntOrNull() ?: ApiUrls.DEFAULT_PORT
        if (!ApiUrls.isValidPort(port)) return null
        val rawFragment = uri.rawFragment?.trim().orEmpty()
        if (rawFragment.isEmpty()) return null
        val code = decode(rawFragment)
        if (code.isBlank()) return null
        return InviteLink(host = host, port = port, code = code)
    }

    fun parsePageUrl(raw: String?): InvitePageLink? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val uri = try {
            URI(text)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return null
        val path = uri.path.orEmpty().trimEnd('/')
        if (path != "/invite") return null
        val host = ApiUrls.normalizeHost(uri.host.orEmpty()) ?: return null
        val port = if (uri.port > 0) uri.port else if (scheme == "https") 443 else 80
        if (!ApiUrls.isValidPort(port)) return null
        return InvitePageLink(host = host, port = port)
    }

    fun extractFromInviteHtml(html: String): InviteLink? {
        val match = HREF_RE.find(html) ?: return null
        val link = match.groupValues[1]
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
        return parse(link)
    }

    private fun parseParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = HashMap<String, String>()
        for (part in rawQuery.split('&')) {
            if (part.isEmpty()) continue
            val idx = part.indexOf('=')
            val key = decode(if (idx >= 0) part.substring(0, idx) else part)
            val value = if (idx >= 0) decode(part.substring(idx + 1)) else ""
            if (key.isNotEmpty()) result[key] = value
        }
        return result
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }
}
