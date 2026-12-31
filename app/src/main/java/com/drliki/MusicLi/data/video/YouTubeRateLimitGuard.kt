package com.drliki.MusicLi.data.video

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Central guard protecting against YouTube HTTP 429 / bot-wall retry storms:
 * - Global exponential cooldown (`15s -> 30s -> 60s`, honoring `Retry-After`)
 * - Temporary `TV_TIZEN` / SABR promotion when app clients are walled
 * - Per-video short-TTL negative cache to avoid re-hammering dead/walled IDs
 * - In-memory YouTube search candidate cache (cuts `/search` traffic sharply)
 */
internal class YouTubeRateLimitGuard(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class FailedEntry(val expiresAtMs: Long, val reason: String)
    private data class SearchCacheEntry(val savedAtMs: Long, val candidates: List<VideoSearchCandidate>)

    private val cooldownUntilMs = AtomicLong(0L)
    private val consecutiveRateLimits = AtomicInteger(0)
    private val appClientsWalledUntilMs = AtomicLong(0L)
    private val failedVideos = ConcurrentHashMap<String, FailedEntry>()

    private val searchLock = Any()
    private val searchCache = object : LinkedHashMap<String, SearchCacheEntry>(MAX_SEARCH_CACHE_ENTRIES + 4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SearchCacheEntry>?): Boolean =
            size > MAX_SEARCH_CACHE_ENTRIES
    }

    fun isInCooldown(): Boolean = remainingCooldownMs() > 0L

    fun remainingCooldownMs(): Long = (cooldownUntilMs.get() - clock()).coerceAtLeast(0L)

    fun shouldPromoteTizen(): Boolean = clock() < appClientsWalledUntilMs.get()

    fun recordRateLimited(retryAfterMs: Long? = null, isBotWall: Boolean = false) {
        val now = clock()
        val streak = consecutiveRateLimits.incrementAndGet().coerceAtMost(3)
        val backoffMs = when (streak) {
            1 -> 15_000L
            2 -> 30_000L
            else -> 60_000L
        }
        val waitMs = (retryAfterMs ?: backoffMs).coerceIn(5_000L, MAX_COOLDOWN_MS)
        cooldownUntilMs.updateAndGet { prev -> maxOf(prev, now + waitMs) }
        if (isBotWall) {
            appClientsWalledUntilMs.updateAndGet { prev -> maxOf(prev, now + WALLED_PROMOTION_TTL_MS) }
        }
    }

    fun recordSuccess() {
        consecutiveRateLimits.set(0)
        cooldownUntilMs.set(0L)
    }

    fun markVideoFailed(videoId: String, reason: String) {
        if (videoId.isBlank()) return
        failedVideos[videoId] = FailedEntry(clock() + FAILED_VIDEO_TTL_MS, reason)
    }

    fun getRecentFailureReason(videoId: String): String? {
        val entry = failedVideos[videoId] ?: return null
        if (clock() >= entry.expiresAtMs) {
            failedVideos.remove(videoId, entry)
            return null
        }
        return entry.reason
    }

    fun clearVideoFailure(videoId: String) {
        failedVideos.remove(videoId)
    }

    fun getCachedSearch(query: String, limit: Int): List<VideoSearchCandidate>? {
        val key = searchKey(query, limit)
        val now = clock()
        return synchronized(searchLock) {
            val entry = searchCache[key] ?: return null
            if (now - entry.savedAtMs !in 0L..SEARCH_CACHE_TTL_MS) {
                searchCache.remove(key)
                return null
            }
            entry.candidates
        }
    }

    fun putCachedSearch(query: String, limit: Int, candidates: List<VideoSearchCandidate>) {
        if (candidates.isEmpty()) return
        val key = searchKey(query, limit)
        val now = clock()
        synchronized(searchLock) {
            searchCache[key] = SearchCacheEntry(now, candidates)
        }
    }

    fun resetAll() {
        cooldownUntilMs.set(0L)
        consecutiveRateLimits.set(0)
        appClientsWalledUntilMs.set(0L)
        failedVideos.clear()
        synchronized(searchLock) { searchCache.clear() }
    }

    private fun searchKey(query: String, limit: Int): String =
        "${query.trim().lowercase()}|$limit"

    companion object {
        const val MAX_COOLDOWN_MS = 120_000L
        const val WALLED_PROMOTION_TTL_MS = 15 * 60 * 1000L
        const val FAILED_VIDEO_TTL_MS = 2 * 60 * 1000L
        const val SEARCH_CACHE_TTL_MS = 30 * 60 * 1000L
        const val MAX_SEARCH_CACHE_ENTRIES = 40

        val shared = YouTubeRateLimitGuard()
    }
}
