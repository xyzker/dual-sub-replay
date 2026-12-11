package com.kienhoang.dualsubreplay.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page's speed guard (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md): YouTube's
 * press and hold must not change the speed while a player swipe runs, and nothing else may.
 */
class PlayerSwipeScriptsTest {
    @Test
    fun theGuardIsInstalledOnYouTubePagesOnly() {
        listOf(WEB_SWIPE_SPEED_GUARD_SCRIPT, webSwipeSpeedGuardScript(true), webSwipeSpeedGuardScript(false)).forEach { script ->
            assertTrue(script.contains("window.location.protocol !== 'https:'"))
            assertTrue(script.contains("host.endsWith('.youtube.com')"))
            assertTrue(script.contains("return false;"))
        }
        assertFalse(WEB_SWIPE_SPEED_GUARD_SCRIPT.contains("bilibili"))
    }

    @Test
    fun theGuardHoldsTheSpeedOnlyWhileASwipeRuns() {
        val installed = WEB_SWIPE_SPEED_GUARD_SCRIPT
        assertTrue(installed.contains("if (current && current.active && performance.now() < current.until) return;"))
        // The speed before the touch is kept, so a hold that started first is undone.
        assertTrue(installed.contains("document.addEventListener('touchstart', function() {"))
        assertTrue(installed.contains("if (!guard) guard = window[key] = { active: false, until: 0, rate: null, installed: false };"))
        assertTrue(installed.contains("if (guard.installed) return true;"))
        // Installed once, on the prototype the page's player writes through.
        assertTrue(installed.contains("Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate')"))
        assertTrue(installed.contains("Object.defineProperty(HTMLMediaElement.prototype, 'playbackRate', {"))
        assertTrue(installed.contains("descriptor.set.call(this, value);"))
        // No fixed speed is ever set: the swipe restores the page's own rate.
        assertFalse(installed.contains("playbackRate = 1"))
        assertFalse(installed.contains("playbackRate = 2"))
    }

    @Test
    fun theGuardTurnsOnAndOffWithASwipeAndCannotStayOn() {
        val on = webSwipeSpeedGuardScript(true)
        assertTrue(on.contains("guard.active = true;"))
        assertTrue(on.contains("guard.until = performance.now() + $SWIPE_SPEED_GUARD_MAX_MS;"))
        // It puts back the speed the page had before the touch.
        assertTrue(on.contains("const rate = typeof guard.rate === 'number' ? guard.rate : (video && video.playbackRate);"))
        assertTrue(on.contains("video.playbackRate = rate;"))

        val off = webSwipeSpeedGuardScript(false)
        assertTrue(off.contains("guard.active = false;"))
        assertFalse(off.contains("guard.active = true;"))
        assertFalse(off.contains("video.playbackRate = rate;"))
    }

    @Test
    fun theGuardNeverDownloadsOrChangesThePlayer() {
        listOf(WEB_SWIPE_SPEED_GUARD_SCRIPT, webSwipeSpeedGuardScript(true), webSwipeSpeedGuardScript(false)).forEach { script ->
            assertFalse(script.contains("fetch("))
            assertFalse(script.contains("XMLHttpRequest"))
            assertFalse(script.contains("currentTime"))
            assertFalse(script.contains("preventDefault"))
        }
    }
}
