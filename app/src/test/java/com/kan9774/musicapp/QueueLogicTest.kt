package com.kan9774.musicapp

import com.kan9774.musicapp.api.Track
import com.kan9774.musicapp.playback.QueueLogic
import com.kan9774.musicapp.playback.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {
    private fun track(id: String) = Track(
        id = id,
        title = "Título $id",
        artist = "Artista $id"
    )

    @Test
    fun planFromLoadedStartsAtSelectedTrackAndKeepsOrder() {
        val loaded = listOf(track("a"), track("b"), track("c"))
        val plan = QueueLogic.planFromLoaded(loaded, "b")!!
        assertEquals(listOf("a", "b", "c"), plan.tracks.map { it.id })
        assertEquals(1, plan.startIndex)
    }

    @Test
    fun planFromLoadedReturnsNullWhenSelectedIsMissing() {
        val loaded = listOf(track("a"), track("b"))
        assertNull(QueueLogic.planFromLoaded(loaded, "zzz"))
    }

    @Test
    fun planFromLoadedDeduplicatesIdsKeepingFirstOccurrence() {
        val loaded = listOf(track("a"), track("b"), track("a"), track("c"))
        val plan = QueueLogic.planFromLoaded(loaded, "b")!!
        assertEquals(listOf("a", "b", "c"), plan.tracks.map { it.id })
        assertEquals(1, plan.startIndex)
    }

    @Test
    fun tracksToAppendOnlyAddsNewIdsInOrder() {
        val existing = listOf(track("a"), track("b"))
        val incoming = listOf(track("b"), track("c"), track("d"), track("c"))
        val extra = QueueLogic.tracksToAppend(existing, incoming)
        assertEquals(listOf("c", "d"), extra.map { it.id })
    }

    @Test
    fun extendCompletesLibraryQueueWithoutChangingSelectedIndex() {
        val loaded = listOf(track("a"), track("b"))
        val plan = QueueLogic.planFromLoaded(loaded, "b")!!
        val extended = QueueLogic.extend(plan, listOf(track("b"), track("c"), track("d")))
        assertEquals(listOf("a", "b", "c", "d"), extended.tracks.map { it.id })
        assertEquals(1, extended.startIndex)
    }

    @Test
    fun extendWithOnlyDuplicatesKeepsOriginalPlan() {
        val plan = QueueLogic.planFromLoaded(listOf(track("a"), track("b")), "a")!!
        val extended = QueueLogic.extend(plan, listOf(track("a"), track("b")))
        assertEquals(plan, extended)
    }

    @Test
    fun appendIdsUsesCurrentControllerQueueIds() {
        val incoming = listOf(track("b"), track("c"), track("a"), track("d"))
        val append = QueueLogic.appendIds(listOf("a", "b"), incoming)
        assertEquals(listOf("c", "d"), append.map { it.id })
    }

    @Test
    fun repeatModeCyclesOffAllOne() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
        assertEquals("No", RepeatMode.OFF.label)
        assertEquals("Todo", RepeatMode.ALL.label)
        assertEquals("Uno", RepeatMode.ONE.label)
    }

    @Test
    fun pausedPlaybackStopsServiceWhenTaskRemoved() {
        assertTrue(QueueLogic.shouldStopWhenTaskRemoved(isPlaying = false))
        assertFalse(QueueLogic.shouldStopWhenTaskRemoved(isPlaying = true))
    }
}
