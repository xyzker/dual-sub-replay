package com.kienhoang.dualsubreplay.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import com.kienhoang.dualsubreplay.data.IS_PLAY_BUILD

/**
 * Android's WebView pauses a page's video itself as soon as its window is hidden (screen off,
 * Home, another app), before any page script can react. While a video plays, this WebView keeps
 * telling WebView its window is visible, so the video keeps playing off screen; at every other
 * time it passes the real visibility on.
 */
@SuppressLint("ViewConstructor")
internal class OffScreenPlaybackWebView(
    context: Context,
    private val keepPlaying: () -> Boolean,
    /** Brightness and volume swipes; it sees each touch first and takes only a swipe
     *  (`ui/PlayerGestures.kt`). */
    private val swipes: PlayerGestureController? = null,
) : WebView(context) {
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(windowVisibilityForPage(visibility, keepPlaying()))
    }

    // The WebView provider can skip View's OnTouchListener and intercept, so record every touch here.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (swipes?.onTouch(this, event)) {
            PlayerTouchOutcome.CONSUME -> return true
            PlayerTouchOutcome.TAKE_OVER -> {
                cancelPageTouch(event)
                return true
            }
            PlayerTouchOutcome.PASS, null -> Unit
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) recordPageTouch()
        return super.dispatchTouchEvent(event)
    }

    /** Ends the page's touch through the WebView's own dispatch, so it reaches the renderer. */
    private fun cancelPageTouch(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        runCatching { super.dispatchTouchEvent(cancel) }
        cancel.recycle()
    }
}

/**
 * Holds WebView's full-screen video view, which WebView creates itself and the app cannot
 * subclass. It sits in its own dialog window, so without this it heard the real "hidden" when the
 * screen turned off and WebView paused the video until the app said "visible" again a moment
 * later: a short gap in the sound. While a video plays, its children hear "visible" straight away.
 */
@SuppressLint("ViewConstructor")
internal class OffScreenPlaybackFrame(
    context: Context,
    /** Brightness and volume swipes over the fullscreen video (`ui/PlayerGestures.kt`). */
    private val swipes: PlayerGestureController? = null,
    /** Two-finger video zoom and one-finger pan while zoomed (`ui/PlayerZoom.kt`). */
    private val zoom: PlayerZoomController? = null,
    private val keepPlaying: () -> Boolean,
) : FrameLayout(context) {
    override fun dispatchWindowVisibilityChanged(visibility: Int) {
        super.dispatchWindowVisibilityChanged(windowVisibilityForPage(visibility, keepPlaying()))
    }

    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) zoom?.reset()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val zoomOutcome = zoom?.onTouch(this, event) ?: PlayerTouchOutcome.PASS
        if (zoomOutcome != PlayerTouchOutcome.PASS) {
            if (zoomOutcome == PlayerTouchOutcome.TAKE_OVER) cancelPageTouch(event)
            swipes?.cancel()
            return true
        }
        when (swipes?.onTouch(this, event)) {
            PlayerTouchOutcome.CONSUME -> return true
            PlayerTouchOutcome.TAKE_OVER -> {
                cancelPageTouch(event)
                return true
            }
            PlayerTouchOutcome.PASS, null -> Unit
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) recordPageTouch()
        return super.dispatchTouchEvent(event)
    }

    /** The page's touch went to Chromium's own fullscreen video view (the child here), not to a WebView of ours. */
    private fun cancelPageTouch(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        for (index in 0 until childCount) getChildAt(index).dispatchTouchEvent(cancel)
        cancel.recycle()
    }
}

internal fun windowVisibilityForPage(
    actualVisibility: Int,
    keepPlaying: Boolean,
    playStore: Boolean = IS_PLAY_BUILD,
): Int = if (keepPlaying && playsOffScreen(playStore)) View.VISIBLE else actualVisibility

/**
 * Screen-off playback (owner decision 2026-10-13) is in the GitHub build only. YouTube keeps it for
 * Premium and Google Play removes apps that break YouTube's terms, so the Play build ([IS_PLAY_BUILD])
 * pauses the video when the app is hidden, with no media notification or earphone controls.
 */
internal fun playsOffScreen(playStore: Boolean = IS_PLAY_BUILD): Boolean = !playStore
