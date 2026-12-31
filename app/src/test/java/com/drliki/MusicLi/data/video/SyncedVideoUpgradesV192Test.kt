package com.drliki.MusicLi.data.video

import com.drliki.MusicLi.data.video.sabr.integration.SabrStreamInfo
import com.drliki.MusicLi.presentation.pip.PipParamsHelper
import com.drliki.MusicLi.presentation.video.applyMidVideoOfftopicSkips
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncedVideoUpgradesV192Test {

    @Test
    fun `StreamHostFallback swaps to next mn server and forgets after TTL`() {
        var now = 1_000L
        val fallback = StreamHostFallback(forgetAfterMs = 10_000L, clock = { now })
        val url = "https://rr1---sn-h557snsz.googlevideo.com/videoplayback?mn=sn-h557snsz%2Csn-h5576n7e&expire=9999999999"

        assertEquals(url, fallback.route(url))
        fallback.markUnreachable(url)
        val rerouted = fallback.route(url)
        assertNotNull(rerouted)
        assertTrue(rerouted!!.contains("rr1---sn-h5576n7e.googlevideo.com"))

        fallback.markUnreachable(rerouted)
        assertNull(fallback.route(url))
        assertTrue(fallback.routeOrOldest(url).contains("sn-h557snsz"))

        now += 10_001L
        assertEquals(url, fallback.route(url))
    }

    @Test
    fun `RefusedStreams swaps to Tizen on non-expired 403 and remints on expiry or 410`() {
        val now = 1_700_000_000_000L
        val futureExpire = now + 3_600_000L
        assertEquals(
            RefusedStreamAction.SWAP_TO_TIZEN,
            RefusedStreams.classifyAction("https://rr1---a.googlevideo.com/videoplayback?c=VISIONOS", 403, futureExpire, "VISIONOS", now),
        )
        assertEquals(
            RefusedStreamAction.REMINT_URL,
            RefusedStreams.classifyAction("https://rr1---a.googlevideo.com/videoplayback?c=VISIONOS", 403, now + 10_000L, "VISIONOS", now),
        )
        assertEquals(
            RefusedStreamAction.REMINT_URL,
            RefusedStreams.classifyAction("https://rr1---a.googlevideo.com/videoplayback?c=TVHTML5", 403, futureExpire, "TV_TIZEN", now),
        )
        assertEquals(
            RefusedStreamAction.REMINT_URL,
            RefusedStreams.classifyAction("https://rr1---a.googlevideo.com/videoplayback?c=VISIONOS", 410, futureExpire, "VISIONOS", now),
        )
        assertEquals(
            RefusedStreamAction.GIVE_UP,
            RefusedStreams.classifyAction("https://rr1---a.googlevideo.com/videoplayback?c=VISIONOS", 500, futureExpire, "VISIONOS", now),
        )
    }

    @Test
    fun `SpareWebSession keeps only SABR bundle and returns once`() {
        val spare = SpareWebSession()
        val directStream = YouTubeVideoStream("v1", "https://example.com/v1", height = 720)
        spare.keep(SyncedVideoStreamBundle("v1", directStream, listOf(directStream)))
        assertNull(spare.take())

        val sabrInfo = mockk<SabrStreamInfo>(relaxed = true)
        val sabrStream = directStream.copy(sabrInfo = sabrInfo)
        val sabrBundle = SyncedVideoStreamBundle("v1", sabrStream, listOf(sabrStream), sabrInfo = sabrInfo)
        spare.keep(sabrBundle)
        assertEquals(sabrBundle, spare.take())
        assertNull(spare.take())
    }

    @Test
    fun `YouTubeRateLimitGuard enforces exponential backoff wall promotion and caches`() {
        var now = 100_000L
        val guard = YouTubeRateLimitGuard(clock = { now })

        guard.recordRateLimited(isBotWall = true)
        assertEquals(15_000L, guard.remainingCooldownMs())
        assertTrue(guard.shouldPromoteTizen())

        guard.recordRateLimited()
        assertEquals(30_000L, guard.remainingCooldownMs())

        guard.recordRateLimited(retryAfterMs = 45_000L)
        assertEquals(45_000L, guard.remainingCooldownMs())

        guard.markVideoFailed("vid1", "429")
        assertEquals("429", guard.getRecentFailureReason("vid1"))
        now += YouTubeRateLimitGuard.FAILED_VIDEO_TTL_MS + 1L
        assertNull(guard.getRecentFailureReason("vid1"))

        val candidates = listOf(VideoSearchCandidate("vid2", "Song", "Channel", 200, 100))
        guard.putCachedSearch("query", 25, candidates)
        assertEquals(candidates, guard.getCachedSearch("QUERY", 25))

        guard.recordSuccess()
        assertFalse(guard.isInCooldown())
        guard.resetAll()
        assertFalse(guard.shouldPromoteTizen())
        assertNull(guard.getCachedSearch("query", 25))
    }

    @Test
    fun `VideoStallLog ignores initial load and recent seeks then reports unexpected stall`() {
        var now = 0L
        val emitted = mutableListOf<String>()
        val log = VideoStallLog(
            snapshot = { VideoStallSnapshot(12_000L, 0L, 1080, "avc1", "VISIONOS", 4_500_000L, "wifi") },
            now = { now },
            emit = { emitted.add(it) },
        )
        log.start("abc123")
        log.onBuffering() // initial buffering ignored
        now += 1_000L
        log.onPlaying()
        assertTrue(emitted.isEmpty())

        log.onSeek()
        log.onBuffering() // suppressed after seek
        now += 800L
        log.onPlaying()
        assertTrue(emitted.isEmpty())

        now += 5_000L
        log.onBuffering()
        now += 1_200L
        log.onPlaying()
        assertEquals(1, emitted.size)
        assertTrue(emitted.single().contains("video=abc123"))
        assertTrue(emitted.single().contains("wait=1200ms"))
    }

    @Test
    fun `AutoQualityPolicy respects Wi-Fi 4K mobile 1080p inline 720p fps AV1 and step-down`() {
        val streams = listOf(
            YouTubeVideoStream("v", "u4k", height = 2160, fps = 60, bitrate = 12_000_000, codec = "av1", mimeType = "video/mp4; codecs=\"av01\""),
            YouTubeVideoStream("v", "u1080_60", height = 1080, fps = 60, bitrate = 4_000_000, codec = "avc1", mimeType = "video/mp4; codecs=\"avc1\""),
            YouTubeVideoStream("v", "u1080_30", height = 1080, fps = 30, bitrate = 2_800_000, codec = "avc1", mimeType = "video/mp4; codecs=\"avc1\""),
            YouTubeVideoStream("v", "u720", height = 720, fps = 30, bitrate = 1_500_000, codec = "avc1", mimeType = "video/mp4; codecs=\"avc1\""),
            YouTubeVideoStream("v", "u480", height = 480, fps = 30, bitrate = 700_000, codec = "avc1", mimeType = "video/mp4; codecs=\"avc1\""),
        )

        assertEquals(1080, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.INLINE, isMeteredOrMobile = true, measuredBitrateBps = 20_000_000L)?.height)
        assertEquals(2160, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.INLINE, isMeteredOrMobile = false, measuredBitrateBps = 20_000_000L)?.height)
        assertEquals(480, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.PIP, isMeteredOrMobile = false)?.height)
        assertEquals(1080, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.FULLSCREEN, isMeteredOrMobile = true, measuredBitrateBps = 20_000_000L)?.height)
        assertEquals(2160, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.FULLSCREEN, isMeteredOrMobile = false, measuredBitrateBps = 20_000_000L, isHardwareAv1Supported = true)?.height)
        assertEquals(1080, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.FULLSCREEN, isMeteredOrMobile = false, measuredBitrateBps = 20_000_000L, allowSoftwareAv1 = false, isHardwareAv1Supported = false)?.height)
        assertEquals(30, AutoQualityPolicy.selectAutoStream(streams, VideoSurfaceMode.FULLSCREEN, isMeteredOrMobile = false, cap30Fps = true, measuredBitrateBps = 6_000_000L)?.fps)

        val stepped = AutoQualityPolicy.nextStepDown(streams[2], streams, cap30Fps = true)
        assertEquals(720, stepped?.height)
        assertEquals(1080, AutoQualityPolicy.nextStepUp(stepped!!, streams, VideoSurfaceMode.FULLSCREEN, isMeteredOrMobile = false, cap30Fps = true, measuredBitrateBps = 5_000_000L)?.height)
        assertNotNull(streams[3].estimatedSizeMb(200_000L))
    }

    @Test
    fun `StoryboardSpec parses sprite sheets and resolves short final sheet`() {
        val raw = "https://i.ytimg.com/sb/abc/\$L/\$N.jpg?sqp=1|80#45#10#3#2#5000#M\$M#sig123"
        val spec = StoryboardSpec.parse(raw)
        assertNotNull(spec)
        val lastTile = spec!!.tileAt(48_000L)
        assertNotNull(lastTile)
        assertTrue(lastTile!!.sheetUrl.contains("0/M1.jpg"))
        assertTrue(lastTile.sheetUrl.contains("sigh=sig123"))
        assertEquals(2 * 45, lastTile.sheetHeight) // 10 items / 6 per sheet -> 4 on sheet 1 -> 2 rows
    }

    @Test
    fun `SponsorBlock parse cache and mid-video skip mapping work accurately`() {
        val cache = SyncedVideoRepository.encodeSponsorCache(
            SponsorBlockInfo(introOffsetMs = 5_500L, midVideoSkips = listOf(60_000L to 72_000L)),
            savedAtMs = 1_000L,
        )
        val decoded = SyncedVideoRepository.decodeSponsorCache(cache, nowMs = 5_000L)
        assertNotNull(decoded)
        assertEquals(5_500L, decoded!!.introOffsetMs)
        assertEquals(listOf(60_000L to 72_000L), decoded.midVideoSkips)
        assertNull(SyncedVideoRepository.decodeSponsorCache(cache, nowMs = 1_000L + 8L * 24L * 60L * 60L * 1000L))

        assertEquals(50_000L, applyMidVideoOfftopicSkips(50_000L, listOf(60_000L to 72_000L)))
        assertEquals(77_000L, applyMidVideoOfftopicSkips(65_000L, listOf(60_000L to 72_000L)))
    }

    @Test
    fun `PipParamsHelper orders Replay Retry Seek and RTL actions accurately`() {
        assertEquals(
            listOf(PipParamsHelper.PipButtonKind.PREVIOUS, PipParamsHelper.PipButtonKind.PAUSE, PipParamsHelper.PipButtonKind.NEXT),
            PipParamsHelper.pipButtonSequence(isPlaying = true),
        )
        assertEquals(
            listOf(PipParamsHelper.PipButtonKind.REWIND, PipParamsHelper.PipButtonKind.REPLAY, PipParamsHelper.PipButtonKind.FORWARD),
            PipParamsHelper.pipButtonSequence(isPlaying = false, stopState = PipParamsHelper.PipStopState.ENDED, useSeekButtons = true),
        )
        assertEquals(
            listOf(PipParamsHelper.PipButtonKind.NEXT, PipParamsHelper.PipButtonKind.RETRY, PipParamsHelper.PipButtonKind.PREVIOUS),
            PipParamsHelper.pipButtonSequence(isPlaying = false, stopState = PipParamsHelper.PipStopState.FAILED, systemRtl = true),
        )
    }

    @Test
    fun `gameplay filtering tightened labels duration exception and gaming category work accurately`() {
        assertFalse(isTrustedMusicChannel("TELURAGA Music", "Naveen Madhav, Ramya NSK"))
        assertFalse(isTrustedMusicChannel("Pro Records", "Naveen Madhav"))
        assertFalse(isTrustedMusicChannel("Star Entertainment", "Naveen Madhav"))
        assertTrue(isTrustedMusicChannel("Aditya Music", "Naveen Madhav, Ramya NSK"))
        assertTrue(isTrustedMusicChannel("SonyMusicSouthVEVO", "Anirudh"))
        assertTrue(isTrustedMusicChannel("Naveen Madhav Official", "Naveen Madhav"))

        assertTrue(isUnrelatedVideoUpload("Poovai Poovai FF Emote", "Random", "Poovai Poovai"))
        assertTrue(isUnrelatedVideoUpload("Poovai Poovai", "ProGamerFF", "Poovai Poovai", "Played in Garena #freefire lobby"))
        assertTrue(isUnrelatedVideoUpload("Poovai Poovai Alight Motion Preset", "Edits", "Poovai Poovai"))
        assertFalse(isUnrelatedVideoUpload("Poovai Poovai Full Song | Dookudu Movie", "Aditya Music", "Poovai Poovai"))

        // Duration bounds: strict 90s for unverified, >90s allowed for official regional videos (blocking <45s and 1hr loops).
        assertFalse(isAcceptableVideoDuration(30, 257_000L, isOfficialOrTrusted = true))
        assertFalse(isAcceptableVideoDuration(3_601, 257_000L, isOfficialOrTrusted = true))
        assertTrue(isAcceptableVideoDuration(140, 257_000L, isOfficialOrTrusted = true)) // 117s shorter regional theatrical cut
        assertTrue(isAcceptableVideoDuration(390, 257_000L, isOfficialOrTrusted = true)) // 133s dialogue-extended official MV
        assertFalse(isAcceptableVideoDuration(140, 257_000L, isOfficialOrTrusted = false))
        assertTrue(isAcceptableVideoDuration(250, 257_000L, isOfficialOrTrusted = false))

        assertTrue(isGamingCategory("Gaming"))
        assertFalse(isGamingCategory("Music"))
        assertEquals(VideoEndBehavior.ASK, VideoEndBehavior.fromStorageKey("unknown"))
        assertEquals(VideoEndBehavior.AUTO_REPEAT, VideoEndBehavior.fromStorageKey("auto_repeat"))
    }
}
