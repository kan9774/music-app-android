package com.kan9774.musicapp.api

enum class ApiFailureKind {
    /** No se pudo llegar a la PC (red, puerto cerrado, timeout). */
    UNREACHABLE,
    /** El servidor respondió 401: el token no es válido. */
    INVALID_TOKEN,
    /** Cualquier otra respuesta que no se esperaba, con su código HTTP. */
    UNEXPECTED_RESPONSE
}

/**
 * Error de conexión/API con mensaje listo para mostrar. Nunca incluye el token.
 */
class ApiFailure(
    val kind: ApiFailureKind,
    val httpCode: Int?,
    val serverCode: String? = null,
    val reason: String? = null
) : Exception(reason ?: defaultMessage(kind, httpCode, serverCode)) {

    companion object {
        fun unreachable(): ApiFailure =
            ApiFailure(ApiFailureKind.UNREACHABLE, null)

        fun invalidToken(): ApiFailure =
            ApiFailure(ApiFailureKind.INVALID_TOKEN, 401)

        fun unexpected(httpCode: Int, serverCode: String? = null, reason: String? = null): ApiFailure =
            ApiFailure(ApiFailureKind.UNEXPECTED_RESPONSE, httpCode, serverCode, reason)

        fun fromHttpStatus(status: Int, body: String?): ApiFailure {
            if (status == 401) return invalidToken()
            val serverError = ApiParser.parseApiError(body)
            return unexpected(status, serverError?.code)
        }

        fun fromParseError(httpCode: Int, error: ApiParseException): ApiFailure =
            unexpected(httpCode, null, "Respuesta inesperada del servidor (HTTP $httpCode): ${error.message}")

        private fun defaultMessage(kind: ApiFailureKind, httpCode: Int?, serverCode: String?): String {
            return when (kind) {
                ApiFailureKind.UNREACHABLE ->
                    "No se pudo conectar con la PC. Verificá que esté encendida, que el servidor esté activo y que la dirección y el puerto sean correctos."
                ApiFailureKind.INVALID_TOKEN ->
                    "Token inválido (HTTP 401). Revisá el token configurado en la PC o regeneralo y volvé a intentar."
                ApiFailureKind.UNEXPECTED_RESPONSE -> {
                    val codeText = if (httpCode != null) " (HTTP $httpCode)" else ""
                    val serverText = if (!serverCode.isNullOrBlank()) " [$serverCode]" else ""
                    "Respuesta inesperada del servidor$codeText$serverText. Verificá que la PC tenga Music-App con API v1."
                }
            }
        }
    }
}
