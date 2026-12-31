package com.drliki.MusicLi.data.video

import android.content.Context
import android.util.Log
import com.drliki.MusicLi.BuildConfig
import com.drliki.MusicLi.data.database.SyncedVideoDao
import com.drliki.MusicLi.data.database.SyncedVideoEntity
import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import com.drliki.MusicLi.di.YouTubeOkHttpClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SyncedVideoRepo"
private const val CACHE_EXPIRY_MS = 3 * 60 * 60 * 1000L // 3 hours
private const val SPONSOR_CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days (Q5 A+B)
private const val OFFSET_PREFS_NAME = "synced_video_offsets"
private const val SPONSOR_CACHE_PREFS_NAME = "sponsorblock_cache"
private const val OVERRIDE_PREFS_NAME = "synced_video_overrides"
private const val META_PREFS_NAME = "synced_video_meta"
private const val KEY_MATCHER_VERSION = "matcher_version"
private const val CURRENT_MATCHER_VERSION = 2

internal data class SponsorBlockInfo(
    val introOffsetMs: Long = 0L,
    val midVideoSkips: List<Pair<Long, Long>> = emptyList(),
)

@Singleton
class SyncedVideoRepository @Inject constructor(
    private val streamExtractor: YouTubeStreamExtractor,
    private val syncedVideoDao: SyncedVideoDao,
    @YouTubeOkHttpClient private val http: OkHttpClient,
    @ApplicationContext private val appContext: Context,
) {
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val overrideMutex = Mutex()
    private val cache = ConcurrentHashMap<String, CachedVideoBundle>()
    private val memoryOverrides = ConcurrentHashMap<String, String>()
    private val memoryManualOffsets = ConcurrentHashMap<String, Long>()
    private val savedOffsets by lazy { appContext.getSharedPreferences(OFFSET_PREFS_NAME, Context.MODE_PRIVATE) }
    private val sponsorCache by lazy { appContext.getSharedPreferences(SPONSOR_CACHE_PREFS_NAME, Context.MODE_PRIVATE) }
    private val savedOverrides by lazy { appContext.getSharedPreferences(OVERRIDE_PREFS_NAME, Context.MODE_PRIVATE) }
    private val metaPrefs by lazy { appContext.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE) }

    init {
        repositoryScope.launch {
            // Re-evaluate old auto-matched (non-manual) rows once when matcher rules tighten (Q3-A).
            val storedMatcherVersion = metaPrefs.getInt(KEY_MATCHER_VERSION, 1)
            val entities = runCatching { syncedVideoDao.getAll() }.getOrDefault(emptyList())
            if (storedMatcherVersion < CURRENT_MATCHER_VERSION) {
                for (entity in entities) {
                    if (!entity.isManualOverride) {
                        runCatching { syncedVideoDao.deleteByKey(entity.songKey) }
                    } else {
                        memoryOverrides[entity.songKey] = entity.videoId
                        if (entity.manualOffsetMs != 0L) {
                            memoryManualOffsets[entity.songKey] = entity.manualOffsetMs
                        }
                    }
                }
                metaPrefs.edit().putInt(KEY_MATCHER_VERSION, CURRENT_MATCHER_VERSION).apply()
            } else {
                for (entity in entities) {
                    memoryOverrides[entity.songKey] = entity.videoId
                    if (entity.manualOffsetMs != 0L) {
                        memoryManualOffsets[entity.songKey] = entity.manualOffsetMs
                    }
                }
            }
            // Migrate any legacy SharedPreferences overrides to Room database
            runCatching {
                val legacyAll = savedOverrides.all
                for ((key, value) in legacyAll) {
                    val videoId = value as? String ?: continue
                    if (!memoryOverrides.containsKey(key)) {
                        memoryOverrides[key] = videoId
                        val parts = key.split("|")
                        val title = parts.getOrNull(0) ?: key
                        val artist = parts.getOrNull(1) ?: ""
                        syncedVideoDao.upsert(
                            SyncedVideoEntity(
                                songKey = key,
                                title = title,
                                artist = artist,
                                videoId = videoId,
                                isManualOverride = true,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                        )
                    }
                }
            }
        }
    }

    private data class CachedVideoBundle(
        val bundle: SyncedVideoStreamBundle,
        val expiresAtMs: Long,
    )

    fun invalidate(videoId: String?) {
        if (!videoId.isNullOrBlank()) {
            cache.entries.removeIf { (key, cached) -> key == videoId || cached.bundle.videoId == videoId }
        }
    }

    fun savedVideoOverride(title: String, artist: String): String? {
        val key = videoOverrideKey(title, artist)
        return memoryOverrides[key] ?: savedOverrides.getString(key, null)
    }

    suspend fun getSavedVideoEntity(title: String, artist: String): SyncedVideoEntity? = withContext(Dispatchers.IO) {
        val key = videoOverrideKey(title, artist)
        syncedVideoDao.getByKey(key)
    }

    suspend fun reloadFromDatabase() = withContext(Dispatchers.IO) {
        overrideMutex.withLock {
            val entities = runCatching { syncedVideoDao.getAll() }.getOrDefault(emptyList())
            memoryOverrides.clear()
            for (entity in entities) {
                memoryOverrides[entity.songKey] = entity.videoId
            }
            cache.clear()
            savedOverrides.edit().clear().apply()
        }
    }

    suspend fun saveVideoOverrideAndWait(
        title: String,
        artist: String,
        videoId: String,
        videoTitle: String? = null,
        videoChannel: String? = null,
        durationSeconds: Int? = null,
    ) = withContext(Dispatchers.IO) {
        val key = videoOverrideKey(title, artist)
        overrideMutex.withLock {
            memoryOverrides[key] = videoId
            savedOverrides.edit().putString(key, videoId).apply()
            invalidate(videoId)
            syncedVideoDao.upsert(
                SyncedVideoEntity(
                    songKey = key,
                    title = title,
                    artist = artist,
                    videoId = videoId,
                    videoTitle = videoTitle,
                    videoChannel = videoChannel,
                    durationSeconds = durationSeconds,
                    isManualOverride = true,
                    updatedAtMs = System.currentTimeMillis(),
                )
            )
        }
    }

    fun saveVideoOverride(
        title: String,
        artist: String,
        videoId: String,
        videoTitle: String? = null,
        videoChannel: String? = null,
        durationSeconds: Int? = null,
    ) {
        val key = videoOverrideKey(title, artist)
        memoryOverrides[key] = videoId
        savedOverrides.edit().putString(key, videoId).apply()
        invalidate(videoId)

        repositoryScope.launch {
            overrideMutex.withLock {
                syncedVideoDao.upsert(
                    SyncedVideoEntity(
                        songKey = key,
                        title = title,
                        artist = artist,
                        videoId = videoId,
                        videoTitle = videoTitle,
                        videoChannel = videoChannel,
                        durationSeconds = durationSeconds,
                        isManualOverride = true,
                        updatedAtMs = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    suspend fun clearVideoOverrideAndWait(title: String, artist: String) = withContext(Dispatchers.IO) {
        val key = videoOverrideKey(title, artist)
        overrideMutex.withLock {
            val old = memoryOverrides.remove(key) ?: savedOverrides.getString(key, null)
            savedOverrides.edit().remove(key).apply()
            invalidate(old)
            syncedVideoDao.deleteByKey(key)
        }
    }

    fun clearVideoOverride(title: String, artist: String) {
        val key = videoOverrideKey(title, artist)
        val old = memoryOverrides.remove(key) ?: savedOverrides.getString(key, null)
        savedOverrides.edit().remove(key).apply()
        invalidate(old)

        repositoryScope.launch {
            overrideMutex.withLock {
                syncedVideoDao.deleteByKey(key)
            }
        }
    }

    fun videoOverrideKey(title: String, artist: String): String =
        "${TextMatch.normalize(title)}|${TextMatch.normalize(artist)}"

    suspend fun getManualOffsetMs(trackTitle: String, trackArtist: String): Long {
        val key = videoOverrideKey(trackTitle, trackArtist)
        memoryManualOffsets[key]?.let { return it }
        val dbVal = withContext(Dispatchers.IO) {
            runCatching { syncedVideoDao.getByKey(key)?.manualOffsetMs }.getOrNull() ?: 0L
        }
        if (dbVal != 0L) memoryManualOffsets[key] = dbVal
        return dbVal
    }

    suspend fun saveManualOffsetMs(
        trackTitle: String,
        trackArtist: String,
        videoId: String,
        offsetMs: Long,
    ) = withContext(Dispatchers.IO) {
        val key = videoOverrideKey(trackTitle, trackArtist)
        val clamped = offsetMs.coerceIn(-30_000L, 30_000L)
        if (clamped == 0L) memoryManualOffsets.remove(key) else memoryManualOffsets[key] = clamped
        overrideMutex.withLock {
            val existing = syncedVideoDao.getByKey(key)
            val updated = (existing ?: SyncedVideoEntity(
                songKey = key,
                title = trackTitle,
                artist = trackArtist,
                videoId = videoId,
                isManualOverride = false,
            )).copy(
                manualOffsetMs = clamped,
                updatedAtMs = System.currentTimeMillis(),
            )
            syncedVideoDao.upsert(updated)
        }
        cache[videoId]?.let { cached ->
            cache[videoId] = cached.copy(bundle = cached.bundle.copy(manualOffsetMs = clamped))
        }
    }

    suspend fun prefetchVideo(
        trackTitle: String,
        trackArtist: String,
        genre: String? = null,
        expectedDurationMs: Long? = null,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        hideStillArtVideos: Boolean = true,
        sponsorBlockEnabled: Boolean = true,
        preferredClient: PreferredYouTubeClient = PreferredYouTubeClient.AUTOMATIC,
        allowSoftwareAv1: Boolean = false,
        albumName: String? = null,
    ) {
        if (YouTubeRateLimitGuard.shared.isInCooldown()) return
        if (trackTitle.isBlank()) return
        resolveVideo(
            trackTitle = trackTitle,
            trackArtist = trackArtist,
            genre = genre,
            expectedDurationMs = expectedDurationMs,
            rankingMode = rankingMode,
            hideStillArtVideos = hideStillArtVideos,
            sponsorBlockEnabled = sponsorBlockEnabled,
            preferredClient = preferredClient,
            allowSoftwareAv1 = allowSoftwareAv1,
            albumName = albumName,
        )
    }

    suspend fun resolveVideo(
        trackTitle: String,
        trackArtist: String,
        genre: String? = null,
        expectedDurationMs: Long? = null,
        selectedVideoId: String? = null,
        forceRefresh: Boolean = false,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        hideStillArtVideos: Boolean = true,
        ignoreAutoCache: Boolean = false,
        forceSabr: Boolean = false,
        sponsorBlockEnabled: Boolean = true,
        preferredClient: PreferredYouTubeClient = PreferredYouTubeClient.AUTOMATIC,
        allowSoftwareAv1: Boolean = false,
        albumName: String? = null,
    ): Result<SyncedVideoStreamBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val songKey = videoOverrideKey(trackTitle, trackArtist)
            val rawDbEntity = if (selectedVideoId.isNullOrBlank() && !forceRefresh) {
                syncedVideoDao.getByKey(songKey)
            } else null
            val storedManualOffsetMs = rawDbEntity?.manualOffsetMs ?: memoryManualOffsets[songKey] ?: 0L
            val staleAutoStillArt = rawDbEntity != null &&
                !rawDbEntity.isManualOverride &&
                hideStillArtVideos &&
                isStillArtOrAudioUpload(
                    title = rawDbEntity.videoTitle.orEmpty(),
                    channel = rawDbEntity.videoChannel.orEmpty(),
                )
            val staleAutoUnrelated = rawDbEntity != null &&
                !rawDbEntity.isManualOverride &&
                (rawDbEntity.videoTitle == null ||
                    isUnrelatedVideoUpload(
                        candidateTitle = rawDbEntity.videoTitle.orEmpty(),
                        candidateChannel = rawDbEntity.videoChannel.orEmpty(),
                        wantedTitle = trackTitle,
                    ) || !hasMinimumTitleTokenOverlap(rawDbEntity.videoTitle.orEmpty(), trackTitle))
            val staleAutoMatch = staleAutoStillArt || staleAutoUnrelated
            val dbEntity = if (rawDbEntity != null &&
                (rawDbEntity.isManualOverride || (!ignoreAutoCache && !staleAutoMatch))
            ) {
                rawDbEntity
            } else null

            val userOverride = selectedVideoId?.takeIf { it.isNotBlank() }
                ?: dbEntity?.videoId
                ?: if (!ignoreAutoCache && !staleAutoMatch) savedVideoOverride(trackTitle, trackArtist) else null
            val isManualSelection = !selectedVideoId.isNullOrBlank() || dbEntity?.isManualOverride == true

            var resolvedCandidate: RawVideoResult? = null
            val (targetVideoId, isDirectOmv) = if (!userOverride.isNullOrBlank()) {
                userOverride to !isManualSelection
            } else {
                val official = findOfficialVideoCandidate(
                    trackTitle = trackTitle,
                    trackArtist = trackArtist,
                    expectedDurationMs = expectedDurationMs,
                    rankingMode = rankingMode,
                    hideStillArtVideos = hideStillArtVideos,
                    albumName = albumName,
                )
                if (official != null) {
                    resolvedCandidate = official
                    official.videoId to true
                } else {
                    val fallback = findFallbackVideoCandidate(
                        trackTitle = trackTitle,
                        trackArtist = trackArtist,
                        genre = genre,
                        expectedDurationMs = expectedDurationMs,
                        rankingMode = rankingMode,
                        hideStillArtVideos = hideStillArtVideos,
                        albumName = albumName,
                    ) ?: throw IllegalStateException("No official video found for $trackTitle — $trackArtist")
                    resolvedCandidate = fallback
                    fallback.videoId to false
                }
            }

            if (forceRefresh) {
                YouTubeRateLimitGuard.shared.clearVideoFailure(targetVideoId)
                cache.remove(targetVideoId)
            } else {
                YouTubeRateLimitGuard.shared.getRecentFailureReason(targetVideoId)?.let { reason ->
                    throw YouTubeRateLimitedException(reason)
                }
            }

            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                cache[targetVideoId]?.let { cached ->
                    if (cached.expiresAtMs > now) {
                        persistAutoMatchIfNeeded(
                            dbEntity = dbEntity,
                            songKey = songKey,
                            trackTitle = trackTitle,
                            trackArtist = trackArtist,
                            targetVideoId = targetVideoId,
                            candidateTitle = resolvedCandidate?.title,
                            candidateChannel = resolvedCandidate?.channel,
                            nowMs = now,
                        )
                        val adjusted = cached.bundle.copy(
                            manualOffsetMs = storedManualOffsetMs,
                            introOffsetMs = if (sponsorBlockEnabled) cached.bundle.introOffsetMs else 0L,
                            midVideoSkipSegments = if (sponsorBlockEnabled) cached.bundle.midVideoSkipSegments else emptyList(),
                        )
                        return@runCatching adjusted
                    } else {
                        cache.remove(targetVideoId)
                    }
                }
            }

            val bundle = coroutineScope {
                // Bound SponsorBlock lookup independently so sluggish API responses never delay video playback.
                val sponsorDeferred = async {
                    if (!sponsorBlockEnabled) SponsorBlockInfo()
                    else withTimeoutOrNull(1_500L) { fetchSponsorBlockInfo(targetVideoId) } ?: SponsorBlockInfo()
                }
                val rawBundle = try {
                    streamExtractor.resolveVideoStreamBundle(
                        videoId = targetVideoId,
                        forceSabr = forceSabr,
                        preferredClient = preferredClient,
                        allowSoftwareAv1 = allowSoftwareAv1,
                    )
                } catch (err: Throwable) {
                    if (err is YouTubeRateLimitedException ||
                        err.message?.contains("429") == true ||
                        err.message?.contains("bot", ignoreCase = true) == true
                    ) {
                        YouTubeRateLimitGuard.shared.markVideoFailed(targetVideoId, err.message ?: "Rate limited")
                    }
                    throw err
                }
                val sponsor = sponsorDeferred.await()
                if (!isManualSelection && isGamingCategory(rawBundle.category)) {
                    throw IllegalStateException("No official video found for $trackTitle — $trackArtist")
                }
                rawBundle.copy(
                    introOffsetMs = sponsor.introOffsetMs,
                    manualOffsetMs = storedManualOffsetMs,
                    midVideoSkipSegments = sponsor.midVideoSkips,
                    isDirectOmv = isDirectOmv,
                )
            }

            // Persist auto-discovered video match only after stream extraction succeeds.
            persistAutoMatchIfNeeded(
                dbEntity = dbEntity,
                songKey = songKey,
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                targetVideoId = targetVideoId,
                candidateTitle = resolvedCandidate?.title,
                candidateChannel = resolvedCandidate?.channel,
                nowMs = now,
            )

            cache[targetVideoId] = CachedVideoBundle(
                bundle = bundle,
                expiresAtMs = now + CACHE_EXPIRY_MS,
            )
            bundle
        }.onFailure { error ->
            Log.w(TAG, "Failed to resolve video stream for $trackTitle: ${error.message}", error)
        }
    }

    suspend fun searchVideoCandidates(
        trackTitle: String,
        trackArtist: String,
        genre: String? = null,
        expectedDurationMs: Long? = null,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        hideStillArtVideos: Boolean = true,
    ): List<VideoSearchCandidate> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(trackTitle)
        val cleanArtist = trackArtist.takeUnless { it.equals("Unknown artist", ignoreCase = true) }.orEmpty()
        val queries = officialVideoSearchQueries(trackTitle, trackArtist, rankingMode)
        val found = linkedMapOf<String, RawVideoResult>()

        var lastSearchError: Throwable? = null
        for (query in queries) {
            val results = try {
                streamExtractor.searchVideosChecked(query, limit = 15)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                lastSearchError = error
                emptyList()
            }
            for (res in results) {
                if (res.videoId.isNotBlank()) found.putIfAbsent(res.videoId, res)
            }
        }
        if (found.isEmpty() && lastSearchError != null) {
            throw lastSearchError
        }

        val allScored = found.values.mapNotNull { candidate ->
            val score = scoreVideoCandidate(
                candidateTitle = candidate.title,
                candidateArtist = candidate.channel,
                candidateDurationSec = candidate.durationSeconds,
                wantedTitle = cleanTitle,
                wantedArtist = cleanArtist,
                expectedDurationMs = expectedDurationMs,
                rankingMode = rankingMode,
                is4kBadged = candidate.is4kBadged,
            )?.takeIf { it >= MIN_VIDEO_CANDIDATE_SCORE } ?: return@mapNotNull null

            candidate.toSearchCandidate(score)
        }

        val filteredOfficial = applyStillArtFilter(allScored, hideStillArtVideos)
        if (filteredOfficial.isNotEmpty()) {
            return@withContext filteredOfficial.sortedWith(
                compareByDescending<VideoSearchCandidate> { it.matchScore }
                    .thenBy { durationDistance(expectedDurationMs, it.durationSeconds) }
            ).take(25)
        }

        // Tier 2: Fallback YouTube search with metadata key terms & tags (including 4K, 8K)
        val fallbackQuery = fallbackVideoSearchQuery(cleanTitle, cleanArtist, genre, rankingMode)
        searchByCustomQuery(
            query = fallbackQuery,
            expectedDurationMs = expectedDurationMs,
            wantedTitle = cleanTitle,
            wantedArtist = cleanArtist,
            rankingMode = rankingMode,
            hideStillArtVideos = hideStillArtVideos,
        )
    }

    suspend fun searchByCustomQuery(
        query: String,
        expectedDurationMs: Long? = null,
        wantedTitle: String? = null,
        wantedArtist: String? = null,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        hideStillArtVideos: Boolean = true,
    ): List<VideoSearchCandidate> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val cacheKey = "${query.trim()}|${rankingMode.storageKey}|$hideStillArtVideos"
        YouTubeRateLimitGuard.shared.getCachedSearch(cacheKey, 25)?.let { cached ->
            return@withContext cached
        }
        var lastSearchError: Throwable? = null
        val results = try {
            streamExtractor.searchVideosChecked(query.trim(), limit = 25)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            lastSearchError = error
            emptyList()
        }
        if (results.isEmpty() && lastSearchError != null) {
            throw lastSearchError
        }

        val scored = results.filter { it.videoId.isNotBlank() }.map { candidate ->
            val score = if (!wantedTitle.isNullOrBlank()) {
                scoreVideoCandidate(
                    candidateTitle = candidate.title,
                    candidateArtist = candidate.channel,
                    candidateDurationSec = candidate.durationSeconds,
                    wantedTitle = wantedTitle,
                    wantedArtist = wantedArtist.orEmpty(),
                    expectedDurationMs = expectedDurationMs,
                    rankingMode = rankingMode,
                    is4kBadged = candidate.is4kBadged,
                ) ?: calculateRelaxedScore(
                    candidate = candidate,
                    wantedTitle = wantedTitle,
                    wantedArtist = wantedArtist.orEmpty(),
                    expectedDurationMs = expectedDurationMs,
                    rankingMode = rankingMode,
                )
            } else {
                calculateDurationScore(candidate.durationSeconds, expectedDurationMs, rankingMode, candidate)
            }

            candidate.toSearchCandidate(score)
        }
        applyStillArtFilter(scored, hideStillArtVideos).sortedWith(
            compareByDescending<VideoSearchCandidate> { it.matchScore }
                .thenBy { durationDistance(expectedDurationMs, it.durationSeconds) }
        ).take(25).also { finalList ->
            YouTubeRateLimitGuard.shared.putCachedSearch(cacheKey, 25, finalList)
        }
    }

    fun fallbackVideoSearchQuery(
        cleanTitle: String,
        cleanArtist: String,
        genre: String?,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        albumName: String? = null,
    ): String {
        val cleanAlbum = cleanAlbumHint(albumName, cleanTitle)
        val artistTerms = cleanArtist.replace(",", " ").replace(Regex("\\s+"), " ").trim()
        val g = genre?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }?.let { " $it" }.orEmpty()
        val modeHint = when (rankingMode) {
            SyncedVideoRankingMode.LYRICS_AND_VISUALIZER -> "official lyric video official visualizer"
            SyncedVideoRankingMode.UHD_4K_8K -> "4K 8K official video"
            else -> "full video official video song"
        }
        val albumPart = if (cleanAlbum.isNotBlank()) " $cleanAlbum" else ""
        return "$cleanTitle$albumPart $artistTerms$g $modeHint".trim()
    }

    private fun cleanAlbumHint(albumName: String?, cleanTitle: String): String {
        val raw = albumName?.trim().orEmpty()
        if (raw.isBlank() ||
            raw.equals("Unknown", ignoreCase = true) ||
            raw.equals("Unknown album", ignoreCase = true) ||
            raw.equals("Single", ignoreCase = true) ||
            TextMatch.normalize(raw) == TextMatch.normalize(cleanTitle)
        ) {
            return ""
        }
        return raw.replace(Regex("""[()\[\]]"""), " ").replace(Regex("\\s+"), " ").trim()
    }

    private fun RawVideoResult.toSearchCandidate(score: Int): VideoSearchCandidate {
        return VideoSearchCandidate(
            videoId = videoId,
            title = title,
            channel = channel,
            durationSeconds = durationSeconds,
            matchScore = score,
            thumbnailUrl = thumbnailUrl,
            is4kOr8k = hasUhdVideoTag(title, is4kBadged),
            isLyricsOrVisualizer = hasLyricOrVisualizerTag(title),
            isStillArtOrAudioTrack = isStillArtOrAudioUpload(
                title = title,
                channel = channel,
                descriptionSnippet = descriptionSnippet,
                hasSquareCoverThumbnail = hasSquareCoverThumbnail,
            ),
        )
    }

    private fun applyStillArtFilter(
        candidates: List<VideoSearchCandidate>,
        hideStillArtVideos: Boolean,
    ): List<VideoSearchCandidate> {
        if (!hideStillArtVideos) return candidates
        val realVideos = candidates.filterNot { it.isStillArtOrAudioTrack }
        return realVideos.ifEmpty { candidates }
    }

    private fun durationDistance(expectedMs: Long?, actualSec: Int?): Long {
        val expected = expectedMs?.takeIf { it > 0 }?.div(1_000L) ?: return Long.MAX_VALUE
        val actual = actualSec?.takeIf { it > 0 }?.toLong() ?: return Long.MAX_VALUE
        return kotlin.math.abs(expected - actual)
    }

    private fun calculateRelaxedScore(
        candidate: RawVideoResult,
        wantedTitle: String,
        wantedArtist: String,
        expectedDurationMs: Long?,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
    ): Int {
        var score = 100
        val lowerTitle = candidate.title.lowercase(java.util.Locale.ROOT)
        val lowerChannel = candidate.channel.lowercase(java.util.Locale.ROOT)
        val lowerWantedTitle = wantedTitle.lowercase(java.util.Locale.ROOT)
        val lowerWantedArtist = wantedArtist.lowercase(java.util.Locale.ROOT)

        if (lowerWantedTitle.isNotBlank() && lowerTitle.contains(lowerWantedTitle)) {
            score += 150
        }
        if (lowerWantedArtist.isNotBlank() && (lowerTitle.contains(lowerWantedArtist) || lowerChannel.contains(lowerWantedArtist))) {
            score += 80
        }
        if ("official music video" in lowerTitle || "official video" in lowerTitle) score += 70
        else if ("music video" in lowerTitle || "video song" in lowerTitle || "full video" in lowerTitle) score += 50
        else if ("official" in lowerTitle || "video" in lowerTitle) score += 30

        val isUhd = hasUhdVideoTag(candidate.title, candidate.is4kBadged)
        if (rankingMode == SyncedVideoRankingMode.UHD_4K_8K) {
            if (candidate.is4kBadged) score += 90
            if (isUhd) score += 80
        } else if (isUhd) {
            score += 20
        }

        // Penalize static cover-art / audio-only uploads so real music videos win fallback selection.
        if (isStillArtOrAudioUpload(
                title = candidate.title,
                channel = candidate.channel,
                descriptionSnippet = candidate.descriptionSnippet,
                hasSquareCoverThumbnail = candidate.hasSquareCoverThumbnail,
            )
        ) {
            score -= 110
        }
        if (lowerChannel.endsWith("- topic") || "topic" in lowerChannel) score -= 90
        if ("audio" in lowerTitle || "jukebox" in lowerTitle) score -= 60
        if ("lyric" in lowerTitle || "lyrics" in lowerTitle || "lyrical" in lowerTitle || "visualizer" in lowerTitle) {
            score += if (rankingMode == SyncedVideoRankingMode.LYRICS_AND_VISUALIZER) 60 else -50
        }
        if ("teaser" in lowerTitle || "trailer" in lowerTitle || "shorts" in lowerTitle) score -= 80

        if (expectedDurationMs != null && expectedDurationMs > 30_000L && candidate.durationSeconds != null) {
            val diffSec = kotlin.math.abs(expectedDurationMs / 1000L - candidate.durationSeconds)
            when (rankingMode) {
                SyncedVideoRankingMode.BEST_AUDIO_SYNC -> {
                    if (diffSec <= 4) score += 130
                    else if (diffSec <= 10) score += 80
                    else if (diffSec <= 20) score += 35
                    else if (diffSec > 35) score -= 90
                }
                else -> {
                    if (diffSec <= 5) score += 60
                    else if (diffSec <= 15) score += 30
                    else if (diffSec > 60) score -= 40
                }
            }
        }
        return score.coerceAtLeast(10)
    }

    private fun calculateDurationScore(
        actualSec: Int?,
        expectedDurationMs: Long?,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        candidate: RawVideoResult? = null,
    ): Int {
        var score = 100
        if (expectedDurationMs != null && expectedDurationMs > 0 && actualSec != null) {
            val diffSec = kotlin.math.abs(expectedDurationMs / 1000L - actualSec)
            when (rankingMode) {
                SyncedVideoRankingMode.BEST_AUDIO_SYNC -> {
                    if (diffSec <= 4) score += 120
                    else if (diffSec <= 12) score += 70
                    else if (diffSec > 40) score -= 60
                }
                else -> {
                    if (diffSec <= 5) score += 80
                    else if (diffSec <= 20) score += 40
                    else if (diffSec > 60) score -= 30
                }
            }
        }
        if (candidate != null && rankingMode == SyncedVideoRankingMode.UHD_4K_8K && hasUhdVideoTag(candidate.title, candidate.is4kBadged)) {
            score += 75
        }
        return score.coerceAtLeast(10)
    }

    private suspend fun findFallbackVideoCandidate(
        trackTitle: String,
        trackArtist: String,
        genre: String? = null,
        expectedDurationMs: Long? = null,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        hideStillArtVideos: Boolean = true,
        albumName: String? = null,
    ): RawVideoResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(trackTitle)
        val cleanArtist = trackArtist.takeUnless { it.equals("Unknown artist", ignoreCase = true) }.orEmpty()
        val cleanAlbum = cleanAlbumHint(albumName, cleanTitle)
        val query = fallbackVideoSearchQuery(cleanTitle, cleanArtist, genre, rankingMode, albumName)
        val results = streamExtractor.searchVideosChecked(query, limit = 15)

        val candidates = results.filter { cand ->
            if (cand.videoId.isBlank()) return@filter false
            if (isUnrelatedVideoUpload(cand.title, cand.channel, cleanTitle, cand.descriptionSnippet)) return@filter false
            if (!hasMinimumTitleTokenOverlap(cand.title, cleanTitle)) return@filter false
            val trusted = isTrustedMusicChannel(cand.channel, cleanArtist)
            if (!isAcceptableVideoDuration(cand.durationSeconds, expectedDurationMs, isOfficialOrTrusted = trusted)) {
                return@filter false
            }
            // Q1-A trust gate: never blindly auto-play an unverified uploader's clip.
            val lowerTitle = cand.title.lowercase(java.util.Locale.ROOT)
            val lowerDesc = cand.descriptionSnippet.lowercase(java.util.Locale.ROOT)
            val artistMentioned = cleanArtist.split(",", "&", "/")
                .map { TextMatch.normalize(it) }
                .filter { it.length >= 3 }
                .any { it in TextMatch.normalize(cand.title) || it in TextMatch.normalize(cand.channel) }
            val albumMatched = cleanAlbum.length >= 3 &&
                (TextMatch.normalize(cleanAlbum) in TextMatch.normalize(lowerTitle) ||
                    TextMatch.normalize(cleanAlbum) in TextMatch.normalize(lowerDesc))
            val closeDuration = expectedDurationMs == null || expectedDurationMs <= 30_000L ||
                cand.durationSeconds == null ||
                kotlin.math.abs(cand.durationSeconds - (expectedDurationMs / 1_000L)) <= 15L
            trusted || artistMentioned || (albumMatched && closeDuration)
        }
        if (candidates.isEmpty()) return@withContext null

        val realVideos = if (hideStillArtVideos) {
            candidates.filterNot {
                isStillArtOrAudioUpload(
                    title = it.title,
                    channel = it.channel,
                    descriptionSnippet = it.descriptionSnippet,
                    hasSquareCoverThumbnail = it.hasSquareCoverThumbnail,
                )
            }
        } else candidates
        // Only fall back to still-art / audio tracks if zero real videos exist at all.
        val pool = realVideos.ifEmpty { candidates }

        val scored = pool.map { track ->
            val score = scoreVideoCandidate(
                candidateTitle = track.title,
                candidateArtist = track.channel,
                candidateDurationSec = track.durationSeconds,
                wantedTitle = cleanTitle,
                wantedArtist = cleanArtist,
                expectedDurationMs = expectedDurationMs,
                rankingMode = rankingMode,
                is4kBadged = track.is4kBadged,
            ) ?: calculateRelaxedScore(track, cleanTitle, cleanArtist, expectedDurationMs, rankingMode)
            track to score
        }.sortedByDescending { it.second }

        if (rankingMode == SyncedVideoRankingMode.BALANCED_OMV) {
            val scoreMap = scored.toMap()
            val tiered = pickBestTieredVideoCandidate(
                candidates = scored.map { it.first },
                expectedDurationMs = expectedDurationMs,
                titleOf = { it.title },
                durationSecOf = { it.durationSeconds },
                is4kBadgedOf = { it.is4kBadged },
                baseScoreOf = { scoreMap[it] ?: 0 },
            )
            if (tiered != null) return@withContext tiered
        }

        scored.firstOrNull { it.second >= 180 }?.first
    }

    private suspend fun findOfficialVideoCandidate(
        trackTitle: String,
        trackArtist: String,
        expectedDurationMs: Long? = null,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        hideStillArtVideos: Boolean = true,
        albumName: String? = null,
    ): RawVideoResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(trackTitle)
        val cleanArtist = trackArtist.takeUnless { it.equals("Unknown artist", ignoreCase = true) }.orEmpty()
        val queries = officialVideoSearchQueries(trackTitle, trackArtist, rankingMode, albumName)

        if (rankingMode == SyncedVideoRankingMode.BALANCED_OMV) {
            val deduped = linkedMapOf<String, RawVideoResult>()
            var lastError: Throwable? = null
            coroutineScope {
                queries.map { query ->
                    async {
                        try {
                            streamExtractor.searchVideosChecked(query, limit = 15)
                        } catch (error: kotlinx.coroutines.CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            lastError = error
                            emptyList()
                        }
                    }
                }.awaitAll().forEach { list ->
                    list.forEach { res -> if (res.videoId.isNotBlank()) deduped.putIfAbsent(res.videoId, res) }
                }
            }
            if (deduped.isEmpty() && lastError != null) {
                throw lastError!!
            }

            val eligible = deduped.values.filter { candidate ->
                (!hideStillArtVideos || !isStillArtOrAudioUpload(
                    title = candidate.title,
                    channel = candidate.channel,
                    descriptionSnippet = candidate.descriptionSnippet,
                    hasSquareCoverThumbnail = candidate.hasSquareCoverThumbnail,
                )) &&
                    isSameSongVideo(
                        candidateTitle = candidate.title,
                        candidateChannel = candidate.channel,
                        candidateSeconds = candidate.durationSeconds,
                        songTitle = cleanTitle,
                        songArtist = cleanArtist,
                        songDurationMs = expectedDurationMs,
                    )
            }.mapNotNull { track ->
                val score = scoreVideoCandidate(
                    candidateTitle = track.title,
                    candidateArtist = track.channel,
                    candidateDurationSec = track.durationSeconds,
                    wantedTitle = cleanTitle,
                    wantedArtist = cleanArtist,
                    expectedDurationMs = expectedDurationMs,
                    rankingMode = rankingMode,
                    is4kBadged = track.is4kBadged,
                )?.takeIf { it >= MIN_VIDEO_CANDIDATE_SCORE } ?: return@mapNotNull null
                track to score
            }
            val scoreMap = eligible.toMap()
            val picked = pickBestTieredVideoCandidate(
                candidates = eligible.map { it.first },
                expectedDurationMs = expectedDurationMs,
                titleOf = { it.title },
                durationSecOf = { it.durationSeconds },
                is4kBadgedOf = { it.is4kBadged },
                baseScoreOf = { scoreMap[it] ?: 0 },
            )
            if (picked != null) {
                Log.i(TAG, "Found tiered official video for '$trackTitle': ${picked.videoId} (${picked.title})")
                return@withContext picked
            }
            return@withContext null
        }

        var lastSearchError: Throwable? = null
        for (query in queries) {
            val videoResults = try {
                streamExtractor.searchVideosChecked(query, limit = 15)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                lastSearchError = error
                emptyList()
            }

            val candidates = videoResults.filter { candidate ->
                candidate.videoId.isNotBlank() &&
                    (!hideStillArtVideos || !isStillArtOrAudioUpload(
                        title = candidate.title,
                        channel = candidate.channel,
                        descriptionSnippet = candidate.descriptionSnippet,
                        hasSquareCoverThumbnail = candidate.hasSquareCoverThumbnail,
                    )) &&
                    isSameSongVideo(
                        candidateTitle = candidate.title,
                        candidateChannel = candidate.channel,
                        candidateSeconds = candidate.durationSeconds,
                        songTitle = cleanTitle,
                        songArtist = cleanArtist,
                        songDurationMs = expectedDurationMs,
                    )
            }
            if (candidates.isEmpty()) continue

            val scored = candidates.mapNotNull { track ->
                val score = scoreVideoCandidate(
                    candidateTitle = track.title,
                    candidateArtist = track.channel,
                    candidateDurationSec = track.durationSeconds,
                    wantedTitle = cleanTitle,
                    wantedArtist = cleanArtist,
                    expectedDurationMs = expectedDurationMs,
                    rankingMode = rankingMode,
                    is4kBadged = track.is4kBadged,
                ) ?: return@mapNotNull null
                track to score
            }.sortedByDescending { it.second }

            val best = scored.firstOrNull { it.second >= MIN_VIDEO_CANDIDATE_SCORE }?.first
            if (best != null) {
                Log.i(TAG, "Found official video ($rankingMode) for '$trackTitle': ${best.videoId} (${best.title}) score=${scored.first().second}")
                return@withContext best
            }
        }
        if (lastSearchError != null) {
            throw lastSearchError
        }
        null
    }

    private suspend fun persistAutoMatchIfNeeded(
        dbEntity: SyncedVideoEntity?,
        songKey: String,
        trackTitle: String,
        trackArtist: String,
        targetVideoId: String,
        candidateTitle: String? = null,
        candidateChannel: String? = null,
        nowMs: Long,
    ) {
        if (dbEntity == null && targetVideoId.isNotBlank()) {
            overrideMutex.withLock {
                val existing = syncedVideoDao.getByKey(songKey)
                if (existing == null || !existing.isManualOverride) {
                    memoryOverrides[songKey] = targetVideoId
                    syncedVideoDao.upsert(
                        SyncedVideoEntity(
                            songKey = songKey,
                            title = trackTitle,
                            artist = trackArtist,
                            videoId = targetVideoId,
                            videoTitle = candidateTitle,
                            videoChannel = candidateChannel,
                            isManualOverride = false,
                            updatedAtMs = nowMs,
                        )
                    )
                }
            }
        }
    }

    internal suspend fun fetchSponsorBlockInfo(videoId: String): SponsorBlockInfo = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext SponsorBlockInfo()
        val now = System.currentTimeMillis()
        sponsorCache.getString(videoId, null)?.let { encoded ->
            decodeSponsorCache(encoded, now)?.let { return@withContext it }
        }
        val fetched = runCatching {
            val request = okhttp3.Request.Builder()
                .url("https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&category=music_offtopic")
                .header("User-Agent", "MusicLi/${BuildConfig.VERSION_NAME} (https://github.com/dr-liki/MusicLi)")
                .build()
            http.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@runCatching SponsorBlockInfo()
                }
                if (!response.isSuccessful) return@runCatching null
                val body = response.body?.string() ?: return@runCatching SponsorBlockInfo()
                parseSponsorBlockJson(body)
            }
        }.getOrNull()
        if (fetched != null) {
            sponsorCache.edit().putString(videoId, encodeSponsorCache(fetched, now)).apply()
            fetched
        } else {
            SponsorBlockInfo()
        }
    }

    suspend fun fetchIntroOffsetMs(videoId: String): Long = fetchSponsorBlockInfo(videoId).introOffsetMs

    private fun officialVideoSearchQueries(
        trackTitle: String,
        trackArtist: String,
        rankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
        albumName: String? = null,
    ): List<String> {
        val title = cleanTrackTitle(trackTitle)
        val cleanAlbum = cleanAlbumHint(albumName, title)
        val artist = trackArtist.takeUnless { it.equals("Unknown artist", ignoreCase = true) }
            ?.replace(",", " ")?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val albumQuery = if (cleanAlbum.isNotBlank()) "$title $cleanAlbum official video song" else null
        return buildList {
            if (albumQuery != null) add(albumQuery)
            when (rankingMode) {
                SyncedVideoRankingMode.LYRICS_AND_VISUALIZER -> {
                    add("$artist - $title Official Lyric Video")
                    add("$title $artist official visualizer")
                    add("$artist - $title Official Music Video")
                    add("$title $artist")
                }
                SyncedVideoRankingMode.UHD_4K_8K -> {
                    add("$artist - $title Official Music Video 4K")
                    add("$title $artist 4K 8K official video")
                    add("$artist - $title Official Music Video")
                    add("$title $artist")
                }
                else -> {
                    add("$artist - $title Official Music Video")
                    add("$title $artist full video song")
                    add("$title $artist")
                }
            }
        }.map(String::trim).filter(String::isNotBlank).distinct()
    }

    private fun cleanTrackTitle(title: String): String {
        return title
            .replace(Regex("""\s*\(feat\..*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(with.*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[(\[]\s*from\s+[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[feat\..*?\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*remaster(?:ed)?(?:\s*\d{4})?""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(official\s*(?:music\s*)?video\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[official\s*(?:music\s*)?video\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(official\s*audio\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[official\s*audio\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(visualizer\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[visualizer\]""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    internal companion object {
        internal fun parseSponsorBlockJson(body: String): SponsorBlockInfo {
            val array = runCatching { org.json.JSONArray(body) }.getOrNull() ?: return SponsorBlockInfo()
            var introOffsetMs = 0L
            val midSkips = mutableListOf<Pair<Long, Long>>()
            for (i in 0 until array.length()) {
                val seg = array.optJSONObject(i) ?: continue
                val actionType = seg.optString("actionType", "skip")
                if (actionType.isNotBlank() && !actionType.equals("skip", ignoreCase = true)) continue
                val segment = seg.optJSONArray("segment") ?: continue
                val startSec = segment.optDouble(0, -1.0)
                val endSec = segment.optDouble(1, -1.0)
                if (startSec < 0.0 || endSec <= startSec) continue
                val startMs = (startSec * 1_000.0).toLong()
                val endMs = (endSec * 1_000.0).toLong()
                if (startSec <= 4.0 && introOffsetMs == 0L) {
                    introOffsetMs = endMs
                } else {
                    midSkips += startMs to endMs
                }
            }
            return SponsorBlockInfo(
                introOffsetMs = introOffsetMs,
                midVideoSkips = midSkips.sortedBy { it.first },
            )
        }

        internal fun encodeSponsorCache(info: SponsorBlockInfo, savedAtMs: Long): String {
            val skips = info.midVideoSkips.joinToString(",") { "${it.first}:${it.second}" }
            return "$savedAtMs|${info.introOffsetMs}|$skips"
        }

        internal fun decodeSponsorCache(encoded: String, nowMs: Long): SponsorBlockInfo? {
            val parts = encoded.split('|')
            if (parts.size < 2) return null
            val savedAt = parts[0].toLongOrNull() ?: return null
            if (nowMs - savedAt !in 0L..SPONSOR_CACHE_TTL_MS) return null
            val introMs = parts[1].toLongOrNull() ?: 0L
            val skips = parts.getOrNull(2)
                ?.split(',')
                ?.filter { it.contains(':') }
                ?.mapNotNull { pair ->
                    val seg = pair.split(':')
                    val s = seg.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                    val e = seg.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                    if (e > s) s to e else null
                }
                .orEmpty()
            return SponsorBlockInfo(introOffsetMs = introMs, midVideoSkips = skips)
        }
    }
}
