package com.drliki.MusicLi.data.metadata

import com.drliki.MusicLi.data.explore.JioSaavnApiClient
import com.drliki.MusicLi.data.model.FavoriteProviderFilter
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.PlaylistSourceTag
import com.drliki.MusicLi.data.model.availablePlaylistSourceTags
import com.drliki.MusicLi.data.model.nextPlaylistSourceFilter
import com.drliki.MusicLi.data.model.providerOfSongId
import com.drliki.MusicLi.data.model.resolvePlaylistSourceTag
import com.drliki.MusicLi.data.network.deezer.DeezerApiService
import com.drliki.MusicLi.data.network.deezer.DeezerError
import com.drliki.MusicLi.data.network.deezer.DeezerPlaylist
import com.drliki.MusicLi.data.network.deezer.DeezerPlaylistSearchResponse
import com.drliki.MusicLi.data.network.deezer.DeezerTrack
import com.drliki.MusicLi.data.network.deezer.DeezerTrackAlbum
import com.drliki.MusicLi.data.network.deezer.DeezerTrackArtist
import com.drliki.MusicLi.data.network.deezer.DeezerTrackSearchResponse
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProviderSourceAndDeezerFallbackTest {

    @Test
    fun `musicbrainz is removed from OnlineTagProvider entries`() {
        assertFalse(OnlineTagProvider.entries.any { it.name == "MUSICBRAINZ" })
        assertEquals(listOf(OnlineTagProvider.ITUNES, OnlineTagProvider.JIOSAAVN, OnlineTagProvider.DEEZER), OnlineTagProvider.entries)
    }

    @Test
    fun `deezer falls back to playlist tracks when direct search is geo-blocked`() = runTest {
        val deezerApi = mockk<DeezerApiService>()
        coEvery { deezerApi.searchTracks("All The Stars", 12) } returns DeezerTrackSearchResponse(data = emptyList(), total = 111)
        coEvery { deezerApi.searchPlaylists("All The Stars", 3) } returns DeezerPlaylistSearchResponse(
            data = listOf(DeezerPlaylist(id = 42L, title = "Hits", trackCount = 10)),
            total = 1,
        )
        coEvery { deezerApi.getPlaylistTracks(42L, 50) } returns DeezerTrackSearchResponse(
            data = listOf(
                DeezerTrack(
                    id = 99L,
                    title = "All The Stars",
                    durationSeconds = 232,
                    artist = DeezerTrackArtist(1L, "Kendrick Lamar"),
                    album = DeezerTrackAlbum(2L, "Black Panther", coverXl = "https://cdn/xl.jpg"),
                )
            ),
            total = 1,
        )
        val repo = OnlineTagSearchRepository(
            itunesApi = mockk(relaxed = true),
            jioSaavnApiClient = mockk<JioSaavnApiClient>(relaxed = true),
            deezerApi = deezerApi,
            userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true),
            okHttpClient = OkHttpClient(),
        )

        val result = repo.search(
            query = "All The Stars",
            expectedTitle = "All The Stars",
            expectedArtist = "Kendrick Lamar",
            expectedAlbum = "Black Panther",
            expectedDurationMs = 232_000L,
            selectedProvider = OnlineTagProvider.DEEZER,
        )

        assertEquals(1, result.candidates.size)
        assertEquals("https://cdn/xl.jpg", result.candidates.single().artworkUrl)
        assertTrue(result.providerErrors.isEmpty())
    }

    @Test
    fun `deezer reports error on HTTP 200 error payload`() = runTest {
        val deezerApi = mockk<DeezerApiService>()
        coEvery { deezerApi.searchTracks("Test", 12) } returns DeezerTrackSearchResponse(
            data = null,
            total = 0,
            error = DeezerError(type = "Exception", message = "Quota limit exceeded", code = 4),
        )
        val repo = OnlineTagSearchRepository(
            itunesApi = mockk(relaxed = true),
            jioSaavnApiClient = mockk<JioSaavnApiClient>(relaxed = true),
            deezerApi = deezerApi,
            userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true),
            okHttpClient = OkHttpClient(),
        )

        val result = repo.search("Test", "Test", "Artist", null, null, OnlineTagProvider.DEEZER)
        assertTrue(result.candidates.isEmpty())
        assertEquals("Quota limit exceeded", result.providerErrors[OnlineTagProvider.DEEZER])
    }

    @Test
    fun `deezer reports unavailable in region when geo-blocked and playlist fallback empty`() = runTest {
        val deezerApi = mockk<DeezerApiService>()
        coEvery { deezerApi.searchTracks("Obscure", 12) } returns DeezerTrackSearchResponse(data = emptyList(), total = 25)
        coEvery { deezerApi.searchPlaylists("Obscure", 3) } returns DeezerPlaylistSearchResponse(data = emptyList(), total = 0)
        val repo = OnlineTagSearchRepository(
            itunesApi = mockk(relaxed = true),
            jioSaavnApiClient = mockk<JioSaavnApiClient>(relaxed = true),
            deezerApi = deezerApi,
            userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true),
            okHttpClient = OkHttpClient(),
        )

        val result = repo.search("Obscure", "Obscure", "Nobody", null, null, OnlineTagProvider.DEEZER)
        assertTrue(result.candidates.isEmpty())
        assertEquals("Unavailable in your region", result.providerErrors[OnlineTagProvider.DEEZER])
    }

    @Test
    fun `providerOfSongId and resolvePlaylistSourceTag classify all sources with Smart Mix priority`() {
        assertEquals(FavoriteProviderFilter.JIOSAAVN, providerOfSongId("saavn_abc123"))
        assertEquals(FavoriteProviderFilter.NAVIDROME, providerOfSongId((-9_000_000_123_456L).toString()))
        assertEquals(FavoriteProviderFilter.JELLYFIN, providerOfSongId((-12_000_000_123_456L).toString()))
        assertEquals(FavoriteProviderFilter.LOCAL, providerOfSongId("12345"))

        val localAndSaavn = Playlist("p1", "Mixed", listOf("12345", "saavn_1"), source = "LOCAL")
        assertEquals(PlaylistSourceTag.MIX, resolvePlaylistSourceTag(localAndSaavn, isSmartMix = false))
        assertEquals(PlaylistSourceTag.SMART_MIX, resolvePlaylistSourceTag(localAndSaavn, isSmartMix = true))

        val smartRule = Playlist("p2", "Top", listOf("12345"), source = "SMART:top_played")
        assertEquals(PlaylistSourceTag.SMART, resolvePlaylistSourceTag(smartRule, isSmartMix = false))

        val saavnOnly = Playlist("p3", "Tamil", listOf("saavn_1", "saavn_2"), source = "LOCAL")
        assertEquals(PlaylistSourceTag.JIOSAAVN, resolvePlaylistSourceTag(saavnOnly, isSmartMix = false))

        val emptyExplore = Playlist("p4", "Saved", emptyList(), source = "EXPLORE")
        assertEquals(PlaylistSourceTag.JIOSAAVN, resolvePlaylistSourceTag(emptyExplore, isSmartMix = false))

        assertEquals(
            listOf(
                com.drliki.MusicLi.data.model.LikedSourceFilter.JIOSAAVN,
                com.drliki.MusicLi.data.model.LikedSourceFilter.OFFLINE,
                com.drliki.MusicLi.data.model.LikedSourceFilter.ONLINE,
                com.drliki.MusicLi.data.model.LikedSourceFilter.ALL,
            ),
            listOf(
                com.drliki.MusicLi.data.model.LikedSourceFilter.ALL.next(),
                com.drliki.MusicLi.data.model.LikedSourceFilter.JIOSAAVN.next(),
                com.drliki.MusicLi.data.model.LikedSourceFilter.OFFLINE.next(),
                com.drliki.MusicLi.data.model.LikedSourceFilter.ONLINE.next(),
            ),
        )
    }

    @Test
    fun `availablePlaylistSourceTags and nextPlaylistSourceFilter cycle only populated tags`() {
        val playlists = listOf(
            Playlist("p1", "Local", listOf("100"), source = "LOCAL"),
            Playlist("p2", "Explore", listOf("saavn_1"), source = "LOCAL"),
            Playlist("p3", "Mixed", listOf("100", "saavn_2"), source = "LOCAL"),
            Playlist("p4", "Smart Mix", listOf("100", "saavn_3"), source = "LOCAL"),
        )
        val available = availablePlaylistSourceTags(playlists, smartMixPlaylistIds = setOf("p4"))
        assertEquals(
            listOf(
                PlaylistSourceTag.LOCAL,
                PlaylistSourceTag.JIOSAAVN,
                PlaylistSourceTag.SMART_MIX,
                PlaylistSourceTag.MIX,
            ),
            available,
        )

        assertEquals(PlaylistSourceTag.LOCAL, nextPlaylistSourceFilter(null, available))
        assertEquals(PlaylistSourceTag.JIOSAAVN, nextPlaylistSourceFilter(PlaylistSourceTag.LOCAL, available))
        assertEquals(PlaylistSourceTag.SMART_MIX, nextPlaylistSourceFilter(PlaylistSourceTag.JIOSAAVN, available))
        assertEquals(PlaylistSourceTag.MIX, nextPlaylistSourceFilter(PlaylistSourceTag.SMART_MIX, available))
        assertEquals(null, nextPlaylistSourceFilter(PlaylistSourceTag.MIX, available))
        assertEquals(null, nextPlaylistSourceFilter(PlaylistSourceTag.JELLYFIN, available))
        assertEquals(null, nextPlaylistSourceFilter(null, emptyList()))
    }
}
