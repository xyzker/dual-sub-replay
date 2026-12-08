package com.kienhoang.dualsubreplay.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictionarySpeechTest {
    @Test
    fun buildsTheTwoAudioAddressesAndKeepsTheAccent() {
        val youdao = youdaoVoiceUrl("ultimate")
        assertEquals("dict.youdao.com", youdao.host)
        assertEquals("/dictvoice", youdao.encodedPath)
        assertEquals("ultimate", youdao.queryParameter("audio"))
        assertEquals("2", youdao.queryParameter("type"))

        val dictionaryApi = dictionaryApiEntryUrl("take off")
        assertEquals("api.dictionaryapi.dev", dictionaryApi.host)
        assertEquals("/api/v2/entries/en/take%20off", dictionaryApi.encodedPath)

        val us =
            dictionaryApiUsAudioUrl(
                """[{"phonetics":[{"audio":"https://api.dictionaryapi.dev/media/pronunciations/en/ultimate-uk.mp3"},{"audio":"https://api.dictionaryapi.dev/media/pronunciations/en/ultimate-us.mp3"}]}]""",
            )
        assertEquals("https://api.dictionaryapi.dev/media/pronunciations/en/ultimate-us.mp3", us)
        assertNull(
            dictionaryApiUsAudioUrl(
                """[{"phonetics":[{"audio":"https://api.dictionaryapi.dev/media/pronunciations/en/ultimate-uk.mp3"}]}]""",
            ),
        )
        assertNull(
            dictionaryApiUsAudioUrl(
                """[{"phonetics":[{"audio":"https://example.com/ultimate-us.mp3"}]}]""",
            ),
        )
        assertNull(dictionaryApiUsAudioUrl("not json"))
    }
}
