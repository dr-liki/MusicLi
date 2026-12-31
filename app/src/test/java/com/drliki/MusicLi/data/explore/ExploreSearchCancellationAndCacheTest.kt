package com.drliki.MusicLi.data.explore

import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreSearchCancellationAndCacheTest {

    private fun mockPrefs(baseUrl: String = "https://www.jiosaavn.com/api.php"): UserPreferencesRepository {
        val urlFlow = MutableStateFlow(baseUrl)
        return mockk(relaxed = true) {
            every { exploreApiBaseUrlFlow } returns urlFlow
            every { exploreAllowMirrorFallbackFlow } returns flowOf(true)
            every { exploreDefaultAllLanguagesFlow } returns flowOf(listOf("tamil", "hindi"))
        }
    }

    private fun songResponse(id: String, title: String): SaavnSongSearchResponse =
        SaavnSongSearchResponse(
            success = true,
            data = SaavnSongSearchResponse.Data(
                total = 1,
                start = 0,
                results = listOf(
                    SaavnSongDto(
                        id = id,
                        name = title,
                        year = "2026",
                        duration = 200.0,
                        language = "tamil",
                        downloadUrl = listOf(SaavnDownloadUrlDto("320kbps", "https://cdn/$id.mp4")),
                    )
                ),
            ),
        )

    private fun albumResponse(id: String, title: String): SaavnAlbumsSearchResponse =
        SaavnAlbumsSearchResponse(
            success = true,
            data = SaavnAlbumsSearchResponse.Data(
                total = 1,
                start = 0,
                results = listOf(SaavnAlbumSearchItemDto(id = id, name = title, language = "tamil")),
            ),
        )

    @Test
    fun `runSuspendCatching rethrows CancellationException and wraps IOException`() {
        assertThrows(CancellationException::class.java) {
            runSuspendCatching<Unit> { throw CancellationException("job cancelled") }
        }
        val failure = runSuspendCatching<Unit> { throw IOException("boom") }
        assertTrue(failure.isFailure)
        assertTrue(failure.exceptionOrNull() is IOException)
    }

    @Test
    fun `searchAll rethrows CancellationException instead of returning failure`() = runTest {
        val api = mockk<JioSaavnApiClient>(relaxed = true)
        coEvery { api.searchSongs(any(), any(), any(), any(), any(), any(), any()) } throws CancellationException("StandaloneCoroutine was cancelled")
        coEvery { api.searchAlbums(any(), any(), any(), any(), any(), any(), any()) } returns SaavnAlbumsSearchResponse(success = true)
        coEvery { api.searchArtists(any(), any(), any(), any(), any(), any(), any()) } returns SaavnArtistsSearchResponse(success = true)
        coEvery { api.searchPlaylists(any(), any(), any(), any(), any(), any(), any()) } returns SaavnPlaylistsSearchResponse(success = true)

        val repo = ExploreRepository(api, mockPrefs())
        var caughtCancellation = false
        try {
            repo.searchAll("arr")
        } catch (_: CancellationException) {
            caughtCancellation = true
        }
        assertTrue(caughtCancellation)
    }

    @Test
    fun `searchAllProgressive emits fast songs before slow albums complete and caches result`() = runTest {
        val albumsGate = CompletableDeferred<SaavnAlbumsSearchResponse>()
        val api = mockk<JioSaavnApiClient>(relaxed = true)
        coEvery { api.searchSongs(any(), "anirudh", 0, ExploreRepository.LIVE_SEARCH_SONGS_LIMIT, any(), false, true) } returns songResponse("s1", "Hukum")
        coEvery { api.searchAlbums(any(), "anirudh", 0, ExploreRepository.LIVE_SEARCH_ALBUMS_LIMIT, any(), false, true) } coAnswers { albumsGate.await() }
        coEvery { api.searchArtists(any(), "anirudh", 0, ExploreRepository.LIVE_SEARCH_ARTISTS_LIMIT, any(), false, true) } returns SaavnArtistsSearchResponse(success = true)
        coEvery { api.searchPlaylists(any(), "anirudh", 0, ExploreRepository.LIVE_SEARCH_PLAYLISTS_LIMIT, any(), false, true) } returns SaavnPlaylistsSearchResponse(success = true)

        val repo = ExploreRepository(api, mockPrefs())
        val emissions = mutableListOf<ExploreSearchUpdate>()
        val collectJob = launch {
            repo.searchAllProgressive("anirudh", isLiveTyping = true).toList(emissions)
        }
        advanceUntilIdle()
        // Fast sections emit immediately even while albums is still suspended!
        assertTrue(emissions.any { !it.isComplete && it.results.songs.singleOrNull()?.title == "Hukum" })
        assertTrue(ExploreSearchSection.ALBUMS in emissions.last().pendingSections)

        albumsGate.complete(albumResponse("a1", "Jailer"))
        collectJob.join()

        assertEquals(4, emissions.size)
        assertFalse(emissions.first().isComplete)
        assertTrue(emissions.last().isComplete)
        assertEquals(1, emissions.last().results.songs.size)
        assertEquals(1, emissions.last().results.albums.size)

        // Second live lookup hits in-memory LRU cache with zero extra API calls.
        val cached = repo.searchAllProgressive("ANIRUDH", isLiveTyping = true).toList()
        assertEquals(1, cached.size)
        assertTrue(cached.single().isComplete)
        assertEquals("Hukum", cached.single().results.songs.single().title)
        coVerify(exactly = 1) { api.searchSongs(any(), "anirudh", 0, ExploreRepository.LIVE_SEARCH_SONGS_LIMIT, any(), false, true) }
    }

    @Test
    fun `searchAllProgressive forceRefresh bypasses cache and clears cache on base url change`() = runTest {
        val urlFlow = MutableStateFlow("https://www.jiosaavn.com/api.php")
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { exploreApiBaseUrlFlow } returns urlFlow
            every { exploreAllowMirrorFallbackFlow } returns flowOf(true)
            every { exploreDefaultAllLanguagesFlow } returns flowOf(listOf("tamil"))
        }
        val api = mockk<JioSaavnApiClient>(relaxed = true)
        coEvery { api.searchSongs(any(), any(), any(), any(), any(), any(), any()) } returns songResponse("s1", "Vibe")
        coEvery { api.searchAlbums(any(), any(), any(), any(), any(), any(), any()) } returns SaavnAlbumsSearchResponse(success = true)
        coEvery { api.searchArtists(any(), any(), any(), any(), any(), any(), any()) } returns SaavnArtistsSearchResponse(success = true)
        coEvery { api.searchPlaylists(any(), any(), any(), any(), any(), any(), any()) } returns SaavnPlaylistsSearchResponse(success = true)

        val repo = ExploreRepository(api, prefs)
        repo.searchAllProgressive("vibe", isLiveTyping = false).toList()
        repo.searchAllProgressive("vibe", isLiveTyping = false).toList() // cached
        coVerify(exactly = 1) { api.searchSongs(any(), "vibe", 0, ExploreRepository.FULL_SEARCH_SONGS_LIMIT, any(), true, true) }

        repo.searchAllProgressive("vibe", isLiveTyping = false, forceRefresh = true).toList()
        coVerify(exactly = 2) { api.searchSongs(any(), "vibe", 0, ExploreRepository.FULL_SEARCH_SONGS_LIMIT, any(), true, true) }

        urlFlow.value = "https://mirror.example/api"
        repo.searchAllProgressive("vibe", isLiveTyping = false).toList()
        coVerify(exactly = 3) { api.searchSongs(any(), "vibe", 0, ExploreRepository.FULL_SEARCH_SONGS_LIMIT, any(), true, true) }
    }

    @Test
    fun `parseAutocompleteSuggestions parses mixed kinds deduplicates and handles malformed input`() {
        val raw = """
            {
              "topquery": { "data": [ { "id": "t1", "title": "A.R. Rahman", "type": "artist", "image": "http://c.saavncdn.com/a-50x50.jpg" } ] },
              "songs": { "data": [
                { "id": "s1", "title": "Munbe Vaa", "more_info": { "singers": "Shreya Ghoshal" }, "image": "https://c.saavncdn.com/s-50x50.jpg" },
                { "id": "s2", "title": "Munbe Vaa", "more_info": { "singers": "Duplicate" } }
              ] },
              "albums": { "data": [ { "id": "al1", "title": "Sillunu Oru Kaadhal" } ] },
              "playlists": { "data": [ { "id": "p1", "title": "Tamil Classics" } ] }
            }
        """.trimIndent()

        val parsed = SaavnNativeParser.parseAutocompleteSuggestions(raw, limit = 8)
        assertEquals(4, parsed.size)
        assertEquals(ExploreSearchSuggestionKind.ARTIST, parsed[0].kind)
        assertEquals("A.R. Rahman", parsed[0].title)
        assertEquals("https://c.saavncdn.com/a-150x150.jpg", parsed[0].artworkUrl)
        assertEquals(ExploreSearchSuggestionKind.SONG, parsed[1].kind)
        assertEquals("Munbe Vaa", parsed[1].title)
        assertEquals(ExploreSearchSuggestionKind.ALBUM, parsed[2].kind)
        assertEquals(ExploreSearchSuggestionKind.PLAYLIST, parsed[3].kind)

        assertTrue(SaavnNativeParser.parseAutocompleteSuggestions("{not-json").isEmpty())
        assertTrue(SaavnNativeParser.parseAutocompleteSuggestions("").isEmpty())
    }
}
