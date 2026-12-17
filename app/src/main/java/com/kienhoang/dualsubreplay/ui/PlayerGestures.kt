package com.kienhoang.dualsubreplay.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.media.AudioManager
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.Window
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kienhoang.dualsubreplay.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Brightness and volume swipes on the video (owner request 2026-12-11): up or down on the left
 * half changes the app window's brightness, on the right half the phone's media volume; the app's
 * own pill shows either level (owner request 2026-12-11: volume gets its own icon too, never
 * Android's volume panel). Every other touch still goes to YouTube's page.
 */
internal const val PLAYER_SWIPES_PREFERENCE = "player_swipes"

/** The lowest brightness a swipe can set: dark enough for bed, never black (the way back stays visible). */
internal const val PLAYER_BRIGHTNESS_MIN = 0.05f

/** Up or down must beat left or right by this much for a touch to become a swipe. */
private const val SWIPE_VERTICAL_FACTOR = 1.3f

/** How far the page's viewport aspect may drift from the view's before its frame is stale. */
private const val PLAYER_FRAME_ASPECT_TOLERANCE = 0.05f

/** A change smaller than this is rounding noise, not a level the screen can show. */
private const val BRIGHTNESS_STEP = 0.002f

/** How long the swipe's pill stays after the last change. */
private const val PLAYER_HUD_VISIBLE_MS = 1_000L

/** `Settings.System.SCREEN_BRIGHTNESS`'s usual range, for displays that cannot report theirs. */
private const val SCREEN_BRIGHTNESS_RANGE = 255f
private const val SCREEN_BRIGHTNESS_FALLBACK = 128

internal enum class PlayerGestureSide { BRIGHTNESS, VOLUME }

/** What the host view must do with a touch a [PlayerGestureController] was offered. */
internal enum class PlayerTouchOutcome {
    /** Not a swipe: the page takes the event as it always did. */
    PASS,

    /** The swipe owns this event: the host answers true and gives the page nothing. */
    CONSUME,

    /** The swipe just took the touch over: end the page's touch, then answer true. */
    TAKE_OVER,
}

/** What a page's last poll saw of itself: its address and, when it shows one, its player's frame. */
internal data class PlayerSwipePage(
    val url: String,
    val frame: PagePlayerFrame?,
)

/** The left half of the video changes brightness, the right half the phone's media volume. */
internal fun playerGestureSide(
    x: Float,
    widthPx: Float,
): PlayerGestureSide = if (widthPx > 0f && x >= widthPx / 2f) PlayerGestureSide.VOLUME else PlayerGestureSide.BRIGHTNESS

/**
 * [start] moved by a finger that went [upwardPx] up over a video [rangePx] tall: up raises, down
 * lowers, and the ends stop it. A sideways or still finger changes nothing.
 */
internal fun draggedLevel(
    start: Float,
    upwardPx: Float,
    rangePx: Float,
): Float {
    val from = (start.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0f, 1f)
    if (!rangePx.isFinite() || rangePx <= 0f) return from
    return (from + upwardPx / rangePx).coerceIn(0f, 1f)
}

/** The phone's media volume step a 0..1 level means. */
internal fun mediaVolumeForLevel(
    level: Float,
    maxVolume: Int,
): Int = if (maxVolume <= 0) 0 else (level.coerceIn(0f, 1f) * maxVolume).roundToInt().coerceIn(0, maxVolume)

/** Whether a swipe on the page's video may act: a watch page (not Shorts) with its player in view. */
internal fun playerSwipesActOnPage(
    url: String?,
    frame: PagePlayerFrame?,
): Boolean = frame != null && playerSwipesActOnUrl(url)

/**
 * The video's bottom edge in a [widthPx] by [heightPx] view, or null while the page's last frame
 * was taken in another shape (a turn, split screen) or is not a sane one.
 */
internal fun playerFrameBottomPx(
    frame: PagePlayerFrame?,
    widthPx: Int,
    heightPx: Int,
): Float? {
    if (frame == null || widthPx <= 0 || heightPx <= 0) return null
    val bottom = frame.bottomFraction.takeIf { it.isFinite() && it > 0f && it <= 1f } ?: return null
    val aspect = widthPx.toFloat() / heightPx
    if (!frame.viewportAspect.isFinite() || abs(frame.viewportAspect / aspect - 1f) > PLAYER_FRAME_ASPECT_TOLERANCE) return null
    return bottom * heightPx
}

/**
 * Whether a swipe on the fullscreen video may act. Fullscreen is a window that holds only the
 * page's video, so the page's address decides and no frame is needed.
 */
internal fun playerSwipesActOnUrl(url: String?): Boolean = url != null && isPlayableVideoPage(url) && !isShortsPageUrl(url)

/**
 * Decides whether a touch the page is already receiving is a player swipe. Nothing happens until
 * the finger moved up or down by the touch slop and more than sideways, so taps, long presses,
 * double taps, scrubbing and page scrolling stay with the page.
 */
internal class PlayerGestureRecognizer(
    private val touchSlopPx: Float,
    private val verticalFactor: Float = SWIPE_VERTICAL_FACTOR,
) {
    private var downX = 0f
    private var downY = 0f
    private var anchorY = 0f

    /** True once the finger is a player swipe, until [reset]. */
    var active = false
        private set

    /** Which half the touch started in. */
    var side = PlayerGestureSide.BRIGHTNESS
        private set

    /** Watches a touch that started at ([x], [y]) in a [widthPx] wide video. */
    fun down(
        x: Float,
        y: Float,
        widthPx: Float,
    ) {
        downX = x
        downY = y
        anchorY = y
        active = false
        side = playerGestureSide(x, widthPx)
    }

    /** True while the finger is a vertical swipe; false for a tap, a sideways drag or a short move. */
    fun isSwipe(
        x: Float,
        y: Float,
    ): Boolean {
        if (active) return true
        val dy = y - downY
        val dx = x - downX
        if (abs(dy) < touchSlopPx || abs(dy) < abs(dx) * verticalFactor) return false
        active = true
        anchorY = y
        return true
    }

    /** How far the finger moved up since the swipe was recognised; negative when it moved down. */
    fun upwardPx(y: Float): Float = anchorY - y

    fun reset() {
        active = false
    }
}

/** The activity a view lives in, so a swipe can set that window's brightness. */
internal tailrec fun Context.playerActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.playerActivity()
        else -> null
    }

