package com.kienhoang.dualsubreplay.ui

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kienhoang.dualsubreplay.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Two-finger video zoom in fullscreen (owner request 2026-12-17), like the YouTube Android app:
 * pinch to zoom the video between 1x and 8x around the fingers, drag with one finger to pan while
 * zoomed, and leave fullscreen (or pinch back out) for the original size. Only the video view is
 * scaled; the app's subtitle box stays at its normal size.
 */
internal const val PLAYER_ZOOM_MIN = 1f
internal const val PLAYER_ZOOM_MAX = 8f

/** How long the zoom-level pill stays after the last change. */
private const val PLAYER_ZOOM_HUD_VISIBLE_MS = 1_000L

internal data class PlayerZoomTransform(
    val scale: Float = 1f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
)

internal fun clampPlayerZoom(scale: Float): Float = if (scale.isNaN()) PLAYER_ZOOM_MIN else scale.coerceIn(PLAYER_ZOOM_MIN, PLAYER_ZOOM_MAX)

/**
 * Keeps a zoomed video inside its frame: the scaled view must cover the whole frame, so its
 * translation stays within the extra width/height the scale created.
 */
internal fun clampPlayerZoomTransform(
    transform: PlayerZoomTransform,
    widthPx: Float,
    heightPx: Float,
): PlayerZoomTransform {
    val scale = clampPlayerZoom(transform.scale)
    val maxX = ((scale - 1f) * widthPx.coerceAtLeast(0f) / 2f).takeIf { it.isFinite() } ?: 0f
    val maxY = ((scale - 1f) * heightPx.coerceAtLeast(0f) / 2f).takeIf { it.isFinite() } ?: 0f
    return PlayerZoomTransform(
        scale = scale,
        translationX = transform.translationX.finiteOrZero().coerceIn(-maxX, maxX),
        translationY = transform.translationY.finiteOrZero().coerceIn(-maxY, maxY),
    )
}

/**
 * One pinch/pan step: the content under ([previousFocusX], [previousFocusY]) moves to
 * ([focusX], [focusY]) while scaling by [scaleFactor], so the point under the fingers stays put.
 */
internal fun zoomedTransform(
    current: PlayerZoomTransform,
    scaleFactor: Float,
    previousFocusX: Float,
    previousFocusY: Float,
    focusX: Float,
    focusY: Float,
    widthPx: Float,
    heightPx: Float,
): PlayerZoomTransform {
    if (
        !scaleFactor.isFinite() ||
        scaleFactor <= 0f ||
        widthPx <= 0f ||
        heightPx <= 0f ||
        !previousFocusX.isFinite() ||
        !previousFocusY.isFinite() ||
        !focusX.isFinite() ||
        !focusY.isFinite()
    ) {
        return current
    }
    val oldScale = clampPlayerZoom(current.scale)
    val newScale = clampPlayerZoom(oldScale * scaleFactor)
    val applied = if (oldScale > 0f) newScale / oldScale else 1f
    val centerX = widthPx / 2f
    val centerY = heightPx / 2f
    val previousX = previousFocusX - centerX
    val previousY = previousFocusY - centerY
    val focusFromCenterX = focusX - centerX
    val focusFromCenterY = focusY - centerY
    val translationX = focusFromCenterX - applied * (previousX - current.translationX)
    val translationY = focusFromCenterY - applied * (previousY - current.translationY)
    return clampPlayerZoomTransform(
        PlayerZoomTransform(newScale, translationX, translationY),
        widthPx,
        heightPx,
    )
}

/** Moves a zoomed video by ([dxPx], [dyPx]) without letting empty space show at the edges. */
internal fun pannedTransform(
    current: PlayerZoomTransform,
    dxPx: Float,
    dyPx: Float,
    widthPx: Float,
    heightPx: Float,
): PlayerZoomTransform {
    if (!dxPx.isFinite() || !dyPx.isFinite()) return current
    return clampPlayerZoomTransform(
        current.copy(
            translationX = current.translationX + dxPx,
            translationY = current.translationY + dyPx,
        ),
        widthPx,
        heightPx,
    )
}

private fun Float.finiteOrZero(): Float = if (isFinite()) this else 0f

private data class TwoPointerGeometry(
    val span: Float,
    val focusX: Float,
    val focusY: Float,
)

private fun twoPointerGeometry(
    event: MotionEvent,
    firstIndex: Int = 0,
    secondIndex: Int = 1,
): TwoPointerGeometry? {
    if (firstIndex !in 0 until event.pointerCount || secondIndex !in 0 until event.pointerCount) return null
    val x1 = event.getX(firstIndex)
    val y1 = event.getY(firstIndex)
    val x2 = event.getX(secondIndex)
    val y2 = event.getY(secondIndex)
    return TwoPointerGeometry(
        span = hypot(x2 - x1, y2 - y1),
        focusX = (x1 + x2) / 2f,
        focusY = (y1 + y2) / 2f,
    )
}

