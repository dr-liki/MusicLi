package com.drliki.MusicLi.data.video

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.util.Log
import com.drliki.MusicLi.di.YouTubeOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "YouTubeStreamExtractor"
const val YOUTUBE_ORIGIN = "https://www.youtube.com"
const val ANDROID_VR_USER_AGENT =
    "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip"
private const val VISIONOS_USER_AGENT =
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
private const val YOUTUBE_WEB_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

class YouTubeRateLimitedException(message: String, cause: Throwable? = null) : IOException(message, cause)

private val CODECS_ATTR_REGEX = Regex("""codecs\s*=\s*"?([^";\s]+)""", RegexOption.IGNORE_CASE)

internal fun extractCodecFromMimeType(mimeType: String?): String? =
    CODECS_ATTR_REGEX.find(mimeType.orEmpty())?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

private data class InnerTubeProbeResult(
    val bundle: SyncedVideoStreamBundle? = null,
    val rateLimitedOrBlocked: Boolean = false,
    val noResponseError: IOException? = null,
)

/** Higher is better for the same resolution: H.264 is the one every phone decodes well. */
internal fun videoCodecPreference(codec: String?): Int {
    val value = codec.orEmpty().lowercase()
    return when {
        value.startsWith("avc") -> 3
        value.startsWith("vp9") || value.startsWith("vp09") -> 2
        value.startsWith("hev") || value.startsWith("hvc") -> 1
        else -> 0
    }
}

internal fun videoCodecMime(codec: String?): String? {
    val value = codec.orEmpty().lowercase()
    return when {
        value.startsWith("avc") -> "video/avc"
        value.startsWith("vp9") || value.startsWith("vp09") -> "video/x-vnd.on2.vp9"
        value.startsWith("av01") -> "video/av01"
        value.startsWith("hev") || value.startsWith("hvc") -> "video/hevc"
        else -> null
    }
}

internal fun parseFpsFromQualityLabel(qualityLabel: String?): Int? {
    val label = qualityLabel.orEmpty()
    val match = Regex("""\d+p(\d{2,3})""", RegexOption.IGNORE_CASE).find(label) ?: return null
    return match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
}

internal fun parseResolutionHeight(resolution: String?, height: Int): Int {
    if (height > 0) return height
    return Regex("""\d+""").find(resolution.orEmpty())?.value?.toIntOrNull() ?: 0
}

internal object VideoDecoderSupport {
    private val decoders: List<MediaCodecInfo> by lazy {
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder }
        }.getOrDefault(emptyList())
    }

    private fun MediaCodecInfo.VideoCapabilities.supportsSizeAndRate(w: Int, height: Int, fps: Int): Boolean {
        if (height <= 0) return true
        val rate = fps.coerceAtLeast(1).toDouble()
        return areSizeAndRateSupported(w, height, rate) ||
            areSizeAndRateSupported(height, w, rate) ||
            (fps <= 30 && (isSizeSupported(w, height) || isSizeSupported(height, w)))
    }

    fun canDecode(
        codec: String?,
        width: Int,
        height: Int,
        fps: Int = 30,
        allowSoftwareAv1: Boolean = false,
    ): Boolean {
        val mime = videoCodecMime(codec) ?: return true
        if (decoders.isEmpty()) return true
        val w = if (width > 0) width else (height * 16 / 9 + 1) / 2 * 2
        val matching = decoders.filter { info ->
            runCatching {
                val type = info.supportedTypes.firstOrNull { it.equals(mime, ignoreCase = true) }
                    ?: return@runCatching false
                val video = info.getCapabilitiesForType(type).videoCapabilities
                    ?: return@runCatching false
                video.supportsSizeAndRate(w, height, fps)
            }.getOrDefault(false)
        }
        if (matching.isEmpty()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (mime == "video/av01" && height >= 720) {
                return if (allowSoftwareAv1) true else matching.any { it.isHardwareAccelerated }
            }
            if (height > 1080 || (height >= 1080 && fps > 30)) {
                return matching.any { it.isHardwareAccelerated }
            }
        }
        return true
    }

    fun hasHardwareAv1Decoder(height: Int = 1080, fps: Int = 30): Boolean =
        isHardwareAcceleratedSupported("av1", (height * 16 / 9 + 1) / 2 * 2, height, fps)

    fun isHardwareAcceleratedSupported(codec: String?, width: Int, height: Int, fps: Int = 30): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val mime = videoCodecMime(codec) ?: return false
        if (decoders.isEmpty()) return false
        val w = if (width > 0) width else (height * 16 / 9 + 1) / 2 * 2
        return decoders.any { info ->
            info.isHardwareAccelerated && runCatching {
                val type = info.supportedTypes.firstOrNull { it.equals(mime, ignoreCase = true) }
                    ?: return@runCatching false
                val video = info.getCapabilitiesForType(type).videoCapabilities
                    ?: return@runCatching false
                video.supportsSizeAndRate(w, height, fps)
            }.getOrDefault(false)
        }
    }
}

