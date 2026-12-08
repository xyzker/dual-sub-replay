package com.kienhoang.dualsubreplay.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.kienhoang.dualsubreplay.data.AnalyzedToken
import com.kienhoang.dualsubreplay.data.LearningWordSelection
import com.kienhoang.dualsubreplay.data.PartOfSpeech
import com.kienhoang.dualsubreplay.data.SubtitleSegment
import com.kienhoang.dualsubreplay.translation.DictionaryEntry
import com.kienhoang.dualsubreplay.translation.DictionaryExample
import com.kienhoang.dualsubreplay.translation.DictionaryMeaning
import com.kienhoang.dualsubreplay.ui.theme.DualSubTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** Offline evidence for the English → Chinese dictionary card (2026-12-08); no network. */
class WordCardDictionaryUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val preferences = studyPreferences(InstrumentationRegistry.getInstrumentation().targetContext)

    @After
    fun clearSettings() {
        preferences
            .edit()
            .remove(MEANING_IN_CONTEXT_PREFERENCE)
            .remove(MEANING_ORDER_PREFERENCE)
            .commit()
    }

    @Test
    fun showsPartsOfSpeechExamplesAndIpaWithoutAskingTranslation() {
        val segment = SubtitleSegment(1, 1_000, 4_000, "Plants are the ultimate source.")
        val selection =
            LearningWordSelection(
                token = AnalyzedToken("ultimate", 14, 22, PartOfSpeech.ADJECTIVE),
                wordLanguage = "en",
                meaningLanguage = "zh",
                videoId = "video",
                segment = segment,
                translated = false,
            )
        val entry =
            DictionaryEntry(
                word = "ultimate",
                ipaUs = "/ˈʌltɪmət/",
                meanings =
                    listOf(
                        DictionaryMeaning("adj.", listOf("最终的，最后的", "极限的")),
                        DictionaryMeaning("n.", listOf("最终的事物")),
                    ),
                examples =
                    listOf(
                        DictionaryExample(
                            english = "Plants are the ultimate source.",
                            highlight = "ultimate",
                            chinese = "植物是最终来源。",
                        ),
                    ),
            )
        composeRule.setContent {
            DualSubTheme {
                WordLearningDialog(
                    selection = selection,
                    autoPronounce = false,
                    onTranslateWord = { error("the rich dictionary must not ask for a translation") },
                    onSave = { _, _ -> },
                    onSpeak = {},
                    speechMessage = null,
                    onDismiss = {},
                    onMeaningInContext = { ContextMeaning.None },
                    onDictionary = { entry },
                )
            }
        }
        composeRule.onNodeWithTag("dictionary_card").assertIsDisplayed()
        composeRule.onNodeWithText("ultimate").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_ipa").assertIsDisplayed()
        composeRule.onNodeWithText("/ˈʌltɪmət/").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_meaning_0").assertIsDisplayed()
        composeRule.onAllNodesWithTag("dictionary_pos").assertCountEquals(2)
        composeRule.onNodeWithText("最终的，最后的；极限的").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_examples").assertIsDisplayed()
        composeRule.onNodeWithTag("dictionary_example_0").assertIsDisplayed()
        composeRule.onNodeWithText("植物是最终来源。").assertIsDisplayed()
        composeRule.waitForIdle()
        saveUiEvidence("word-card-youdao")
    }
}
