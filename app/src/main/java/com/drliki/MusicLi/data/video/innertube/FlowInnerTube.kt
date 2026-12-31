package com.drliki.MusicLi.data.video.innertube

import android.content.Context
import android.util.Log
import com.drliki.MusicLi.data.video.potoken.VisitorIdentityStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AttestationPlatform {
    WEB,
    DROIDGUARD,
    IOSGUARD,
}

data class YouTubeLocale(
    val gl: String,
    val hl: String,
) {
    companion object {
        val EXTRACTION = YouTubeLocale(gl = "US", hl = "en")
    }
}

@Serializable
data class InnerTubeContext(
    val client: Client,
    val thirdParty: ThirdParty? = null,
    val request: RequestConfig = RequestConfig(),
    val user: UserConfig = UserConfig(),
) {
    @Serializable
    data class Client(
        val clientName: String,
        val clientVersion: String,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val androidSdkVersion: String? = null,
        val originalUrl: String? = null,
        val platform: String? = null,
        val utcOffsetMinutes: Int? = null,
        val timeZone: String? = null,
        val gl: String,
        val hl: String,
        val visitorData: String? = null,
        val userAgent: String? = null,
    )

    @Serializable
    data class ThirdParty(
        val embedUrl: String,
    )

    @Serializable
    data class RequestConfig(
        val internalExperimentFlags: List<String> = emptyList(),
        val useSsl: Boolean = true,
    )

    @Serializable
    data class UserConfig(
        val lockedSafetyMode: Boolean = false,
        val onBehalfOfUser: String? = null,
    )
}

