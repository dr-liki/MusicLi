package com.drliki.MusicLi.data.network.lyrics.providers

import com.drliki.MusicLi.data.model.BackgroundVocals
import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.SyncedLine
import com.drliki.MusicLi.data.model.SyncedWord
import com.drliki.MusicLi.data.video.SyncedVideoRepository
import com.drliki.MusicLi.utils.LyricsUtils
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import kotlin.math.roundToInt

@Serializable
internal data class LastWaveLyricsResponse(
    val durationMs: Long = 0L,
    val lines: List<LastWaveLyricsLine> = emptyList(),
)

@Serializable
internal data class LastWaveLyricsLine(
    val start: Long = 0L,
    val end: Long? = null,
    val text: String = "",
    val isBg: Boolean = false,
    val vocalist: String? = null,
    val romanized: String? = null,
    val words: List<LastWaveLyricsWord> = emptyList(),
)

@Serializable
internal data class LastWaveLyricsWord(
    val text: String = "",
    val start: Long = 0L,
    val end: Long? = null,
)

@Singleton
class LastWaveLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val syncedVideoRepository: SyncedVideoRepository? = null,
) : LyricsProvider {

    override val id: LyricsProviderId = LyricsProviderId.LASTWAVE

    override suspend fun search(
        title: String,
        artist: String?,
        album: String?,
        durationMs: Long?,
    ): List<LyricsProviderCandidate> {
        val cleanTitle = title.trim()
        val cleanArtist = artist?.trim().orEmpty()
        val videoId = syncedVideoRepository
            ?.takeIf { cleanTitle.isNotBlank() }
            ?.savedVideoOverride(cleanTitle, cleanArtist)
            ?.takeIf { it.isNotBlank() }

        if ((cleanTitle.isBlank() || cleanArtist.isBlank()) && videoId == null) {
            return emptyList()
        }

        val durationSeconds = durationMs
            ?.takeIf { it > 0L }
            ?.let { (it / 1000.0).roundToInt().takeIf { sec -> sec > 0 } }

        val url = ENDPOINT_URL.toHttpUrl().newBuilder().apply {
            cleanTitle.takeIf { it.isNotBlank() }?.let { addQueryParameter("title", it) }
            cleanArtist.takeIf { it.isNotBlank() }?.let { addQueryParameter("artist", it) }
            album?.trim()?.takeIf { it.isNotBlank() }?.let { addQueryParameter("album", it) }
            durationSeconds?.let { addQueryParameter("duration", it.toString()) }
            videoId?.let { addQueryParameter("yt_id", it) }
        }.build().toString()

        val body = ProviderHttpClient.getText(
            okHttpClient = okHttpClient,
            url = url,
            headers = mapOf("Accept" to "application/json"),
            timeoutMs = 4_500L,
        ) ?: return emptyList()

        val parsed = parseResponsePayload(body) ?: return emptyList()
        val (lyrics, rawLrc, hasWordSync, durationSec) = parsed

        return listOf(
            LyricsProviderCandidate(
                externalId = "${cleanArtist.lowercase()}:${cleanTitle.lowercase()}:${durationSeconds ?: 0}",
                providerId = id,
                title = cleanTitle,
                artistName = cleanArtist,
                albumName = album.orEmpty(),
                durationSec = durationSec,
                rawLyrics = rawLrc,
                hasSyncedContent = true,
                hasWordSync = hasWordSync,
                attributionUrl = id.attributionUrl,
                isMetadataVerified = false,
                preParsedLyrics = lyrics,
            )
        )
    }

    internal data class ParsedLastWaveLyrics(
        val lyrics: Lyrics,
        val rawEnhancedLrc: String,
        val hasWordSync: Boolean,
        val durationSec: Double?,
    )

    companion object {
        private const val ENDPOINT_URL = "https://clashgram.org/v1/lyrics"
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        internal fun parseResponsePayload(body: String): ParsedLastWaveLyrics? {
            val response = runCatching {
                json.decodeFromString<LastWaveLyricsResponse>(body)
            }.getOrNull() ?: return null

            val sortedEntries = response.lines.sortedBy { it.start }
            if (sortedEntries.isEmpty()) return null

            val syncedLines = mutableListOf<SyncedLine>()
            sortedEntries.forEachIndexed { index, entry ->
                val lineText = entry.text.trim()
                if (lineText.isBlank()) return@forEachIndexed

                val nextStart = sortedEntries.asSequence()
                    .drop(index + 1)
                    .firstOrNull { it.start > entry.start }
                    ?.start
                val lineEnd = entry.end ?: nextStart ?: response.durationMs.takeIf { it > entry.start }
                val timedWords = buildSyncedWords(entry, lineEnd)
                val romanization = entry.romanized?.trim()?.takeIf { it.isNotEmpty() }

                if (entry.isBg) {
                    val bg = BackgroundVocals(text = lineText, words = timedWords)
                    val prev = syncedLines.lastOrNull()
                    if (prev != null && kotlin.math.abs(prev.time - entry.start.toInt()) <= 250 && prev.background == null && prev.line.isNotBlank()) {
                        syncedLines[syncedLines.lastIndex] = prev.copy(background = bg)
                    } else {
                        syncedLines += SyncedLine(
                            time = entry.start.toInt(),
                            line = "",
                            romanization = romanization,
                            background = bg,
                        )
                    }
                } else {
                    val voice = when {
                        entry.vocalist.equals("v2", ignoreCase = true) -> 2
                        entry.vocalist.equals("v1", ignoreCase = true) -> 1
                        else -> entry.vocalist?.removePrefix("v")?.removePrefix("V")?.toIntOrNull()
                    }
                    syncedLines += SyncedLine(
                        time = entry.start.toInt(),
                        line = lineText,
                        words = timedWords,
                        romanization = romanization,
                        voice = voice,
                    )
                }
            }

            if (syncedLines.isEmpty()) return null

            val hasWordSync = syncedLines.any { !it.words.isNullOrEmpty() || !it.background?.words.isNullOrEmpty() }
            val plainLines = syncedLines.map { line ->
                buildString {
                    append(line.line.ifBlank { line.background?.text.orEmpty() })
                    if (!line.romanization.isNullOrBlank()) append('\n').append(line.romanization)
                }
            }
            val rawEnhancedLrc = LyricsUtils.toEnhancedLrc(syncedLines, includeWordTimings = hasWordSync)
            val lyrics = Lyrics(
                plain = plainLines,
                synced = syncedLines,
                areFromRemote = true,
                providerId = LyricsProviderId.LASTWAVE.name,
                providerLabel = LyricsProviderId.LASTWAVE.displayName,
                attributionUrl = LyricsProviderId.LASTWAVE.attributionUrl,
            )

            return ParsedLastWaveLyrics(
                lyrics = lyrics,
                rawEnhancedLrc = rawEnhancedLrc,
                hasWordSync = hasWordSync,
                durationSec = response.durationMs.takeIf { it > 0L }?.div(1000.0),
            )
        }

        private fun buildSyncedWords(entry: LastWaveLyricsLine, lineEndMs: Long?): List<SyncedWord>? {
            val pieces = entry.words.withIndex().filter { it.value.text.isNotBlank() }
            if (pieces.isEmpty()) return null

            var textCursor = 0
            return pieces.mapIndexed { wordIndex, piece ->
                val word = piece.value
                val trimmed = word.text.trim()
                val textStart = entry.text.indexOf(trimmed, textCursor)
                val separated = if (textStart >= 0) {
                    entry.text.substring(textCursor, textStart).any { it.isWhitespace() }
                } else {
                    word.text.first().isWhitespace() || pieces.getOrNull(wordIndex - 1)?.let { prev ->
                        entry.words.subList(prev.index, piece.index)
                            .any { it.text.lastOrNull()?.isWhitespace() == true }
                    } == true
                }
                if (textStart >= 0) {
                    textCursor = textStart + trimmed.length
                }
                val endMs = word.end
                    ?: pieces.getOrNull(wordIndex + 1)?.value?.start
                    ?: lineEndMs
                SyncedWord(
                    time = word.start.toInt(),
                    word = trimmed,
                    startsNewWord = wordIndex == 0 || separated,
                    endTime = endMs?.toInt()?.takeIf { it > word.start.toInt() },
                )
            }
        }
    }
}
