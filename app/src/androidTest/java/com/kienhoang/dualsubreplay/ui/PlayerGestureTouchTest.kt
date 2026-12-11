package com.kienhoang.dualsubreplay.ui

import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * The video's up/down swipe against a real window (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md):
 * a clear vertical swipe is the player's, everything else stays the page's, and the first move that
 * makes it a swipe tells the host to end the page's touch.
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
    ): PlayerGestureController =
        PlayerGestureController(
            context = compose.activity,
            brightness = brightness,
            videoBottomPx = { bottomPx },
            onLevel = onLevel,
        )

    @Test
    fun aTapAndASidewaysDragStayWithThePage() {
        compose.activity.runOnUiThread {
            val gestures = controller(PlayerWindowBrightness())
            val view = touchView()
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 600f, 0)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 101f, 601f, 120)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 600f, 1_000)))
            // Sideways, like scrubbing YouTube's progress bar.
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 190f, 590f, 1_050)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 280f, 585f, 1_100)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 280f, 585f, 1_150)))
        }
    }

    @Test
    fun aSwipeBelowTheVideoOrWithoutAPlayerIsNotTheSwipes() {
        compose.activity.runOnUiThread {
            val gestures = controller(PlayerWindowBrightness())
            val view = touchView()
            // YouTube's comments start under the player: scrolling there still scrolls.
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 750f, 0)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 500f, 60)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 100f, 500f, 120)))
            // No player on screen: inert.
            val noPlayer = controller(PlayerWindowBrightness(), bottomPx = null)
            assertEquals(PlayerTouchOutcome.PASS, noPlayer.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 600f, 1_000)))
            assertEquals(PlayerTouchOutcome.PASS, noPlayer.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 400f, 1_060)))
            assertEquals(PlayerTouchOutcome.PASS, noPlayer.onTouch(view, motion(MotionEvent.ACTION_UP, 100f, 400f, 1_120)))
        }
    }

    @Test
    fun theFirstSwipeMoveTellsTheHostToEndThePagesTouch() {
        compose.activity.runOnUiThread {
            val gestures = controller(PlayerWindowBrightness())
            val view = touchView()
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 300f, 700f, 0)))
            assertEquals(PlayerTouchOutcome.TAKE_OVER, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 500f, 50)))
            // The rest of the swipe is the player's, and the page gets nothing.
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 300f, 100)))
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 300f, 300f, 150)))
            // A second finger ends it, and the next touch starts over.
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 300f, 700f, 1_000)))
            assertEquals(PlayerTouchOutcome.TAKE_OVER, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 500f, 1_050)))
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_POINTER_DOWN, 320f, 700f, 1_060)))
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 520f, 1_070)))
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
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 100f, 700f, 0)))
            // The move that passes the touch slop starts the swipe; the one after it moves the level.
            assertEquals(PlayerTouchOutcome.TAKE_OVER, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 500f, 50)))
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 100f, 300f, 100)))
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 100f, 300f, 150)))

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
            assertEquals(PlayerTouchOutcome.PASS, gestures.onTouch(view, motion(MotionEvent.ACTION_DOWN, 300f, 700f, 0)))
            assertEquals(PlayerTouchOutcome.TAKE_OVER, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 500f, 50)))
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_MOVE, 300f, 300f, 100)))
            assertEquals(PlayerTouchOutcome.CONSUME, gestures.onTouch(view, motion(MotionEvent.ACTION_UP, 300f, 300f, 150)))
            // 2/7 of the way up from silence.
            val expected = mediaVolumeForLevel(200f / videoBottom, max)
            assertEquals(PlayerGestureSide.VOLUME, side)
            assertEquals(expected, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            // The pill shows the step Android kept, not a level it does not have.
            assertEquals(expected.toFloat() / max, level, 0.001f)
        }
    }
}
