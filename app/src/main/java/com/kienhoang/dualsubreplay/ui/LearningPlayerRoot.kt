package com.kienhoang.dualsubreplay.ui

import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kienhoang.dualsubreplay.R
import com.kienhoang.dualsubreplay.assistant.AiAssistantViewModel
import com.kienhoang.dualsubreplay.data.AnalyzedToken
import com.kienhoang.dualsubreplay.data.LanguageAwareTokenizer
import com.kienhoang.dualsubreplay.data.SubtitleSegment
import com.kienhoang.dualsubreplay.data.WordTap
import com.kienhoang.dualsubreplay.playback.WebVideoBridge
import com.kienhoang.dualsubreplay.ui.theme.DualSubTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal const val PLAYER_EXPERIENCE_MODE_PREFERENCE = "player_experience_mode"
internal const val AUTO_OVERLAY_FULLSCREEN_PREFERENCE = "auto_overlay_fullscreen"
internal const val AUTO_OVERLAY_LANDSCAPE_PREFERENCE = "auto_overlay_landscape"
internal const val AUTO_OVERLAY_SHORTS_PREFERENCE = "auto_overlay_shorts"
internal const val AUTO_AVOID_PLAYER_CONTROLS_PREFERENCE = "auto_avoid_player_controls"
internal const val REMEMBER_OVERLAY_POSITION_PREFERENCE = "remember_overlay_position"
internal const val OVERLAY_VERTICAL_POSITION_PREFERENCE = "overlay_vertical_position"

// A new key since the fullscreen box got narrower (2026-10-26): sideways positions saved for
// the wide box would now park it far off to one side, so everyone starts centered once.
internal const val OVERLAY_HORIZONTAL_POSITION_PREFERENCE = "overlay_side_position"

internal const val MOVABLE_OVERLAY_PREFERENCE = "movable_subtitle_box"

/** Where the overlay and the CC button were dragged; forgotten when "Remember dragged position" turns off. */
internal val REMEMBERED_POSITION_PREFERENCES =
    listOf(
        OVERLAY_VERTICAL_POSITION_PREFERENCE,
        OVERLAY_HORIZONTAL_POSITION_PREFERENCE,
        COLLAPSED_CC_HORIZONTAL_POSITION_PREFERENCE,
        COLLAPSED_CC_VERTICAL_POSITION_PREFERENCE,
    )
internal const val DEFAULT_OVERLAY_VERTICAL_POSITION = 0.86f
internal const val FULLSCREEN_LANDSCAPE_DEFAULT_OVERLAY_VERTICAL_POSITION = 0.08f
internal const val DEFAULT_OVERLAY_HORIZONTAL_POSITION = 0.5f
internal const val FULLSCREEN_OVERLAY_ESTIMATED_HEIGHT_DP = 88

/** Like YouTube's captions, the fullscreen box is only as wide as its text, up to this much of the screen. */
internal const val FULLSCREEN_OVERLAY_MAX_WIDTH_FRACTION = 0.80f

/** The box on the video outside fullscreen also fits its text, up to the width it always had. */
internal const val OVERLAY_MAX_WIDTH_FRACTION = 0.90f
internal const val OVERLAY_MAX_WIDTH_DP = 720
private const val OVERLAY_ACTION_BUTTON_DP = 48
private const val OVERLAY_EDGE_BUTTON_DP = 52

/** Widest the fullscreen box's lines may be, leaving room for its padding and any shown buttons. */
internal fun fullscreenOverlayTextMaxWidthDp(
    screenWidthDp: Int,
    actionsVisible: Boolean,
    widthFraction: Float = FULLSCREEN_OVERLAY_MAX_WIDTH_FRACTION,
): Int {
    val box = (screenWidthDp * widthFraction).roundToInt().coerceAtMost(OVERLAY_MAX_WIDTH_DP)
    val actions = if (actionsVisible) 2 * OVERLAY_ACTION_BUTTON_DP - 12 else 0
    return (box - 28 - actions).coerceAtLeast(80)
}

/** A YouTube Shorts page (youtube.com/shorts/ID), where the tall video fills the screen. */
internal fun isShortsPageUrl(url: String?): Boolean {
    val uri = url?.let { runCatching { java.net.URI(it) }.getOrNull() } ?: return false
    val host = uri.host?.lowercase() ?: return false
    if (host != "youtube.com" && !host.endsWith(".youtube.com")) return false
    return uri.path.orEmpty().startsWith("/shorts/")
}

/** Settings → Use overlay on Shorts: the panel steps aside while a Short plays, like in fullscreen. */
internal fun shouldUseAutomaticShortsOverlay(
    mode: PlayerExperienceMode,
    autoShorts: Boolean,
    url: String?,
): Boolean = mode == PlayerExperienceMode.TRANSCRIPT_PANEL && autoShorts && isShortsPageUrl(url)

internal const val PLAYER_CONTROLS_AVOIDANCE_LIFT_DP = 88

enum class PlayerExperienceMode(
    val storageValue: String,
) {
    TRANSCRIPT_PANEL("transcript_panel"),
    SCROLL_FRIENDLY_OVERLAY("scroll_friendly_overlay"),
}

internal fun storedPlayerExperienceMode(raw: String?): PlayerExperienceMode =
    PlayerExperienceMode.entries.firstOrNull { it.storageValue == raw }
        ?: PlayerExperienceMode.TRANSCRIPT_PANEL

internal fun normalizeOverlayVerticalPosition(value: Float): Float =
    if (value.isFinite()) value.coerceIn(0f, 1f) else DEFAULT_OVERLAY_VERTICAL_POSITION

/**
 * The regular overlay keeps its lower default, while fullscreen landscape starts
 * near the top unless the user has moved it away from that default.
 */
internal fun fullscreenOverlayVerticalPosition(
    position: Float,
    orientation: Int,
): Float {
    val normalized = normalizeOverlayVerticalPosition(position)
    return if (
        orientation == Configuration.ORIENTATION_LANDSCAPE &&
        normalized == DEFAULT_OVERLAY_VERTICAL_POSITION
    ) {
        FULLSCREEN_LANDSCAPE_DEFAULT_OVERLAY_VERTICAL_POSITION
    } else {
        normalized
    }
}

/** Bottom margin the landscape overlay keeps when it is parked at the lower end. */
private const val LANDSCAPE_OVERLAY_EDGE_MARGIN_DP = 24

/**
 * The box's own height once it has been measured; the old per-font estimate is only a
 * first-frame fallback. Position 1 parks the box's bottom edge on the screen's bottom edge
 * (owner request 2026-12-09), so the travel must use the real height.
 */
private fun overlayHeightOrEstimateDp(
    overlayHeightDp: Int,
    estimateDp: Int,
): Int = overlayHeightDp.takeIf { it > 0 } ?: estimateDp

/** How far the landscape overlay can travel from the top edge to its lowest position. */
internal fun landscapeOverlayDragTravelDp(
    screenHeightDp: Int,
    fontScale: Float = 1f,
    overlayHeightDp: Int = 0,
): Int =
    (
        screenHeightDp -
            overlayHeightOrEstimateDp(overlayHeightDp, fullscreenOverlayEstimatedHeightDp(fontScale)) -
            LANDSCAPE_OVERLAY_EDGE_MARGIN_DP
    ).coerceAtLeast(60)

