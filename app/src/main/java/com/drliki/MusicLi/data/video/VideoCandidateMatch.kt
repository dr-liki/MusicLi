package com.drliki.MusicLi.data.video

import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal const val MIN_VIDEO_CANDIDATE_SCORE = 60
private const val SAME_LENGTH_TOLERANCE_SECONDS = 20
private val OFFICIAL_VIDEO_MARKERS = setOf(
    "official music video", "official video", "music video", "official visualizer", "video song", "full video"
)
private const val MIN_ARTIST_WORD_LENGTH = 4

private val UNRELATED_UPLOAD_WORDS = setOf(
    "bgmi", "pubg", "freefire", "ff", "garena", "booyah", "codm", "game", "gameplay", "gaming",
    "gamer", "headshot", "1v1", "2v2", "4v4", "clutch", "lobby", "emote", "squad", "guild",
    "montage", "fragmovie", "fortnite", "minecraft", "valorant", "gta", "roblox", "playthrough",
    "walkthrough", "esports", "tournament", "roleplay", "machinima", "amv", "fmv",
    "edit", "edits", "capcut", "alight", "twixtor", "velocity", "preset", "fanmade",
    "status", "tiktok", "reels", "shorts", "meme",
)

private val UNRELATED_PHRASES = listOf(
    "free fire", "e sports", "custom room", "alight motion", "fan made",
    "whatsapp status", "full screen status", "attitude status", "booyah",
    "#freefire", "#ff", "#bgmi", "#pubg", "#gaming", "#gamer", "#edits", "#status",
)

/**
 * Returns true when a YouTube upload looks like an unrelated gaming, montage, or fan-edit clip
 * (unless the wanted song title itself contains that word).
 */
internal fun isUnrelatedVideoUpload(
    candidateTitle: String,
    candidateChannel: String,
    wantedTitle: String = "",
    descriptionSnippet: String = "",
): Boolean {
    val normalizedTitle = TextMatch.normalize(candidateTitle)
    val words = normalizedTitle.split(' ').toSet()
    val wantedNorm = TextMatch.normalize(wantedTitle)
    val wantedWords = wantedNorm.split(' ').toSet()
    if (UNRELATED_UPLOAD_WORDS.any { it in words && it !in wantedWords }) return true

    val lowerCombined = "${candidateTitle.lowercase(Locale.ROOT)} ${descriptionSnippet.lowercase(Locale.ROOT)}"
    if (UNRELATED_PHRASES.any { phrase -> phrase in lowerCombined && phrase !in wantedNorm }) return true

    val descWords = TextMatch.normalize(descriptionSnippet).split(' ').toSet()
    if (listOf("freefire", "garena", "booyah", "bgmi", "pubg", "gameplay", "headshot", "machinima").any {
            it in descWords && it !in wantedWords
        }
    ) return true

    val compactChannel = TextMatch.normalize(candidateChannel).replace(" ", "")
    if (("gaming" in compactChannel || "gamer" in compactChannel || "freefire" in compactChannel ||
            "bgmi" in compactChannel || "plays" in compactChannel) &&
        "gaming" !in wantedWords && "gamer" !in wantedWords
    ) return true
    val channelWords = TextMatch.normalize(candidateChannel).split(' ').toSet()
    if ("ff" in channelWords && "ff" !in wantedWords) return true
    return false
}

internal fun isGamingCategory(category: String?): Boolean =
    category?.trim()?.equals("Gaming", ignoreCase = true) == true

/**
 * Enforces duration sanity on auto-matched videos (Q2-A + Q6-A):
 * - Rejects short clips (<45s) for normal-length tracks.
 * - Unverified channels must stay within ±90s of track duration.
 * - Trusted official/label/artist channels may exceed 90s (common in regional movie video songs
 *   with dialogues or abridged cuts), up to `max(2.5× expected, expected + 300s)`.
 */
internal fun isAcceptableVideoDuration(
    candidateDurationSec: Int?,
    expectedDurationMs: Long?,
    isOfficialOrTrusted: Boolean,
): Boolean {
    val actual = candidateDurationSec?.takeIf { it > 0 }?.toLong() ?: return true
    val expected = expectedDurationMs?.takeIf { it > 30_000L }?.div(1_000L) ?: return true
    if (expected >= 60L && actual < 45L) return false
    val diff = abs(actual - expected)
    if (!isOfficialOrTrusted) {
        return diff <= 90L
    }
    val maxAllowed = maxOf((expected * 2.5).toLong(), expected + 300L)
    return actual <= maxAllowed
}