@Serializable
data class VideoInnerTubeClient(
    val clientName: String,
    val clientVersion: String,
    val clientId: String,
    val userAgent: String,
    val osName: String? = null,
    val osVersion: String? = null,
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val androidSdkVersion: String? = null,
    val originalUrl: String? = null,
    val platform: String? = null,
    val sendsTimeZone: Boolean = false,
    val useSignatureTimestamp: Boolean = false,
    val isEmbedded: Boolean = false,
    val useWebPoTokens: Boolean = false,
    val attestation: AttestationPlatform = AttestationPlatform.WEB,
    val sendUserAgentInContext: Boolean = false,
) {
    fun toContext(
        locale: YouTubeLocale,
        visitorData: String?,
        zone: ZoneId = ZoneId.systemDefault(),
        now: Instant = Instant.now(),
    ): InnerTubeContext = InnerTubeContext(
        client = InnerTubeContext.Client(
            clientName = clientName,
            clientVersion = clientVersion,
            osName = osName,
            osVersion = osVersion,
            deviceMake = deviceMake,
            deviceModel = deviceModel,
            androidSdkVersion = androidSdkVersion,
            originalUrl = originalUrl,
            platform = platform,
            utcOffsetMinutes = if (sendsTimeZone) zone.rules.getOffset(now).totalSeconds / 60 else null,
            timeZone = if (sendsTimeZone) zone.id else null,
            gl = locale.gl,
            hl = locale.hl,
            visitorData = visitorData,
            userAgent = userAgent.takeIf { sendUserAgentInContext },
        ),
    )

    companion object {
        const val USER_AGENT_WEB =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

        const val USER_AGENT_MWEB =
            "Mozilla/5.0 (iPad; CPU OS 16_7_10 like Mac OS X) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1,gzip(gfe)"

        const val ORIGIN_YOUTUBE = "https://www.youtube.com"
        const val REFERER_YOUTUBE = "$ORIGIN_YOUTUBE/"
        const val API_URL_YOUTUBE = "$ORIGIN_YOUTUBE/youtubei/v1/"

        val WEB = VideoInnerTubeClient(
            clientName = "WEB",
            clientVersion = "2.20261123.08.00",
            clientId = "1",
            userAgent = USER_AGENT_WEB,
            originalUrl = ORIGIN_YOUTUBE,
            platform = "DESKTOP",
            sendsTimeZone = true,
            useSignatureTimestamp = true,
            useWebPoTokens = true,
            attestation = AttestationPlatform.WEB,
        )

        val MWEB = VideoInnerTubeClient(
            clientName = "MWEB",
            clientVersion = "2.20261123.09.00",
            clientId = "2",
            userAgent = USER_AGENT_MWEB,
            platform = "MOBILE",
            sendsTimeZone = true,
            useSignatureTimestamp = true,
            useWebPoTokens = true,
            sendUserAgentInContext = true,
            attestation = AttestationPlatform.WEB,
        )

        val TV_TIZEN = VideoInnerTubeClient(
            clientName = "TVHTML5",
            clientVersion = "5.20260707",
            clientId = "7",
            userAgent =
                "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 " +
                    "(KHTML, like Gecko) Version/2.4.0 TV Safari/538.1",
            osName = "Tizen",
            osVersion = "2.4.0",
            deviceMake = "Samsung",
            deviceModel = "SmartTV",
            useSignatureTimestamp = true,
            attestation = AttestationPlatform.WEB,
        )

        val TVHTML5_SIMPLY = VideoInnerTubeClient(
            clientName = "TVHTML5_SIMPLY",
            clientVersion = "1.1",
            clientId = "75",
            userAgent =
                "Mozilla/5.0 (PS4; Leanback Shell) Gecko/20100101 Firefox/65.0 " +
                    "LeanbackShell/01.00.01.75 Sony PS4/ (PS4, , no, CH)",
            platform = "GAME_CONSOLE",
            osName = "PlayStation 4",
            deviceMake = "Sony",
            deviceModel = "PS4",
            useSignatureTimestamp = true,
            attestation = AttestationPlatform.WEB,
        )

        val VISIONOS = VideoInnerTubeClient(
            clientName = "VISIONOS",
            clientVersion = "1.02",
            clientId = "101",
            userAgent =
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
                    "(KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            osName = "visionOS",
            osVersion = "26.5.23O471",
            deviceMake = "Apple",
            deviceModel = "RealityDevice17,1",
            attestation = AttestationPlatform.IOSGUARD,
        )

        val VISIONOS_1_06 = VideoInnerTubeClient(
            clientName = "VISIONOS",
            clientVersion = "1.06",
            clientId = "101",
            userAgent = "com.google.visionosyoutube/1.06 (RealityDevice14,1; U; CPU visionOS 27_2 like Mac OS X; en_US) gzip",
            osName = "visionOS",
            osVersion = "27.2",
            deviceMake = "Apple",
            deviceModel = "RealityDevice14,1",
            attestation = AttestationPlatform.IOSGUARD,
        )

        val ANDROID_VR_1_65_10 = VideoInnerTubeClient(
            clientName = "ANDROID_VR",
            clientVersion = "1.65.10",
            clientId = "28",
            userAgent =
                "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
                    "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = "32",
            attestation = AttestationPlatform.DROIDGUARD,
        )

        val ANDROID_VR_1_61_48 = VideoInnerTubeClient(
            clientName = "ANDROID_VR",
            clientVersion = "1.61.48",
            clientId = "28",
            userAgent =
                "com.google.android.apps.youtube.vr.oculus/1.61.48 " +
                    "(Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
            osName = "Android",
            osVersion = "12",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = "32",
            attestation = AttestationPlatform.DROIDGUARD,
        )

        val ANDROID_VR_NO_AUTH = VideoInnerTubeClient(
            clientName = "ANDROID_VR",
            clientVersion = "1.61.48",
            clientId = "28",
            userAgent =
                "com.google.android.apps.youtube.vr.oculus/1.61.48 " +
                    "(Linux; U; Android 12; en_US; Oculus Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
            attestation = AttestationPlatform.DROIDGUARD,
        )

        val MOBILE = VideoInnerTubeClient(
            clientName = "ANDROID",
            clientVersion = "21.03.38",
            clientId = "3",
            userAgent = "com.google.android.youtube/21.03.38 (Linux; U; Android 14) gzip",
            useSignatureTimestamp = true,
            attestation = AttestationPlatform.DROIDGUARD,
        )

        val ANDROID_VR_CLIENTS = listOf(
            ANDROID_VR_1_65_10,
            ANDROID_VR_1_61_48,
            ANDROID_VR_NO_AUTH,
        )
    }
}

internal object AudioXTags {
    private const val TAG_FIELD = 0x0a
    private const val KEY_FIELD = 0x0a
    private const val VALUE_FIELD = 0x12
    private const val MAX_VARINT_SHIFT = 28

    fun decode(raw: String): Map<String, String> = runCatching {
        val normalized = raw.replace('+', '-').replace('/', '_').trimEnd('=')
        parse(Base64.getUrlDecoder().decode(normalized))
    }.getOrDefault(emptyMap())