internal fun isSmoothAutoStreamCandidate(
    stream: YouTubeVideoStream,
    hardwareSupportedChecker: (YouTubeVideoStream) -> Boolean = { candidate ->
        VideoDecoderSupport.isHardwareAcceleratedSupported(
            codec = candidate.codec,
            width = candidate.width ?: 0,
            height = candidate.height ?: 0,
            fps = candidate.fps ?: 30,
        )
    },
): Boolean {
    val fpsOk = (stream.fps ?: 30) <= 30
    val codec = stream.codec.orEmpty().lowercase()
    val safeCodec = videoCodecPreference(codec) >= 2 || hardwareSupportedChecker(stream)
    return fpsOk && safeCodec
}

internal fun selectBestVideoStreamForHeight(
    streams: List<YouTubeVideoStream>,
    height: Int,
    hardwareSupportedChecker: (YouTubeVideoStream) -> Boolean = { candidate ->
        VideoDecoderSupport.isHardwareAcceleratedSupported(
            codec = candidate.codec,
            width = candidate.width ?: 0,
            height = height,
            fps = candidate.fps ?: 30,
        )
    },
): YouTubeVideoStream = streams.maxWithOrNull(
    compareBy<YouTubeVideoStream> { hardwareSupportedChecker(it) }
        .thenBy { if ((it.fps ?: 30) <= 30) 1 else 0 }
        .thenBy { videoCodecPreference(it.codec) }
        .thenBy { if (it.mimeType?.contains("mp4", ignoreCase = true) == true) 1 else 0 }
        .thenBy { it.bitrate ?: 0 }
)!!

internal fun selectDefaultAutoVideoStream(
    availableStreams: List<YouTubeVideoStream>,
    hardwareSupportedChecker: (YouTubeVideoStream) -> Boolean = { candidate ->
        VideoDecoderSupport.isHardwareAcceleratedSupported(
            codec = candidate.codec,
            width = candidate.width ?: 0,
            height = candidate.height ?: 0,
            fps = candidate.fps ?: 30,
        )
    },
): YouTubeVideoStream {
    return availableStreams.firstOrNull { it.height == 720 && isSmoothAutoStreamCandidate(it, hardwareSupportedChecker) }
        ?: availableStreams.firstOrNull { it.height == 720 }
        ?: availableStreams.firstOrNull { it.height == 480 && isSmoothAutoStreamCandidate(it, hardwareSupportedChecker) }
        ?: availableStreams.firstOrNull { it.height == 1080 && isSmoothAutoStreamCandidate(it, hardwareSupportedChecker) }
        ?: availableStreams.firstOrNull { it.height == 1080 }
        ?: availableStreams.first()
}

