package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogCacheCodec
import com.kan9774.musicapp.catalog.CatalogCacheIdentity
import com.kan9774.musicapp.catalog.CatalogList
import com.kan9774.musicapp.catalog.CatalogSnapshot
import com.kan9774.musicapp.catalog.LibraryDiagnostics
import com.kan9774.musicapp.catalog.LibraryProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogCacheTest {

    private val identity = CatalogCacheIdentity(
        host = "192.168.1.10",
        port = 8787,
        profile = LibraryProfile(id = 3, name = "Ana")
    )

    private fun track(id: String) = Track(
        id = id,
        title = "Tema $id",
        artist = "Artista",
        album = "Álbum",
        durationSeconds = 123.4,
        hasCover = true,
        genre = "Rock",
        trackNumber = 2
    )

    private fun snapshot() = CatalogSnapshot(
        tracks = listOf(track("a"), track("b")),
        lists = listOf(
            CatalogList(
                id = 7,
                title = "Favoritas",
                tracks = listOf(track("b")),
                etag = "\"v1\"",
                revision = 4,
                trackCount = 1,
                sharedReadonly = true,
                canEdit = false
            )
        ),
        likesCapability = true,
        likedTracks = listOf(track("a"))
    )

    @Test
    fun `codec conserva todo el catalogo y la identidad`() {
        val diagnostics = LibraryDiagnostics(
            serverResponseMs = 10,
            downloadMs = 20,
            downloadedBytes = 300,
            jsonParseMs = 4,
            buildListMs = 5,
            trackCount = 2,
            requestCount = 3,
            notModifiedCount = 1,
            fullDownloadCount = 2,
            timestampMillis = 99,
            fromDiskMs = 12
        )
        val raw = CatalogCacheCodec.encode(identity, snapshot(), diagnostics, savedAtMillis = 1234)
        val decoded = CatalogCacheCodec.decode(raw, identity)

        assertNotNull(decoded)
        assertEquals(snapshot(), decoded!!.snapshot)
        assertEquals(diagnostics, decoded.diagnostics)
        assertEquals(1234L, decoded.savedAtMillis)
    }

    @Test
    fun `codec conserva los etags por pagina`() {
        val withEtags = snapshot().copy(
            etags = mapOf(
                "tracks:200:0" to "\"lib-7-3-abc\"",
                "lists" to "\"lists-xyz\"",
                "likes:200:0" to "\"likes-7-3-def\""
            )
        )
        val raw = CatalogCacheCodec.encode(identity, withEtags, null)
        val decoded = CatalogCacheCodec.decode(raw, identity)
        assertNotNull(decoded)
        assertEquals(withEtags, decoded!!.snapshot)
    }

    @Test
    fun `no carga datos de otro perfil ni de otro servidor`() {
        val raw = CatalogCacheCodec.encode(identity, snapshot(), null)

        val otherProfile = identity.copy(profile = LibraryProfile(id = 4, name = "Beto"))
        val otherServer = identity.copy(port = 9999)
        assertNull(CatalogCacheCodec.decode(raw, otherProfile))
        assertNull(CatalogCacheCodec.decode(raw, otherServer))
        assertNotNull(CatalogCacheCodec.decode(raw, identity))
    }

    @Test
    fun `un archivo roto o de otra version se ignora`() {
        assertNull(CatalogCacheCodec.decode("no es json", identity))
        assertNull(CatalogCacheCodec.decode("""{"version":0}""", identity))
    }

    @Test
    fun `el archivo del catalogo no guarda tokens`() {
        val raw = CatalogCacheCodec.encode(identity, snapshot(), null)
        val token = "token-secreto-que-no-debe-aparecer"
        assertFalse(raw.contains(token))
        assertFalse(raw.contains("token"))
        assertTrue(raw.contains("Ana"))
    }
}
