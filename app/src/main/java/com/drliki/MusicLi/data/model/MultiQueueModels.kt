package com.drliki.MusicLi.data.model

import androidx.compose.runtime.Immutable
import com.drliki.MusicLi.data.explore.isExploreStream
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/**
 * Origin category of a persisted playback queue.
 */
enum class QueueSourceType(val storageKey: String, val displayLabel: String) {
    LIBRARY("library", "All Songs"),
    LIKED("liked", "Liked Songs"),
    FOLDER("folder", "Folder"),
    ALBUM("album", "Album"),
    ARTIST("artist", "Artist"),
    PLAYLIST("playlist", "Playlist"),
    GENRE("genre", "Genre"),
    YEAR("year", "Year"),
    MIX("mix", "Mix"),
    EXPLORE("explore", "Explore"),
    JELLYFIN("jellyfin", "Jellyfin"),
    NAVIDROME("navidrome", "Navidrome"),
    RECENTLY_PLAYED("recently_played", "Recently Played"),
    SEARCH("search", "Search"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromStorageKey(key: String?): QueueSourceType =
            entries.firstOrNull { it.storageKey == key } ?: CUSTOM
    }
}

/**
 * Whether a Folder or Playlist queue dynamically reconciles with library additions/removals
 * when resumed, or stays frozen as an exact snapshot.
 */
enum class QueueSyncMode(val storageKey: String) {
    LIVE_SYNC("live_sync"),
    FROZEN_SNAPSHOT("frozen_snapshot");

    companion object {
        fun fromStorageKey(key: String?): QueueSyncMode =
            entries.firstOrNull { it.storageKey == key } ?: LIVE_SYNC
    }
}

/**
 * Action taken when the last track in a queue finishes with Repeat OFF.
 */
enum class QueueFinishAction(val storageKey: String, val displayLabel: String) {
    STOP("stop", "Stop playback"),
    CHAIN_NEXT_QUEUE("chain_next_queue", "Play next queue"),
    CONTINUE_SMART_MIX("continue_smart_mix", "Continue with Smart Mix"),
    CONTINUE_ALL_SONGS("continue_all_songs", "Continue with All Songs");

    companion object {
        fun fromStorageKey(key: String?): QueueFinishAction =
            entries.firstOrNull { it.storageKey == key } ?: STOP
    }
}

/**
 * Sorting options available for any queue.
 */
enum class QueueSortOption(val storageKey: String, val displayLabel: String) {
    TITLE_ASC("title_asc", "Title (A-Z)"),
    TITLE_DESC("title_desc", "Title (Z-A)"),
    ARTIST_ASC("artist_asc", "Artist (A-Z)"),
    ALBUM_ASC("album_asc", "Album (A-Z)"),
    TRACK_NUMBER_ASC("track_asc", "Track number"),
    DURATION_ASC("duration_asc", "Duration (shortest)"),
    DURATION_DESC("duration_desc", "Duration (longest)"),
    DATE_ADDED_DESC("date_added_desc", "Recently added");

    companion object {
        fun fromStorageKey(key: String?): QueueSortOption =
            entries.firstOrNull { it.storageKey == key } ?: TITLE_ASC
    }
}

/**
 * Behavior when tapping a single song in Explore Search results while the shared Explore queue
 * already has tracks.
 */
enum class ExploreSearchTapBehavior(val storageKey: String, val displayLabel: String) {
    ASK("ask", "Ask each time"),
    REPLACE("replace", "Replace Explore queue"),
    PLAY_NEXT("play_next", "Play next in Explore queue"),
    ADD_TO_END("add_to_end", "Add to Explore queue");

