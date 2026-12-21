package com.drliki.MusicLi.data.video.cipher

import android.util.Log
import com.drliki.MusicLi.data.video.VideoRuntimeContext
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

object PlayerJsFetcher {
    private const val TAG = "PlayerJsFetcher"
    private const val IFRAME_API_URL = "https://www.youtube.com/iframe_api"
    private const val PLAYER_JS_URL_TEMPLATE = "https://www.youtube.com/s/player/%s/player_ias.vflset/en_GB/base.js"
    private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L

    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fetchLock = Mutex()
    private var inFlightFetch: Deferred<Pair<String, String>?>? = null
    private val PLAYER_HASH_REGEX = Regex("""\\?/s\\?/player\\?/([a-zA-Z0-9_-]+)\\?/""")

    private fun getCacheDir(): File = File(VideoRuntimeContext.requireAppContext().filesDir, "cipher_cache")
    private fun getCacheFile(hash: String): File = File(getCacheDir(), "player_$hash.js")
    private fun getHashFile(): File = File(getCacheDir(), "current_hash.txt")

    suspend fun getPlayerJs(forceRefresh: Boolean = false): Pair<String, String>? {
        if (!forceRefresh) {
            withContext(Dispatchers.IO) { readFromCache() }?.let { return it }
        }
        val fetch = fetchLock.withLock {
            inFlightFetch?.takeIf { it.isActive }
                ?: fetchScope.async { fetchAndCache() }.also { inFlightFetch = it }
        }
        return fetch.await()
    }

    private fun fetchAndCache(): Pair<String, String>? = try {
        val cacheDir = getCacheDir()
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val hash = fetchPlayerHash() ?: return null
        val playerJs = downloadPlayerJs(hash) ?: return null
        writeToCache(hash, playerJs)
        Pair(playerJs, hash)
    } catch (e: Exception) {
        Log.e(TAG, "getPlayerJs exception: ${e.message}", e)
        null
    }

    fun invalidateCache() {
        runCatching {
            val cacheDir = getCacheDir()
            if (cacheDir.exists()) cacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun readFromCache(): Pair<String, String>? = try {
        val hashFile = getHashFile()
        if (!hashFile.exists()) return null
        val hashData = hashFile.readText().split("\n")
        if (hashData.size < 2) return null
        val hash = hashData[0]
        val timestamp = hashData[1].toLongOrNull() ?: return null
        if (System.currentTimeMillis() - timestamp > CACHE_TTL_MS) return null
        val cacheFile = getCacheFile(hash)
        if (!cacheFile.exists()) return null
        val playerJs = cacheFile.readText()
        if (playerJs.isEmpty()) null else Pair(playerJs, hash)
    } catch (_: Exception) {
        null
    }

    private fun writeToCache(hash: String, playerJs: String) {
        runCatching {
            val cacheDir = getCacheDir()
            cacheDir.listFiles()?.filter { it.name.startsWith("player_") }?.forEach { it.delete() }
            getCacheFile(hash).writeText(playerJs)
            getHashFile().writeText("$hash\n${System.currentTimeMillis()}")
        }
    }

    private fun fetchPlayerHash(): String? {
        val request = Request.Builder()
            .url(IFRAME_API_URL)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()
        val body = FlowInnerTubeApi.httpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) return null
            res.body.string()
        }
        return PLAYER_HASH_REGEX.find(body)?.groupValues?.get(1)
    }

    private fun downloadPlayerJs(hash: String): String? {
        val url = PLAYER_JS_URL_TEMPLATE.format(hash)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()
        return FlowInnerTubeApi.httpClient.newCall(request).execute().use { res ->
            if (!res.isSuccessful) null else res.body.string()
        }
    }
}
