package com.drliki.MusicLi.data.canvas

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

internal const val CANVAS_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private val releaseTags = setOf(
    "remaster", "remastered", "live", "mix", "edit", "version", "mono", "stereo",
    "deluxe", "bonus", "anniversary", "acoustic", "instrumental", "radio", "single",
    "album", "remix", "dub", "demo", "explicit", "clean", "reissue", "expanded",
    "original",
)
private val creditTokens = setOf("feat", "ft", "featuring", "with")
private val accentMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
private val symbolStripRegex = Regex("[^\\p{L}\\p{M}\\p{N}\\s]")
private val filmCreditRegex = Regex("""\s*[(\[]from\b[^)\]]*[)\]]?|\s+-\s+from\b.*$""", RegexOption.IGNORE_CASE)
private val spaceCollapseRegex = Regex("\\s+")
private val titleNoiseRegex = Regex(
    """\((?:from|official|lyric|video|audio|music video|visuali[sz]er|hd|4k)[^)]*\)|\[[^]]*]|""" +
        """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
    RegexOption.IGNORE_CASE,
)
private val artistSplitRegex = Regex(
    """(?:\s*,\s*|\s*&\s*|\s+×\s+|\s+x\s+|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)""",
    RegexOption.IGNORE_CASE,
)

enum class CanvasSource {
    APPLE,
    SPOTIFY,
}

@Immutable
data class CanvasArtwork(
    val url: String,
    val fallbackUrl: String? = null,
    val tallUrl: String? = null,
    val wideUrl: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val source: CanvasSource = CanvasSource.APPLE,
) {
    /** Selects the best stream URL for the active Now Playing layout. */
    fun urlForLayout(preferTall: Boolean): String =
        if (preferTall) {
            tallUrl?.takeIf { it.isNotBlank() } ?: url
        } else {
            url
        }

    /** Matches title and credited artists (album ignored so singles match parent albums). */
    fun matches(wantTitle: String, wantArtist: String): Boolean {
        if (!title.isNullOrBlank() && wantTitle.isNotBlank() && !sameRecordingTitle(title, wantTitle)) {
            return false
        }
        if (!artist.isNullOrBlank() && wantArtist.isNotBlank() && !sameCreditedArtists(wantArtist, artist)) {
            return false
        }
        return true
    }
}

internal fun String.normalizeForMatch(): String {
    val decomposed = Normalizer.normalize(this, Normalizer.Form.NFD)
    val stripped = accentMarksRegex.replace(decomposed, "").lowercase(Locale.ROOT)
    return spaceCollapseRegex.replace(symbolStripRegex.replace(stripped, " "), " ").trim()
}

internal fun stripCanvasNoise(raw: String): String {
    val cleaned = raw
        .replace(titleNoiseRegex, " ")
        .substringBefore(" | ")
        .replace(spaceCollapseRegex, " ")
        .trim()
    return cleaned.ifEmpty { raw.trim() }
}

internal fun splitCanvasArtists(raw: String): List<String> =
    raw.split(artistSplitRegex)
        .mapNotNull { part -> part.normalizeForMatch().takeIf { it.isNotEmpty() } }

internal fun canvasHttpGet(
    client: OkHttpClient,
    url: String,
    headers: Map<String, String> = emptyMap(),
): String? {
    val builder = Request.Builder().url(url).header("User-Agent", CANVAS_UA)
    headers.forEach { (key, value) -> builder.header(key, value) }
    return try {
        client.newCall(builder.build()).execute().use { res ->
            if (res.isSuccessful) res.body.string() else null
        }
    } catch (ex: Exception) {
        Timber.d(ex, "Canvas GET failed: %s", url)
        null
    }
}

internal fun sameRecordingTitle(candidateRaw: String, wantedRaw: String): Boolean {
    val candClean = stripFilmCredit(candidateRaw).normalizeForMatch()
    val wantClean = stripFilmCredit(wantedRaw).normalizeForMatch()
    if (candClean.isEmpty() || wantClean.isEmpty()) return false
    if (candClean == wantClean) return true

    val candCore = stripReleaseTags(candClean)
    val wantCore = stripReleaseTags(wantClean)
    if (candCore.isNotEmpty() && candCore == wantCore) return true

    // Reject karaoke/live/instrumental/remix mismatches unless the wanted title also asks for them.
    val mustMatchQualifiers = setOf("karaoke", "live", "remix", "instrumental", "acoustic", "slowed", "reverb")
    val candWords = candClean.split(' ').toSet()
    val wantWords = wantClean.split(' ').toSet()
    for (q in mustMatchQualifiers) {
        if ((q in candWords) != (q in wantWords)) return false
    }

    return candCore.isNotEmpty() && wantCore.isNotEmpty() &&
        (candCore.startsWith("$wantCore ") || wantCore.startsWith("$candCore "))
}

private fun sameCreditedArtists(wantedRaw: String, actualRaw: String): Boolean {
    val wantedList = splitCanvasArtists(wantedRaw)
    val actualList = splitCanvasArtists(actualRaw)
    if (wantedList.isEmpty() || actualList.isEmpty()) return false
    return wantedList.any { expected ->
        actualList.any { candidate ->
            candidate == expected || candidate.contains(expected) || expected.contains(candidate)
        }
    }
}

private fun stripFilmCredit(raw: String): String =
    filmCreditRegex.replace(raw, " ").replace(spaceCollapseRegex, " ").trim()

private fun stripReleaseTags(normalized: String): String =
    normalized.split(' ')
        .filter { it.isNotEmpty() && it !in releaseTags && it !in creditTokens }
        .joinToString(" ")
