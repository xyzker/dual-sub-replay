package com.kienhoang.dualsubreplay.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The brightness/volume swipe's rules (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md). */
class PlayerGesturesTest {
    private val watchPage = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
    private val shortsPage = "https://m.youtube.com/shorts/dQw4w9WgXcQ"
    private val frame = PagePlayerFrame(bottomFraction = 0.32f, viewportAspect = 2.1f)

    @Test
    fun theLeftHalfChangesBrightnessAndTheRightHalfVolume() {
        assertEquals(PlayerGestureSide.BRIGHTNESS, playerGestureSide(x = 0f, widthPx = 400f))
        assertEquals(PlayerGestureSide.BRIGHTNESS, playerGestureSide(x = 199f, widthPx = 400f))
        assertEquals(PlayerGestureSide.VOLUME, playerGestureSide(x = 200f, widthPx = 400f))
        assertEquals(PlayerGestureSide.VOLUME, playerGestureSide(x = 399f, widthPx = 400f))
        // A view that was not laid out yet keeps brightness, never a crash.
        assertEquals(PlayerGestureSide.BRIGHTNESS, playerGestureSide(x = 0f, widthPx = 0f))
    }

    @Test
    fun brightnessRisesGoingUpAndFallsGoingDown() {
        assertEquals(0.75f, draggedLevel(start = 0.5f, upwardPx = 100f, rangePx = 400f), 0.0001f)
        assertEquals(0.25f, draggedLevel(start = 0.5f, upwardPx = -100f, rangePx = 400f), 0.0001f)
        assertEquals(0.5f, draggedLevel(start = 0.5f, upwardPx = 0f, rangePx = 400f), 0.0001f)
    }

    @Test
    fun theLevelStopsAtTheEnds() {
        assertEquals(1f, draggedLevel(start = 0.9f, upwardPx = 100f, rangePx = 400f), 0.0001f)
        assertEquals(0f, draggedLevel(start = 0.1f, upwardPx = -100f, rangePx = 400f), 0.0001f)
        // A view with no height yet changes nothing, and neither does a broken start.
        assertEquals(0.6f, draggedLevel(start = 0.6f, upwardPx = 100f, rangePx = 0f), 0.0001f)
        assertEquals(0.5f, draggedLevel(start = Float.NaN, upwardPx = 0f, rangePx = 400f), 0.0001f)
        assertEquals(1f, draggedLevel(start = 2f, upwardPx = 0f, rangePx = 400f), 0.0001f)
    }

    @Test
    fun theMediaVolumeStepFollowsTheLevel() {
        assertEquals(0, mediaVolumeForLevel(level = 0f, maxVolume = 15))
        assertEquals(8, mediaVolumeForLevel(level = 0.5f, maxVolume = 15))
        assertEquals(15, mediaVolumeForLevel(level = 1f, maxVolume = 15))
        assertEquals(15, mediaVolumeForLevel(level = 2f, maxVolume = 15))
        assertEquals(0, mediaVolumeForLevel(level = 0.5f, maxVolume = 0))
    }

    @Test
    fun aTapOrASidewaysDragIsNotASwipe() {
        val swipe = PlayerGestureRecognizer(touchSlopPx = 8f)
        swipe.down(x = 100f, y = 500f, widthPx = 400f)
        assertFalse(swipe.isSwipe(100f, 495f))
        assertFalse(swipe.active)
        // Mostly sideways, like dragging YouTube's progress bar: still the page's touch.
        assertFalse(swipe.isSwipe(180f, 488f))
        assertFalse(swipe.active)
        // Long presses never move, so they never reach the gesture.
        assertFalse(swipe.isSwipe(100f, 500f))
        swipe.reset()
        assertFalse(swipe.active)
    }

    @Test
    fun aSwipeIsMeasuredFromWhereTheFingerPassedTheSlop() {
        val swipe = PlayerGestureRecognizer(touchSlopPx = 8f)
        swipe.down(x = 300f, y = 500f, widthPx = 400f)
        assertEquals(PlayerGestureSide.VOLUME, swipe.side)
        assertTrue(swipe.isSwipe(300f, 480f))
        assertTrue(swipe.active)
        // The 20 px that started the swipe do not jump the level; the rest moves it.
        assertEquals(0f, swipe.upwardPx(480f), 0.0001f)
        assertEquals(80f, swipe.upwardPx(400f), 0.0001f)
        assertEquals(-40f, swipe.upwardPx(520f), 0.0001f)
        swipe.reset()
        assertFalse(swipe.active)
    }

    @Test
    fun onlyAPlayableNonShortsPageWithAPlayerTakesTheSwipe() {
        assertTrue(playerSwipesActOnPage(watchPage, frame))
        assertTrue(playerSwipesActOnUrl(watchPage))
        // Shorts swipe by themselves: never the player's.
        assertFalse(playerSwipesActOnPage(shortsPage, frame))
        assertFalse(playerSwipesActOnUrl(shortsPage))
        // No video: YouTube's home, search and Google's sign-in pages keep their gestures.
        assertFalse(playerSwipesActOnUrl("https://m.youtube.com/"))
        assertFalse(playerSwipesActOnUrl("https://accounts.google.com/signin"))
        assertFalse(playerSwipesActOnUrl(null))
        // A page with no player on screen yet, or a stale frame without a page, takes nothing.
        assertFalse(playerSwipesActOnPage(watchPage, null))
        assertFalse(playerSwipesActOnPage(null, frame))
        assertFalse(playerSwipesActOnUrl(""))
    }

    @Test
    fun theVideoBottomIsUsedOnlyInThisViewShape() {
        // A view 400 x 800 px (aspect 0.5) whose frame was taken in the same shape.
        val frame = PagePlayerFrame(bottomFraction = 0.32f, viewportAspect = 0.5f)
        assertEquals(256f, playerFrameBottomPx(frame, 400, 800)!!, 0.001f)
        // A frame from before a turn, or a broken one, leaves the swipe off instead of guessing.
        assertNull(playerFrameBottomPx(PagePlayerFrame(bottomFraction = 0.32f, viewportAspect = 2.1f), 400, 800))
        assertNull(playerFrameBottomPx(null, 400, 800))
        assertNull(playerFrameBottomPx(PagePlayerFrame(bottomFraction = 0f, viewportAspect = 0.5f), 400, 800))
        assertNull(playerFrameBottomPx(PagePlayerFrame(bottomFraction = 1.5f, viewportAspect = 0.5f), 400, 800))
        assertNull(playerFrameBottomPx(PagePlayerFrame(bottomFraction = 0.32f, viewportAspect = Float.NaN), 400, 800))
        assertNull(playerFrameBottomPx(frame, 0, 0))
    }
}
