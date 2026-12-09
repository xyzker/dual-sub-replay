package com.kienhoang.dualsubreplay.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Owner report 2026-12-09: words saved in Practice did not get the warm subtitle underline when the
 * line used another inflection ("bursts" saved, "bursting" in the line). Saved cards are matched by
 * the same dictionary-form keys as known words; a phrase contributes each of its words.
 */
class SavedWordKeysTest {
    @Before
    fun loadEnglish() {
        assertTrue(EnglishMorphology.awaitReady())
    }

    @Test
    fun aSavedInflectionMatchesEveryFormInTheLine() {
        val keys = savedWordKeys("bursts", "en")
        assertEquals(listOf("burst"), keys)

        val line = LanguageAwareTokenizer.tokenize("The bubble bursts, and it keeps bursting.", "en")
        val marked = line.filter { knownWordKey(it) in keys }.map { it.text }
        assertEquals(listOf("bursts", "bursting"), marked)
    }

    @Test
    fun aSavedPhraseContributesEachOfItsWords() {
        assertEquals(listOf("take", "care"), savedWordKeys("take care", "en"))
    }

    @Test
    fun onlyCardsOfTheVideoLanguageAreKeys() {
        val words = listOf(savedWord("bursts", "en"), savedWord("走る", "ja"))
        assertEquals(setOf("burst"), learningWordKeys(words, "en"))
        assertEquals(emptySet<String>(), learningWordKeys(words, null))
    }

    @Test
    fun textWithoutAWordAddsNoKey() {
        assertTrue(savedWordKeys("...", "en").isEmpty())
    }

    private fun savedWord(
        word: String,
        language: String,
    ) = SavedWord(
        id = word,
        word = word,
        reading = null,
        wordLanguage = language,
        meaningLanguage = "zh",
        meaning = "",
        sentence = "",
        translatedSentence = null,
        videoId = null,
        startMs = 0,
        endMs = 0,
        translated = false,
    )
}