    private fun parse(bytes: ByteArray): Map<String, String> {
        val tags = mutableMapOf<String, String>()
        var offset = 0
        while (offset < bytes.size) {
            if (bytes[offset].toInt() and 0xFF != TAG_FIELD) break
            val length = readVarint(bytes, offset + 1) ?: break
            val end = length.offset + length.value
            if (end > bytes.size) break
            parsePair(bytes, length.offset, end)?.let { tags[it.first] = it.second }
            offset = end
        }
        return tags
    }

    private fun parsePair(bytes: ByteArray, start: Int, end: Int): Pair<String, String>? {
        var offset = start
        var key: String? = null
        var value: String? = null
        while (offset < end) {
            val field = bytes[offset].toInt() and 0xFF
            if (field != KEY_FIELD && field != VALUE_FIELD) return null
            val length = readVarint(bytes, offset + 1) ?: return null
            val stop = length.offset + length.value
            if (stop > end) return null
            val text = String(bytes, length.offset, length.value, Charsets.UTF_8)
            if (field == KEY_FIELD) key = text else value = text
            offset = stop
        }
        return key?.let { k -> value?.let { k to it } }
    }

    private data class Varint(val value: Int, val offset: Int)

    private fun readVarint(bytes: ByteArray, start: Int): Varint? {
        var result = 0
        var shift = 0
        var offset = start
        while (offset < bytes.size && shift <= MAX_VARINT_SHIFT) {
            val byte = bytes[offset].toInt() and 0xFF
            result = result or ((byte and 0x7F) shl shift)
            offset++
            if (byte and 0x80 == 0) return Varint(result, offset)
            shift += 7
        }
        return null
    }
}

@Serializable
data class FlowPlayerResponse(
    val responseContext: ResponseContext = ResponseContext(),
    val playabilityStatus: PlayabilityStatus = PlayabilityStatus(),
    val playerConfig: PlayerConfig? = null,
    val streamingData: StreamingData? = null,
    val videoDetails: VideoDetails? = null,
    val storyboards: Storyboards? = null,
    val microformat: Microformat? = null,
    val adPlacements: JsonArray? = null,
) {
    @Serializable
    data class Microformat(
        val playerMicroformatRenderer: PlayerMicroformatRenderer? = null,
    ) {
        @Serializable
        data class PlayerMicroformatRenderer(
            val category: String? = null,
        )
    }
    @Serializable
    data class Storyboards(
        val playerStoryboardSpecRenderer: StoryboardSpecRenderer? = null,
    ) {
        @Serializable
        data class StoryboardSpecRenderer(
            val spec: String? = null,
        )
    }
    @Serializable
    data class ResponseContext(
        val visitorData: String? = null,
    )

    @Serializable
    data class TextContainer(
        val simpleText: String? = null,
        val runs: List<Run>? = null,
    ) {
        @Serializable
        data class Run(val text: String? = null)

        val text: String? get() = simpleText ?: runs?.joinToString("") { it.text.orEmpty() }
    }

    @Serializable
    data class PlayabilityStatus(
        val status: String = "",
        val reason: String? = null,
        val messages: List<String>? = null,
        val errorScreen: ErrorScreen? = null,
    ) {
        val subreason: String?
            get() = errorScreen?.playerErrorMessageRenderer?.subreason?.text

        @Serializable
        data class ErrorScreen(
            val playerErrorMessageRenderer: PlayerErrorMessageRenderer? = null,
        ) {
            @Serializable
            data class PlayerErrorMessageRenderer(
                val subreason: TextContainer? = null,
            )
        }
    }

    @Serializable
    data class PlayerConfig(
        val audioConfig: AudioConfig? = null,
        val mediaCommonConfig: MediaCommonConfig? = null,
    ) {
        @Serializable
        data class AudioConfig(
            val loudnessDb: Double? = null,
            val perceptualLoudnessDb: Double? = null,
            val loudnessTargetLkfs: Double? = null,
            val enablePerFormatLoudness: Boolean? = null,
            val trackAbsoluteLoudnessLkfs: Double? = null,
        )

        @Serializable
        data class MediaCommonConfig(
            val mediaUstreamerRequestConfig: MediaUstreamerRequestConfig? = null,
        ) {
            @Serializable
            data class MediaUstreamerRequestConfig(
                val videoPlaybackUstreamerConfig: String? = null,
            )
        }
    }

    @Serializable
    data class StreamingData(
        val formats: List<Format>? = null,
        val adaptiveFormats: List<Format> = emptyList(),
        val expiresInSeconds: Int = 0,
        val serverAbrStreamingUrl: String? = null,
        val hlsManifestUrl: String? = null,
        val dashManifestUrl: String? = null,
    ) {
        @Serializable
        data class Format(
            val itag: Int = 0,
            val url: String? = null,
            val mimeType: String = "",
            val bitrate: Int = 0,
            val width: Int? = null,
            val height: Int? = null,
            val contentLength: Long? = null,
            val quality: String = "",
            val fps: Int? = null,
            val qualityLabel: String? = null,
            val averageBitrate: Int? = null,
            val audioQuality: String? = null,
            val approxDurationMs: String? = null,
            val audioSampleRate: Int? = null,
            val audioChannels: Int? = null,
            val loudnessDb: Double? = null,
            val lastModified: Long? = null,
            val signatureCipher: String? = null,
            val cipher: String? = null,
            val audioTrack: AudioTrack? = null,
            val isDrc: Boolean? = null,
            val xtags: String? = null,
            val trackAbsoluteLoudnessLkfs: Double? = null,
        ) {
            val isText: Boolean
                get() = mimeType.startsWith("text/", ignoreCase = true)

            val isAudio: Boolean
                get() = width == null && !isText

            val isVideoOnlyOrMuxed: Boolean
                get() = mimeType.contains("video", ignoreCase = true)

            val isDynamicRangeCompressed: Boolean
                get() = isDrc == true || audioContentTags["drc"] == "1"

            val isOriginal: Boolean
                get() {
                    audioContentTags["acont"]?.let { return it.equals("original", ignoreCase = true) }
                    val track = audioTrack ?: return true
                    if (track.isAutoDubbed == true) return false
                    track.audioIsDefault?.let { return it }
                    track.displayName?.let { if (it.contains("original", ignoreCase = true)) return true }
                    val id = track.id ?: return true
                    return id.substringAfterLast('.', missingDelimiterValue = "4") == "4"
                }

            private val audioContentTags: Map<String, String>
                get() = xtags?.takeIf { it.isNotBlank() }?.let(AudioXTags::decode).orEmpty()

            @Serializable
            data class AudioTrack(
                val displayName: String? = null,
                val id: String? = null,
                val isAutoDubbed: Boolean? = null,
                val audioIsDefault: Boolean? = null,
            )
        }
    }

    @Serializable
    data class VideoDetails(
        val videoId: String = "",
        val title: String? = null,
        val author: String? = null,
        val channelId: String = "",
        val lengthSeconds: String = "0",
        val isLive: Boolean? = null,
        val isLiveContent: Boolean? = null,
    )
}

