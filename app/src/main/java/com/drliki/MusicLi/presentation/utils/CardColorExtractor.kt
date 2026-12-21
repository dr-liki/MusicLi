package com.drliki.MusicLi.presentation.utils

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.drliki.MusicLi.presentation.components.SmartImageCompactListTargetSize
import com.drliki.MusicLi.presentation.components.safeAlbumArtTargetSize
import com.drliki.MusicLi.utils.LocalArtworkUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Two-tier artwork dominant-color extractor with L1 LRU cache, in-flight deduplication,
 * and bounded L2 JSON cache for fast Explore and Home card tinting.
 */
object CardColorExtractor {

    private const val DISK_CACHE_FILE = "card_color_lru.json"
    private const val MAX_DISK_ENTRIES = 500
    private const val MAX_MEMORY_ENTRIES = 500
    private const val DISK_SAVE_DEBOUNCE_MS = 2_000L

    private val colorCache = LruCache<String, Int>(MAX_MEMORY_ENTRIES)
    private val diskMap = LinkedHashMap<String, Int>(MAX_DISK_ENTRIES, 0.75f, true)
    private val diskMutex = Mutex()
    private val extractionSemaphore = Semaphore(3)
    private val inFlightMap = ConcurrentHashMap<String, Deferred<Int?>>()

    @Volatile
    private var isInitialized = false
    private var appContext: Context? = null
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pendingSaveJob: Job? = null

    fun init(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            isInitialized = true
            appContext = context.applicationContext
        }
        appScope.launch {
            loadDiskCacheInternal()
        }
    }

    private suspend fun loadDiskCacheInternal() {
        try {
            val ctx = appContext ?: return
            val file = File(ctx.cacheDir, DISK_CACHE_FILE)
            if (!file.exists()) return
            val jsonText = withContext(Dispatchers.IO) { file.readText() }
            if (jsonText.isBlank()) return
            val obj = JSONObject(jsonText)
            val loaded = mutableListOf<Pair<String, Int>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                runCatching { loaded.add(k to obj.getInt(k)) }
            }
            diskMutex.withLock {
                diskMap.clear()
                loaded.takeLast(MAX_DISK_ENTRIES).forEach { (k, v) ->
                    diskMap[k] = v
                    colorCache.put(k, v)
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "CardColorExtractor: failed to load disk cache")
        }
    }

    private fun scheduleDiskSave() {
        pendingSaveJob?.cancel()
        pendingSaveJob = appScope.launch {
            delay(DISK_SAVE_DEBOUNCE_MS)
            saveDiskCacheInternal()
        }
    }

    private suspend fun saveDiskCacheInternal() {
        try {
            val ctx = appContext ?: return
            val file = File(ctx.cacheDir, DISK_CACHE_FILE)
            val snapshot: Map<String, Int>
            diskMutex.withLock {
                while (diskMap.size > MAX_DISK_ENTRIES) {
                    val eldest = diskMap.entries.iterator().next()
                    diskMap.remove(eldest.key)
                }
                snapshot = LinkedHashMap(diskMap)
            }
            if (snapshot.isEmpty()) return
            val json = JSONObject()
            snapshot.forEach { (k, v) ->
                json.put(k.take(300), v)
            }
            withContext(Dispatchers.IO) { file.writeText(json.toString()) }
        } catch (e: Exception) {
            Timber.w(e, "CardColorExtractor: failed to save disk cache")
        }
    }

    fun peekColorArgb(imageUrl: String?): Int? =
        if (imageUrl.isNullOrBlank()) null else colorCache.get(imageUrl)

    suspend fun extractColorArgb(context: Context, imageUrl: String?): Int? {
        if (imageUrl.isNullOrBlank()) return null
        if (!isInitialized) init(context)

        colorCache.get(imageUrl)?.let { return it }

        diskMutex.withLock {
            diskMap[imageUrl]?.let { cached ->
                colorCache.put(imageUrl, cached)
                return cached
            }
        }

        inFlightMap[imageUrl]?.let { return it.await() }

        val deferred = appScope.async(Dispatchers.IO) {
            extractionSemaphore.withPermit {
                try {
                    val ctx = context.applicationContext
                    val loader = ctx.imageLoader
                    val diskPolicy = if (LocalArtworkUri.isLocalArtworkUri(imageUrl)) {
                        CachePolicy.DISABLED
                    } else {
                        CachePolicy.ENABLED
                    }
                    val request = ImageRequest.Builder(ctx)
                        .data(imageUrl)
                        .allowHardware(false)
                        .size(safeAlbumArtTargetSize(SmartImageCompactListTargetSize))
                        .precision(Precision.INEXACT)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(diskPolicy)
                        .build()

                    val result = loader.execute(request)
                    if (result is SuccessResult) {
                        val bmp = (result.drawable as? BitmapDrawable)?.bitmap
                        if (bmp != null && !bmp.isRecycled) {
                            val rgb = Palette.from(bmp)
                                .maximumColorCount(4)
                                .resizeBitmapArea(32 * 32)
                                .generate()
                                .let { palette ->
                                    val swatches = listOfNotNull(
                                        palette.vibrantSwatch,
                                        palette.darkVibrantSwatch,
                                        palette.lightVibrantSwatch,
                                        palette.dominantSwatch,
                                        palette.mutedSwatch,
                                        palette.lightMutedSwatch,
                                        palette.darkMutedSwatch,
                                    )
                                    swatches.maxByOrNull { swatch ->
                                        val hsl = swatch.hsl
                                        val saturation = hsl[1]
                                        val lightness = hsl[2]
                                        val vibranceBonus = if (lightness in 0.15f..0.85f) 1.5f else 0.8f
                                        (saturation * 2.0f + swatch.population / 1000f) * vibranceBonus
                                    }?.rgb ?: palette.dominantSwatch?.rgb
                                }
                            if (rgb != null) {
                                colorCache.put(imageUrl, rgb)
                                diskMutex.withLock { diskMap[imageUrl] = rgb }
                                scheduleDiskSave()
                                return@withPermit rgb
                            }
                        }
                    }
                    null
                } catch (e: Exception) {
                    Timber.d(e, "extractColor failed for $imageUrl")
                    null
                } finally {
                    inFlightMap.remove(imageUrl)
                }
            }
        }

        inFlightMap[imageUrl] = deferred
        return deferred.await()
    }
}
