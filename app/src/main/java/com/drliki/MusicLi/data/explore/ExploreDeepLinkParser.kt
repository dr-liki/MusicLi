package com.drliki.MusicLi.data.explore

import android.net.Uri

enum class ExploreDeepLinkType {
    SONG,
    ALBUM,
    ARTIST,
    PLAYLIST,
}

data class ExploreDeepLink(
    val type: ExploreDeepLinkType,
    val token: String,
    val rawUrl: String,
)

sealed interface ExploreDeepLinkTarget {
    data class Song(val song: ExploreSong) : ExploreDeepLinkTarget
    data class Album(val album: ExploreAlbum) : ExploreDeepLinkTarget
    data class Playlist(val playlist: ExplorePlaylist) : ExploreDeepLinkTarget
    data class Artist(val artist: ExploreArtist) : ExploreDeepLinkTarget
}

/** Extracts a readable search query from a JioSaavn URL slug as fallback when `webapi.get` fails. */
internal fun extractSlugQueryFromDeepLink(rawUrl: String): String? {
    val pathPart = rawUrl
        .substringAfter("://", missingDelimiterValue = "")
        .substringAfter('/', missingDelimiterValue = "")
        .substringBefore('?')
        .substringBefore('#')
    val segments = pathPart.split('/').filter { it.isNotBlank() }
    val slug = when {
        segments.size >= 3 && segments[0].equals("s", ignoreCase = true) -> segments[2]
        segments.size >= 3 -> segments[1]
        else -> return null
    }
    return slug.replace('-', ' ').replace('_', ' ').trim().takeIf { it.isNotBlank() }
}

/**
 * Parses shared JioSaavn web links (`song`, `album`, `artist`, `featured`/`playlist`) into
 * structured tokens that Explore can resolve directly.
 */
object ExploreDeepLinkParser {
    private val supportedHosts = setOf("jiosaavn.com", "www.jiosaavn.com", "m.jiosaavn.com")

    fun parse(rawUrl: String?): ExploreDeepLink? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in supportedHosts) return null
        return parsePath(uri.pathSegments.orEmpty(), trimmed)
    }

    /** Pure JVM path parser so unit tests work cleanly without Android Uri mocking. */
    internal fun parsePath(segments: List<String>, rawUrl: String): ExploreDeepLink? {
        val cleaned = segments.filter { it.isNotBlank() }
        if (cleaned.size < 2) return null
        val section = cleaned[0].lowercase()
        val token = cleaned.last()
            .substringBefore('?')
            .substringBefore('#')
            .trim()
            .takeIf { it.isNotEmpty() }
            ?: return null

        val type = when (section) {
            "song" -> ExploreDeepLinkType.SONG
            "album" -> ExploreDeepLinkType.ALBUM
            "artist" -> ExploreDeepLinkType.ARTIST
            "featured", "s" -> if (section == "featured" || cleaned.getOrNull(1)?.equals("playlist", ignoreCase = true) == true) {
                ExploreDeepLinkType.PLAYLIST
            } else {
                return null
            }
            "playlist" -> ExploreDeepLinkType.PLAYLIST
            else -> return null
        }
        return ExploreDeepLink(type = type, token = token, rawUrl = rawUrl)
    }

    fun isSupportedUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val afterScheme = trimmed.substringAfter("://", missingDelimiterValue = "")
        if (afterScheme.isEmpty()) return false
        val host = afterScheme.substringBefore('/').substringBefore('?').lowercase()
        if (host !in supportedHosts) return false
        val pathPart = afterScheme.substringAfter('/', missingDelimiterValue = "")
            .substringBefore('?')
            .substringBefore('#')
        return parsePath(pathPart.split('/'), trimmed) != null
    }
}
