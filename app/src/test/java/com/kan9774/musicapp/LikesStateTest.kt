package com.kan9774.musicapp

import com.kan9774.musicapp.api.ConnectionConfig
import com.kan9774.musicapp.api.LikeResult
import com.kan9774.musicapp.api.LikesErrorKind
import com.kan9774.musicapp.api.LikesException
import com.kan9774.musicapp.api.LikesWriter
import com.kan9774.musicapp.api.LocalApiClient
import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.catalog.CatalogMemoryCache
import com.kan9774.musicapp.catalog.CatalogSnapshot
import com.kan9774.musicapp.catalog.CatalogState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LikesStateTest {

    private class FakeLikesWriter : LikesWriter {
        val calls = ArrayList<Pair<String, Boolean>>()
        var fail = false
        var onCall: (() -> Unit)? = null

        override fun like(trackId: String): LikeResult {
            calls.add(trackId to true)
            onCall?.invoke()
            if (fail) throw LikesException(LikesErrorKind.UNREACHABLE)
            return LikeResult(trackId, true, "2026-12-28T15:04:05Z")
        }

        override fun unlike(trackId: String): LikeResult {
            calls.add(trackId to false)
            onCall?.invoke()
            if (fail) throw LikesException(LikesErrorKind.UNREACHABLE)
            return LikeResult(trackId, false, null)
        }
    }

    private fun track(id: String): Track = Track(id = id, title = id, artist = "Artista")

    private var counter = 0

    private fun newState(
        likesCapability: Boolean?,
        likedTracks: List<Track>,
        writer: LikesWriter
    ): CatalogState {
        val config = ConnectionConfig(
            host = "192.0.2.${++counter}",
            port = 8787,
            token = "token-de-prueba"
        )
        CatalogMemoryCache.put(
            config,
            CatalogSnapshot(
                tracks = likedTracks + listOf(track("otro")),
                lists = emptyList(),
                likesCapability = likesCapability,
                likedTracks = likedTracks
            )
        )
        return CatalogState(
            config = config,
            client = LocalApiClient(config),
            likesWriter = writer
        )
    }

    @After
    fun tearDown() {
        CatalogMemoryCache.clear()
    }

    @Test
    fun `like optimista cambia el estado al instante y confirma con PUT`() = runBlocking {
        val writer = FakeLikesWriter()
        val state = newState(true, listOf(track("b")), writer)
        var stateDuringCall = false
        writer.onCall = { stateDuringCall = "a" in state.likedIds && state.likedTracks.first().id == "a" }

        val error = state.toggleLike(track("a"))

        assertNull(error)
        assertTrue(stateDuringCall)
        assertEquals(listOf("a" to true), writer.calls)
        assertTrue("a" in state.likedIds)
        assertEquals(listOf("a", "b"), state.likedTracks.map { it.id })
    }

    @Test
    fun `quitar me gusta es optimista y usa DELETE`() = runBlocking {
        val writer = FakeLikesWriter()
        val state = newState(true, listOf(track("a"), track("b")), writer)

        val error = state.toggleLike(track("a"))

        assertNull(error)
        assertEquals(listOf("a" to false), writer.calls)
        assertEquals(setOf("b"), state.likedIds)
        assertEquals(listOf("b"), state.likedTracks.map { it.id })
    }

    @Test
    fun `si falla el PUT vuelve atras y devuelve aviso`() = runBlocking {
        val writer = FakeLikesWriter().apply { fail = true }
        val state = newState(true, listOf(track("b")), writer)

        val error = state.toggleLike(track("a"))

        assertTrue((error ?: "").contains("PC"))
        assertFalse("a" in state.likedIds)
        assertEquals(listOf("b"), state.likedTracks.map { it.id })
    }

    @Test
    fun `si falla el DELETE restaura el tema en su posicion original`() = runBlocking {
        val writer = FakeLikesWriter().apply { fail = true }
        val state = newState(true, listOf(track("a"), track("b"), track("c")), writer)

        val error = state.toggleLike(track("b"))

        assertTrue((error ?: "").isNotBlank())
        assertEquals(listOf("a", "b", "c"), state.likedTracks.map { it.id })
        assertEquals(setOf("a", "b", "c"), state.likedIds)
    }

    @Test
    fun `sin capacidad likes no hay corazones ni llamadas`() = runBlocking {
        val writer = FakeLikesWriter()
        val state = newState(false, emptyList(), writer)

        assertFalse(state.likesSupported)
        val error = state.toggleLike(track("a"))

        assertNull(error)
        assertTrue(writer.calls.isEmpty())
        assertTrue(state.likedIds.isEmpty())
        assertTrue(state.likedTracks.isEmpty())
    }

    @Test
    fun `con capacidad desconocida no se muestra ni se llama`() = runBlocking {
        val writer = FakeLikesWriter()
        val state = newState(null, emptyList(), writer)

        assertFalse(state.likesSupported)
        assertNull(state.toggleLike(track("a")))
        assertTrue(writer.calls.isEmpty())
    }

    @Test
    fun `el estado en cache conserva capacidad y me gusta`() {
        val writer = FakeLikesWriter()
        val state = newState(true, listOf(track("a")), writer)

        assertTrue(state.likesSupported)
        assertEquals(setOf("a"), state.likedIds)
        assertEquals(listOf("a"), state.likedTracks.map { it.id })
    }
}
