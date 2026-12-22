package com.drliki.MusicLi.data.metadata

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

enum class OnlineTagProvider(val displayName: String) {
    ITUNES("iTunes"),
    JIOSAAVN("JioSaavn"),
    MUSICBRAINZ("MusicBrainz"),
    DEEZER("Deezer"),
}

@Immutable
data class OnlineTagCandidate(
    val id: String,
    val provider: OnlineTagProvider,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val composer: String = "",
    val genre: String = "",
    val language: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val artworkFallbackUrl: String? = null,
    val previewThumbUrl: String? = null,
    val disambiguation: String? = null,
    val matchScore: Int = 0,
)

data class OnlineTagSearchResult(
    val candidates: List<OnlineTagCandidate>,
    val providerErrors: Map<OnlineTagProvider, String> = emptyMap(),
)

/**
 * Pure matching/scoring helpers shared across all online metadata providers and unit tests.
 */
object OnlineTagMatcher {
    private val accentRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonWordRegex = Regex("[^\\p{L}\\p{M}\\p{N}\\s]")
    private val multiSpaceRegex = Regex("\\s+")
    private val noiseParenRegex = Regex(
        """\s*[\(\[](?:from|official|lyric|lyrical|video|audio|music video|visuali[sz]er|hd|4k|8k|hq)[^\)\]]*[\)\]]""",
        RegexOption.IGNORE_CASE,
    )

    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        val stripped = accentRegex.replace(decomposed, "").lowercase(Locale.ROOT)
        return multiSpaceRegex.replace(nonWordRegex.replace(stripped, " "), " ").trim()
    }

    fun stripNoise(value: String): String =
        multiSpaceRegex.replace(noiseParenRegex.replace(value, " "), " ").trim().ifEmpty { value.trim() }

    fun toTitleCase(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return trimmed
            .split(multiSpaceRegex)
            .joinToString(" ") { word ->
                word.lowercase(Locale.ROOT).replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
    }

    fun computeScore(
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
        candidateTitle: String,
        candidateArtist: String,
        candidateAlbum: String?,
        candidateDurationMs: Long?,
        hasArtwork: Boolean,
        hasGenre: Boolean,
        hasYear: Boolean,
    ): Int {
        val expTitle = normalize(stripNoise(expectedTitle))
        val candTitle = normalize(stripNoise(candidateTitle))
        val expArtist = normalize(expectedArtist)
        val candArtist = normalize(candidateArtist)
        val expAlbum = normalize(expectedAlbum.orEmpty())
        val candAlbum = normalize(candidateAlbum.orEmpty())

        var score = 0
        score += when {
            expTitle.isNotEmpty() && candTitle == expTitle -> 42
            expTitle.isNotEmpty() && (candTitle.contains(expTitle) || expTitle.contains(candTitle)) -> 26
            else -> tokenOverlapScore(expTitle, candTitle, max = 20)
        }

        score += when {
            expArtist.isNotEmpty() && candArtist == expArtist -> 28
            expArtist.isNotEmpty() && (candArtist.contains(expArtist) || expArtist.contains(candArtist)) -> 18
            else -> tokenOverlapScore(expArtist, candArtist, max = 14)
        }

        if (expAlbum.isNotEmpty() && candAlbum.isNotEmpty() && expAlbum != "unknown album") {
            score += if (candAlbum == expAlbum) 8 else if (candAlbum.contains(expAlbum)) 4 else 0
        }

        if (expectedDurationMs != null && expectedDurationMs > 0L && candidateDurationMs != null && candidateDurationMs > 0L) {
            val delta = abs(expectedDurationMs - candidateDurationMs)
            score += when {
                delta <= 2_000L -> 16
                delta <= 5_000L -> 10
                delta <= 12_000L -> 4
                delta >= 45_000L -> -14
                delta >= 20_000L -> -6
                else -> 0
            }
        }

        // Light quality tie-breakers so rich entries float above sparse duplicates.
        if (hasArtwork) score += 3
        if (hasGenre) score += 2
        if (hasYear) score += 2

        val loweredTitle = candidateTitle.lowercase(Locale.ROOT)
        val loweredExpected = expectedTitle.lowercase(Locale.ROOT)
        if ("karaoke" in loweredTitle && "karaoke" !in loweredExpected) score -= 35
        if ("instrumental" in loweredTitle && "instrumental" !in loweredExpected) score -= 20
        if ("tribute" in loweredTitle && "tribute" !in loweredExpected) score -= 20
        if ("ringtone" in loweredTitle && "ringtone" !in loweredExpected) score -= 30

        return score.coerceIn(0, 100)
    }

    /**
     * Resolves the genre value to apply when [candidate] is selected.
     *
     * When [languageAsGenre] is ON, returns the candidate's Title-Cased language if present,
     * otherwise borrows a language from a matching candidate (e.g. JioSaavn) in [allCandidates],
     * falling back to [candidate.genre] only when no language is found.
     */
    fun resolveEffectiveGenre(
        candidate: OnlineTagCandidate,
        allCandidates: List<OnlineTagCandidate>,
        languageAsGenre: Boolean,
    ): String {
        if (!languageAsGenre) return candidate.genre.trim()

        toTitleCase(candidate.language)?.let { return it }

        val targetTitle = normalize(stripNoise(candidate.title))
        val targetArtist = normalize(candidate.artist)
        val borrowedLanguage = allCandidates
            .asSequence()
            .filter { it !== candidate && !it.language.isNullOrBlank() }
            .filter { other ->
                val sameTitle = normalize(stripNoise(other.title)) == targetTitle && targetTitle.isNotEmpty()
                if (!sameTitle) return@filter false
                val otherArtist = normalize(other.artist)
                val artistMatch = targetArtist.isEmpty() || otherArtist.isEmpty() ||
                    otherArtist.contains(targetArtist) || targetArtist.contains(otherArtist) ||
                    tokenOverlapScore(targetArtist, otherArtist, max = 10) >= 4
                val durationClose = if (candidate.durationMs != null && other.durationMs != null) {
                    abs(candidate.durationMs - other.durationMs) <= 10_000L
                } else {
                    true
                }
                artistMatch && durationClose
            }
            .sortedByDescending { it.matchScore }
            .firstOrNull()
            ?.language

        return toTitleCase(borrowedLanguage) ?: candidate.genre.trim()
    }

    private fun tokenOverlapScore(expected: String, candidate: String, max: Int): Int {
        if (expected.isEmpty() || candidate.isEmpty()) return 0
        val expTokens = expected.split(' ').filter { it.length >= 2 }.toSet()
        val candTokens = candidate.split(' ').filter { it.length >= 2 }.toSet()
        if (expTokens.isEmpty() || candTokens.isEmpty()) return 0
        val matches = expTokens.count { it in candTokens }
        return ((matches.toFloat() / expTokens.size.toFloat()) * max).toInt()
    }
}
