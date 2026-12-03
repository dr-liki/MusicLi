package com.drliki.MusicLi.presentation.video

import com.drliki.MusicLi.data.video.YouTubeRateLimitedException
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.jupiter.api.Test

class SyncedVideoViewModelTest {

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
