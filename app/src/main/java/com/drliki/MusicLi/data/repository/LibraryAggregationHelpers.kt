package com.drliki.MusicLi.data.repository

import com.drliki.MusicLi.data.database.GenreArtworkRow
import com.drliki.MusicLi.data.database.YearSongRow
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.YearGroup
import com.drliki.MusicLi.utils.GenreParser

internal const val MAX_MOSAIC_ARTWORK_URIS = 9
private const val UNKNOWN_GENRE_KEY = "unknown"

private class MutableYearAccumulator(val year: Int) {
    var songCount: Int = 0
    val albumIds = HashSet<Long>()
    var totalDurationMs: Long = 0L
    val artworkUris = LinkedHashSet<String>()
}

/**
 * Aggregates raw song projection rows into sorted [YearGroup] entries.
 * All non-positive release years (`year <= 0`) are combined into a single undated bucket (`year = 0`).
 */
internal fun aggregateYearGroups(rows: List<YearSongRow>): List<YearGroup> {
    if (rows.isEmpty()) return emptyList()

    val buckets = HashMap<Int, MutableYearAccumulator>()
    rows.forEach { row ->
        val normalizedYear = if (row.year > 0) row.year else 0
        val bucket = buckets.getOrPut(normalizedYear) { MutableYearAccumulator(normalizedYear) }
        bucket.songCount++
        if (row.albumId > 0L) {
            bucket.albumIds.add(row.albumId)
        }
        bucket.totalDurationMs += row.duration.coerceAtLeast(0L)
        val artUri = row.albumArtUriString?.trim().orEmpty()
        if (artUri.isNotEmpty() && bucket.artworkUris.size < MAX_MOSAIC_ARTWORK_URIS) {
            bucket.artworkUris.add(artUri)
        }
    }

    val rawGroups = buckets.values.map { bucket ->
        YearGroup(
            year = bucket.year,
            songCount = bucket.songCount,
            albumCount = bucket.albumIds.size,
            totalDurationMs = bucket.totalDurationMs,
            artworkUris = bucket.artworkUris.toList()
        )
    }
    return sortYearGroups(rawGroups, SortOption.YearNewest)
}

/**
 * Sorts [years] according to [sortOption], keeping the undated (`year <= 0`) bucket last.
 */
internal fun sortYearGroups(
    years: List<YearGroup>,
    sortOption: SortOption
): List<YearGroup> {
    if (years.isEmpty()) return emptyList()
    val (unknown, known) = years.partition { it.isUnknownYear }
    val sortedKnown = when (sortOption) {
        SortOption.YearOldest -> known.sortedBy { it.year }
        SortOption.YearSongCountDesc -> known.sortedWith(
            compareByDescending<YearGroup> { it.songCount }
                .thenByDescending { it.year }
        )
        SortOption.YearSongCountAsc -> known.sortedWith(
            compareBy<YearGroup> { it.songCount }
                .thenByDescending { it.year }
        )
        else -> known.sortedByDescending { it.year }
    }
    return sortedKnown + unknown
}

/**
 * Maps each canonical genre key (including `"unknown"`) to up to [MAX_MOSAIC_ARTWORK_URIS]
 * deduplicated artwork URIs gathered from songs belonging to that genre.
 */
internal fun collectGenreArtworkMap(rows: List<GenreArtworkRow>): Map<String, List<String>> {
    if (rows.isEmpty()) return emptyMap()
    val result = HashMap<String, LinkedHashSet<String>>()
    rows.forEach { row ->
        val artUri = row.albumArtUriString?.trim().orEmpty()
        if (artUri.isEmpty()) return@forEach
        val splitNames = GenreParser.split(row.genre)
        if (splitNames.isEmpty()) {
            val bucket = result.getOrPut(UNKNOWN_GENRE_KEY) { LinkedHashSet() }
            if (bucket.size < MAX_MOSAIC_ARTWORK_URIS) {
                bucket.add(artUri)
            }
        } else {
            splitNames.forEach { name ->
                val key = GenreParser.key(name)
                val bucket = result.getOrPut(key) { LinkedHashSet() }
                if (bucket.size < MAX_MOSAIC_ARTWORK_URIS) {
                    bucket.add(artUri)
                }
            }
        }
    }
    return result.mapValues { (_, uris) -> uris.toList() }
}