/** 0 = the screen's top edge, 1 = the box's bottom on the lowest landscape position. */
internal fun landscapeOverlayTopPaddingDp(
    position: Float,
    screenHeightDp: Int,
    fontScale: Float = 1f,
    overlayHeightDp: Int = 0,
): Int =
    (landscapeOverlayDragTravelDp(screenHeightDp, fontScale, overlayHeightDp) * normalizeOverlayVerticalPosition(position))
        .roundToInt()

/** The drag distance that moves the portrait box from its top to its lowest position. */
internal fun portraitOverlayDragTravelDp(
    screenWidthDp: Int,
    screenHeightDp: Int,
    lockToVideo: Boolean,
    overlayHeightDp: Int = 0,
): Int =
    (
        portraitLearningOverlayTopPaddingDp(screenWidthDp, 1f, screenHeightDp, lockToVideo, overlayHeightDp) -
            portraitLearningOverlayTopPaddingDp(screenWidthDp, 0f, screenHeightDp, lockToVideo, overlayHeightDp)
    ).coerceAtLeast(1)

internal fun overlayPositionAfterDrag(
    currentPosition: Float,
    deltaPx: Float,
    dragTravelPx: Float,
): Float {
    if (!deltaPx.isFinite() || !dragTravelPx.isFinite() || dragTravelPx <= 0f) {
        return normalizeOverlayVerticalPosition(currentPosition)
    }
    return normalizeOverlayVerticalPosition(currentPosition + deltaPx / dragTravelPx)
}

/** 0 = far left, 0.5 = centered, 1 = far right. */
internal fun normalizeOverlayHorizontalPosition(value: Float): Float =
    if (value.isFinite()) value.coerceIn(0f, 1f) else DEFAULT_OVERLAY_HORIZONTAL_POSITION

/** -1 = far left … 0 = centered … 1 = far right. */
internal fun overlayHorizontalShiftFraction(position: Float): Float = normalizeOverlayHorizontalPosition(position) * 2f - 1f

/** Pixel shift that keeps the whole box on screen while honoring the chosen side. */
internal fun overlayHorizontalShiftPx(
    shiftFraction: Float,
    parentWidthPx: Int,
    selfWidthPx: Int,
): Int {
    if (parentWidthPx <= 0 || selfWidthPx <= 0 || selfWidthPx >= parentWidthPx) return 0
    val freeSpace = (parentWidthPx - selfWidthPx) / 2f
    val fraction = if (shiftFraction.isFinite()) shiftFraction.coerceIn(-1f, 1f) else 0f
    return (fraction * freeSpace).roundToInt()
}

/** The controls lift fades out over the last tenth of the range, so a box parked at the bottom reaches the edge. */
private const val CONTROLS_LIFT_FADE_FRACTION = 0.1f

/**
 * "Automatically avoid video controls" lifts the box while YouTube's controls show. Near the bottom
 * the lift fades out (owner report 2026-12-09): a box dragged to position 1 must reach the bottom
 * edge instead of stopping a lift's height above it.
 */
internal fun controlsLiftForPosition(
    liftDp: Int,
    position: Float,
): Int {
    if (liftDp <= 0) return 0
    val normalized = normalizeOverlayVerticalPosition(position)
    val fade = ((1f - normalized) / CONTROLS_LIFT_FADE_FRACTION).coerceIn(0f, 1f)
    return (liftDp * fade).roundToInt()
}

/**
 * Fullscreen lets the box travel across the entire screen height (issue #26). Top alignment
 * parks position 0 exactly at the top edge instead of leaving the estimated-height gap.
 */
internal fun fullscreenOverlayTopPaddingDp(
    position: Float,
    screenHeightDp: Int,
    controlsLiftDp: Int = 0,
    fontScale: Float = 1f,
    overlayHeightDp: Int = 0,
): Int {
    val usable = fullscreenOverlayDragTravelDp(screenHeightDp, fontScale, overlayHeightDp)
    val normalized = normalizeOverlayVerticalPosition(position)
    val lift = controlsLiftForPosition(controlsLiftDp, normalized)
    return (usable * normalized - lift)
        .roundToInt()
        .coerceIn(0, usable)
}

/** Larger text makes a taller box, so the top of the drag range drops with it (issue #88). */
internal fun fullscreenOverlayEstimatedHeightDp(fontScale: Float): Int =
    (FULLSCREEN_OVERLAY_ESTIMATED_HEIGHT_DP * normalizeFontScale(fontScale).coerceAtLeast(1f)).roundToInt()

internal fun fullscreenOverlayDragTravelDp(
    screenHeightDp: Int,
    fontScale: Float = 1f,
    overlayHeightDp: Int = 0,
): Int =
    (
        screenHeightDp.coerceAtLeast(240) -
            overlayHeightOrEstimateDp(overlayHeightDp, fullscreenOverlayEstimatedHeightDp(fontScale))
    ).coerceAtLeast(60)

internal fun playerControlsAvoidanceLiftDp(
    enabled: Boolean,
    controlsVisible: Boolean,
): Int = if (enabled && controlsVisible) PLAYER_CONTROLS_AVOIDANCE_LIFT_DP else 0

/** The edge ⏮ / ⏭ only show with a line and after a touch or while the player's controls do. */
internal fun overlayLineButtonsVisible(
    hasLineButtons: Boolean,
    playerControlsVisible: Boolean,
): Boolean = hasLineButtons && playerControlsVisible

internal fun shouldUseAutomaticLandscapeOverlay(
    mode: PlayerExperienceMode,
    autoLandscape: Boolean,
    orientation: Int,
): Boolean =
    mode == PlayerExperienceMode.TRANSCRIPT_PANEL &&
        autoLandscape &&
        orientation == Configuration.ORIENTATION_LANDSCAPE

internal fun portraitLearningOverlayTopPaddingDp(
    screenWidthDp: Int,
    position: Float = DEFAULT_OVERLAY_VERTICAL_POSITION,
    screenHeightDp: Int = 0,
    lockToVideo: Boolean = false,
    overlayHeightDp: Int = 0,
): Int {
    val width = screenWidthDp.coerceAtLeast(0).toFloat()
    val estimatedVideoBottom = 56f + width * 9f / 16f
    // Unlocked, the box may reach the screen's top edge (owner request 2026-12-09);
    // locked to the video it keeps its old minimum.
    val minimumTop = if (lockToVideo) 84f else 0f
    val normalized = normalizeOverlayVerticalPosition(position)
    return if (lockToVideo || screenHeightDp <= 0) {
        // Locked, the box stays over the video; the old 80 dp room keeps its range, and a taller
        // measured box takes its own room instead so it cannot spill over the video's bottom.
        val maximumTop = (estimatedVideoBottom - maxOf(80f, overlayHeightDp.toFloat())).coerceAtLeast(minimumTop)
        (minimumTop + (maximumTop - minimumTop) * normalized)
            .roundToInt()
            .coerceIn(minimumTop.toInt(), 320)
    } else {
        // Free movement anywhere across the screen in portrait; position 1 puts the box's
        // bottom edge on the screen's bottom edge (owner request 2026-12-09).
        val bottomRoom = overlayHeightOrEstimateDp(overlayHeightDp, 120).toFloat()
        val maximumTop = (screenHeightDp - bottomRoom).coerceAtLeast(minimumTop)
        (minimumTop + (maximumTop - minimumTop) * normalized)
            .roundToInt()
            .coerceIn(minimumTop.toInt(), (screenHeightDp - 60).coerceAtLeast(minimumTop.toInt()))
    }
}

