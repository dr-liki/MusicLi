package com.drliki.MusicLi.data.service.origin

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.drliki.MusicLi.data.model.SyncedLine
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class OriginOsMusicCardTest {

    @Test
    fun `isSupportedDevice detects vivo and iqoo brands case-insensitively`() {
        assertThat(OriginOsMusicCard.isSupportedDevice("vivo", "vivo")).isTrue()
        assertThat(OriginOsMusicCard.isSupportedDevice("VIVO", "iQOO")).isTrue()
        assertThat(OriginOsMusicCard.isSupportedDevice("iQOO", "iQOO")).isTrue()
        assertThat(OriginOsMusicCard.isSupportedDevice("Google", "google")).isFalse()
        assertThat(OriginOsMusicCard.isSupportedDevice("samsung", "samsung")).isFalse()
    }

    @Test
    fun `lrcOf formats synced lines into centisecond LRC and drops unsynced or zero-only lyrics`() {
        assertThat(OriginOsMusicCard.lrcOf(emptyList())).isNull()
        assertThat(
            OriginOsMusicCard.lrcOf(
                listOf(
                    SyncedLine(time = 0, line = "Unsynced line"),
                    SyncedLine(time = 0, line = "Another line"),
                )
            )
        ).isNull()

        val lrc = OriginOsMusicCard.lrcOf(
            listOf(
                SyncedLine(time = -10, line = "Negative skipped"),
                SyncedLine(time = 1_250, line = "First line"),
                SyncedLine(time = 65_009, line = "Second\nwrapped line"),
            )
        )
        assertThat(lrc).isEqualTo("[00:01.25]First line\n[01:05.00]Second wrapped line")
    }

    @Test
    fun `loop mode conversions map shuffle and repeat modes accurately`() {
        assertThat(OriginOsMusicCard.loopModeOf(shuffleEnabled = true, repeatMode = Player.REPEAT_MODE_OFF))
            .isEqualTo(OriginOsMusicCard.LOOP_MODE_RANDOM)
        assertThat(OriginOsMusicCard.loopModeOf(shuffleEnabled = false, repeatMode = Player.REPEAT_MODE_ONE))
            .isEqualTo(OriginOsMusicCard.LOOP_MODE_SINGLE)
        assertThat(OriginOsMusicCard.loopModeOf(shuffleEnabled = false, repeatMode = Player.REPEAT_MODE_ALL))
            .isEqualTo(OriginOsMusicCard.LOOP_MODE_LIST)

        assertThat(OriginOsMusicCard.playModesOf(OriginOsMusicCard.LOOP_MODE_LIST))
            .isEqualTo(false to Player.REPEAT_MODE_ALL)
        assertThat(OriginOsMusicCard.playModesOf(OriginOsMusicCard.LOOP_MODE_SINGLE))
            .isEqualTo(false to Player.REPEAT_MODE_ONE)
        assertThat(OriginOsMusicCard.playModesOf(OriginOsMusicCard.LOOP_MODE_RANDOM))
            .isEqualTo(true to Player.REPEAT_MODE_ALL)
        assertThat(OriginOsMusicCard.playModesOf(99)).isNull()
    }

    @Test
    fun `queueBrowseMediaId round-trips queue index and songId including colons`() {
        val rawId = "saavn:track:abc_123"
        val browseId = OriginOsMusicCard.queueBrowseMediaId(index = 7, songId = rawId)

        assertThat(OriginOsMusicCard.parseQueueBrowseMediaId(browseId)).isEqualTo(7 to rawId)
        assertThat(OriginOsMusicCard.parseQueueBrowseMediaId("auto_all_songs")).isNull()
        assertThat(OriginOsMusicCard.parseQueueBrowseMediaId("vivomusicmix_queue:bad:id")).isNull()
    }

    @Test
    fun `singlePageMedia3 populates empty placeholder and attaches pagination bundle only on last item`() {
        val emptyPage = OriginOsMusicCard.singlePageMedia3(
            items = emptyList(),
            emptyTitle = "Nothing playing",
            emptySubtitle = "Play something in MusicLi",
        )
        assertThat(emptyPage).hasSize(1)
        assertThat(emptyPage[0].mediaId).isEqualTo(OriginOsMusicCard.EMPTY_LIST_MEDIA_ID)
        assertThat(emptyPage[0].mediaMetadata.title?.toString()).isEqualTo("Nothing playing")
        assertThat(emptyPage[0].mediaMetadata.subtitle?.toString()).isEqualTo("Play something in MusicLi")
        assertThat(emptyPage[0].mediaMetadata.isPlayable).isTrue()
        assertThat(emptyPage[0].mediaMetadata.isBrowsable).isFalse()
        assertThat(emptyPage[0].mediaMetadata.extras).isNotNull()

        val first = MediaItem.Builder()
            .setMediaId("song_1")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Track 1").setArtist("Artist A").build())
            .build()
        val second = MediaItem.Builder()
            .setMediaId("song_2")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Track 2").build())
            .build()
        val nonEmpty = OriginOsMusicCard.singlePageMedia3(
            items = listOf(first, second),
            emptyTitle = "Empty",
            emptySubtitle = "None",
        )
        assertThat(nonEmpty).hasSize(2)
        assertThat(nonEmpty[0].mediaMetadata.subtitle?.toString()).isEqualTo("Artist A")
        assertThat(nonEmpty[0].mediaMetadata.extras).isNull()
        assertThat(nonEmpty[1].mediaMetadata.subtitle?.toString()).isEqualTo("")
        assertThat(nonEmpty[1].mediaMetadata.extras).isNotNull()
    }
}
