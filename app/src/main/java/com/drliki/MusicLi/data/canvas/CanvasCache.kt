package com.drliki.MusicLi.data.canvas

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import timber.log.Timber

/**
 * 150 MB LRU disk cache for animated artwork loops so a 5 s clip looping behind a 4 min song
 * downloads only once instead of re-fetching on every repeat.
 */
@OptIn(UnstableApi::class)
object CanvasCache {
    const val CACHE_LIMIT_BYTES = 150L * 1024L * 1024L

    @Volatile
    private var cache: SimpleCache? = null

    private fun cacheDir(context: Context): File = File(context.cacheDir, "canvas_artwork")

    @Synchronized
    fun init(context: Context): SimpleCache? {
        cache?.let { return it }
        return runCatching {
            val dir = cacheDir(context.applicationContext)
            val evictor = LeastRecentlyUsedCacheEvictor(CACHE_LIMIT_BYTES)
            val dbProvider = StandaloneDatabaseProvider(context.applicationContext)
            SimpleCache(dir, evictor, dbProvider).also { cache = it }
        }.onFailure { err ->
            Timber.w(err, "Failed to initialize CanvasCache")
        }.getOrNull()
    }

    fun dataSourceFactory(context: Context, upstream: DataSource.Factory): DataSource.Factory {
        val activeCache = init(context) ?: return upstream
        return CacheDataSource.Factory()
            .setCache(activeCache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun cacheSizeBytes(context: Context): Long {
        val dir = cacheDir(context.applicationContext)
        if (!dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    @Synchronized
    fun clearCache(context: Context) {
        runCatching {
            cache?.release()
            cache = null
            cacheDir(context.applicationContext).deleteRecursively()
        }.onFailure { err ->
            Timber.w(err, "Failed to clear CanvasCache")
        }
    }
}
