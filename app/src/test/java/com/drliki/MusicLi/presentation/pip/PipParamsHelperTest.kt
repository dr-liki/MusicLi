package com.drliki.MusicLi.presentation.pip

import com.drliki.MusicLi.data.preferences.PipAutoEnterMode
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class PipParamsHelperTest {

    @Test
    fun `aspectRatioComponents keeps values inside Android PiP safe bounds and falls back to square`() {
        val (wideNum, wideDen) = PipParamsHelper.aspectRatioComponents(4.5f)
        assertThat(wideNum.toFloat() / wideDen.toFloat())
            .isWithin(0.01f)
            .of(PipParamsHelper.MAX_PIP_ASPECT_RATIO)

        val (tallNum, tallDen) = PipParamsHelper.aspectRatioComponents(0.2f)
        assertThat(tallNum.toFloat() / tallDen.toFloat())
            .isWithin(0.01f)
            .of(PipParamsHelper.MIN_PIP_ASPECT_RATIO)

        val (stdNum, stdDen) = PipParamsHelper.aspectRatioComponents(16f / 9f)
        assertThat(stdNum.toFloat() / stdDen.toFloat())
            .isWithin(0.01f)
            .of(16f / 9f)

        val (zeroNum, zeroDen) = PipParamsHelper.aspectRatioComponents(0f)
        assertThat(zeroNum.toFloat() / zeroDen.toFloat())
            .isWithin(0.01f)
            .of(1f)

        val (nanNum, nanDen) = PipParamsHelper.aspectRatioComponents(Float.NaN)
        assertThat(nanNum.toFloat() / nanDen.toFloat())
            .isWithin(0.01f)
            .of(1f)
    }

    @Test
    fun `shouldAutoEnterPip respects mode, song presence, playback state, and video state`() {
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_AND_ART,
                hasCurrentSong = false,
                isPlaying = true,
                isSyncedVideoActive = true,
                isVideoFullscreen = true,
            )
        ).isFalse()

        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.MANUAL_ONLY,
                hasCurrentSong = true,
                isPlaying = true,
                isSyncedVideoActive = true,
                isVideoFullscreen = true,
            )
        ).isFalse()

        // VIDEO_ONLY triggers only when video is active and either playing or fullscreen.
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_ONLY,
                hasCurrentSong = true,
                isPlaying = true,
                isSyncedVideoActive = false,
                isVideoFullscreen = false,
            )
        ).isFalse()
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_ONLY,
                hasCurrentSong = true,
                isPlaying = true,
                isSyncedVideoActive = true,
                isVideoFullscreen = false,
            )
        ).isTrue()
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_ONLY,
                hasCurrentSong = true,
                isPlaying = false,
                isSyncedVideoActive = true,
                isVideoFullscreen = false,
            )
        ).isFalse()
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_ONLY,
                hasCurrentSong = true,
                isPlaying = false,
                isSyncedVideoActive = true,
                isVideoFullscreen = true,
            )
        ).isTrue()

        // VIDEO_AND_ART triggers on active audio playback even without video.
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_AND_ART,
                hasCurrentSong = true,
                isPlaying = true,
                isSyncedVideoActive = false,
                isVideoFullscreen = false,
            )
        ).isTrue()
        assertThat(
            PipParamsHelper.shouldAutoEnterPip(
                mode = PipAutoEnterMode.VIDEO_AND_ART,
                hasCurrentSong = true,
                isPlaying = false,
                isSyncedVideoActive = false,
                isVideoFullscreen = false,
            )
        ).isFalse()
    }
}