    companion object {
        val DEFAULT = ASK
        fun fromStorageKey(key: String?): ExploreSearchTapBehavior =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

/**
 * Where the sidebar/rail "Saved Queues" destination opens.
 */
enum class QueuesNavigationMode(val storageKey: String, val displayLabel: String) {
    DEDICATED_SCREEN("dedicated_screen", "Dedicated Queues screen"),
    MODAL_SHEET("modal_sheet", "Modal bottom sheet");

    companion object {
        val DEFAULT = DEDICATED_SCREEN
        fun fromStorageKey(key: String?): QueuesNavigationMode =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

/**
 * Tap behavior for the Resume Queue Quick Settings tile.
 */
enum class ResumeQueueTileAction(val storageKey: String, val displayLabel: String) {
    QUEUE_PICKER("queue_picker", "Open Queue Picker"),
    INSTANT_PLAY_PAUSE("instant_play_pause", "Instant Play / Pause or Resume Last");

    companion object {
        val DEFAULT = QUEUE_PICKER
        fun fromStorageKey(key: String?): ResumeQueueTileAction =
            entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

/**
 * Sorting options for the Queue Switcher / Dedicated Queues Screen list.
 */
enum class QueueSwitcherSortOption(val storageKey: String, val displayLabel: String) {
    RECENT("recent", "Recent"),
    PINNED_FIRST("pinned_first", "Pinned first"),
    TITLE_ASC("title_asc", "Title (A-Z)"),
    MOST_TRACKS("most_tracks", "Most tracks"),
    REMAINING_TIME("remaining_time", "Remaining time");
}

/**
 * Distinguishes the live playback order from the preserved pre-shuffle order.
 */
object QueueOrderKind {
    const val ACTIVE = "ACTIVE"
    const val ORIGINAL = "ORIGINAL"
}

/**
 * Describes the source context initiating playback or creating a queue.
 */
@Immutable
data class QueueContextDescriptor(
    val queueId: String,
    val title: String,
    val sourceType: QueueSourceType,
    val contextRef: String? = null,
    val playlistId: String? = null,
    val defaultSyncMode: QueueSyncMode? = null,
)

/**
 * Canonical deterministic keys for every queue scope in MusicLi.
 */
object QueueKey {
    const val FOLDER_PLAYLIST_PREFIX = "folder_playlist:"

    fun library(): String = "library"
    fun liked(): String = "liked"
    fun recentlyPlayed(): String = "recently_played"
    fun search(): String = "search"
    fun explore(): String = "explore"
    fun jellyfin(): String = "jellyfin"
    fun navidrome(): String = "navidrome"

    fun decodePercentEncodedPath(raw: String): String {
        if ('%' !in raw) return raw
        val bytes = java.io.ByteArrayOutputStream(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '%' && i + 2 < raw.length) {
                val hex = raw.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    bytes.write(hex)
                    i += 3
                    continue
                }
            }
            val utf8 = ch.toString().toByteArray(Charsets.UTF_8)
            bytes.write(utf8, 0, utf8.size)
            i++
        }
        return bytes.toByteArray().toString(Charsets.UTF_8)
    }

    fun normalizeFolderPath(path: String): String =
        path.trim().replace('\\', '/').trimEnd('/').ifEmpty { "/" }

    fun folder(source: FolderSource, path: String): String =
        "folder:${source.storageKey}:${normalizeFolderPath(path)}"

    fun album(albumId: Long): String = "album:$albumId"
    fun artist(artistId: Long): String = "artist:$artistId"

    fun playlist(playlistId: String): String =
        if (playlistId.startsWith(FOLDER_PLAYLIST_PREFIX)) {
            val rawPath = playlistId.removePrefix(FOLDER_PLAYLIST_PREFIX)
            folder(FolderSource.INTERNAL, decodePercentEncodedPath(rawPath))
        } else {
            "playlist:${playlistId.trim()}"
        }

    fun genre(genreId: String): String = "genre:${genreId.trim().lowercase()}"

    fun year(year: Int): String = "year:$year"

    fun mixDaily(): String = "mix:daily_mix"
    fun mixRising(): String = "mix:rising_this_week"
    fun mixRediscover(): String = "mix:rediscover_favorites"
    fun mixRecentlyAdded(): String = "mix:recently_added"
    fun mixHeavyRotation(): String = "mix:heavy_rotation"
    fun mixSmart(key: String): String = "mix:smart:${key.trim().lowercase()}"

    fun exploreAlbum(albumId: String): String = "explore:album:${albumId.trim()}"
    fun explorePlaylist(playlistId: String): String = "explore:playlist:${playlistId.trim()}"
    fun exploreArtist(artistKey: String): String = "explore:artist:${artistKey.trim().lowercase()}"

    fun custom(uuid: String = UUID.randomUUID().toString()): String = "custom:$uuid"

    fun folderDescriptor(
        source: FolderSource,
        path: String,
        title: String,
    ): QueueContextDescriptor = QueueContextDescriptor(
        queueId = folder(source, path),
        title = title.ifBlank { path.substringAfterLast('/').ifBlank { "Folder" } },
        sourceType = QueueSourceType.FOLDER,
        contextRef = "${source.storageKey}:${normalizeFolderPath(path)}",
    )

    fun albumDescriptor(albumId: Long, title: String): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = album(albumId),
            title = title.ifBlank { "Album" },
            sourceType = QueueSourceType.ALBUM,
            contextRef = albumId.toString(),
        )

    fun artistDescriptor(artistId: Long, name: String): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = artist(artistId),
            title = name.ifBlank { "Artist" },
            sourceType = QueueSourceType.ARTIST,
            contextRef = artistId.toString(),
        )

    fun playlistDescriptor(playlistId: String, name: String): QueueContextDescriptor {
        if (playlistId.startsWith(FOLDER_PLAYLIST_PREFIX)) {
            val rawPath = playlistId.removePrefix(FOLDER_PLAYLIST_PREFIX)
            return folderDescriptor(FolderSource.INTERNAL, decodePercentEncodedPath(rawPath), name)
        }
        return QueueContextDescriptor(
            queueId = playlist(playlistId),
            title = name.ifBlank { "Playlist" },
            sourceType = QueueSourceType.PLAYLIST,
            contextRef = playlistId,
            playlistId = playlistId,
        )
    }

    fun genreDescriptor(genreId: String, displayName: String): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = genre(genreId),
            title = displayName.ifBlank { genreId },
            sourceType = QueueSourceType.GENRE,
            contextRef = genreId,
        )

    fun yearDescriptor(year: Int, displayName: String? = null): QueueContextDescriptor {
        val label = displayName?.takeIf { it.isNotBlank() }
            ?: if (year > 0) year.toString() else "Unknown Year"
        return QueueContextDescriptor(
            queueId = year(year),
            title = label,
            sourceType = QueueSourceType.YEAR,
            contextRef = year.toString(),
        )
    }

    fun exploreDescriptor(label: String = "Explore"): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = explore(),
            title = label.ifBlank { "Explore" },
            sourceType = QueueSourceType.EXPLORE,
            contextRef = "explore",
        )