/** Keeps one persistent YouTube WebView while changing only the learning presentation layer. */
@Composable
fun LearningPlayerRoot(viewModel: AppViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val youtubeControlsVisible by youtubePlayerControlsVisible.collectAsStateWithLifecycle()
    val pageTouchAt by youtubePageTouchAt.collectAsStateWithLifecycle()
    // The edge line buttons appear after a touch on the page and stay long enough to be tapped.
    var lineButtonsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(pageTouchAt) {
        if (pageTouchAt <= 0L) return@LaunchedEffect
        lineButtonsVisible = true
        delay(3_000)
        lineButtonsVisible = false
    }
    val youtubeDialogVisible by youtubeNativeDialogVisible.collectAsStateWithLifecycle()
    val youtubeFullscreen by youtubeFullscreenActive.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val preferences =
        remember(context) {
            context.getSharedPreferences("dual_sub_preferences", 0)
        }

    var mode by remember {
        mutableStateOf(
            storedPlayerExperienceMode(
                preferences.getString(
                    PLAYER_EXPERIENCE_MODE_PREFERENCE,
                    PlayerExperienceMode.TRANSCRIPT_PANEL.storageValue,
                ),
            ),
        )
    }
    var autoOverlayFullscreen by remember {
        mutableStateOf(preferences.getBoolean(AUTO_OVERLAY_FULLSCREEN_PREFERENCE, true))
    }
    var autoOverlayLandscape by remember {
        mutableStateOf(preferences.getBoolean(AUTO_OVERLAY_LANDSCAPE_PREFERENCE, true))
    }
    var autoOverlayShorts by remember {
        mutableStateOf(preferences.getBoolean(AUTO_OVERLAY_SHORTS_PREFERENCE, true))
    }
    var autoAvoidPlayerControls by remember {
        mutableStateOf(preferences.getBoolean(AUTO_AVOID_PLAYER_CONTROLS_PREFERENCE, true))
    }
    var rememberOverlayPosition by remember {
        mutableStateOf(preferences.getBoolean(REMEMBER_OVERLAY_POSITION_PREFERENCE, true))
    }
    var movableSubtitleBox by remember {
        mutableStateOf(preferences.getBoolean(MOVABLE_OVERLAY_PREFERENCE, true))
    }
    var subtitleBoxBackgroundKey by remember {
        mutableStateOf(
            storedSubtitleBoxBackgroundKey(
                preferences.getString(
                    SUBTITLE_BOX_BACKGROUND_PREFERENCE,
                    DEFAULT_SUBTITLE_BOX_BACKGROUND_KEY,
                ),
            ),
        )
    }
    var overlayVerticalPosition by remember {
        mutableStateOf(
            if (rememberOverlayPosition) {
                normalizeOverlayVerticalPosition(
                    preferences.getFloat(
                        OVERLAY_VERTICAL_POSITION_PREFERENCE,
                        DEFAULT_OVERLAY_VERTICAL_POSITION,
                    ),
                )
            } else {
                DEFAULT_OVERLAY_VERTICAL_POSITION
            },
        )
    }
    var overlayHorizontalPosition by remember {
        mutableStateOf(
            if (rememberOverlayPosition) {
                normalizeOverlayHorizontalPosition(
                    preferences.getFloat(
                        OVERLAY_HORIZONTAL_POSITION_PREFERENCE,
                        DEFAULT_OVERLAY_HORIZONTAL_POSITION,
                    ),
                )
            } else {
                DEFAULT_OVERLAY_HORIZONTAL_POSITION
            },
        )
    }
    var restoreTranscriptAfterAutomaticOverlay by remember { mutableStateOf(false) }
    // The floating box's measured height, so position 1 can put its bottom edge on the screen's bottom.
    // The fullscreen box has its own, because both are composed and their widths (and heights) differ.
    var overlayHeightDp by remember { mutableIntStateOf(0) }
    var fullscreenOverlayHeightDp by remember { mutableIntStateOf(0) }
    // Fullscreen is a window over the whole display while configuration.screenHeightDp leaves the
    // (hidden) system bars out, so its measured window height is the real bottom edge.
    var fullscreenOverlayParentHeightDp by remember { mutableIntStateOf(0) }
    var settingsRequestId by remember { mutableLongStateOf(0L) }
    var navigationOpen by remember { mutableStateOf(false) }

    DisposableEffect(preferences) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { sharedPreferences, key ->
                when (key) {
                    PLAYER_EXPERIENCE_MODE_PREFERENCE -> {
                        mode =
                            storedPlayerExperienceMode(
                                sharedPreferences.getString(key, PlayerExperienceMode.TRANSCRIPT_PANEL.storageValue),
                            )
                    }
                    AUTO_OVERLAY_FULLSCREEN_PREFERENCE -> {
                        autoOverlayFullscreen = sharedPreferences.getBoolean(key, true)
                    }
                    AUTO_OVERLAY_LANDSCAPE_PREFERENCE -> {
                        autoOverlayLandscape = sharedPreferences.getBoolean(key, true)
                    }
                    AUTO_OVERLAY_SHORTS_PREFERENCE -> {
                        autoOverlayShorts = sharedPreferences.getBoolean(key, true)
                    }
                    AUTO_AVOID_PLAYER_CONTROLS_PREFERENCE -> {
                        autoAvoidPlayerControls = sharedPreferences.getBoolean(key, true)
                    }
                    REMEMBER_OVERLAY_POSITION_PREFERENCE -> {
                        rememberOverlayPosition = sharedPreferences.getBoolean(key, true)
                        if (!rememberOverlayPosition) {
                            overlayVerticalPosition = DEFAULT_OVERLAY_VERTICAL_POSITION
                            overlayHorizontalPosition = DEFAULT_OVERLAY_HORIZONTAL_POSITION
                        }
                    }
                    OVERLAY_VERTICAL_POSITION_PREFERENCE -> {
                        overlayVerticalPosition =
                            normalizeOverlayVerticalPosition(
                                sharedPreferences.getFloat(key, DEFAULT_OVERLAY_VERTICAL_POSITION),
                            )
                    }
                    OVERLAY_HORIZONTAL_POSITION_PREFERENCE -> {
                        overlayHorizontalPosition =
                            normalizeOverlayHorizontalPosition(
                                sharedPreferences.getFloat(key, DEFAULT_OVERLAY_HORIZONTAL_POSITION),
                            )
                    }
                    MOVABLE_OVERLAY_PREFERENCE -> {
                        movableSubtitleBox = sharedPreferences.getBoolean(key, true)
                    }
                    SUBTITLE_BOX_BACKGROUND_PREFERENCE -> {
                        subtitleBoxBackgroundKey =
                            storedSubtitleBoxBackgroundKey(
                                sharedPreferences.getString(key, DEFAULT_SUBTITLE_BOX_BACKGROUND_KEY),
                            )
                    }
                }
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun selectMode(newMode: PlayerExperienceMode) {
        mode = newMode
        val editor =
            preferences
                .edit()
                .putString(PLAYER_EXPERIENCE_MODE_PREFERENCE, newMode.storageValue)
        // Picking a view is asking for the subtitles, so it also undoes an earlier close.
        if (newMode == PlayerExperienceMode.SCROLL_FRIENDLY_OVERLAY) {
            viewModel.reopenSubtitles(showPanel = false)
        } else {
            autoOverlayLandscape = false
            editor.putBoolean(AUTO_OVERLAY_LANDSCAPE_PREFERENCE, false)
            restoreTranscriptAfterAutomaticOverlay = false
            viewModel.reopenSubtitles()
        }
        editor.apply()
    }

    fun requestSubtitleSettings() {
        settingsRequestId += 1L
    }

    fun updateOverlayPosition(position: Float) {
        overlayVerticalPosition = normalizeOverlayVerticalPosition(position)
    }

    fun updateOverlayHorizontalPosition(position: Float) {
        overlayHorizontalPosition = normalizeOverlayHorizontalPosition(position)
    }

    fun commitOverlayPosition() {
        if (!rememberOverlayPosition) return
        preferences
            .edit()
            .putFloat(OVERLAY_VERTICAL_POSITION_PREFERENCE, overlayVerticalPosition)
            .putFloat(OVERLAY_HORIZONTAL_POSITION_PREFERENCE, overlayHorizontalPosition)
            .apply()
    }

    // A remote cannot reach the floating subtitle box: the TV layout always uses the panel.
    val tvLayout by rememberTvLayout()
    val automaticLandscapeOverlay =
        !tvLayout &&
            shouldUseAutomaticLandscapeOverlay(
                mode = mode,
                autoLandscape = autoOverlayLandscape,
                orientation = configuration.orientation,
            )
    val automaticFullscreenOverlay =
        mode == PlayerExperienceMode.TRANSCRIPT_PANEL && autoOverlayFullscreen && youtubeFullscreen
    val automaticShortsOverlay =
        !tvLayout && shouldUseAutomaticShortsOverlay(mode, autoOverlayShorts, state.browserUrl)
    val automaticPresentationOverlay = automaticLandscapeOverlay || automaticFullscreenOverlay || automaticShortsOverlay
    val effectiveMode =
        if (
            (mode == PlayerExperienceMode.SCROLL_FRIENDLY_OVERLAY && !tvLayout) || automaticPresentationOverlay
        ) {
            PlayerExperienceMode.SCROLL_FRIENDLY_OVERLAY
        } else {
            PlayerExperienceMode.TRANSCRIPT_PANEL
        }

    // Fullscreen, landscape and Shorts auto-overlay are temporary. Restore the transcript panel only after
    // every automatic overlay condition has ended, so landscape/fullscreen transitions do not flicker.
    LaunchedEffect(automaticPresentationOverlay, mode) {
        if (automaticPresentationOverlay) {
            if (mode == PlayerExperienceMode.TRANSCRIPT_PANEL && state.subtitlePanelVisible) {
                restoreTranscriptAfterAutomaticOverlay = true
            }
            if (state.subtitlePanelVisible) viewModel.hideSubtitlePanel()
        } else if (restoreTranscriptAfterAutomaticOverlay) {
            if (mode == PlayerExperienceMode.TRANSCRIPT_PANEL) viewModel.showSubtitlePanel()
            restoreTranscriptAfterAutomaticOverlay = false
        }
    }

    // The bubble on the video: the box comes back now, and the panel once fullscreen or landscape ends.
    fun reopenSubtitlesFromBubble() {
        viewModel.reopenSubtitles(showPanel = false)
        if (mode == PlayerExperienceMode.TRANSCRIPT_PANEL && automaticPresentationOverlay) {
            restoreTranscriptAfterAutomaticOverlay = true
        }
    }

    // Opening another video normally re-opens the transcript panel. While overlay presentation is
    // active, collapse it again so comments and recommendations remain directly scrollable.
    LaunchedEffect(effectiveMode, state.activeVideoId, state.subtitlePanelVisible) {
        if (
            effectiveMode == PlayerExperienceMode.SCROLL_FRIENDLY_OVERLAY &&
            state.activeVideoId != null &&
            state.subtitlePanelVisible
        ) {
            viewModel.hideSubtitlePanel()
        }
    }

    val aiViewModel: AiAssistantViewModel = viewModel()
    val aiAssistant = remember(aiViewModel) { AiAssistantHost(aiViewModel.controller) { aiViewModel.guide } }
    val aiAssistantState by aiAssistant.controller.state.collectAsStateWithLifecycle()
    // A video with no captions: the box on the video offers a song's free lyrics, or AI subtitles, like the panel's card.
    val playback by WebVideoBridge.playback.collectAsStateWithLifecycle()
    val song = looksLikeSong(playback?.takeIf { it.videoId == state.activeVideoId })
    val keyReady = geminiReady(aiAssistantState)
    val noCaptionsAction = noCaptionsOverlayAction(state, keyReady, song)
    var aiSettingsRequestId by remember { mutableLongStateOf(0L) }

    fun openAiSettings() {
        aiSettingsRequestId += 1L
    }

    val overlayButton: (() -> Unit)? =
        when (noCaptionsAction) {
            NoCaptionsOverlayAction.GET_REAL_LYRICS -> {
                { viewModel.useAiTranscript(keyReady, TranscriptAsk.FREE_LYRICS) }
            }
            NoCaptionsOverlayAction.MAKE_AI_SUBTITLES -> viewModel::makeAiSubtitles
            NoCaptionsOverlayAction.ADD_GEMINI_KEY -> ::openAiSettings
            null -> if (showsOverlayRetry(state)) viewModel::retryCaptions else null
        }

    val noFreeLyricsText = stringResource(R.string.ai_transcript_no_free_lyrics)
    // Listening practice's revealed lines, shared by the panel, the box and fullscreen; kept while the panel closes or the phone turns.
    val listeningPractice = remember { ListeningPracticeState() }
    val overlayContent =
        learningOverlayContent(state, listeningPractice)?.let { content ->
            // With a key, the AI button says the rest; the key advice would be wrong.
            val status = if (keyReady && state.noFreeLyrics()) noFreeLyricsText else content.statusText
            content.copy(
                noCaptionsAction = noCaptionsAction,
                statusText = status,
                onReadScreenText = if (canReadScreenText(state)) viewModel::readScreenText else null,
            )
        }
    val overlayStudySettings by rememberStudySettings()
    val overlayLineButtons =
        if (overlayStudySettings.overlayLineButtons) {
            OverlayLineButtons(
                onPrevious = {
                    val line = overlayContent?.segment
                    val target =
                        if (line != null) {
                            lineBefore(state.segments, line)
                        } else {
                            lineBeforeTime(state.segments, viewModel.playbackTimeMs())
                        }
                    // Paused stays paused: the button moves the line without starting the video.
                    target?.let { aiAssistant.player.replayFrom(it.startMs / 1_000f, play = !state.playbackPaused) }
                },
                onNext = {
                    val line = overlayContent?.segment
                    val target =
                        if (line != null) {
                            lineAfter(state.segments, line)
                        } else {
                            lineAfterTime(state.segments, viewModel.playbackTimeMs())
                        }
                    target?.let { aiAssistant.player.replayFrom(it.startMs / 1_000f, play = !state.playbackPaused) }
                },
            )
        } else {
            null
        }
    val controlsLiftDp =
        playerControlsAvoidanceLiftDp(
            enabled = autoAvoidPlayerControls,
            controlsVisible = youtubeControlsVisible,
        )
    val fullscreenVerticalPosition =
        fullscreenOverlayVerticalPosition(
            position = overlayVerticalPosition,
            orientation = configuration.orientation,
        )
    // Fullscreen landscape defaults close to the top and position 0 reaches the exact top edge.
    val fullscreenTopPaddingDp =
        fullscreenOverlayTopPaddingDp(
            position = fullscreenVerticalPosition,
            screenHeightDp = fullscreenOverlayParentHeightDp.takeIf { it > 0 } ?: configuration.screenHeightDp,
            controlsLiftDp = controlsLiftDp,
            fontScale = state.fontScale,
            overlayHeightDp = fullscreenOverlayHeightDp,
        )
    val subtitleBoxBackgroundColor = subtitleBoxBackgroundColor(subtitleBoxBackgroundKey)

    val fullscreenLearningOverlay: @Composable BoxScope.() -> Unit = {
        HideFullscreenSystemBars()
        // The brightness or volume a swipe set (PlayerGestures.kt); fullscreen is its own window.
        // Centred, so it stays clear of the subtitle box, which sits near the top or the bottom.
        PlayerGestureHud(Modifier.align(Alignment.Center))
        if (!youtubeDialogVisible && overlayContent != null && effectiveMode == PlayerExperienceMode.SCROLL_FRIENDLY_OVERLAY) {
            if (state.subtitlesClosedByUser || overlayContent.isEmpty()) {
                MovableSubtitleFab(
                    onClick = ::reopenSubtitlesFromBubble,
                    modifier = Modifier.fillMaxSize(),
                    autoDimAfterMillis = 1_000L,
                    isFullscreen = true,
                )
            } else {
                LearningSubtitleOverlay(
                    content = overlayContent,
                    fontScale = state.fontScale,
                    position = fullscreenVerticalPosition,
                    orientation = configuration.orientation,
                    movableEnabled = movableSubtitleBox,
                    horizontalPosition = overlayHorizontalPosition,
                    isFullscreen = true,
                    originalColor = effectiveOriginalColor(state),
                    translatedColor = effectiveTranslatedColor(state),
                    highlightColor = effectiveHighlightColor(state),
                    backgroundColor = subtitleBoxBackgroundColor,
                    wordLearningEnabled = state.wordLearningEnabled,
                    wordLearningTarget = state.wordLearningTarget,
                    tapToLearnEnabled = state.tapToLearnEnabled,
                    originalLanguageCode = state.resolvedSourceLanguage ?: state.sourcePreference,
                    targetLanguageCode = state.targetLanguage,
                    lockToVideo = state.lockOverlayToVideo,
                    translationPosition = state.translationPosition,
                    onWordClick = viewModel::selectLearningWord,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(start = 20.dp, end = 20.dp, top = fullscreenTopPaddingDp.dp),
                    onHeightChange = { fullscreenOverlayHeightDp = it },
                    onParentHeightChange = { fullscreenOverlayParentHeightDp = it },
                    onPositionChange = ::updateOverlayPosition,
                    onHorizontalPositionChange = ::updateOverlayHorizontalPosition,
                    onPositionChangeFinished = ::commitOverlayPosition,
                    onRetryTranscript = overlayButton,
                    onSettings = ::requestSubtitleSettings,
                    onInteraction = ::recordPageTouch,
                    onClose = viewModel::closeSubtitles,
                )
                if (overlayLineButtonsVisible(overlayContent.hasLineButtons(), youtubeControlsVisible || lineButtonsVisible)) {
                    OverlayLineButtonsLayer(
                        lineButtons = overlayLineButtons,
                        backgroundColor = subtitleBoxBackgroundColor,
                    )
                }
            }
        }
    }

    val phraseSelection = remember { PhraseSelectionController() }
    val translationEngineActions =
        remember(viewModel) {
            TranslationEngineActions(
                viewModel::setTranslationEngine,
                viewModel::tryGoogleTranslationAgain,
                viewModel::setGoogleWait,
                viewModel::setSubtitleTranslator,
                viewModel::setAiTranslationModel,
                viewModel::setAiTranslationThinking,
            )
        }
    val studySavedWords by viewModel.vocabulary.words.collectAsStateWithLifecycle()
    val studyTools = rememberStudyTools(state, studySavedWords)
    CompositionLocalProvider(
        LocalPhraseSelection provides phraseSelection,
        LocalLanguageDownloads provides viewModel.languageDownloads,
        LocalTranslationEngineActions provides translationEngineActions,
        LocalAiAssistant provides aiAssistant,
        LocalStudyTools provides studyTools,
        LocalListeningPractice provides listeningPractice,
        LocalTvLayout provides tvLayout,
        tvFocusShading(tvLayout),
    ) {
        Box(Modifier.fillMaxSize().clearPhraseSelectionOnTapElsewhere(phraseSelection)) {
            DualSubApp(
                viewModel = viewModel,
                playerMode = mode,
                effectivePlayerMode = effectiveMode,
                onPlayerModeChange = ::selectMode,
                externalSettingsRequestId = settingsRequestId,
                externalAiSettingsRequestId = aiSettingsRequestId,
                fullscreenLearningOverlay = fullscreenLearningOverlay,
                onNavigationVisibilityChange = { navigationOpen = it },
            )

            val videoOverlayShown =
                !youtubeDialogVisible && !navigationOpen && state.onboardingCompleted &&
                    state.guideCompleted && state.dailyGoalPromptCompleted &&
                    state.activeVideoId != null &&
                    effectiveMode == PlayerExperienceMode.SCROLL_FRIENDLY_OVERLAY
            // Drawn beside DualSubApp, so the bubble, the word tap bar and the selection handles need the
            // app theme; without it they show Material's default purple (owner screenshots, 2026-12-05).
            DualSubTheme {
                // Brightness and volume swipes show their level over the video, in every player view.
                PlayerGestureHud(
                    Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 52.dp),
                )
                if (videoOverlayShown && state.subtitlesClosedByUser) {
                    // Closed earlier (often in fullscreen): the box stays closed until the bubble is tapped.
                    // Fullscreen draws its own bubble above this window.
                    if (overlayContent != null && !youtubeFullscreen) {
                        MovableSubtitleFab(onClick = ::reopenSubtitlesFromBubble, modifier = Modifier.fillMaxSize())
                    }
                } else if (videoOverlayShown) {
                    overlayContent?.let { content ->
                        val (overlayModifier, overlayTopPaddingDp) =
                            if (
                                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                            ) {
                                val baseTop =
                                    landscapeOverlayTopPaddingDp(
                                        position = overlayVerticalPosition,
                                        screenHeightDp = configuration.screenHeightDp,
                                        fontScale = state.fontScale,
                                        overlayHeightDp = overlayHeightDp,
                                    )
                                val top =
                                    (baseTop - controlsLiftForPosition(controlsLiftDp, overlayVerticalPosition))
                                        .coerceAtLeast(0)
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(start = 18.dp, end = 18.dp, top = top.dp) to top
                            } else {
                                val baseTop =
                                    portraitLearningOverlayTopPaddingDp(
                                        screenWidthDp = configuration.screenWidthDp,
                                        position = overlayVerticalPosition,
                                        screenHeightDp = configuration.screenHeightDp,
                                        lockToVideo = state.lockOverlayToVideo,
                                        overlayHeightDp = overlayHeightDp,
                                    )
                                val top =
                                    (baseTop - controlsLiftForPosition(controlsLiftDp, overlayVerticalPosition))
                                        .coerceAtLeast(if (state.lockOverlayToVideo) 72 else 0)
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(start = 18.dp, end = 18.dp, top = top.dp) to top
                            }
                        LearningSubtitleOverlay(
                            content = content,
                            fontScale = state.fontScale,
                            position = overlayVerticalPosition,
                            orientation = configuration.orientation,
                            movableEnabled = movableSubtitleBox,
                            horizontalPosition = overlayHorizontalPosition,
                            originalColor = effectiveOriginalColor(state),
                            translatedColor = effectiveTranslatedColor(state),
                            highlightColor = effectiveHighlightColor(state),
                            backgroundColor = subtitleBoxBackgroundColor,
                            wordLearningEnabled = state.wordLearningEnabled,
                            wordLearningTarget = state.wordLearningTarget,
                            tapToLearnEnabled = state.tapToLearnEnabled,
                            originalLanguageCode = state.resolvedSourceLanguage ?: state.sourcePreference,
                            targetLanguageCode = state.targetLanguage,
                            lockToVideo = state.lockOverlayToVideo,
                            translationPosition = state.translationPosition,
                            onWordClick = viewModel::selectLearningWord,
                            modifier = overlayModifier,
                            onHeightChange = { overlayHeightDp = it },
                            onPositionChange = ::updateOverlayPosition,
                            onHorizontalPositionChange = ::updateOverlayHorizontalPosition,
                            onPositionChangeFinished = ::commitOverlayPosition,
                            onRetryTranscript = overlayButton,
                            onSettings = ::requestSubtitleSettings,
                            onInteraction = ::recordPageTouch,
                            // X only hides the box until the bubble is tapped, like in fullscreen (owner, 2026-12-05).
                            onClose = viewModel::closeSubtitles,
                        )
                        if (overlayLineButtonsVisible(content.hasLineButtons(), youtubeControlsVisible || lineButtonsVisible)) {
                            OverlayLineButtonsLayer(
                                lineButtons = overlayLineButtons,
                                backgroundColor = subtitleBoxBackgroundColor,
                            )
                        }
                    }
                }
            }

            // Last, so the panel covers the player and the subtitle overlay.
            BindAiAppActions(aiAssistant, viewModel, mode, ::selectMode)
            AiAssistantOverlay(
                host = aiAssistant,
                state = state,
                playerMode = mode,
                fullscreen = youtubeFullscreen,
                onTryGoogleAgain = viewModel::tryGoogleTranslationAgain,
                onRetry = viewModel::retryCaptions,
            )
        }
    }
}

