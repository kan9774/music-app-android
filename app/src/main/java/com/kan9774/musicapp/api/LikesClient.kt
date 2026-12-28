package com.kan9774.musicapp.api

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/** Errores de las mutaciones de "Me gusta", con mensaje listo para mostrar. */
enum class LikesErrorKind(val defaultMessage: String) {
    UNAUTHORIZED("Token inválido. Revisá la conexión en Ajustes."),
    FORBIDDEN("El servidor rechazó la solicitud. Revisá la conexión."),
    TRACK_NOT_FOUND("Ese tema ya no existe en la biblioteca de la PC."),
    VALIDATION("No se pudo enviar la solicitud."),
    UNREACHABLE("Sin conexión con la PC. Verificá que esté encendida y Tailscale conectado."),
    TIMEOUT("La PC tardó demasiado en responder."),
    INVALID_RESPONSE("La PC respondió algo inesperado."),
    DECODING("La respuesta de la PC no es válida."),
    SERVER("La PC rechazó la solicitud.")
}

class LikesException(
    val kind: LikesErrorKind,
    val serverMessage: String? = null,
    val httpCode: Int? = null
) : Exception(LikesErrors.messageFor(kind, serverMessage))

/** Mapeo puro de respuestas/errores para poder probarlo sin servidor. */
object LikesErrors {
    fun map(status: Int, code: String?, message: String?): LikesException {
        val clean = message?.trim().orEmpty()
        val kind = when (status) {
            400 -> LikesErrorKind.VALIDATION
            401 -> LikesErrorKind.UNAUTHORIZED
            403 -> LikesErrorKind.FORBIDDEN
            404 -> if (code == "track_not_found") LikesErrorKind.TRACK_NOT_FOUND else LikesErrorKind.SERVER
            else -> LikesErrorKind.SERVER
        }
        return LikesException(kind, clean.ifEmpty { null }, status)
    }

    fun network(error: Throwable): LikesException = when (error) {
        is SocketTimeoutException -> LikesException(LikesErrorKind.TIMEOUT)
        else -> LikesException(LikesErrorKind.UNREACHABLE)
    }

    fun messageFor(kind: LikesErrorKind, serverMessage: String?): String {
        val clean = serverMessage?.trim().orEmpty()
        return when (kind) {
            LikesErrorKind.TRACK_NOT_FOUND,
            LikesErrorKind.SERVER -> clean.ifEmpty { kind.defaultMessage }
            else -> kind.defaultMessage
        }
    }
}

interface LikesWriter {
    fun like(trackId: String): LikeResult
    fun unlike(trackId: String): LikeResult
}

/** Cliente de PUT/DELETE /api/v1/likes/{id}. */
class LikesWriteClient(
    private val config: ConnectionConfig,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 15_000
) : LikesWriter {

    override fun like(trackId: String): LikeResult = request(
        "PUT",
        ApiUrls.likeUrl(config.host, config.port, trackId)
    )

    override fun unlike(trackId: String): LikeResult = request(
        "DELETE",
        ApiUrls.likeUrl(config.host, config.port, trackId)
    )

    private fun request(method: String, url: String): LikeResult {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.token}")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                return try {
                    ApiParser.parseLikeResult(text)
                } catch (_: ApiParseException) {
                    throw LikesException(LikesErrorKind.DECODING)
                }
            }
            val error = ApiParser.parseApiError(text)
            throw LikesErrors.map(code, error?.code, error?.message)
        } catch (e: LikesException) {
            throw e
        } catch (e: IOException) {
            throw LikesErrors.network(e)
        } catch (_: IllegalArgumentException) {
            throw LikesException(LikesErrorKind.INVALID_RESPONSE)
        } catch (_: SecurityException) {
            throw LikesException(LikesErrorKind.INVALID_RESPONSE)
        } finally {
            connection?.disconnect()
        }
    }
}
