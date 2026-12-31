package com.drliki.MusicLi.data.video

internal enum class VideoSurfaceMode {
    INLINE,
    PIP,
    PORTRAIT_9_16,
    FULLSCREEN,
}

/**
 * Surface-, network-, speed-, and codec-aware Auto quality selector for synced videos:
 * - Wi-Fi (`INLINE`, `9:16`, `FULLSCREEN`): up to 4K (`2160p`)
 * - Mobile data / metered Wi-Fi (`INLINE`, `9:16`, `FULLSCREEN`): up to `1080p`
 * - PiP mini window: capped at `480p`
 * - Adapts to measured bandwidth with headroom, supports instant stall step-down and cautious step-up.
 */
internal object AutoQualityPolicy {
    const val WIFI_AUTO_MAX_HEIGHT = 2160
    const val MOBILE_AUTO_MAX_HEIGHT = 1080
    const val PIP_MAX_HEIGHT = 480
    private const val BITRATE_HEADROOM_FACTOR = 0.80

    fun maxHeightFor(
        surface: VideoSurfaceMode,
        isMeteredOrMobile: Boolean,
    ): Int = when (surface) {
        VideoSurfaceMode.PIP -> PIP_MAX_HEIGHT
        VideoSurfaceMode.INLINE, VideoSurfaceMode.PORTRAIT_9_16, VideoSurfaceMode.FULLSCREEN ->
            if (isMeteredOrMobile) MOBILE_AUTO_MAX_HEIGHT else WIFI_AUTO_MAX_HEIGHT
    }

    fun selectAutoStream(
        availableStreams: List<YouTubeVideoStream>,
        surface: VideoSurfaceMode,
        isMeteredOrMobile: Boolean,
        cap30Fps: Boolean = false,
        allowSoftwareAv1: Boolean = false,
        measuredBitrateBps: Long = 0L,
        stepDownRungs: Int = 0,
        preferredCodec: String? = null,
        isHardwareAv1Supported: Boolean = true,
    ): YouTubeVideoStream? {
        if (availableStreams.isEmpty()) return null
        val filtered = filterStreams(availableStreams, cap30Fps, allowSoftwareAv1, isHardwareAv1Supported)
        val capHeight = maxHeightFor(surface, isMeteredOrMobile)

        val underCap = filtered.filter { (it.height ?: 0) in 1..capHeight }
            .ifEmpty { listOfNotNull(filtered.minByOrNull { it.height ?: Int.MAX_VALUE }) }

        // Group best candidate per height descending
        val byHeightDesc = underCap
            .groupBy { it.height ?: 0 }
            .entries
            .sortedByDescending { it.key }
            .map { (_, group) ->
                group.minWithOrNull(
                    compareBy<YouTubeVideoStream> {
                        VideoCodecUtils.codecRankWithPreference(
                            VideoCodecUtils.codecKeyFromMimeType(it.mimeType ?: it.codec),
                            preferredCodec,
                        )
                    }.thenBy { if (it.fps != null && it.fps > 30) 1 else 0 }
                        .thenByDescending { it.bitrate ?: 0 }
                )!!
            }

        val speedPickedIndex = if (measuredBitrateBps > 0L) {
            val budget = (measuredBitrateBps * BITRATE_HEADROOM_FACTOR).toLong()
            val idx = byHeightDesc.indexOfFirst { stream ->
                val bps = stream.bitrate?.toLong() ?: estimateBitrateForHeight(stream.height ?: 720)
                bps <= budget
            }
            if (idx >= 0) idx else byHeightDesc.lastIndex
        } else {
            // Sensible first-start cap when no measurement exists yet: prefer 1080p on Wi-Fi, 720p on mobile, 480p in PiP.
            val initialTarget = when (surface) {
                VideoSurfaceMode.PIP -> 480
                VideoSurfaceMode.INLINE, VideoSurfaceMode.PORTRAIT_9_16, VideoSurfaceMode.FULLSCREEN ->
                    if (isMeteredOrMobile) 720 else 1080
            }
            val idx = byHeightDesc.indexOfFirst { (it.height ?: 0) <= initialTarget }
            if (idx >= 0) idx else byHeightDesc.lastIndex
        }

        val finalIndex = (speedPickedIndex + stepDownRungs.coerceAtLeast(0))
            .coerceIn(0, byHeightDesc.lastIndex)
        return byHeightDesc[finalIndex]
    }

    fun filterStreams(
        streams: List<YouTubeVideoStream>,
        cap30Fps: Boolean,
        allowSoftwareAv1: Boolean,
        isHardwareAv1Supported: Boolean,
    ): List<YouTubeVideoStream> {
        var pool = streams
        if (cap30Fps) {
            val fps30 = pool.filter { (it.fps ?: 30) <= 30 }
            if (fps30.isNotEmpty()) pool = fps30
        }
        if (!allowSoftwareAv1 && !isHardwareAv1Supported) {
            val nonAv1 = pool.filterNot {
                VideoCodecUtils.codecKeyFromMimeType(it.mimeType ?: it.codec) == "av1"
            }
            if (nonAv1.isNotEmpty()) pool = nonAv1
        }
        return pool
    }

    fun nextStepDown(
        current: YouTubeVideoStream,
        availableStreams: List<YouTubeVideoStream>,
        cap30Fps: Boolean = false,
        allowSoftwareAv1: Boolean = false,
        isHardwareAv1Supported: Boolean = true,
    ): YouTubeVideoStream? {
        val currentHeight = current.height ?: return null
        return filterStreams(availableStreams, cap30Fps, allowSoftwareAv1, isHardwareAv1Supported)
            .filter { (it.height ?: Int.MAX_VALUE) < currentHeight }
            .maxByOrNull { it.height ?: 0 }
    }

    fun nextStepUp(
        current: YouTubeVideoStream,
        availableStreams: List<YouTubeVideoStream>,
        surface: VideoSurfaceMode,
        isMeteredOrMobile: Boolean,
        cap30Fps: Boolean = false,
        allowSoftwareAv1: Boolean = false,
        measuredBitrateBps: Long = 0L,
        isHardwareAv1Supported: Boolean = true,
    ): YouTubeVideoStream? {
        val currentHeight = current.height ?: return null
        val capHeight = maxHeightFor(surface, isMeteredOrMobile)
        val candidates = filterStreams(availableStreams, cap30Fps, allowSoftwareAv1, isHardwareAv1Supported)
            .filter { (it.height ?: 0) in (currentHeight + 1)..capHeight }
            .sortedBy { it.height ?: Int.MAX_VALUE }
        val next = candidates.firstOrNull() ?: return null
        if (measuredBitrateBps > 0L) {
            val needed = next.bitrate?.toLong() ?: estimateBitrateForHeight(next.height ?: 720)
            if (measuredBitrateBps < (needed * 1.25).toLong()) return null
        }
        return next
    }

    internal fun estimateBitrateForHeight(height: Int): Long = when {
        height >= 2160 -> 12_000_000L
        height >= 1440 -> 6_500_000L
        height >= 1080 -> 3_200_000L
        height >= 720 -> 1_600_000L
        height >= 480 -> 800_000L
        else -> 450_000L
    }
}
