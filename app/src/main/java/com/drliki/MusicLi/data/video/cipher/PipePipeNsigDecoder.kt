package com.drliki.MusicLi.data.video.cipher

import android.content.Context
import android.util.Log
import com.drliki.MusicLi.data.video.VideoRuntimeContext
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Collections
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object PipePipeNsigDecoder {
    private const val TAG = "PipePipeNsig"
    private const val LATEST_PLAYER_URL = "https://api.pipepipe.dev/decoder/latest-player"
    private const val DECODE_URL = "https://api.pipepipe.dev/decoder/decode"
    private const val USER_AGENT = "PipePipe/4.9.0"
    private const val PLAYER_TTL_MS = 24L * 60L * 60L * 1000L

    private const val PREFS_NAME = "video_nsig_prefs"
    private const val KEY_PLAYER_ID = "nsig_player_id"
    private const val KEY_PLAYER_STS = "nsig_player_sts"
    private const val KEY_PLAYER_EXPIRY_MS = "nsig_player_expiry_ms"
    private const val N_CACHE_MAX_ENTRIES = 512

    private val N_PARAM_REGEX = Regex("([?&])n=([^&]+)")
    private val nCache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>): Boolean = size > N_CACHE_MAX_ENTRIES
        },
    )
    private val sigCache: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>): Boolean = size > N_CACHE_MAX_ENTRIES
        },
    )

    private val playerIdMutex = Mutex()
    @Volatile private var playerId: String? = null
    @Volatile private var playerIdExpiryMs = 0L
    @Volatile private var cachedSignatureTimestamp: Int? = null
    @Volatile private var restoredFromDisk = false
    @Volatile var playerFetchFailure: String? = null
        private set

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response)
            }
            override fun onFailure(call: Call, e: IOException) {
                if (!continuation.isCancelled) continuation.resumeWithException(e)
            }
        })
    }

    internal class HttpStatusException(val code: Int) : IOException("HTTP $code")

    private suspend fun get(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return FlowInnerTubeApi.httpClient.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code)
            response.body.string()
        }
    }

    private fun describeFailure(e: Throwable): String = when (e) {
        is HttpStatusException -> "HTTP ${e.code}"
        is InterruptedIOException -> "timeout"
        else -> e.javaClass.simpleName
    }

    private fun restorePersistedPlayerId() {
        if (restoredFromDisk) return
        restoredFromDisk = true
        val ctx = VideoRuntimeContext.appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiry = prefs.getLong(KEY_PLAYER_EXPIRY_MS, 0L)
        if (expiry <= System.currentTimeMillis()) return
        val id = prefs.getString(KEY_PLAYER_ID, null)?.takeIf { it.isNotEmpty() } ?: return
        playerId = id
        playerIdExpiryMs = expiry
        cachedSignatureTimestamp = prefs.getInt(KEY_PLAYER_STS, 0).takeIf { it != 0 }
    }

    private fun persistPlayerId(id: String, expiryMs: Long, sts: Int?) {
        val ctx = VideoRuntimeContext.appContext ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PLAYER_ID, id)
            .putLong(KEY_PLAYER_EXPIRY_MS, expiryMs)
            .putInt(KEY_PLAYER_STS, sts ?: 0)
            .apply()
    }

    private fun cachedPlayerId(requireTimestamp: Boolean): String? =
        playerId?.takeIf {
            System.currentTimeMillis() < playerIdExpiryMs && (!requireTimestamp || cachedSignatureTimestamp != null)
        }

    private suspend fun ensurePlayerId(requireTimestamp: Boolean = false): String? = withContext(Dispatchers.IO) {
        restorePersistedPlayerId()
        cachedPlayerId(requireTimestamp)?.let { return@withContext it }
        playerIdMutex.withLock {
            cachedPlayerId(requireTimestamp)?.let { return@withLock it }
            try {
                val json = JSONObject(get(LATEST_PLAYER_URL))
                val id = json.optString("player").takeIf { it.isNotEmpty() } ?: run {
                    playerFetchFailure = "no player id"
                    return@withLock null
                }
                val sts = json.optInt("signatureTimestamp").takeIf { it != 0 }
                val expiry = System.currentTimeMillis() + PLAYER_TTL_MS
                cachedSignatureTimestamp = sts
                playerId = id
                playerIdExpiryMs = expiry
                playerFetchFailure = if (sts == null) "no signature timestamp" else null
                persistPlayerId(id, expiry, sts)
                id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playerFetchFailure = describeFailure(e)
                Log.w(TAG, "latest-player fetch failed: ${e.message}")
                null
            }
        }
    }

    internal fun rawN(url: String): String? =
        N_PARAM_REGEX.find(url)?.groupValues?.get(2)?.let {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
        }

    internal fun replaceNParam(url: String, decodedN: String): String =
        url.replaceFirst(N_PARAM_REGEX, "$1n=${URLEncoder.encode(decodedN, "UTF-8")}")

    suspend fun decodeNParams(ns: Collection<String>, playerId: String? = null): Map<String, String> {
        if (ns.isEmpty()) return emptyMap()
        val pid = playerId ?: ensurePlayerId() ?: return emptyMap()
        val wanted = ns.distinct()
        val missing = wanted.filter { nCache["$pid:$it"] == null }
        if (missing.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                try {
                    val joined = missing.joinToString(",") { URLEncoder.encode(it, "UTF-8") }
                    val data = parseData(get("$DECODE_URL?player=$pid&n=$joined")) ?: return@withContext
                    for (n in missing) {
                        val decoded = data.optString(n)
                        if (decoded.isNotEmpty()) nCache["$pid:$n"] = decoded
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "batch decode failed: ${e.message}")
                }
            }
        }
        return wanted.mapNotNull { n -> nCache["$pid:$n"]?.takeIf { it != n }?.let { n to it } }.toMap()
    }

    suspend fun signatureTimestamp(): Int? {
        ensurePlayerId(requireTimestamp = true) ?: return null
        return cachedSignatureTimestamp
    }

    fun currentPlayerId(): String? = cachedPlayerId(requireTimestamp = false)

    suspend fun decodeSignatures(signatures: Collection<String>, playerId: String? = null): Map<String, String> {
        val pid = playerId ?: ensurePlayerId() ?: return emptyMap()
        val wanted = signatures.distinct()
        val missing = wanted.filter { sigCache["$pid:$it"] == null }
        if (missing.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                try {
                    val sigQuery = missing.joinToString(",") { URLEncoder.encode(it, "UTF-8") }
                    val data = parseData(get("$DECODE_URL?player=$pid&sig=$sigQuery")) ?: return@withContext
                    for (signature in missing) {
                        data.optString(signature).takeIf { it.isNotEmpty() }?.let { sigCache["$pid:$signature"] = it }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "signature decode failed: ${e.message}")
                }
            }
        }
        return wanted.mapNotNull { signature -> sigCache["$pid:$signature"]?.let { signature to it } }.toMap()
    }

    private fun parseData(body: String): JSONObject? =
        if (body.isEmpty()) null else runCatching {
            JSONObject(body).getJSONArray("responses").getJSONObject(0).getJSONObject("data")
        }.getOrNull()
}
