package com.drliki.MusicLi.data.canvas

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber

@Singleton
class CanvasRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private data class CachedEntry(
        val artwork: CanvasArtwork?,
        val storedAtMs: Long = SystemClock.elapsedRealtime(),
    ) {
        fun isValid(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
            artwork != null || (nowMs - storedAtMs) < MISS_TTL_MS
    }

    private val cacheLock = Any()
    private val lruCache = object : LinkedHashMap<String, CachedEntry>(MEMORY_CACHE_CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean =
            size > MEMORY_CACHE_CAPACITY
    }
    private val fetchMutex = Mutex()

    suspend fun canvasFor(
        title: String,
        artist: String,
        album: String?,
        trackId: String?,
        cellularAllowed: Boolean,
    ): CanvasArtwork? {
        val cleanTitle = stripCanvasNoise(title)
        val cleanArtist = stripCanvasNoise(artist)
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return null

        val key = buildCacheKey(trackId, cleanTitle, cleanArtist)
        synchronized(cacheLock) {
            lruCache[key]?.takeIf { it.isValid() }?.let { return it.artwork }
        }

        if (!cellularAllowed && !isOnUnmeteredNetwork()) {
            Timber.d("Skipping Apple Music Motion fetch on metered/cellular network")
            return null
        }

        return fetchMutex.withLock {
            synchronized(cacheLock) {
                lruCache[key]?.takeIf { it.isValid() }?.let { return@withLock it.artwork }
            }
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    AppleMusicCanvas.searchSong(
                        client = okHttpClient,
                        title = cleanTitle,
                        artist = cleanArtist,
                        album = album?.takeIf { it.isNotBlank() && !it.equals("Unknown Album", ignoreCase = true) },
                    )
                }.onFailure { err ->
                    Timber.d(err, "Canvas lookup failed for '%s - %s'", cleanTitle, cleanArtist)
                }.getOrNull()
            }
            synchronized(cacheLock) {
                lruCache[key] = CachedEntry(found)
            }
            found
        }
    }

    fun clearMemoryCache() {
        synchronized(cacheLock) { lruCache.clear() }
    }

    internal fun isOnUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    companion object {
        private const val MEMORY_CACHE_CAPACITY = 64
        internal const val MISS_TTL_MS = 10L * 60L * 1000L

        internal fun buildCacheKey(trackId: String?, cleanTitle: String, cleanArtist: String): String =
            trackId?.takeIf { it.isNotBlank() }?.let { "id:$it" } ?: "meta:$cleanArtist|$cleanTitle"
    }
}
