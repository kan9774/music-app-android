package com.kan9774.musicapp.overlay

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class PillLogicTest {
    private val slop = 8f
    private val swipe = 24f

    @Test
    fun autoShrinkIsFiveSeconds() {
        assertEquals(5000L, PillLogic.AUTO_SHRINK_MS)
    }

    @Test
    fun shouldShowPillOnlyWithActiveMedia() {
        assertEquals(false, PillLogic.shouldShowPill(hasMedia = false, playbackState = Player.STATE_READY))
        assertEquals(true, PillLogic.shouldShowPill(hasMedia = true, playbackState = Player.STATE_READY))
        assertEquals(false, PillLogic.shouldShowPill(hasMedia = true, playbackState = Player.STATE_IDLE))
        assertEquals(false, PillLogic.shouldShowPill(hasMedia = true, playbackState = Player.STATE_ENDED))
    }

    @Test
    fun tapOnSmallExpands() {
        assertEquals(PillAction.EXPAND, PillLogic.classifyGesture(0f, 0f, slop, swipe, expanded = false, tapInPlayButton = false))
    }

    @Test
    fun tapOnLargeOutsideButtonOpensApp() {
        assertEquals(PillAction.OPEN_APP, PillLogic.classifyGesture(0f, 0f, slop, swipe, expanded = true, tapInPlayButton = false))
    }

    @Test
    fun tapOnLargeInsidePlayButtonToggles() {
        assertEquals(PillAction.TOGGLE_PLAY_PAUSE, PillLogic.classifyGesture(0f, 0f, slop, swipe, expanded = true, tapInPlayButton = true))
    }

    @Test
    fun swipeRightGoesNextInBothSizes() {
        assertEquals(PillAction.NEXT, PillLogic.classifyGesture(swipe, 0f, slop, swipe, expanded = false, tapInPlayButton = false))
        assertEquals(PillAction.NEXT, PillLogic.classifyGesture(swipe, 0f, slop, swipe, expanded = true, tapInPlayButton = false))
    }

    @Test
    fun swipeLeftGoesPreviousInBothSizes() {
        assertEquals(PillAction.PREVIOUS, PillLogic.classifyGesture(-swipe, 0f, slop, swipe, expanded = false, tapInPlayButton = false))
        assertEquals(PillAction.PREVIOUS, PillLogic.classifyGesture(-swipe, 0f, slop, swipe, expanded = true, tapInPlayButton = false))
    }

    @Test
    fun smallSwipeDownExpandsAndLargeSwipeUpShrinks() {
        assertEquals(PillAction.EXPAND, PillLogic.classifyGesture(0f, swipe, slop, swipe, expanded = false, tapInPlayButton = false))
        assertEquals(PillAction.SHRINK, PillLogic.classifyGesture(0f, -swipe, slop, swipe, expanded = true, tapInPlayButton = false))
    }

    @Test
    fun ambiguousDiagonalDoesNothing() {
        assertEquals(PillAction.NONE, PillLogic.classifyGesture(swipe / 2, swipe / 2, slop, swipe, expanded = false, tapInPlayButton = false))
    }

    @Test
    fun horizontalDominatesOverVertical() {
        val action = PillLogic.classifyGesture(swipe, swipe / 2, slop, swipe, expanded = false, tapInPlayButton = false)
        assertEquals(PillAction.NEXT, action)
    }

    @Test
    fun playButtonHitTestMatchesGeometry() {
        // La píldora grande tiene ancho fijo y la radio del botón está en la derecha.
        val width = 340f
        val height = 112f
        val radius = 21f
        val margin = 14f
        assertEquals(true, PillLogic.isInPlayButton(width - margin - radius, height / 2f, width.toInt(), height.toInt(), radius, margin))
        assertEquals(false, PillLogic.isInPlayButton(10f, height / 2f, width.toInt(), height.toInt(), radius, margin))
    }
}