internal fun selectBestUhdAutoVideoStream(
    availableStreams: List<YouTubeVideoStream>,
    hardwareSupportedChecker: (YouTubeVideoStream) -> Boolean = { candidate ->
        VideoDecoderSupport.isHardwareAcceleratedSupported(
            codec = candidate.codec,
            width = candidate.width ?: 0,
            height = candidate.height ?: 0,
            fps = candidate.fps ?: 30,
        )
    },
): YouTubeVideoStream {
    return availableStreams
        .filter { hardwareSupportedChecker(it) && (it.height ?: 0) > 0 }
        .maxWithOrNull(
            compareBy<YouTubeVideoStream> { it.height ?: 0 }
                .thenBy { videoCodecPreference(it.codec) }
                .thenBy { it.bitrate ?: 0 }
        )
        ?: availableStreams
            .filter { (it.height ?: 0) > 0 }
            .maxWithOrNull(
                compareBy<YouTubeVideoStream> { it.height ?: 0 }
                    .thenBy { videoCodecPreference(it.codec) }
                    .thenBy { it.bitrate ?: 0 }
            )
        ?: selectDefaultAutoVideoStream(availableStreams, hardwareSupportedChecker)
}

internal fun parseStreamExpiresAtMs(streamUrl: String, nowMs: Long): Long {
    val expireSeconds = runCatching {
        Uri.parse(streamUrl).getQueryParameter("expire")?.toLongOrNull()
    }.getOrNull()
    return if (expireSeconds != null && expireSeconds > 1_000_000_000L) {
        expireSeconds * 1_000L
    } else {
        nowMs + 5 * 60 * 60 * 1000L
    }
}

