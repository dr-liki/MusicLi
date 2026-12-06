package com.drliki.MusicLi.utils

import com.drliki.MusicLi.data.model.FolderSource
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.Song
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MultiQueueOperationsTest {

    private fun song(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        albumId: Long = 1L,
        trackNumber: Int = 1,
        duration: Long = 180_000L,
        dateAdded: Long = 100L,
        contentUri: String = "content://media/$id",
        jellyfinId: String? = null,
        navidromeId: String? = null,
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        artistId = 10L,
        album = album,
        albumId = albumId,
        contentUriString = contentUri,
        albumArtUriString = "art://$id",
        duration = duration,
        genre = "Pop",
        path = "/storage/emulated/0/Music/$id.mp3",
        mimeType = "audio/mpeg",
        trackNumber = trackNumber,
        dateAdded = dateAdded,
        bitrate = null,
        sampleRate = null,
        jellyfinId = jellyfinId,
        navidromeId = navidromeId,
    )

    @Test
    fun `QueueKey normalizes nested folder paths and separates storage sources`() {
        val internalA = QueueKey.folder(FolderSource.INTERNAL, "/storage/emulated/0/Music/Rock/")
        val internalB = QueueKey.folder(FolderSource.INTERNAL, "/storage/emulated/0/Music/Rock")
        val nested = QueueKey.folder(FolderSource.INTERNAL, "/storage/emulated/0/Music/Rock/Live")
        val sdCard = QueueKey.folder(FolderSource.SD_CARD, "/storage/emulated/0/Music/Rock")

        assertEquals(internalA, internalB)
        assertTrue(internalA != nested)
        assertTrue(internalA != sdCard)
    }

    @Test
    fun `QueueKey inferFromSongs routes Explore, Jellyfin, Navidrome, and Mixes cleanly`() {
        val exploreSong = song("saavn_123", "Saavn Hit", contentUri = "https://stream.saavn/123")
        assertEquals(QueueSourceType.EXPLORE, QueueKey.inferFromSongs(listOf(exploreSong), "Search").sourceType)
        assertEquals(QueueKey.explore(), QueueKey.inferFromSongs(listOf(exploreSong), "Search").queueId)

        val jellyfinSong = song("jellyfin_1", "JF Song", jellyfinId = "jf-1")
        assertEquals(QueueSourceType.JELLYFIN, QueueKey.inferFromSongs(listOf(jellyfinSong), "Jellyfin").sourceType)
        assertEquals(QueueKey.jellyfin(), QueueKey.inferFromSongs(listOf(jellyfinSong), "Jellyfin").queueId)

        val navidromeSong = song("navidrome_1", "NV Song", navidromeId = "nv-1")
        assertEquals(QueueSourceType.NAVIDROME, QueueKey.inferFromSongs(listOf(navidromeSong), "Navidrome").sourceType)
        assertEquals(QueueKey.navidrome(), QueueKey.inferFromSongs(listOf(navidromeSong), "Navidrome").queueId)

        assertEquals(QueueKey.mixDaily(), QueueKey.inferFromSongs(emptyList(), "Daily Mix").queueId)
        assertEquals(QueueKey.mixRising(), QueueKey.inferFromSongs(emptyList(), "Rising This Week").queueId)
        assertEquals(QueueKey.mixRediscover(), QueueKey.inferFromSongs(emptyList(), "Rediscover Favorites").queueId)
        assertEquals(QueueKey.mixRecentlyAdded(), QueueKey.inferFromSongs(emptyList(), "Recently Added").queueId)
    }

    @Test
    fun `sortSongs preserves active song cursor across sorting`() {
        val songs = listOf(
            song("c", "Charlie", trackNumber = 3),
            song("a", "Alpha", trackNumber = 1),
            song("b", "Bravo", trackNumber = 2),
        )
        // Currently playing "c" at index 0 -> should move to index 2 after TITLE_ASC sort.
        val result = MultiQueueOperations.sortSongs(songs, currentIndex = 0, QueueSortOption.TITLE_ASC)
        assertEquals(listOf("a", "b", "c"), result.songs.map { it.id })
        assertEquals(2, result.currentIndex)
    }

    @Test
    fun `reverseSongs flips list and mirrors cursor index`() {
        val songs = listOf(song("1", "One"), song("2", "Two"), song("3", "Three"), song("4", "Four"))
        val result = MultiQueueOperations.reverseSongs(songs, currentIndex = 1) // "2"
        assertEquals(listOf("4", "3", "2", "1"), result.songs.map { it.id })
        assertEquals(2, result.currentIndex)
    }

    @Test
    fun `deduplicateSongs keeps active occurrence of duplicated track`() {
        val songs = listOf(
            song("1", "First"),
            song("2", "Repeated"),
            song("3", "Middle"),
            song("2", "Repeated"),
        )
        // Active track is the second occurrence of "2" at index 3.
        val result = MultiQueueOperations.deduplicateSongs(songs, currentIndex = 3)
        assertEquals(listOf("1", "3", "2"), result.songs.map { it.id })
        assertEquals(2, result.currentIndex)
    }

    @Test
    fun `clearPlayedSongs removes tracks before cursor and resets index to zero`() {
        val songs = listOf(song("1", "One"), song("2", "Two"), song("3", "Three"))
        val result = MultiQueueOperations.clearPlayedSongs(songs, currentIndex = 1)
        assertEquals(listOf("2", "3"), result.songs.map { it.id })
        assertEquals(0, result.currentIndex)
    }

    @Test
    fun `reconcileLiveSync keeps existing order, updates metadata, drops deleted, appends new`() {
        val old1 = song("1", "Old Title 1")
        val old2 = song("2", "Removed Song")
        val old3 = song("3", "Kept Song")
        val updated1 = song("1", "Updated Title 1")
        val updated3 = song("3", "Updated Title 3")
        val new4 = song("4", "Brand New Song")

        val reconciled = MultiQueueOperations.reconcileLiveSync(
            savedSongs = listOf(old3, old2, old1),
            latestContextSongs = listOf(updated1, updated3, new4),
            currentIndex = 2,
            currentMediaId = "1",
        )
        assertEquals(listOf("3", "1", "4"), reconciled.songs.map { it.id })
        assertEquals("Updated Title 1", reconciled.songs[1].title)
        assertEquals(1, reconciled.currentIndex)
    }

    @Test
    fun `computeRemainingDurationMs subtracts elapsed position from active track`() {
        val songs = listOf(
            song("1", "One", duration = 100_000L),
            song("2", "Two", duration = 200_000L),
            song("3", "Three", duration = 50_000L),
        )
        val remaining = MultiQueueOperations.computeRemainingDurationMs(
            songs = songs,
            currentIndex = 1,
            currentPositionMs = 40_000L,
        )
        assertEquals(210_000L, remaining)
    }

    @Test
    fun `splitAt divides queue cleanly and adjusts kept cursor`() {
        val songs = listOf(song("1", "One"), song("2", "Two"), song("3", "Three"), song("4", "Four"))
        val afterTwo = MultiQueueOperations.splitAt(songs, currentIndex = 0, splitIndex = 2, includeSplitTrack = true)
        assertEquals(listOf("1", "2"), afterTwo.keptSongs.map { it.id })
        assertEquals(listOf("3", "4"), afterTwo.splitSongs.map { it.id })
        assertEquals(0, afterTwo.keptCurrentIndex)

        val splitAfterCurrent = MultiQueueOperations.splitAt(songs, currentIndex = 2, splitIndex = 0, includeSplitTrack = true)
        assertTrue(splitAfterCurrent.keptSongs.isEmpty())
        assertEquals(0, splitAfterCurrent.keptCurrentIndex)
        assertEquals(4, splitAfterCurrent.splitSongs.size)
    }

    @Test
    fun `reconcileLiveSync preserves duplicate song occurrences and newly added duplicates`() {
        val s1a = song("1", "One A")
        val s1b = song("1", "One B")
        val s2 = song("2", "Two")
        val latest = listOf(s1a, s2, s1b)
        val reconciled = MultiQueueOperations.reconcileLiveSync(
            savedSongs = listOf(song("2", "Old Two"), song("1", "Old One")),
            latestContextSongs = latest,
            currentIndex = 1,
            currentMediaId = "1",
        )
        assertEquals(listOf("2", "1", "1"), reconciled.songs.map { it.id })
        assertEquals("One A", reconciled.songs[1].title)
        assertEquals("One B", reconciled.songs[2].title)
    }

    @Test
    fun `QueueKey decodes folder_playlist URI paths and supports Explore collections`() {
        val folderKey = QueueKey.folder(FolderSource.INTERNAL, "/storage/emulated/0/Tamil Songs")
        val encodedPlaylistKey = QueueKey.playlist("folder_playlist:%2Fstorage%2Femulated%2F0%2FTamil%20Songs")
        assertEquals(folderKey, encodedPlaylistKey)

        val exploreAlbumDesc = QueueKey.exploreAlbumDescriptor("alb_123", "Vikram")
        assertEquals(QueueKey.exploreAlbum("alb_123"), exploreAlbumDesc.queueId)
        assertEquals(QueueSourceType.EXPLORE, exploreAlbumDesc.sourceType)
        assertEquals(QueueKey.mixHeavyRotation(), QueueKey.inferFromSongs(emptyList(), "Heavy Rotation").queueId)
    }
}