@Serializable
private data class PlayerBody(
    val context: InnerTubeContext,
    val videoId: String,
    val playlistId: String? = null,
    val playbackContext: PlaybackContext? = null,
    val serviceIntegrityDimensions: ServiceIntegrityDimensions? = null,
    val contentCheckOk: Boolean = true,
    val racyCheckOk: Boolean = true,
    val cpn: String? = null,
) {
    @Serializable
    data class PlaybackContext(
        val contentPlaybackContext: ContentPlaybackContext? = null,
        val reloadPlaybackContext: ReloadPlaybackContext? = null,
    ) {
        @Serializable
        data class ContentPlaybackContext(
            val signatureTimestamp: Int,
            val referer: String? = null,
            val vis: Int? = null,
            val splay: Boolean? = null,
            val lactMilliseconds: String? = null,
            val html5Preference: String? = null,
        )

        @Serializable
        data class ReloadPlaybackContext(
            val reloadPlaybackParams: ReloadPlaybackParams,
        ) {
            @Serializable
            data class ReloadPlaybackParams(
                val token: String,
            )
        }
    }

    @Serializable
    data class ServiceIntegrityDimensions(
        val poToken: String,
    )
}

@Serializable
private data class VisitorIdBody(
    val context: InnerTubeContext,
)

internal class WebClientVersion(
    private val fetchServiceWorker: suspend () -> String,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val clientName: String? = null,
) {
    private val mutex = Mutex()

    @Volatile
    private var version: String? = null
    private var failedAtMs: Long? = null

    suspend fun get(fallback: String): String = mutex.withLock {
        version?.let { return it }
        val lastFailure = failedAtMs
        if (lastFailure != null && nowMs() - lastFailure < RETRY_AFTER_MS) return fallback
        val fetched = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
            runCatching { parse(fetchServiceWorker(), clientName) }.getOrNull()
        }
        if (fetched != null) {
            version = fetched
            failedAtMs = null
        } else {
            failedAtMs = nowMs()
        }
        fetched ?: fallback
    }

    companion object {
        private const val FETCH_TIMEOUT_MS = 6_000L
        private const val RETRY_AFTER_MS = 10 * 60_000L
        private val Patterns = listOf(
            Regex("""INNERTUBE_CONTEXT_CLIENT_VERSION":"([0-9.]+?)""""),
            Regex("""innertube_context_client_version":"([0-9.]+?)""""),
            Regex("""client\.version=([0-9.]+)"""),
        )
        private val ClientNamePattern = Regex("""INNERTUBE_CLIENT_NAME":"([A-Z_]+)"""")

        fun parse(body: String, clientName: String? = null): String? {
            val servedName = ClientNamePattern.find(body)?.groupValues?.get(1)
            if (clientName != null && servedName != null && servedName != clientName) return null
            return Patterns.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1) }?.takeIf { it.isNotBlank() }
        }
    }
}

