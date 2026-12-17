package com.kienhoang.dualsubreplay.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.kienhoang.dualsubreplay.R
import com.kienhoang.dualsubreplay.ui.theme.DualSubTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** The zoom-level pill (docs/specs/2026-12-17-fullscreen-video-pinch-zoom.md). */
class PlayerZoomHudUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun clearHud() {
        playerZoomHud.value = null
    }

    @Test
    fun thePillShowsTheLevelAndHidesAfterAMoment() {
        compose.setContent { DualSubTheme { PlayerZoomHud() } }
        showPlayerZoomHud(2f)

        compose.onNodeWithTag("player_zoom_hud").assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.player_zoom_level, 2f)).assertIsDisplayed()

        compose.waitUntil(4_000) { playerZoomHud.value == null }
        compose.onNodeWithTag("player_zoom_hud").assertDoesNotExist()
    }

    @Test
    fun atOriginalSizeThePillSaysOriginal() {
        compose.setContent { DualSubTheme { PlayerZoomHud() } }
        showPlayerZoomHud(1f)

        compose.onNodeWithText(compose.activity.getString(R.string.player_zoom_original)).assertIsDisplayed()
    }
}
