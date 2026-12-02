package com.drliki.MusicLi.data.service

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class OfflineQueueSkipPolicyTest {

    private fun itemWithScheme(scheme: String?): MediaItem {
        val uri = mockk<Uri> {
            every { getScheme() } returns scheme
        }
        return MediaItem.Builder().setUri(uri).build()
    }

    @Test
    fun `isRemoteMediaItem identifies http, https, navidrome, and jellyfin schemes`() {
        assertThat(isRemoteMediaItem(itemWithScheme("https"))).isTrue()
        assertThat(isRemoteMediaItem(itemWithScheme("http"))).isTrue()
        assertThat(isRemoteMediaItem(itemWithScheme("navidrome"))).isTrue()
        assertThat(isRemoteMediaItem(itemWithScheme("jellyfin"))).isTrue()

        assertThat(isRemoteMediaItem(itemWithScheme("content"))).isFalse()
        assertThat(isRemoteMediaItem(itemWithScheme("file"))).isFalse()
        assertThat(isRemoteMediaItem(null)).isFalse()
    }

    @Test
    fun `findNextPlayableOfflineIndex skips consecutive remote tracks to next local track`() {
        val queue = listOf(
            itemWithScheme("https"),
            itemWithScheme("https"),
            itemWithScheme("navidrome"),
            itemWithScheme("content"),
            itemWithScheme("file"),
        )

        val next = findNextPlayableOfflineIndex(queue, currentIndex = 0, wrapAround = false)
        assertThat(next).isEqualTo(3)
    }

    @Test
    fun `findNextPlayableOfflineIndex wraps around only when wrapAround is true`() {
        val queue = listOf(
            itemWithScheme("content"),
            itemWithScheme("https"),
            itemWithScheme("https"),
        )

        assertThat(findNextPlayableOfflineIndex(queue, currentIndex = 1, wrapAround = false)).isEqualTo(C.INDEX_UNSET)
        assertThat(findNextPlayableOfflineIndex(queue, currentIndex = 1, wrapAround = true)).isEqualTo(0)
    }

    @Test
    fun `findNextPlayableOfflineIndex returns INDEX_UNSET when entire queue is remote`() {
        val queue = listOf(
            itemWithScheme("https"),
            itemWithScheme("jellyfin"),
        )

        assertThat(findNextPlayableOfflineIndex(queue, currentIndex = 0, wrapAround = true)).isEqualTo(C.INDEX_UNSET)
    }
}
