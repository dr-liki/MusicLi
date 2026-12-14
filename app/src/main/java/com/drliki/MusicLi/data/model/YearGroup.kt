package com.drliki.MusicLi.data.model

import androidx.compose.runtime.Immutable

/**
 * Represents a release year group aggregated across songs in the library.
 * A [year] of `0` (or non-positive) collects songs without a valid release year tag.
 */
@Immutable
data class YearGroup(
    val year: Int,
    val songCount: Int,
    val albumCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val artworkUris: List<String> = emptyList(),
    val sampleSongIds: List<String> = emptyList()
) {
    val isUnknownYear: Boolean
        get() = year <= 0

    val decade: Int
        get() = if (year > 0) (year / 10) * 10 else -1
}
