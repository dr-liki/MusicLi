package com.drliki.MusicLi.presentation.components.player

import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.SyncedLine
import com.drliki.MusicLi.data.model.SyncedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingMiniLyricsTest {

    @Test
    fun resolveMiniLyricsLine_returnsNullForUnsyncedOrNullLyrics() {
        val plainOnly = Lyrics(plain = listOf("Line 1", "Line 2"))

        assertNull(resolveMiniLyricsLine(null, positionMs = 5_000L, syncOffsetMs = 0, durationMs = 120_000L))
        assertNull(resolveMiniLyricsLine(plainOnly, positionMs = 5_000L, syncOffsetMs = 0, durationMs = 120_000L))
    }

    @Test
    fun resolveMiniLyricsLine_collapsesBeforeFirstTimestampAndDuringInstrumentalBreak() {
        val lyrics = Lyrics(
            synced = listOf(
                SyncedLine(time = 8_000, line = "First verse line"),
                SyncedLine(time = 15_000, line = ""),
                SyncedLine(time = 24_000, line = "Chorus line")
            )
        )

        assertNull(resolveMiniLyricsLine(lyrics, positionMs = 4_000L, syncOffsetMs = 0, durationMs = 180_000L))

        val active = resolveMiniLyricsLine(lyrics, positionMs = 10_000L, syncOffsetMs = 0, durationMs = 180_000L)
        assertNotNull(active)
        assertEquals(0, active!!.lineIndex)
        assertEquals("First verse line", active.displayText)
        assertEquals(15_000L, active.endTimeMs)

        // Blank break entry should collapse mini lyrics during instrumental sections
        assertNull(resolveMiniLyricsLine(lyrics, positionMs = 18_000L, syncOffsetMs = 0, durationMs = 180_000L))

        val resumed = resolveMiniLyricsLine(lyrics, positionMs = 24_000L, syncOffsetMs = 0, durationMs = 180_000L)
        assertNotNull(resumed)
        assertEquals(2, resumed!!.lineIndex)
        assertEquals("Chorus line", resumed.displayText)
    }

    @Test
    fun resolveMiniLyricsLine_appliesSyncOffsetAndHandlesWordSyncedTrailingBuffer() {
        val lyrics = Lyrics(
            synced = listOf(
                SyncedLine(
                    time = 10_000,
                    line = "Final word",
                    words = listOf(
                        SyncedWord(time = 10_000, word = "Final"),
                        SyncedWord(time = 10_600, word = "word", endTime = 11_500)
                    )
                )
            )
        )

        // With +1500ms offset, raw 8600ms puts adjusted time at 10_100ms
        val shifted = resolveMiniLyricsLine(lyrics, positionMs = 8_600L, syncOffsetMs = 1_500, durationMs = 200_000L)
        assertNotNull(shifted)
        assertEquals("Final word", shifted!!.displayText)
        assertFalse(shifted.isRtl)

        // Well after the final timed word ends (> 11_500 + 2_500 = 14_000), collapse cleanly
        assertNull(resolveMiniLyricsLine(lyrics, positionMs = 15_000L, syncOffsetMs = 0, durationMs = 200_000L))
    }

    @Test
    fun containsStrongRtl_detectsArabicAndHebrewText() {
        assertTrue(containsStrongRtl("مرحبا بالعالم"))
        assertTrue(containsStrongRtl("שלום עולם"))
        assertFalse(containsStrongRtl("Hello world"))
    }
}
