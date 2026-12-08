package com.kienhoang.dualsubreplay.translation

import com.kienhoang.dualsubreplay.data.isEnglishLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/*
 * Recorded dictionary audio for English words, as youtube-language-reactor plays it (owner pick
 * 2026-12-08): Youdao's dictvoice first, then the Free Dictionary API's US recording, then the
 * app's existing Google voice and the phone's voice. Youdao is asked first because it answered
 * reliably when checked (2026-12-08) while dictionaryapi.dev's media host answered with HTML; the
 * second source is a fallback, not a dependency. Only English text is sent, only when the learner
 * asks to hear it, and only while the app uses its online voice.
 */

/** A spoken word is a few KiB; anything far larger is not speech. */
internal const val MAX_DICTIONARY_AUDIO_BYTES = 512 * 1024

/** A Youdao voice answer for a sentence is still small; the length is capped separately. */
private const val MAX_DICTIONARY_API_ENTRY_BYTES = 512 * 1024

private const val YOUDAO_VOICE_API = "https://dict.youdao.com/dictvoice"
private const val DICTIONARY_API_ENTRIES = "https://api.dictionaryapi.dev/api/v2/entries/en/"
private const val DICTIONARY_API_HOST = "api.dictionaryapi.dev"

/** Youdao reads a sentence, but not an essay; longer text goes to Google or the phone. */
internal const val MAX_YOUDAO_SPEECH_CHARS = 300

private const val DICTIONARY_AUDIO_TIMEOUT_MS = 6_000L
private const val DICTIONARY_AUDIO_REST_MS = 120_000L

/** Youdao's US recording (`type=2`); its UK recording is `type=1`. */
internal fun youdaoVoiceUrl(text: String): HttpUrl =
    YOUDAO_VOICE_API
        .toHttpUrl()
        .newBuilder()
        .addQueryParameter("audio", text.trim())
        .addQueryParameter("type", "2")
        .build()

internal fun dictionaryApiEntryUrl(word: String): HttpUrl =
    DICTIONARY_API_ENTRIES
        .toHttpUrl()
        .newBuilder()
        .addPathSegment(word.trim())
        .build()

/**
 * The US recording in a Free Dictionary API reply, or null. Only `api.dictionaryapi.dev` is
 * accepted, so a reply cannot move the request to another host; a UK-only entry returns null
 * rather than reading the word in the wrong accent.
 */
internal fun dictionaryApiUsAudioUrl(raw: String): String? {
    val entries =
        try {
            JSONArray(raw)
        } catch (_: Exception) {
            return null
        }
    val phonetics = entries.optJSONObject(0)?.optJSONArray("phonetics") ?: return null
    for (index in 0 until phonetics.length()) {
        val audio =
            phonetics
                .optJSONObject(index)
                ?.optString("audio")
                ?.trim()
                .orEmpty()
        if (audio.isEmpty()) continue
        val lower = audio.lowercase(Locale.ROOT)
        if (!lower.contains("-us") && !lower.contains("_us")) continue
        val url =
            when {
                audio.startsWith("//") -> "https:$audio"
                audio.startsWith("/") -> "https://$DICTIONARY_API_HOST$audio"
                else -> audio
            }.toHttpUrlOrNull() ?: continue
        if (url.scheme != "https" || url.host != DICTIONARY_API_HOST) continue
        return url.toString()
    }
    return null
}

/** A phrase or sentence cannot be looked up in the single-word dictionary API. */
private fun isSingleDictionaryWord(text: String): Boolean = text.isNotBlank() && text.none(Char::isWhitespace) && text.any(Char::isLetter)

/**
 * Fetches recorded pronunciation into [file]. It never throws and never blocks the word card:
 * false means Google's voice or the phone's voice should speak instead.
 */
internal class DictionarySpeech(
    private val client: OkHttpClient = defaultSpeechClient(),
) {
    @Volatile private var restUntil = 0L

    suspend fun record(
        text: String,
        language: String,
        file: File,
    ): Boolean {
        if (!isEnglishLanguage(language) || text.isBlank()) return false
        if (System.currentTimeMillis() < restUntil) return false
        val spoken = text.trim()
        if (spoken.length > MAX_YOUDAO_SPEECH_CHARS) {
            // Its voice reads short text; a long line is left to Google or the phone.
            return false
        }
        if (recordYoudao(spoken, file)) return true
        if (isSingleDictionaryWord(spoken) && recordDictionaryApi(spoken, file)) return true
        restUntil = System.currentTimeMillis() + DICTIONARY_AUDIO_REST_MS
        return false
    }

    private suspend fun recordYoudao(
        text: String,
        file: File,
    ): Boolean {
        val bytes =
            download(
                Request
                    .Builder()
                    .url(youdaoVoiceUrl(text))
                    .get()
                    .build(),
                MAX_DICTIONARY_AUDIO_BYTES,
            ) ?: return false
        if (!looksLikeMp3(bytes)) return false
        return write(file, bytes)
    }

    private suspend fun recordDictionaryApi(
        word: String,
        file: File,
    ): Boolean {
        val entry =
            download(
                Request
                    .Builder()
                    .url(dictionaryApiEntryUrl(word))
                    .get()
                    .build(),
                MAX_DICTIONARY_API_ENTRY_BYTES,
            ) ?: return false
        val audioUrl = dictionaryApiUsAudioUrl(entry.toString(Charsets.UTF_8)) ?: return false
        val url = audioUrl.toHttpUrlOrNull() ?: return false
        val bytes =
            download(
                Request
                    .Builder()
                    .url(url)
                    .get()
                    .build(),
                MAX_DICTIONARY_AUDIO_BYTES,
            ) ?: return false
        if (!looksLikeMp3(bytes)) return false
        return write(file, bytes)
    }

    private suspend fun download(
        request: Request,
        maxBytes: Int,
    ): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body
                    if (body.contentLength() > maxBytes) return@use null
                    body.byteStream().use { readDictionaryBytes(it, maxBytes) }
                }
            } catch (_: IOException) {
                null
            } catch (_: Exception) {
                null
            }
        }

    private suspend fun write(
        file: File,
        bytes: ByteArray,
    ): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
                file.length() > 0
            }.getOrDefault(false)
        }
}

private fun defaultSpeechClient(): OkHttpClient =
    OkHttpClient
        .Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(DICTIONARY_AUDIO_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        // Only the two named hosts are written to; a redirect must not take the word elsewhere.
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

/** Reads at most [maxBytes]; null when the answer is larger. */
private fun readDictionaryBytes(
    input: InputStream,
    maxBytes: Int,
): ByteArray? {
    val output = java.io.ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue
        if (total + read > maxBytes) return null
        output.write(buffer, 0, read)
        total += read
    }
    return output.toByteArray()
}