object FlowInnerTubeApi {
    private const val TAG = "FlowInnerTubeApi"
    private val VISITOR_DATA_REGEX = Regex("^Cg[ts]")
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    @OptIn(ExperimentalSerializationApi::class)
    internal val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Volatile
    var httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    private var visitorStore: VisitorIdentityStore? = null

    @Volatile
    var visitorData: String? = null
        set(value) {
            if (field == value) return
            field = value
            visitorStore?.save(value)
        }

    fun initialize(context: Context, okHttp: OkHttpClient? = null) {
        if (okHttp != null) {
            httpClient = okHttp
        }
        if (visitorStore == null) {
            val store = VisitorIdentityStore(context.applicationContext)
            visitorStore = store
            val restored = store.restore()
            if (!restored.isNullOrBlank() && visitorData.isNullOrBlank()) {
                visitorData = restored
            }
        }
    }

    internal fun visitorIdentityStore(): VisitorIdentityStore? = visitorStore

    private val webVersions = listOf(
        VideoInnerTubeClient.WEB to "https://www.youtube.com",
        VideoInnerTubeClient.MWEB to "https://m.youtube.com",
    ).associate { (client, origin) ->
        client.clientName to WebClientVersion(
            fetchServiceWorker = { getServiceWorker(origin, client.userAgent) },
            clientName = client.clientName,
        )
    }

    suspend fun liveWebClient(client: VideoInnerTubeClient): VideoInnerTubeClient {
        val versionResolver = webVersions[client.clientName] ?: return client
        return client.copy(clientVersion = versionResolver.get(fallback = client.clientVersion))
    }

