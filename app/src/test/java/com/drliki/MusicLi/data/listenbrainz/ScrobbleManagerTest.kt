package com.drliki.MusicLi.data.listenbrainz

import com.drliki.MusicLi.data.database.JellyfinDao
import com.drliki.MusicLi.data.database.JellyfinSongEntity
import com.drliki.MusicLi.data.database.ListenBrainzDao
import com.drliki.MusicLi.data.database.ListenBrainzSource
import com.drliki.MusicLi.data.database.MusicDao
import com.drliki.MusicLi.data.database.NavidromeDao
import com.drliki.MusicLi.data.database.NavidromeSongEntity
import com.drliki.MusicLi.data.database.PixelPlayerDatabase
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.ListenBrainzPreferencesRepository
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScrobbleManagerTest {

    @Test
    fun `resolveAdmittedSong resolves saavn navidrome and jellyfin streams when enabled`() = runTest {
        val musicDao = mockk<MusicDao>(relaxed = true)
        val navidromeDao = mockk<NavidromeDao>()
        val jellyfinDao = mockk<JellyfinDao>()
        val database = mockk<PixelPlayerDatabase>()
        every { database.navidromeDao() } returns navidromeDao
        every { database.jellyfinDao() } returns jellyfinDao

        val statsRepo = mockk<PlaybackStatsRepository>()
        val listenBrainzDao = mockk<ListenBrainzDao>(relaxed = true)
        coEvery { listenBrainzDao.count() } returns 0
        val listenBrainzRepo = mockk<ListenBrainzRepository>(relaxed = true)
        every { listenBrainzRepo.isAuthorized() } returns false
        val prefs = mockk<ListenBrainzPreferencesRepository>()

        val navSong = NavidromeSongEntity(
            id = "__library___42",
            navidromeId = "42",
            playlistId = "__library__",
            title = "Subsonic Track",
            artist = "Sub Artist",
            artistId = "a1",
            album = "Sub Album",
            albumId = "al1",
            coverArtId = null,
            duration = 200_000L,
            trackNumber = 1,
            discNumber = 1,
            year = 2024,
            genre = "Rock",
            bitRate = 320,
            mimeType = "audio/flac",
            suffix = "flac",
            path = "/sub/42.flac",
            dateAdded = 1_000L
        )
        val jfSong = JellyfinSongEntity(
            id = "__library___99",
            jellyfinId = "99",
            playlistId = "__library__",
            title = "Jellyfin Track",
            artist = "JF Artist",
            artistId = "ja1",
            album = "JF Album",
            albumId = "jal1",
            duration = 180_000L,
            trackNumber = 1,
            discNumber = 1,
            year = 2024,
            genre = "Pop",
            bitRate = 320,
            mimeType = "audio/mpeg",
            path = "/jf/99.mp3",
            dateAdded = 1_000L
        )
        val saavnSong = Song(
            id = "saavn_xyz",
            title = "Explore Track",
            artist = "Explore Artist",
            artistId = -1L,
            album = "Explore Album",
            albumId = -1L,
            path = "",
            contentUriString = "https://aac.saavncdn.com/xyz.mp4",
            albumArtUriString = null,
            duration = 210_000L,
            mimeType = "audio/mp4",
            bitrate = 320_000,
            sampleRate = 44_100
        )

        every { navidromeDao.getSongsByIds(listOf("__library___42")) } returns flowOf(listOf(navSong))
        every { jellyfinDao.getSongsByIds(listOf("__library___99")) } returns flowOf(listOf(jfSong))
        every { statsRepo.readStreamedSongsByIdsSync(listOf("saavn_xyz")) } returns mapOf("saavn_xyz" to saavnSong)

        coEvery { prefs.isSourceEnabled(ListenBrainzSource.NAVIDROME) } returns true
        coEvery { prefs.isSourceEnabled(ListenBrainzSource.JELLYFIN) } returns false
        coEvery { prefs.isSourceEnabled(ListenBrainzSource.STREAM) } returns true

        val manager = ScrobbleManager(
            musicDao = musicDao,
            database = database,
            playbackStatsRepository = statsRepo,
            listenBrainzDao = listenBrainzDao,
            listenBrainzRepository = listenBrainzRepo,
            listenBrainzPreferences = prefs,
            scope = CoroutineScope(SupervisorJob())
        )

        val admittedNav = manager.resolveAdmittedSong("navidrome___library___42")
        assertEquals("Subsonic Track", admittedNav?.title)
        assertEquals(ListenBrainzSource.NAVIDROME, admittedNav?.source)

        assertNull(manager.resolveAdmittedSong("jellyfin___library___99"))

        val admittedStream = manager.resolveAdmittedSong("saavn_xyz")
        assertEquals("Explore Track", admittedStream?.title)
        assertEquals(ListenBrainzSource.STREAM, admittedStream?.source)
    }

    @Test
    fun `long track requires four minutes`() {
        val tenMinutes = 600_000L
        assertFalse(ScrobbleManager.meetsListenThreshold(listenedMs = 239_999L, trackDurationMs = tenMinutes))
        assertTrue(ScrobbleManager.meetsListenThreshold(listenedMs = 240_000L, trackDurationMs = tenMinutes))
    }

    @Test
    fun `short track requires half its duration`() {
        val threeMinutes = 180_000L
        assertFalse(ScrobbleManager.meetsListenThreshold(listenedMs = 89_999L, trackDurationMs = threeMinutes))
        assertTrue(ScrobbleManager.meetsListenThreshold(listenedMs = 90_000L, trackDurationMs = threeMinutes))
    }

    @Test
    fun `eight minute track still needs only four minutes`() {
        val eightMinutes = 480_000L
        assertTrue(ScrobbleManager.meetsListenThreshold(listenedMs = 240_000L, trackDurationMs = eightMinutes))
    }

    @Test
    fun `unknown duration falls back to four minute rule`() {
        assertFalse(ScrobbleManager.meetsListenThreshold(listenedMs = 239_999L, trackDurationMs = 0L))
        assertTrue(ScrobbleManager.meetsListenThreshold(listenedMs = 240_000L, trackDurationMs = 0L))
        assertFalse(ScrobbleManager.meetsListenThreshold(listenedMs = 200_000L, trackDurationMs = -1L))
    }

    @Test
    fun `zero listening never scrobbles`() {
        assertFalse(ScrobbleManager.meetsListenThreshold(listenedMs = 0L, trackDurationMs = 180_000L))
    }
}
