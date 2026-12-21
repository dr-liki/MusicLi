package com.drliki.MusicLi.presentation.components

import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.HomePlayQueueDisplayMode
import com.drliki.MusicLi.data.preferences.NowPlayingLayout
import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class HomePlayQueueDistributionAndPrefsTest {

    @Test
    fun `buildHomePlayQueuePillRows distributes songs across up to 3 rows preserving indices`() {
        val songs = (0..6).map { index ->
            Song.emptySong().copy(id = "song_$index", title = "Track $index")
        }
        val rows = buildHomePlayQueuePillRows(songs)

        assertThat(rows).hasSize(3)
        val flattened = rows.flatMap { it.pills }.map { it.queueIndex to it.song.id }
        assertThat(flattened).containsExactlyElementsIn(
            (0..6).map { it to "song_$it" }
        )
        assertThat(rows.all { it.pills.isNotEmpty() }).isTrue()
    }

    @Test
    fun `preference enums default safely and round-trip storage keys`() {
        assertThat(HomePlayQueueDisplayMode.entries).hasSize(8)
        assertThat(HomePlayQueueDisplayMode.fromStorageKey(null))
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
