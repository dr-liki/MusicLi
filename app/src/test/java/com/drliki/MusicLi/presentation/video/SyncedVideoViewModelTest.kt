package com.drliki.MusicLi.presentation.video

import com.drliki.MusicLi.data.video.SyncedVideoStreamBundle
import com.drliki.MusicLi.data.video.YouTubeRateLimitedException
import com.drliki.MusicLi.data.video.YouTubeVideoStream
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.jupiter.api.Test

class SyncedVideoViewModelTest {

    @Test
    fun `auto fallback skips when default stream url matches failing active stream`() {
        val stream720 = YouTubeVideoStream(videoId = "abc12345678", url = "https://example.com/720.mp4", height = 720)
        val stream1080 = YouTubeVideoStream(videoId = "abc12345678", url = "https://example.com/1080.mp4", height = 1080)
        val bundle = SyncedVideoStreamBundle(
            videoId = "abc12345678",
            defaultStream = stream720,
            availableStreams = listOf(stream1080, stream720),
        )

        val sameUrlState = SyncedVideoUiState.Ready(
            bundle = bundle,
            activeStream = stream720,
            selectedHeight = 720,
        )
        val distinctUrlState = SyncedVideoUiState.Ready(
            bundle = bundle,
            activeStream = stream1080,
            selectedHeight = 1080,
        )

        assertThat(SyncedVideoViewModel.shouldFallbackToAutoStreamOnError(sameUrlState)).isFalse()
        assertThat(SyncedVideoViewModel.shouldFallbackToAutoStreamOnError(distinctUrlState)).isTrue()
    }

    @Test
    fun `offline state maps any fetch error to mobile data or wifi prompt`() {
        val error = classifyVideoFetchError(
            isOnline = false,
            error = IOException("Network unreachable"),
        )

        assertThat(error.message).isEqualTo("Switch on mobile data or join a Wi-Fi network")
        assertThat(error.noMatchingVideo).isFalse()
    }

    @Test
    fun `online rate limit or timeout maps to youtube limiting prompt`() {
        val rateLimited = classifyVideoFetchError(
            isOnline = true,
            error = YouTubeRateLimitedException("HTTP 429 from innertube"),
        )
        val timedOut = classifyVideoFetchError(
            isOnline = true,
            error = SocketTimeoutException("Read timed out"),
        )

        assertThat(rateLimited.message).isEqualTo(
            "YouTube is limiting this connection - switch on/off mobile data or join a different Wi-Fi network"
        )
        assertThat(timedOut.message).isEqualTo(
            "YouTube is limiting this connection - switch on/off mobile data or join a different Wi-Fi network"
        )
    }

    @Test
    fun `online empty search result preserves No video found status`() {
        val noMatch = classifyVideoFetchError(
            isOnline = true,
            error = IllegalStateException("No video found for 'Example Song'"),
        )

        assertThat(noMatch.message).isEqualTo("No video found for 'Example Song'")
        assertThat(noMatch.noMatchingVideo).isTrue()
    }
}
