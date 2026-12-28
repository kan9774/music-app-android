package com.kan9774.musicapp.api

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URL

/** Errores de escritura de playlists, con mensaje listo para mostrar al usuario. */
enum class ListWriteErrorKind(val defaultMessage: String) {
    UNAUTHORIZED("Token inválido. Revisá la conexión en Ajustes."),
    FORBIDDEN("El servidor rechazó la solicitud. Revisá la conexión."),
    NOT_FOUND("La playlist no existe en el servidor."),
    ITEM_NOT_FOUND("Ese tema ya no está en la playlist."),
    DUPLICATE_NAME("Ya existe una playlist con ese nombre."),
    CONFLICT("No se pudo completar la acción."),
    INVALID_TRACK_IDS("Algunos temas ya no existen en la biblioteca y no se pudieron agregar."),
    ORDER_MISMATCH("La playlist cambió y no se pudo guardar el nuevo orden. Se recargó el estado actual."),
    PRECONDITION_REQUIRED("Falta información de versión para modificar la playlist. Intentá de nuevo."),
    PRECONDITION_FAILED("La playlist cambió en la PC. Se recargó el estado actual."),
    VALIDATION("Los datos enviados no son válidos."),
    PAYLOAD_TOO_LARGE("La solicitud es demasiado grande."),
    UNREACHABLE("Sin conexión con la PC. Verificá que esté encendida y Tailscale conectado."),
    TIMEOUT("La PC tardó demasiado en responder."),
    NETWORK("Hubo un problema de red al comunicarse con la PC."),
    INVALID_RESPONSE("La PC respondió algo inesperado."),
    DECODING("La respuesta de la PC no es válida."),
    SERVER("La PC rechazó la solicitud.")
}

class ListWriteException(
    val kind: ListWriteErrorKind,
    val serverMessage: String? = null,
    val httpCode: Int? = null
) : Exception(ListWriteErrors.messageFor(kind, serverMessage))

/** Mapeo puro de respuestas/errores para poder probarlo sin servidor. */
object ListWriteErrors {
    fun map(status: Int, code: String?, message: String?): ListWriteException {
        val clean = message?.trim().orEmpty()
        val kind = when (status) {
            400 -> ListWriteErrorKind.VALIDATION
            401 -> ListWriteErrorKind.UNAUTHORIZED
            403 -> ListWriteErrorKind.FORBIDDEN
            404 -> if (code == "item_not_found") ListWriteErrorKind.ITEM_NOT_FOUND else ListWriteErrorKind.NOT_FOUND
            409 -> if (code == "duplicate_name") ListWriteErrorKind.DUPLICATE_NAME else ListWriteErrorKind.CONFLICT
            412 -> ListWriteErrorKind.PRECONDITION_FAILED
            413 -> ListWriteErrorKind.PAYLOAD_TOO_LARGE
            422 -> when (code) {
                "invalid_track_ids" -> ListWriteErrorKind.INVALID_TRACK_IDS
                "order_mismatch" -> ListWriteErrorKind.ORDER_MISMATCH
                else -> ListWriteErrorKind.VALIDATION
            }
            428 -> ListWriteErrorKind.PRECONDITION_REQUIRED
            else -> ListWriteErrorKind.SERVER
        }
        return ListWriteException(kind, clean.ifEmpty { null }, status)
    }

    fun network(error: Throwable): ListWriteException = when (error) {
        is SocketTimeoutException -> ListWriteException(ListWriteErrorKind.TIMEOUT)
        else -> ListWriteException(ListWriteErrorKind.UNREACHABLE)
    }

    fun messageFor(kind: ListWriteErrorKind, serverMessage: String?): String {
        val clean = serverMessage?.trim().orEmpty()
        return when (kind) {
            ListWriteErrorKind.NOT_FOUND,
            ListWriteErrorKind.VALIDATION,
            ListWriteErrorKind.SERVER,
            ListWriteErrorKind.CONFLICT -> clean.ifEmpty { kind.defaultMessage }
            else -> kind.defaultMessage
        }
    }
}

