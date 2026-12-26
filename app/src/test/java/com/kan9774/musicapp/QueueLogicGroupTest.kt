package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.playback.QueueLogic
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicGroupTest {
    private fun track(id: String) = Track(
        id = id,
        title = "Tema $id",
        artist = "Artista $id"
    )

    @Test
    fun planForGroupKeepsOnlyGroupTracksAndSelectedIndex() {
        val group = listOf(track("a"), track("b"), track("c"))
        val library = listOf(track("z"))
        val plan = QueueLogic.planForGroup(group, "b")!!
        assertEquals(listOf("a", "b", "c"), plan.tracks.map { it.id })
        assertEquals(1, plan.startIndex)
        assertEquals(listOf("a", "b", "c"), plan.tracks.map { it.id }.filter { it in listOf("a", "b", "c") })
    }

    @Test
    fun planForGroupReturnsNullWhenSelectedIsMissing() {
        assertNull(QueueLogic.planForGroup(listOf(track("a")), "zzz"))
    }

    @Test
    fun planShuffledGroupShufflesAllGroupTracksOnce() {
        val group = listOf(track("a"), track("b"), track("c"))
        val plan = QueueLogic.planShuffledGroup(group, Random(42))!!
        assertEquals(3, plan.tracks.size)
        assertEquals(setOf("a", "b", "c"), plan.tracks.map { it.id }.toSet())
        assertEquals(0, plan.startIndex)
        assertTrue(plan.tracks.all { it.id in listOf("a", "b", "c") })
    }

    @Test
    fun planShuffledGroupFromStartsAtSelectedTrack() {
        val group = listOf(track("a"), track("b"), track("c"))
        val plan = QueueLogic.planShuffledGroupFrom(group, "b", Random(7))!!
        assertEquals("b", plan.tracks.first().id)
        assertEquals(setOf("a", "b", "c"), plan.tracks.map { it.id }.toSet())
        assertEquals(0, plan.startIndex)
    }

    @Test
    fun groupPlansContainNoLibraryTracks() {
        val group = listOf(track("a"), track("b"))
        val plan = QueueLogic.planForGroup(group, "a")!!
        for (track in plan.tracks) {
            assertTrue(track.id in listOf("a", "b"))
        }
    }
}
