package com.drliki.MusicLi.data.metadata

import com.drliki.MusicLi.data.media.MetadataValueUpdate
import com.drliki.MusicLi.data.media.buildCustomMetadataChanges
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineTagSearchTest {

    @Test
    fun `itunes artwork url upscales cleanly to 1000x1000`() {
        val raw = "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/aa/bb/cc/cover.jpg/100x100bb.jpg"
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/aa/bb/cc/cover.jpg/1000x1000bb.jpg",
            ItunesSearchApiService.upscaleArtworkUrl(raw, 1000),
        )
        assertNull(ItunesSearchApiService.upscaleArtworkUrl("   ", 1000))
    }

    @Test
    fun `itunes parser extracts year genre track disc and ranks exact duration match higher`() {
        val json = JSONObject(
            """
            {
              "results": [
                {
                  "trackId": 1,
                  "trackName": "All The Stars (Karaoke Version)",
                  "artistName": "Instrumental King",
                  "collectionName": "Karaoke Hits",
                  "primaryGenreName": "Karaoke",
                  "releaseDate": "2018-02-09T08:00:00Z",
                  "trackNumber": 1,
                  "discNumber": 1,
                  "trackTimeMillis": 235000,
                  "artworkUrl100": "https://example.com/100x100bb.jpg"
                },
                {
                  "trackId": 2,
                  "trackName": "All The Stars",
                  "artistName": "Kendrick Lamar & SZA",
                  "collectionName": "Black Panther: The Album",
                  "collectionArtistName": "Kendrick Lamar",
                  "primaryGenreName": "Hip-Hop/Rap",
                  "releaseDate": "2018-02-09T08:00:00Z",
                  "trackNumber": 2,
                  "discNumber": 1,
                  "trackTimeMillis": 232000,
                  "artworkUrl100": "https://example.com/100x100bb.jpg"
                }
              ]
            }
            """.trimIndent()
        )
        val parsed = ItunesSearchApiService.parseSearchResponse(
            json = json,
            expectedTitle = "All The Stars",
            expectedArtist = "Kendrick Lamar, SZA",
            expectedAlbum = null,
            expectedDurationMs = 232_500L,
        )
        assertEquals(2, parsed.size)
        assertEquals("itunes:2", parsed.first().id)
        assertEquals(2018, parsed.first().year)
        assertEquals("Hip-Hop/Rap", parsed.first().genre)
        assertEquals(2, parsed.first().trackNumber)
        assertEquals(1, parsed.first().discNumber)
        assertEquals("https://example.com/1000x1000bb.jpg", parsed.first().artworkUrl)
    }

    @Test
    fun `language as genre replaces source genre directly or borrows from matching saavn track`() {
        val itunes = OnlineTagCandidate(
            id = "itunes:10",
            provider = OnlineTagProvider.ITUNES,
            title = "Vaseegara",
            artist = "Bombay Jayashri",
            genre = "Soundtrack",
            durationMs = 299_000L,
            matchScore = 95,
        )
        val saavn = OnlineTagCandidate(
            id = "saavn:99",
            provider = OnlineTagProvider.JIOSAAVN,
            title = "Vaseegara (From \"Minnale\")",
            artist = "Bombay Jayashri, Harris Jayaraj",
            genre = "",
            language = "Tamil",
            durationMs = 300_000L,
            matchScore = 92,
        )
        val all = listOf(itunes, saavn)

        assertEquals(
            "Soundtrack",
            OnlineTagMatcher.resolveEffectiveGenre(itunes, all, languageAsGenre = false),
        )
        assertEquals(
            "Tamil",
            OnlineTagMatcher.resolveEffectiveGenre(itunes, all, languageAsGenre = true),
        )
        assertEquals(
            "Tamil",
            OnlineTagMatcher.resolveEffectiveGenre(saavn, all, languageAsGenre = true),
        )
    }

    @Test
    fun `year update in custom metadata changes tracks set clear and validation`() {
        val kept = buildCustomMetadataChanges(
            metadataWasRead = true,
            originalRating = null,
            editedRating = null,
            originalFields = emptyList(),
            editedFields = emptyList(),
            originalYear = 2018,
            editedYearRaw = "2018",
        ).getOrThrow()
        assertEquals(MetadataValueUpdate.Keep, kept.year)

        val set = buildCustomMetadataChanges(
            metadataWasRead = true,
            originalRating = null,
            editedRating = null,
            originalFields = emptyList(),
            editedFields = emptyList(),
            originalYear = 2018,
            editedYearRaw = "2024",
        ).getOrThrow()
        assertEquals(MetadataValueUpdate.Set(2024), set.year)

        val cleared = buildCustomMetadataChanges(
            metadataWasRead = true,
            originalRating = null,
            editedRating = null,
            originalFields = emptyList(),
            editedFields = emptyList(),
            originalYear = 2018,
            editedYearRaw = "",
        ).getOrThrow()
        assertEquals(MetadataValueUpdate.Clear, cleared.year)

        val invalid = buildCustomMetadataChanges(
            metadataWasRead = true,
            originalRating = null,
            editedRating = null,
            originalFields = emptyList(),
            editedFields = emptyList(),
            originalYear = 2018,
            editedYearRaw = "99",
        )
        assertTrue(invalid.isFailure)
    }
}
