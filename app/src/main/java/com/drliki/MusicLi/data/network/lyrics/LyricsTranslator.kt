package com.drliki.MusicLi.data.network.lyrics

import com.drliki.MusicLi.BuildConfig
import com.drliki.MusicLi.data.model.Lyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.util.Collections
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LyricsTranslator @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    private val cache: MutableMap<String, Lyrics> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Lyrics>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lyrics>?): Boolean =
                size > MAX_TRANSLATION_CACHE_ENTRIES
        }
    )

    fun clearCacheForSong(songId: String) {
        val prefix = "$songId|"
        synchronized(cache) {
            cache.keys.removeAll { it.startsWith(prefix) }
        }
    }

    fun clearAll() {
        cache.clear()
    }

    fun resolvedLanguageTag(targetSetting: String): String {
        val clean = targetSetting.trim()
        if (clean.isNotBlank() && !clean.equals("auto", ignoreCase = true)) {
            return clean
        }
        val sys = Locale.getDefault().language
        return if (sys.isNullOrBlank()) "en" else sys
    }

    suspend fun translateLyrics(
        songId: String,
        lyrics: Lyrics,
        targetLanguageSetting: String,
    ): Result<Lyrics> = withContext(Dispatchers.IO) {
        try {
            val targetLang = resolvedLanguageTag(targetLanguageSetting)
            val cacheKey = "$songId|$targetLang"
            cache[cacheKey]?.let { return@withContext Result.success(it) }

            val synced = lyrics.synced
            val plain = lyrics.plain
            if (!synced.isNullOrEmpty() || !plain.isNullOrEmpty()) {
                val updatedSynced = if (!synced.isNullOrEmpty()) {
                    val texts = synced.map { it.line }
                    val translated = translateLineBatch(texts, targetLang)
                    synced.mapIndexed { idx, line ->
                        val tr = translated.getOrNull(idx)?.takeIf {
                            it.isNotBlank() && !it.equals(line.line, ignoreCase = true)
                        }
                        line.copy(translation = tr ?: line.translation)
                    }
                } else {
                    synced
                }
                val updatedTranslations = if (!plain.isNullOrEmpty()) {
                    if (!updatedSynced.isNullOrEmpty() && plain.size == updatedSynced.size) {
                        updatedSynced.mapIndexed { idx, line ->
                            line.translation ?: lyrics.plainTranslations?.getOrNull(idx)
                        }
                    } else {
                        val translated = translateLineBatch(plain, targetLang)
                        plain.mapIndexed { idx, original ->
                            translated.getOrNull(idx)?.takeIf {
                                it.isNotBlank() && !it.equals(original, ignoreCase = true)
                            } ?: lyrics.plainTranslations?.getOrNull(idx)
                        }
                    }
                } else {
                    lyrics.plainTranslations
                }
                val result = lyrics.copy(
                    synced = updatedSynced,
                    plainTranslations = updatedTranslations
                )
                cache[cacheKey] = result
                return@withContext Result.success(result)
            }

            Result.failure(IllegalStateException("No lyric lines available to translate"))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun translateLineBatch(lines: List<String>, targetLang: String): List<String?> {
        if (lines.isEmpty()) return emptyList()
        val results = MutableList<String?>(lines.size) { null }
        val nonBlankIndices = lines.indices.filter { lines[it].isNotBlank() }
        if (nonBlankIndices.isEmpty()) return results

        // Chunk non-blank lines into ~1200-char payloads, falling back per-line if sentence splitting merges lines.
        var cursor = 0
        while (cursor < nonBlankIndices.size) {
            val batchIndices = mutableListOf<Int>()
            var chars = 0
            while (cursor < nonBlankIndices.size && batchIndices.size < 18) {
                val idx = nonBlankIndices[cursor]
                val len = lines[idx].length
                if (batchIndices.isNotEmpty() && chars + len > 1200) break
                batchIndices.add(idx)
                chars += len + 1
                cursor++
            }
            val joined = batchIndices.joinToString("\n") { lines[it].replace('\n', ' ') }
            val translatedText = requestTranslationWithRetry(joined, targetLang)
            val split = translatedText.split('\n').map(String::trim)
            if (split.size == batchIndices.size) {
                batchIndices.forEachIndexed { offset, lineIdx ->
                    results[lineIdx] = split[offset]
                }
            } else {
                batchIndices.forEach { lineIdx ->
                    results[lineIdx] = runCatching {
                        requestTranslationWithRetry(lines[lineIdx], targetLang).trim()
                    }.getOrElse { err ->
                        if (err is CancellationException) throw err
                        null
                    }
                }
            }
        }
        return results
    }

    private fun requestTranslationWithRetry(text: String, targetLang: String): String {
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                return requestTranslation(text, targetLang)
            } catch (ce: CancellationException) {
                throw ce
            } catch (io: IOException) {
                lastError = io
                if (attempt == 0) Thread.sleep(250L)
            }
        }
        throw lastError ?: IOException("Translation request failed")
    }

    private fun requestTranslation(text: String, targetLang: String): String {
        val url = "https://translate.googleapis.com/translate_a/single".toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", targetLang)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MusicLi/${BuildConfig.VERSION_NAME} (https://github.com/dr-liki/MusicLi)")
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Translation HTTP ${response.code}")
            }
            val body = response.body.string()
            return parseTranslationJson(body)
        }
    }

    companion object {
        private const val MAX_TRANSLATION_CACHE_ENTRIES = 64

        internal fun parseTranslationJson(body: String): String {
            val outer = JSONArray(body)
            val sentences = outer.optJSONArray(0) ?: return ""
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                val segment = sentences.optJSONArray(i)?.optString(0) ?: continue
                sb.append(segment)
            }
            return sb.toString()
        }
    }
}
