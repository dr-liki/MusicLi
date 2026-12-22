package com.drliki.MusicLi.data.metadata

import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight client for Apple's public iTunes Search API (no API key required).
 */
@Singleton
class ItunesSearchApiService @Inject constructor(
    baseClient: OkHttpClient,
) {
    private val client = baseClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .build()
            )
        }
        .build()

    fun searchTracks(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
        country: String = defaultCountryCode(),
        limit: Int = DEFAULT_LIMIT,
    ): List<OnlineTagCandidate> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()

        val url = SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("term", cleanQuery)
            .addQueryParameter("media", "music")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("country", country)
            .build()

        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("iTunes returned HTTP ${response.code}")
            }
            val body = response.body.string()
            return parseSearchResponse(
                json = JSONObject(body),
                expectedTitle = expectedTitle,
                expectedArtist = expectedArtist,
                expectedAlbum = expectedAlbum,
                expectedDurationMs = expectedDurationMs,
            )
        }
    }

    companion object {
        private const val SEARCH_URL = "https://itunes.apple.com/search"
        private const val DEFAULT_LIMIT = 15
        private val ARTWORK_SIZE_REGEX = Regex("""/\d+x\d+(?:bb)?(?=\.(?:jpg|jpeg|png|webp)$)""", RegexOption.IGNORE_CASE)

        fun defaultCountryCode(): String =
            Locale.getDefault().country
                ?.uppercase(Locale.ROOT)
                ?.takeIf { it.length == 2 && it.all(Char::isLetter) }
                ?: "US"

        fun upscaleArtworkUrl(rawUrl: String?, targetSize: Int = 1000): String? {
            val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (!ARTWORK_SIZE_REGEX.containsMatchIn(trimmed)) return trimmed
            return ARTWORK_SIZE_REGEX.replace(trimmed, "/${targetSize}x${targetSize}bb")
        }

        internal fun parseSearchResponse(
            json: JSONObject,
            expectedTitle: String,
            expectedArtist: String,
            expectedAlbum: String?,
            expectedDurationMs: Long?,
        ): List<OnlineTagCandidate> {
            val results = json.optJSONArray("results") ?: JSONArray()
            return (0 until results.length()).mapNotNull { index ->
                val item = results.optJSONObject(index) ?: return@mapNotNull null
                val title = item.optString("trackName").trim().takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val artist = item.optString("artistName").trim().takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val trackId = item.optLong("trackId", 0L).takeIf { it > 0L }?.toString()
                    ?: "${title}_${artist}_$index"
                val album = item.optString("collectionName").trim()
                val albumArtist = item.optString("collectionArtistName").trim()
                val genre = item.optString("primaryGenreName").trim()
                val year = item.optString("releaseDate")
                    .take(4)
                    .toIntOrNull()
                    ?.takeIf { it in 1000..2100 }
                val trackNumber = item.optInt("trackNumber", 0).takeIf { it > 0 }
                val discNumber = item.optInt("discNumber", 0).takeIf { it > 0 }
                val durationMs = item.optLong("trackTimeMillis", 0L).takeIf { it > 0L }
                val rawThumb = item.optString("artworkUrl100").trim()
                    .ifEmpty { item.optString("artworkUrl60").trim() }
                    .takeIf { it.isNotEmpty() }
                val hiResArt = upscaleArtworkUrl(rawThumb, 1000)
                val fallbackArt = upscaleArtworkUrl(rawThumb, 600)
                val thumbArt = upscaleArtworkUrl(rawThumb, 250) ?: rawThumb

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
                    hasGenre = genre.isNotEmpty(),
                    hasYear = year != null,
                )

                OnlineTagCandidate(
                    id = "itunes:$trackId",
                    provider = OnlineTagProvider.ITUNES,
                    title = title,
                    artist = artist,
                    album = album,
                    albumArtist = albumArtist,
                    genre = genre,
                    year = year,
                    trackNumber = trackNumber,
                    discNumber = discNumber,
                    durationMs = durationMs,
                    artworkUrl = hiResArt,
                    artworkFallbackUrl = fallbackArt,
                    previewThumbUrl = thumbArt,
                    matchScore = score,
                )
            }.sortedByDescending { it.matchScore }
        }
    }
}