    private suspend fun getServiceWorker(origin: String, userAgent: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$origin/sw.js")
            .header("Origin", origin)
            .header("Referer", origin)
            .header("User-Agent", userAgent)
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("sw.js HTTP ${res.code}")
            res.body.string()
        }
    }

    suspend fun visitorData(): Result<String> = runCatching {
        fetchVisitorIdFromApi()
            ?: fetchVisitorDataFromSwJsData()
            ?: error("Unable to obtain visitorData")
    }

    private suspend fun fetchVisitorIdFromApi(): String? = withContext(Dispatchers.IO) {
        val client = VideoInnerTubeClient.WEB
        val bodyJson = json.encodeToString(
            VisitorIdBody.serializer(),
            VisitorIdBody(context = client.toContext(YouTubeLocale.EXTRACTION, null)),
        )
        val req = Request.Builder()
            .url("${VideoInnerTubeClient.API_URL_YOUTUBE}visitor_id?prettyPrint=false")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", client.userAgent)
            .header("X-YouTube-Client-Name", client.clientId)
            .header("X-YouTube-Client-Version", client.clientVersion)
            .header("Origin", VideoInnerTubeClient.ORIGIN_YOUTUBE)
            .header("Referer", VideoInnerTubeClient.REFERER_YOUTUBE)
            .header("Accept", "application/json")
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val raw = res.body.string()
                val vd = JSONObject(raw).optJSONObject("responseContext")?.optString("visitorData")
                vd?.takeIf { VISITOR_DATA_REGEX.containsMatchIn(it) }
            }
        }.getOrNull()
    }

    private suspend fun fetchVisitorDataFromSwJsData(): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${VideoInnerTubeClient.ORIGIN_YOUTUBE}/sw.js_data")
            .header("User-Agent", VideoInnerTubeClient.USER_AGENT_WEB)
            .header("Origin", VideoInnerTubeClient.ORIGIN_YOUTUBE)
            .header("Referer", VideoInnerTubeClient.REFERER_YOUTUBE)
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val text = res.body.string().removePrefix(")]}'")
                Regex(""""(Cg[ts][A-Za-z0-9_%-]{10,})"""").find(text)?.groupValues?.getOrNull(1)
            }
        }.getOrNull()
    }

    suspend fun player(
        videoId: String,
        client: VideoInnerTubeClient,
        signatureTimestamp: Int? = null,
        poToken: String? = null,
        localeOverride: YouTubeLocale = YouTubeLocale.EXTRACTION,
        apiUrl: String = VideoInnerTubeClient.API_URL_YOUTUBE,
    ): Result<FlowPlayerResponse> = runCatching {
        withContext(Dispatchers.IO) {
            val baseContext = client.toContext(localeOverride, visitorData)
            val context = if (client.isEmbedded) {
                baseContext.copy(thirdParty = InnerTubeContext.ThirdParty("https://www.youtube.com/watch?v=$videoId"))
            } else {
                baseContext
            }
            val body = PlayerBody(
                context = context,
                videoId = videoId,
                playlistId = null,
                playbackContext = if (client.useSignatureTimestamp && signatureTimestamp != null) {
                    PlayerBody.PlaybackContext(
                        contentPlaybackContext = PlayerBody.PlaybackContext.ContentPlaybackContext(
                            signatureTimestamp = signatureTimestamp,
                        ),
                    )
                } else {
                    null
                },
                serviceIntegrityDimensions = poToken?.let { PlayerBody.ServiceIntegrityDimensions(it) },
            )
            executePlayerPost(
                url = "${apiUrl}player?prettyPrint=false",
                client = client,
                bodyJson = json.encodeToString(PlayerBody.serializer(), body),
                visitor = visitorData,
            )
        }
    }

    suspend fun playerWeb(
        videoId: String,
        signatureTimestamp: Int?,
        poToken: String?,
        visitorData: String?,
        locale: YouTubeLocale = YouTubeLocale.EXTRACTION,
        cpn: String? = null,
        reloadToken: String? = null,
        client: VideoInnerTubeClient = VideoInnerTubeClient.WEB,
    ): Result<FlowPlayerResponse> = runCatching {
        withContext(Dispatchers.IO) {
            val body = PlayerBody(
                context = client.toContext(locale, visitorData),
                videoId = videoId,
                playlistId = null,
                playbackContext = if (signatureTimestamp != null || reloadToken != null) {
                    PlayerBody.PlaybackContext(
                        contentPlaybackContext = signatureTimestamp?.let {
                            PlayerBody.PlaybackContext.ContentPlaybackContext(
                                signatureTimestamp = it,
                                referer = "https://www.youtube.com/watch?v=$videoId",
                                vis = 0,
                                splay = false,
                                lactMilliseconds = "-1",
                                html5Preference = "HTML5_PREF_WANTS",
                            )
                        },
                        reloadPlaybackContext = reloadToken?.let {
                            PlayerBody.PlaybackContext.ReloadPlaybackContext(
                                PlayerBody.PlaybackContext.ReloadPlaybackContext.ReloadPlaybackParams(it),
                            )
                        },
                    )
                } else {
                    null
                },
                serviceIntegrityDimensions = poToken?.let { PlayerBody.ServiceIntegrityDimensions(it) },
                contentCheckOk = true,
                racyCheckOk = true,
                cpn = cpn,
            )
            executePlayerPost(
                url = "${VideoInnerTubeClient.API_URL_YOUTUBE}player?prettyPrint=false",
                client = client,
                bodyJson = json.encodeToString(PlayerBody.serializer(), body),
                visitor = visitorData,
            )
        }
    }

    private fun executePlayerPost(
        url: String,
        client: VideoInnerTubeClient,
        bodyJson: String,
        visitor: String?,
    ): FlowPlayerResponse {
        val reqBuilder = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", client.userAgent)
            .header("X-Goog-Api-Format-Version", "1")
            .header("X-YouTube-Client-Name", client.clientId)
            .header("X-YouTube-Client-Version", client.clientVersion)
            .header("X-Origin", VideoInnerTubeClient.ORIGIN_YOUTUBE)
            .header("Origin", VideoInnerTubeClient.ORIGIN_YOUTUBE)
            .header("Referer", VideoInnerTubeClient.REFERER_YOUTUBE)
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
        if (!visitor.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitor)
        }
        httpClient.newCall(reqBuilder.build()).execute().use { res ->
            val raw = res.body.string()
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code} from ${client.clientName}: ${raw.take(200)}")
            }
            return json.decodeFromString(FlowPlayerResponse.serializer(), raw)
        }
    }
}