/**
 * Cliente de escritura de listas propias (Fase 3 de la API). Usa ETag/If-Match
 * en las mutaciones que lo exigen y traduce los errores a mensajes claros.
 */
class ListWriteClient(
    private val config: ConnectionConfig,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 15_000
) {
    fun createList(name: String): UserList {
        val body = JSONObject().put("name", name).toString()
        val response = request("POST", ApiUrls.listsUrl(config.host, config.port), body, null)
        return decode { ApiParser.parseUserList(response.body) }
    }

    fun renameList(id: Int, name: String, etag: String?): UserList {
        val body = JSONObject().put("name", name).toString()
        val response = request(
            "PATCH",
            ApiUrls.listUrl(config.host, config.port, id),
            body,
            etag
        )
        return decode { ApiParser.parseUserList(response.body) }
    }

    fun setSharedReadonly(id: Int, shared: Boolean, etag: String?): UserList {
        val body = JSONObject().put("shared_readonly", shared).toString()
        val response = request(
            "PATCH",
            ApiUrls.listUrl(config.host, config.port, id),
            body,
            etag
        )
        return decode { ApiParser.parseUserList(response.body) }
    }

    fun deleteList(id: Int, etag: String?) {
        request(
            "DELETE",
            ApiUrls.listUrl(config.host, config.port, id),
            null,
            etag
        )
    }

    fun addTracks(listId: Int, trackIds: List<String>, etag: String?): AddTracksResult {
        val array = JSONArray()
        for (trackId in trackIds) array.put(trackId)
        val body = JSONObject().put("track_ids", array).toString()
        val response = request(
            "POST",
            ApiUrls.listItemsBaseUrl(config.host, config.port, listId),
            body,
            etag
        )
        return decode { ApiParser.parseAddTracksResult(response.body) }
    }

    fun removeTrack(listId: Int, trackId: String, etag: String?): RemoveTrackResult {
        val response = request(
            "DELETE",
            ApiUrls.listItemUrl(config.host, config.port, listId, trackId),
            null,
            etag
        )
        return decode { ApiParser.parseRemoveTrackResult(response.body) }
    }

    fun reorderTracks(listId: Int, trackIds: List<String>, etag: String?): ReorderResult {
        val array = JSONArray()
        for (trackId in trackIds) array.put(trackId)
        val body = JSONObject().put("track_ids", array).toString()
        val response = request(
            "PUT",
            ApiUrls.listOrderUrl(config.host, config.port, listId),
            body,
            etag
        )
        return decode { ApiParser.parseReorderResult(response.body) }
    }

    private data class Response(val code: Int, val body: String)

    private inline fun <T> decode(block: () -> T): T = try {
        block()
    } catch (_: ApiParseException) {
        throw ListWriteException(ListWriteErrorKind.DECODING)
    }

    private fun request(method: String, url: String, body: String?, ifMatch: String?): Response {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.token}")
                if (!ifMatch.isNullOrBlank()) {
                    setRequestProperty("If-Match", ifMatch)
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
            throw ListWriteErrors.map(code, error?.code, error?.message)
        } catch (e: ListWriteException) {
            throw e
        } catch (e: IOException) {
            throw ListWriteErrors.network(e)
        } catch (_: IllegalArgumentException) {
            throw ListWriteException(ListWriteErrorKind.INVALID_RESPONSE)
        } catch (_: SecurityException) {
            throw ListWriteException(ListWriteErrorKind.INVALID_RESPONSE)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * HttpURLConnection de Java SE rechaza PATCH en setRequestMethod; en Android
     * suele aceptarlo. Si falla, se fija el método por reflexión como hacen otros
     * clientes HTTP mínimos.
     */
    private fun HttpURLConnection.setMethodSafe(method: String) {
        try {
            requestMethod = method
            return
        } catch (_: ProtocolException) {
            // Fallback abajo.
        }
        val field = HttpURLConnection::class.java.getDeclaredField("method")
        field.isAccessible = true
        field.set(this, method)
    }
}
