package com.drliki.MusicLi.data.video

import android.os.SystemClock
import android.util.Log
import com.drliki.MusicLi.data.video.cipher.CipherDeobfuscator
import com.drliki.MusicLi.data.video.cipher.NParameter
import com.drliki.MusicLi.data.video.cipher.PipePipeNsigDecoder
import com.drliki.MusicLi.data.video.cipher.SignatureCipher
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import com.drliki.MusicLi.data.video.innertube.FlowPlayerResponse
import com.drliki.MusicLi.data.video.innertube.VideoInnerTubeClient
import com.drliki.MusicLi.data.video.innertube.YouTubeLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object TizenStreamResolver {
    private const val TAG = "TizenStreamResolver"
    private const val PLAYER_TIMEOUT_MS = 8_000L
    private const val LOCAL_PLAYER_WAIT_MS = 4_000L
    private const val PREROLL_MAX_WAIT_MS = 8_000L

    private enum class TimestampSource { REMOTE, LOCAL }
    private enum class Solver { LOCAL, REMOTE }

    suspend fun resolve(
        videoId: String,
        failureReasons: MutableList<String>? = null,
        liveDetected: BooleanArray? = null,
    ): Pair<FlowPlayerResponse, List<FlowPlayerResponse.StreamingData.Format>>? = withContext(Dispatchers.IO) {
        val (timestamp, source) = chooseTimestamp() ?: run {
            failureReasons?.add("TV_TIZEN: no signature timestamp")
            return@withContext null
        }

        val response = withTimeoutOrNull(PLAYER_TIMEOUT_MS) {
            FlowInnerTubeApi.player(
                videoId = videoId,
                client = VideoInnerTubeClient.TV_TIZEN,
                signatureTimestamp = timestamp,
                localeOverride = YouTubeLocale.EXTRACTION,
                apiUrl = VideoInnerTubeClient.API_URL_YOUTUBE,
            ).getOrNull()
        } ?: run {
            failureReasons?.add("TV_TIZEN: timeout or null response")
            return@withContext null
        }

        val answeredAtMs = SystemClock.elapsedRealtime()
        val status = response.playabilityStatus.status
        if (response.videoDetails?.isLive == true && !status.equals("OK", ignoreCase = true)) {
            liveDetected?.set(0, true)
            failureReasons?.add("TV_TIZEN: live broadcast, $status")
            return@withContext null
        }
        if (!status.equals("OK", ignoreCase = true)) {
            failureReasons?.add("TV_TIZEN: status=$status, reason=${response.playabilityStatus.reason}")
            return@withContext null
        }

        val rawFormats = response.streamingData?.adaptiveFormats.orEmpty()
            .ifEmpty { response.streamingData?.formats.orEmpty() }
        if (rawFormats.isEmpty()) {
            failureReasons?.add("TV_TIZEN: no formats")
            return@withContext null
        }

        val localHash = withTimeoutOrNull(LOCAL_PLAYER_WAIT_MS) { CipherDeobfuscator.playerHash() }
        val remotePid = PipePipeNsigDecoder.currentPlayerId()
        val (order, remotePlayerId) = when {
            source == TimestampSource.LOCAL && localHash != null -> listOf(Solver.LOCAL, Solver.REMOTE) to localHash
            source == TimestampSource.LOCAL -> listOf(Solver.LOCAL) to null
            remotePid != null && remotePid == localHash -> listOf(Solver.LOCAL, Solver.REMOTE) to null
            else -> listOf(Solver.REMOTE) to null
        }

        val playable = solveFormats(rawFormats, order, remotePlayerId)
        val videos = playable.filter { !it.isAudio && !it.isText && it.height != null }
        if (videos.isEmpty()) {
            failureReasons?.add("TV_TIZEN: ${playable.size}/${rawFormats.size} formats solved, 0 video")
            return@withContext null
        }

        val prerollMs = prerollWaitMs(response.adPlacements)
        val waitMs = prerollMs - (SystemClock.elapsedRealtime() - answeredAtMs)
        if (waitMs > 0) delay(waitMs)

        Log.i(TAG, "TV_TIZEN resolved ${videos.size} video formats for $videoId")
        response to playable
    }

    private suspend fun chooseTimestamp(): Pair<Int, TimestampSource>? {
        PipePipeNsigDecoder.signatureTimestamp()?.let { return it to TimestampSource.REMOTE }
        val local = withTimeoutOrNull(LOCAL_PLAYER_WAIT_MS) { CipherDeobfuscator.ensureSignatureTimestamp() }
        return local?.let { it to TimestampSource.LOCAL }
    }

    private suspend fun solveFormats(
        formats: List<FlowPlayerResponse.StreamingData.Format>,
        order: List<Solver>,
        remotePlayerId: String?,
    ): List<FlowPlayerResponse.StreamingData.Format> {
        val ciphers = formats.associateWith { SignatureCipher.parse(it.signatureCipher ?: it.cipher) }
        val signatures = ciphers.values.mapNotNull { it?.signature }.distinct()
        val solvedSigs = solveInOrder(
            challenges = signatures,
            order = order,
            local = { CipherDeobfuscator.deobfuscateSignature(it) },
            remote = { PipePipeNsigDecoder.decodeSignatures(it, remotePlayerId) },
        )
        val signed = formats.mapNotNull { format ->
            val cipher = ciphers[format] ?: return@mapNotNull format.takeIf { !it.url.isNullOrEmpty() }
            solvedSigs[cipher.signature]?.let { format.copy(url = cipher.signedUrl(it)) }
        }
        val urls = signed.mapNotNull { it.url }
        val samples = urls.mapNotNull { url -> PipePipeNsigDecoder.rawN(url)?.let { it to url } }.toMap()
        val solvedN = solveInOrder(
            challenges = samples.keys,
            order = order,
            local = { n -> NParameter.localTransformOrNull(samples.getValue(n), n)?.let(PipePipeNsigDecoder::rawN) },
            remote = { PipePipeNsigDecoder.decodeNParams(it, remotePlayerId) },
        )
        return signed.mapNotNull { format ->
            val url = format.url ?: return@mapNotNull null
            val n = PipePipeNsigDecoder.rawN(url) ?: return@mapNotNull format
            solvedN[n]?.let { format.copy(url = PipePipeNsigDecoder.replaceNParam(url, it)) }
        }
    }

    private suspend fun solveInOrder(
        challenges: Collection<String>,
        order: List<Solver>,
        local: suspend (String) -> String?,
        remote: suspend (Collection<String>) -> Map<String, String>,
    ): Map<String, String> {
        if (challenges.isEmpty()) return emptyMap()
        val solved = mutableMapOf<String, String>()
        for (solver in order) {
            val pending = challenges.filterNot { it in solved }
            if (pending.isEmpty()) break
            when (solver) {
                Solver.LOCAL -> for (c in pending) solved[c] = local(c) ?: break
                Solver.REMOTE -> solved += remote(pending).filterKeys { it in pending }
            }
        }
        return solved
    }

    private fun prerollWaitMs(adPlacements: JsonArray?): Long {
        fun JsonElement.child(name: String): JsonObject? = (this as? JsonObject)?.get(name) as? JsonObject
        fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.content
        val skipOffsets = adPlacements
            .orEmpty()
            .mapNotNull { (it as? JsonObject)?.child("adPlacementRenderer") }
            .filter { it.child("config")?.child("adPlacementConfig")?.text("kind") == "AD_PLACEMENT_KIND_START" }
            .map { renderer ->
                renderer
                    .child("renderer")
                    ?.child("instreamVideoAdRenderer")
                    ?.text("skipOffsetMilliseconds")
                    ?.toLongOrNull()
                    ?.let { (it * 0.8).toLong() }
                    ?: PREROLL_MAX_WAIT_MS
            }
        return skipOffsets.maxOrNull()?.coerceAtMost(PREROLL_MAX_WAIT_MS) ?: 0L
    }
}
