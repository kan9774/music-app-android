package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.playback.PersistedQueue
import com.kan9774.musicapp.playback.QueueItem
import com.kan9774.musicapp.playback.QueueLogic
import com.kan9774.musicapp.playback.QueuePersistenceCodec
import com.kan9774.musicapp.playback.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueManualTest {

    private fun track(id: String): Track = Track(id = id, title = "Tema $id", artist = "Artista $id")

    private fun ids(items: List<QueueItem>): List<String> = items.map { it.track.id }

    private fun manual(vararg ids: String): List<QueueItem> =
        ids.map { QueueItem(track(it), isManual = true) }

    private fun context(vararg ids: String): List<QueueItem> =
        ids.map { QueueItem(track(it), isManual = false) }

    @Test
    fun manualSeInsertaDespuesDelActualYDeLosManualesPendientes() {
        val items = context("a", "b", "c")
        val first = QueueLogic.addManual(items, currentIndex = 0, track = track("m1"))
        assertEquals(listOf("a", "m1", "b", "c"), ids(first))
        assertTrue(first[1].isManual)

        val second = QueueLogic.addManual(first, currentIndex = 0, track = track("m2"))
        assertEquals(listOf("a", "m1", "m2", "b", "c"), ids(second))
        assertTrue(second[1].isManual)
        assertTrue(second[2].isManual)
        assertFalse(second[3].isManual)
    }

    @Test
    fun manualSinActualEmpiezaUnaColaNueva() {
        val result = QueueLogic.addManual(emptyList(), currentIndex = -1, track = track("m"))
        assertEquals(listOf("m"), ids(result))
        assertTrue(result.single().isManual)
    }

    @Test
    fun colaDeAlbumConservaManualesAntesDelResto() {
        val preserved = manual("m1", "m2")
        val queue = QueueLogic.buildContextQueue(
            tracks = listOf(track("a"), track("b"), track("c")),
            startIndex = 0,
            preservedManual = preserved
        )
        assertEquals(listOf("a", "m1", "m2", "b", "c"), ids(queue))
        assertTrue(queue[1].isManual)
        assertTrue(queue[2].isManual)
        assertFalse(queue[3].isManual)
    }

    @Test
    fun noSePuedeQuitarElActualNiAnteriores() {
        val items = context("a") + manual("m") + context("b")
        assertEquals(ids(items), ids(QueueLogic.removeUpcoming(items, 0, 0)))
        assertEquals(ids(items), ids(QueueLogic.removeUpcoming(items, 1, 0)))
        assertEquals(listOf("a", "b"), ids(QueueLogic.removeUpcoming(items, 0, 1)))
        assertEquals(listOf("a", "m"), ids(QueueLogic.removeUpcoming(items, 0, 2)))
    }

    @Test
    fun reordenarMueveDentroDeLaSeccionYRespetaFronteraManual() {
        // actual a | manuales m1 m2 | contexto b c
        val items = context("a") + manual("m1", "m2") + context("b", "c")
        val reorderManual = QueueLogic.moveUpcoming(items, currentIndex = 0, from = 2, target = 1)
        assertEquals(listOf("a", "m2", "m1", "b", "c"), ids(reorderManual.items))

        val reorderContext = QueueLogic.moveUpcoming(items, currentIndex = 0, from = 4, target = 3)
        assertEquals(listOf("a", "m1", "m2", "c", "b"), ids(reorderContext.items))

        // Un manual no puede bajar más allá del último manual.
        val clampDown = QueueLogic.moveUpcoming(items, currentIndex = 0, from = 1, target = 4)
        assertEquals(listOf("a", "m2", "m1", "b", "c"), ids(clampDown.items))

        // Un tema de contexto no puede subir antes de los manuales.
        val clampUp = QueueLogic.moveUpcoming(items, currentIndex = 0, from = 3, target = 1)
        assertEquals(ids(items), ids(clampUp.items))
        assertFalse(clampUp.changed)
    }

    @Test
    fun swapTargetBloqueaElCruceEntreManualYContexto() {
        val items = context("a") + manual("m") + context("b", "c")
        assertNull(QueueLogic.swapTarget(items, 0, 1, -1)) // primer manual no cruza al actual
        assertNull(QueueLogic.swapTarget(items, 0, 1, 1)) // manual no cruza a contexto
        assertNull(QueueLogic.swapTarget(items, 0, 2, -1)) // contexto no cruza a manual
        assertEquals(3, QueueLogic.swapTarget(items, 0, 2, 1))
        assertNull(QueueLogic.swapTarget(items, 0, 0, 1)) // actual no se mueve
    }

    @Test
    fun persistenciaCodificaYDecodificaManualesYEstado() {
        val entries = listOf(
            QueueItem(
                track = Track(
                    id = "t1",
                    title = "Uno",
                    artist = "Art",
                    album = "Álbum",
                    durationSeconds = 123.5,
                    hasCover = true
                ),
                isManual = false
            ),
            QueueItem(track = track("t2"), isManual = true),
            QueueItem(track = track("t3"), isManual = false)
        )
        val original = PersistedQueue(
            entries = entries,
            currentIndex = 1,
            positionMs = 42_000L,
            shuffleEnabled = true,
            repeatMode = RepeatMode.ALL,
            configKey = "192.168.1.10:8080"
        )
        val raw = QueuePersistenceCodec.encode(original)
        val decoded = QueuePersistenceCodec.decode(raw)
        assertNotNull(decoded)
        assertEquals(listOf("t1", "t2", "t3"), ids(decoded!!.entries))
        assertEquals(listOf(false, true, false), decoded.entries.map { it.isManual })
        assertEquals("Uno", decoded.entries[0].track.title)
        assertEquals("Art", decoded.entries[0].track.artist)
        assertEquals("Álbum", decoded.entries[0].track.album)
        assertEquals(123.5, decoded.entries[0].track.durationSeconds)
        assertEquals(1, decoded.currentIndex)
        assertEquals(42_000L, decoded.positionMs)
        assertTrue(decoded.shuffleEnabled)
        assertEquals(RepeatMode.ALL, decoded.repeatMode)
        assertEquals("192.168.1.10:8080", decoded.configKey)
    }

    @Test
    fun persistenciaDescartaBasura() {
        assertNull(QueuePersistenceCodec.decode(null))
        assertNull(QueuePersistenceCodec.decode(""))
        assertNull(QueuePersistenceCodec.decode("no es json"))
        assertNull(QueuePersistenceCodec.decode("{\"entries\":[]}"))
    }
}
