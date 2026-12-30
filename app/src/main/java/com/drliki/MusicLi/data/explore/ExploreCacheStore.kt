package com.drliki.MusicLi.data.explore

import android.content.Context
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight disk-backed TTL cache for Explore home feeds (inspired by Mornye's explore_cache_store).
 * Fresh entries skip network within [FRESH_TTL_MS]; stale entries act as offline fallback on failure.
 */
@Singleton
class ExploreCacheStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val gson = Gson()
    private val cacheDir: File by lazy {
        File(context.cacheDir, "explore_feed_cache").apply { mkdirs() }
    }

    data class CachedFeedEnvelope(
        val savedAtMs: Long = 0L,
        val feed: ExploreHomeFeed? = null,
    )

    suspend fun read(cacheKey: String): CachedFeedEnvelope? = withContext(Dispatchers.IO) {
        val file = fileFor(cacheKey)
        if (!file.exists()) return@withContext null
        runCatching {
            gson.fromJson(file.readText(), CachedFeedEnvelope::class.java)
        }.getOrNull()?.takeIf { it.feed != null }
    }

    suspend fun write(cacheKey: String, feed: ExploreHomeFeed) = withContext(Dispatchers.IO) {
        runCatching {
            val envelope = CachedFeedEnvelope(
                savedAtMs = System.currentTimeMillis(),
                feed = feed,
            )
            fileFor(cacheKey).writeText(gson.toJson(envelope))
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        runCatching {
            cacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    fun isFresh(envelope: CachedFeedEnvelope): Boolean =
        (System.currentTimeMillis() - envelope.savedAtMs) in 0L..FRESH_TTL_MS

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(cacheDir, "feed_$digest.json")
    }

    companion object {
        const val FRESH_TTL_MS = 30L * 60L * 1000L // 30 minutes
    }
}