/**
 * Returns true when the candidate title shares at least one significant word with the wanted song title.
 */
internal fun hasMinimumTitleTokenOverlap(
    candidateTitle: String,
    wantedTitle: String,
): Boolean {
    val wantedTokens = TextMatch.tokens(TextMatch.baseTitle(wantedTitle))
        .ifEmpty { TextMatch.normalize(wantedTitle).split(' ').filter { it.length >= 2 }.toSet() }
    if (wantedTokens.isEmpty()) return true
    val candidateTokens = TextMatch.normalize(candidateTitle).split(' ').toSet()
    return wantedTokens.any { it in candidateTokens }
}

private val LABEL_CHANNELS = listOf(
    "tseries", "t-series", "tipsmusic", "tipsofficial", "tipsindustries", "saregama", "saregamamusic",
    "saregamasouth", "saregamatamil", "saregamatelugu", "saregamaoriginals", "sonymusic",
    "sonymusicsouth", "sonymusicindia", "zeemusic", "zeemusiccompany", "yrf", "yrfmusic",
    "universalmusic", "musicindia", "warnermusic", "adityamusic", "timesmusic", "laharimusic",
    "speedrecords", "thinkmusic", "jungleemusic", "vyrloriginals", "desimusicfactory",
    "whitehillmusic", "svfmusic", "erosnow", "shemaroo", "rajshri", "dmf", "geetmp3",
    "sunmusic", "mangomusic", "velrecords", "divomusic", "anandmusic", "muzik247",
    "hombalefilms", "mythrimoviemakers", "dharmaproductions", "redchillies",
    "columbiarecords", "atlanticrecords", "republicrecords", "interscope", "defjam",
    "spinninrecords", "monstercat", "vevo",
)
private val ARTIST_SEPARATOR = Regex("""\s*(?:,|&|/|\bfeat\.?\b|\bft\.?\b|\bx\b|\band\b)\s*""", RegexOption.IGNORE_CASE)

internal fun isTrustedMusicChannel(channel: String, wantedArtist: String): Boolean {
    val compactChannel = TextMatch.normalize(channel).replace(" ", "")
    if (compactChannel.isBlank()) return false
    if ("vevo" in compactChannel) return true
    if (LABEL_CHANNELS.any { it in compactChannel }) return true
    if (wantedArtist.isNotBlank()) {
        val artists = wantedArtist.split(ARTIST_SEPARATOR)
            .map { TextMatch.normalize(it).replace(" ", "") }
            .filter { it.length >= 3 }
        if (artists.any { it in compactChannel } ||
            (compactChannel.length >= 3 && compactChannel in TextMatch.normalize(wantedArtist).replace(" ", ""))
        ) {
            return true
        }
    }
    return false
}

data class VideoSearchCandidate(
    val videoId: String,
    val title: String,
    val channel: String,
    val durationSeconds: Int?,
    val matchScore: Int,
    val thumbnailUrl: String? = null,
    val is4kOr8k: Boolean = false,
    val isLyricsOrVisualizer: Boolean = false,
    val isStillArtOrAudioTrack: Boolean = false,
)

private val EXPLICIT_AUDIO_TITLE_MARKERS = setOf(
    "official audio", "audio only", "full audio", "full song audio", "jukebox", "audio jukebox",
)

private val PARENTHETICAL_AUDIO_REGEX = Regex("""[(\[]\s*(?:official\s+)?audio(?:\s+only)?\s*[)\]]""", RegexOption.IGNORE_CASE)

/**
 * Returns true when a search result looks like a static YouTube Music Art Track or an audio-only
 * upload displaying a still album cover rather than an animated/live video.
 */
fun isStillArtOrAudioUpload(
    title: String,
    channel: String,
    descriptionSnippet: String = "",
    hasSquareCoverThumbnail: Boolean = false,
): Boolean {
    if (hasSquareCoverThumbnail) return true
    val lowerChannel = channel.trim().lowercase(Locale.ROOT)
    if (lowerChannel.endsWith("- topic") || lowerChannel == "topic") return true
    val lowerSnippet = descriptionSnippet.lowercase(Locale.ROOT)
    if ("provided to youtube by" in lowerSnippet || "auto-generated by youtube" in lowerSnippet) {
        return true
    }
    if (PARENTHETICAL_AUDIO_REGEX.containsMatchIn(title)) return true
    val normalizedTitle = TextMatch.normalize(title)
    if (EXPLICIT_AUDIO_TITLE_MARKERS.any { it in normalizedTitle }) return true
    val words = normalizedTitle.split(' ').toSet()
    val hasExplicitVideoTag = "video" in words || "mv" in words || "visualizer" in words ||
        "lyric" in words || "lyrics" in words || "lyrical" in words
    return "audio" in words && !hasExplicitVideoTag
}

