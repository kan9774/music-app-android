package com.kan9774.musicapp

import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.connect.ConnectionHttpServer
import com.kan9774.musicapp.connect.LocalLan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ConnectionHttpServerTest {

    private data class HttpResponse(val status: Int, val body: String)

    private class TestServer(
        val server: ConnectionHttpServer,
        val verified: MutableList<ConnectionConfig>,
        val connected: MutableList<ConnectionConfig>,
        val codeChanges: MutableList<String>,
        val codeChangedLatch: CountDownLatch = CountDownLatch(1),
        val connectedLatch: CountDownLatch = CountDownLatch(1)
    )

    private fun startServer(
        initialCode: String = "CODIGO12",
        result: String? = null
    ): TestServer {
        val verified = CopyOnWriteArrayList<ConnectionConfig>()
        val connected = CopyOnWriteArrayList<ConnectionConfig>()
        val codeChanges = CopyOnWriteArrayList<String>()
        val connectedLatch = CountDownLatch(1)
        val codeChangedLatch = CountDownLatch(1)
        val server = ConnectionHttpServer(
            bindAddress = InetAddress.getByName("127.0.0.1"),
            requestedPort = 0,
            initialCode = initialCode,
            verify = { config ->
                verified.add(config)
                result
            },
            onConnected = { config ->
                connected.add(config)
                connectedLatch.countDown()
            },
            onCodeChanged = { code ->
                codeChanges.add(code)
                codeChangedLatch.countDown()
            }
        )
        server.start()
        return TestServer(server, verified, connected, codeChanges, codeChangedLatch, connectedLatch)
    }

    private fun request(
        port: Int,
        method: String,
        path: String,
        body: String? = null,
        extraHeaders: String = ""
    ): HttpResponse {
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 4_000
            val out = socket.getOutputStream()
            val bodyBytes = body?.toByteArray(Charsets.UTF_8)
            val headers = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: 127.0.0.1\r\n")
                append("Connection: close\r\n")
                if (bodyBytes != null) {
                    append("Content-Type: application/x-www-form-urlencoded\r\n")
                    append("Content-Length: ${bodyBytes.size}\r\n")
                }
                append(extraHeaders)
                append("\r\n")
            }
            out.write(headers.toByteArray(Charsets.UTF_8))
            if (bodyBytes != null) out.write(bodyBytes)
            out.flush()
            val raw = socket.getInputStream().readBytes().toString(Charsets.UTF_8)
            val statusLine = raw.substringBefore("\r\n")
            val status = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
            val bodyText = raw.substringAfter("\r\n\r\n", "")
            return HttpResponse(status, bodyText)
        }
    }

    private fun form(host: String, port: String, token: String): String {
        fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
        return "host=${enc(host)}&port=${enc(port)}&token=${enc(token)}"
    }

    @Test
    fun wrongOrMissingCodeReturns403AndDoesNotVerify() {
        val t = startServer()
        try {
            val missing = request(t.server.localPort, "GET", "/")
            val wrong = request(t.server.localPort, "GET", "/c/OTRO1234")
            val wrongPost = request(
                t.server.localPort,
                "POST",
                "/c/OTRO1234/submit",
                form("192.0.2.10", "8787", "token-inventado")
            )
            assertEquals(403, missing.status)
            assertEquals(403, wrong.status)
            assertEquals(403, wrongPost.status)
            assertTrue(t.verified.isEmpty())
            assertTrue(t.connected.isEmpty())
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun validCodeReturnsMobileFormWithoutToken() {
        val t = startServer()
        try {
            val response = request(t.server.localPort, "GET", "/c/CODIGO12")
            assertEquals(200, response.status)
            assertTrue(response.body.contains("Enviar a la tele"))
            assertTrue(response.body.contains("name=\"host\""))
            assertTrue(response.body.contains("name=\"port\""))
            assertTrue(response.body.contains("value=\"8787\""))
            assertTrue(response.body.contains("name=\"token\""))
            assertTrue(response.body.contains("action=\"/c/CODIGO12/submit\""))
            assertFalse(response.body.contains("token-inventado"))
            assertFalse(response.body.contains("Authorization"))
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun postNormalizesTokenAndConnectsOnce() {
        val t = startServer()
        try {
            val messyToken = "  abc\n def\r\n ghi\t "
            val response = request(
                t.server.localPort,
                "POST",
                "/c/CODIGO12/submit",
                form(" 192.0.2.10 ", "8787", messyToken)
            )
            assertEquals(200, response.status)
            assertTrue(response.body.contains("Conexión guardada"))
            assertFalse(response.body.contains("abcdefghi"))
            assertTrue(t.connectedLatch.await(2, TimeUnit.SECONDS))
            assertEquals(1, t.verified.size)
            assertEquals("abcdefghi", t.verified[0].token)
            assertEquals("192.0.2.10", t.verified[0].host)
            assertEquals(8787, t.verified[0].port)
            assertEquals(t.verified[0], t.connected[0])

            // Un solo uso: el servidor se apaga y el código ya no sirve.
            waitUntilStopped(t.server)
            assertFalse(t.server.isRunning)
            val reuse = runCatching { request(t.server.localPort, "GET", "/c/CODIGO12") }.getOrNull()
            assertNull(reuse?.takeIf { it.status == 200 })
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun failedVerificationShowsReasonWithoutTokenAndKeepsCode() {
        val reason = "Token inválido (HTTP 401). Revisá el token configurado en la PC."
        val t = startServer(result = reason)
        try {
            val secret = "token-secreto-de-prueba"
            val response = request(
                t.server.localPort,
                "POST",
                "/c/CODIGO12/submit",
                form("192.0.2.10", "8787", secret)
            )
            assertEquals(200, response.status)
            assertTrue(response.body.contains(reason))
            assertFalse(response.body.contains(secret))
            assertTrue(t.connected.isEmpty())
            assertTrue(t.server.isRunning)

            // El código sigue sirviendo para corregir el token.
            val retry = request(t.server.localPort, "GET", "/c/CODIGO12")
            assertEquals(200, retry.status)
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun fiveFailedAttemptsChangeCodeAndInvalidatePrevious() {
        val t = startServer(initialCode = "CODIGO12")
        try {
            repeat(4) { index ->
                val response = request(t.server.localPort, "GET", "/c/MALO000$index")
                assertEquals(403, response.status)
                assertEquals("CODIGO12", t.server.code)
                assertEquals(0, t.codeChanges.size)
            }
            val fifth = request(t.server.localPort, "GET", "/c/MALO9999")
            assertEquals(403, fifth.status)
            assertTrue(t.codeChangedLatch.await(2, TimeUnit.SECONDS))
            val newCode = t.server.code
            assertNotEquals("CODIGO12", newCode)
            assertEquals(newCode, t.codeChanges.last())

            val oldCode = request(t.server.localPort, "GET", "/c/CODIGO12")
            assertEquals(403, oldCode.status)
            val newPage = request(t.server.localPort, "GET", "/c/$newCode")
            assertEquals(200, newPage.status)
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun rejectsOversizedBodyAndOversizedHeaders() {
        val t = startServer()
        try {
            val oversized = request(
                t.server.localPort,
                "POST",
                "/c/CODIGO12/submit",
                form("192.0.2.10", "8787", "a".repeat(ConnectionHttpServer.MAX_BODY_BYTES + 10))
            )
            assertEquals(413, oversized.status)
            assertTrue(t.verified.isEmpty())

            val hugeHeader = request(
                t.server.localPort,
                "GET",
                "/c/CODIGO12",
                extraHeaders = "X-Relleno: " + "a".repeat(9000) + "\r\n"
            )
            assertEquals(413, hugeHeader.status)
            assertTrue(t.verified.isEmpty())
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun invalidFormFieldsReturn400WithoutVerifying() {
        val t = startServer()
        try {
            val badHost = request(
                t.server.localPort,
                "POST",
                "/c/CODIGO12/submit",
                form("192.0.2.10:8787", "8787", "token-inventado")
            )
            assertEquals(400, badHost.status)
            assertTrue(badHost.body.contains("Dirección inválida"))

            val badPort = request(
                t.server.localPort,
                "POST",
                "/c/CODIGO12/submit",
                form("192.0.2.10", "99999", "token-inventado")
            )
            assertEquals(400, badPort.status)
            assertTrue(badPort.body.contains("Puerto inválido"))

            val emptyToken = request(
                t.server.localPort,
                "POST",
                "/c/CODIGO12/submit",
                form("192.0.2.10", "8787", "   \n\t ")
            )
            assertEquals(400, emptyToken.status)
            assertTrue(emptyToken.body.contains("Ingresá el token"))
            assertTrue(t.verified.isEmpty())
        } finally {
            t.server.stop()
        }
    }

    @Test
    fun codeIsRandomAndUppercaseSafeChars() {
        val codes = (1..20).map { ConnectionHttpServer.generateCode() }.toSet()
        assertEquals(20, codes.size)
        for (code in codes) {
            assertEquals(8, code.length)
            assertTrue(code.all { it.isUpperCase() || it.isDigit() })
        }
    }

    @Test
    fun onlyLocalNetworkAddressesAreAccepted() {
        assertTrue(LocalLan.isLocalAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(LocalLan.isLocalAddress(InetAddress.getByName("192.168.1.20")))
        assertTrue(LocalLan.isLocalAddress(InetAddress.getByName("10.0.0.5")))
        assertTrue(LocalLan.isLocalAddress(InetAddress.getByName("172.16.4.2")))
        assertTrue(LocalLan.isLocalAddress(InetAddress.getByName("169.254.10.1")))
        assertTrue(LocalLan.isLocalAddress(InetAddress.getByName("fe80::1")))
        assertFalse(LocalLan.isLocalAddress(InetAddress.getByName("8.8.8.8")))
        assertFalse(LocalLan.isLocalAddress(InetAddress.getByName("172.32.0.1")))
        assertFalse(LocalLan.isLocalAddress(InetAddress.getByName("2001:4860:4860::8888")))
    }

    private fun waitUntilStopped(server: ConnectionHttpServer) {
        val deadline = System.currentTimeMillis() + 2_000
        while (server.isRunning && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
    }
}