@Singleton
class YouTubeStreamExtractor @Inject constructor(
    @YouTubeOkHttpClient private val http: OkHttpClient,
) {
    private val downloader = OkHttpNewPipeDownloader(http)

    @Volatile
    private var initialized = false

    private fun initialize() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    try {
                        NewPipe.init(downloader)
                    } catch (e: Exception) {
                        Log.w(TAG, "NewPipe already initialized or failed: ${e.message}")
                    }
                    initialized = true
                }
            }
        }
    }

    suspend fun resolveVideoStreamBundle(
        videoId: String,
        forceSabr: Boolean = false,
        preferredClient: PreferredYouTubeClient = PreferredYouTubeClient.AUTOMATIC,
        allowSoftwareAv1: Boolean = false,
    ): SyncedVideoStreamBundle = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        initialize()

        // 1. Flow-grade multi-client extraction ladder:
        //    (Preferred client override) -> (Tizen promotion if walled) -> VISIONOS -> WEB/MWEB SABR -> TV_TIZEN -> ANDROID_VR -> MOBILE -> SpareWebSession/Reroll
        val flowOutcome = FlowVideoExtractor.extractBundle(
            videoId = videoId,
            now = now,
            forceSabr = forceSabr,
            preferredClient = preferredClient,
            allowSoftwareAv1 = allowSoftwareAv1,
        )
        flowOutcome?.bundle?.let { return@withContext it }

        // 2. Fall back to NewPipeExtractor (supporting videoOnly + progressive muxed videoStreams)
        val info = try {
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            val isRateLimited = flowOutcome?.rateLimitedOrWalled == true || isRateLimitOrBotError(error)
            if (isRateLimited) {
                throw YouTubeRateLimitedException("YouTube rate-limited or unreachable for $videoId", error)
            }
            throw IOException("YouTube video stream extraction failed for $videoId", error)
        }

        fun filterDecodableStreams(
            source: List<org.schabi.newpipe.extractor.stream.VideoStream>
        ): List<org.schabi.newpipe.extractor.stream.VideoStream> = source.filter { stream ->
            val h = parseResolutionHeight(stream.resolution, stream.height)
            stream.content.isNotBlank() && (
                stream.format?.mimeType?.contains("mp4", ignoreCase = true) == true ||
                    stream.format?.mimeType?.contains("webm", ignoreCase = true) == true
                ) && VideoDecoderSupport.canDecode(
                stream.codec,
                stream.width,
                h,
                stream.fps.takeIf { it > 0 } ?: 30,
            )
        }

        // Keep video-only DASH streams separate from muxed streams so audio-inclusive bitrates don't skew selection,
        // and fall back to raw streams if MediaCodecList reports overly strict capabilities.
        val validStreams = filterDecodableStreams(info.videoOnlyStreams)
            .ifEmpty { filterDecodableStreams(info.videoStreams) }
            .ifEmpty { info.videoOnlyStreams.filter { it.content.isNotBlank() } }
            .ifEmpty { info.videoStreams.filter { it.content.isNotBlank() } }

        if (validStreams.isEmpty()) {
            throw IOException("No supported video streams for $videoId")
        }

        val streamsByHeight = validStreams
            .map { stream ->
                val h = parseResolutionHeight(stream.resolution, stream.height)
                h to stream
            }
            .filter { it.first > 0 }
            .groupBy({ it.first }, { it.second })
            .mapValues { (height, streams) ->
                val converted = streams.map {
                    it.toYouTubeVideoStream(videoId, info.duration, now).copy(height = height)
                }
                selectBestVideoStreamForHeight(converted, height)
            }

        val availableStreams = streamsByHeight.keys.sortedDescending().map { height ->
            streamsByHeight[height]!!
        }

        if (availableStreams.isEmpty()) {
            throw IOException("No video stream resolutions available for $videoId")
        }

        // Default to smooth hardware-accelerated 720p (<=30fps), falling back cleanly
        val defaultStream = selectDefaultAutoVideoStream(availableStreams)

        val pairedAudioUrl = info.audioStreams.maxByOrNull { it.bitrate }?.content
        SyncedVideoStreamBundle(
            videoId = videoId,
            defaultStream = defaultStream,
            availableStreams = availableStreams,
            pairedAudioStreamUrl = pairedAudioUrl,
            pairedAudioHeaders = mapOf(
                "User-Agent" to YOUTUBE_WEB_USER_AGENT,
                "Origin" to YOUTUBE_ORIGIN,
                "Referer" to "$YOUTUBE_ORIGIN/watch?v=$videoId",
            ),
        )
    }

    private suspend fun resolveVideoStreamBundleWithAndroidVrClient(
        videoId: String,
        now: Long,
    ): InnerTubeProbeResult = resolveVideoStreamBundleWithInnerTube(
        videoId = videoId,
        now = now,
        apiUrl = "https://www.youtube.com/youtubei/v1/player?key=AIzaSyD-p045F_WzU-vA_YgX20SCx4KAo&prettyPrint=false",
        jsonBody = """
            {
                "context": {
                    "client": {
                        "clientName": "ANDROID_VR",
                        "clientVersion": "1.60.19",
                        "deviceMake": "Oculus",
                        "deviceModel": "Quest 3",
                        "osName": "Android",
                        "osVersion": "12",
                        "androidSdkVersion": "32",
                        "hl": "en",
                        "gl": "US"
                    }
                },
                "videoId": "$videoId",
                "contentCheckOk": true,
                "racyCheckOk": true
            }
        """.trimIndent(),
        userAgent = ANDROID_VR_USER_AGENT,
        clientNameHeader = "28",
        clientVersionHeader = "1.60.19",
        clientLabel = "ANDROID_VR",
    )

    private suspend fun resolveVideoStreamBundleWithVisionOsClient(
        videoId: String,
        now: Long,
    ): InnerTubeProbeResult = resolveVideoStreamBundleWithInnerTube(
        videoId = videoId,
        now = now,
        apiUrl = "https://www.youtube.com/youtubei/v1/player?key=AIzaSyB-63vPrdThhKuerbB2N_l7Kwwcxj6yUAc&prettyPrint=false",
        jsonBody = """
            {
                "context": {
                    "client": {
                        "clientName": "VISIONOS",
                        "clientVersion": "0.1",
                        "deviceMake": "Apple",
                        "deviceModel": "RealityDevice14,1",
                        "osName": "visionOS",
                        "osVersion": "1.3.21O771",
                        "hl": "en",
                        "gl": "US"
                    }
                },
                "videoId": "$videoId",
                "contentCheckOk": true,
                "racyCheckOk": true
            }
        """.trimIndent(),
        userAgent = VISIONOS_USER_AGENT,
        clientNameHeader = "101",
        clientVersionHeader = "0.1",
        clientLabel = "VISIONOS",
    )

    private suspend fun resolveVideoStreamBundleWithInnerTube(
        videoId: String,
        now: Long,
        apiUrl: String,
        jsonBody: String,
        userAgent: String,
        clientNameHeader: String,
        clientVersionHeader: String,
        clientLabel: String,
    ): InnerTubeProbeResult = withContext(Dispatchers.IO) {
        try {
            val request = okhttp3.Request.Builder()
                .url(apiUrl)
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .header("User-Agent", userAgent)
                .header("X-YouTube-Client-Name", clientNameHeader)
                .header("X-YouTube-Client-Version", clientVersionHeader)
                .header("Origin", YOUTUBE_ORIGIN)
                .header("Referer", "$YOUTUBE_ORIGIN/")
                .build()

            val (httpCode, bodyStr) = http.newCall(request).execute().use { response ->
                response.code to response.body?.string()
            }
            if (httpCode == 429 || httpCode == 403 || bodyStr.isNullOrBlank() || httpCode !in 200..299) {
                return@withContext InnerTubeProbeResult(rateLimitedOrBlocked = httpCode == 429 || httpCode == 403 || bodyStr.isNullOrBlank())
            }

            val root = JSONObject(bodyStr)
            val playability = root.optJSONObject("playabilityStatus")
            val status = playability?.optString("status").orEmpty()
            val reason = playability?.optString("reason").orEmpty()
            if (!status.equals("OK", ignoreCase = true)) {
                val blocked = status.equals("LOGIN_REQUIRED", ignoreCase = true) ||
                    reason.contains("bot", ignoreCase = true) ||
                    reason.contains("sign in", ignoreCase = true) ||
                    reason.contains("rate", ignoreCase = true) ||
                    reason.contains("too many", ignoreCase = true)
                return@withContext InnerTubeProbeResult(rateLimitedOrBlocked = blocked)
            }

            val bundle = parseInnerTubeAdaptiveBundle(
                videoId = videoId,
                root = root,
                now = now,
                userAgent = userAgent,
                clientLabel = clientLabel,
            )
            InnerTubeProbeResult(bundle = bundle)
        } catch (error: IOException) {
            InnerTubeProbeResult(noResponseError = error)
        } catch (error: Exception) {
            InnerTubeProbeResult()
        }
    }

    internal fun parseInnerTubeAdaptiveBundle(
        videoId: String,
        root: JSONObject,
        now: Long,
        userAgent: String,
        clientLabel: String,
    ): SyncedVideoStreamBundle? {
        val streamingData = root.optJSONObject("streamingData") ?: return null
        val adaptive = streamingData.optJSONArray("adaptiveFormats")
        val muxed = streamingData.optJSONArray("formats")
        val durationSec = root.optJSONObject("videoDetails")?.optString("lengthSeconds")?.toLongOrNull() ?: 0L

        var pairedAudioUrl: String? = null
        var bestAudioBitrate = 0
        val extractedStreams = mutableListOf<YouTubeVideoStream>()
        val sourceArray = if (adaptive != null && adaptive.length() > 0) adaptive else muxed ?: return null
        fun collectFromArray(arr: org.json.JSONArray, isMuxedSource: Boolean) {
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                val mime = f.optString("mimeType")
                if (mime.contains("audio", ignoreCase = true) && !mime.contains("video", ignoreCase = true)) {
                    val aUrl = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                    val aBitrate = f.optInt("bitrate", 0)
                    if (aBitrate > bestAudioBitrate || (mime.contains("opus", ignoreCase = true) && pairedAudioUrl == null)) {
                        bestAudioBitrate = aBitrate
                        pairedAudioUrl = aUrl
                    }
                    continue
                }
                if (!mime.contains("video", ignoreCase = true)) continue
                val streamUrl = f.optString("url").takeIf { it.isNotBlank() } ?: continue
                val height = f.optInt("height", 0).takeIf { it > 0 }
                    ?: parseResolutionHeight(f.optString("qualityLabel"), 0)
                if (height <= 0) continue
                val width = f.optInt("width", 0).takeIf { it > 0 }
                val qualityLabel = f.optString("qualityLabel")
                val fps = f.optInt("fps", 0).takeIf { it > 0 } ?: parseFpsFromQualityLabel(qualityLabel)
                val codec = extractCodecFromMimeType(mime)
                val bitrate = f.optInt("bitrate", 0)

                extractedStreams += YouTubeVideoStream(
                    videoId = videoId,
                    url = streamUrl,
                    itag = f.optInt("itag", 0).takeIf { it > 0 },
                    codec = codec,
                    resolution = qualityLabel.ifBlank { "${height}p" },
                    height = height,
                    width = width,
                    fps = fps,
                    bitrate = bitrate,
                    mimeType = mime.substringBefore(";"),
                    durationMs = durationSec.takeIf { it > 0 }?.times(1_000L),
                    expiresAtEpochMs = parseStreamExpiresAtMs(streamUrl, now),
                    isMuxed = isMuxedSource,
                    requestHeaders = mapOf(
                        "User-Agent" to userAgent,
                        "Origin" to YOUTUBE_ORIGIN,
                        "Referer" to "$YOUTUBE_ORIGIN/",
                    ),
                )
            }
        }
        collectFromArray(sourceArray, sourceArray === muxed)
        if (extractedStreams.isEmpty() && muxed != null && sourceArray !== muxed) {
            collectFromArray(muxed, true)
        }
        if (extractedStreams.isEmpty()) return null

        val decodable = extractedStreams.filter {
            VideoDecoderSupport.canDecode(it.codec, it.width ?: 0, it.height ?: 0, it.fps ?: 30)
        }.ifEmpty { extractedStreams }

        val streamsByHeight = decodable
            .groupBy { it.height!! }
            .mapValues { (height, streams) ->
                selectBestVideoStreamForHeight(streams, height)
            }

        val availableStreams = streamsByHeight.keys.sortedDescending().map { streamsByHeight[it]!! }
        if (availableStreams.isEmpty()) return null

        val defaultStream = selectDefaultAutoVideoStream(availableStreams)

        return SyncedVideoStreamBundle(
            videoId = videoId,
            defaultStream = defaultStream,
            availableStreams = availableStreams,
            pairedAudioStreamUrl = pairedAudioUrl,
            pairedAudioHeaders = mapOf(
                "User-Agent" to userAgent,
                "Origin" to YOUTUBE_ORIGIN,
                "Referer" to "$YOUTUBE_ORIGIN/",
            ),
            clientName = clientLabel,
        )
    }

    private fun isRateLimitOrBotError(error: Throwable?): Boolean {
        var current = error
        while (current != null) {
            val msg = current.message.orEmpty()
            if (
                msg.contains("429") ||
                msg.contains("403") ||
                msg.contains("bot", ignoreCase = true) ||
                msg.contains("sign in", ignoreCase = true) ||
                msg.contains("captcha", ignoreCase = true) ||
                msg.contains("rate limit", ignoreCase = true) ||
                msg.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                current.javaClass.simpleName.contains("ReCaptcha", ignoreCase = true)
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    data class SubtitleTrackInfo(
        val url: String,
        val languageTag: String,
        val isAutoGenerated: Boolean,
        val extension: String,
    )

    suspend fun fetchSubtitleTracks(videoId: String): List<SubtitleTrackInfo> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        initialize()
        runCatching {
            val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            info.subtitles.orEmpty().mapNotNull { sub ->
                val url = sub.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                SubtitleTrackInfo(
                    url = url,
                    languageTag = sub.locale?.toLanguageTag().orEmpty().ifBlank { sub.languageTag.orEmpty() },
                    isAutoGenerated = sub.isAutoGenerated,
                    extension = sub.format?.suffix.orEmpty(),
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchVideosChecked(query: String, limit: Int = 15): List<RawVideoResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val candidates = mutableListOf<RawVideoResult>()
        var primaryFailure: Throwable? = null
        try {
            val jsonBody = """
                {
                    "context": {
                        "client": {
                            "clientName": "WEB",
                            "clientVersion": "2.20261011.05.00",
                            "hl": "en",
                            "gl": "US"
                        }
                    },
                    "query": ${JSONObject.quote(query)}
                }
            """.trimIndent()

            val request = okhttp3.Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .header("User-Agent", YOUTUBE_WEB_USER_AGENT)
                .build()

            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    primaryFailure = YouTubeRateLimitedException("YouTube search HTTP ${response.code}")
                } else {
                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        primaryFailure = YouTubeRateLimitedException("Empty response from YouTube search")
                    } else {
                        parseVideoRenderers(JSONObject(body), candidates, limit)
                    }
                }
            }
        } catch (error: IOException) {
            primaryFailure = YouTubeRateLimitedException("No response from YouTube search", error)
        } catch (error: Exception) {
            primaryFailure = error
        }

        var fallbackFailure: Throwable? = null
        if (candidates.isEmpty()) {
            try {
                initialize()
                val searchInfo = org.schabi.newpipe.extractor.search.SearchInfo.getInfo(
                    ServiceList.YouTube,
                    ServiceList.YouTube.searchQHFactory.fromQuery(query),
                )
                searchInfo.relatedItems.forEach { item ->
                    if (item is org.schabi.newpipe.extractor.stream.StreamInfoItem) {
                        val vId = extractYoutubeVideoId(item.url) ?: return@forEach
                        candidates += RawVideoResult(
                            videoId = vId,
                            title = item.name.orEmpty(),
                            channel = item.uploaderName.orEmpty(),
                            durationSeconds = item.duration.takeIf { it > 0 }?.toInt(),
                            thumbnailUrl = item.thumbnails.lastOrNull()?.url?.takeIf { it.isNotBlank() }
                                ?: "https://i.ytimg.com/vi/$vId/hqdefault.jpg",
                        )
                    }
                }
            } catch (error: Exception) {
                fallbackFailure = error
            }
        }
        if (candidates.isEmpty() && (primaryFailure != null || fallbackFailure != null)) {
            throw YouTubeRateLimitedException(
                "YouTube search unavailable or rate-limited",
                primaryFailure ?: fallbackFailure
            )
        }
        candidates.distinctBy { it.videoId }.take(limit)
    }

    suspend fun searchVideos(query: String, limit: Int = 15): List<RawVideoResult> =
        runCatching { searchVideosChecked(query, limit) }.getOrDefault(emptyList())

    private fun parseVideoRenderers(obj: Any?, out: MutableList<RawVideoResult>, limit: Int) {
        if (out.size >= limit) return
        when (obj) {
            is JSONObject -> {
                if (obj.has("videoRenderer")) {
                    val vr = obj.optJSONObject("videoRenderer")
                    if (vr != null) {
                        val vId = vr.optString("videoId")
                        val title = vr.optJSONObject("title")
                            ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                            ?: vr.optJSONObject("title")?.optString("simpleText").orEmpty()
                        val channel = vr.optJSONObject("ownerText")
                            ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                            ?: vr.optJSONObject("shortBylineText")
                                ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                        val durationText = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
                        val durationSec = parseDurationSeconds(durationText)
                        val thumbnails = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                        val lastThumb = if (thumbnails != null && thumbnails.length() > 0) {
                            thumbnails.optJSONObject(thumbnails.length() - 1)
                        } else {
                            null
                        }
                        val thumbWidth = lastThumb?.optInt("width", 0) ?: 0
                        val thumbHeight = lastThumb?.optInt("height", 0) ?: 0
                        val thumbUrl = lastThumb?.optString("url")
                            ?.takeIf { it.isNotBlank() }
                            ?: "https://i.ytimg.com/vi/$vId/hqdefault.jpg"
                        val hasSquareThumb = (thumbWidth > 0 && thumbHeight > 0 &&
                            kotlin.math.abs(thumbWidth - thumbHeight) <= 4) ||
                            thumbUrl.contains("googleusercontent.com", ignoreCase = true)
                        val is4kBadged = hasUhdBadge(vr.optJSONArray("badges"))
                        val descriptionSnippet = extractDescriptionSnippet(vr)
                        if (vId.isNotBlank() && title.isNotBlank()) {
                            out += RawVideoResult(
                                videoId = vId,
                                title = title,
                                channel = channel,
                                durationSeconds = durationSec,
                                thumbnailUrl = thumbUrl,
                                is4kBadged = is4kBadged,
                                hasSquareCoverThumbnail = hasSquareThumb,
                                descriptionSnippet = descriptionSnippet,
                            )
                        }
                    }
                }
                for (key in obj.keys()) {
                    parseVideoRenderers(obj.opt(key), out, limit)
                }
            }
            is org.json.JSONArray -> {
                for (i in 0 until obj.length()) {
                    parseVideoRenderers(obj.opt(i), out, limit)
                }
            }
        }
    }

    private fun parseDurationSeconds(text: String): Int? {
        if (text.isBlank()) return null
        val parts = text.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun org.schabi.newpipe.extractor.stream.VideoStream.toYouTubeVideoStream(
        videoId: String,
        durationSeconds: Long,
        now: Long,
    ): YouTubeVideoStream {
        val streamUrl = content
        return YouTubeVideoStream(
            videoId = videoId,
            url = streamUrl,
            itag = itag.takeIf { it >= 0 },
            mimeType = format?.mimeType,
            codec = codec?.takeIf(String::isNotBlank),
            resolution = resolution,
            width = width.takeIf { it > 0 },
            height = height.takeIf { it > 0 },
            fps = fps.takeIf { it > 0 },
            bitrate = bitrate.takeIf { it > 0 },
            durationMs = itagItem?.approxDurationMs?.takeIf { it > 0 }
                ?: durationSeconds.takeIf { it > 0 }?.times(1_000L),
            requestHeaders = mapOf(
                "User-Agent" to YOUTUBE_WEB_USER_AGENT,
                "Origin" to YOUTUBE_ORIGIN,
                "Referer" to "$YOUTUBE_ORIGIN/watch?v=$videoId",
            ),
            expiresAtEpochMs = parseStreamExpiresAtMs(streamUrl, now),
        )
    }
}

data class RawVideoResult(
    val videoId: String,
    val title: String,
    val channel: String,
    val durationSeconds: Int?,
    val thumbnailUrl: String? = null,
    val is4kBadged: Boolean = false,
    val hasSquareCoverThumbnail: Boolean = false,
    val descriptionSnippet: String = "",
)

private fun hasUhdBadge(badges: org.json.JSONArray?): Boolean {
    if (badges == null) return false
    for (i in 0 until badges.length()) {
        val label = badges.optJSONObject(i)
            ?.optJSONObject("metadataBadgeRenderer")
            ?.optString("label")
            .orEmpty()
        if (label.contains("4k", ignoreCase = true) || label.contains("8k", ignoreCase = true)) {
            return true
        }
    }
    return false
}

private fun extractDescriptionSnippet(vr: JSONObject): String {
    val snippetObj = vr.optJSONArray("detailedMetadataSnippets")
        ?.optJSONObject(0)
        ?.optJSONObject("snippetText")
        ?: vr.optJSONObject("descriptionSnippet")
        ?: return ""
    val runs = snippetObj.optJSONArray("runs") ?: return snippetObj.optString("simpleText").orEmpty()
    return buildString {
        for (i in 0 until runs.length()) {
            append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
    }
}

private class OkHttpNewPipeDownloader(
    private val http: OkHttpClient,
) : Downloader() {
    override fun execute(request: Request): Response {
        val headers = request.headers()
        val requestBuilder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), request.dataToSend()?.toRequestBody())

        headers.forEach { (name, values) ->
            values.forEach { value -> requestBuilder.addHeader(name, value) }
        }
        if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            requestBuilder.header("User-Agent", YOUTUBE_WEB_USER_AGENT)
        }
        if (headers.keys.none { it.equals("Accept-Language", ignoreCase = true) }) {
            requestBuilder.header("Accept-Language", "en-US,en;q=0.9")
        }
        if (headers.keys.none { it.equals("Origin", ignoreCase = true) }) {
            requestBuilder.header("Origin", YOUTUBE_ORIGIN)
        }
        if (headers.keys.none { it.equals("Referer", ignoreCase = true) }) {
            requestBuilder.header("Referer", "$YOUTUBE_ORIGIN/")
        }

        return http.newCall(requestBuilder.build()).execute().use { response ->
            Response(
                response.code,
                response.message,
                response.headers.names().associateWith(response.headers::values),
                response.body?.string().orEmpty(),
                response.request.url.toString(),
            )
        }
    }
}