@Composable
private fun HideFullscreenSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val controller = ViewCompat.getWindowInsetsController(view)
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { }
    }
}

@Composable
internal fun LearningSubtitleOverlay(
    content: LearningOverlayContent,
    fontScale: Float,
    position: Float = DEFAULT_OVERLAY_VERTICAL_POSITION,
    modifier: Modifier = Modifier,
    /** The measured box height in dp, so the caller can put position 1 on the bottom edge. */
    onHeightChange: (Int) -> Unit = {},
    /** The measured parent height in dp, so fullscreen positions use the window's real height. */
    onParentHeightChange: (Int) -> Unit = {},
    orientation: Int = Configuration.ORIENTATION_PORTRAIT,
    movableEnabled: Boolean = true,
    horizontalPosition: Float = DEFAULT_OVERLAY_HORIZONTAL_POSITION,
    isFullscreen: Boolean = false,
    originalColor: Color = Color.White,
    translatedColor: Color = Color(0xFF75E7C1),
    highlightColor: Color = Color(0xFF75E7C1),
    backgroundColor: Color = subtitleBoxBackgroundColor(DEFAULT_SUBTITLE_BOX_BACKGROUND_KEY),
    wordLearningEnabled: Boolean = false,
    wordLearningTarget: String = "original",
    tapToLearnEnabled: Boolean = true,
    originalLanguageCode: String? = null,
    targetLanguageCode: String? = null,
    lockToVideo: Boolean = false,
    translationPosition: TranslationPosition = TranslationPosition.BELOW,
    onWordClick: (WordTap) -> Unit = {},
    onPositionChange: (Float) -> Unit = {},
    onHorizontalPositionChange: (Float) -> Unit = {},
    onPositionChangeFinished: () -> Unit = {},
    onSettings: () -> Unit,
    onRetryTranscript: (() -> Unit)? = null,
    onInteraction: () -> Unit = {},
    onClose: () -> Unit,
) {
    if (content.isEmpty() && content.thirdText == null) {
        val density = LocalDensity.current
        Box(
            modifier.onGloballyPositioned { coordinates ->
                onHeightChange(with(density) { coordinates.size.height.toDp().value.roundToInt() })
                coordinates.parentLayoutCoordinates?.size?.height?.takeIf { it > 0 }?.let { parentHeight ->
                    onParentHeightChange(with(density) { parentHeight.toDp().value.roundToInt() })
                }
            },
        ) { TextButton(onClick = onSettings) { Text(stringResource(R.string.player_subtitle_settings)) } }
        return
    }

    var overlayActionsVisible by remember { mutableStateOf(false) }
    // A tap must not resize the fullscreen box; a deliberate long press still reaches its buttons.
    val toggleOverlayActions = {
        onInteraction()
        overlayActionsVisible = !overlayActionsVisible
    }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    var selfHeightPx by remember { mutableIntStateOf(0) }
    var parentHeightPx by remember { mutableIntStateOf(0) }
    val overlayHeightDp = with(density) { selfHeightPx.toDp().value.roundToInt() }
    val dragTravelPx =
        with(density) {
            if (isFullscreen) {
                // The fullscreen window spans the display, while configuration.screenHeightDp still
                // takes the (now hidden) system bars off; use the window it really sits in.
                val measuredParentHeightDp = parentHeightPx.toDp().value.roundToInt()
                fullscreenOverlayDragTravelDp(
                    screenHeightDp = measuredParentHeightDp.takeIf { it > 0 } ?: configuration.screenHeightDp,
                    fontScale = fontScale,
                    overlayHeightDp = overlayHeightDp,
                ).dp.toPx()
            } else if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                landscapeOverlayDragTravelDp(configuration.screenHeightDp, fontScale, overlayHeightDp).dp.toPx()
            } else {
                portraitOverlayDragTravelDp(
                    screenWidthDp = configuration.screenWidthDp,
                    screenHeightDp = configuration.screenHeightDp,
                    lockToVideo = lockToVideo,
                    overlayHeightDp = overlayHeightDp,
                ).dp.toPx()
            }
        }.coerceAtLeast(1f)
    val currentPosition by rememberUpdatedState(position)
    val currentOnPositionChange by rememberUpdatedState(onPositionChange)
    val currentOnHorizontalPositionChange by rememberUpdatedState(onHorizontalPositionChange)
    val currentOnPositionChangeFinished by rememberUpdatedState(onPositionChangeFinished)

    // Free horizontal movement (issue #26): the box shifts sideways inside its
    // parent while staying fully visible, and the offset survives recreation.
    var selfWidthPx by remember { mutableIntStateOf(0) }
    var parentWidthPx by remember { mutableIntStateOf(0) }
    val horizontalShiftPx =
        overlayHorizontalShiftPx(
            shiftFraction = overlayHorizontalShiftFraction(horizontalPosition),
            parentWidthPx = parentWidthPx,
            selfWidthPx = selfWidthPx,
        )
    val horizontalDragTravelPx =
        (parentWidthPx - selfWidthPx).coerceAtLeast(1).toFloat()
    val currentHorizontalPosition by rememberUpdatedState(horizontalPosition)

    val currentDragTravelPx by rememberUpdatedState(dragTravelPx)
    val currentHorizontalDragTravelPx by rememberUpdatedState(horizontalDragTravelPx)

    LaunchedEffect(overlayActionsVisible) {
        if (!overlayActionsVisible) return@LaunchedEffect
        delay(2_500)
        overlayActionsVisible = false
    }

    Surface(
        modifier =
            modifier
                .then(if (isFullscreen) Modifier else Modifier.widthIn(max = OVERLAY_MAX_WIDTH_DP.dp))
                .testTag("learning_subtitle_overlay")
                .onGloballyPositioned { coordinates ->
                    selfWidthPx = coordinates.size.width
                    parentWidthPx = (coordinates.parentLayoutCoordinates?.size?.width ?: 0)
                    val parentHeight = coordinates.parentLayoutCoordinates?.size?.height ?: 0
                    parentHeightPx = parentHeight
                    if (isFullscreen && parentHeight > 0) {
                        onParentHeightChange(with(density) { parentHeight.toDp().value.roundToInt() })
                    }
                    // The caller's padding sits outside this node, so its size is already the box.
                    val contentHeightPx = coordinates.size.height
                    if (contentHeightPx != selfHeightPx) {
                        selfHeightPx = contentHeightPx
                        onHeightChange(with(density) { contentHeightPx.toDp().value.roundToInt() })
                    }
                }.absoluteOffset { IntOffset(horizontalShiftPx, 0) }
                // One gesture moves both ways at once, so the box follows the finger diagonally.
                .pointerInput(movableEnabled) {
                    if (!movableEnabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { onInteraction() },
                        onDragEnd = { currentOnPositionChangeFinished() },
                        onDragCancel = { currentOnPositionChangeFinished() },
                    ) { change, dragAmount ->
                        change.consume()
                        if (dragAmount.y != 0f) {
                            currentOnPositionChange(
                                overlayPositionAfterDrag(currentPosition, dragAmount.y, currentDragTravelPx),
                            )
                        }
                        if (dragAmount.x != 0f) {
                            currentOnHorizontalPositionChange(
                                normalizeOverlayHorizontalPosition(
                                    currentHorizontalPosition + dragAmount.x / currentHorizontalDragTravelPx,
                                ),
                            )
                        }
                    }
                }.then(
                    if (isFullscreen) {
                        Modifier.combinedClickable(onClick = onInteraction, onLongClick = toggleOverlayActions)
                    } else {
                        Modifier.clickable(onClick = toggleOverlayActions)
                    },
                ),
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        contentColor = Color(0xFFF3FAFA),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .padding(
                        start = 14.dp,
                        end = if (overlayActionsVisible) 2.dp else 14.dp,
                        top = 8.dp,
                        bottom = 8.dp,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Fullscreen or not, the box is as wide as its line and the words sit in the middle, like YouTube's captions.
            Column(
                modifier =
                    Modifier.widthIn(
                        max =
                            fullscreenOverlayTextMaxWidthDp(
                                screenWidthDp = configuration.screenWidthDp,
                                actionsVisible = overlayActionsVisible,
                                widthFraction = if (isFullscreen) FULLSCREEN_OVERLAY_MAX_WIDTH_FRACTION else OVERLAY_MAX_WIDTH_FRACTION,
                            ).dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val originalLine: (@Composable () -> Unit)? =
                    content.originalText?.let { original ->
                        {
                            val shouldHighlightPos =
                                wordLearningEnabled && (wordLearningTarget == "original" || wordLearningTarget == "both")
                            val annotated =
                                rememberAnnotatedSubtitleText(
                                    text = original,
                                    words = content.words,
                                    activeWordIndex = content.activeWordIndex,
                                    baseColor = originalColor,
                                    highlightColor = highlightColor,
                                    wordLearningEnabled = shouldHighlightPos,
                                    languageCode = originalLanguageCode,
                                    markNewWords = true,
                                )
                            if (tapToLearnEnabled) {
                                SelectableSubtitleText(
                                    text = original,
                                    annotated = annotated,
                                    style =
                                        TextStyle(
                                            fontSize = (17f * fontScale).sp,
                                            lineHeight = (21f * fontScale).sp,
                                            fontWeight = FontWeight.Medium,
                                            color = originalColor,
                                        ),
                                    languageCode = originalLanguageCode,
                                    segment = content.segment,
                                    translated = false,
                                    highlightColor = highlightColor,
                                    onWordClick = {
                                        onInteraction()
                                        onWordClick(it)
                                    },
                                    onBlankTap = {
                                        onInteraction()
                                        if (!isFullscreen) overlayActionsVisible = !overlayActionsVisible
                                    },
                                    onBlankLongPress = if (isFullscreen) toggleOverlayActions else null,
                                    overflow = TextOverflow.Ellipsis,
                                    centered = true,
                                )
                            } else {
                                SubtitleLineText(
                                    text = annotated,
                                    style = LocalTextStyle.current.inLineDirection(),
                                    textAlign = TextAlign.Center,
                                    fontSize = (17f * fontScale).sp,
                                    lineHeight = (21f * fontScale).sp,
                                    fontWeight = FontWeight.Medium,
                                    color = originalColor,
                                    maxLines = Int.MAX_VALUE,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                val translationLine: (@Composable () -> Unit)? =
                    content.translatedText?.let { translated ->
                        {
                            val shouldHighlightPos =
                                wordLearningEnabled && (wordLearningTarget == "translation" || wordLearningTarget == "both")
                            val revision = tokenizerRevision()
                            val origTokens: List<AnalyzedToken>? =
                                remember(content.segment?.originalText, originalLanguageCode, revision) {
                                    content.segment?.originalText?.let { LanguageAwareTokenizer.tokenize(it, originalLanguageCode) }
                                }
                            val annotated =
                                if (shouldHighlightPos) {
                                    rememberAnnotatedSubtitleText(
                                        text = translated,
                                        words = emptyList(),
                                        activeWordIndex = -1,
                                        baseColor = translatedColor,
                                        highlightColor = highlightColor,
                                        wordLearningEnabled = true,
                                        languageCode = targetLanguageCode,
                                        alignedOriginalTokens = origTokens,
                                    )
                                } else {
                                    AnnotatedString(translated)
                                }
                            if (tapToLearnEnabled) {
                                SelectableSubtitleText(
                                    text = translated,
                                    annotated = annotated,
                                    style =
                                        TextStyle(
                                            fontSize = (14f * fontScale).sp,
                                            lineHeight = (18f * fontScale).sp,
                                            color = translatedColor,
                                        ),
                                    languageCode = targetLanguageCode,
                                    segment = content.segment,
                                    translated = true,
                                    highlightColor = highlightColor,
                                    onWordClick = {
                                        onInteraction()
                                        onWordClick(it)
                                    },
                                    onBlankTap = {
                                        onInteraction()
                                        if (!isFullscreen) overlayActionsVisible = !overlayActionsVisible
                                    },
                                    onBlankLongPress = if (isFullscreen) toggleOverlayActions else null,
                                    alignedOriginalTokens = origTokens,
                                    overflow = TextOverflow.Ellipsis,
                                    centered = true,
                                )
                            } else {
                                SubtitleLineText(
                                    text = annotated,
                                    style = LocalTextStyle.current.inLineDirection(),
                                    textAlign = TextAlign.Center,
                                    fontSize = (14f * fontScale).sp,
                                    lineHeight = (18f * fontScale).sp,
                                    color = translatedColor,
                                    maxLines = Int.MAX_VALUE,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                subtitleLineOrder(originalLine, translationLine, translationPosition).forEachIndexed { index, line ->
                    if (index > 0) Spacer(Modifier.size(2.dp))
                    line()
                }
                content.hiddenLine?.let { hidden -> OverlayHiddenLine(hidden, fontScale, originalColor) }
                content.thirdText?.let { third ->
                    Spacer(Modifier.size(2.dp))
                    ThirdLineText(third, fontScale, translatedColor, textAlign = TextAlign.Center)
                }
                OverlayStatusAndButton(content, onRetryTranscript)
            }
            if (overlayActionsVisible) {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.player_dual_subtitle_settings))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.player_hide_dual_subtitles))
                }
            }
        }
    }
}

/** Study tools → Previous and Next buttons: what ⏮ and ⏭ do. */
internal class OverlayLineButtons(
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
)

/**
 * ⏮ and ⏭ at the middle of the screen's left and right edges (owner request 2026-12-09), so
 * they stay in place while the subtitle box moves and the box keeps its full text width.
 */
@Composable
internal fun OverlayLineButtonsLayer(
    lineButtons: OverlayLineButtons?,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    if (lineButtons == null) return
    Box(modifier.fillMaxSize()) {
        OverlayEdgeLineButton(
            icon = Icons.Default.SkipPrevious,
            description = R.string.study_overlay_previous_line,
            tag = "overlay_previous_line",
            onClick = lineButtons.onPrevious,
            backgroundColor = backgroundColor,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
        )
        OverlayEdgeLineButton(
            icon = Icons.Default.SkipNext,
            description = R.string.study_overlay_next_line,
            tag = "overlay_next_line",
            onClick = lineButtons.onNext,
            backgroundColor = backgroundColor,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
        )
    }
}

/** One circular ⏮ or ⏭ on a screen edge, big enough to hit while the video plays. */
@Composable
private fun OverlayEdgeLineButton(
    icon: ImageVector,
    @StringRes description: Int,
    tag: String,
    onClick: () -> Unit,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(OVERLAY_EDGE_BUTTON_DP.dp).testTag(tag),
        shape = CircleShape,
        color = backgroundColor.copy(alpha = 0.92f),
        contentColor = Color(0xFFF3FAFA),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(30.dp))
        }
    }
}