internal const val TIER1_SYNC_WINDOW_SECONDS = 15L
internal const val STRICT_LYRICAL_TOLERANCE_SECONDS = 10L

internal enum class VideoTitlePreferenceTier(val isLyricalFallback: Boolean, val priority: Int) {
    UHD_OR_HD_OFFICIAL_VIDEO(isLyricalFallback = false, priority = 500),
    FULL_VIDEO_SONG(isLyricalFallback = false, priority = 400),
    VIDEO_SONG(isLyricalFallback = false, priority = 300),
    FULL_VIDEO(isLyricalFallback = false, priority = 200),
    FULL_SONG(isLyricalFallback = false, priority = 100),
    GENERIC_VIDEO(isLyricalFallback = false, priority = 50),
    OFFICIAL_LYRICAL(isLyricalFallback = true, priority = 30),
    FULL_LYRICAL_SONG(isLyricalFallback = true, priority = 20),
    LYRICAL_SONG(isLyricalFallback = true, priority = 10),
}

internal fun classifyVideoPreferenceTier(
    title: String,
    is4kBadged: Boolean = false,
): VideoTitlePreferenceTier {
    val normalized = TextMatch.normalize(title)
    val words = normalized.split(' ').toSet()
    val hasLyric = "lyric" in words || "lyrics" in words || "lyrical" in words

    if (hasLyric) {
        return when {
            "official lyrical" in normalized || "official lyric video" in normalized ->
                VideoTitlePreferenceTier.OFFICIAL_LYRICAL
            "full lyrical song" in normalized || "full lyric song" in normalized ->
                VideoTitlePreferenceTier.FULL_LYRICAL_SONG
            else -> VideoTitlePreferenceTier.LYRICAL_SONG
        }
    }

    val hasResTag = is4kBadged || "4k" in words || "8k" in words ||
        "2160p" in words || "4320p" in words || "uhd" in words || "hd" in words
    val isOfficialVideo = "official video" in normalized || "official music video" in normalized
    return when {
        hasResTag && isOfficialVideo -> VideoTitlePreferenceTier.UHD_OR_HD_OFFICIAL_VIDEO
        "full video song" in normalized -> VideoTitlePreferenceTier.FULL_VIDEO_SONG
        "video song" in normalized -> VideoTitlePreferenceTier.VIDEO_SONG
        "full video" in normalized -> VideoTitlePreferenceTier.FULL_VIDEO
        "full song" in normalized -> VideoTitlePreferenceTier.FULL_SONG
        else -> VideoTitlePreferenceTier.GENERIC_VIDEO
    }
}

internal fun <T> pickBestTieredVideoCandidate(
    candidates: List<T>,
    expectedDurationMs: Long?,
    titleOf: (T) -> String,
    durationSecOf: (T) -> Int?,
    is4kBadgedOf: (T) -> Boolean,
    baseScoreOf: (T) -> Int,
): T? {
    if (candidates.isEmpty()) return null
    val expectedSec = expectedDurationMs?.takeIf { it > 30_000L }?.div(1_000L)

    fun deltaOf(item: T): Long {
        if (expectedSec == null) return Long.MAX_VALUE
        val sec = durationSecOf(item)?.takeIf { it > 0 }?.toLong() ?: return Long.MAX_VALUE
        return abs(sec - expectedSec)
    }

    val tagged = candidates.map { item ->
        val tier = classifyVideoPreferenceTier(titleOf(item), is4kBadgedOf(item))
        Triple(item, tier, deltaOf(item))
    }

    // Tier 1: non-lyrical music video categories ordered by:
    // 4K/8K/HD + Official Video > Full Video Song > Video Song > Full Video > Full Song (> generic video),
    // choosing the best time-matched link within the sync tolerance window first.
    val tier1 = tagged.filter { !it.second.isLyricalFallback }
    if (tier1.isNotEmpty()) {
        val syncedTier1 = if (expectedSec != null) {
            tier1.filter { it.third <= TIER1_SYNC_WINDOW_SECONDS }
        } else {
            emptyList()
        }
        if (syncedTier1.isNotEmpty()) {
            return syncedTier1.minWithOrNull(
                compareByDescending<Triple<T, VideoTitlePreferenceTier, Long>> { it.second.priority }
                    .thenBy { it.third }
                    .thenByDescending { baseScoreOf(it.first) }
            )?.first
        }
        return tier1.minWithOrNull(
            compareBy<Triple<T, VideoTitlePreferenceTier, Long>> { it.third }
                .thenByDescending { it.second.priority }
                .thenByDescending { baseScoreOf(it.first) }
        )?.first
    }

    // Tier 2: fall back to Official Lyrical > Full Lyrical Song > Lyrical Song ONLY with strict time matching.
    val tier2 = tagged.filter { (_, tier, delta) ->
        tier.isLyricalFallback && (expectedSec == null || delta <= STRICT_LYRICAL_TOLERANCE_SECONDS)
    }
    return tier2.minWithOrNull(
        compareByDescending<Triple<T, VideoTitlePreferenceTier, Long>> { it.second.priority }
            .thenBy { it.third }
            .thenByDescending { baseScoreOf(it.first) }
    )?.first
}

