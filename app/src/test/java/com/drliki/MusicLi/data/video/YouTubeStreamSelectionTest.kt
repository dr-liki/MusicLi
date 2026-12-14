package com.drliki.MusicLi.data.video

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class YouTubeStreamSelectionTest {

    @Test
    fun `parseFpsFromQualityLabel extracts high frame rate tags cleanly`() {
        assertEquals(60, parseFpsFromQualityLabel("1080p60"))
        assertEquals(60, parseFpsFromQualityLabel("720p60 HDR"))
        assertNull(parseFpsFromQualityLabel("720p"))
        assertNull(parseFpsFromQualityLabel(null))
    }

    @Test
    fun `selectBestVideoStreamForHeight prefers hardware 30fps over software or 60fps`() {
        val av1Sw = YouTubeVideoStream(
            videoId = "v1",
            url = "https://example.com/av1",
            height = 720,
            fps = 30,
            codec = "av01.0.05M.08",
            mimeType = "video/mp4",
            bitrate = 2_000_000,
        )
        val h264Hw60 = YouTubeVideoStream(
            videoId = "v1",
            url = "https://example.com/h264_60",
            height = 720,
            fps = 60,
            codec = "avc1.4d4020",
            mimeType = "video/mp4",
            bitrate = 2_500_000,
        )
        val h264Hw30 = YouTubeVideoStream(
            videoId = "v1",
            url = "https://example.com/h264_30",
            height = 720,
            fps = 30,
            codec = "avc1.4d401f",
            mimeType = "video/mp4",
            bitrate = 1_500_000,
        )

        val chosen = selectBestVideoStreamForHeight(
            streams = listOf(av1Sw, h264Hw60, h264Hw30),
            height = 720,
            hardwareSupportedChecker = { it.codec?.startsWith("avc1") == true },
        )

        assertEquals(h264Hw30.url, chosen.url)
    }

    @Test
    fun `selectDefaultAutoVideoStream avoids stuttery 60fps when smooth 720p is available`() {
        val stream1080p60 = YouTubeVideoStream(
            videoId = "v2",
            url = "https://example.com/1080p60",
            height = 1080,
            fps = 60,
            codec = "av01.0.08M.08",
        )
        val stream720p60 = YouTubeVideoStream(
            videoId = "v2",
            url = "https://example.com/720p60",
            height = 720,
            fps = 60,
            codec = "vp9",
        )
        val stream480p30 = YouTubeVideoStream(
            videoId = "v2",
            url = "https://example.com/480p30",
            height = 480,
            fps = 30,
            codec = "avc1.4d401e",
        )

        assertFalse(isSmoothAutoStreamCandidate(stream720p60) { true })
        assertTrue(isSmoothAutoStreamCandidate(stream480p30) { true })

        val autoFallback = selectDefaultAutoVideoStream(
            availableStreams = listOf(stream1080p60, stream480p30),
            hardwareSupportedChecker = { it.codec?.startsWith("avc1") == true },
        )
        assertEquals(stream480p30.url, autoFallback.url)
    }
}
