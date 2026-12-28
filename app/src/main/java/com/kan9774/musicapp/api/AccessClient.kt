package com.kan9774.musicapp.api

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URL

enum class AccessErrorKind(val defaultMessage: String) {
    INVALID_INVITATION("La invitación no es válida o fue regenerada en la PC."),
    INVALID_CLAIM("La solicitud ya no es válida. Pedí acceso de nuevo."),
    VALIDATION("Revisá los datos ingresados."),
    UNREACHABLE("No se pudo conectar con la PC. Verificá que esté encendida y en la misma red o Tailscale."),
    TIMEOUT("La PC tardó demasiado en responder. Intentá de nuevo."),
    UNAUTHORIZED("El token de la conexión ya no es válido. Vinculá este dispositivo de nuevo."),
    SERVER("La PC rechazó la solicitud."),
    INVALID_RESPONSE("La PC respondió algo inesperado.")
}

class AccessException(
    val kind: AccessErrorKind,
    val serverMessage: String? = null,
    val httpCode: Int? = null
) : Exception(AccessErrors.messageFor(kind, serverMessage))

object AccessErrors {
    fun map(status: Int, code: String?, message: String?): AccessException {
        val clean = message?.trim().orEmpty()
        val kind = when {
            code == "invalid_invitation" -> AccessErrorKind.INVALID_INVITATION
            code == "invalid_claim" -> AccessErrorKind.INVALID_CLAIM
            status == 400 || status == 422 -> AccessErrorKind.VALIDATION
            status == 401 -> AccessErrorKind.UNAUTHORIZED
            status == 403 -> AccessErrorKind.INVALID_INVITATION
            status == 404 -> AccessErrorKind.INVALID_INVITATION
            else -> AccessErrorKind.SERVER
        }
        return AccessException(kind, clean.ifEmpty { null }, status)
    }

    fun network(error: Throwable): AccessException = when (error) {
        is SocketTimeoutException -> AccessException(AccessErrorKind.TIMEOUT)
        else -> AccessException(AccessErrorKind.UNREACHABLE)
    }

    fun messageFor(kind: AccessErrorKind, serverMessage: String?): String {
        val clean = serverMessage?.trim().orEmpty()
        return when (kind) {
            AccessErrorKind.VALIDATION, AccessErrorKind.SERVER ->
                clean.ifEmpty { kind.defaultMessage }
            else -> kind.defaultMessage
        }
    }
}

/** Resultado puro de un sondeo de `access/claim`, fácil de testear en JVM. */
sealed interface AccessPollOutcome {
    data object Pending : AccessPollOutcome
    data object Rejected : AccessPollOutcome
    data object AlreadyClaimed : AccessPollOutcome
    data class Approved(
        val token: String,
        val profileName: String,
        val deviceName: String
    ) : AccessPollOutcome
}

object AccessStates {
    fun fromClaim(result: AccessClaimResult): AccessPollOutcome = when (result.status) {
        "pending" -> AccessPollOutcome.Pending
        "rejected", "revoked" -> AccessPollOutcome.Rejected
        "approved" -> {
            if (result.alreadyClaimed || result.token.isNullOrBlank()) {
                AccessPollOutcome.AlreadyClaimed
            } else {
                AccessPollOutcome.Approved(
                    token = result.token,
                    profileName = result.profileName,
                    deviceName = result.deviceName
                )
            }
        }
        else -> AccessPollOutcome.Pending
    }
}

class AccessClient(
    private val connectTimeoutMs: Int = 6_000,
    private val readTimeoutMs: Int = 12_000
) {
    /** Resuelve un deep link directo o una URL `/invite` (bajando su HTML). */
    fun resolveInvite(raw: String): InviteLink {
        InviteLinks.parse(raw)?.let { return it }
        val page = InviteLinks.parsePageUrl(raw)
            ?: throw AccessException(AccessErrorKind.INVALID_INVITATION)
        val response = request(
            method = "GET",
            url = ApiUrls.invitePageUrl(page.host, page.port),
            body = null,
            token = null
        )
        return InviteLinks.extractFromInviteHtml(response.body)
            ?: throw AccessException(AccessErrorKind.INVALID_INVITATION)
    }

    fun requestAccess(link: InviteLink, deviceName: String): AccessRequestResult {
        val body = JSONObject()
            .put("invitation", link.code)
            .put("device_name", deviceName.trim())
            .put("platform", "android")
            .toString()
        val response = request(
            method = "POST",
            url = ApiUrls.accessRequestUrl(link.host, link.port),
            body = body,
            token = null
        )
        return decode { ApiParser.parseAccessRequest(response.body) }
    }

    fun claimAccess(
        host: String,
        port: Int,
        requestId: String,
        claimToken: String
    ): AccessClaimResult {
        val body = JSONObject()
            .put("request_id", requestId)
            .put("claim_token", claimToken)
            .toString()
        val response = request(
            method = "POST",
            url = ApiUrls.accessClaimUrl(host, port),
            body = body,
            token = null
        )
        return decode { ApiParser.parseAccessClaim(response.body) }
    }

    fun fetchProfileMe(config: ConnectionConfig): ProfileMe {
        val response = request(
            method = "GET",
            url = ApiUrls.profileMeUrl(config.host, config.port),
            body = null,
            token = config.token
        )
        return decode { ApiParser.parseProfileMe(response.body) }
    }

    private data class Response(val code: Int, val body: String)

    private inline fun <T> decode(block: () -> T): T = try {
        block()
    } catch (_: ApiParseException) {
        throw AccessException(AccessErrorKind.INVALID_RESPONSE)
    }

    private fun request(method: String, url: String, body: String?, token: String?): Response {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json, text/html")
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
                setMethodSafe(method)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) return Response(code, text)
            val error = ApiParser.parseApiError(text)
            throw AccessErrors.map(code, error?.code, error?.message)
        } catch (e: AccessException) {
            throw e
        } catch (e: IOException) {
            throw AccessErrors.network(e)
        } catch (_: IllegalArgumentException) {
            throw AccessException(AccessErrorKind.INVALID_RESPONSE)
        } catch (_: SecurityException) {
            throw AccessException(AccessErrorKind.INVALID_RESPONSE)
        } finally {
            connection?.disconnect()
        }
    }

    private fun HttpURLConnection.setMethodSafe(method: String) {
        try {
            requestMethod = method
            return
        } catch (_: ProtocolException) {
            // Fallback para JVM de escritorio.
        }
        val field = HttpURLConnection::class.java.getDeclaredField("method")
        field.isAccessible = true
        field.set(this, method)
    }
}