fun hasUhdVideoTag(title: String, is4kBadged: Boolean = false): Boolean {
    if (is4kBadged) return true
    val normalized = TextMatch.normalize(title)
    val words = normalized.split(' ').toSet()
    return "4k" in words || "8k" in words || "2160p" in words || "4320p" in words || "uhd" in words
}

fun hasLyricOrVisualizerTag(title: String): Boolean {
    val words = TextMatch.normalize(title).split(' ').toSet()
    return "lyric" in words || "lyrics" in words || "lyrical" in words ||
        "visualizer" in words || "visualiser" in words || "kinetic" in words
}

/** Accepts a YouTube video ID or a standard YouTube watch/share URL. */
fun extractYoutubeVideoId(input: String): String? {
    val value = input.trim()
    if (Regex("^[A-Za-z0-9_-]{11}$").matches(value)) return value
    val match = Regex(
        "(?:youtu\\.be/|youtube(?:-nocookie)?\\.com/(?:watch\\?(?:[^#]*&)?v=|embed/|shorts/|live/))([A-Za-z0-9_-]{11})",
        RegexOption.IGNORE_CASE,
    ).find(value) ?: return null
    return match.groupValues[1]
}

/**
 * Scores a search result as the video for a track, or null when it is not that
 * track at all.
 */
