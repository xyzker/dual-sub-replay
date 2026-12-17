package com.kienhoang.dualsubreplay.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The fullscreen video zoom's math (docs/specs/2026-12-17-fullscreen-video-pinch-zoom.md). */
class PlayerZoomTest {
    private val width = 400f
    private val height = 800f

    @Test
    fun zoomStaysBetweenOriginalAndEightTimes() {
        assertEquals(1f, clampPlayerZoom(0.5f), 0.0001f)
        assertEquals(1f, clampPlayerZoom(1f), 0.0001f)
        assertEquals(2.5f, clampPlayerZoom(2.5f), 0.0001f)
        assertEquals(8f, clampPlayerZoom(20f), 0.0001f)
        assertEquals(1f, clampPlayerZoom(Float.NaN), 0.0001f)
        assertEquals(8f, clampPlayerZoom(Float.POSITIVE_INFINITY), 0.0001f)
    }

    @Test
    fun pinchingKeepsThePointUnderTheFingersStill() {
        val next =
            zoomedTransform(
                current = PlayerZoomTransform(),
                scaleFactor = 2f,
                previousFocusX = 300f,
                previousFocusY = 200f,
                focusX = 300f,
                focusY = 200f,
                widthPx = width,
                heightPx = height,
            )
        assertEquals(2f, next.scale, 0.0001f)
        // Focus is (100, -200) from the centre; scaling by 2 moves the translation by -100, +200.
        assertEquals(-100f, next.translationX, 0.0001f)
        assertEquals(200f, next.translationY, 0.0001f)
        // The local point that was under the focus is still under it.
        val localX = (300f - width / 2f) - 0f
        val localY = (200f - height / 2f) - 0f
        val screenX = next.translationX + next.scale * localX
        val screenY = next.translationY + next.scale * localY
        assertEquals(100f, screenX, 0.0001f)
        assertEquals(-200f, screenY, 0.0001f)
    }

    @Test
    fun pinchingInBackToOriginalClearsTheTranslation() {
        val zoomed = PlayerZoomTransform(scale = 2f, translationX = -100f, translationY = 200f)
        val next =
            zoomedTransform(
                current = zoomed,
                scaleFactor = 0.25f,
                previousFocusX = 300f,
                previousFocusY = 200f,
                focusX = 300f,
                focusY = 200f,
                widthPx = width,
                heightPx = height,
            )
        assertEquals(1f, next.scale, 0.0001f)
        assertEquals(0f, next.translationX, 0.0001f)
        assertEquals(0f, next.translationY, 0.0001f)
    }

    @Test
    fun zoomStopsAtEightTimesAndTranslationStaysInsideTheFrame() {
        val current = PlayerZoomTransform(scale = 1f, translationX = 0f, translationY = 0f)
        val next =
            zoomedTransform(
                current = current,
                scaleFactor = 20f,
                previousFocusX = 0f,
                previousFocusY = 0f,
                focusX = 0f,
                focusY = 0f,
                widthPx = width,
                heightPx = height,
            )
        assertEquals(8f, next.scale, 0.0001f)
        // At 8x the extra width is 7 * 400 / 2 = 1400 and the extra height is 7 * 800 / 2 = 2800.
        assertEquals(1400f, next.translationX, 0.0001f)
        assertEquals(2800f, next.translationY, 0.0001f)
    }

    @Test
    fun panningMovesAZoomedVideoAndStopsAtTheEdges() {
        val zoomed = PlayerZoomTransform(scale = 2f)
        val moved = pannedTransform(zoomed, dxPx = 30f, dyPx = -40f, widthPx = width, heightPx = height)
        assertEquals(30f, moved.translationX, 0.0001f)
        assertEquals(-40f, moved.translationY, 0.0001f)
        val clamped = pannedTransform(zoomed, dxPx = 5_000f, dyPx = -5_000f, widthPx = width, heightPx = height)
        assertEquals(200f, clamped.translationX, 0.0001f)
        assertEquals(-400f, clamped.translationY, 0.0001f)
        // At the original size there is nowhere to pan.
        val original = pannedTransform(PlayerZoomTransform(), 100f, 100f, width, height)
        assertEquals(0f, original.translationX, 0.0001f)
        assertEquals(0f, original.translationY, 0.0001f)
    }

    @Test
    fun movingBothFingersTogetherPansWithoutChangingTheScale() {
        val current = PlayerZoomTransform(scale = 2f, translationX = 10f, translationY = -20f)
        val next =
            zoomedTransform(
                current = current,
                scaleFactor = 1f,
                previousFocusX = 100f,
                previousFocusY = 100f,
                focusX = 120f,
                focusY = 110f,
                widthPx = width,
                heightPx = height,
            )
        assertEquals(2f, next.scale, 0.0001f)
        assertEquals(30f, next.translationX, 0.0001f)
        assertEquals(-10f, next.translationY, 0.0001f)
    }

    @Test
    fun brokenInputsChangeNothingAndClampSafely() {
        val current = PlayerZoomTransform(scale = 2f, translationX = 10f, translationY = 20f)
        assertEquals(
            current,
            zoomedTransform(current, scaleFactor = Float.NaN, 100f, 100f, 100f, 100f, width, height),
        )
        assertEquals(
            current,
            zoomedTransform(current, scaleFactor = 2f, 100f, 100f, 100f, 100f, 0f, height),
        )
        assertEquals(
            current,
            zoomedTransform(current, scaleFactor = 2f, 100f, 100f, Float.NaN, 100f, width, height),
        )
        assertEquals(current, pannedTransform(current, Float.NaN, 10f, width, height))
        val broken = clampPlayerZoomTransform(PlayerZoomTransform(scale = 2f, translationX = Float.NaN, translationY = 20f), width, height)
        assertEquals(0f, broken.translationX, 0.0001f)
        assertEquals(20f, broken.translationY, 0.0001f)
    }
}
