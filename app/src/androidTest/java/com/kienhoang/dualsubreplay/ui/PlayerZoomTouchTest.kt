package com.kienhoang.dualsubreplay.ui

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Two-finger video zoom in fullscreen (docs/specs/2026-12-17-fullscreen-video-pinch-zoom.md):
 * pinch takes over and scales the video view, taps stay with the page, a zoomed drag pans, and
 * the frame cancels Chromium's page touch when the zoom takes over.
 */
class PlayerZoomTouchTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val width = 400
    private val height = 800
    private val downTime = 1_000L

    private fun event(
        action: Int,
        vararg points: Pair<Float, Float>,
        eventTime: Long = downTime,
    ): MotionEvent {
        val properties =
            Array(points.size) { index ->
                MotionEvent.PointerProperties().apply {
                    id = index
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                }
            }
        val coords =
            Array(points.size) { index ->
                MotionEvent.PointerCoords().apply {
                    x = points[index].first
                    y = points[index].second
                    pressure = 1f
                    size = 1f
                }
            }
        return MotionEvent.obtain(
            downTime,
            eventTime,
            action,
            points.size,
            properties,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
        )
    }

    private fun pointerDown(index: Int) = MotionEvent.ACTION_POINTER_DOWN or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

    private fun pointerUp(index: Int) = MotionEvent.ACTION_POINTER_UP or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)

    private fun laidOutView(): View =
        View(compose.activity).apply {
            layout(0, 0, width, height)
        }

    private fun zoomIn(
        controller: PlayerZoomController,
        view: View,
        target: View,
    ) {
        assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_DOWN, 150f to 400f)))
        assertEquals(
            PlayerTouchOutcome.PASS,
            controller.onTouch(view, event(pointerDown(1), 150f to 400f, 250f to 400f)),
        )
        // The first move past the slop starts the pinch; the next one applies its scale.
        assertEquals(
            PlayerTouchOutcome.TAKE_OVER,
            controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 50f to 400f, 350f to 400f)),
        )
        assertEquals(
            PlayerTouchOutcome.CONSUME,
            controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 0f to 400f, 400f to 400f)),
        )
        assertEquals(PlayerTouchOutcome.CONSUME, controller.onTouch(view, event(pointerUp(1), 0f to 400f, 400f to 400f)))
        assertEquals(PlayerTouchOutcome.CONSUME, controller.onTouch(view, event(MotionEvent.ACTION_UP, 0f to 400f)))
        assertTrue(target.scaleX > 1f)
    }

    @Test
    fun aTwoFingerTapStaysWithThePage() {
        compose.activity.runOnUiThread {
            val target = laidOutView()
            val controller = PlayerZoomController(compose.activity, target)
            val view = laidOutView()
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_DOWN, 150f to 400f)))
            assertEquals(
                PlayerTouchOutcome.PASS,
                controller.onTouch(view, event(pointerDown(1), 150f to 400f, 250f to 400f)),
            )
            assertEquals(
                PlayerTouchOutcome.PASS,
                controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 150f to 401f, 250f to 401f)),
            )
            assertEquals(
                PlayerTouchOutcome.PASS,
                controller.onTouch(view, event(pointerUp(1), 150f to 401f, 250f to 401f)),
            )
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_UP, 150f to 401f)))
            assertEquals(1f, target.scaleX, 0.0001f)
        }
    }

    @Test
    fun pinchingOutZoomsTheTargetAndTakesOverTheTouch() {
        compose.activity.runOnUiThread {
            val target = laidOutView()
            var reported = 0f
            val controller = PlayerZoomController(compose.activity, target) { reported = it }
            val view = laidOutView()
            zoomIn(controller, view, target)
            assertTrue(reported > 1f)
            assertEquals(target.scaleX, target.scaleY, 0.0001f)
        }
    }

    @Test
    fun pinchingBackInReturnsToOriginalSize() {
        compose.activity.runOnUiThread {
            val target = laidOutView()
            val controller = PlayerZoomController(compose.activity, target)
            val view = laidOutView()
            zoomIn(controller, view, target)
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_DOWN, 0f to 400f)))
            assertEquals(
                PlayerTouchOutcome.PASS,
                controller.onTouch(view, event(pointerDown(1), 0f to 400f, 400f to 400f)),
            )
            assertEquals(
                PlayerTouchOutcome.TAKE_OVER,
                controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 100f to 400f, 300f to 400f)),
            )
            assertEquals(
                PlayerTouchOutcome.CONSUME,
                controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 150f to 400f, 250f to 400f)),
            )
            assertEquals(
                PlayerTouchOutcome.CONSUME,
                controller.onTouch(view, event(pointerUp(1), 150f to 400f, 250f to 400f)),
            )
            assertEquals(PlayerTouchOutcome.CONSUME, controller.onTouch(view, event(MotionEvent.ACTION_UP, 150f to 400f)))
            assertEquals(1f, target.scaleX, 0.0001f)
            assertEquals(0f, target.translationX, 0.0001f)
            assertEquals(0f, target.translationY, 0.0001f)
        }
    }

    @Test
    fun aOneFingerDragAtOriginalSizeIsNotConsumed() {
        compose.activity.runOnUiThread {
            val target = laidOutView()
            val controller = PlayerZoomController(compose.activity, target)
            val view = laidOutView()
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_DOWN, 200f to 700f)))
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 200f to 400f)))
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_UP, 200f to 400f)))
            assertEquals(1f, target.scaleX, 0.0001f)
            assertEquals(0f, target.translationY, 0.0001f)
        }
    }

    @Test
    fun aOneFingerDragWhileZoomedPansAndTakesOver() {
        compose.activity.runOnUiThread {
            val target = laidOutView()
            val controller = PlayerZoomController(compose.activity, target)
            val view = laidOutView()
            zoomIn(controller, view, target)
            assertEquals(PlayerTouchOutcome.PASS, controller.onTouch(view, event(MotionEvent.ACTION_DOWN, 200f to 400f)))
            assertEquals(
                PlayerTouchOutcome.TAKE_OVER,
                controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 200f to 300f)),
            )
            assertEquals(
                PlayerTouchOutcome.CONSUME,
                controller.onTouch(view, event(MotionEvent.ACTION_MOVE, 200f to 200f)),
            )
            assertEquals(
                PlayerTouchOutcome.CONSUME,
                controller.onTouch(view, event(MotionEvent.ACTION_UP, 200f to 200f)),
            )
            assertTrue(target.translationY < 0f)
        }
    }

    @Test
    fun resetReturnsTheVideoToOriginalSize() {
        compose.activity.runOnUiThread {
            val target = laidOutView()
            val controller = PlayerZoomController(compose.activity, target)
            val view = laidOutView()
            zoomIn(controller, view, target)
            controller.reset()
            assertEquals(1f, target.scaleX, 0.0001f)
            assertEquals(1f, target.scaleY, 0.0001f)
            assertEquals(0f, target.translationX, 0.0001f)
            assertEquals(0f, target.translationY, 0.0001f)
        }
    }

    @Test
    fun theFullscreenFrameCancelsThePagesTouchWhenAPinchTakesOver() {
        compose.activity.runOnUiThread {
            val child =
                object : View(compose.activity) {
                    val heard = mutableListOf<Int>()

                    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                        heard += event.actionMasked
                        return true
                    }
                }
            val zoom = PlayerZoomController(compose.activity, child)
            val frame = OffScreenPlaybackFrame(compose.activity, zoom = zoom) { false }
            frame.addView(child, FrameLayout.LayoutParams(width, height))
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            frame.layout(0, 0, width, height)

            frame.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, 150f to 400f))
            frame.dispatchTouchEvent(event(pointerDown(1), 150f to 400f, 250f to 400f))
            frame.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, 50f to 400f, 350f to 400f))
            frame.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, 0f to 400f, 400f to 400f))

            assertEquals(
                listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL),
                child.heard,
            )
            assertTrue(child.scaleX > 1f)
        }
    }
}
