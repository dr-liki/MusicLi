package com.drliki.MusicLi.data.service

import android.content.Context
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.database.EngagementDao
import com.drliki.MusicLi.data.model.Album
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.PlaylistPreferencesRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import androidx.media3.common.MediaItem
import com.drliki.MusicLi.utils.MediaItemBuilder
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutoMediaBrowseTreeTest {

    @Test
    fun `paginate returns accurate page slices and handles bounds safely`() {
        val items = (1..10).toList()

        assertEquals(listOf(1, 2, 3), AutoMediaBrowseTree.paginate(items, page = 0, pageSize = 3))
        assertEquals(listOf(4, 5, 6), AutoMediaBrowseTree.paginate(items, page = 1, pageSize = 3))
        assertEquals(listOf(10), AutoMediaBrowseTree.paginate(items, page = 3, pageSize = 3))
        assertEquals(emptyList<Int>(), AutoMediaBrowseTree.paginate(items, page = 4, pageSize = 3))
        assertEquals(items, AutoMediaBrowseTree.paginate(items, page = 0, pageSize = 0))
    }

    @Test
    fun `isContainerId identifies browse folders and typed containers only`() {
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.ROOT_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.MIXES_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.RECENTS_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.LIKED_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.ALBUMS_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.ARTISTS_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.PLAYLISTS_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.GENRES_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.FOLDERS_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.ALL_SONGS_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.DAILY_MIX_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.YOUR_MIX_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.RECENTLY_ADDED_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId(AutoMediaBrowseTree.SHUFFLE_ALL_ID))
        assertTrue(AutoMediaBrowseTree.isContainerId("${AutoMediaBrowseTree.ALBUM_PREFIX}42"))
        assertTrue(AutoMediaBrowseTree.isContainerId("${AutoMediaBrowseTree.ARTIST_PREFIX}99"))
        assertTrue(AutoMediaBrowseTree.isContainerId("${AutoMediaBrowseTree.PLAYLIST_PREFIX}abc"))
        assertTrue(AutoMediaBrowseTree.isContainerId("${AutoMediaBrowseTree.GENRE_PREFIX}Tamil"))
        assertTrue(AutoMediaBrowseTree.isContainerId("${AutoMediaBrowseTree.FOLDER_PREFIX}/storage/Music"))
        assertTrue(AutoMediaBrowseTree.isContainerId("${AutoMediaBrowseTree.SHUFFLE_PREFIX}auto_album:42"))
        assertFalse(AutoMediaBrowseTree.isContainerId("123456"))
    }

    @Test
    fun `contextual media id encodes and decodes container and song id cleanly`() {
        val rawContainer = "${AutoMediaBrowseTree.FOLDER_PREFIX}/storage/emulated/0/My Music"
        val rawSongId = "123|special"
        val encoded = AutoMediaBrowseTree.buildContextualMediaId(rawContainer, rawSongId)
        val parsed = AutoMediaBrowseTree.parseContextualMediaId(encoded)

        assertNotNull(parsed)
        assertEquals(rawContainer, parsed?.containerId)
        assertEquals(rawSongId, parsed?.songId)
        assertNull(AutoMediaBrowseTree.parseContextualMediaId("123456"))
    }

    @Test
    fun `root branding is MusicLi and offline-only hides streaming tracks from Auto`() = runTest {
        mockkObject(MediaItemBuilder)
        try {
            every { MediaItemBuilder.externalControllerArtworkUri(any(), any()) } returns null
            every { MediaItemBuilder.buildForExternalController(any(), any()) } answers {
                val song = secondArg<Song>()
                MediaItem.Builder().setMediaId(song.id).build()
            }

            val context = mockk<Context>(relaxed = true)
            every { context.getString(R.string.app_name) } returns "MusicLi"
            every { context.packageName } returns "com.drliki.MusicLi"

            val localSong = sampleSong(id = "101", title = "Local Track", contentUri = "content://media/external/audio/media/101")
            val remoteSong = sampleSong(id = "saavn_abc", title = "Stream Track", contentUri = "https://stream.example/track.mp3")

            val musicRepository = mockk<MusicRepository>(relaxed = true)
            coEvery { musicRepository.getAllSongsOnce() } returns listOf(localSong, remoteSong)
            coEvery { musicRepository.searchPlaylists(any()) } returns listOf(
                Playlist(id = "p1", name = "Road Mix", songIds = listOf("101", "saavn_abc")),
                Playlist(id = "p2", name = "Cloud Only", songIds = listOf("saavn_abc")),
            )
            every { musicRepository.searchArtists(any()) } returns flowOf(listOf(Artist(id = 1L, name = "A. R. Rahman", songCount = 4)))
            every { musicRepository.searchAlbums(any(), any()) } returns flowOf(
                listOf(
                    Album(
                        id = 2L,
                        title = "Alaipayuthey",
                        artist = "A. R. Rahman",
                        year = 2000,
                        dateAdded = 0L,
                        albumArtUriString = null,
                        songCount = 8,
                    )
                )
            )
            every { musicRepository.searchSongs(any()) } returns flowOf(listOf(localSong, remoteSong))

            val playlistPrefs = mockk<PlaylistPreferencesRepository>(relaxed = true)
            every { playlistPrefs.userPlaylistsFlow } returns flowOf(emptyList())

            val engagementDao = mockk<EngagementDao>(relaxed = true)
            val userPrefs = mockk<UserPreferencesRepository>(relaxed = true)
            every { userPrefs.androidAutoOfflineOnlyFlow } returns flowOf(true)
            val multiQueueRepo = mockk<MultiQueueRepository>(relaxed = true)
            coEvery { multiQueueRepo.getAllQueuesOnce() } returns listOf(
                PlaybackQueueSummary(
                    queueId = "album:2",
                    title = "Alaipayuthey",
                    sourceType = QueueSourceType.ALBUM,
                    trackCount = 8,
                    currentIndex = 2,
                    currentTitle = "Pachai Nirame",
                    hasStreamingItems = false,
                ),
                PlaybackQueueSummary(
                    queueId = "explore",
                    title = "Explore",
                    sourceType = QueueSourceType.EXPLORE,
                    trackCount = 4,
                    hasStreamingItems = true,
                ),
            )

            val tree = AutoMediaBrowseTree(
                context = context,
                musicRepository = musicRepository,
                playlistPreferencesRepository = playlistPrefs,
                engagementDao = engagementDao,
                userPreferencesRepository = userPrefs,
                multiQueueRepository = multiQueueRepo,
            )

            assertEquals("MusicLi", tree.getLibraryRootItem().mediaMetadata.title?.toString())
            assertTrue(AutoMediaBrowseTree.isLocalSong(localSong))
            assertFalse(AutoMediaBrowseTree.isLocalSong(remoteSong))

            val allSongs = tree.getChildren(AutoMediaBrowseTree.ALL_SONGS_ID, page = 0, pageSize = 20).value!!
            assertEquals(1, allSongs.size)
            val expectedContextId = AutoMediaBrowseTree.buildContextualMediaId(AutoMediaBrowseTree.ALL_SONGS_ID, "101")
            assertEquals(expectedContextId, allSongs[0].mediaId)

            val searchResults = tree.getSearchResult("Track", page = 0, pageSize = 20).value!!
            assertTrue(searchResults.any { it.mediaId == "${AutoMediaBrowseTree.PLAYLIST_PREFIX}p1" })
            assertFalse(searchResults.any { it.mediaId == "${AutoMediaBrowseTree.PLAYLIST_PREFIX}p2" })
            assertTrue(searchResults.any { it.mediaId == "101" })
            assertFalse(searchResults.any { it.mediaId == "saavn_abc" })

            val savedQueues = tree.getChildren(AutoMediaBrowseTree.SAVED_QUEUES_ID, page = 0, pageSize = 20).value!!
            assertEquals(1, savedQueues.size)
            assertEquals("${AutoMediaBrowseTree.SAVED_QUEUE_PREFIX}album:2", savedQueues[0].mediaId)
        } finally {
            unmockkObject(MediaItemBuilder)
        }
    }

    private fun sampleSong(id: String, title: String, contentUri: String): Song = Song(
        id = id,
        title = title,
        artist = "Artist",
        artistId = 1L,
        artists = emptyList(),
        album = "Album",
        albumId = 1L,
        albumArtist = null,
        path = "/music/$id.mp3",
        contentUriString = contentUri,
        albumArtUriString = null,
        duration = 180_000L,
        genre = "Pop",
        lyrics = null,
        isFavorite = false,
        trackNumber = 1,
        year = 2024,
        dateAdded = 1_700_000_000L,
        mimeType = "audio/mpeg",
        bitrate = 320,
        sampleRate = 44100,
    )
}
