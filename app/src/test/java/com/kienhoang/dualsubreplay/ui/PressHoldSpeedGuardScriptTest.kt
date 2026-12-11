package com.kienhoang.dualsubreplay.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * YouTube's press and hold (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md): a finger
 * resting on the video must not speed it up to 2x, and nothing else may lose its speed.
 */
class PressHoldSpeedGuardScriptTest {
    private val script = WEB_PRESS_HOLD_SPEED_GUARD_SCRIPT

    @Test
    fun theGuardRunsOnYouTubePagesOnly() {
        assertTrue(script.contains("window.location.protocol !== 'https:'"))
        assertTrue(script.contains("host === 'youtube.com' || host.endsWith('.youtube.com')"))
        assertTrue(script.contains("return false;"))
        assertFalse(script.contains("bilibili"))
    }

    @Test
    fun aPressOnThePlayerCannotChangeTheSpeed() {
        // Installed once, on the prototype the page's player writes through.
        assertTrue(script.contains("if (guard.installed) return true;"))
        assertTrue(script.contains("Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate')"))
        assertTrue(script.contains("Object.defineProperty(HTMLMediaElement.prototype, 'playbackRate', {"))
        assertTrue(script.contains("if (active()) return;"))
        assertTrue(script.contains("descriptor.set.call(this, value);"))
        // The speed is kept per press, so the badge's hold finds the speed it started with.
        assertTrue(script.contains("if (guard.installed) return true;"))
        assertTrue(script.contains("if (typeof rate === 'number' && rate > 0) guard.rate = rate;"))
        assertTrue(script.contains("guard.until = performance.now() + guardMs;"))
        // Any touch arms it: the mobile web player's hold starts from its own control layer, which
        // is not inside the video's container, and the window is short.
        assertTrue(script.contains("document.addEventListener('touchstart', function() {"))
        assertFalse(script.contains("closest("))
        // A speed that still lands goes back to the one before the press.
        assertTrue(script.contains("document.addEventListener('ratechange', function(event) {"))
        assertTrue(script.contains("descriptor.set.call(video, rate);"))
        // Never a fixed speed of its own.
        assertFalse(script.contains("playbackRate = 1"))
        assertFalse(script.contains("playbackRate = 2"))
    }

    @Test
    fun theGuardEndsWithTheFingerAndCannotStayOn() {
        // The page's own lift ends it; the app's swipe cancel does not, because the finger is still down.
        assertTrue(script.contains("document.addEventListener('touchend', function() {"))
        assertTrue(script.contains("guard.until = 0;"))
        assertFalse(script.contains("addEventListener('touchcancel'"))
        // A lost end expires instead of locking the page's speed for good.
        assertTrue(script.contains("const guardMs = 2000;"))
        assertTrue(script.contains("const active = function() { return performance.now() < guard.until; };"))
    }

    @Test
    fun theBadgeOfTheSameGestureIsHidden() {
        assertTrue(script.contains("style.textContent = '.ytp-speedmaster-overlay { display: none !important; }';"))
        assertTrue(script.contains("document.addEventListener('DOMContentLoaded', addStyle, { once: true });"))
    }

    @Test
    fun theGuardNeverDownloadsOrMovesTheVideo() {
        assertFalse(script.contains("fetch("))
        assertFalse(script.contains("XMLHttpRequest"))
        assertFalse(script.contains("currentTime"))
        assertFalse(script.contains("preventDefault"))
        assertFalse(script.contains("querySelectorAll"))
    }
}
