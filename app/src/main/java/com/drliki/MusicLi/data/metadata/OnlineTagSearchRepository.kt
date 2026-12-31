package com.drliki.MusicLi.data.metadata

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.drliki.MusicLi.data.explore.JioSaavnApiClient
import com.drliki.MusicLi.data.explore.SaavnSongDto
import com.drliki.MusicLi.data.explore.decodeSaavnHtml
import com.drliki.MusicLi.data.media.CoverArtUpdate
import com.drliki.MusicLi.data.network.deezer.DeezerApiService
import com.drliki.MusicLi.data.network.deezer.DeezerTrack
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

@Singleton
class OnlineTagSearchRepository @Inject constructor(
    private val itunesApi: ItunesSearchApiService,
    private val jioSaavnApiClient: JioSaavnApiClient,
    private val deezerApi: DeezerApiService,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val okHttpClient: OkHttpClient,
) {
    suspend fun search(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
        selectedProvider: OnlineTagProvider? = null,
    ): OnlineTagSearchResult = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext OnlineTagSearchResult(emptyList())

        val targetProviders = if (selectedProvider != null) {
            listOf(selectedProvider)
        } else {
            OnlineTagProvider.entries
        }

        val errors = ConcurrentHashMap<OnlineTagProvider, String>()
        val results = supervisorScope {
            val jobs = targetProviders.map { provider ->
                provider to async {
                    try {
                        when (provider) {
                            OnlineTagProvider.ITUNES -> itunesApi.searchTracks(
                                query = cleanQuery,
                                expectedTitle = expectedTitle,
                                expectedArtist = expectedArtist,
                                expectedAlbum = expectedAlbum,
                                expectedDurationMs = expectedDurationMs,
                            )

                            OnlineTagProvider.JIOSAAVN -> searchJioSaavn(
                                query = cleanQuery,
                                expectedTitle = expectedTitle,
                                expectedArtist = expectedArtist,
                                expectedAlbum = expectedAlbum,
                                expectedDurationMs = expectedDurationMs,
                            )

                            OnlineTagProvider.DEEZER -> searchDeezer(
                                query = cleanQuery,
                                expectedTitle = expectedTitle,
                                expectedArtist = expectedArtist,
                                expectedAlbum = expectedAlbum,
                                expectedDurationMs = expectedDurationMs,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "Online tag search failed for ${provider.displayName}")
                        errors[provider] = e.message ?: "Lookup failed"
                        emptyList()
                    }
                }
            }
            jobs.flatMap { (_, deferred) -> deferred.await() }
        }

        OnlineTagSearchResult(
            candidates = deduplicateAndSort(results),
            providerErrors = errors.toMap(),
        )
    }

    /**
     * Downloads the cover art for [candidate] and scales oversized images down to at most 1200px
     * JPEG so embedded tags stay snappy across players and MediaStore.
     */
    suspend fun fetchCoverArt(candidate: OnlineTagCandidate): CoverArtUpdate? = withContext(Dispatchers.IO) {
        val urls = listOfNotNull(
            candidate.artworkUrl?.takeIf { it.isNotBlank() },
            candidate.artworkFallbackUrl?.takeIf { it.isNotBlank() },
            candidate.previewThumbUrl?.takeIf { it.isNotBlank() },
        ).distinct()

        for (url in urls) {
            val bytes = runCatching { downloadBytes(url) }.getOrNull() ?: continue
            val normalized = normalizeArtwork(bytes) ?: continue
            return@withContext normalized
        }
        null
    }

    /** Downloads and normalizes an arbitrary artwork URL (used by the visual cover/artist grid). */
    suspend fun fetchArtworkFromUrls(urls: List<String>): CoverArtUpdate? = withContext(Dispatchers.IO) {
        for (url in urls.filter { it.isNotBlank() }.distinct()) {
            val bytes = runCatching { downloadBytes(url) }.getOrNull() ?: continue
            val normalized = normalizeArtwork(bytes) ?: continue
            return@withContext normalized
        }
        null
    }

    private suspend fun searchJioSaavn(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
    ): List<OnlineTagCandidate> {
        val baseUrl = userPreferencesRepository.exploreApiBaseUrlFlow.first()
        val allowMirror = userPreferencesRepository.exploreAllowMirrorFallbackFlow.first()
        jioSaavnApiClient.setAllowMirrorFallback(allowMirror)
        val response = jioSaavnApiClient.searchSongs(
            baseUrl = baseUrl,
            query = query,
            page = 0,
            limit = 12,
        )
        return response.data?.results.orEmpty().mapIndexedNotNull { index, dto ->
            mapJioSaavnDto(dto, index, expectedTitle, expectedArtist, expectedAlbum, expectedDurationMs)
        }
    }

    private suspend fun searchDeezer(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
    ): List<OnlineTagCandidate> {
        val response = deezerApi.searchTracks(query = query, limit = 12)
        response.error?.let { err ->
            throw IOException(err.message ?: "Deezer error ${err.code}")
        }
        val directTracks = response.data.orEmpty()
        if (directTracks.isNotEmpty()) {
            return directTracks.mapNotNull {
                mapDeezerTrack(it, expectedTitle, expectedArtist, expectedAlbum, expectedDurationMs)
            }
        }
        // Deezer returns HTTP 200 with empty `data` and non-zero `total` in geo-restricted
        // regions (`open: false`, e.g. India). Fall back to public playlist tracks, which still
        // include full album/cover metadata.
        if (response.total > 0) {
            val fallbackCandidates = searchDeezerViaPlaylists(
                query = query,
                expectedTitle = expectedTitle,
                expectedArtist = expectedArtist,
                expectedAlbum = expectedAlbum,
                expectedDurationMs = expectedDurationMs,
            )
            if (fallbackCandidates.isNotEmpty()) {
                return fallbackCandidates
            }
            throw IOException("Unavailable in your region")
        }
        return emptyList()
    }

    private suspend fun searchDeezerViaPlaylists(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
    ): List<OnlineTagCandidate> = withTimeoutOrNull(DEEZER_PLAYLIST_FALLBACK_TIMEOUT_MS) {
        val playlistsResponse = deezerApi.searchPlaylists(
            query = query,
            limit = DEEZER_FALLBACK_PLAYLIST_LIMIT,
        )
        playlistsResponse.error?.let { err ->
            throw IOException(err.message ?: "Deezer error ${err.code}")
        }
        val playlists = playlistsResponse.data.orEmpty().take(DEEZER_FALLBACK_PLAYLIST_LIMIT)
        if (playlists.isEmpty()) return@withTimeoutOrNull emptyList()

        val tracksById = LinkedHashMap<Long, DeezerTrack>()
        supervisorScope {
            val deferred = playlists.map { playlist ->
                async {
                    try {
                        val tracksResp = deezerApi.getPlaylistTracks(
                            playlistId = playlist.id,
                            limit = DEEZER_FALLBACK_TRACKS_PER_PLAYLIST,
                        )
                        if (tracksResp.error != null) emptyList() else tracksResp.data.orEmpty()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }
            deferred.forEach { d ->
                d.await().forEach { track ->
                    if (track.id > 0L) tracksById.putIfAbsent(track.id, track)
                }
            }
        }
        tracksById.values
            .mapNotNull {
                mapDeezerTrack(it, expectedTitle, expectedArtist, expectedAlbum, expectedDurationMs)
            }
            .filter { it.matchScore >= DEEZER_FALLBACK_MIN_SCORE }
            .sortedByDescending { it.matchScore }
            .take(12)
    }.orEmpty()

    private fun mapDeezerTrack(
        track: DeezerTrack,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
    ): OnlineTagCandidate? {
        val title = track.title.trim().takeIf { it.isNotEmpty() } ?: return null
        val artist = track.artist?.name?.trim().orEmpty()
        val album = track.album?.title?.trim().orEmpty()
        val durationMs = track.durationSeconds.takeIf { it > 0 }?.let { it * 1000L }
        val hiResArt = track.album?.coverXl?.takeIf { it.isNotBlank() }
            ?: track.album?.coverBig?.takeIf { it.isNotBlank() }
        val fallbackArt = track.album?.coverBig?.takeIf { it.isNotBlank() }
        val thumbArt = track.album?.coverMedium?.takeIf { it.isNotBlank() } ?: fallbackArt ?: hiResArt
        val score = OnlineTagMatcher.computeScore(
            expectedTitle = expectedTitle,
            expectedArtist = expectedArtist,
            expectedAlbum = expectedAlbum,
            expectedDurationMs = expectedDurationMs,
            candidateTitle = title,
            candidateArtist = artist,
            candidateAlbum = album,
            candidateDurationMs = durationMs,
            hasArtwork = hiResArt != null,
            hasGenre = false,
            hasYear = false,
        )
        return OnlineTagCandidate(
            id = "deezer:${track.id}",
            provider = OnlineTagProvider.DEEZER,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = hiResArt,
            artworkFallbackUrl = fallbackArt,
            previewThumbUrl = thumbArt,
            matchScore = score,
        )
    }

    private fun downloadBytes(url: String): ByteArray? {
        repeat(2) { attempt ->
            try {
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        if (response.code in 500..599 && attempt == 0) {
                            return@repeat
                        }
                        return null
                    }
                    val bytes = response.body.bytes()
                    return bytes.takeIf { it.isNotEmpty() && it.size <= MAX_DOWNLOAD_BYTES }
                }
            } catch (_: Exception) {
                if (attempt == 1) return null
            }
        }
        return null
    }

    private fun normalizeArtwork(raw: ByteArray): CoverArtUpdate? {
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size)
        if (decoded == null) {
            val detectedMime = detectImageMimeType(raw) ?: return null
            return raw.takeIf { it.size <= 1_500_000 }?.let {
                CoverArtUpdate(bytes = it, mimeType = detectedMime)
            }
        }
        val maxDim = maxOf(decoded.width, decoded.height)
        val scaled = if (maxDim > MAX_ARTWORK_DIMENSION_PX) {
            val scale = MAX_ARTWORK_DIMENSION_PX.toFloat() / maxDim.toFloat()
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        return try {
            val jpegBytes = ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
            CoverArtUpdate(bytes = jpegBytes, mimeType = "image/jpeg")
        } finally {
            scaled.recycle()
        }
    }

    private fun detectImageMimeType(bytes: ByteArray): String? {
        if (bytes.size < 12) return null
        // JPEG
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        // PNG
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
            return "image/png"
        }
        // WebP ("RIFF....WEBP")
        if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        return null
    }

    companion object {
        private const val MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024
        private const val MAX_ARTWORK_DIMENSION_PX = 1200
        private const val JPEG_QUALITY = 90
        private const val DEEZER_FALLBACK_PLAYLIST_LIMIT = 3
        private const val DEEZER_FALLBACK_TRACKS_PER_PLAYLIST = 50
        private const val DEEZER_PLAYLIST_FALLBACK_TIMEOUT_MS = 5_000L
        private const val DEEZER_FALLBACK_MIN_SCORE = 48

        internal fun mapJioSaavnDto(
            dto: SaavnSongDto,
            index: Int,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationMs: Long?,
        ): OnlineTagCandidate? {
            val title = decodeSaavnHtml(dto.name).trim().takeIf { it.isNotEmpty() } ?: return null
            val primaryArtists = dto.artists?.primary.orEmpty()
                .mapNotNull { decodeSaavnHtml(it.name).trim().takeIf(String::isNotEmpty) }
            val fallbackArtists = dto.artists?.all.orEmpty()
                .filter { it.role.equals("primary_artists", ignoreCase = true) || it.role.equals("singer", ignoreCase = true) }
                .mapNotNull { decodeSaavnHtml(it.name).trim().takeIf(String::isNotEmpty) }
            val artist = (primaryArtists.ifEmpty { fallbackArtists })
                .distinct()
                .joinToString(", ")
                .ifBlank { "Unknown Artist" }

            val composers = dto.artists?.all.orEmpty()
                .filter { it.role.equals("music", ignoreCase = true) }
                .mapNotNull { decodeSaavnHtml(it.name).trim().takeIf(String::isNotEmpty) }
                .distinct()
                .joinToString(", ")

            val album = decodeSaavnHtml(dto.album?.name).trim()
            val language = OnlineTagMatcher.toTitleCase(decodeSaavnHtml(dto.language))
            val year = (dto.year ?: dto.releaseDate)
                ?.trim()
                ?.take(4)
                ?.toIntOrNull()
                ?.takeIf { it in 1000..2100 }
            val durationMs = dto.duration?.takeIf { it > 0.0 }?.let { (it * 1000.0).toLong() }

            val images = dto.image.orEmpty()
            val hiResArt = images.firstOrNull { it.quality?.contains("500") == true }?.url
                ?: images.lastOrNull()?.url
            val thumbArt = images.firstOrNull { it.quality?.contains("150") == true }?.url ?: hiResArt

            val score = OnlineTagMatcher.computeScore(
                expectedTitle = expectedTitle,
                expectedArtist = expectedArtist,
                expectedAlbum = expectedAlbum,
                expectedDurationMs = expectedDurationMs,
                candidateTitle = title,
                candidateArtist = artist,
                candidateAlbum = album,
                candidateDurationMs = durationMs,
                hasArtwork = !hiResArt.isNullOrBlank(),
                hasGenre = false,
                hasYear = year != null,
            )

            return OnlineTagCandidate(
                id = "saavn:${dto.id ?: "${title}_$index"}",
                provider = OnlineTagProvider.JIOSAAVN,
                title = title,
                artist = artist,
                album = album,
                composer = composers,
                genre = "", // Kept blank by default; language fills genre when toggle is ON.
                language = language,
                year = year,
                durationMs = durationMs,
                artworkUrl = hiResArt?.takeIf { it.isNotBlank() },
                previewThumbUrl = thumbArt?.takeIf { it.isNotBlank() },
                matchScore = score,
            )
        }

        internal fun deduplicateAndSort(candidates: List<OnlineTagCandidate>): List<OnlineTagCandidate> {
            val seen = LinkedHashMap<String, OnlineTagCandidate>()
            for (candidate in candidates.sortedByDescending { it.matchScore }) {
                val key = buildString {
                    append(candidate.provider.name)
                    append('|')
                    append(OnlineTagMatcher.normalize(candidate.title))
                    append('|')
                    append(OnlineTagMatcher.normalize(candidate.artist))
                    append('|')
                    append(OnlineTagMatcher.normalize(candidate.album))
                    append('|')
                    append(candidate.year ?: 0)
                }
                val existing = seen[key]
                if (existing == null || richness(candidate) > richness(existing)) {
                    seen[key] = candidate
                }
            }
            return seen.values.sortedWith(
                compareByDescending<OnlineTagCandidate> { it.matchScore }
                    .thenByDescending { richness(it) }
            )
        }

        private fun richness(c: OnlineTagCandidate): Int = min(
            10,
            (if (!c.artworkUrl.isNullOrBlank()) 2 else 0) +
                (if (c.genre.isNotBlank()) 2 else 0) +
                (if (!c.language.isNullOrBlank()) 1 else 0) +
                (if (c.year != null) 2 else 0) +
                (if (c.trackNumber != null) 1 else 0) +
                (if (c.albumArtist.isNotBlank()) 1 else 0) +
                (if (c.composer.isNotBlank()) 1 else 0)
        )
    }
}
