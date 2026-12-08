package com.kienhoang.dualsubreplay.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The tap bar reads a word's languages as the word card does (2026-12-08). */
class QuickDictionaryLanguagesTest {
    @Test
    fun anOriginalLineUsesTheSourceAndTheTranslationLanguage() {
        assertEquals("en" to "zh", quickDictionaryLanguages(translated = false, lineLanguage = null, source = "en", target = "zh"))
    }

    @Test
    fun aTranslatedLineIsReadInTheTranslationLanguage() {
        assertEquals("zh" to "en", quickDictionaryLanguages(translated = true, lineLanguage = null, source = "en", target = "zh"))
    }

    @Test
    fun aThirdLineKeepsItsOwnLanguage() {
        assertEquals("ja" to "zh", quickDictionaryLanguages(translated = false, lineLanguage = "ja", source = "en", target = "zh"))
    }
}
