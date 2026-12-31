package com.drliki.MusicLi.data.video

import com.drliki.MusicLi.data.video.innertube.VideoInnerTubeClient
import com.drliki.MusicLi.data.video.sabr.integration.SabrStreamInfo

enum class VideoResizeMode(
    val storageKey: String,
    val label: String,
) {
    FIT("fit", "Fit"),
    FILL("fill", "Fill"),
    ZOOM("zoom", "Zoom");

    fun next(): VideoResizeMode = when (this) {
        FIT -> FILL
        FILL -> ZOOM
        ZOOM -> FIT
    }

    companion object {
        fun fromStorageKey(key: String?): VideoResizeMode =
            entries.firstOrNull { it.storageKey == key } ?: FIT
    }
}

enum class VideoEndBehavior(
    val storageKey: String,
    val label: String,
) {
    ASK("ask", "Ask to repeat"),
    AUTO_REPEAT("auto_repeat", "Auto-repeat"),
    STOP("stop", "Keep stopped");

    companion object {
        fun fromStorageKey(key: String?): VideoEndBehavior =
            entries.firstOrNull { it.storageKey == key } ?: ASK
    }
}

enum class PreferredYouTubeClient(
    val storageKey: String,
    val label: String,
) {
    AUTOMATIC("auto", "Automatic"),
    VISIONOS("visionos", "visionOS"),
    MWEB("mweb", "Mobile Web (SABR)"),
    WEB("web", "Web (SABR)"),
    TV_TIZEN("tv_tizen", "TV (Tizen)"),
    TV_SIMPLY("tv_simply", "TV Simply"),
    ANDROID_VR("android_vr", "Android VR");

    companion object {
        fun fromStorageKey(key: String?): PreferredYouTubeClient =
            entries.firstOrNull { it.storageKey == key } ?: AUTOMATIC
    }
}

data class YouTubeVideoStream(
    val videoId: String,
    val url: String,
    val itag: Int? = null,
    val mimeType: String? = null,
    val codec: String? = null,
    val resolution: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Int? = null,
    val bitrate: Int? = null,
    val durationMs: Long? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val expiresAtEpochMs: Long? = null,
    val initRange: String? = null,
    val indexRange: String? = null,
    val isMuxed: Boolean = false,
    val sabrInfo: SabrStreamInfo? = null,
) {
    val isSabr: Boolean get() = sabrInfo != null

    /** Approximate stream size in MB for the quality picker (`C1`). */
    fun estimatedSizeMb(durationMsFallback: Long? = null): Double? {
        val bps = bitrate?.takeIf { it > 0 }?.toDouble() ?: return null
        val ms = (durationMs ?: durationMsFallback)?.takeIf { it > 0L } ?: return null
        return (bps * (ms / 1_000.0)) / 8_000_000.0
    }

    val displayQuality: String
        get() = when (height) {
            2160 -> "2160p (4K)"
            1440 -> "1440p (2K)"
            1080 -> "1080p (FHD)"
            720 -> "720p (HD)"
            480 -> "480p"
            360 -> "360p"
            240 -> "240p"
            144 -> "144p"
            else -> resolution?.takeIf { it.isNotBlank() }
                ?: if (height != null && height > 0) "${height}p" else "Auto"
        }
}

data class SyncedVideoStreamBundle(
    val videoId: String,
    val defaultStream: YouTubeVideoStream,
    val availableStreams: List<YouTubeVideoStream>,
    val pairedAudioStreamUrl: String? = null,
    val pairedAudioHeaders: Map<String, String> = emptyMap(),
    val pairedAudioBitrate: Int? = null,
    val clientName: String? = null,
    val introOffsetMs: Long = 0L,
    val manualOffsetMs: Long = 0L,
    val midVideoSkipSegments: List<Pair<Long, Long>> = emptyList(),
    val storyboardSpec: String? = null,
    val category: String? = null,
    val isDirectOmv: Boolean = false,
    val adaptiveManifestUri: String? = null,
    val sabrInfo: SabrStreamInfo? = null,
    val sabrClient: VideoInnerTubeClient? = null,
)