    fun libraryDescriptor(label: String = "All Songs"): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = library(),
            title = label.ifBlank { "All Songs" },
            sourceType = QueueSourceType.LIBRARY,
            contextRef = "library",
        )

    fun likedDescriptor(label: String = "Liked Songs"): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = liked(),
            title = label.ifBlank { "Liked Songs" },
            sourceType = QueueSourceType.LIKED,
            contextRef = "liked",
        )

    fun exploreAlbumDescriptor(albumId: String, title: String): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = exploreAlbum(albumId),
            title = title.ifBlank { "Explore Album" },
            sourceType = QueueSourceType.EXPLORE,
            contextRef = "album:$albumId",
        )

    fun explorePlaylistDescriptor(playlistId: String, title: String): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = explorePlaylist(playlistId),
            title = title.ifBlank { "Explore Playlist" },
            sourceType = QueueSourceType.EXPLORE,
            contextRef = "playlist:$playlistId",
        )

    fun exploreArtistDescriptor(artistKey: String, name: String): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = exploreArtist(artistKey),
            title = name.ifBlank { "Explore Artist" },
            sourceType = QueueSourceType.EXPLORE,
            contextRef = "artist:$artistKey",
        )

    fun jellyfinDescriptor(label: String = "Jellyfin"): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = jellyfin(),
            title = label.ifBlank { "Jellyfin" },
            sourceType = QueueSourceType.JELLYFIN,
            contextRef = "jellyfin",
        )

    fun navidromeDescriptor(label: String = "Navidrome"): QueueContextDescriptor =
        QueueContextDescriptor(
            queueId = navidrome(),
            title = label.ifBlank { "Navidrome" },
            sourceType = QueueSourceType.NAVIDROME,
            contextRef = "navidrome",
        )

    fun inferFromSongs(
        songs: List<Song>,
        queueName: String,
        playlistId: String? = null,
    ): QueueContextDescriptor {
        if (!playlistId.isNullOrBlank()) {
            return playlistDescriptor(playlistId, queueName)
        }
        val first = songs.firstOrNull()
        val normalizedName = queueName.trim()
        return when {
            normalizedName.startsWith("Explore", ignoreCase = true) ||
                (songs.isNotEmpty() && songs.all { it.isExploreStream }) ->
                exploreDescriptor("Explore")
            songs.isNotEmpty() && songs.all { !it.jellyfinId.isNullOrBlank() || it.id.startsWith("jellyfin_") } ->
                jellyfinDescriptor("Jellyfin")
            songs.isNotEmpty() && songs.all { !it.navidromeId.isNullOrBlank() || it.id.startsWith("navidrome_") } ->
                navidromeDescriptor("Navidrome")
            normalizedName.equals("Daily Mix", ignoreCase = true) ->
                QueueContextDescriptor(mixDaily(), queueName, QueueSourceType.MIX, "daily_mix")
            normalizedName.equals("Rising This Week", ignoreCase = true) ->
                QueueContextDescriptor(mixRising(), queueName, QueueSourceType.MIX, "rising_this_week")
            normalizedName.equals("Rediscover Favorites", ignoreCase = true) ->
                QueueContextDescriptor(mixRediscover(), queueName, QueueSourceType.MIX, "rediscover_favorites")
            normalizedName.equals("Recently Added", ignoreCase = true) ->
                QueueContextDescriptor(mixRecentlyAdded(), queueName, QueueSourceType.MIX, "recently_added")
            normalizedName.equals("Heavy Rotation", ignoreCase = true) ->
                QueueContextDescriptor(mixHeavyRotation(), queueName, QueueSourceType.MIX, "heavy_rotation")
            normalizedName.equals("Recently Played", ignoreCase = true) ->
                QueueContextDescriptor(recentlyPlayed(), queueName, QueueSourceType.RECENTLY_PLAYED, "recently_played")
            normalizedName.equals("Liked Songs", ignoreCase = true) ||
                normalizedName.equals("Liked", ignoreCase = true) ->
                QueueContextDescriptor(liked(), queueName, QueueSourceType.LIKED, "liked")
            normalizedName.equals("All Songs", ignoreCase = true) ||
                normalizedName.equals("Library", ignoreCase = true) ->
                QueueContextDescriptor(library(), "All Songs", QueueSourceType.LIBRARY, "library")
            normalizedName.startsWith("Search", ignoreCase = true) ->
                QueueContextDescriptor(search(), queueName, QueueSourceType.SEARCH, "search")
            first != null && songs.size > 1 && songs.all { it.albumId == first.albumId && it.albumId > 0L } ->
                albumDescriptor(first.albumId, normalizedName.ifBlank { first.album })
            else -> QueueContextDescriptor(
                queueId = if (normalizedName.isBlank() || normalizedName == "None") {
                    library()
                } else {
                    "context:${normalizedName.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
                },
                title = normalizedName.ifBlank { "All Songs" },
                sourceType = if (normalizedName.isBlank() || normalizedName == "None") {
                    QueueSourceType.LIBRARY
                } else {
                    QueueSourceType.CUSTOM
                },
                contextRef = normalizedName.takeIf { it.isNotBlank() },
            )
        }
    }
}