fun scoreVideoCandidate(
    candidateTitle: String,
    candidateArtist: String,
    candidateDurationSec: Int?,
    wantedTitle: String,
    wantedArtist: String,
    expectedDurationMs: Long?,
    rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.BALANCED_OMV,
    is4kBadged: Boolean = false,
): Int? {
    val wantedTokens = TextMatch.tokens(TextMatch.baseTitle(wantedTitle))
        .ifEmpty { TextMatch.normalize(wantedTitle).split(' ').filter(String::isNotBlank).toSet() }
    val title = TextMatch.normalize(candidateTitle)
    val words = title.split(' ').toSet()
    if (wantedTokens.isEmpty() || !words.containsAll(wantedTokens)) return null

    if (!TextMatch.isSameTake(candidateTitle, wantedTitle, wantedArtist, candidateArtist)) return null
    if (isUnrelatedVideoUpload(candidateTitle, candidateArtist, wantedTitle)) return null

    fun compact(value: String) = TextMatch.normalize(value).replace(" ", "")
    val channel = compact(candidateArtist)
    val compactTitle = title.replace(" ", "")
    val fromLabel = LABEL_CHANNELS.any { it in channel }
    var artistOwnsChannel = false
    if (wantedArtist.isNotBlank()) {
        val artists = wantedArtist.split(ARTIST_SEPARATOR).map(::compact).filter { it.length >= 2 }
        artistOwnsChannel = artists.any { it in channel } ||
            (channel.length >= 2 && channel in compact(wantedArtist))
        if (!artistOwnsChannel && !fromLabel && artists.none { it in compactTitle }) return null
    }

    val isOfficialOrTrusted = artistOwnsChannel || fromLabel || "vevo" in channel
    if (!isOfficialOrTrusted) return null
    if (!isAcceptableVideoDuration(candidateDurationSec, expectedDurationMs, isOfficialOrTrusted = true)) return null

    val wantedWords = TextMatch.normalize(wantedTitle).split(' ').toSet()
    fun unwanted(vararg variants: String) = variants.any { it in words && it !in wantedWords }

    var score = 40
    if (artistOwnsChannel) score += 30 else if (wantedArtist.isNotBlank()) score += 15
    val isOfficialVideo = "official music video" in title || "official video" in title
    val isMusicVideo = "music video" in title || "official visualizer" in title || "video song" in title || "full video" in title
    // YouTube Music occasionally catalogs official music videos as podcast episodes (Flow #3005).
    val isPodcastListedMv = ("episode" in words || "podcast" in words) && (isOfficialVideo || "music video" in title)
    val isLyricOrVis = "lyric" in words || "lyrics" in words || "lyrical" in words ||
        "visualizer" in words || "visualiser" in words || "kinetic" in words
    val isUhd = is4kBadged || "4k" in words || "8k" in words || "2160p" in words || "4320p" in words || "uhd" in words

    if (isPodcastListedMv) score += 25

    when (rankingMode) {
        SyncedVideoRankingMode.BALANCED_OMV -> {
            val tier = classifyVideoPreferenceTier(candidateTitle, is4kBadged)
            score += when (tier) {
                VideoTitlePreferenceTier.UHD_OR_HD_OFFICIAL_VIDEO -> 90
                VideoTitlePreferenceTier.FULL_VIDEO_SONG -> 75
                VideoTitlePreferenceTier.VIDEO_SONG -> 65
                VideoTitlePreferenceTier.FULL_VIDEO -> 55
                VideoTitlePreferenceTier.FULL_SONG -> 45
                VideoTitlePreferenceTier.GENERIC_VIDEO -> if (isOfficialVideo) 35 else if (isMusicVideo) 20 else 0
                VideoTitlePreferenceTier.OFFICIAL_LYRICAL -> -35
                VideoTitlePreferenceTier.FULL_LYRICAL_SONG -> -45
                VideoTitlePreferenceTier.LYRICAL_SONG -> -55
            }
            if (isLyricOrVis && tier.isLyricalFallback.not()) score -= 50
            if ("jukebox" in words) score -= 50
        }
        SyncedVideoRankingMode.BEST_AUDIO_SYNC -> {
            if (isOfficialVideo) score += 35 else if (isMusicVideo) score += 20
            if (isLyricOrVis) score -= 30
            if ("jukebox" in words) score -= 60
        }
        SyncedVideoRankingMode.LYRICS_AND_VISUALIZER -> {
            if ("official lyric video" in title || "official visualizer" in title || "official visualiser" in title) {
                score += 65
            } else if (isLyricOrVis) {
                score += 45
            }
            if (isOfficialVideo) score += 20 else if (isMusicVideo) score += 10
            if ("jukebox" in words) score -= 40
        }
        SyncedVideoRankingMode.UHD_4K_8K -> {
            if (is4kBadged) score += 100
            if (isUhd) score += 85
            if (isOfficialVideo) score += 40 else if (isMusicVideo) score += 25
            if (isLyricOrVis) score -= 40
            if ("jukebox" in words) score -= 50
        }
    }

    if ("mv" in words || " m v " in " $title ") score += 25
    if ("vevo" in channel) score += 35
    if (fromLabel) score += 20 else if ("official" in channel) score += 15

    if ("audio" in words || "topic" in words || candidateArtist.endsWith("- Topic")) score -= 70
    if (unwanted("live")) score -= 50
    if (unwanted("remix")) score -= 70
    if (unwanted("cover", "karaoke", "reaction")) score -= 80
    if (unwanted("mashup", "parody", "tribute")) score -= 90
    if (unwanted("slowed", "reverb", "sped", "8d")) score -= 80
    if (unwanted("teaser", "trailer", "preview", "bts", "short", "shorts")) score -= 100

    if (expectedDurationMs != null && expectedDurationMs > 30_000L &&
        candidateDurationSec != null && candidateDurationSec > 0
    ) {
        val expectedSec = (expectedDurationMs / 1000L).toInt()
        val delta = abs(candidateDurationSec - expectedSec)
        when (rankingMode) {
            SyncedVideoRankingMode.BEST_AUDIO_SYNC -> when {
                delta <= 3 -> score += 130
                delta <= 8 -> score += 85
                delta <= 15 -> score += 40
                delta <= 30 -> score += 10
                else -> score -= 90
            }
            else -> when {
                delta <= 5 -> score += 35
                delta <= 15 -> score += 18
                delta <= 45 -> score += 5
            }
        }
    }
    return score
}