/** Listening practice on the box: the playing line as dots, like the panel's rows; a tap shows it. */
@Composable
private fun OverlayHiddenLine(
    hidden: HiddenOverlayLine,
    fontScale: Float,
    color: Color,
) {
    val description = stringResource(R.string.dictation_hidden_line)
    Box(
        Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = stringResource(R.string.listening_show_line), role = Role.Button, onClick = hidden.onReveal)
            .semantics { contentDescription = description }
            .testTag("overlay_hidden_line")
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = hidden.dots, color = color, fontSize = (17f * fontScale).sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
    }
}

/**
 * The box's status line and its one button: Retry full transcript above the status, or, for a
 * video with no captions, the AI subtitles button under the line that says so.
 */
@Composable
private fun OverlayStatusAndButton(
    content: LearningOverlayContent,
    onButton: (() -> Unit)?,
) {
    val noCaptions = content.noCaptionsAction
    if (noCaptions == null && onButton != null) {
        OverlayTextButton(onButton) { Text(stringResource(R.string.player_retry_full_transcript)) }
    }
    content.statusText?.let { status ->
        Text(
            text = status,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFC9D9DB),
            // Three lines fit the no-captions explanation in every interface language.
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
    content.onReadScreenText?.let { read ->
        OverlayTextButton(read, Modifier.testTag("overlay_read_screen_text")) {
            Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.screen_text_read))
        }
    }
    if (noCaptions == null || onButton == null) return
    OverlayTextButton(onButton, Modifier.testTag("overlay_no_captions_action")) {
        val label =
            when (noCaptions) {
                NoCaptionsOverlayAction.GET_REAL_LYRICS -> R.string.ai_transcript_make
                NoCaptionsOverlayAction.MAKE_AI_SUBTITLES -> R.string.ai_subtitles_make
                NoCaptionsOverlayAction.ADD_GEMINI_KEY -> R.string.ai_subtitles_add_key
            }
        if (noCaptions != NoCaptionsOverlayAction.ADD_GEMINI_KEY) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(stringResource(label))
    }
}

/** The overlay stays dark on every app theme, so its buttons take a light subtitle color. */
@Composable
private fun OverlayTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.textButtonColors(contentColor = subtitleColor(DEFAULT_TRANSLATED_COLOR_KEY)),
        content = label,
    )
}
