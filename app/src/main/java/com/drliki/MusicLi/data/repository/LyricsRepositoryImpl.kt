package com.drliki.MusicLi.data.repository

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.core.net.toUri
import com.google.gson.Gson
import com.kyant.taglib.TagLib
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.database.MusicDao
import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.SyncedLine
import com.drliki.MusicLi.data.model.LyricsSourcePreference
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.network.lyrics.LrcLibApiService
import com.drliki.MusicLi.data.network.lyrics.LrcLibResponse
import com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId
import com.drliki.MusicLi.data.network.lyrics.providers.MultiProviderLyricsOrchestrator
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.utils.LyricsImportSecurity
import com.drliki.MusicLi.utils.LyricsImportValidationResult
import com.drliki.MusicLi.utils.LogUtils
import com.drliki.MusicLi.utils.LyricsUtils
import com.drliki.MusicLi.utils.MultiLangRomanizer
import com.drliki.MusicLi.utils.NetworkRetryUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val EMBEDDED_LYRICS_KEYS = listOf("SYNCEDLYRICS", "SYLT", "TTML", "LYRICS", "UNSYNCEDLYRICS")

private fun Lyrics.isValid(): Boolean = !synced.isNullOrEmpty() || !plain.isNullOrEmpty()

private const val REPLACEMENT_CHARACTER = '\uFFFD'

/**
 * Whether any text these lyrics show was damaged into U+FFFD: a line, its timed words, its
 * translation or its backing vocals, which [Lyrics.plain] leaves out when the main line is sung.
 */
internal fun Lyrics.containsReplacementCharacter(): Boolean =
    plain.orEmpty().any { REPLACEMENT_CHARACTER in it } ||
        synced.orEmpty().any { it.containsReplacementCharacter() }

private fun SyncedLine.containsReplacementCharacter(): Boolean =
    REPLACEMENT_CHARACTER in line ||
        translation.orEmpty().contains(REPLACEMENT_CHARACTER) ||
        words.orEmpty().any { REPLACEMENT_CHARACTER in it.word } ||
        background?.let { backing ->
            REPLACEMENT_CHARACTER in backing.text ||
                backing.words.orEmpty().any { REPLACEMENT_CHARACTER in it.word }
        } == true

internal fun parseBestEmbeddedLyricsField(propertyMap: Map<String, Array<String>>?): Lyrics? {
    var firstPlainLyrics: Lyrics? = null

    EMBEDDED_LYRICS_KEYS.forEach { key ->
        propertyMap?.get(key).orEmpty().forEach { field ->
            if (field.isBlank()) return@forEach

            val parsedLyrics = LyricsUtils.parseLyrics(field)
            if (!parsedLyrics.isValid()) return@forEach

            val localLyrics = parsedLyrics.copy(areFromRemote = false)
            if (!localLyrics.synced.isNullOrEmpty()) return localLyrics
            if (firstPlainLyrics == null) firstPlainLyrics = localLyrics
        }
    }

    return firstPlainLyrics
}

/**
 * LyricsData for JSON disk cache (matches Rhythm's format)
 */
private data class LyricsData(
    val plainLyrics: String?,
    val syncedLyrics: String?,
    val wordByWordLyrics: String? = null,
    val providerId: String? = null,
    val providerLabel: String? = null,
    val attributionUrl: String? = null
) {
    fun hasLyrics(): Boolean =
        !plainLyrics.isNullOrBlank() ||
            !syncedLyrics.isNullOrBlank() ||
            !wordByWordLyrics.isNullOrBlank()
}

private data class RemoteSearchStrategy(
    val name: String,
    val request: suspend () -> Array<LrcLibResponse>?
)

private data class RemoteSearchBatch(
    val strategyName: String,
    val responses: List<LrcLibResponse>
)

private enum class RemoteLyricsMatchMode {
    AUTOMATIC,
    CANDIDATE
}

private data class RemoteLyricsMatch(
    val response: LrcLibResponse,
    val score: Int
)

