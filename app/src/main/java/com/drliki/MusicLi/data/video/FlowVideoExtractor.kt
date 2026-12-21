package com.drliki.MusicLi.data.video

import android.net.Uri
import android.util.Log
import com.drliki.MusicLi.data.video.cipher.CipherDeobfuscator
import com.drliki.MusicLi.data.video.cipher.NParameter
import com.drliki.MusicLi.data.video.cipher.PipePipeNsigDecoder
import com.drliki.MusicLi.data.video.cipher.SignatureCipher
import com.drliki.MusicLi.data.video.innertube.AttestationPlatform
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import com.drliki.MusicLi.data.video.innertube.FlowPlayerResponse
import com.drliki.MusicLi.data.video.innertube.VideoInnerTubeClient
import com.drliki.MusicLi.data.video.innertube.YouTubeLocale
import com.drliki.MusicLi.data.video.potoken.PagePoToken
import com.drliki.MusicLi.data.video.potoken.PlayerWallReroll
import com.drliki.MusicLi.data.video.potoken.PoTokenResult
import com.drliki.MusicLi.data.video.potoken.WebPoTokenSession
import com.drliki.MusicLi.data.video.sabr.SabrRoutingPolicy
import com.drliki.MusicLi.data.video.sabr.core.SabrCpn
import com.drliki.MusicLi.data.video.sabr.integration.SabrStreamInfo
import com.drliki.MusicLi.data.video.sabr.integration.SabrUrlResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal object FlowVideoExtractor {
    private const val TAG = "FlowVideoExtractor"
    private const val PER_CLIENT_TIMEOUT_MS = 6_000L
    private const val WEB_PLAYER_TIMEOUT_MS = 10_000L
    private const val SIGNATURE_TIMESTAMP_WAIT_MS = 4_000L
    private const val STREAM_POT_ATTACH_GRACE_MS = 2_500L

    private val FAST_CLIENTS = listOf(VideoInnerTubeClient.VISIONOS)
    private val LAST_RESORT_CLIENTS = listOf(
        VideoInnerTubeClient.VISIONOS_1_06,
        VideoInnerTubeClient.MOBILE,
        VideoInnerTubeClient.TVHTML5_SIMPLY,
    )
    private val SABR_CLIENTS = listOf(VideoInnerTubeClient.MWEB, VideoInnerTubeClient.WEB)

    @Volatile
    private var lastSeenIdentityGeneration = WebPoTokenSession.identityGeneration

    private data class ExtractionKey(
        val videoId: String,
        val forceSabr: Boolean,
    )

    private val coalescer = InFlightRequestCoalescer<ExtractionKey, ExtractionOutcome?>(
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    data class ExtractionOutcome(
        val bundle: SyncedVideoStreamBundle?,
        val rateLimitedOrWalled: Boolean = false,
        val failureSummary: String = "",
    )

    suspend fun extractBundle(
        videoId: String,
        now: Long = System.currentTimeMillis(),
        forceSabr: Boolean = false,
    ): ExtractionOutcome? = coalescer.run(ExtractionKey(videoId, forceSabr)) {
        withContext(Dispatchers.IO) {
            dropGatesOnIdentityChange()
            val failureReasons = mutableListOf<String>()

            if (forceSabr) {
                trySabrClients(videoId, failureReasons, now)?.let {
                    return@withContext ExtractionOutcome(bundle = it)
                }
            }

            val walledGeneration = WebPoTokenSession.identityGeneration
            walkLadder(videoId, failureReasons, now)?.let {
                return@withContext ExtractionOutcome(bundle = it)
            }

            val walled = isBotWall(failureReasons)
            val reroll = if (walled) WebPoTokenSession.rerollAfterPlayerWall(walledGeneration) else null
            if (walled) PagePoToken.discardAll()
            if (reroll == PlayerWallReroll.REROLLED) {
                dropGatesOnIdentityChange()
                val retryReasons = mutableListOf<String>()
                walkLadder(videoId, retryReasons, now)?.let {
                    return@withContext ExtractionOutcome(bundle = it)
                }
                failureReasons.addAll(retryReasons)
            }

            ExtractionOutcome(
                bundle = null,
                rateLimitedOrWalled = isBotWall(failureReasons) || isRateLimited(failureReasons),
                failureSummary = failureReasons.joinToString(" | "),
            )
        }
    }

    suspend fun resolveSabrReload(
        videoId: String,
        targetHeight: Int = 0,
        preferredCodec: String? = null,
        reloadToken: String? = null,
        cpn: String = SabrCpn.generate(),
        client: VideoInnerTubeClient = VideoInnerTubeClient.WEB,
    ): SabrStreamInfo? = withContext(Dispatchers.IO) {
        val reasons = mutableListOf<String>()
        resolveWebSabrRaw(
            videoId = videoId,
            failureReasons = reasons,
            targetHeight = targetHeight,
            preferredCodec = preferredCodec,
            cpn = cpn,
            reloadToken = reloadToken,
            client = client,
        )?.second
    }

    private suspend fun walkLadder(
        videoId: String,
        failureReasons: MutableList<String>,
        now: Long,
    ): SyncedVideoStreamBundle? {
        // 1. Fast token-free VISIONOS client (ungated)
        val fastClients = FAST_CLIENTS.ungated()
        if (fastClients.isEmpty()) {
            // Walled on fast clients: go straight to TV_TIZEN first
            TizenStreamResolver.resolve(videoId, failureReasons)?.let { (res, fmts) ->
                toBundleFromFormats(videoId, res, fmts, VideoInnerTubeClient.TV_TIZEN, now)?.let { return it }
            }
        } else {
            tryDirectClients(videoId, fastClients, failureReasons, now = now, retryTimeoutOnce = true)?.let { direct ->
                return maybeUpgradeToSabr(videoId, direct, failureReasons, now)
            }
        }

        // 2. Durable path: WEB / MWEB + PagePoToken / WebPoTokenSession + SABR
        trySabrClients(videoId, failureReasons, now)?.let { return it }

        // 3. TV_TIZEN (plays music-label, kids, and walled tracks when app clients fail)
        if (fastClients.isNotEmpty()) {
            TizenStreamResolver.resolve(videoId, failureReasons)?.let { (res, fmts) ->
                toBundleFromFormats(videoId, res, fmts, VideoInnerTubeClient.TV_TIZEN, now)?.let { return it }
            }
        }

        // 4. ANDROID_VR clients (ungated)
        tryDirectClients(
            videoId,
            VideoInnerTubeClient.ANDROID_VR_CLIENTS.ungated(),
            failureReasons,
            now = now,
        )?.let { direct ->
            return maybeUpgradeToSabr(videoId, direct, failureReasons, now)
        }

        // 5. Last resort clients (including muxed formats fallback & untransformed n if needed)
        tryDirectClients(
            videoId,
            LAST_RESORT_CLIENTS.ungated(),
            failureReasons,
            now = now,
            allowUntransformedN = true,
        )?.let { return it }

        // 6. Retry demoted clients if every non-demoted path failed
        val demoted = (FAST_CLIENTS + VideoInnerTubeClient.ANDROID_VR_CLIENTS + LAST_RESORT_CLIENTS)
            .filter { ClientGateTracker.isGated(it.clientName) }
        if (demoted.isNotEmpty()) {
            tryDirectClients(videoId, demoted, failureReasons, now = now, allowUntransformedN = true)?.let { return it }
        }

        return null
    }

    private suspend fun tryDirectClients(
        videoId: String,
        clients: List<VideoInnerTubeClient>,
        failureReasons: MutableList<String>,
        now: Long,
        allowUntransformedN: Boolean = false,
        retryTimeoutOnce: Boolean = false,
    ): SyncedVideoStreamBundle? = coroutineScope {
        if (clients.isEmpty()) return@coroutineScope null
        val sts = if (clients.any { it.useSignatureTimestamp }) {
            withTimeoutOrNull(SIGNATURE_TIMESTAMP_WAIT_MS) { CipherDeobfuscator.ensureSignatureTimestamp() }
        } else {
            null
        }
        val mintable = clients.any { it.attestation == AttestationPlatform.WEB }
        val mint = if (mintable) async { WebPoTokenSession.mintBounded(videoId) } else null

        for (client in clients) {
            try {
                val webAttested = client.attestation == AttestationPlatform.WEB
                val clientPoToken = if (webAttested) mint?.await()?.playerRequestPoToken else null

                suspend fun askPlayer() = withTimeoutOrNull(PER_CLIENT_TIMEOUT_MS) {
                    FlowInnerTubeApi.player(
                        videoId = videoId,
                        client = client,
                        signatureTimestamp = if (client.useSignatureTimestamp) sts else null,
                        poToken = clientPoToken,
                        localeOverride = YouTubeLocale.EXTRACTION,
                        apiUrl = VideoInnerTubeClient.API_URL_YOUTUBE,
                    )
                }

                var attempt = askPlayer()
                if (retryTimeoutOnce && attempt == null) {
                    currentCoroutineContext().ensureActive()
                    attempt = askPlayer()
                }

                val response = attempt?.getOrNull()
                if (response == null) {
                    failureReasons.add("${client.clientName}: timeout or null response")
                    continue
                }
                if (!response.playabilityStatus.status.equals("OK", ignoreCase = true)) {
                    val ps = response.playabilityStatus
                    failureReasons.add("${client.clientName}: status=${ps.status}, reason=${ps.reason.orEmpty()}")
                    continue
                }

                val streamingData = response.streamingData
                val rawAdaptive = streamingData?.adaptiveFormats.orEmpty()
                val rawMuxed = streamingData?.formats.orEmpty()
                val candidates = rawAdaptive.ifEmpty { rawMuxed }
                if (candidates.isEmpty()) {
                    failureReasons.add("${client.clientName}: no adaptive/muxed formats")
                    continue
                }

                val deciphered = decipherDirectFormats(candidates, allowUntransformedN)
                val isMuxedFallback = rawAdaptive.isEmpty() || deciphered.none { !it.isAudio && !it.isText && it.height != null }
                val finalFormats = if (isMuxedFallback && rawMuxed.isNotEmpty() && candidates !== rawMuxed) {
                    decipherDirectFormats(rawMuxed, allowUntransformedN)
                } else {
                    deciphered
                }

                val urlPot = if (webAttested) {
                    withTimeoutOrNull(STREAM_POT_ATTACH_GRACE_MS) { mint?.await() }?.streamingDataPoToken
                } else {
                    null
                }
                val potFormats = if (urlPot != null) {
                    finalFormats.map { f ->
                        f.url?.let { u -> f.copy(url = appendQueryParam(u, "pot", urlPot)) } ?: f
                    }
                } else {
                    finalFormats
                }

                val bundle = toBundleFromFormats(videoId, response, potFormats, client, now, isMuxedFallback)
                if (bundle != null) {
                    mint?.cancel()
                    return@coroutineScope bundle
                }
                failureReasons.add("${client.clientName}: no playable video streams")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failureReasons.add("${client.clientName}: exception=${e.javaClass.simpleName}: ${e.message}")
            }
        }
        mint?.cancel()
        null
    }

    private suspend fun decipherDirectFormats(
        formats: List<FlowPlayerResponse.StreamingData.Format>,
        allowUntransformedN: Boolean,
    ): List<FlowPlayerResponse.StreamingData.Format> {
        val result = mutableListOf<FlowPlayerResponse.StreamingData.Format>()
        for (format in formats) {
            var resolvedUrl = format.url
            if (resolvedUrl.isNullOrBlank()) {
                val cipher = SignatureCipher.parse(format.signatureCipher ?: format.cipher) ?: continue
                val solvedSig = CipherDeobfuscator.deobfuscateSignature(cipher.signature) ?: continue
                resolvedUrl = cipher.signedUrl(solvedSig)
            }
            val rawN = NParameter.extract(resolvedUrl)
            if (rawN != null) {
                val transformed = NParameter.localTransformOrNull(resolvedUrl, rawN)
                    ?: PipePipeNsigDecoder.decodeNParams(listOf(rawN))[rawN]?.let {
                        PipePipeNsigDecoder.replaceNParam(resolvedUrl, it)
                    }
                resolvedUrl = if (transformed != null) {
                    transformed
                } else if (allowUntransformedN) {
                    resolvedUrl
                } else {
                    continue
                }
            }
            result += format.copy(url = resolvedUrl)
        }
        return result
    }

    private fun toBundleFromFormats(
        videoId: String,
        response: FlowPlayerResponse,
        formats: List<FlowPlayerResponse.StreamingData.Format>,
        client: VideoInnerTubeClient,
        now: Long,
        isMuxedFallback: Boolean = false,
    ): SyncedVideoStreamBundle? {
        val durationSec = response.videoDetails?.lengthSeconds?.toLongOrNull() ?: 0L
        var pairedAudioUrl: String? = null
        var bestAudioBitrate = 0
        val extracted = mutableListOf<YouTubeVideoStream>()

        for (f in formats) {
            val url = f.url?.takeIf { it.isNotBlank() } ?: continue
            val mime = f.mimeType
            if (f.isAudio) {
                if (f.bitrate > bestAudioBitrate || (mime.contains("opus", ignoreCase = true) && pairedAudioUrl == null)) {
                    bestAudioBitrate = f.bitrate
                    pairedAudioUrl = url
                }
                continue
            }
            if (f.isText || !mime.contains("video", ignoreCase = true)) continue
            val height = f.height?.takeIf { it > 0 } ?: parseResolutionHeight(f.qualityLabel, 0)
            if (height <= 0) continue
            val fps = f.fps?.takeIf { it > 0 } ?: parseFpsFromQualityLabel(f.qualityLabel)
            val codec = extractCodecFromMimeType(mime)
            extracted += YouTubeVideoStream(
                videoId = videoId,
                url = url,
                itag = f.itag.takeIf { it > 0 },
                mimeType = mime.substringBefore(";"),
                codec = codec,
                resolution = f.qualityLabel?.takeIf { it.isNotBlank() } ?: "${height}p",
                width = f.width?.takeIf { it > 0 },
                height = height,
                fps = fps,
                bitrate = f.bitrate.takeIf { it > 0 } ?: f.averageBitrate,
                durationMs = f.approxDurationMs?.toLongOrNull() ?: durationSec.takeIf { it > 0 }?.times(1_000L),
                expiresAtEpochMs = parseStreamExpiresAtMs(url, now),
                isMuxed = isMuxedFallback || (f.audioSampleRate != null || f.audioChannels != null),
                requestHeaders = mapOf(
                    "User-Agent" to client.userAgent,
                    "Origin" to YOUTUBE_ORIGIN,
                    "Referer" to "$YOUTUBE_ORIGIN/",
                ),
            )
        }
        if (extracted.isEmpty()) return null

        val decodable = extracted.filter {
            VideoDecoderSupport.canDecode(it.codec, it.width ?: 0, it.height ?: 0, it.fps ?: 30)
        }.ifEmpty { extracted }

        val streamsByHeight = decodable
            .groupBy { it.height!! }
            .mapValues { (height, group) -> selectBestVideoStreamForHeight(group, height) }

        val available = streamsByHeight.keys.sortedDescending().map { streamsByHeight[it]!! }
        if (available.isEmpty()) return null

        val defaultStream = selectDefaultAutoVideoStream(available)
        return SyncedVideoStreamBundle(
            videoId = videoId,
            defaultStream = defaultStream,
            availableStreams = available,
            pairedAudioStreamUrl = pairedAudioUrl,
            pairedAudioHeaders = mapOf(
                "User-Agent" to client.userAgent,
                "Origin" to YOUTUBE_ORIGIN,
                "Referer" to "$YOUTUBE_ORIGIN/",
            ),
            clientName = client.clientName,
        )
    }

    private suspend fun maybeUpgradeToSabr(
        videoId: String,
        direct: SyncedVideoStreamBundle,
        failureReasons: MutableList<String>,
        now: Long,
    ): SyncedVideoStreamBundle {
        val directMaxHeight = direct.availableStreams.maxOfOrNull { it.height ?: 0 } ?: 0
        if (!SabrRoutingPolicy.shouldAttemptSabrUpgrade(directMaxHeight)) return direct
        val sabrBundle = withTimeoutOrNull(SabrRoutingPolicy.UPGRADE_BUDGET_MS) {
            trySabrClients(videoId, failureReasons, now)
        } ?: return direct
        val sabrMaxHeight = sabrBundle.availableStreams.maxOfOrNull { it.height ?: 0 } ?: 0
        return if (SabrRoutingPolicy.upgradeReplacesDirect(directMaxHeight, sabrMaxHeight)) {
            Log.i(TAG, "Upgraded $videoId from ${directMaxHeight}p direct to ${sabrMaxHeight}p SABR")
            sabrBundle
        } else {
            direct
        }
    }

    private suspend fun trySabrClients(
        videoId: String,
        failureReasons: MutableList<String>,
        now: Long,
    ): SyncedVideoStreamBundle? {
        val clients = SABR_CLIENTS.ungated()
        for (client in clients) {
            val (response, baseSabrInfo, liveClient) = resolveWebSabrRaw(
                videoId = videoId,
                failureReasons = failureReasons,
                client = client,
            ) ?: continue

            val adaptive = response.streamingData?.adaptiveFormats.orEmpty()
            val videoFormats = adaptive.filter { !it.isAudio && !it.isText && (it.height ?: 0) > 0 }
            if (videoFormats.isEmpty()) continue

            val durationSec = response.videoDetails?.lengthSeconds?.toLongOrNull() ?: 0L
            val extracted = mutableListOf<YouTubeVideoStream>()
            for (f in videoFormats) {
                val height = f.height?.takeIf { it > 0 } ?: parseResolutionHeight(f.qualityLabel, 0)
                if (height <= 0) continue
                val fps = f.fps?.takeIf { it > 0 } ?: parseFpsFromQualityLabel(f.qualityLabel)
                val codec = extractCodecFromMimeType(f.mimeType)
                val resolvedForHeight = SabrUrlResolver.resolveForQuality(
                    playerResponse = response,
                    targetHeight = height,
                    preferredCodec = VideoCodecUtils.codecKeyFromMimeType(f.mimeType),
                    injectedPoToken = baseSabrInfo.poToken,
                    injectedVisitorData = baseSabrInfo.visitorId,
                )?.copy(
                    streamingUrl = baseSabrInfo.streamingUrl,
                    cpn = baseSabrInfo.cpn,
                    clientNameId = baseSabrInfo.clientNameId,
                    clientVersion = liveClient.clientVersion,
                    clientUserAgent = liveClient.userAgent,
                    videoFormats = videoFormats,
                ) ?: continue

                extracted += YouTubeVideoStream(
                    videoId = videoId,
                    url = baseSabrInfo.streamingUrl,
                    itag = resolvedForHeight.videoItag.takeIf { it > 0 } ?: f.itag,
                    mimeType = f.mimeType.substringBefore(";"),
                    codec = codec,
                    resolution = f.qualityLabel?.takeIf { it.isNotBlank() } ?: "${height}p",
                    width = f.width?.takeIf { it > 0 },
                    height = height,
                    fps = fps,
                    bitrate = f.bitrate.takeIf { it > 0 } ?: f.averageBitrate,
                    durationMs = f.approxDurationMs?.toLongOrNull() ?: durationSec.takeIf { it > 0 }?.times(1_000L),
                    expiresAtEpochMs = now + 5 * 60 * 60 * 1000L,
                    sabrInfo = resolvedForHeight,
                    requestHeaders = mapOf(
                        "User-Agent" to liveClient.userAgent,
                        "Origin" to YOUTUBE_ORIGIN,
                        "Referer" to "$YOUTUBE_ORIGIN/",
                    ),
                )
            }
            if (extracted.isEmpty()) continue

            val decodable = extracted.filter {
                VideoDecoderSupport.canDecode(it.codec, it.width ?: 0, it.height ?: 0, it.fps ?: 30)
            }.ifEmpty { extracted }

            val streamsByHeight = decodable
                .groupBy { it.height!! }
                .mapValues { (height, group) -> selectBestVideoStreamForHeight(group, height) }
            val available = streamsByHeight.keys.sortedDescending().map { streamsByHeight[it]!! }
            if (available.isEmpty()) continue

            val defaultStream = selectDefaultAutoVideoStream(available)
            return SyncedVideoStreamBundle(
                videoId = videoId,
                defaultStream = defaultStream,
                availableStreams = available,
                clientName = "${liveClient.clientName}_SABR",
                sabrInfo = defaultStream.sabrInfo ?: baseSabrInfo,
                sabrClient = liveClient,
            )
        }
        return null
    }

    private suspend fun resolveWebSabrRaw(
        videoId: String,
        failureReasons: MutableList<String>,
        targetHeight: Int = 0,
        preferredCodec: String? = null,
        cpn: String = SabrCpn.generate(),
        reloadToken: String? = null,
        client: VideoInnerTubeClient = VideoInnerTubeClient.WEB,
    ): Triple<FlowPlayerResponse, SabrStreamInfo, VideoInnerTubeClient>? {
        val label = client.clientName
        return try {
            val pageToken = PagePoToken.forClient(label)?.mint(videoId)
            val visitorData = pageToken?.visitorData ?: WebPoTokenSession.sessionVisitorData()
            if (visitorData.isNullOrBlank()) {
                failureReasons.add("$label: no visitorData")
                return null
            }
            val (poToken, liveClient) = if (pageToken != null) {
                PoTokenResult(pageToken.token, pageToken.token) to client.copy(clientVersion = pageToken.clientVersion)
            } else {
                coroutineScope {
                    val live = async { FlowInnerTubeApi.liveWebClient(client) }
                    WebPoTokenSession.mintForVisitorData(videoId, visitorData) to live.await()
                }
            }
            if (poToken == null) {
                failureReasons.add("$label: PoToken unavailable")
                return null
            }
            val sts = withTimeoutOrNull(SIGNATURE_TIMESTAMP_WAIT_MS) { CipherDeobfuscator.ensureSignatureTimestamp() }
            val response = withTimeoutOrNull(WEB_PLAYER_TIMEOUT_MS) {
                FlowInnerTubeApi.playerWeb(
                    videoId = videoId,
                    signatureTimestamp = sts,
                    poToken = poToken.playerRequestPoToken,
                    visitorData = visitorData,
                    locale = YouTubeLocale.EXTRACTION,
                    cpn = cpn,
                    reloadToken = reloadToken,
                    client = liveClient,
                ).getOrNull()
            } ?: run {
                failureReasons.add("$label: timeout or null response")
                return null
            }
            if (!response.playabilityStatus.status.equals("OK", ignoreCase = true)) {
                val ps = response.playabilityStatus
                failureReasons.add("$label: status=${ps.status}, reason=${ps.reason.orEmpty()}")
                return null
            }
            val resolved = if (targetHeight > 0) {
                SabrUrlResolver.resolveForQuality(
                    response,
                    targetHeight = targetHeight,
                    preferredCodec = preferredCodec,
                    injectedPoToken = poToken.playerRequestPoToken,
                    injectedVisitorData = visitorData,
                )
            } else {
                SabrUrlResolver.resolve(
                    response,
                    preferredCodec = preferredCodec,
                    injectedPoToken = poToken.playerRequestPoToken,
                    injectedVisitorData = visitorData,
                )
            } ?: run {
                failureReasons.add("$label: SABR resolve failed")
                return null
            }

            val rawN = NParameter.extract(resolved.streamingUrl)
            val sabrUrl = if (rawN != null) {
                NParameter.localTransformOrNull(resolved.streamingUrl, rawN)
                    ?: PipePipeNsigDecoder.decodeNParams(listOf(rawN))[rawN]?.let {
                        PipePipeNsigDecoder.replaceNParam(resolved.streamingUrl, it)
                    }
                    ?: run {
                        failureReasons.add("$label: SABR n-param unsolved")
                        return null
                    }
            } else {
                resolved.streamingUrl
            }

            val videoFormats = response.streamingData?.adaptiveFormats.orEmpty()
                .filter { !it.isAudio && !it.isText }
            val finalInfo = resolved.copy(
                streamingUrl = sabrUrl,
                cpn = cpn,
                clientNameId = liveClient.clientId.toIntOrNull() ?: 1,
                clientVersion = liveClient.clientVersion,
                clientUserAgent = liveClient.userAgent,
                videoFormats = videoFormats,
            )
            Triple(response, finalInfo, liveClient)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failureReasons.add("$label: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    private fun List<VideoInnerTubeClient>.ungated(): List<VideoInnerTubeClient> =
        filterNot { ClientGateTracker.isGated(it.clientName) }

    private fun dropGatesOnIdentityChange() {
        val gen = WebPoTokenSession.identityGeneration
        if (gen == lastSeenIdentityGeneration) return
        lastSeenIdentityGeneration = gen
        if (ClientGateTracker.gatedClients().isNotEmpty()) {
            ClientGateTracker.clear()
        }
    }

    private fun appendQueryParam(url: String, key: String, value: String): String {
        val separator = if ('?' in url) '&' else '?'
        return "$url$separator$key=${Uri.encode(value)}"
    }

    private fun isBotWall(reasons: List<String>): Boolean =
        reasons.any {
            it.contains("not a bot", ignoreCase = true) ||
                it.contains("confirm you're", ignoreCase = true) ||
                it.contains("sign in", ignoreCase = true) ||
                it.contains("LOGIN_REQUIRED", ignoreCase = true)
        }

    private fun isRateLimited(reasons: List<String>): Boolean =
        reasons.any { it.contains("429") || it.contains("rate", ignoreCase = true) || it.contains("try again later", ignoreCase = true) }
}
