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
    fun aSavedPhraseMarksAsAWholeOnly() {
        val words = listOf(savedWord("hit and miss", "en"), savedWord("on the fence", "en"))
        val patterns = learningWordPatterns(words, "en")
        assertEquals(listOf(listOf("hit", "and", "miss"), listOf("on", "the", "fence")), patterns)
        assertEquals(listOf("hit and miss"), markedTexts("So, it's very hit and miss.", patterns))
        assertEquals(listOf("on the fence"), markedTexts("I'm kind of on the fence about whether it's that", patterns))
        assertEquals(emptyList<String>(), markedTexts("And the answer is not here.", patterns))
    }

    @Test
    fun aSavedPhraseStillMatchesInflectedWords() {
        val patterns = learningWordPatterns(listOf(savedWord("take care", "en")), "en")
        assertEquals(listOf("takes care"), markedTexts("She takes care of it.", patterns))
    }

    @Test
    fun aKnownOrIgnoredWordDoesNotLeaveHalfAPhraseMarked() {
        val patterns = learningWordPatterns(listOf(savedWord("on the fence", "en")), "en")
        val line = "I am on the fence."
        assertEquals(listOf("on the fence"), markedTexts(line, patterns, known = setOf("fence")))
        assertEquals(emptyList<String>(), markedTexts(line, patterns, known = setOf("on", "the", "fence")))
        assertEquals(emptyList<String>(), markedTexts(line, patterns, ignored = setOf("the")))
    }

    private fun markedTexts(
        text: String,
        patterns: List<List<String>>,
        known: Set<String> = emptySet(),
        ignored: Set<String> = emptySet(),
    ): List<String> {
        val tokens = LanguageAwareTokenizer.tokenize(text, "en")
        return savedLearningRanges(tokens, patterns, known, ignored).map { text.substring(it.first, it.last + 1) }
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