private fun twoPointerGeometryExcluding(
    event: MotionEvent,
    excludedIndex: Int,
): TwoPointerGeometry? {
    val remaining = (0 until event.pointerCount).filter { it != excludedIndex }
    if (remaining.size < 2) return null
    return twoPointerGeometry(event, remaining[0], remaining[1])
}

/**
 * Turns a fullscreen two-finger pinch into a scale around the fingers and, while zoomed, a
 * one-finger drag into a pan. The frame offers every touch first; taps, two-finger taps and every
 * touch at 1x stay with the page, and the first pinch/pan move takes the touch over and ends the
 * page's touch so YouTube does not keep a pressed gesture.
 */
internal class PlayerZoomController(
    context: Context,
    private val target: View,
    private val onZoomChanged: (Float) -> Unit = ::showPlayerZoomHud,
) {
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var transform = PlayerZoomTransform()
    private var tookOver = false
    private var pinching = false
    private var pinchCandidate = false
    private var panCandidate = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var pinchStartSpan = 0f
    private var pinchStartFocusX = 0f
    private var pinchStartFocusY = 0f
    private var lastSpan = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f

    /** What the host that holds the fullscreen video does with this event. */
    fun onTouch(
        view: View,
        event: MotionEvent,
    ): PlayerTouchOutcome =
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDown(event)
            MotionEvent.ACTION_POINTER_DOWN -> onPointerDown(event)
            MotionEvent.ACTION_MOVE -> onMove(view, event)
            MotionEvent.ACTION_POINTER_UP -> onPointerUp(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onEnd()
            else -> outcomeForCurrent()
        }

    /** Back to the original video size, for leaving fullscreen or a frame size change. */
    fun reset() {
        resetGesture()
        applyTransform(PlayerZoomTransform())
        playerZoomHud.value = null
    }

    private fun onDown(event: MotionEvent): PlayerTouchOutcome {
        resetGesture()
        downX = event.x
        downY = event.y
        lastX = downX
        lastY = downY
        panCandidate = transform.scale > PLAYER_ZOOM_MIN
        return PlayerTouchOutcome.PASS
    }

    private fun onPointerDown(event: MotionEvent): PlayerTouchOutcome {
        val geometry = twoPointerGeometry(event) ?: return outcomeForCurrent()
        pinchCandidate = true
        pinchStartSpan = geometry.span
        pinchStartFocusX = geometry.focusX
        pinchStartFocusY = geometry.focusY
        lastSpan = geometry.span
        lastFocusX = geometry.focusX
        lastFocusY = geometry.focusY
        if (!tookOver) return PlayerTouchOutcome.PASS
        // A second finger while already panning turns the same touch into a pinch.
        pinching = true
        return PlayerTouchOutcome.CONSUME
    }

    private fun onMove(
        view: View,
        event: MotionEvent,
    ): PlayerTouchOutcome {
        val width = view.width.toFloat()
        val height = view.height.toFloat()
        if (width <= 0f || height <= 0f) return outcomeForCurrent()
        return if (event.pointerCount >= 2) {
            onTwoPointerMove(event, width, height)
        } else {
            onSinglePointerMove(event, width, height)
        }
    }

    private fun onTwoPointerMove(
        event: MotionEvent,
        width: Float,
        height: Float,
    ): PlayerTouchOutcome {
        val geometry = twoPointerGeometry(event) ?: return outcomeForCurrent()
        if (!pinching) return startPinchIfMoved(geometry)
        val factor = if (lastSpan > 0f && geometry.span > 0f) geometry.span / lastSpan else 1f
        val next =
            zoomedTransform(
                current = transform,
                scaleFactor = factor,
                previousFocusX = lastFocusX,
                previousFocusY = lastFocusY,
                focusX = geometry.focusX,
                focusY = geometry.focusY,
                widthPx = width,
                heightPx = height,
            )
        applyTransform(next)
        lastSpan = geometry.span
        lastFocusX = geometry.focusX
        lastFocusY = geometry.focusY
        onZoomChanged(next.scale)
        return PlayerTouchOutcome.CONSUME
    }

    private fun startPinchIfMoved(geometry: TwoPointerGeometry): PlayerTouchOutcome {
        if (!pinchCandidate) {
            pinchCandidate = true
            pinchStartSpan = geometry.span
            pinchStartFocusX = geometry.focusX
            pinchStartFocusY = geometry.focusY
            lastSpan = geometry.span
            lastFocusX = geometry.focusX
            lastFocusY = geometry.focusY
            return outcomeForCurrent()
        }
        val moved =
            abs(geometry.span - pinchStartSpan) > touchSlopPx ||
                hypot(geometry.focusX - pinchStartFocusX, geometry.focusY - pinchStartFocusY) > touchSlopPx
        if (!moved) return outcomeForCurrent()
        pinching = true
        lastSpan = geometry.span
        lastFocusX = geometry.focusX
        lastFocusY = geometry.focusY
        onZoomChanged(transform.scale)
        if (tookOver) return PlayerTouchOutcome.CONSUME
        tookOver = true
        return PlayerTouchOutcome.TAKE_OVER
    }

    private fun onSinglePointerMove(
        event: MotionEvent,
        width: Float,
        height: Float,
    ): PlayerTouchOutcome {
        val x = event.getX(0)
        val y = event.getY(0)
        if (tookOver) {
            if (transform.scale > PLAYER_ZOOM_MIN) {
                applyTransform(pannedTransform(transform, x - lastX, y - lastY, width, height))
            }
            lastX = x
            lastY = y
            return PlayerTouchOutcome.CONSUME
        }
        if (!panCandidate) return PlayerTouchOutcome.PASS
        if (hypot(x - downX, y - downY) <= touchSlopPx) return PlayerTouchOutcome.PASS
        tookOver = true
        pinching = false
        lastX = x
        lastY = y
        return PlayerTouchOutcome.TAKE_OVER
    }

    private fun onPointerUp(event: MotionEvent): PlayerTouchOutcome {
        if (!tookOver) {
            if (event.pointerCount <= 2) pinchCandidate = false
            return PlayerTouchOutcome.PASS
        }
        if (event.pointerCount <= 2) {
            val remainingIndex = if (event.actionIndex == 0) 1 else 0
            pinching = false
            lastX = event.getX(remainingIndex)
            lastY = event.getY(remainingIndex)
        } else {
            twoPointerGeometryExcluding(event, event.actionIndex)?.let { geometry ->
                pinching = true
                lastSpan = geometry.span
                lastFocusX = geometry.focusX
                lastFocusY = geometry.focusY
            }
        }
        return PlayerTouchOutcome.CONSUME
    }

    private fun onEnd(): PlayerTouchOutcome {
        val consumed = tookOver
        resetGesture()
        return if (consumed) PlayerTouchOutcome.CONSUME else PlayerTouchOutcome.PASS
    }

    private fun outcomeForCurrent(): PlayerTouchOutcome = if (tookOver) PlayerTouchOutcome.CONSUME else PlayerTouchOutcome.PASS

    private fun resetGesture() {
        tookOver = false
        pinching = false
        pinchCandidate = false
        panCandidate = false
    }

    private fun applyTransform(next: PlayerZoomTransform) {
        transform = next
        if (target.width > 0) target.pivotX = target.width / 2f
        if (target.height > 0) target.pivotY = target.height / 2f
        target.scaleX = next.scale
        target.scaleY = next.scale
        target.translationX = next.translationX
        target.translationY = next.translationY
    }
}

