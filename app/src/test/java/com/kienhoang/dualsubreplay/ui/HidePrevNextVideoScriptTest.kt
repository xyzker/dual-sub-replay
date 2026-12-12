package com.kienhoang.dualsubreplay.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidePrevNextVideoScriptTest {
    @Test
    fun theScriptRunsOnlyOnYouTubeAndOnlyAddsAStyle() {
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("window.location.protocol !== 'https:'"))
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("host.endsWith('.youtube.com')"))
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("style.id = '$YOUTUBE_PREV_NEXT_STYLE_ID';"))
        assertTrue(
            "Added once",
            WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("if (document.getElementById('$YOUTUBE_PREV_NEXT_STYLE_ID')) return true;"),
        )
        listOf("fetch(", "XMLHttpRequest", "preventDefault", ".remove()", ".click()").forEach {
            assertFalse(it, WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains(it))
        }
    }

    @Test
    fun atDocumentStartItWaitsForThePageRoot() {
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("const root = document.head || document.documentElement;"))
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("if (!root) return false;"))
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("observer.observe(document, { childList: true });"))
        assertTrue(WEB_HIDE_PREV_NEXT_VIDEO_SCRIPT.contains("if (add()) observer.disconnect();"))
    }

    @Test
    fun theCssHidesOnlyThePreviousAndNextVideoButtons() {
        assertEquals(1, YOUTUBE_PREV_NEXT_VIDEO_CSS.lines().size)
        listOf(
            ".player-middle-controls-prev-next-button",
            ".player-controls-middle-core-buttons > button[aria-label='Previous video']",
            ".player-controls-middle-core-buttons > button[aria-label='Next video']",
            ".ytp-prev-button",
            ".ytp-next-button",
        ).forEach { assertTrue(it, YOUTUBE_PREV_NEXT_VIDEO_CSS.contains(it)) }
        assertTrue(YOUTUBE_PREV_NEXT_VIDEO_CSS.endsWith("{ display: none !important; }"))
        listOf(
            ".ytp-play-button",
            ".ytp-progress-bar",
            ".ytp-subtitles-button",
            ".ytp-settings-button",
            ".ytp-fullscreen-button",
        ).forEach { assertFalse(it, YOUTUBE_PREV_NEXT_VIDEO_CSS.contains(it)) }
    }
}
