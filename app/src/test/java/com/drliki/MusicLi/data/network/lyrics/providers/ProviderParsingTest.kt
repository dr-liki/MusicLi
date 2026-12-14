package com.drliki.MusicLi.data.network.lyrics.providers

import com.drliki.MusicLi.presentation.components.subcomps.formatDurationMsBadge
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProviderParsingTest {

    @Test
    fun `lastwave parser maps word timings romanization and backing vocals losslessly`() {
        val sampleJson = """
            {
              "durationMs": 210000,
              "lines": [
                {
                  "start": 5000,
                  "end": 8500,
                  "text": "Hello world",
                  "vocalist": "v1",
                  "words": [
                    { "text": "Hello", "start": 5000, "end": 6200 },
                    { "text": "world", "start": 6300, "end": 8500 }
                  ]
                },
                {
                  "start": 5100,
                  "end": 8200,
                  "text": "oh yeah",
                  "isBg": true
                },
                {
                  "start": 9000,
                  "end": 12000,
                  "text": "안녕",
                  "romanized": "Annyeong",
                  "vocalist": "v2"
                }
              ]
            }
        """.trimIndent()

        val parsed = LastWaveLyricsProvider.parseResponsePayload(sampleJson)
        assertNotNull(parsed)
        assertTrue(parsed!!.hasWordSync)
        assertEquals(2, parsed.lyrics.synced?.size)
        val first = parsed.lyrics.synced!![0]
        assertEquals("Hello world", first.line)
        assertEquals(2, first.words?.size)
        assertTrue(first.words!![1].startsNewWord)
        assertEquals("oh yeah", first.background?.text)
        val second = parsed.lyrics.synced!![1]
        assertEquals(2, second.voice)
        assertEquals("Annyeong", second.romanization)
        assertEquals("Lastwave Lyrics", parsed.lyrics.providerLabel)
        assertEquals("https://clashgram.org", parsed.lyrics.attributionUrl)
        assertTrue(parsed.rawEnhancedLrc.contains("<00:05.00>Hello"))
    }

    @Test
    fun `youtube caption parser converts vtt and xml tracks to clean lrc while filtering noise cues`() {
        val vtt = """
            WEBVTT

            00:04.200 --> 00:07.000
            [Music]

            00:08.500 --> 00:12.000
            First lyric line

            00:12.500 --> 00:15.000
            Second <i>lyric</i> line

            00:16.000 --> 00:19.000
            Third lyric line
        """.trimIndent()

        val lrc = YouTubeLyricsProvider.parseCaptionsToLrc(vtt)
        assertNotNull(lrc)
        assertFalse(lrc!!.contains("[Music]"))
        assertTrue(lrc.contains("[00:08.50]First lyric line"))
        assertTrue(lrc.contains("[00:12.50]Second lyric line"))
        assertTrue(lrc.contains("[00:16.00]Third lyric line"))
    }

    @Test
    fun `duration badge formatter displays rounded mm ss`() {
        assertEquals("03:45", formatDurationMsBadge(225_000L))
        assertEquals("04:00", formatDurationMsBadge(239_600L))
    }
}