@Singleton
class LyricsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lrcLibApiService: LrcLibApiService,
    private val lyricsDao: com.drliki.MusicLi.data.database.LyricsDao,
    private val okHttpClient: OkHttpClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val orchestrator: MultiProviderLyricsOrchestrator? = null,
    private val musicDao: MusicDao? = null
) : LyricsRepository {


    companion object {
        private const val TAG = "LyricsRepository"
        
        private const val MAX_LYRICS_CACHE_SIZE = 150
        
        private const val LRCLIB_MIN_DELAY = 100L
        private const val MAX_CALLS_PER_MINUTE = 30
        private const val NETWORK_RETRY_ATTEMPTS = 3
        private const val NETWORK_RETRY_INITIAL_DELAY_MS = 500L

        private val BRACKETED_QUALIFIER_REGEX = Regex("""[\(\[\{\uFF08\uFF3B\uFF5B\u3010\u300E\u300C\u3014\u3008\u300A]([^)\]\}\uFF09\uFF3D\uFF5D\u3011\u300F\u300D\u3015\u3009\u300B]*)[\)\]\}\uFF09\uFF3D\uFF5D\u3011\u300F\u300D\u3015\u3009\u300B]""")
        private val FEATURE_QUALIFIER_REGEX = Regex("""\b(feat(?:uring)?|ft)\.?\b""", RegexOption.IGNORE_CASE)
        private val TITLE_SEPARATOR_REGEX = Regex("""\s*[-\u2013\u2014:\uFF0D\u00B7\u30FB]\s*""")
        private val TIMING_VARIANT_KEYWORDS = setOf(
            "remix",
            "mix",
            "mashup",
            "bootleg",
            "edit",
            "extended",
            "radio",
            "club",
            "vip",
            "dub",
            "live",
            "acoustic",
            "unplugged",
            "sped",
            "slowed",
            "nightcore",
            "instrumental",
            "karaoke",
            "cover",
            "demo",
            "version",
            "rework",
            "flip",
            "refix"
        )
        private val TITLE_DROP_QUALIFIERS = setOf(
            "explicit",
            "clean",
            "mono",
            "stereo",
            "official audio",
            "official video"
        )
        private val UNKNOWN_ARTISTS = setOf(
            "",
            "<unknown>",
            "unknown",
            "unknown artist",
            "various artists",
            "various"
        )
        private val ARTIST_CONNECTOR_TOKENS = setOf(
            "feat",
            "featuring",
            "ft",
            "and",
            "with",
            "x",
            "vs",
            "the"
        )
    }

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val lyricsCache = LruCache<String, Lyrics>(MAX_LYRICS_CACHE_SIZE)

    private val lastApiCalls = ConcurrentHashMap<String, Long>()
    private val apiCallCounts = ConcurrentHashMap<String, RateLimitWindow>()

    private val gson = Gson()

    private suspend fun isExternalLyricsEnabled(): Boolean =
        userPreferencesRepository.externalLyricsEnabledFlow.first()

    /**
     * Executes multiple remote search strategies in parallel and returns the first non-empty result set.
     * This keeps search responsive while preserving the existing "first useful strategy wins" behavior.
     */
    private suspend fun runSearchStrategiesFast(
        strategies: List<RemoteSearchStrategy>
    ): List<LrcLibResponse> = coroutineScope {
        if (strategies.isEmpty()) return@coroutineScope emptyList()

        val channel = Channel<RemoteSearchBatch>(capacity = strategies.size)
        val jobs = strategies.map { strategy ->
            launch {
                val responses = runCatching {
                    withNetworkRetry(operationName = "lrclib_strategy:${strategy.name}") {
                        strategy.request()
                    }
                }.getOrElse { error ->
                    Timber.tag(TAG).d(
                        "Strategy ${strategy.name} failed after retries: ${error.message}"
                    )
                    null
                }
                    ?.toList()
                    .orEmpty()
                channel.trySend(
                    RemoteSearchBatch(
                        strategyName = strategy.name,
                        responses = responses
                    )
                )
            }
        }

        repeat(strategies.size) {
            val batch = channel.receive()
            if (batch.responses.isNotEmpty()) {
                Timber.tag(TAG).d("Fast search hit from strategy: ${batch.strategyName} (${batch.responses.size} results)")
                jobs.forEach { it.cancel() }
                channel.close()
                return@coroutineScope batch.responses.distinctBy { it.id }
            }
        }

        channel.close()
        emptyList()
    }

    private suspend fun <T> withNetworkRetry(
        operationName: String,
        maxAttempts: Int = NETWORK_RETRY_ATTEMPTS,
        initialDelayMs: Long = NETWORK_RETRY_INITIAL_DELAY_MS,
        shouldRetry: (Throwable) -> Boolean = { it is IOException || (it is HttpException && (it.code() == 429 || it.code() >= 500)) },
        block: suspend () -> T
    ): T {
        return NetworkRetryUtils.withNetworkRetry(
            operationName = operationName,
            maxAttempts = maxAttempts,
            initialDelayMs = initialDelayMs,
            shouldRetry = shouldRetry,
            onRetry = { attempt, attempts, throwable ->
                Timber.tag(TAG).d(
                    "Retrying $operationName after failure ($attempt/$attempts): ${throwable.message}"
                )
            },
            block = block
        )
    }

    private fun Int.isRetryableHttpStatusCode(): Boolean {
        return this == 429 || this in 500..599
    }

    /**
     * Calculate delay needed before next API call (matching Rhythm)
     */
    private data class RateLimitWindow(
        val windowStartMillis: Long,
        val count: Int
    )

    private fun calculateApiDelay(apiName: String, currentTime: Long): Long {
        val lastCall = lastApiCalls[apiName] ?: 0L
        val minDelay = when (apiName.lowercase()) {
            "lrclib" -> LRCLIB_MIN_DELAY
            else -> 250L
        }

        val timeSinceLastCall = currentTime - lastCall
        if (timeSinceLastCall < minDelay) {
            return minDelay - timeSinceLastCall
        }

        // Check if we're making too many calls in the current fixed 60s window
        val window = apiCallCounts[apiName]
        val callsInLastMinute = if (window != null && (currentTime - window.windowStartMillis) < 60000L) {
            window.count
        } else {
            0
        }
        if (callsInLastMinute >= MAX_CALLS_PER_MINUTE) {
            // Exponential backoff
            return minDelay * 2
        }

        return 0L
    }

    /**
     * Update last API call timestamp (matching Rhythm)
     */
    private fun updateLastApiCall(apiName: String, timestamp: Long) {
        lastApiCalls[apiName] = timestamp

        val currentWindow = apiCallCounts[apiName]
        val updatedWindow = if (currentWindow == null || (timestamp - currentWindow.windowStartMillis) >= 60000L) {
            RateLimitWindow(
                windowStartMillis = timestamp,
                count = 1
            )
        } else {
            currentWindow.copy(count = currentWindow.count + 1)
        }
        apiCallCounts[apiName] = updatedWindow
    }

    /**
     * Main lyrics fetching method with source preference support (matching Rhythm)
     */
    override suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference,
        forceRefresh: Boolean
    ): Lyrics? = withContext(Dispatchers.IO) {
        val cacheKey = generateCacheKey(song.id)
        
        Timber.tag(TAG).d("===== FETCH LYRICS START: ${song.displayArtist} - ${song.title} (forceRefresh=$forceRefresh, source=$sourcePreference) =====")

        if (!forceRefresh) {
            lyricsCache.get(cacheKey)?.let { cached ->
                Timber.tag(TAG).d("===== RETURNING IN-MEMORY CACHED LYRICS =====")
                return@withContext cached
            }
            Timber.tag(TAG).d("===== NO IN-MEMORY CACHE HIT, proceeding to fetch =====")
        } else {
            Timber.tag(TAG).d("===== FORCE REFRESH - BYPASSING IN-MEMORY CACHE =====")
        }

        if (!forceRefresh) {
            loadStoredLyrics(song, cacheKey, includeMemoryCache = false)?.let { (storedLyrics, rawLyrics) ->
                // A copy damaged by an old build yields to a clean embedded tag or .lrc file, but
                // is still shown when there is none: it never starts a remote search that could
                // replace lyrics the user picked.
                val lyrics = if (rawLyrics.contains(REPLACEMENT_CHARACTER)) {
                    findCleanLocalLyrics(song, sourcePreference) ?: storedLyrics
                } else {
                    storedLyrics
                }
                lyricsCache.put(cacheKey, lyrics)
                Timber.tag(TAG).d("===== RETURNING STORED LYRICS WITHOUT REMOTE FETCH =====")
                return@withContext lyrics
            }
        }

        val remoteLyricsEnabled = isExternalLyricsEnabled()
        val fetchFromApi: Pair<String, suspend () -> Lyrics?> = "API" to { fetchLyricsFromAPI(song) }
        val fetchFromEmbedded: Pair<String, suspend () -> Lyrics?> = "Embedded" to { loadEmbeddedLyricsFromMetadata(song) }
        val fetchFromLocal: Pair<String, suspend () -> Lyrics?> = "Local" to { findLocalLyricsFile(song) }

        val fetchFromInline: Pair<String, suspend () -> Lyrics?>? =
            if (song.path.isBlank() && !song.lyrics.isNullOrBlank()) {
                "Inline" to {
                    LyricsUtils.parseLyrics(song.lyrics)
                        .takeIf { it.isValid() }
                        ?.copy(areFromRemote = true)
                }
            } else {
                null
            }

        val sourceFetchers = when (sourcePreference) {
            LyricsSourcePreference.API_FIRST -> buildList {
                if (remoteLyricsEnabled) add(fetchFromApi)
                add(fetchFromEmbedded)
                add(fetchFromLocal)
                fetchFromInline?.let(::add)
            }
            LyricsSourcePreference.EMBEDDED_FIRST -> buildList {
                add(fetchFromEmbedded)
                if (remoteLyricsEnabled) add(fetchFromApi)
                add(fetchFromLocal)
                fetchFromInline?.let(::add)
            }
            LyricsSourcePreference.LOCAL_FIRST -> buildList {
                add(fetchFromLocal)
                add(fetchFromEmbedded)
                if (remoteLyricsEnabled) add(fetchFromApi)
                fetchFromInline?.let(::add)
            }
        }

        var fallbackPlain: Pair<String, Lyrics>? = null
        for ((sourceName, fetcher) in sourceFetchers) {
            try {
                val lyrics = fetcher()
                if (lyrics != null && lyrics.isValid()) {
                    if (!lyrics.synced.isNullOrEmpty() || sourceName == "API" || sourceName == "Inline") {
                        Timber.tag(TAG).d("Found lyrics from $sourceName for: ${song.displayArtist} - ${song.title}")
                        
                        lyricsCache.put(cacheKey, lyrics)
                        
                        if (sourceName == "API") {
                            saveLocalLyricsJson(song, lyrics)
                        }
                        
                        return@withContext lyrics
                    } else if (fallbackPlain == null) {
                        fallbackPlain = sourceName to lyrics
                    }
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w("Error fetching from source $sourceName: ${e.message}")
            }
        }

        fallbackPlain?.let { (sourceName, lyrics) ->
            Timber.tag(TAG).d("Found plain fallback lyrics from $sourceName for: ${song.displayArtist} - ${song.title}")
            lyricsCache.put(cacheKey, lyrics)
            return@withContext lyrics
        }

        Timber.tag(TAG).d("No lyrics found from any source for: ${song.displayArtist} - ${song.title}")
        return@withContext null
    }

    override suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>? = withContext(Dispatchers.IO) {
        val cacheKey = generateCacheKey(song.id)
        loadStoredLyrics(song, cacheKey, includeMemoryCache = true)?.also { stored ->
            lyricsCache.put(cacheKey, stored.first)
        }
    }

    /**
     * Fetches lyrics from LRCLIB API with rate limiting (matching Rhythm)
     */
    private suspend fun fetchLyricsFromAPI(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        val cachedJson = loadLocalLyricsJson(song)
        if (cachedJson != null) {
            Timber.tag(TAG).d("===== LOADED LYRICS FROM JSON DISK CACHE =====")
            return@withContext cachedJson
        }

        if (orchestrator != null) {
            val multiMatch = runCatching { orchestrator.fetchBestMatch(song) }
                .onFailure { Timber.tag(TAG).e(it, "Multi-provider lyrics fetch failed") }
                .getOrNull()
            if (multiMatch != null) {
                val attributedLyrics = multiMatch.lyrics.withAttribution(
                    providerId = multiMatch.providerId.name,
                    providerLabel = multiMatch.providerLabel,
                    attributionUrl = multiMatch.attributionUrl
                )
                try {
                    lyricsDao.insert(
                        com.drliki.MusicLi.data.database.LyricsEntity(
                            songId = song.id.toLong(),
                            content = multiMatch.rawLyrics,
                            isSynced = !attributedLyrics.synced.isNullOrEmpty(),
                            source = encodeAttributionSource(
                                prefix = "remote",
                                providerId = attributedLyrics.providerId,
                                providerLabel = attributedLyrics.providerLabel,
                                attributionUrl = attributedLyrics.attributionUrl
                            )
                        )
                    )
                } catch (e: NumberFormatException) {
                    Timber.tag(TAG).w("Skipping DB save for non-numeric song ID: ${song.id}")
                }
                return@withContext attributedLyrics
            }
            return@withContext null
        }

        val currentTime = System.currentTimeMillis()
        val delayNeeded = calculateApiDelay("lrclib", currentTime)
        if (delayNeeded > 0) {
            Timber.tag(TAG).d("Rate limiting: waiting ${delayNeeded}ms before API call")
            delay(delayNeeded)
        }
        updateLastApiCall("lrclib", System.currentTimeMillis())

        try {
            val cleanArtist = song.displayArtist.trim().replace(BRACKETED_QUALIFIER_REGEX, "").trim()
            val cleanTitle = song.title.trim().replace(BRACKETED_QUALIFIER_REGEX, "").trim()
            val simplifiedArtist = cleanArtist.split(" feat.", " ft.", " featuring", " & ", " , ").first().trim()
            val simplifiedTitle = cleanTitle.split(" feat.", " ft.", " featuring", " (").first().trim()
            val useSimplifiedStrategy =
                simplifiedArtist != cleanArtist || simplifiedTitle != cleanTitle

            val searchStrategies = buildList {
                add(
                    RemoteSearchStrategy("track+artist") {
                        lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                    }
                )
                add(
                    RemoteSearchStrategy("combined_query") {
                        lrcLibApiService.searchLyrics(query = "$cleanArtist $cleanTitle")
                    }
                )
                if (useSimplifiedStrategy) {
                    add(
                        RemoteSearchStrategy("simplified_track+artist") {
                            lrcLibApiService.searchLyrics(trackName = simplifiedTitle, artistName = simplifiedArtist)
                        }
                    )
                }

                // Romanized search strategy for non-Latin titles
                if (MultiLangRomanizer.isScriptThatNeedsRomanization(cleanTitle)) {
                    val romanTitle = romanizeForMatch(cleanTitle)
                    if (romanTitle != cleanTitle) {
                        add(RemoteSearchStrategy("romanized_track") {
                            lrcLibApiService.searchLyrics(trackName = romanTitle, artistName = cleanArtist)
                        })
                    }
                }

                val smartTitle = cleanTitleSmart(cleanTitle)
                if (smartTitle != cleanTitle && smartTitle.isNotBlank()) {
                    Timber.tag(TAG).d("Adding smart search strategy for: '$smartTitle' (orig: '$cleanTitle')")
                    add(RemoteSearchStrategy("smart_track_only") {
                        lrcLibApiService.searchLyrics(trackName = smartTitle)
                    })
                }
            }

            var results = runSearchStrategiesFast(searchStrategies)

            if (results.isEmpty()) {
                 // Include common CJK/Unicode separators: \uFF0D (fullwidth hyphen-minus), \u00B7 (middle dot), \u30FB (katakana middle dot)
                 val separators = charArrayOf('-', ',', '(', ')', ':', '\uFF0D', '\u00B7', '\u30FB')
                 val index = cleanTitle.indexOfAny(separators)
                 if (index != -1) {
                     val superCleanTitle = cleanTitle.substring(0, index).trim()
                     if (superCleanTitle.isNotEmpty()) {
                          Timber.tag(TAG).d("Strategy 4: Searching with super simplified title: '$superCleanTitle' (no artist)")
                          val fallbackResults = runCatching {
                                withNetworkRetry(operationName = "lrclib_super_clean_search") {
                                    lrcLibApiService.searchLyrics(trackName = superCleanTitle)
                                }
                          }.getOrNull()
                          if (!fallbackResults.isNullOrEmpty()) {
                              results = fallbackResults.toList()
                          }
                     }
                 }
            }

            if (results.isEmpty()) {
                Timber.tag(TAG).d("No results from LRCLIB API")
                return@withContext null
            }

            val bestMatch = rankRemoteLyricsMatches(
                song = song,
                responses = results,
                mode = RemoteLyricsMatchMode.AUTOMATIC
            ).firstOrNull()?.response

            if (bestMatch != null) {
                val rawLyrics = bestMatch.preferredLyricsContent()
                if (!rawLyrics.isNullOrBlank()) {
                    val parsedLyrics = LyricsUtils.parseLyrics(rawLyrics).copy(
                        areFromRemote = true,
                        providerId = LyricsProviderId.LRCLIB.name,
                        providerLabel = LyricsProviderId.LRCLIB.displayName,
                        attributionUrl = LyricsProviderId.LRCLIB.attributionUrl
                    )
                    if (parsedLyrics.isValid()) {
                        Timber.tag(TAG).d(
                            "LRCLIB lyrics found - Word synced: ${!bestMatch.lyricsfile.isNullOrBlank()}, " +
                                "Synced: ${bestMatch.hasSyncedContent}, " +
                                "Plain: ${!bestMatch.plainLyrics.isNullOrBlank()}"
                        )
                        
                        try {
                            lyricsDao.insert(
                                com.drliki.MusicLi.data.database.LyricsEntity(
                                    songId = song.id.toLong(),
                                    content = rawLyrics,
                                    isSynced = !parsedLyrics.synced.isNullOrEmpty(),
                                    source = encodeAttributionSource(
                                        prefix = "remote",
                                        providerId = parsedLyrics.providerId,
                                        providerLabel = parsedLyrics.providerLabel,
                                        attributionUrl = parsedLyrics.attributionUrl
                                    )
                                )
                            )
                        } catch (e: NumberFormatException) {
                            Timber.tag(TAG).w("Skipping database save for non-numeric song ID: ${song.id}. Lyrics will be cached in JSON.")
                        }
                        
                        return@withContext parsedLyrics
                    }
                }
            }

            return@withContext null
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "LRCLIB lyrics fetch failed: ${e.message}")
            return@withContext null
        }
    }

    private fun hasLyrics(response: LrcLibResponse): Boolean =
        !response.plainLyrics.isNullOrBlank() || response.hasSyncedContent

    private fun hasSyncedLyrics(response: LrcLibResponse): Boolean =
        response.hasSyncedContent

    private fun rankRemoteLyricsMatches(
        song: Song,
        responses: List<LrcLibResponse>,
        mode: RemoteLyricsMatchMode
    ): List<RemoteLyricsMatch> {
        val songDurationSeconds = song.duration / 1000.0
        if (songDurationSeconds <= 0.0) return emptyList()

        return responses
            .mapNotNull { response ->
                val score = remoteLyricsMatchScore(
                    song = song,
                    response = response,
                    mode = mode,
                    songDurationSeconds = songDurationSeconds
                ) ?: return@mapNotNull null
                RemoteLyricsMatch(response, score)
            }
            .sortedWith(
                compareByDescending<RemoteLyricsMatch> { it.score }
                    .thenByDescending { hasSyncedLyrics(it.response) }
                    .thenBy { abs(it.response.duration - songDurationSeconds) }
            )
    }

    private fun remoteLyricsMatchScore(
        song: Song,
        response: LrcLibResponse,
        mode: RemoteLyricsMatchMode,
        songDurationSeconds: Double
    ): Int? {
        if (!hasLyrics(response) || response.duration <= 0.0) return null
        if (!variantDescriptorsCompatible(song, response)) return null

        val hasSynced = hasSyncedLyrics(response)
        val durationTolerance = remoteDurationToleranceSeconds(songDurationSeconds, hasSynced, mode)
        val durationDiff = abs(response.duration - songDurationSeconds)
        if (durationDiff > durationTolerance) return null

        val titleScore = titleMatchScore(song.title, response.name, mode) ?: return null
        val artistScore = artistMatchScore(song.displayArtist, response.artistName)
        if (!isUnknownArtist(song.displayArtist) && artistScore == null) return null

        val durationScore = (durationTolerance - durationDiff).coerceAtLeast(0.0).toInt()
        val syncedScore = if (hasSynced) 10 else 0
        return titleScore + (artistScore ?: 0) + durationScore + syncedScore
    }

    private fun remoteDurationToleranceSeconds(
        songDurationSeconds: Double,
        hasSyncedLyrics: Boolean,
        mode: RemoteLyricsMatchMode
    ): Double {
        return when (mode) {
            RemoteLyricsMatchMode.AUTOMATIC -> {
                if (hasSyncedLyrics) {
                    (songDurationSeconds * 0.02).coerceIn(5.0, 8.0)
                } else {
                    (songDurationSeconds * 0.04).coerceIn(8.0, 15.0)
                }
            }
            RemoteLyricsMatchMode.CANDIDATE -> 15.0
        }
    }

    private fun titleMatchScore(songTitle: String, responseTitle: String, mode: RemoteLyricsMatchMode): Int? {
        val songRaw = rawBaseTitleForMatching(songTitle)
        val responseRaw = rawBaseTitleForMatching(responseTitle)
        val songBase = normalizeForMatch(songRaw)
        val responseBase = normalizeForMatch(responseRaw)
        if (songBase.isBlank() || responseBase.isBlank()) return null

        if (songBase == responseBase) return 70

        // Attempt Romanized match for non-Latin scripts. Script detection and romanization run on the
        // raw text: normalizeForMatch applies NFD, which splits Hangul syllables into jamo and strips
        // kana voicing marks, so the normalized form no longer romanizes correctly.
        val needsRomanization = MultiLangRomanizer.isScriptThatNeedsRomanization(songRaw) ||
            MultiLangRomanizer.isScriptThatNeedsRomanization(responseRaw)
        if (needsRomanization) {
            val songRoman = romanizedMatchKey(songRaw)
            val responseRoman = romanizedMatchKey(responseRaw)
            if (songRoman == responseRoman && songRoman.isNotBlank()) return 65
        }

        val songTokens = matchTokens(songBase)
        val responseTokens = matchTokens(responseBase)
        if (songTokens.isEmpty() || responseTokens.isEmpty()) return null

        if (songTokens.size == 1 || responseTokens.size == 1) {
            if (songTokens == responseTokens) return 60

            // Fuzzy match for single-token CJK titles, which carry no word separators.
            if (needsRomanization) {
                val s1 = songBase.replace(" ", "")
                val s2 = responseBase.replace(" ", "")
                if (s1.isNotBlank() && s2.isNotBlank() && (s1.contains(s2) || s2.contains(s1))) return 55
            }

            return null
        }

        if (containsWholePhrase(responseBase, songBase) || containsWholePhrase(songBase, responseBase)) {
            return if (mode == RemoteLyricsMatchMode.AUTOMATIC) 58 else 54
        }

        val overlap = songTokens.intersect(responseTokens).size
        val songCoverage = overlap.toDouble() / songTokens.size
        val responseCoverage = overlap.toDouble() / responseTokens.size
        val requiredSongCoverage = if (mode == RemoteLyricsMatchMode.AUTOMATIC) 0.85 else 0.75
        val requiredResponseCoverage = if (mode == RemoteLyricsMatchMode.AUTOMATIC) 0.70 else 0.55

        return if (songCoverage >= requiredSongCoverage && responseCoverage >= requiredResponseCoverage) {
            45
        } else {
            null
        }
    }

    private fun artistMatchScore(songArtist: String, responseArtist: String): Int? {
        if (isUnknownArtist(songArtist)) return 0

        val songBase = normalizeForMatch(songArtist)
        val responseBase = normalizeForMatch(responseArtist)
        if (songBase.isBlank() || responseBase.isBlank()) return null

        if (songBase == responseBase) return 30
        if (containsWholePhrase(responseBase, songBase) || containsWholePhrase(songBase, responseBase)) {
            return 22
        }

        // Attempt Romanized match (on raw text, see titleMatchScore)
        if (MultiLangRomanizer.isScriptThatNeedsRomanization(songArtist) ||
            MultiLangRomanizer.isScriptThatNeedsRomanization(responseArtist)
        ) {
            val songRoman = romanizedMatchKey(songArtist)
            val responseRoman = romanizedMatchKey(responseArtist)
            if (songRoman == responseRoman && songRoman.isNotBlank()) return 28
        }

        val songTokens = artistTokens(songBase)
        val responseTokens = artistTokens(responseBase)
        if (songTokens.isEmpty() || responseTokens.isEmpty()) return null

        val overlap = songTokens.intersect(responseTokens).size
        val smallerArtistCoverage = overlap.toDouble() / minOf(songTokens.size, responseTokens.size)
        return if (smallerArtistCoverage >= 0.5) 12 else null
    }

    private fun variantDescriptorsCompatible(song: Song, response: LrcLibResponse): Boolean {
        val songVariants = timingVariantTokens(song.title) + timingVariantTokensFromFileName(song)
        val responseVariants = timingVariantTokens(response.name)

        if (songVariants.isEmpty()) {
            return responseVariants.isEmpty()
        }

        return responseVariants == songVariants
    }

    private fun baseTitleForMatching(title: String): String =
        normalizeForMatch(rawBaseTitleForMatching(title))

    /** Strips track numbers and droppable qualifiers but keeps the original script and composition. */
    private fun rawBaseTitleForMatching(title: String): String {
        var base = title.replace(Regex("""^\s*\d{1,3}\s*[\._-]\s+"""), "")

        base = BRACKETED_QUALIFIER_REGEX.replace(base) { match ->
            val qualifier = match.groupValues.getOrNull(1).orEmpty()
            if (shouldDropTitleQualifier(qualifier)) " " else " $qualifier "
        }

        var parts = TITLE_SEPARATOR_REGEX.split(base)
        while (parts.size > 1 && shouldDropTitleQualifier(parts.last())) {
            parts = parts.dropLast(1)
        }

        return parts.joinToString(" ")
    }

    private fun romanizedMatchKey(rawValue: String): String =
        normalizeForMatch(romanizeForMatch(rawValue))

    private fun shouldDropTitleQualifier(value: String): Boolean {
        val normalized = normalizeForMatch(value)
        if (normalized.isBlank()) return true
        return FEATURE_QUALIFIER_REGEX.containsMatchIn(value) ||
            timingVariantTokens(value).isNotEmpty() ||
            normalized in TITLE_DROP_QUALIFIERS
    }

    private fun timingVariantTokens(value: String): Set<String> {
        val normalized = normalizeForMatch(value)
        if (normalized.isBlank()) return emptySet()

        val tokens = matchTokens(normalized)
        val variants = tokens
            .filter { it in TIMING_VARIANT_KEYWORDS }
            .toMutableSet()

        if (Regex("""\bmash\s+up\b""").containsMatchIn(normalized)) {
            variants += "mashup"
        }
        if ("versus" in tokens || "vs" in tokens) {
            variants += "mashup"
        }

        return variants
    }

    private fun timingVariantTokensFromFileName(song: Song): Set<String> {
        val fileName = songFileName(song)
        if (fileName.isBlank()) return emptySet()

        val variants = BRACKETED_QUALIFIER_REGEX
            .findAll(fileName)
            .flatMap { match -> timingVariantTokens(match.groupValues.getOrNull(1).orEmpty()) }
            .toMutableSet()

        val titleBase = baseTitleForMatching(song.title)
        if (titleBase.isBlank()) return variants

        TITLE_SEPARATOR_REGEX.split(fileName).forEach { part ->
            val normalizedPart = normalizeForMatch(part)
            if (normalizedPart.startsWith("$titleBase ")) {
                variants += timingVariantTokens(normalizedPart.removePrefix(titleBase).trim())
            }
        }

        return variants
    }

    private fun songFileName(song: Song): String {
        if (song.path.isBlank()) return ""
        return runCatching { File(song.path).nameWithoutExtension }.getOrDefault("")
    }

    private fun artistTokens(normalizedArtist: String): Set<String> =
        matchTokens(normalizedArtist)
            .filterNot { it in ARTIST_CONNECTOR_TOKENS }
            .toSet()

    private fun matchTokens(normalizedValue: String): Set<String> =
        normalizedValue
            .split(' ')
            .filter { it.isNotBlank() }
            .toSet()

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        return Regex("""(?:^|\s)${Regex.escape(needle)}(?:\s|$)""").containsMatchIn(haystack)
    }

    private fun normalizeForMatch(value: String): String {
        val withoutDiacritics = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")

        return withoutDiacritics
            .replace("&", " and ")
            .replace(Regex("""[\u2019'`]"""), "")
            .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
            .trim()
            .replace(Regex("""\s+"""), " ")
    }

    private fun isUnknownArtist(value: String): Boolean =
        normalizeForMatch(value) in UNKNOWN_ARTISTS

    private fun parseTtmlTimeToMs(value: String): Long? {
        val raw = value.trim()
        if (raw.isEmpty()) return null

        if (raw.endsWith("ms", ignoreCase = true)) {
            val ms = raw.dropLast(2).toDoubleOrNull() ?: return null
            return ms.toLong()
        }
        if (raw.endsWith("s", ignoreCase = true)) {
            val seconds = raw.dropLast(1).toDoubleOrNull() ?: return null
            return (seconds * 1000.0).toLong()
        }

        val parts = raw.split(":")
        val secondsPart = parts.lastOrNull()?.toDoubleOrNull() ?: return null
        return when (parts.size) {
            3 -> {
                val hours = parts[0].toLongOrNull() ?: return null
                val minutes = parts[1].toLongOrNull() ?: return null
                (hours * 3_600_000L) + (minutes * 60_000L) + (secondsPart * 1000.0).toLong()
            }
            2 -> {
                val minutes = parts[0].toLongOrNull() ?: return null
                (minutes * 60_000L) + (secondsPart * 1000.0).toLong()
            }
            1 -> (secondsPart * 1000.0).toLong()
            else -> null
        }
    }

    private fun decodeXmlEntities(value: String): String =
        value
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")

    /**
     * Find local .lrc file next to the music file (matching Rhythm)
     */
    private suspend fun findLocalLyricsFile(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        try {
            val songFile = File(song.path)
            val directory = songFile.parentFile ?: return@withContext null
            val songNameWithoutExt = songFile.nameWithoutExtension

            if (directory.exists()) {
                for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                    val lyricsFile = File(directory, "$songNameWithoutExt.$extension")
                    if (!lyricsFile.exists() || !lyricsFile.canRead()) continue

                    val validated = readValidatedLocalLyrics(lyricsFile)
                    if (validated != null) {
                        Timber.tag(TAG).d("===== FOUND LOCAL LYRICS FILE: ${lyricsFile.name} =====")
                        return@withContext validated.parsedLyrics
                    }
                }

                val cleanArtist = song.displayArtist.replace(Regex("[^a-zA-Z0-9]"), "_")
                val cleanTitle = song.title.replace(Regex("[^a-zA-Z0-9]"), "_")

                for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                    val alternativeLyricsFile = File(directory, "${cleanArtist}_${cleanTitle}.$extension")
                    if (!alternativeLyricsFile.exists() || !alternativeLyricsFile.canRead()) continue

                    val validated = readValidatedLocalLyrics(alternativeLyricsFile)
                    if (validated != null) {
                        Timber.tag(TAG).d("===== FOUND LOCAL LYRICS FILE (alt pattern): ${alternativeLyricsFile.name} =====")
                        return@withContext validated.parsedLyrics
                    }
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error searching for local lyrics file")
        }
        return@withContext null
    }

    private fun readValidatedLocalLyrics(file: File): com.drliki.MusicLi.utils.ValidatedLyricsImport? {
        return when (val validation = LyricsImportSecurity.validateLocalLyricsFile(file)) {
            is LyricsImportValidationResult.Valid -> validation.value
            is LyricsImportValidationResult.Invalid -> null
        }
    }

    private fun lyricsDirectory(): File? {
        val baseDir = context.filesDir ?: return null
        val path = runCatching { baseDir.path }.getOrNull()
        if (path.isNullOrEmpty()) return null
        return File(baseDir, "lyrics")
    }

    private fun lyricsCacheFile(songId: String): File? {
        val dir = lyricsDirectory() ?: return null
        val safeId = songId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, "$safeId.json")
    }

    private fun encodeAttributionSource(
        prefix: String,
        providerId: String?,
        providerLabel: String?,
        attributionUrl: String?
    ): String {
        fun cleanPart(value: String?): String = value.orEmpty().replace('|', ' ').replace('\n', ' ').trim()
        val cleanId = cleanPart(providerId)
        val cleanLabel = cleanPart(providerLabel)
        val cleanUrl = cleanPart(attributionUrl)
        return if (cleanId.isEmpty() && cleanLabel.isEmpty() && cleanUrl.isEmpty()) {
            prefix
        } else {
            "$prefix|$cleanId|$cleanLabel|$cleanUrl"
        }
    }

    private fun decodeAttributionSource(source: String?): Triple<String?, String?, String?> {
        if (source.isNullOrBlank() || !source.contains('|')) return Triple(null, null, null)
        val parts = source.split('|', limit = 4)
        return Triple(
            parts.getOrNull(1)?.takeIf { it.isNotBlank() },
            parts.getOrNull(2)?.takeIf { it.isNotBlank() },
            parts.getOrNull(3)?.takeIf { it.isNotBlank() }
        )
    }

    private fun Lyrics.withAttribution(
        providerId: String?,
        providerLabel: String?,
        attributionUrl: String?
    ): Lyrics = copy(
        providerId = providerId ?: this.providerId,
        providerLabel = providerLabel ?: this.providerLabel,
        attributionUrl = attributionUrl ?: this.attributionUrl
    )

    /**
     * Save lyrics to JSON disk cache (matching Rhythm)
     */
    private fun saveLocalLyricsJson(song: Song, lyrics: Lyrics) {
        try {
            val file = lyricsCacheFile(song.id) ?: return
            file.parentFile?.mkdirs()

            val wordByWordLyrics = lyrics.synced
                ?.takeIf { it.hasWordTimings() }
                ?.let { LyricsUtils.toEnhancedLrc(it) }

            val lyricsData = LyricsData(
                plainLyrics = lyrics.plain?.joinToString("\n"),
                syncedLyrics = lyrics.synced?.let { LyricsUtils.toEnhancedLrc(it, includeWordTimings = false) },
                wordByWordLyrics = wordByWordLyrics,
                providerId = lyrics.providerId,
                providerLabel = lyrics.providerLabel,
                attributionUrl = lyrics.attributionUrl
            )

            val json = gson.toJson(lyricsData)
            file.writeText(json)
            Timber.tag(TAG).d("Saved lyrics to JSON cache: ${file.absolutePath}")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error saving lyrics to JSON cache: ${e.message}")
        }
    }

    /**
     * Load lyrics from JSON disk cache (matching Rhythm)
     */
    private suspend fun loadLocalLyricsJson(song: Song): Lyrics? {
        try {
            val data = readLyricsJsonCache(song) ?: return null
            if (data.hasLyrics()) {
                val rawLyrics = data.wordByWordLyrics ?: data.syncedLyrics ?: data.plainLyrics
                val parsed = LyricsUtils.parseLyrics(rawLyrics)
                if (parsed.isValid()) {
                    val attributed = parsed.withAttribution(
                        providerId = data.providerId,
                        providerLabel = data.providerLabel,
                        attributionUrl = data.attributionUrl
                    )
                    val hasWordTimestamps = attributed.synced?.any { !it.words.isNullOrEmpty() } == true
                    if (!hasWordTimestamps && data.wordByWordLyrics.isNullOrBlank()) {
                        val daoEntity = song.id.toLongOrNull()?.let { lyricsDao.getLyrics(it) }
                        val persistedContent = daoEntity?.content?.takeIf { it.isNotBlank() }
                        if (persistedContent != null) {
                            val recovered = LyricsUtils.parseLyrics(persistedContent)
                            val recoveredHasWords = recovered.synced?.any { !it.words.isNullOrEmpty() } == true
                            if (recovered.isValid() && recoveredHasWords) {
                                val (daoId, daoLabel, daoUrl) = decodeAttributionSource(daoEntity.source)
                                val recoveredAttributed = recovered.withAttribution(
                                    providerId = data.providerId ?: daoId,
                                    providerLabel = data.providerLabel ?: daoLabel,
                                    attributionUrl = data.attributionUrl ?: daoUrl
                                )
                                saveLocalLyricsJson(song, recoveredAttributed)
                                return recoveredAttributed
                            }
                        }

                        if (looksLikeFlattenedWordByWordCache(attributed)) {
                            return null
                        }
                    }
                    return attributed
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error reading JSON cache: ${e.message}")
        }
        return null
    }

    private fun List<SyncedLine>.hasWordTimings(): Boolean =
        any { !it.words.isNullOrEmpty() || !it.background?.words.isNullOrEmpty() }

    private fun looksLikeFlattenedWordByWordCache(lyrics: Lyrics): Boolean {
        val synced = lyrics.synced ?: return false
        var suspiciousLines = 0

        for (line in synced) {
            val text = line.line
            if (text.isBlank() || text.any { it.isWhitespace() }) continue

            val hasLongLatinRun = Regex("[A-Za-z]{10,}").containsMatchIn(text)
            if (hasLongLatinRun) {
                suspiciousLines += 1
                if (suspiciousLines >= 2) return true
            }
        }

        return false
    }

    /**
     * Load embedded lyrics from audio file metadata
     */
    private suspend fun loadEmbeddedLyricsFromMetadata(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        if (song.contentUriString.isEmpty() ||
            song.contentUriString.startsWith("http://", ignoreCase = true) ||
            song.contentUriString.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext null
        }

        return@withContext try {
            val uri = song.contentUriString.toUri()
            val directMetadata = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    TagLib.getMetadata(pfd.detachFd())
                }
            }.getOrNull()

            val propertyMap = if (directMetadata != null) {
                directMetadata.propertyMap
            } else {
                val tempFile = createTempFileFromUri(uri)
                if (tempFile == null) {
                    LogUtils.w(this@LyricsRepositoryImpl, "Could not create temp file from URI: ${song.contentUriString}")
                    return@withContext null
                }
                try {
                    ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                        TagLib.getMetadata(fd.detachFd())?.propertyMap
                    }
                } finally {
                    tempFile.delete()
                }
            }

            val parsedLyrics = parseBestEmbeddedLyricsField(propertyMap)
            if (parsedLyrics != null) {
                Timber.tag(TAG).d("===== FOUND EMBEDDED LYRICS =====")
            }
            parsedLyrics
        } catch (e: Exception) {
            LogUtils.e(this@LyricsRepositoryImpl, e, "Error reading lyrics from file metadata")
            null
        }
    }

    private suspend fun loadStoredLyrics(
        song: Song,
        cacheKey: String,
        includeMemoryCache: Boolean
    ): Pair<Lyrics, String>? = withContext(Dispatchers.IO) {
        val daoEntity = song.id.toLongOrNull()?.let { lyricsDao.getLyrics(it) }
        val jsonData by lazy { readLyricsJsonCache(song) }
        val (daoAttrId, daoAttrLabel, daoAttrUrl) = decodeAttributionSource(daoEntity?.source)

        // Builds before 0.3.0-alpha.19 "repaired" accented text such as Vietnamese into U+FFFD
        // and could save it back. Such a copy is only used when no clean one is stored.
        var damagedCopy: Pair<Lyrics, String>? = null
        fun storedCopy(rawLyrics: String): Pair<Lyrics, String>? {
            val parsed = parseStoredLyrics(rawLyrics) ?: return null
            val attrId = daoAttrId ?: jsonData?.providerId
            val attrLabel = daoAttrLabel ?: jsonData?.providerLabel
            val attrUrl = daoAttrUrl ?: jsonData?.attributionUrl
            val attributed = parsed.withAttribution(attrId, attrLabel, attrUrl)
            if (!rawLyrics.contains(REPLACEMENT_CHARACTER)) return attributed to rawLyrics
            Timber.tag(TAG).w("Stored lyrics contain U+FFFD replacement characters; looking for a clean copy")
            if (damagedCopy == null) damagedCopy = attributed to rawLyrics
            return null
        }

        // Prefer an explicit user/manual selection in LyricsDao before falling back to
        // song.lyrics (which may still hold an older embedded or imported copy).
        val manualDaoLyrics = daoEntity
            ?.takeIf { (it.source == "manual" || it.source?.startsWith("manual|") == true) && it.content.isNotBlank() }
        manualDaoLyrics?.let { entity ->
            storedCopy(entity.content)?.let { return@withContext it }
        }

        song.lyrics
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { rawLyrics ->
                storedCopy(rawLyrics)?.let { return@withContext it }
            }

        daoEntity?.content
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { rawLyrics ->
                storedCopy(rawLyrics)?.let { return@withContext it }
            }

        jsonData
            ?.takeIf { it.hasLyrics() }
            ?.let { data ->
                val rawLyrics = data.wordByWordLyrics ?: data.syncedLyrics ?: data.plainLyrics
                if (!rawLyrics.isNullOrBlank()) {
                    storedCopy(rawLyrics)?.let { return@withContext it }
                }
            }

        if (includeMemoryCache) {
            lyricsCache.get(cacheKey)?.let { cached ->
                lyricsToRawContent(cached)?.let { rawLyrics ->
                    val attrId = daoAttrId ?: jsonData?.providerId
                    val attrLabel = daoAttrLabel ?: jsonData?.providerLabel
                    val attrUrl = daoAttrUrl ?: jsonData?.attributionUrl
                    return@withContext cached.withAttribution(attrId, attrLabel, attrUrl) to rawLyrics
                }
            }
        }

        damagedCopy
    }

    /**
     * A clean copy of the lyrics from the song's own tag or `.lrc` file, read in the user's
     * source order, to stand in for a stored copy damaged into U+FFFD.
     */
    private suspend fun findCleanLocalLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference
    ): Lyrics? {
        val localFetchers: List<suspend () -> Lyrics?> =
            if (sourcePreference == LyricsSourcePreference.LOCAL_FIRST) {
                listOf({ findLocalLyricsFile(song) }, { loadEmbeddedLyricsFromMetadata(song) })
            } else {
                listOf({ loadEmbeddedLyricsFromMetadata(song) }, { findLocalLyricsFile(song) })
            }
        for (fetcher in localFetchers) {
            val lyrics = try {
                fetcher()
            } catch (e: Exception) {
                Timber.tag(TAG).w("Error reading local lyrics: ${e.message}")
                null
            }
            if (lyrics != null && lyrics.isValid() && !lyrics.containsReplacementCharacter()) {
                return lyrics
            }
        }
        return null
    }

    private fun parseStoredLyrics(rawLyrics: String): Lyrics? {
        val parsedLyrics = LyricsUtils.parseLyrics(rawLyrics)
        return parsedLyrics
            .takeIf { it.isValid() }
            ?.copy(areFromRemote = false)
    }

    private fun lyricsToRawContent(lyrics: Lyrics): String? {
        val syncedLyrics = lyrics.synced
        if (!syncedLyrics.isNullOrEmpty()) {
            return LyricsUtils.toEnhancedLrc(syncedLyrics, includeWordTimings = syncedLyrics.hasWordTimings())
        }

        return lyrics.plain
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
    }

    private fun readLyricsJsonCache(song: Song): LyricsData? {
        val dir = lyricsDirectory() ?: return null
        val safeFile = lyricsCacheFile(song.id)
        val file = when {
            safeFile != null && safeFile.exists() -> safeFile
            else -> File(dir, "${song.id}.json").takeIf { it.exists() } ?: return null
        }

        val json = file.readText()
        return gson.fromJson(json, LyricsData::class.java)
    }

    override suspend fun fetchFromRemote(song: Song): Result<Pair<Lyrics, String>> = withContext(Dispatchers.IO) {
        try {
            LogUtils.d(this@LyricsRepositoryImpl, "Fetching lyrics from remote for: ${song.title}")

            val cacheKey = generateCacheKey(song.id)
            val stored = loadStoredLyrics(song, cacheKey, includeMemoryCache = true)
            if (stored != null && !stored.first.synced.isNullOrEmpty()) {
                lyricsCache.put(cacheKey, stored.first)
                LogUtils.d(
                    this@LyricsRepositoryImpl,
                    "Skipping remote lyrics fetch because stored synced lyrics already exist for: ${song.title}"
                )
                return@withContext Result.success(stored)
            }

            if (!isExternalLyricsEnabled()) {
                return@withContext if (stored != null) {
                    lyricsCache.put(cacheKey, stored.first)
                    Result.success(stored)
                } else {
                    Result.failure(LyricsException(context.getString(R.string.lyrics_remote_disabled)))
                }
            }

            val searchResult = searchRemote(song)
            if (searchResult.isSuccess) {
                val (_, results) = searchResult.getOrThrow()
                if (results.isNotEmpty()) {
                    val best = results.first()
                    val rawLyricsToSave = best.rawLyrics
                    val attributedLyrics = best.lyrics.withAttribution(
                        providerId = best.providerId.name,
                        providerLabel = best.providerLabel,
                        attributionUrl = best.attributionUrl
                    )

                    try {
                        lyricsDao.insert(
                             com.drliki.MusicLi.data.database.LyricsEntity(
                                 songId = song.id.toLong(),
                                 content = rawLyricsToSave,
                                 isSynced = !attributedLyrics.synced.isNullOrEmpty(),
                                 source = encodeAttributionSource(
                                     prefix = "remote",
                                     providerId = attributedLyrics.providerId,
                                     providerLabel = attributedLyrics.providerLabel,
                                     attributionUrl = attributedLyrics.attributionUrl
                                 )
                             )
                        )
                    } catch (e: NumberFormatException) {
                        Timber.tag(TAG).w("Skipping DB update for non-numeric ID: ${song.id}")
                    }

                    lyricsCache.put(cacheKey, attributedLyrics)
                    saveLocalLyricsJson(song, attributedLyrics)
                    LogUtils.d(this@LyricsRepositoryImpl, "Fetched and cached remote lyrics for: ${song.title}")

                    return@withContext Result.success(Pair(attributedLyrics, rawLyricsToSave))
                }
            }

            if (orchestrator != null) {
                if (stored != null) {
                    lyricsCache.put(cacheKey, stored.first)
                    return@withContext Result.success(stored)
                }
                return@withContext Result.failure(NoLyricsFoundException())
            }

            val response = withNetworkRetry(operationName = "lrclib_get_lyrics") {
                lrcLibApiService.getLyrics(
                    trackName = song.title,
                    artistName = song.displayArtist,
                    albumName = song.album,
                    duration = (song.duration / 1000).toInt()
                )
            }

            val exactMatch = response
                ?.let { rankRemoteLyricsMatches(song, listOf(it), RemoteLyricsMatchMode.AUTOMATIC).firstOrNull()?.response }

            if (exactMatch != null) {
                val rawLyricsToSave = exactMatch.preferredLyricsContent()
                    ?: return@withContext if (stored != null) Result.success(stored) else Result.failure(NoLyricsFoundException())

                val parsedLyrics = LyricsUtils.parseLyrics(rawLyricsToSave).copy(
                    areFromRemote = true,
                    providerId = LyricsProviderId.LRCLIB.name,
                    providerLabel = LyricsProviderId.LRCLIB.displayName,
                    attributionUrl = LyricsProviderId.LRCLIB.attributionUrl
                )
                if (!parsedLyrics.isValid()) {
                    return@withContext if (stored != null) Result.success(stored) else Result.failure(LyricsException("Parsed lyrics are empty"))
                }

                try {
                    lyricsDao.insert(
                        com.drliki.MusicLi.data.database.LyricsEntity(
                            songId = song.id.toLong(),
                            content = rawLyricsToSave,
                            isSynced = !parsedLyrics.synced.isNullOrEmpty(),
                            source = encodeAttributionSource(
                                prefix = "remote",
                                providerId = parsedLyrics.providerId,
                                providerLabel = parsedLyrics.providerLabel,
                                attributionUrl = parsedLyrics.attributionUrl
                            )
                        )
                    )
                } catch (e: NumberFormatException) {
                    Timber.tag(TAG).w("Skipping DB update for non-numeric ID in fallback: ${song.id}")
                }

                lyricsCache.put(cacheKey, parsedLyrics)
                saveLocalLyricsJson(song, parsedLyrics)
                LogUtils.d(this@LyricsRepositoryImpl, "Fetched and cached remote lyrics (exact match) for: ${song.title}")

                Result.success(Pair(parsedLyrics, rawLyricsToSave))
            } else if (stored != null) {
                lyricsCache.put(cacheKey, stored.first)
                Result.success(stored)
            } else {
                LogUtils.d(this@LyricsRepositoryImpl, "No lyrics found remotely for: ${song.title}")
                Result.failure(NoLyricsFoundException())
            }
        } catch (e: Exception) {
            LogUtils.e(this@LyricsRepositoryImpl, e, "Error fetching lyrics from remote")
            when {
                e is HttpException && e.code() == 404 -> Result.failure(NoLyricsFoundException())
                e is SocketTimeoutException -> Result.failure(LyricsException(context.getString(R.string.lyrics_fetch_timeout), e))
                e is UnknownHostException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is IOException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is HttpException -> Result.failure(LyricsException(context.getString(R.string.lyrics_server_error, e.code()), e))
                else -> Result.failure(LyricsException(context.getString(R.string.failed_to_fetch_lyrics_from_remote), e))
            }
        }
    }

    override suspend fun searchRemote(song: Song): Result<Pair<String, List<LyricsSearchResult>>> = withContext(Dispatchers.IO) {
        try {
            if (!isExternalLyricsEnabled()) {
                return@withContext Result.failure(LyricsException(context.getString(R.string.lyrics_remote_disabled)))
            }

            LogUtils.d(this@LyricsRepositoryImpl, "Searching remote for lyrics for: ${song.title} by ${song.displayArtist}")

            val combinedQuery = "${song.title} ${song.displayArtist}"

            if (orchestrator != null) {
                val results = orchestrator.searchCandidates(song)
                return@withContext if (results.isNotEmpty()) {
                    Result.success(Pair(combinedQuery, results))
                } else {
                    Result.failure(NoLyricsFoundException(combinedQuery))
                }
            }

            val cleanTitle = song.title.trim()
            val cleanArtist = song.displayArtist.trim()

            val strategies = buildList {
                add(RemoteSearchStrategy("query+artist") {
                    lrcLibApiService.searchLyrics(query = combinedQuery, artistName = cleanArtist)
                })
                add(RemoteSearchStrategy("track+artist") {
                    lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                })
                
                val smartTitle = cleanTitleSmart(cleanTitle)
                if (smartTitle != cleanTitle && smartTitle.isNotBlank()) {
                    LogUtils.d(this@LyricsRepositoryImpl, "Adding smart search strategy for: '$smartTitle' (orig: '$cleanTitle')")
                    add(RemoteSearchStrategy("smart_track_only") {
                        lrcLibApiService.searchLyrics(trackName = smartTitle)
                    })
                }

                add(RemoteSearchStrategy("track_only") {
                    lrcLibApiService.searchLyrics(trackName = cleanTitle)
                })
                add(RemoteSearchStrategy("query_title_only") {
                    lrcLibApiService.searchLyrics(query = cleanTitle)
                })
            }

            val uniqueResults = runSearchStrategiesFast(strategies)

            if (uniqueResults.isNotEmpty()) {
                val rankedMatches = rankRemoteLyricsMatches(
                    song = song,
                    responses = uniqueResults,
                    mode = RemoteLyricsMatchMode.CANDIDATE
                )
                val results = rankedMatches.mapNotNull { match ->
                    val response = match.response
                    val rawLyrics = response.preferredLyricsContent() ?: return@mapNotNull null
                    val parsedLyrics = LyricsUtils.parseLyrics(rawLyrics).copy(areFromRemote = true)
                    if (!parsedLyrics.isValid()) {
                        LogUtils.w(this@LyricsRepositoryImpl, "Parsed lyrics are empty for: ${song.title}")
                        return@mapNotNull null
                    }
                    val hasSynced = response.hasSyncedContent
                    LogUtils.d(this@LyricsRepositoryImpl, "  Found: ${response.name} by ${response.artistName} (synced: $hasSynced)")
                    lrcLibResultToSearchResult(response, parsedLyrics, rawLyrics)
                }

                if (results.isNotEmpty()) {
                    val syncedCount = results.count { it.hasSyncedContent }
                    LogUtils.d(this@LyricsRepositoryImpl, "Found ${results.size} lyrics for: ${song.title} ($syncedCount with synced)")
                    Result.success(Pair(combinedQuery, results))
                } else {
                    LogUtils.d(this@LyricsRepositoryImpl, "No matching lyrics found for: ${song.title}")
                    Result.failure(NoLyricsFoundException(combinedQuery))
                }
            } else {
                LogUtils.d(this@LyricsRepositoryImpl, "No lyrics found remotely for: ${song.title}")
                Result.failure(NoLyricsFoundException(combinedQuery))
            }
        } catch (e: Exception) {
            LogUtils.e(this@LyricsRepositoryImpl, e, "Error searching remote for lyrics")
            when {
                e is SocketTimeoutException -> Result.failure(LyricsException(context.getString(R.string.lyrics_fetch_timeout), e))
                e is UnknownHostException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is IOException -> Result.failure(LyricsException(context.getString(R.string.lyrics_network_error), e))
                e is HttpException -> Result.failure(LyricsException(context.getString(R.string.lyrics_server_error, e.code()), e))
                else -> Result.failure(LyricsException(context.getString(R.string.failed_to_search_for_lyrics), e))
            }
        }
    }

    override suspend fun searchRemoteByQuery(title: String, artist: String?): Result<Pair<String, List<LyricsSearchResult>>> = withContext(Dispatchers.IO) {
        try {
            if (!isExternalLyricsEnabled()) {
                return@withContext Result.failure(LyricsException(context.getString(R.string.lyrics_remote_disabled)))
            }

            val cleanTitle = title.trim()
            val cleanArtist = artist?.trim()?.takeIf { it.isNotBlank() }
            val query = listOfNotNull(
                cleanTitle.takeIf { it.isNotBlank() },
                cleanArtist
            ).joinToString(" ")

            LogUtils.d(this@LyricsRepositoryImpl, "Manual lyrics search: title=$title, artist=$artist")

            if (orchestrator != null) {
                val results = orchestrator.searchByQuery(cleanTitle, cleanArtist)
                return@withContext if (results.isEmpty()) {
                    Result.failure(NoLyricsFoundException(query))
                } else {
                    Result.success(Pair(query, results))
                }
            }

            val strategies = buildList {
                add(RemoteSearchStrategy("manual_query") { lrcLibApiService.searchLyrics(query = query) })
                if (!cleanArtist.isNullOrBlank()) {
                    add(
                        RemoteSearchStrategy("manual_track+artist") {
                            lrcLibApiService.searchLyrics(trackName = cleanTitle, artistName = cleanArtist)
                        }
                    )
                }
            }

            val responses = runSearchStrategiesFast(strategies)

            if (responses.isEmpty()) {
                return@withContext Result.failure(NoLyricsFoundException(query))
            }

            val results = responses.mapNotNull { response ->
                val rawLyrics = response.preferredLyricsContent() ?: return@mapNotNull null
                val parsed = LyricsUtils.parseLyrics(rawLyrics).copy(areFromRemote = true)
                if (!parsed.isValid()) return@mapNotNull null

                lrcLibResultToSearchResult(response, parsed, rawLyrics)
            }.sortedByDescending { it.hasSyncedContent }

            if (results.isEmpty()) {
                Result.failure(NoLyricsFoundException(query))
            } else {
                Result.success(Pair(query, results))
            }
        } catch (e: Exception) {
            LogUtils.e(this@LyricsRepositoryImpl, e, "Manual search failed")
            Result.failure(LyricsException(context.getString(R.string.failed_to_search_for_lyrics), e)
            )
        }
    }

    override suspend fun updateLyrics(songId: String, lyricsContent: String): Unit = withContext(Dispatchers.IO) {
        LogUtils.d(this@LyricsRepositoryImpl, "Updating lyrics for songId: $songId")

        val parsedLyrics = LyricsUtils.parseLyrics(lyricsContent)
        if (!parsedLyrics.isValid()) {
            LogUtils.w(this@LyricsRepositoryImpl, "Attempted to save empty lyrics for songId: $songId")
            return@withContext
        }

        persistUpdatedLyrics(
            songId = songId,
            rawContent = lyricsContent,
            parsedLyrics = parsedLyrics,
            source = "manual"
        )
        LogUtils.d(this@LyricsRepositoryImpl, "Updated and cached lyrics for songId: $songId")
    }

    override suspend fun saveRemoteLyricsSelection(songId: String, result: LyricsSearchResult): Unit = withContext(Dispatchers.IO) {
        LogUtils.d(this@LyricsRepositoryImpl, "Saving selected remote lyrics for songId: $songId (${result.providerLabel})")
        val attributedLyrics = result.lyrics.withAttribution(
            providerId = result.providerId.name,
            providerLabel = result.providerLabel,
            attributionUrl = result.attributionUrl
        )
        if (!attributedLyrics.isValid()) {
            LogUtils.w(this@LyricsRepositoryImpl, "Attempted to save empty remote lyrics for songId: $songId")
            return@withContext
        }
        persistUpdatedLyrics(
            songId = songId,
            rawContent = result.rawLyrics,
            parsedLyrics = attributedLyrics,
            source = encodeAttributionSource(
                prefix = "manual",
                providerId = attributedLyrics.providerId,
                providerLabel = attributedLyrics.providerLabel,
                attributionUrl = attributedLyrics.attributionUrl
            )
        )
    }

    private suspend fun persistUpdatedLyrics(
        songId: String,
        rawContent: String,
        parsedLyrics: Lyrics,
        source: String
    ) {
        val numericSongId = songId.toLongOrNull()
        if (numericSongId != null) {
            lyricsDao.insert(
                com.drliki.MusicLi.data.database.LyricsEntity(
                    songId = numericSongId,
                    content = rawContent,
                    isSynced = parsedLyrics.synced?.isNotEmpty() == true,
                    source = source
                )
            )
            runCatching { musicDao?.updateLyrics(numericSongId, rawContent) }
                .onFailure { Timber.tag(TAG).w(it, "Failed updating songs table lyrics for songId=$numericSongId") }
        }

        val cacheKey = generateCacheKey(songId)
        lyricsCache.put(cacheKey, parsedLyrics)
        try {
            val safeFile = lyricsCacheFile(songId)
            if (safeFile?.exists() == true) safeFile.delete()
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed syncing JSON cache for updated lyrics songId=$songId")
        }
        saveLocalLyricsJson(Song.emptySong().copy(id = songId), parsedLyrics)
    }

    override suspend fun resetLyrics(songId: String): Unit = withContext(Dispatchers.IO) {
        LogUtils.d(this, "Resetting lyrics for songId: $songId")
        val cacheKey = generateCacheKey(songId)
        lyricsCache.remove(cacheKey)
        songId.toLongOrNull()?.let { numericSongId ->
            try {
                lyricsDao.deleteLyrics(numericSongId)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Error removing lyrics from lyricsDao for ID: $numericSongId")
            }
            try {
                musicDao?.resetLyrics(numericSongId)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Error clearing songs table lyrics for ID: $numericSongId")
            }
        }

        try {
            val safeFile = lyricsCacheFile(songId)
            if (safeFile?.exists() == true) safeFile.delete()
            val dir = lyricsDirectory()
            val legacyFile = dir?.let { File(it, "${songId}.json") }
            if (legacyFile != null && legacyFile.exists() && legacyFile.absolutePath != safeFile?.absolutePath) {
                legacyFile.delete()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Error deleting JSON cache: ${e.message}")
        }
    }

    override suspend fun resetAllLyrics(): Unit = withContext(Dispatchers.IO) {
        LogUtils.d(this, "Resetting all lyrics")
        lyricsCache.evictAll()
        lyricsDao.deleteAll()
        try {
            musicDao?.resetAllLyrics()
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Error clearing songs table lyrics")
        }

        clearDiskJsonCache()
    }

    override suspend fun clearCacheAfterRestore(): Unit = withContext(Dispatchers.IO) {
        lyricsCache.evictAll()
        clearDiskJsonCache()
    }

    private fun clearDiskJsonCache() {
        try {
            val lyricsDir = lyricsDirectory() ?: return
            if (lyricsDir.exists()) {
                lyricsDir.listFiles()?.forEach { it.delete() }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Error clearing JSON cache: ${e.message}")
        }
    }

    override suspend fun scanAndAssignLocalLrcFiles(
        songs: List<Song>,
        onProgress: suspend (current: Int, total: Int) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        LogUtils.d(this@LyricsRepositoryImpl, "Starting bulk scan for .lrc files for ${songs.size} songs")
        val updatedCount = AtomicInteger(0)
        val processedCount = AtomicInteger(0)
        val total = songs.size

        val idsWithPersistedLyrics = songs
            .mapNotNull { it.id.toLongOrNull() }
            .chunked(900)
            .flatMap { chunk -> lyricsDao.getSongIdsWithLyrics(chunk) }
            .toHashSet()

        val songsToScan = songs.filter { song ->
            val songId = song.id.toLongOrNull()
            song.lyrics.isNullOrBlank() && (songId == null || songId !in idsWithPersistedLyrics)
        }
        val skippedCount = total - songsToScan.size
        processedCount.addAndGet(skippedCount)
        
        LogUtils.d(this@LyricsRepositoryImpl, "Skipping $skippedCount songs that already have lyrics. Scanning ${songsToScan.size} songs.")
        
        onProgress(processedCount.get(), total)
        
        if (songsToScan.isEmpty()) {
            return@withContext 0
        }

        val semaphore = Semaphore(8)

        coroutineScope {
            songsToScan.map { song ->
                async {
                    semaphore.withPermit {
                        try {
                            val songFile = File(song.path)
                            val directory = songFile.parentFile
                            
                            if (directory != null && directory.exists()) {
                                var foundFile: File? = null
                                
                                for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                                    val exactMatch = File(directory, "${songFile.nameWithoutExtension}.$extension")
                                    if (exactMatch.exists() && exactMatch.canRead()) {
                                        foundFile = exactMatch
                                        break
                                    }
                                }
                                
                                if (foundFile == null) {
                                    val cleanArtist = song.displayArtist.replace(Regex("[^a-zA-Z0-9]"), "_")
                                    val cleanTitle = song.title.replace(Regex("[^a-zA-Z0-9]"), "_")
                                    for (extension in LyricsImportSecurity.supportedFileExtensions()) {
                                        val altMatch = File(directory, "${cleanArtist}_${cleanTitle}.$extension")
                                        if (altMatch.exists() && altMatch.canRead()) {
                                            foundFile = altMatch
                                            break
                                        }
                                    }
                                }
                                
                                if (foundFile != null) {
                                    val validated = readValidatedLocalLyrics(foundFile)
                                    if (validated != null) {
                                        try {
                                            lyricsDao.insert(
                                                 com.drliki.MusicLi.data.database.LyricsEntity(
                                                     songId = song.id.toLong(),
                                                     content = validated.sanitizedContent,
                                                     isSynced = validated.parsedLyrics.synced?.isNotEmpty() == true,
                                                     source = "local_file"
                                                 )
                                            )
                                            updatedCount.incrementAndGet()
                                            LogUtils.d(this@LyricsRepositoryImpl, "Auto-assigned lyrics from ${foundFile.name}")
                                        } catch (e: Exception) {
                                            Timber.tag(TAG).w(e, "Skipping DB update for ID in scanner: ${song.id}")
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            Timber.tag(TAG).w("Error scanning lyrics for ${song.title}: ${e.message}")
                        }
                        
                        val current = processedCount.incrementAndGet()
                        if (current % 20 == 0 || current == total) {
                            onProgress(current, total)
                        }
                    }
                }
            }.awaitAll()
        }
        
        LogUtils.d(this@LyricsRepositoryImpl, "Bulk scan complete. Updated ${updatedCount.get()} songs.")
        return@withContext updatedCount.get()
    }

    override fun clearCache() {
        LogUtils.d(this, "Clearing lyrics in-memory cache")
        lyricsCache.evictAll()
    }

    private fun generateCacheKey(songId: String): String = songId

    private fun createTempFileFromUri(uri: Uri): File? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0) cursor.getString(nameIndex) else "temp_audio"
                    } else "temp_audio"
                } ?: "temp_audio"

                val tempFile = File.createTempFile("lyrics_", "_$fileName", context.cacheDir)
                FileOutputStream(tempFile).use { output ->
                    inputStream.copyTo(output)
                }
                tempFile
            }
        } catch (e: Exception) {
            LogUtils.e(this, e, "Error creating temp file from URI")
            null
        }
    }

    private fun cleanTitleSmart(title: String): String {
        // 1. Remove leading digits/spaces/dots/hyphens (e.g., "01 ", "01. ", "01 - ")
        // \uFF0D is the fullwidth hyphen-minus character used in fullwidth/CJK text.
        var cleaned = title.replace(Regex("^[\\d\\s.\\-\\uFF0D]+"), "")

        // 2. Truncate at the first hyphen or opening bracket, including CJK brackets.
        val splitRegex = Regex("""[-\(\[\{\uFF08\uFF3B\uFF5B\u3010\u300E\u300C\u3014\u3008\u300A]""")
        cleaned = cleaned.split(splitRegex).firstOrNull() ?: cleaned

        return cleaned.trim()
    }

    private fun lrcLibResultToSearchResult(
        response: LrcLibResponse,
        lyrics: Lyrics,
        rawLyrics: String
    ): LyricsSearchResult = LyricsSearchResult(
        id = "LRCLIB:${response.id}",
        providerId = LyricsProviderId.LRCLIB,
        providerLabel = LyricsProviderId.LRCLIB.displayName,
        title = response.name,
        artistName = response.artistName,
        albumName = response.albumName,
        durationSec = response.duration.takeIf { it > 0.0 },
        hasSyncedContent = response.hasSyncedContent,
        hasWordSync = !response.lyricsfile.isNullOrBlank(),
        attributionUrl = LyricsProviderId.LRCLIB.attributionUrl,
        score = 0,
        lyrics = lyrics.withAttribution(
            providerId = LyricsProviderId.LRCLIB.name,
            providerLabel = LyricsProviderId.LRCLIB.displayName,
            attributionUrl = LyricsProviderId.LRCLIB.attributionUrl
        ),
        rawLyrics = rawLyrics,
    )

    private fun romanizeForMatch(text: String): String {
        return when {
            MultiLangRomanizer.isJapanese(text) -> MultiLangRomanizer.romanizeJapanese(text) ?: text
            MultiLangRomanizer.isChinese(text) -> MultiLangRomanizer.romanizeChinese(text) ?: text
            MultiLangRomanizer.isKorean(text) -> MultiLangRomanizer.romanizeKorean(text)
            MultiLangRomanizer.isIndic(text) -> MultiLangRomanizer.romanizeIndic(text)
            else -> text
        }
    }
}

data class LyricsSearchResult(
    val id: String,
    val providerId: LyricsProviderId,
    val providerLabel: String,
    val title: String,
    val artistName: String,
    val albumName: String,
    val durationSec: Double?,
    val hasSyncedContent: Boolean,
    val hasWordSync: Boolean = false,
    val attributionUrl: String? = null,
    val score: Int = 0,
    val lyrics: Lyrics,
    val rawLyrics: String,
)

data class NoLyricsFoundException(val query: String? = null) : Exception()

class LyricsException(message: String, cause: Throwable? = null) : Exception(message, cause)
