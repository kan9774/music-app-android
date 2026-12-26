package com.kan9774.musicapp.connect

import com.kan9774.musicapp.api.ApiUrls
import com.kan9774.musicapp.api.ConnectionConfig
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Servidor HTTP mínimo para cargar la conexión desde el celular.
 *
 * - La URL incluye un código aleatorio de un solo uso.
 * - Sin el código correcto responde 403; tras 5 intentos fallidos cambia el código.
 * - Solo acepta conexiones de la red local y limita el tamaño de cabeceras/cuerpo.
 * - El token viaja en el cuerpo del POST y nunca aparece en URLs, respuestas ni logs.
 */
class ConnectionHttpServer(
    private val bindAddress: InetAddress,
    private val requestedPort: Int = 0,
    initialCode: String = generateCode(),
    private val verify: (ConnectionConfig) -> String?,
    private val onConnected: (ConnectionConfig) -> Unit,
    private val onCodeChanged: (String) -> Unit = {}
) {
    private val lock = Any()
    private val running = AtomicBoolean(false)
    private val used = AtomicBoolean(false)

    @Volatile
    private var currentCode: String = initialCode.normalizeCode()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var clientSocket: Socket? = null

    private var failedAttempts: Int = 0

    val code: String
        get() = synchronized(lock) { currentCode }

    val localPort: Int
        get() = serverSocket?.localPort ?: requestedPort

    val isRunning: Boolean
        get() = running.get()

    /** Abre el socket y arranca el hilo aceptador. El bind es síncrono. */
    fun start() {
        if (!running.compareAndSet(false, true)) return
        try {
            val socket = ServerSocket()
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(bindAddress, requestedPort), 8)
            serverSocket = socket
        } catch (e: Exception) {
            running.set(false)
            throw e
        }
        val thread = Thread({ acceptLoop() }, "ConnectionHttpServer")
        thread.isDaemon = true
        thread.start()
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) {
            closeQuietly(serverSocket)
            return
        }
        used.set(true)
        closeQuietly(clientSocket)
        closeQuietly(serverSocket)
        serverSocket = null
    }

    private fun acceptLoop() {
        while (running.get()) {
            val socket = try {
                serverSocket?.accept()
            } catch (_: SocketException) {
                break
            } catch (_: Exception) {
                if (!running.get()) break
                continue
            } ?: break
            clientSocket = socket
            try {
                handleConnection(socket)
            } catch (_: Exception) {
                // Nunca registrar detalles: podrían incluir datos del pedido.
            } finally {
                if (clientSocket === socket) clientSocket = null
                closeQuietly(socket)
            }
            if (used.get()) break
        }
    }

    private fun handleConnection(socket: Socket) {
        socket.soTimeout = 5_000
        val input = socket.getInputStream()
        val output = socket.getOutputStream()

        if (!LocalLan.isLocalAddress(socket.inetAddress)) {
            writeHtml(output, 403, page("Acceso denegado", "Esta página solo funciona desde la red local."))
            return
        }

        val request = try {
            readRequest(input)
        } catch (_: RequestTooLargeException) {
            writeHtml(output, 413, page("Pedido demasiado grande", "El pedido supera el límite permitido."))
            return
        } catch (_: BadRequestException) {
            writeHtml(output, 400, page("Pedido inválido", "No se pudo interpretar el pedido."))
            return
        } ?: return

        val cleanPath = request.path.substringBefore('?').substringBefore('#')
        if (cleanPath == "/favicon.ico") {
            writeHtml(output, 404, page("No encontrado", "No encontrado."))
            return
        }

        val route = parseRoute(request.path)
        if (route == null) {
            registerFailedAttempt()
            writeHtml(output, 403, page("Acceso denegado", "Código inválido o vencido. Escaneá el QR nuevo de la tele."))
            return
        }

        if (!codeMatches(route.code)) {
            registerFailedAttempt()
            writeHtml(output, 403, page("Acceso denegado", "Código inválido o vencido. Escaneá el QR nuevo de la tele."))
            return
        }

        when {
            request.method == "GET" && route.submit -> {
                writeHtml(output, 405, page("Método no permitido", "Usá el formulario para enviar los datos."))
            }

            request.method == "GET" -> {
                writeHtml(output, 200, formPage(route.code, host = "", port = ApiUrls.DEFAULT_PORT, error = null))
            }

            request.method == "POST" && route.submit -> {
                handleSubmit(output, route.code, request.body)
            }

            else -> {
                writeHtml(output, 405, page("Método no permitido", "Método no permitido."))
            }
        }
    }

    private fun handleSubmit(output: java.io.OutputStream, routeCode: String, body: String) {
        val fields = parseForm(body)
        val rawHost = fields["host"].orEmpty()
        val rawPort = fields["port"].orEmpty().trim()
        val rawToken = fields["token"].orEmpty()

        val host = ApiUrls.normalizeHost(rawHost)
        if (host == null) {
            writeHtml(
                output,
                400,
                formPage(
                    routeCode,
                    rawHost,
                    rawPort.toIntOrNull() ?: ApiUrls.DEFAULT_PORT,
                    "Dirección inválida. Escribí solo la IP o el nombre de la PC, sin http:// ni rutas."
                )
            )
            return
        }

        val port = if (rawPort.isEmpty()) {
            ApiUrls.DEFAULT_PORT
        } else {
            rawPort.toIntOrNull() ?: -1
        }
        if (!ApiUrls.isValidPort(port)) {
            writeHtml(
                output,
                400,
                formPage(
                    routeCode,
                    host,
                    ApiUrls.DEFAULT_PORT,
                    "Puerto inválido. Tiene que ser un número entre 1 y 65535 (por defecto 8787)."
                )
            )
            return
        }

        // Quita espacios, tabs y saltos de línea que suele arrastrar el portapapeles.
        val token = normalizeToken(rawToken)
        if (token.isEmpty()) {
            writeHtml(
                output,
                400,
                formPage(routeCode, host, port, "Ingresá el token del servidor.")
            )
            return
        }

        val config = ConnectionConfig(host = host, port = port, token = token)
        val failure = try {
            verify(config)
        } catch (_: Exception) {
            "No se pudo conectar con la PC. Verificá que esté encendida, que el servidor esté activo y que la dirección y el puerto sean correctos."
        }
        if (failure != null) {
            writeHtml(output, 200, formPage(routeCode, host, port, failure))
            return
        }

        // Si la pantalla se cerró mientras se verificaba, no conectar.
        if (!running.get()) return

        // Éxito: respuesta final y apagado inmediato del servidor (código de un solo uso).
        writeHtml(
            output,
            200,
            page(
                "Conexión guardada",
                "La tele se conectó correctamente y ya muestra la lista de temas. Ya podés cerrar esta página."
            )
        )
        used.set(true)
        try {
            onConnected(config)
        } catch (_: Exception) {
            // El callback no debe romper la respuesta ya enviada.
        }
        stop()
    }

    private fun registerFailedAttempt() {
        var changed: String? = null
        synchronized(lock) {
            failedAttempts += 1
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                failedAttempts = 0
                currentCode = generateCode()
                changed = currentCode
            }
        }
        changed?.let { newCode ->
            try {
                onCodeChanged(newCode)
            } catch (_: Exception) {
                // ignore
            }
        }
    }

    private fun codeMatches(candidate: String): Boolean {
        val expected = code.toByteArray(Charsets.UTF_8)
        val actual = candidate.normalizeCode().toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(expected, actual)
    }

    private data class Route(val code: String, val submit: Boolean)

    private fun parseRoute(path: String): Route? {
        val clean = path.substringBefore('?').substringBefore('#')
        if (!clean.startsWith("/c/")) return null
        val rest = clean.substring(3)
        if (rest.isEmpty() || rest.startsWith("/")) return null
        val slash = rest.indexOf('/')
        if (slash < 0) return Route(rest, submit = false)
        val suffix = rest.substring(slash + 1)
        if (suffix != "submit") return null
        return Route(rest.substring(0, slash), submit = true)
    }

    private fun formPage(code: String, host: String, port: Int, error: String?): String {
        val escapedHost = escapeHtml(host)
        val escapedError = error?.let { escapeHtml(it) }
        val errorBlock = if (escapedError != null) {
            """<p class="error" role="alert">$escapedError</p>"""
        } else {
            ""
        }
        return """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <link rel="icon" href="data:,">
              <title>Conectar Music-App</title>
              <style>
                body { margin:0; padding:20px; font-family:-apple-system,Roboto,sans-serif; background:#111; color:#f2f2f2; }
                h1 { font-size:22px; margin:0 0 8px; }
                p { line-height:1.4; }
                label { display:block; margin:16px 0 6px; font-size:15px; color:#cfcfcf; }
                input, textarea { width:100%; box-sizing:border-box; padding:12px; font-size:17px; border-radius:10px; border:1px solid #555; background:#1c1c1c; color:#fff; }
                textarea { min-height:110px; resize:vertical; font-family:monospace; }
                button { margin-top:20px; width:100%; padding:15px; font-size:18px; font-weight:700; border:0; border-radius:10px; background:#f5c518; color:#111; }
                .error { background:#3a1717; border:1px solid #d9534f; color:#ffb3b3; padding:12px; border-radius:10px; }
                .hint { color:#9a9a9a; font-size:14px; }
                a { color:#f5c518; }
              </style>
            </head>
            <body>
              <h1>Cargar conexión en la tele</h1>
              <p>Completá los datos de la PC. El token se envía solo a tu tele por la red local.</p>
              $errorBlock
              <form method="POST" action="/c/$code/submit" autocomplete="off">
                <label for="host">Dirección de la PC (IP o nombre)</label>
                <input id="host" name="host" type="text" inputmode="text" autocapitalize="none" autocorrect="off" spellcheck="false" placeholder="192.168.1.50" value="$escapedHost" required>
                <label for="port">Puerto</label>
                <input id="port" name="port" type="number" inputmode="numeric" min="1" max="65535" value="$port" required>
                <label for="token">Token del servidor</label>
                <textarea id="token" name="token" inputmode="text" autocapitalize="none" autocorrect="off" spellcheck="false" placeholder="Pegá acá el token" required></textarea>
                <p class="hint">Podés pegar el token con espacios o saltos de línea: la tele los quita automáticamente.</p>
                <button type="submit">Enviar a la tele</button>
              </form>
            </body>
            </html>
        """.trimIndent()
    }

    private fun page(title: String, message: String): String {
        return """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <link rel="icon" href="data:,">
              <title>$title</title>
              <style>
                body { margin:0; padding:24px; font-family:-apple-system,Roboto,sans-serif; background:#111; color:#f2f2f2; }
                h1 { font-size:22px; }
                p { line-height:1.5; font-size:17px; }
              </style>
            </head>
            <body>
              <h1>$title</h1>
              <p>$message</p>
            </body>
            </html>
        """.trimIndent()
    }

    private fun writeHtml(output: java.io.OutputStream, status: Int, html: String) {
        val body = html.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            405 -> "Method Not Allowed"
            413 -> "Payload Too Large"
            else -> "Error"
        }
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val body: String
    )

    private class RequestTooLargeException : Exception()
    private class BadRequestException : Exception()

    private fun readRequest(input: InputStream): HttpRequest? {
        val requestLine = readLine(input, MAX_REQUEST_LINE) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) throw BadRequestException()
        val method = parts[0].uppercase()
        val path = parts[1]
        if (method.length > 16 || path.length > MAX_REQUEST_LINE) throw BadRequestException()

        var contentLength = -1L
        var headerBytes = 0
        while (true) {
            val line = readLine(input, MAX_HEADER_LINE) ?: throw BadRequestException()
            if (line.isEmpty()) break
            headerBytes += line.length + 2
            if (headerBytes > MAX_HEADERS_TOTAL) throw RequestTooLargeException()
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val name = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim()
            if (name == "content-length") {
                contentLength = value.toLongOrNull() ?: throw BadRequestException()
                if (contentLength < 0) throw BadRequestException()
            }
            if (name == "transfer-encoding") {
                // No se admite chunked: evita cuerpos de tamaño impredecible.
                throw BadRequestException()
            }
        }

        if (contentLength > MAX_BODY_BYTES) throw RequestTooLargeException()

        val body = if (method == "POST") {
            if (contentLength < 0) throw BadRequestException()
            if (contentLength > MAX_BODY_BYTES) throw RequestTooLargeException()
            val bytes = readExactly(input, contentLength.toInt())
            String(bytes, Charsets.UTF_8)
        } else {
            ""
        }
        return HttpRequest(method, path, body)
    }

    private fun readLine(input: InputStream, maxLength: Int): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                if (buffer.size() == 0) return null
                break
            }
            if (b == '\n'.code) break
            if (b == '\r'.code) continue
            if (buffer.size() >= maxLength) throw RequestTooLargeException()
            buffer.write(b)
        }
        return buffer.toString(Charsets.UTF_8.name())
    }

    private fun readExactly(input: InputStream, count: Int): ByteArray {
        val result = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(result, offset, count - offset)
            if (read <= 0) throw BadRequestException()
            offset += read
        }
        return result
    }

    private fun parseForm(body: String): Map<String, String> {
        val result = HashMap<String, String>()
        if (body.isEmpty()) return result
        for (pair in body.split('&')) {
            if (pair.isEmpty()) continue
            val index = pair.indexOf('=')
            val rawKey = if (index >= 0) pair.substring(0, index) else pair
            val rawValue = if (index >= 0) pair.substring(index + 1) else ""
            val key = decodeFormComponent(rawKey)
            if (key != "host" && key != "port" && key != "token") continue
            if (!result.containsKey(key)) {
                result[key] = decodeFormComponent(rawValue).take(MAX_FIELD_CHARS)
            }
        }
        return result
    }

    private fun decodeFormComponent(value: String): String =
        try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }

    private fun escapeHtml(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (ch in value) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun String.normalizeCode(): String = trim().uppercase()

    companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val MAX_BODY_BYTES = 8 * 1024
        const val MAX_FIELD_CHARS = 4096
        private const val MAX_REQUEST_LINE = 2048
        private const val MAX_HEADER_LINE = 1024
        private const val MAX_HEADERS_TOTAL = 8 * 1024
        private const val CODE_LENGTH = 8
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        private val secureRandom = SecureRandom()

        fun generateCode(): String {
            val sb = StringBuilder(CODE_LENGTH)
            repeat(CODE_LENGTH) {
                sb.append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)])
            }
            return sb.toString()
        }

        /** Quita todos los espacios, tabs y saltos de línea del token. */
        fun normalizeToken(raw: String): String =
            raw.filterNot { it.isWhitespace() }

        fun connectUrl(host: String, port: Int, code: String): String =
            "http://$host:$port/c/$code"

        private fun closeQuietly(closeable: java.io.Closeable?) {
            try {
                closeable?.close()
            } catch (_: Exception) {
                // ignore
            }
        }
    }
}
