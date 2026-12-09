package com.kienhoang.dualsubreplay.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.platform.app.InstrumentationRegistry
import com.kienhoang.dualsubreplay.data.SubtitleSegment
import com.kienhoang.dualsubreplay.data.SubtitleStore
import com.kienhoang.dualsubreplay.ui.theme.DualSubTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * The transcript panel shows the whole video, not only the playing window (owner request
 * 2026-12-09), and each row shows its video time where the play button was.
 */
class TranscriptPanelUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "transcript-panel-test").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After
    fun cleanUp() {
        folder.deleteRecursively()
    }

    @Test
    fun thePanelScrollsTheWholeTranscriptAndEachRowShowsItsTime() =
        runBlocking {
            val rows =
                List(120) { index ->
                    SubtitleSegment(index.toLong(), index * 60_000L, index * 60_000L + 5_000, "Line ${index + 1} of the talk.")
                }
            val whole = WholeTranscript(SubtitleStore.create(folder, rows), { text -> "Dịch: $text" }, null)
            val access =
                WholeTranscriptAccess(
                    transcript = MutableStateFlow(whole),
                    exporter = TranscriptExporter(scope, context.contentResolver),
                    title = { "Talk" },
                )
            // The playing window holds only five rows around line 61, like the real ±1 minute window.
            val state =
                DualSubUiState(
                    activeVideoId = "abcdefghijk",
                    segments = rows.subList(58, 63),
                    currentIndex = 2,
                    playbackPaused = true,
                )
            composeRule.setContent {
                DualSubTheme {
                    CompositionLocalProvider(LocalWholeTranscript provides access) {
                        SubtitleTimeline(state, onReplay = {})
                    }
                }
            }

            // Opens at the playing line, which shows its video time instead of a play button.
            composeRule.onNodeWithText("Line 61 of the talk.").assertIsDisplayed()
            composeRule.onNodeWithText("1:00:00").assertIsDisplayed()

            // The whole track is in the list: the first line, two hours of rows away, is reachable.
            composeRule.onNodeWithTag("subtitle_timeline_list").performScrollToIndex(0)
            composeRule.onNodeWithText("Line 1 of the talk.").assertIsDisplayed()
            composeRule.onNodeWithText("0:00").assertIsDisplayed()
            // Rows outside the playing window translate once the list rests.
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithText("Dịch: Line 1 of the talk.").fetchSemanticsNodes().isNotEmpty()
            }
            saveUiEvidence("transcript-panel-whole-text-and-times")
        }
}
