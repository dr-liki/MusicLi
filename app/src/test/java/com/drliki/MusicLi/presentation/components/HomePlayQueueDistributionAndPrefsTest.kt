package com.drliki.MusicLi.presentation.components

import com.drliki.MusicLi.data.preferences.HomePlayQueueDisplayMode
import com.drliki.MusicLi.data.preferences.NowPlayingLayout
import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class HomePlayQueueDistributionAndPrefsTest {

    @Test
    fun `preference enums default safely and round-trip storage keys`() {
        assertThat(HomePlayQueueDisplayMode.entries).hasSize(7)
        assertThat(HomePlayQueueDisplayMode.fromStorageKey(null))
            .isEqualTo(HomePlayQueueDisplayMode.COMPACT_SQUARE)
        assertThat(HomePlayQueueDisplayMode.fromStorageKey("list"))
            .isEqualTo(HomePlayQueueDisplayMode.COMPACT_SQUARE)
        assertThat(HomePlayQueueDisplayMode.fromStorageKey("unknown_key"))
            .isEqualTo(HomePlayQueueDisplayMode.COMPACT_SQUARE)
        HomePlayQueueDisplayMode.entries.forEach { mode ->
            assertThat(HomePlayQueueDisplayMode.fromStorageKey(mode.storageKey)).isEqualTo(mode)
        }

        assertThat(NowPlayingLayout.entries).hasSize(4)
        assertThat(NowPlayingLayout.fromStorageKey(null)).isEqualTo(NowPlayingLayout.CLASSIC)
        assertThat(NowPlayingLayout.fromStorageKey("invalid")).isEqualTo(NowPlayingLayout.CLASSIC)
        NowPlayingLayout.entries.forEach { layout ->
            assertThat(NowPlayingLayout.fromStorageKey(layout.storageKey)).isEqualTo(layout)
        }

        assertThat(SyncedVideoRankingMode.entries).hasSize(4)
        assertThat(SyncedVideoRankingMode.fromStorageKey(null))
            .isEqualTo(SyncedVideoRankingMode.BALANCED_OMV)
        SyncedVideoRankingMode.entries.forEach { ranking ->
            assertThat(SyncedVideoRankingMode.fromStorageKey(ranking.storageKey)).isEqualTo(ranking)
        }
    }
}
