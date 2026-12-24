package com.drliki.MusicLi.data.explore

import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import java.util.Collections
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Smart non-repeating recommendation chain for Explore "Start Radio" / Similar Songs & auto-queue.
 *
 * Adapted from `UranophileLab/Melodify-Android` (`RecommendationManager.kt`, MIT license):
 * 1. JioSaavn `getSongSuggestions(songId)`
 * 2. Primary artist's top songs (resolved by primary artist search)
 * 3. Search fallback (`"<artist> <language>"` -> `"<artist>"` -> `"<language> top songs"`)
 */
@Singleton
class ExploreRecommendationEngine @Inject constructor(
    private val api: JioSaavnApiClient,
    private val exploreRepository: ExploreRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val sessionRecommendedIds: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())

    fun clearSessionCache() {
        synchronized(sessionRecommendedIds) {
            sessionRecommendedIds.clear()
        }
    }

    suspend fun getSimilarSongs(
        seed: ExploreSong,
        activeQueueIds: Set<String> = emptySet(),
        recentHistoryIds: Set<String> = emptySet(),
        limit: Int = DEFAULT_LIMIT,
    ): List<ExploreSong> {
        val baseUrl = userPreferencesRepository.exploreApiBaseUrlFlow.first()
        val allowMirror = userPreferencesRepository.exploreAllowMirrorFallbackFlow.first()
        api.setAllowMirrorFallback(allowMirror)

        val excludedIds = buildSet {
            add(seed.id)
            addAll(activeQueueIds)
            addAll(recentHistoryIds.take(MAX_RECENT_HISTORY_EXCLUDE))
            synchronized(sessionRecommendedIds) {
                addAll(sessionRecommendedIds)
            }
        }

        // Step 1: Official suggestions endpoint
        val suggested = runCatching {
            api.getSongSuggestions(baseUrl, seed.id, limit = limit * 2)
                .data
                .orEmpty()
                .mapNotNull { exploreRepository.mapSongDto(it) }
        }.getOrDefault(emptyList())
        val step1 = filterUnique(suggested, excludedIds, limit)
        if (step1.isNotEmpty()) {
            rememberIds(step1)
            return step1
        }

        // Step 2: Primary artist top songs
        val primaryArtistName = seed.artist
            .split(',', '&')
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
        if (primaryArtistName != null) {
            val artistId = runCatching {
                api.searchArtists(baseUrl, primaryArtistName, page = 0, limit = 1)
                    .data?.results?.firstOrNull()?.id
            }.getOrNull()?.takeIf { it.isNotBlank() }

            if (artistId != null) {
                val artistSongs = runCatching {
                    api.getArtistById(baseUrl, artistId, songCount = limit * 2, albumCount = 0)
                        .data?.topSongs.orEmpty()
                        .mapNotNull { exploreRepository.mapSongDto(it) }
                }.getOrDefault(emptyList())
                val step2 = filterUnique(artistSongs, excludedIds, limit)
                if (step2.isNotEmpty()) {
                    rememberIds(step2)
                    return step2
                }
            }
        }

        // Step 3: Search fallback
        val lang = seed.language?.trim()?.takeIf { it.isNotBlank() }
        val fallbackQuery = when {
            primaryArtistName != null && lang != null -> "$primaryArtistName $lang"
            primaryArtistName != null -> primaryArtistName
            lang != null -> "$lang top songs"
            else -> seed.title
        }
        val searched = runCatching {
            api.searchSongs(baseUrl, fallbackQuery, page = 0, limit = limit * 2)
                .data?.results.orEmpty()
                .mapNotNull { exploreRepository.mapSongDto(it) }
        }.getOrDefault(emptyList())
        val step3 = filterUnique(searched, excludedIds, limit)
        rememberIds(step3)
        return step3
    }

    private fun rememberIds(songs: List<ExploreSong>) {
        synchronized(sessionRecommendedIds) {
            songs.forEach { song ->
                sessionRecommendedIds.add(song.id)
                if (sessionRecommendedIds.size > MAX_SESSION_CACHE_SIZE) {
                    val iter = sessionRecommendedIds.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
            }
        }
    }

    companion object {
        private const val DEFAULT_LIMIT = 20
        private const val MAX_RECENT_HISTORY_EXCLUDE = 30
        private const val MAX_SESSION_CACHE_SIZE = 100

        /**
         * Removes excluded IDs, duplicate IDs, and duplicate `normalizedTitle|primaryArtist` pairs
         * (filtering out remastered/re-release copies).
         */
        internal fun filterUnique(
            candidates: List<ExploreSong>,
            excludedIds: Set<String>,
            limit: Int,
        ): List<ExploreSong> {
            val out = ArrayList<ExploreSong>(minOf(candidates.size, limit))
            val seenTrackKeys = HashSet<String>()
            val seenIds = HashSet<String>()

            for (song in candidates) {
                if (song.id.isBlank() || song.id in excludedIds || !seenIds.add(song.id)) continue
                val primaryArtist = song.artist.split(',', '&').firstOrNull().orEmpty()
                    .trim().lowercase(Locale.ROOT)
                val normTitle = song.title
                    .replace(Regex("""\s*[\(\[](?:from|remaster|deluxe|bonus|radio|edit)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
                    .trim().lowercase(Locale.ROOT)
                val trackKey = "$normTitle|$primaryArtist"
                if (!seenTrackKeys.add(trackKey)) continue
                out += song
                if (out.size >= limit) break
            }
            return out
        }
    }
}
