package com.drliki.MusicLi.data.explore

import androidx.media3.common.Player
import com.drliki.MusicLi.data.model.QueueSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreMelodifyEnhancementsTest {

    @Test
    fun `deep link parser handles song album artist and featured playlist urls`() {
        assertTrue(ExploreDeepLinkParser.isSupportedUrl("https://www.jiosaavn.com/song/kesariya/abc123"))
        assertTrue(ExploreDeepLinkParser.isSupportedUrl("https://jiosaavn.com/album/brahmastra/xyz789"))
        assertTrue(ExploreDeepLinkParser.isSupportedUrl("https://www.jiosaavn.com/artist/arijit-singh/art01"))
        assertTrue(ExploreDeepLinkParser.isSupportedUrl("https://www.jiosaavn.com/featured/top-hits/pl99"))
        assertFalse(ExploreDeepLinkParser.isSupportedUrl("https://example.com/song/kesariya/abc123"))

        val parsed = ExploreDeepLinkParser.parsePath(
            listOf("album", "kantara-hindi", "ETr7Yvr8Oog_"),
            "https://www.jiosaavn.com/album/kantara-hindi/ETr7Yvr8Oog_",
        )
        assertNotNull(parsed)
        assertEquals(ExploreDeepLinkType.ALBUM, parsed?.type)
        assertEquals("ETr7Yvr8Oog_", parsed?.token)
        assertNull(ExploreDeepLinkParser.parsePath(listOf("unknown", "x"), "https://jiosaavn.com/unknown/x"))
    }

    @Test
    fun `recommendation engine filters excluded ids and remastered title duplicates`() {
        fun song(id: String, title: String, artist: String) = ExploreSong(
            id = id,
            title = title,
            artist = artist,
            albumArtist = artist,
            albumId = "alb",
            albumName = "Test",
            year = 2024,
            releaseDate = null,
            durationSeconds = 200,
            language = "english",
            label = null,
            copyright = null,
            hasLyrics = false,
            lyricsText = null,
            artworkUrl = null,
            thumbnailUrl = null,
            streamUrlsByQuality = emptyMap(),
            saavnUrl = null,
        )
        val input = listOf(
            song("seed", "Yellow", "Coldplay"),
            song("dup1", "Yellow (Remastered)", "Coldplay"),
            song("ok1", "Yellow", "Coldplay"),
            song("ok2", "Fix You", "Coldplay"),
            song("ok3", "Fix You", "Coldplay, Chris Martin"),
            song("ok4", "Clocks", "Coldplay"),
        )
        val out = ExploreRecommendationEngine.filterUnique(
            candidates = input,
            excludedIds = setOf("seed"),
            limit = 10,
        )
        assertEquals(listOf("dup1", "ok2", "ok4"), out.map { it.id })
    }

    @Test
    fun `popular playlists exclude ids already shown in featured playlists`() {
        fun pl(id: String, title: String) = ExplorePlaylist(
            id = id,
            title = title,
            subtitle = "",
            language = "english",
            songCount = 10,
            artworkUrl = null,
        )
        val (featured, popular) = splitFeaturedAndPopularPlaylists(
            featured = listOf(pl("1", "A"), pl("2", "B")),
            candidates = listOf(pl("2", "B"), pl("3", "C"), pl("3", "C dup"), pl("4", "D")),
            limit = 10,
        )
        assertEquals(listOf("1", "2"), featured.map { it.id })
        assertEquals(listOf("3", "4"), popular.map { it.id })
    }

    @Test
    fun `extractSlugQueryFromDeepLink derives search fallback query`() {
        assertEquals(
            "kantara hindi",
            extractSlugQueryFromDeepLink("https://www.jiosaavn.com/album/kantara-hindi/ETr7Yvr8Oog_"),
        )
        assertEquals(
            "top hits 2026",
            extractSlugQueryFromDeepLink("https://www.jiosaavn.com/s/playlist/top-hits-2026/abc123?from=share"),
        )
        assertNull(extractSlugQueryFromDeepLink("https://www.jiosaavn.com/song/onlytoken"))
    }

    @Test
    fun `shouldReplenishExploreQueue enforces threshold repeat mode and source type`() {
        val queue = listOf("a", "b", "c", "d", "e")
        assertFalse(
            shouldReplenishExploreQueue(
                autoPlayEnabled = false,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_OFF,
                queueIds = queue,
                currentSongId = "e",
            )
        )
        assertFalse(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.LIBRARY,
                repeatMode = Player.REPEAT_MODE_OFF,
                queueIds = queue,
                currentSongId = "e",
            )
        )
        assertFalse(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_ALL,
                queueIds = queue,
                currentSongId = "e",
            )
        )
        assertFalse(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_ONE,
                queueIds = queue,
                currentSongId = "e",
            )
        )
        assertFalse(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_OFF,
                queueIds = queue,
                currentSongId = "b", // 3 remaining
            )
        )
        assertTrue(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_OFF,
                queueIds = queue,
                currentSongId = "c", // 2 remaining
            )
        )
        assertTrue(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_OFF,
                queueIds = queue,
                currentSongId = "e", // 0 remaining
            )
        )
        assertFalse(
            shouldReplenishExploreQueue(
                autoPlayEnabled = true,
                queueSourceType = QueueSourceType.EXPLORE,
                repeatMode = Player.REPEAT_MODE_OFF,
                queueIds = queue,
                currentSongId = "missing",
            )
        )
    }
}