/**
 * The brightness the swipes set, on every window that shows the app's video: the app's own window
 * and, while it is open, fullscreen's dialog window. Null while the phone's own brightness
 * applies, which happens again after the app is left (owner pick 2026-12-11: no permission).
 */
internal class PlayerWindowBrightness {
    private val windows = LinkedHashSet<Window>()

    /** The level the last swipe set, or null while the phone's own brightness applies. */
    var level: Float? = null
        private set

    fun register(window: Window?) {
        if (window == null || !windows.add(window)) return
        level?.let { setWindowBrightness(window, it) }
    }

    fun unregister(window: Window?) {
        if (window != null) windows.remove(window)
    }

    /** The level to move from: the last swipe's, else what the display shows now. */
    fun currentLevel(view: View): Float = level ?: displayBrightnessLevel(view)

    /** Sets [level] on every registered window; returns the level actually set. */
    fun apply(level: Float): Float {
        val next = level.coerceIn(PLAYER_BRIGHTNESS_MIN, 1f)
        val previous = this.level
        if (previous != null && abs(next - previous) < BRIGHTNESS_STEP) return previous
        this.level = next
        windows.forEach { setWindowBrightness(it, next) }
        return next
    }
}

/** What the phone's brightness is, as a 0..1 level, so the first swipe starts where the screen is. */
internal fun displayBrightnessLevel(view: View): Float {
    // The legacy setting is 0..255 on Android phones; a wider device range is clamped, so the
    // first swipe then starts at the top instead of jumping somewhere else.
    val stored =
        runCatching {
            Settings.System.getInt(view.context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(SCREEN_BRIGHTNESS_FALLBACK)
    return (stored / SCREEN_BRIGHTNESS_RANGE).coerceIn(PLAYER_BRIGHTNESS_MIN, 1f)
}

private fun setWindowBrightness(
    window: Window,
    level: Float,
) {
    val attributes = window.attributes
    if (attributes.screenBrightness == level) return
    attributes.screenBrightness = level
    window.attributes = attributes
}

/**
 * Sets the phone's media volume to [level] and answers the level of the step it set, or null when
 * the phone does not let the app set one. The app's own pill shows it instead of Android's panel
 * (owner request 2026-12-11: volume gets its own icon, like brightness).
 */
internal fun applyMediaVolume(
    audio: AudioManager?,
    level: Float,
): Float? {
    audio ?: return null
    val max = runCatching { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
    if (max <= 0) return null
    val target = mediaVolumeForLevel(level, max)
    // Do Not Disturb and fixed-volume devices can refuse the change; the video keeps its sound.
    runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
    return target.toFloat() / max
}

/**
 * Turns a clear up/down swipe that starts on the video into brightness (left half) or media
 * volume (right half). It is offered every touch by the view that holds the video before the
 * page's own handling and answers true only for a swipe's moves and its matching end, so
 * everything else reaches YouTube untouched.
 */
internal class PlayerGestureController(
    context: Context,
    private val brightness: PlayerWindowBrightness,
    /** The video's bottom edge in the view's pixels now, or null when this view shows no video. */
    private val videoBottomPx: (View) -> Float? = { it.height.toFloat() },
    /** Called with each new level, to show it. */
    private val onLevel: (PlayerGestureSide, Float) -> Unit = ::showPlayerGestureHud,
) {
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val recognizer = PlayerGestureRecognizer(touchSlopPx)
    private var startLevel = 0.5f
    private var rangePx = 1f
    private var tookOver = false

    // Between a DOWN on the video and its end: a second finger or a DOWN outside the video turns it off.
    private var watching = false

    /** What the host that holds the video does with this event (`PlayerTouchOutcome`). */
    fun onTouch(
        view: View,
        event: MotionEvent,
    ): PlayerTouchOutcome =
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(view, event)
            MotionEvent.ACTION_MOVE -> move(view, event)
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_POINTER_UP,
            -> end()
            else -> PlayerTouchOutcome.PASS
        }

    private fun down(
        view: View,
        event: MotionEvent,
    ): PlayerTouchOutcome {
        recognizer.reset()
        tookOver = false
        watching = false
        val bottom = videoBottomPx(view)?.takeIf { it.isFinite() && it > 0f } ?: return PlayerTouchOutcome.PASS
        if (event.y < 0f || event.y > bottom) return PlayerTouchOutcome.PASS
        rangePx = bottom
        recognizer.down(event.x, event.y, view.width.toFloat())
        watching = true
        return PlayerTouchOutcome.PASS
    }

    private fun move(
        view: View,
        event: MotionEvent,
    ): PlayerTouchOutcome {
        if (!watching || !recognizer.isSwipe(event.x, event.y)) return PlayerTouchOutcome.PASS
        var outcome = PlayerTouchOutcome.CONSUME
        if (!tookOver) {
            tookOver = true
            // The page had this touch from its start: it must end there, or its pressed state and
            // its press-and-hold stay on (the host knows which view the page's touch belongs to).
            outcome = PlayerTouchOutcome.TAKE_OVER
            startLevel = levelNow(view, recognizer.side)
        }
        val level = draggedLevel(startLevel, recognizer.upwardPx(event.y), rangePx)
        when (recognizer.side) {
            PlayerGestureSide.BRIGHTNESS -> onLevel(PlayerGestureSide.BRIGHTNESS, brightness.apply(level))
            PlayerGestureSide.VOLUME -> applyMediaVolume(audio, level)?.let { onLevel(PlayerGestureSide.VOLUME, it) }
        }
        return outcome
    }

    /** Drops an in-progress swipe without acting on it, because another gesture took the touch over. */
    fun cancel() {
        tookOver = false
        watching = false
        recognizer.reset()
    }

    private fun end(): PlayerTouchOutcome {
        val consumed = tookOver
        cancel()
        return if (consumed) PlayerTouchOutcome.CONSUME else PlayerTouchOutcome.PASS
    }

    private fun levelNow(
        view: View,
        side: PlayerGestureSide,
    ): Float =
        when (side) {
            PlayerGestureSide.BRIGHTNESS -> brightness.currentLevel(view)
            PlayerGestureSide.VOLUME -> {
                val max = audio?.let { runCatching { it.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0) } ?: 0
                val current = audio?.let { runCatching { it.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0) } ?: 0
                if (max <= 0) 0.5f else (current.toFloat() / max).coerceIn(0f, 1f)
            }
        }
}

/**
 * Ends the page's own touch: the event a parent sends when a child loses the rest of a gesture.
 * The view that gave the page the DOWN must be the one told, so the page gets its touchcancel.
 */
internal fun cancelViewTouch(
    view: View,
    event: MotionEvent,
) {
    val cancel = MotionEvent.obtain(event)
    cancel.action = MotionEvent.ACTION_CANCEL
    runCatching { view.dispatchTouchEvent(cancel) }
    cancel.recycle()
}

/** The pill's level and the half whose swipe set it; a new value restarts its time on screen. */
internal data class PlayerGestureHudLevel(
    val side: PlayerGestureSide,
    val level: Float,
    val sequence: Long,
)

internal val playerGestureHud = MutableStateFlow<PlayerGestureHudLevel?>(null)

private var playerGestureHudSequence = 0L

/** Shows [level] in the swipe's pill for a moment. Touches call this on the main thread. */
internal fun showPlayerGestureHud(
    side: PlayerGestureSide,
    level: Float,
) {
    playerGestureHudSequence += 1
    playerGestureHud.value = PlayerGestureHudLevel(side, level.coerceIn(0f, 1f), playerGestureHudSequence)
    playerZoomHud.value = null
}

/**
 * The brightness (left half) or volume (right half) a swipe set, over the video while it changes
 * (owner request 2026-12-11). It stays dark on every theme, like the subtitle box, and hides a
 * second after the last change.
 */
@Composable
internal fun PlayerGestureHud(modifier: Modifier = Modifier) {
    val hud by playerGestureHud.collectAsStateWithLifecycle()
    LaunchedEffect(hud) {
        val shown = hud ?: return@LaunchedEffect
        delay(PLAYER_HUD_VISIBLE_MS)
        if (playerGestureHud.value == shown) playerGestureHud.value = null
    }
    val current = hud ?: return
    Surface(
        modifier = modifier.testTag("player_gesture_hud"),
        shape = RoundedCornerShape(20.dp),
        color = subtitleBoxBackgroundColor(DEFAULT_SUBTITLE_BOX_BACKGROUND_KEY),
        contentColor = subtitleColor(DEFAULT_ORIGINAL_COLOR_KEY),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector =
                    when (current.side) {
                        PlayerGestureSide.BRIGHTNESS -> Icons.Default.BrightnessMedium
                        PlayerGestureSide.VOLUME -> Icons.AutoMirrored.Filled.VolumeUp
                    },
                contentDescription =
                    stringResource(
                        when (current.side) {
                            PlayerGestureSide.BRIGHTNESS -> R.string.player_brightness
                            PlayerGestureSide.VOLUME -> R.string.player_volume
                        },
                    ),
                modifier = Modifier.size(18.dp),
            )
            LinearProgressIndicator(
                progress = { current.level },
                modifier = Modifier.width(96.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = subtitleColor(DEFAULT_ORIGINAL_COLOR_KEY).copy(alpha = 0.24f),
                drawStopIndicator = {},
            )
            Text(
                text =
                    stringResource(
                        when (current.side) {
                            PlayerGestureSide.BRIGHTNESS -> R.string.player_brightness_percent
                            PlayerGestureSide.VOLUME -> R.string.player_volume_percent
                        },
                        (current.level * 100f).roundToInt(),
                    ),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** Settings → Playback: swipes on the video change brightness and volume, on unless turned off. */
internal fun readPlayerSwipes(preferences: SharedPreferences): Boolean = preferences.getBoolean(PLAYER_SWIPES_PREFERENCE, true)

/** The switch's value, following changes from the settings page or the assistant. */
@Composable
internal fun rememberPlayerSwipesEnabled(): Boolean {
    val context = LocalContext.current
    val preferences = remember(context) { studyPreferences(context) }
    var enabled by remember(preferences) { mutableStateOf(readPlayerSwipes(preferences)) }
    DisposableEffect(preferences) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key == PLAYER_SWIPES_PREFERENCE) enabled = readPlayerSwipes(preferences)
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        enabled = readPlayerSwipes(preferences)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}
