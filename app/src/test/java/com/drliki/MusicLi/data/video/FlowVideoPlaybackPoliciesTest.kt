package com.drliki.MusicLi.data.video

import androidx.media3.common.PlaybackException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FlowVideoPlaybackPoliciesTest {

    @Test
    fun `VideoResizeMode cycles and round-trips through storage keys`() {
        assertEquals(VideoResizeMode.FILL, VideoResizeMode.FIT.next())
        assertEquals(VideoResizeMode.ZOOM, VideoResizeMode.FILL.next())
        assertEquals(VideoResizeMode.FIT, VideoResizeMode.ZOOM.next())

        VideoResizeMode.entries.forEach { mode ->
            assertEquals(mode, VideoResizeMode.fromStorageKey(mode.storageKey))
        }
        assertEquals(VideoResizeMode.FIT, VideoResizeMode.fromStorageKey("unknown"))
        assertEquals(VideoResizeMode.FIT, VideoResizeMode.fromStorageKey(null))
    }

    @Test
    fun `StreamDenialClassifier distinguishes expired, gated, and token-rejected URLs`() {
        val nowSeconds = 1_700_000_000L
        val expiredUrl = "https://rr1.googlevideo.com/videoplayback?expire=${nowSeconds + 20}&c=WEB"
        val gatedUrl = "https://rr1.googlevideo.com/videoplayback?expire=${nowSeconds + 600}&c=ANDROID_VR"
        val rejectedUrl = "https://rr1.googlevideo.com/videoplayback?expire=${nowSeconds + 600}&pot=abc123&c=visionos"
        val unknownUrl = "https://rr1.googlevideo.com/videoplayback?c=WEB"

        assertEquals(StreamDenialKind.URL_EXPIRED, StreamDenialClassifier.classify(expiredUrl, nowSeconds))
        assertEquals(StreamDenialKind.ATTESTATION_GATED, StreamDenialClassifier.classify(gatedUrl, nowSeconds))
        assertEquals(StreamDenialKind.TOKEN_REJECTED, StreamDenialClassifier.classify(rejectedUrl, nowSeconds))
        assertEquals(StreamDenialKind.UNKNOWN, StreamDenialClassifier.classify(unknownUrl, nowSeconds))

        assertEquals("ANDROID_VR", StreamDenialClassifier.clientOf(gatedUrl))
        assertEquals("VISIONOS", StreamDenialClassifier.clientOf(rejectedUrl))
        assertNull(StreamDenialClassifier.clientOf("https://example.com/noquery"))
    }

    @Test
    fun `ClientGateRegistry gates immediately on attestation and after two token rejections`() {
        var nowMs = 1_000_000L
        val gatedCallbacks = mutableListOf<String>()
        val registry = ClientGateRegistry(
            ttlMs = 30_000L,
            clockMs = { nowMs },
            onGated = { gatedCallbacks += it },
        )

        val gatedKind = registry.reportDenied("https://rr1.googlevideo.com/videoplayback?expire=20000&c=VISIONOS")
        assertEquals(StreamDenialKind.ATTESTATION_GATED, gatedKind)
        assertTrue(registry.isGated("visionos"))
        assertEquals(listOf("VISIONOS"), gatedCallbacks)

        // Two token-rejection strikes are needed before demotion.
        val rejectedUrl = "https://rr1.googlevideo.com/videoplayback?expire=20000&pot=tok&c=MWEB"
        assertEquals(StreamDenialKind.TOKEN_REJECTED, registry.reportDenied(rejectedUrl))
        assertFalse(registry.isGated("MWEB"))
        assertEquals(StreamDenialKind.TOKEN_REJECTED, registry.reportDenied(rejectedUrl))
        assertTrue(registry.isGated("MWEB"))

        // Expiry clears the gate automatically.
        nowMs += 31_000L
        assertFalse(registry.isGated("VISIONOS"))
        assertFalse(registry.isGated("MWEB"))
    }

    @Test
    fun `VideoDecoderRecoveryPolicy bounds reprepares and resets on first frame`() {
        val policy = VideoDecoderRecoveryPolicy(maxPerVideo = 3)

        // Needs first frame rendered before accepting the next reprepare.
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.REPREPARE,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODING_FAILED, formatHandled = true),
        )
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.GIVE_UP,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODING_FAILED, formatHandled = true),
        )

        policy.onFirstFrameRendered()
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.REPREPARE,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, formatHandled = true),
        )
        policy.onFirstFrameRendered()
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.REPREPARE,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODING_FAILED, formatHandled = true),
        )
        policy.onFirstFrameRendered()

        // 4th attempt exceeds maxPerVideo = 3.
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.GIVE_UP,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODING_FAILED, formatHandled = true),
        )

        policy.reset()
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.GIVE_UP,
            policy.onDecoderError(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, formatHandled = true),
        )
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.GIVE_UP,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODING_FAILED, formatHandled = false),
        )
        assertEquals(
            VideoDecoderRecoveryPolicy.Decision.REPREPARE,
            policy.onDecoderError(PlaybackException.ERROR_CODE_DECODING_FAILED, formatHandled = true),
        )
    }

    @Test
    fun `VideoCodecUtils maps codecs and honors preferred codec ordering`() {
        assertEquals("av1", VideoCodecUtils.codecKeyFromMimeType("""video/mp4; codecs="av01.0.05M.08""""))
        assertEquals("vp9", VideoCodecUtils.codecKeyFromMimeType("""video/webm; codecs="vp09.00.41.08""""))
        assertEquals("h264", VideoCodecUtils.codecKeyFromMimeType("""video/mp4; codecs="avc1.640028""""))

        val preferred = VideoCodecUtils.preferredVideoMimeTypes("h264,vp9")
        assertEquals("video/avc", preferred[0])
        assertEquals("video/x-vnd.on2.vp9", preferred[1])
        assertTrue(VideoCodecUtils.codecRankWithPreference("vp9", "vp9,h264") < VideoCodecUtils.codecRankWithPreference("h264", "vp9,h264"))
    }
}
