package com.drliki.MusicLi.presentation.video

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import kotlin.math.abs

internal class VideoSpeedHold {
    @Volatile
    var baseSpeed: Float = 1.0f

    fun rateSpeed(requestedSpeed: Float): Float {
        val base = baseSpeed.coerceIn(0.25f, 3.0f)
        // Only change MediaCodec operating rate when the user intentionally changes playback speed,
        // NOT for small clock-sync micro-nudges around baseSpeed (prevents frame holding/stutter).
        return if (abs(requestedSpeed - base) <= 0.30f) base else requestedSpeed
    }
}

@OptIn(UnstableApi::class)
internal class MusicLiVideoRenderer(
    builder: Builder,
    private val speedHold: VideoSpeedHold,
) : MediaCodecVideoRenderer(builder) {
    override fun getCodecOperatingRateV23(
        targetPlaybackSpeed: Float,
        format: Format,
        streamFormats: Array<Format>,
    ): Float = super.getCodecOperatingRateV23(
        speedHold.rateSpeed(targetPlaybackSpeed),
        format,
        streamFormats,
    )
}

@OptIn(UnstableApi::class)
internal class VideoRenderersFactory(
    context: Context,
    private val speedHold: VideoSpeedHold,
) : DefaultRenderersFactory(context) {
    init {
        setEnableDecoderFallback(true)
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        out.add(
            MusicLiVideoRenderer(
                MediaCodecVideoRenderer.Builder(context)
                    .setCodecAdapterFactory(codecAdapterFactory)
                    .setMediaCodecSelector(mediaCodecSelector)
                    .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                    .setEnableDecoderFallback(true)
                    .setEventHandler(eventHandler)
                    .setEventListener(eventListener)
                    .setMaxDroppedFramesToNotify(5),
                speedHold = speedHold,
            ),
        )
    }
}
