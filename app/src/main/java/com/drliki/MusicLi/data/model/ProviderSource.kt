package com.drliki.MusicLi.data.model

import com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX

/**
 * Provider filter options shown in the Favorites (Liked Songs) tab.
 */
enum class FavoriteProviderFilter(val label: String) {
    ALL("All"),
    LOCAL("Local"),
    JIOSAAVN("JioSaavn"),
    NAVIDROME("Navidrome"),
    JELLYFIN("Jellyfin"),
}

/**
 * Independent filter cycle for the Liked tab toolbar button (left of Sort):
 * All -> JioSaavn -> Offline -> Online -> All.
 */
enum class LikedSourceFilter(val label: String) {
    ALL("All"),
    JIOSAAVN("JioSaavn"),
    OFFLINE("Offline"),
    ONLINE("Online");

    fun next(): LikedSourceFilter = when (this) {
        ALL -> JIOSAAVN
        JIOSAAVN -> OFFLINE
        OFFLINE -> ONLINE
        ONLINE -> ALL
    }
}

/**
 * Derived display source tag shown on playlist cards and used by Playlists tab filter chips.
 * Stored `Playlist.source` is intentionally left untouched so M3U sync and backup keep working.
 */
enum class PlaylistSourceTag(val label: String) {
    LOCAL("Local"),
    JIOSAAVN("JioSaavn"),
    YOUTUBE("YouTube"), // Reserved until a YouTube music/playlist provider is added.
    NAVIDROME("Navidrome"),
    JELLYFIN("Jellyfin"),
    SMART("Smart"),
    SMART_MIX("Smart Mix"),
    MIX("Mix"),
}

private const val NAVIDROME_ID_RANGE_MAX = -9_000_000_000_000L
private const val NAVIDROME_ID_RANGE_MIN = -9_003_000_000_000L
private const val JELLYFIN_ID_RANGE_MAX = -12_000_000_000_000L
private const val JELLYFIN_ID_RANGE_MIN = -12_003_000_000_000L

fun providerOfSongId(songId: String, contentUri: String? = null): FavoriteProviderFilter {
    if (songId.startsWith(SAAVN_SONG_ID_PREFIX)) return FavoriteProviderFilter.JIOSAAVN
    if (contentUri != null) {
        if (contentUri.startsWith("navidrome://", ignoreCase = true)) return FavoriteProviderFilter.NAVIDROME
        if (contentUri.startsWith("jellyfin://", ignoreCase = true)) return FavoriteProviderFilter.JELLYFIN
    }
    if (songId.startsWith("navidrome_")) return FavoriteProviderFilter.NAVIDROME
    if (songId.startsWith("jellyfin_")) return FavoriteProviderFilter.JELLYFIN
    val numeric = songId.toLongOrNull()
    if (numeric != null && numeric < 0L) {
        if (numeric in NAVIDROME_ID_RANGE_MIN..NAVIDROME_ID_RANGE_MAX) return FavoriteProviderFilter.NAVIDROME
        if (numeric in JELLYFIN_ID_RANGE_MIN..JELLYFIN_ID_RANGE_MAX) return FavoriteProviderFilter.JELLYFIN
    }
    return FavoriteProviderFilter.LOCAL
}

fun providerOfSong(song: Song): FavoriteProviderFilter =
    providerOfSongId(song.id, song.contentUriString)

/**
 * Resolves the single display badge tag for [playlist].
 *
 * Priority:
 * 1. Smart Mix (NLP-generated) -> [PlaylistSourceTag.SMART_MIX]
 * 2. Smart rule playlist (`SMART:<rule>`) -> [PlaylistSourceTag.SMART]
 * 3. Multi-provider tracks (2+ distinct providers) -> [PlaylistSourceTag.MIX]
 * 4. Single provider among tracks -> matching provider tag
 * 5. Empty playlist fallback -> derived from `playlist.source`
 */
fun resolvePlaylistSourceTag(
    playlist: Playlist,
    isSmartMix: Boolean,
): PlaylistSourceTag {
    if (isSmartMix) return PlaylistSourceTag.SMART_MIX
    if (playlist.isSmartPlaylist) return PlaylistSourceTag.SMART

    if (playlist.songIds.isNotEmpty()) {
        val providers = playlist.songIds
            .asSequence()
            .map { providerOfSongId(it) }
            .toSet()
        if (providers.size >= 2) return PlaylistSourceTag.MIX
        return when (providers.firstOrNull()) {
            FavoriteProviderFilter.JIOSAAVN -> PlaylistSourceTag.JIOSAAVN
            FavoriteProviderFilter.NAVIDROME -> PlaylistSourceTag.NAVIDROME
            FavoriteProviderFilter.JELLYFIN -> PlaylistSourceTag.JELLYFIN
            else -> PlaylistSourceTag.LOCAL
        }
    }

    return when (playlist.source.trim().uppercase()) {
        "EXPLORE", "JIOSAAVN" -> PlaylistSourceTag.JIOSAAVN
        "NAVIDROME" -> PlaylistSourceTag.NAVIDROME
        "JELLYFIN" -> PlaylistSourceTag.JELLYFIN
        "YOUTUBE" -> PlaylistSourceTag.YOUTUBE
        else -> PlaylistSourceTag.LOCAL
    }
}

/**
 * Returns the distinct [PlaylistSourceTag] values currently populated by at least one playlist,
 * in canonical [PlaylistSourceTag.entries] order.
 */
fun availablePlaylistSourceTags(
    playlists: List<Playlist>,
    smartMixPlaylistIds: Set<String>,
): List<PlaylistSourceTag> {
    if (playlists.isEmpty()) return emptyList()
    val present = playlists.asSequence()
        .map { resolvePlaylistSourceTag(it, it.id in smartMixPlaylistIds) }
        .toSet()
    return PlaylistSourceTag.entries.filter { it in present }
}

/**
 * Cycles the Playlists toolbar filter through `All (null)` -> populated tags -> `All (null)`.
 * If [current] is no longer present in [available], resets to `All (null)`.
 */
fun nextPlaylistSourceFilter(
    current: PlaylistSourceTag?,
    available: List<PlaylistSourceTag>,
): PlaylistSourceTag? {
    if (available.isEmpty()) return null
    if (current == null) return available.first()
    val idx = available.indexOf(current)
    if (idx == -1) return null
    return available.getOrNull(idx + 1)
}