fun isSameSongVideo(
    candidateTitle: String,
    candidateChannel: String,
    candidateSeconds: Int?,
    songTitle: String,
    songArtist: String,
    songDurationMs: Long?,
): Boolean {
    val wantedTitle = TextMatch.normalize(songTitle)
    if (wantedTitle.isBlank()) return false
    val title = TextMatch.normalize(candidateTitle)
    if (" $wantedTitle " !in " $title ") return false

    val candidateWords = (title.split(' ') + TextMatch.normalize(candidateChannel).split(' ')).toSet()
    val namesArtist = TextMatch.normalize(songArtist).split(' ')
        .any { it.length >= MIN_ARTIST_WORD_LENGTH && it in candidateWords }
    val claimsOfficialVideo = OFFICIAL_VIDEO_MARKERS.any { it in title }
    if (namesArtist || claimsOfficialVideo) return true

    if (candidateSeconds == null || candidateSeconds <= 0 || songDurationMs == null || songDurationMs <= 0) return false
    return abs(candidateSeconds - (songDurationMs / 1_000L).toInt()) <= SAME_LENGTH_TOLERANCE_SECONDS
}

internal object TextMatch {
    private val NON_WORD = Regex("[^\\p{L}\\p{N}\\p{M}]+")
    private val MULTI_SPACE = Regex("\\s+")

    val TAKE_WORDS = setOf(
        "live", "remix", "remixes", "rmx", "karaoke", "cover", "instrumental", "slowed", "sped",
        "spedup", "nightcore", "acoustic", "demo", "extended", "unplugged", "rerecorded",
        "vip", "8d", "boosted", "bassboosted", "lofi", "reverb", "rework", "bootleg",
        "flip", "mashup", "medley", "reprise", "acapella", "acappella", "orchestral",
        "symphonic", "concert"
    )

    val MATCH_NOISE_WORDS = setOf(
        "official", "audio", "video", "visualizer", "lyrics", "lyric", "hd", "hq", "4k", "track", "music",
        "ost", "soundtrack", "lyrical", "full"
    )

    private val FEATURING_CLAUSE = Regex("(?i)[(\\[]\\s*(feat(?:uring)?|ft)\\.?\\s+.*?[)\\]]")
    private val SOUNDTRACK_OR_OST_CLAUSE =
        Regex("(?i)[(\\[]\\s*(from\\s+[\"']?|ost\\b|original\\s+(?:motion\\s+picture\\s+)?soundtrack)[^)\\]]*[)\\]]")
    private val VERSION_OR_LABEL_CLAUSE =
        Regex("(?i)[(\\[][^)\\]]*(official|music\\s*video|audio|video|visualizer|lyrics?|hd|hq|4k|live|remix|acoustic|demo|edit|remaster(?:ed)?|mono|stereo|deluxe|bonus|version|mix)[^)\\]]*[)\\]]")

    private val LATIN_DIACRITICS = Regex("(?<=[A-Za-z])\\p{M}+")

    fun normalize(value: String): String {
        val lower = value.lowercase(Locale.ROOT)
        val nfd = Normalizer.normalize(lower, Normalizer.Form.NFD)
        val stripped = nfd.replace(LATIN_DIACRITICS, "")
        val composed = Normalizer.normalize(stripped, Normalizer.Form.NFKC)
        return composed
            .replace(NON_WORD, " ")
            .trim()
            .replace(MULTI_SPACE, " ")
    }

    fun tokens(value: String): Set<String> = normalize(value)
        .split(' ')
        .filter { it.isNotBlank() && it !in MATCH_NOISE_WORDS }
        .toSet()

    fun baseTitle(value: String): String = value
        .substringBefore(" | ")
        .substringBefore(" // ")
        .replace(FEATURING_CLAUSE, " ")
        .replace(SOUNDTRACK_OR_OST_CLAUSE, " ")
        .replace(VERSION_OR_LABEL_CLAUSE, " ")

    fun takes(title: String, ignore: Set<String> = emptySet()): Set<String> =
        normalize(title).split(' ').filter { it in TAKE_WORDS && it !in ignore }.toSet()

    fun isSameTake(candidateTitle: String, wantedTitle: String, vararg artists: String): Boolean {
        val ignore = artists.flatMap { normalize(it).split(' ') }.toSet()
        return takes(candidateTitle, ignore) == takes(wantedTitle, ignore)
    }
}
