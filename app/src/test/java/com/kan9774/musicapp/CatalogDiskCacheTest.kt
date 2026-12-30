package com.kan9774.musicapp

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LikeResult
import com.kan9774.musicapp.api.LikesWriter
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogCacheIdentity
import com.kan9774.musicapp.catalog.CatalogDiskStore
import com.kan9774.musicapp.catalog.CatalogMemoryCache
import com.kan9774.musicapp.catalog.CatalogSnapshot
import com.kan9774.musicapp.catalog.CatalogState
import com.kan9774.musicapp.catalog.LibraryProfile
import com.kan9774.musicapp.data.LibraryCacheBindingStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogDiskCacheTest {

    private lateinit var context: Context

    private fun track(id: String) = Track(id = id, title = "Tema $id", artist = "Artista")

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CatalogMemoryCache.clear()
    }

    @After
    fun tearDown() {
        CatalogMemoryCache.clear()
        LibraryCacheBindingStore.clearAll(context)
    }

    @Test
    fun `guarda y carga separado por servidor y perfil sin token`() {
        val config = ConnectionConfig("192.0.2.50", 8787, "token-uno")
        val ana = LibraryProfile(id = 1, name = "Ana")
        val beto = LibraryProfile(id = 2, name = "Beto")
        val store = CatalogDiskStore(
            context,
            CatalogCacheIdentity(config.host, config.port, ana)
        )
        val snapshot = CatalogSnapshot(
            tracks = listOf(track("a")),
            lists = emptyList(),
            likesCapability = true,
            likedTracks = listOf(track("a"))
        )

        store.save(snapshot, null)
        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(snapshot, loaded!!.snapshot)
        assertFalse(store.file().readText().contains("token-uno"))

        val otherProfile = CatalogDiskStore(
            context,
            CatalogCacheIdentity(config.host, config.port, beto)
        )
        assertNull(otherProfile.load())

        val otherServer = CatalogDiskStore(
            context,
            CatalogCacheIdentity("192.0.2.51", 8787, ana)
        )
        assertNull(otherServer.load())

        otherProfile.clear()
        assertNotNull(store.load())
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun `el enlace de perfil no guarda el token y se puede borrar`() {
        val config = ConnectionConfig("192.0.2.60", 8787, "token-secreto")
        val profile = LibraryProfile(id = 9, name = "Carla")

        LibraryCacheBindingStore.save(context, config, profile)
        assertEquals(profile, LibraryCacheBindingStore.load(context, config))
        val raw = java.io.File(
            (context as Application).noBackupFilesDir,
            "library_cache_bindings.json"
        ).readText()
        assertFalse(raw.contains("token-secreto"))

        LibraryCacheBindingStore.clear(context, config)
        assertNull(LibraryCacheBindingStore.load(context, config))
    }

    @Test
    fun `al iniciar muestra la copia en disco y un me gusta se guarda`() = runBlocking {
        val config = ConnectionConfig("192.0.2.70", 8787, "token-dos")
        val profile = LibraryProfile(id = 5, name = "Dani")
        val store = CatalogDiskStore(
            context,
            CatalogCacheIdentity(config.host, config.port, profile)
        )
        store.save(
            CatalogSnapshot(
                tracks = listOf(track("a"), track("b")),
                lists = emptyList(),
                likesCapability = true,
                likedTracks = emptyList()
            ),
            null
        )

        val state = CatalogState(
            config = config,
            likesWriter = object : LikesWriter {
                override fun like(trackId: String) = LikeResult(trackId, true, null)
                override fun unlike(trackId: String) = LikeResult(trackId, false, null)
            },
            diskCache = store
        )
        assertTrue(state.loaded)
        assertEquals(listOf("a", "b"), state.tracks.map { it.id })
        assertNotNull(state.diagnostics?.fromDiskMs)

        val error = state.toggleLike(track("a"))
        assertNull(error)
        val saved = CatalogDiskStore(
            context,
            CatalogCacheIdentity(config.host, config.port, profile)
        ).load()
        assertEquals(listOf("a"), saved!!.snapshot.likedTracks.map { it.id })
    }
}
