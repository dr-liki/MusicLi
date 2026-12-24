package com.drliki.MusicLi.data.explore

import androidx.media3.common.Player
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val EXPLORE_AUTO_PLAY_REMAINING_THRESHOLD = 2
internal const val EXPLORE_AUTO_PLAY_BATCH_SIZE = 10

/**
 * Pure decision helper so unit tests can verify exact Explore auto-play replenishment conditions.
 */
internal fun shouldReplenishExploreQueue(
    autoPlayEnabled: Boolean,
    queueSourceType: QueueSourceType,
    repeatMode: Int,
    queueIds: List<String>,
    currentSongId: String?,
): Boolean {
    if (!autoPlayEnabled) return false
    if (queueSourceType != QueueSourceType.EXPLORE) return false
    if (repeatMode == Player.REPEAT_MODE_ALL || repeatMode == Player.REPEAT_MODE_ONE) return false
    if (currentSongId.isNullOrBlank() || queueIds.isEmpty()) return false
    val currentIndex = queueIds.indexOf(currentSongId)
    if (currentIndex < 0) return false
    val remainingCount = (queueIds.lastIndex - currentIndex).coerceAtLeast(0)
    return remainingCount <= EXPLORE_AUTO_PLAY_REMAINING_THRESHOLD
}

/**
 * Coordinates automatic non-repeating Explore queue replenishment when an Explore queue nears
 * its end (`<= 2` tracks remaining) and `autoPlaySimilar` is enabled.
 */
@Singleton
class ExploreAutoPlayCoordinator @Inject constructor(
    private val recommendationEngine: ExploreRecommendationEngine,
    private val exploreRepository: ExploreRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val mutex = Mutex()
    @Volatile private var lastReplenishKey: String? = null

    suspend fun fetchNextBatchIfNeeded(
        queueId: String,
        queueSourceType: QueueSourceType,
        repeatMode: Int,
        queue: List<Song>,
        currentSong: Song?,
    ): List<Song> {
        val enabled = userPreferencesRepository.exploreAutoPlaySimilarFlow.first()
        val queueIds = queue.map { it.id }
        if (
            !shouldReplenishExploreQueue(
                autoPlayEnabled = enabled,
                queueSourceType = queueSourceType,
                repeatMode = repeatMode,
                queueIds = queueIds,
                currentSongId = currentSong?.id,
            )
        ) {
            return emptyList()
        }
        val seedSong = currentSong ?: return emptyList()
        val saavnSeedId = seedSong.id.removePrefix("saavn_")
        val key = "$queueId:${queue.lastOrNull()?.id}:$saavnSeedId:${queue.size}"
        return mutex.withLock {
            if (lastReplenishKey == key) return@withLock emptyList()
            lastReplenishKey = key
            val seedExplore = exploreRepository.resolveSong(saavnSeedId, includeLyrics = false).getOrNull()
                ?: ExploreSong(
                    id = saavnSeedId,
                    title = seedSong.title,
                    artist = seedSong.displayArtist,
                    albumArtist = seedSong.albumArtist ?: seedSong.displayArtist,
                    albumId = "",
                    albumName = seedSong.album,
                    year = seedSong.year,
                    releaseDate = null,
                    durationSeconds = (seedSong.duration / 1000L).toInt().coerceAtLeast(0),
                    language = null,
                    label = null,
                    copyright = null,
                    hasLyrics = false,
                    lyricsText = null,
                    artworkUrl = seedSong.albumArtUriString,
                    thumbnailUrl = seedSong.albumArtUriString,
                    streamUrlsByQuality = emptyMap(),
                    saavnUrl = null,
                )
            val activeSaavnIds = queueIds.map { it.removePrefix("saavn_") }.toSet()
            val recommended = recommendationEngine.getSimilarSongs(
                seed = seedExplore,
                activeQueueIds = activeSaavnIds,
                limit = EXPLORE_AUTO_PLAY_BATCH_SIZE,
            )
            if (recommended.isEmpty()) return@withLock emptyList()
            val kbps = userPreferencesRepository.exploreStreamQualityFlow.first()
            recommended.mapNotNull { rec ->
                val resolved = if (rec.selectStreamUrl(kbps) != null) {
                    rec
                } else {
                    exploreRepository.resolveSong(rec.id, includeLyrics = false).getOrDefault(rec)
                }
                resolved.takeIf { it.selectStreamUrl(kbps) != null }?.toPlayerSong(kbps)
            }
        }
    }
}
