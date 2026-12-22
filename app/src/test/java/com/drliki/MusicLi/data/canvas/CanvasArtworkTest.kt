package com.drliki.MusicLi.data.canvas

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasArtworkTest {

    @Test
    fun `matches unicode and film soundtrack titles while rejecting karaoke mismatch`() {
        val artwork = CanvasArtwork(
            url = "https://example.com/square.m3u8",
            tallUrl = "https://example.com/tall.m3u8",
            title = "Vaseegara (From \"Minnale\")",
            artist = "Bombay Jayashri",
        )
        assertTrue(artwork.matches("Vaseegara", "Bombay Jayashri"))
        assertFalse(artwork.matches("Vaseegara (Karaoke Version)", "Bombay Jayashri"))
        assertEquals("https://example.com/tall.m3u8", artwork.urlForLayout(preferTall = true))
        assertEquals("https://example.com/square.m3u8", artwork.urlForLayout(preferTall = false))
    }

    @Test
    fun `parses apple music editorialVideo variants cleanly`() {
        val json = JSONObject(
            """
            {
              "results": {
                "songs": {
                  "data": [
                    {
                      "attributes": {
                        "name": "All The Stars",
                        "artistName": "Kendrick Lamar & SZA",
                        "albumName": "Black Panther: The Album",
                        "editorialVideo": {
                          "motionDetailSquare": { "video": "https://mvod.itunes.apple.com/square.m3u8" },
                          "motionDetailTall": { "video": "https://mvod.itunes.apple.com/tall.m3u8" }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )
        val parsed = AppleMusicCanvas.parseCatalogSearch(
            root = json,
            wantTitle = "All The Stars",
            wantArtist = "Kendrick Lamar, SZA",
            wantAlbum = "Black Panther: The Album",
        )
        assertNotNull(parsed)
        assertEquals("https://mvod.itunes.apple.com/square.m3u8", parsed?.url)
        assertEquals("https://mvod.itunes.apple.com/tall.m3u8", parsed?.tallUrl)
        assertEquals(CanvasSource.APPLE, parsed?.source)
    }

    @Test
    fun `cache key prefers track id over title artist fallback`() {
        assertEquals("id:42", CanvasRepository.buildCacheKey("42", "song", "artist"))
        assertEquals("meta:artist|song", CanvasRepository.buildCacheKey(null, "song", "artist"))
    }
}
