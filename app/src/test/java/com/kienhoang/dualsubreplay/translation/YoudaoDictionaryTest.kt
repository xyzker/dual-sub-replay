package com.kienhoang.dualsubreplay.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoudaoDictionaryTest {
    @Test
    fun parsesMeaningsByPartOfSpeechAndUsIpa() {
        val entry =
            parseYoudaoEntry(
                """
                {"input":"ultimate","ec":{"word":[{"return-phrase":"ultimate","usphone":"ˈʌltɪmət","trs":[
                  {"tr":[{"l":{"i":["adj. 最终的，最后的；极限的"]}}]},
                  {"tr":[{"l":{"i":["n. 最终的事物；顶点"]}}]},
                  {"tr":[{"l":{"i":["v. 结束"]}}]}
                ]}]}}
                """.trimIndent(),
            )
        requireNotNull(entry)
        assertEquals("ultimate", entry.word)
        assertEquals("/ˈʌltɪmət/", entry.ipaUs)
        assertEquals(listOf("adj.", "n.", "v."), entry.meanings.map { it.partOfSpeech })
        assertEquals(listOf("最终的，最后的", "极限的"), entry.meanings[0].meanings)
        assertEquals(listOf("最终的事物", "顶点"), entry.meanings[1].meanings)
        assertEquals("adj. 最终的，最后的；极限的\nn. 最终的事物；顶点\nv. 结束", entry.summary())
    }

    @Test
    fun keepsSemicolonsInsideBracketsButSplitsTheOthers() {
        assertEquals(
            listOf("最终的，最后的", "最根本的（a；b）", "极限的"),
            splitDictionaryMeanings("最终的，最后的；最根本的（a；b）；极限的"),
        )
    }

    @Test
    fun anUnknownPrefixIsPartOfTheMeaningNotAPartOfSpeech() {
        val (partOfSpeech, meanings) = parseDictionaryMeaningLine("<美> 极限飞盘；最终的")!!
        assertEquals("", partOfSpeech)
        assertEquals(listOf("<美> 极限飞盘", "最终的"), meanings)
    }

    @Test
    fun parsesAtMostTwoHighlightedBilingualExamples() {
        val entry =
            parseYoudaoEntry(
                """
                {"ec":{"word":[{"return-phrase":"ultimate","trs":[{"tr":[{"l":{"i":["adj. 最终的"]}}]}]}]},
                 "blng_sents_part":{"sentence-pair":[
                   {"sentence":"Plants are the ultimate source.","sentence-eng":"Plants are the <b>ultimate</b> source.","sentence-translation":"植物是最终来源。"},
                   {"sentence":"Our ultimate goal must be it.","sentence-eng":"Our <b>ultimate</b> goal must be it.","sentence-translation":"我们的最终目标必须是它。"},
                   {"sentence":"A third one.","sentence-eng":"A <b>third</b> one.","sentence-translation":"第三个。"}
                 ]}}
                """.trimIndent(),
            )
        requireNotNull(entry)
        assertEquals(2, entry.examples.size)
        assertEquals("Plants are the ultimate source.", entry.examples[0].english)
        assertEquals("ultimate", entry.examples[0].highlight)
        assertEquals("植物是最终来源。", entry.examples[0].chinese)
    }

    @Test
    fun aPhraseWithoutAWordEntryUsesItsWebTranslation() {
        val entry =
            parseYoudaoEntry(
                """
                {"input":"take off","web_trans":{"web-translation":[{"key":"take off","trans":[
                  {"value":"起飞"},{"value":"脱下"},{"value":"起飞"}
                ]}]}}
                """.trimIndent(),
            )
        requireNotNull(entry)
        assertEquals("take off", entry.word)
        assertNull(entry.ipaUs)
        assertEquals(1, entry.meanings.size)
        assertEquals("", entry.meanings[0].partOfSpeech)
        assertEquals(listOf("起飞", "脱下"), entry.meanings[0].meanings)
        assertTrue(entry.examples.isEmpty())
    }

    @Test
    fun aReplyWithoutMeaningsIsNoDictionaryEntry() {
        assertNull(parseYoudaoEntry("""{"ec":{"word":[{"return-phrase":"ultimate","usphone":"ˈʌltɪmət"}]}}"""))
        assertNull(parseYoudaoEntry("not json"))
    }

    @Test
    fun decodesTheDictionariesHtml() {
        assertEquals("cats & dogs", dictionaryPlainText("<b>cats</b> &amp; dogs"))
        assertEquals("/ˈkæts/", formatIpa("/ˈkæts/"))
    }

    @Test
    fun onlyEnglishToSimplifiedChineseGetsTheCard() {
        assertTrue(isEnglishToChineseDictionary("en", "zh"))
        assertTrue(isEnglishToChineseDictionary("en-US", "zh-CN"))
        assertTrue(isEnglishToChineseDictionary("en", "zh-Hans"))
        assertFalse(isEnglishToChineseDictionary("en", "zh-TW"))
        assertFalse(isEnglishToChineseDictionary("en", "zh-Hant"))
        assertFalse(isEnglishToChineseDictionary("es", "zh"))
        assertFalse(isEnglishToChineseDictionary("en", "ja"))
    }
}