/**
 * Lightweight projection for rendering saved queues in the Switcher, Home Resume shelf,
 * detail screen Resume pills, Android Auto, and shortcuts without loading all track rows.
 */
@Immutable
data class PlaybackQueueSummary(
    val queueId: String,
    val title: String,
    val sourceType: QueueSourceType,
    val contextRef: String? = null,
    val playlistId: String? = null,
    val trackCount: Int = 0,
    val currentIndex: Int = 0,
    val currentMediaId: String? = null,
    val currentTitle: String? = null,
    val currentArtist: String? = null,
    val currentArtworkUri: String? = null,
    val currentDurationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val remainingDurationMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val isPinned: Boolean = false,
    val isLocked: Boolean = false,
    val syncMode: QueueSyncMode = QueueSyncMode.LIVE_SYNC,
    val finishAction: QueueFinishAction = QueueFinishAction.STOP,
    val chainTargetQueueId: String? = null,
    val playbackSpeed: Float? = null,
    val isActive: Boolean = false,
    val hasStreamingItems: Boolean = false,
    val artworkUris: ImmutableList<String> = persistentListOf(),
    val lastPlayedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val createdAtMs: Long = 0L,
) {
    val safeCurrentIndex: Int
        get() = if (trackCount <= 0) 0 else currentIndex.coerceIn(0, trackCount - 1)

    val remainingTrackCount: Int
        get() = if (trackCount <= 0) 0 else (trackCount - safeCurrentIndex).coerceAtLeast(0)

    val hasResumableProgress: Boolean
        get() = trackCount > 0 && (safeCurrentIndex > 0 || currentPositionMs > 1_500L)
}

/**
 * Full loaded representation of a saved queue including its active and original song orders.
 */
@Immutable
data class PlaybackQueueDetail(
    val summary: PlaybackQueueSummary,
    val songs: List<Song>,
    val originalSongs: List<Song>,
    val originalPlaylistIds: List<String?>,
)

/**
 * Pending action blocked by a queue with Strict Cursor Lock enabled.
 */
sealed interface LockedQueueBlockedAction {
    data class PlayTrackInContext(
        val song: Song,
        val songs: List<Song>,
        val descriptor: QueueContextDescriptor,
        val shuffled: Boolean = false,
    ) : LockedQueueBlockedAction

    data class MutateQueue(
        val queueId: String = "",
        val label: String,
        val onProceedAfterUnlock: suspend (targetQueueId: String) -> Unit,
    ) : LockedQueueBlockedAction
}

@Immutable
data class QueueLockPromptState(
    val queueId: String,
    val queueTitle: String,
    val actionLabel: String,
)
