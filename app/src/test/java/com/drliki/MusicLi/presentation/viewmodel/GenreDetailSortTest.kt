package com.drliki.MusicLi.presentation.viewmodel

import com.drliki.MusicLi.data.model.Song
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GenreDetailSortTest {

    private fun song(
        id: String,
        title: String,
        year: Int = 0,
        durationMs: Long = 0L,
        dateAdded: Long = 0L,
        dateModified: Long = 0L,
    ) = Song.emptySong().copy(
        id = id,
        title = title,
        artist = "Artist $id",
        year = year,
        duration = durationMs,
        dateAdded = dateAdded,
        dateModified = dateModified,
    )

    @Test
    fun `defaultAscending flips date and year sorts to newest first`() {
        assertFalse(SortOption.DATE_ADDED.defaultAscending())
        assertFalse(SortOption.DATE_MODIFIED.defaultAscending())
        assertFalse(SortOption.YEAR.defaultAscending())
        assertTrue(SortOption.ARTIST.defaultAscending())
        assertTrue(SortOption.ALBUM.defaultAscending())
        assertTrue(SortOption.TITLE.defaultAscending())
        assertTrue(SortOption.DURATION.defaultAscending())
    }

    @Test
    fun `sortFlatSongs handles year with unknown values last and duration order`() {
        val sUnknown = song("u", "Alpha", year = 0, durationMs = 200_000L)
        val s1999 = song("a", "Classic", year = 1999, durationMs = 120_000L)
        val s2024 = song("b", "Recent", year = 2024, durationMs = 300_000L)
        val list = listOf(sUnknown, s1999, s2024)

        assertEquals(listOf("b", "a", "u"), sortFlatSongs(list, SortOption.YEAR, isAscending = false).map { it.id })
        assertEquals(listOf("a", "b", "u"), sortFlatSongs(list, SortOption.YEAR, isAscending = true).map { it.id })
        assertEquals(listOf("a", "u", "b"), sortFlatSongs(list, SortOption.DURATION, isAscending = true).map { it.id })
        assertEquals(listOf("b", "u", "a"), sortFlatSongs(list, SortOption.DURATION, isAscending = false).map { it.id })
    }

    @Test
    fun `formatSortMetadataBadge returns compact hints for flat metadata sorts`() {
        val track = song("1", "Track", year = 2023, durationMs = 215_000L, dateAdded = 1_700_000_000L, dateModified = 1_700_000_000L)
        assertEquals("2023", formatSortMetadataBadge(track, SortOption.YEAR))
        assertEquals("3:35", formatSortMetadataBadge(track, SortOption.DURATION))
        assertNull(formatSortMetadataBadge(track, SortOption.TITLE))
        assertNull(formatSortMetadataBadge(track, SortOption.ARTIST))
        assertTrue(!formatSortMetadataBadge(track, SortOption.DATE_ADDED).isNullOrBlank())
        assertTrue(!formatSortMetadataBadge(track, SortOption.DATE_MODIFIED).isNullOrBlank())
    }
}
