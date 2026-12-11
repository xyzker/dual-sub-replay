package com.kienhoang.dualsubreplay.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.kienhoang.dualsubreplay.R
import com.kienhoang.dualsubreplay.ui.theme.DualSubTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** The pill a swipe shows (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md). */
class PlayerGestureHudUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun clearHud() {
        playerGestureHud.value = null
    }

    @Test
    fun thePillShowsTheBrightnessAndHidesAfterAMoment() {
        compose.setContent { DualSubTheme { PlayerGestureHud() } }
        showPlayerGestureHud(PlayerGestureSide.BRIGHTNESS, 0.42f)

        compose.onNodeWithTag("player_gesture_hud").assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.player_brightness_percent, 42)).assertIsDisplayed()

        compose.waitUntil(4_000) { playerGestureHud.value == null }
        compose.onNodeWithTag("player_gesture_hud").assertDoesNotExist()
    }

    @Test
    fun theVolumeHasItsOwnIconAndLevel() {
        compose.setContent { DualSubTheme { PlayerGestureHud() } }
        showPlayerGestureHud(PlayerGestureSide.VOLUME, 0.6f)

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.player_volume)).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.player_brightness)).assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.player_volume_percent, 60)).assertIsDisplayed()
    }

    @Test
    fun thePillNeverShowsMoreThanFull() {
        compose.setContent { DualSubTheme { PlayerGestureHud() } }
        showPlayerGestureHud(PlayerGestureSide.BRIGHTNESS, 1.4f)

        compose.onNodeWithText(compose.activity.getString(R.string.player_brightness_percent, 100)).assertIsDisplayed()
    }
}
