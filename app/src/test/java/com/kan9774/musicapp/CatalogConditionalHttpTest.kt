package com.kan9774.musicapp

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.catalog.CatalogCache
import com.kan9774.musicapp.catalog.CatalogCacheIdentity
import com.kan9774.musicapp.catalog.CatalogCacheLoad
import com.kan9774.musicapp.catalog.CatalogDiskStore
import com.kan9774.musicapp.catalog.CatalogMemoryCache
import com.kan9774.musicapp.catalog.CatalogSnapshot
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.catalog.LibraryDiagnostics
import com.kan9774.musicapp.catalog.LibraryProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogConditionalHttpTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CatalogMemoryCache.clear()
    }

    private data class RecordedRequest(val path: String, val ifNoneMatch: String?)

    private class MiniApiServer {
        private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = serverSocket.localPort
        val requests = CopyOnWriteArrayList<RecordedRequest>()
        @Volatile private var running = true
        private val worker = thread(start = true, isDaemon = true) { acceptLoop() }

        private fun acceptLoop() {
            while (running) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                socket.use { handle(it) }
            }
        }

        private fun handle(socket: Socket) {
            val input = socket.getInputStream().bufferedReader(Charsets.UTF_8)
            val requestLine = input.readLine() ?: return
            val path = requestLine.split(' ').getOrNull(1).orEmpty()
            val headers = HashMap<String, String>()
            while (true) {
                val line = input.readLine() ?: break
                if (line.isEmpty()) break
                val index = line.indexOf(':')
                if (index > 0) {
                    headers[line.substring(0, index).trim().lowercase()] =
                        line.substring(index + 1).trim()
                }
            }
            val ifNoneMatch = headers["if-none-match"]
            requests.add(RecordedRequest(path, ifNoneMatch))

            val (status, etag, body) = route(path, ifNoneMatch)
            val bytes = body.toByteArray(Charsets.UTF_8)
            val response = buildString {
                append("HTTP/1.1 $status ${if (status == 304) "Not Modified" else "OK"}\r\n")
                append("Content-Type: application/json; charset=utf-8\r\n")
                if (etag != null) append("ETag: $etag\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                append("Connection: close\r\n\r\n")
            }.toByteArray(Charsets.UTF_8)
            val out = socket.getOutputStream()
            out.write(response)
            if (status != 304) out.write(bytes)
            out.flush()
        }

        private fun route(path: String, ifNoneMatch: String?): Triple<Int, String?, String> {
            return when {
                path.startsWith("/api/v1/tracks") -> {
                    val etag = "\"lib-1\""
                    if (ifNoneMatch == etag) Triple(304, etag, "")
                    else Triple(
                        200,
                        etag,
                        """
                        {
                          "items": [
                            {"id":"t1","title":"Tema 1","artist":"Artista","album":"Álbum",
                             "duration_seconds":120.0,"has_cover":true,"genre":"Rock"}
                          ],
                          "page":{"limit":200,"offset":0,"total":1,"next_offset":null,"has_more":false},
                          "library_revision":1,
                          "etag":"\"lib-1\""
                        }
                        """.trimIndent()
                    )
                }
                path.startsWith("/api/v1/lists") -> {
                    val etag = "\"lists-1\""
                    if (ifNoneMatch == etag) Triple(304, etag, "")
                    else Triple(
                        200,
                        etag,
                        """{"items":[],"total":0,"library_revision":1}"""
                    )
                }
                path.startsWith("/api/v1/likes") -> {
                    val etag = "\"likes-1\""
                    if (ifNoneMatch == etag) Triple(304, etag, "")
                    else Triple(
                        200,
                        etag,
                        """
                        {
                          "items":[
                            {"liked_at":"2026-12-28T15:04:05Z",
                             "track":{"id":"t1","title":"Tema 1","artist":"Artista"}}
                          ],
                          "page":{"limit":200,"offset":0,"total":1,"next_offset":null,"has_more":false},
                          "library_revision":1,
                          "etag":"\"likes-1\""
                        }
                        """.trimIndent()
                    )
                }
                path.startsWith("/api/v1/info") -> Triple(
                    200,
                    null,
                    """{"api":{"version":"v1"},"capabilities":{"library":true,"likes":true}}"""
                )
                else -> Triple(404, null, """{"error":{"code":"not_found"}}""")
            }
        }

        fun stop() {
            running = false
            runCatching { serverSocket.close() }
            worker.join(1_000)
        }
    }

    private class CountingCache(private val inner: CatalogDiskStore) : CatalogCache {
        var saves = 0
        override val scopeKey: String get() = inner.scopeKey
        override fun load(): CatalogCacheLoad? = inner.load()
        override fun save(snapshot: CatalogSnapshot, diagnostics: LibraryDiagnostics?) {
            saves++
            inner.save(snapshot, diagnostics)
        }
        override fun clear() = inner.clear()
    }

    @Test
    fun `un 304 puro no toca el estado visible ni vuelve a guardar el disco`() = runBlocking {
        val api = MiniApiServer()
        try {
            val config = ConnectionConfig("127.0.0.1", api.port, "token-prueba")
            val profile = LibraryProfile(id = 1, name = "Ana")
            val store = CatalogDiskStore(
                context,
                CatalogCacheIdentity(config.host, config.port, profile)
            )
            val first = CatalogState(config = config, diskCache = store)
            first.refresh()
            first.refreshLikes()

            val counting = CountingCache(store)
            CatalogMemoryCache.clear()
            val second = CatalogState(config = config, diskCache = counting)
            assertTrue(second.loaded)
            second.refresh()
            second.refreshLikes()
            counting.saves = 0

            val tracksBefore = second.tracks
            val listsBefore = second.lists
            val likesBefore = second.likedTracks
            second.refresh()
            second.refreshLikes()

            assertSame(tracksBefore, second.tracks)
            assertSame(listsBefore, second.lists)
            assertSame(likesBefore, second.likedTracks)
            assertEquals(0, counting.saves)
            assertTrue((second.diagnostics?.notModifiedCount ?: 0) >= 2)

            second.markLibraryEntry()
            Thread.sleep(5)
            second.markLibraryRowsVisible()
            assertNotNull(second.diagnostics?.libraryVisibleMs)
        } finally {
            api.stop()
        }
    }

    @Test
    fun `etags se persisten en disco y se envian con If-None-Match para 304`() = runBlocking {
        val api = MiniApiServer()
        try {
            val config = ConnectionConfig("127.0.0.1", api.port, "token-prueba")
            val profile = LibraryProfile(id = 1, name = "Ana")
            val store = CatalogDiskStore(
                context,
                CatalogCacheIdentity(config.host, config.port, profile)
            )

            val first = CatalogState(config = config, diskCache = store)
            first.refresh()
            first.refreshLikes()

            assertEquals(listOf("t1"), first.tracks.map { it.id })
            assertEquals(listOf("t1"), first.likedTracks.map { it.id })
            assertTrue(api.requests.any { it.path.startsWith("/api/v1/tracks") && it.ifNoneMatch == null })

            // Los ETag quedaron guardados en disco junto con el catálogo.
            val saved = store.load()
            assertTrue(saved != null)
            val savedEtags = saved!!.snapshot.etags
            assertTrue(savedEtags.isNotEmpty())
            assertTrue(savedEtags.keys.any { it.startsWith("tracks:") })
            assertTrue(savedEtags.containsKey("lists"))
            assertTrue(savedEtags.keys.any { it.startsWith("likes:") })

            // Proceso nuevo: arranca de la copia en disco y revalida con 304.
            CatalogMemoryCache.clear()
            api.requests.clear()
            val second = CatalogState(config = config, diskCache = store)
            assertTrue(second.loaded)
            assertEquals(listOf("t1"), second.tracks.map { it.id })

            second.refresh()
            second.refreshLikes()

            val tracksRequest = api.requests.first { it.path.startsWith("/api/v1/tracks") }
            assertEquals("\"lib-1\"", tracksRequest.ifNoneMatch)
            val listsRequest = api.requests.first { it.path == "/api/v1/lists" }
            assertEquals("\"lists-1\"", listsRequest.ifNoneMatch)
            val likesRequest = api.requests.first { it.path.startsWith("/api/v1/likes") }
            assertEquals("\"likes-1\"", likesRequest.ifNoneMatch)

            // Tras los 304 se conservan los datos locales y se cuentan.
            assertEquals(listOf("t1"), second.tracks.map { it.id })
            assertEquals(listOf("t1"), second.likedTracks.map { it.id })
            assertTrue((second.diagnostics?.notModifiedCount ?: 0) >= 2)
            assertTrue((second.diagnostics?.fullDownloadCount ?: 0) <= 1)
        } finally {
            api.stop()
        }
    }
}
