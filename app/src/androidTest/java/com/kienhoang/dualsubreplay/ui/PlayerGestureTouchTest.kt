package com.kienhoang.dualsubreplay.ui

import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The video's up/down swipe against a real window (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md):
 * a clear vertical swipe is the player's, everything else stays the page's, and the page's speed is
 * locked only while a swipe runs.
 */
class PlayerGestureTouchTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val viewWidth = 400
    private val viewHeight = 800
    private val videoBottom = 700f
    private val downTime = 1_000L

    private fun motion(
        action: Int,
        x: Float,
        y: Float,
        elapsedMs: Long,
    ): MotionEvent = MotionEvent.obtain(downTime, downTime + elapsedMs, action, x, y, 0)

    private fun touchView(): View =
        View(compose.activity).apply {
            layout(0, 0, viewWidth, viewHeight)
        }

    private fun controller(
        brightness: PlayerWindowBrightness,
        bottomPx: Float? = videoBottom,
        onLevel: (PlayerGestureSide, Float) -> Unit = { _, _ -> },
        guards: MutableList<Boolean> = mutableListOf(),
    ): PlayerGestureController =
        PlayerGestureController(
            context = compose.activity,
            brightness = brightness,
            videoBottomPx = { bottomPx },
            onLevel = onLevel,
            onSwipeSpeedGuard = { guards += it },
        )

    @Test
    fun aTapAndASidewaysDragStayWithThePage() {
        compose.activity.runOnUiThread {
            val guards = mutableListOf<Boolean>()
            val gestures = controller(PlayerWindowBrightness(), guards = guards)
            val view = touchView()
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 600f, 0)))
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 101f, 601f, 120)))
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 600f, 1_000)))
            // Sideways, like scrubbing YouTube's progress bar.
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 190f, 590f, 1_050)))
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 280f, 585f, 1_100)))
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 280f, 585f, 1_150)))
            // A press and hold on the video is still YouTube's: the page may speed up for it.
            assertEquals(emptyList<Boolean>(), guards)
        }
    }

    @Test
    fun aSwipeBelowTheVideoOrWithoutAPlayerIsNotTheSwipes() {
        compose.activity.runOnUiThread {
            val guards = mutableListOf<Boolean>()
            val gestures = controller(PlayerWindowBrightness(), guards = guards)
            val view = touchView()
            // YouTube's comments start under the player: scrolling there still scrolls.
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 750f, 0)))
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 500f, 60)))
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 100f, 500f, 120)))
            // No player on screen: inert.
            val noPlayer = controller(PlayerWindowBrightness(), bottomPx = null, guards = guards)
            assertFalse(noPlayer.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 600f, 1_000)))
            assertFalse(noPlayer.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 400f, 1_060)))
            assertFalse(noPlayer.onTouch(view, motion(MotionEvent.ACTION_UP, 100f, 400f, 1_120)))
            assertEquals(emptyList<Boolean>(), guards)
        }
    }

    @Test
    fun aSwipeLocksThePagesSpeedUntilTheFingerLifts() {
        compose.activity.runOnUiThread {
            val guards = mutableListOf<Boolean>()
            val gestures = controller(PlayerWindowBrightness(), guards = guards)
            val view = touchView()
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 300f, 700f, 0)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 500f, 50)))
            assertTrue(guards.last())
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 300f, 100)))
            // Every move of one swipe locks once.
            assertEquals(1, guards.size)
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 300f, 300f, 150)))
            assertEquals(listOf(true, false), guards)
            // A second finger ends the swipe, and the page's speed, with the first touch.
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 300f, 700f, 1_000)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 500f, 1_050)))
            assertTrue(guards.last())
            gestures.onTouch(view, motion(MotionEvent.ACTION_POINTER_DOWN, 320f, 700f, 1_060))
            assertFalse(guards.last())
        }
    }

    @Test
    fun aSwipeOnTheLeftSetsTheWindowBrightness() {
        val brightness = PlayerWindowBrightness()
        var side = PlayerGestureSide.VOLUME
        var level = 0f
        compose.activity.runOnUiThread {
            brightness.register(compose.activity.window)
            // A known start, so the drag's own step is what the test checks.
            brightness.apply(0.5f)
            val gestures =
                controller(
                    brightness,
                    onLevel = { changedSide, changedLevel ->
                        side = changedSide
                        level = changedLevel
                    },
                )
            val view = touchView()
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 700f, 0)))
            // The move that passes the touch slop starts the swipe; the one after it moves the level.
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 500f, 50)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 300f, 100)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 100f, 300f, 150)))

            assertEquals(PlayerGestureSide.BRIGHTNESS, side)
            assertEquals(0.5f + 200f / videoBottom, level, 0.01f)
            assertEquals(level, compose.activity.window.attributes.screenBrightness, 0.01f)
            brightness.unregister(compose.activity.window)
        }
    }

    @Test
    fun aSwipeOnTheRightSetsTheMediaVolume() {
        val audio = compose.activity.getSystemService(AudioManager::class.java)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return
        compose.activity.runOnUiThread {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            var side = PlayerGestureSide.BRIGHTNESS
            var level = 0f
            val gestures =
                controller(
                    PlayerWindowBrightness(),
                    onLevel = { changedSide, changedLevel ->
                        side = changedSide
                        level = changedLevel
                    },
                )
            val view = touchView()
            assertFalse(gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 300f, 700f, 0)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 500f, 50)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 300f, 100)))
            assertTrue(gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 300f, 300f, 150)))
            // 2/7 of the way up from silence.
            val expected = mediaVolumeForLevel(200f / videoBottom, max)
            assertEquals(PlayerGestureSide.VOLUME, side)
            assertEquals(expected, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            // The pill shows the step Android kept, not a level it does not have.
            assertEquals(expected.toFloat() / max, level, 0.001f)
        }
    }
}
