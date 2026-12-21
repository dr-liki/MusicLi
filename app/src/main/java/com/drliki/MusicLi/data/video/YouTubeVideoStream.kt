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
    val isDirectOmv: Boolean = false,
    val adaptiveManifestUri: String? = null,
    val sabrInfo: SabrStreamInfo? = null,
    val sabrClient: VideoInnerTubeClient? = null,
)
