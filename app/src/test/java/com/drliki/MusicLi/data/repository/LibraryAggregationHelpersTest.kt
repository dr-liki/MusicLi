package com.drliki.MusicLi.data.repository

import com.drliki.MusicLi.data.database.GenreArtworkRow
import com.drliki.MusicLi.data.database.YearSongRow
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.YearGroup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LibraryAggregationHelpersTest {

    @Test
    fun `aggregateYearGroups folds non-positive years into unknown bucket last and caps deduplicated artwork at 9`() {
        val rows = buildList {
            for (i in 1..12) {
                add(
                    YearSongRow(
                        id = i.toLong(),
                        year = 1994,
                        albumId = (i % 4).toLong() + 1L,
                        duration = 1000L,
                        albumArtUriString = "art://1994/${i % 10}"
                    )
                )
            }
            add(YearSongRow(id = 100L, year = 0, albumId = 50L, duration = 2000L, albumArtUriString = null))
            add(YearSongRow(id = 101L, year = -1, albumId = 51L, duration = 3000L, albumArtUriString = "art://unknown/1"))
            add(YearSongRow(id = 102L, year = 2024, albumId = 60L, duration = 4000L, albumArtUriString = "art://2024/1"))
        }

        val groups = aggregateYearGroups(rows)

        assertEquals(listOf(2024, 1994, 0), groups.map { it.year })
        val group1994 = groups.first { it.year == 1994 }
        assertEquals(12, group1994.songCount)
        assertEquals(4, group1994.albumCount)
        assertEquals(12_000L, group1994.totalDurationMs)
        assertEquals(MAX_MOSAIC_ARTWORK_URIS, group1994.artworkUris.size)

        val unknownGroup = groups.last()
        assertEquals(0, unknownGroup.year)
        assertEquals(2, unknownGroup.songCount)
        assertEquals(5_000L, unknownGroup.totalDurationMs)
        assertEquals(listOf("art://unknown/1"), unknownGroup.artworkUris)
    }

    @Test
    fun `sortYearGroups keeps unknown year last across all sort options`() {
        val groups = listOf(
            YearGroup(year = 0, songCount = 50),
            YearGroup(year = 1991, songCount = 20),
            YearGroup(year = 2022, songCount = 5),
            YearGroup(year = 2005, songCount = 12)
        )

        assertEquals(listOf(2022, 2005, 1991, 0), sortYearGroups(groups, SortOption.YearNewest).map { it.year })
        assertEquals(listOf(1991, 2005, 2022, 0), sortYearGroups(groups, SortOption.YearOldest).map { it.year })
        assertEquals(listOf(1991, 2005, 2022, 0), sortYearGroups(groups, SortOption.YearSongCountDesc).map { it.year })
        assertEquals(listOf(2022, 2005, 1991, 0), sortYearGroups(groups, SortOption.YearSongCountAsc).map { it.year })
    }

    @Test
    fun `collectGenreArtworkMap deduplicates multi-genre artwork and ignores blank URIs`() {
        val rows = listOf(
            GenreArtworkRow("Rock; Pop", "art://shared"),
            GenreArtworkRow("Rock", "art://shared"),
            GenreArtworkRow("Rock", "  "),
            GenreArtworkRow("Rock", null),
            GenreArtworkRow(null, "art://untagged")
        )

        val map = collectGenreArtworkMap(rows)

        assertEquals(listOf("art://shared"), map["rock"])
        assertEquals(listOf("art://shared"), map["pop"])
        assertEquals(listOf("art://untagged"), map["unknown"])
    }
}