/** The zoom-level pill's value; a new value restarts its time on screen. */
internal data class PlayerZoomHudLevel(
    val scale: Float,
    val sequence: Long,
)

internal val playerZoomHud = MutableStateFlow<PlayerZoomHudLevel?>(null)

private var playerZoomHudSequence = 0L

/** Shows the current zoom level in the pill for a moment. Touches call this on the main thread. */
internal fun showPlayerZoomHud(scale: Float) {
    playerZoomHudSequence += 1
    playerZoomHud.value = PlayerZoomHudLevel(clampPlayerZoom(scale), playerZoomHudSequence)
    playerGestureHud.value = null
}

/**
 * The "Original" / "2.0x" pill while a fullscreen pinch changes the video zoom. It uses the same
 * dark, centred pill as the brightness/volume HUD so it stays clear of the subtitle box and hides
 * a second after the last change.
 */
@Composable
internal fun PlayerZoomHud(modifier: Modifier = Modifier) {
    val hud by playerZoomHud.collectAsStateWithLifecycle()
    LaunchedEffect(hud) {
        val shown = hud ?: return@LaunchedEffect
        delay(PLAYER_ZOOM_HUD_VISIBLE_MS)
        if (playerZoomHud.value == shown) playerZoomHud.value = null
    }
    val current = hud ?: return
    Surface(
        modifier = modifier.testTag("player_zoom_hud"),
        shape = RoundedCornerShape(20.dp),
        color = subtitleBoxBackgroundColor(DEFAULT_SUBTITLE_BOX_BACKGROUND_KEY),
        contentColor = subtitleColor(DEFAULT_ORIGINAL_COLOR_KEY),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Text(
            text =
                if (current.scale <= PLAYER_ZOOM_MIN) {
                    stringResource(R.string.player_zoom_original)
                } else {
                    stringResource(R.string.player_zoom_level, current.scale)
                },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
