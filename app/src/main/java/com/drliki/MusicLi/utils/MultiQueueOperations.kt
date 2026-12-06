package com.drliki.MusicLi.utils

import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.Song

/**
 * Pure list-transformation and reconciliation helpers for multi-queue management.
 * Keeps cursor index tracking, live-sync reconciliation, and summary metrics consistent
 * across [com.drliki.MusicLi.data.repository.MultiQueueRepository], UI sheets, and unit tests.
 */
object MultiQueueOperations {

    data class QueueMutationResult(
        val songs: List<Song>,
        val currentIndex: Int,
    )

    data class SplitQueueResult(
        val keptSongs: List<Song>,
        val keptCurrentIndex: Int,
        val splitSongs: List<Song>,
    )

    fun sortSongs(
        songs: List<Song>,
        currentIndex: Int,
        sortOption: QueueSortOption,
    ): QueueMutationResult {
        if (songs.size <= 1) return QueueMutationResult(songs, currentIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0)))
        val safeCurrentIndex = currentIndex.coerceIn(0, songs.lastIndex)
        val currentSongId = songs.getOrNull(safeCurrentIndex)?.id

        val comparator: Comparator<Song> = when (sortOption) {
            QueueSortOption.TITLE_ASC -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.TITLE_DESC -> compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.ARTIST_ASC -> compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.displayArtist }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.ALBUM_ASC -> compareBy<Song, String>(String.CASE_INSENSITIVE_ORDER) { it.album }
                .thenBy { it.discNumber ?: 1 }
                .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.TRACK_NUMBER_ASC -> compareBy<Song> { it.discNumber ?: 1 }
                .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.DURATION_ASC -> compareBy<Song> { it.duration }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.DURATION_DESC -> compareByDescending<Song> { it.duration }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            QueueSortOption.DATE_ADDED_DESC -> compareByDescending<Song> { it.dateAdded }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        }

        val sorted = songs.sortedWith(comparator)
        val newIndex = currentSongId?.let { id ->
            sorted.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        } ?: 0
        return QueueMutationResult(sorted, newIndex)
    }

    fun reverseSongs(songs: List<Song>, currentIndex: Int): QueueMutationResult {
        if (songs.size <= 1) return QueueMutationResult(songs, currentIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0)))
        val safeCurrentIndex = currentIndex.coerceIn(0, songs.lastIndex)
        val reversed = songs.asReversed().toList()
        val newIndex = (songs.lastIndex - safeCurrentIndex).coerceIn(0, reversed.lastIndex)
        return QueueMutationResult(reversed, newIndex)
    }

    fun deduplicateSongs(songs: List<Song>, currentIndex: Int): QueueMutationResult {
        if (songs.size <= 1) return QueueMutationResult(songs, currentIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0)))
        val safeCurrentIndex = currentIndex.coerceIn(0, songs.lastIndex)
        val currentSongId = songs.getOrNull(safeCurrentIndex)?.id

        // If the active song appears multiple times, retain its active occurrence when possible.
        val seenIds = HashSet<String>(songs.size)
        val result = ArrayList<Song>(songs.size)
        var newIndex = 0

        for ((idx, song) in songs.withIndex()) {
            if (song.id == currentSongId && idx == safeCurrentIndex) {
                if (seenIds.add(song.id)) {
                    newIndex = result.size
                    result.add(song)
                } else {
                    // Replace earlier duplicate so the cursor stays on the active position.
                    val existingIdx = result.indexOfFirst { it.id == song.id }
                    if (existingIdx >= 0) {
                        result.removeAt(existingIdx)
                    }
                    newIndex = result.size
                    result.add(song)
                }
            } else if (seenIds.add(song.id)) {
                result.add(song)
            }
        }
        return QueueMutationResult(result, newIndex.coerceIn(0, (result.size - 1).coerceAtLeast(0)))
    }

    fun clearPlayedSongs(songs: List<Song>, currentIndex: Int): QueueMutationResult {
        if (songs.isEmpty() || currentIndex <= 0) {
            return QueueMutationResult(songs, currentIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0)))
        }
        val clamped = currentIndex.coerceIn(0, songs.lastIndex)
        return QueueMutationResult(songs.subList(clamped, songs.size).toList(), 0)
    }

    fun splitAt(
        songs: List<Song>,
        currentIndex: Int,
        splitIndex: Int,
        includeSplitTrack: Boolean = true,
    ): SplitQueueResult {
        if (songs.isEmpty()) {
            return SplitQueueResult(emptyList(), 0, emptyList())
        }
        val startIdx = if (includeSplitTrack) {
            splitIndex.coerceIn(0, songs.size)
        } else {
            (splitIndex + 1).coerceIn(0, songs.size)
        }
        val kept = songs.subList(0, startIdx).toList()
        val split = songs.subList(startIdx, songs.size).toList()
        val safeKeptIndex = if (kept.isEmpty()) 0 else currentIndex.coerceIn(0, kept.lastIndex)
        return SplitQueueResult(
            keptSongs = kept,
            keptCurrentIndex = safeKeptIndex,
            splitSongs = split,
        )
    }

    /**
     * Reconciles a Folder/Playlist queue against current library items:
     * - Preserves existing item ordering (including user reorders / shuffles) and duplicate tracks.
     * - Updates metadata/URIs from [latestContextSongs] for retained tracks.
     * - Drops tracks removed from the folder/playlist.
     * - Appends newly discovered tracks at the end.
     * - Keeps cursor anchored to [currentMediaId] (or nearest valid index).
     */
    fun reconcileLiveSync(
        savedSongs: List<Song>,
        latestContextSongs: List<Song>,
        currentIndex: Int,
        currentMediaId: String?,
    ): QueueMutationResult {
        if (latestContextSongs.isEmpty()) {
            return QueueMutationResult(emptyList(), 0)
        }
        if (savedSongs.isEmpty()) {
            return QueueMutationResult(latestContextSongs, 0)
        }

        val availablePool = HashMap<String, ArrayDeque<Song>>(latestContextSongs.size)
        for (song in latestContextSongs) {
            availablePool.getOrPut(song.id) { ArrayDeque() }.addLast(song)
        }
        val merged = ArrayList<Song>(maxOf(savedSongs.size, latestContextSongs.size))

        for (saved in savedSongs) {
            val fresh = availablePool[saved.id]?.removeFirstOrNull() ?: continue
            merged.add(fresh)
        }

        for (candidate in latestContextSongs) {
            val queue = availablePool[candidate.id]
            if (queue != null && queue.isNotEmpty() && queue.first() === candidate) {
                merged.add(queue.removeFirst())
            }
        }

        if (merged.isEmpty()) {
            return QueueMutationResult(emptyList(), 0)
        }

        val resolvedIndex = currentMediaId
            ?.let { id -> merged.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: currentIndex.coerceIn(0, merged.lastIndex)

        return QueueMutationResult(merged, resolvedIndex)
    }

    fun computeRemainingDurationMs(
        songs: List<Song>,
        currentIndex: Int,
        currentPositionMs: Long,
    ): Long {
        if (songs.isEmpty()) return 0L
        val safeIdx = currentIndex.coerceIn(0, songs.lastIndex)
        var remaining = 0L
        for (i in safeIdx until songs.size) {
            val dur = songs[i].duration.coerceAtLeast(0L)
            remaining += if (i == safeIdx) {
                (dur - currentPositionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
            } else {
                dur
            }
        }
        return remaining
    }

    fun extractDistinctArtworkHints(songs: List<Song>, maxCount: Int = 4): List<String> {
        if (songs.isEmpty() || maxCount <= 0) return emptyList()
        val result = ArrayList<String>(maxCount)
        val seen = HashSet<String>(maxCount)
        for (song in songs) {
            val art = song.albumArtUriString?.takeIf { it.isNotBlank() } ?: continue
            if (seen.add(art)) {
                result.add(art)
                if (result.size >= maxCount) break
            }
        }
        return result
    }

    fun hasStreamingTracks(songs: List<Song>): Boolean =
        songs.any { song ->
            song.isExploreStream ||
                !song.navidromeId.isNullOrBlank() ||
                !song.jellyfinId.isNullOrBlank() ||
                song.id.startsWith("navidrome_") ||
                song.id.startsWith("jellyfin_") ||
                song.contentUriString.startsWith("http", ignoreCase = true)
        }
}
