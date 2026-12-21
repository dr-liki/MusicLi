package com.drliki.MusicLi.data.video

import androidx.media3.common.PlaybackException

internal class VideoDecoderRecoveryPolicy(
    private val maxPerVideo: Int = MAX_REPREPARES_PER_VIDEO,
) {
    enum class Decision { REPREPARE, GIVE_UP }

    private var awaitingFrame = false
    private var reprepares = 0

    fun onDecoderError(errorCode: Int, formatHandled: Boolean): Decision {
        val transient = errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        if (!transient || !formatHandled || awaitingFrame || reprepares >= maxPerVideo) {
            return Decision.GIVE_UP
        }
        awaitingFrame = true
        reprepares++
        return Decision.REPREPARE
    }

    fun onFirstFrameRendered() {
        awaitingFrame = false
    }

    fun reset() {
        awaitingFrame = false
        reprepares = 0
    }

    companion object {
        const val MAX_REPREPARES_PER_VIDEO = 3
    }
}
