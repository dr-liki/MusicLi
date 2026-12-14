package com.drliki.MusicLi.data.model

import com.drliki.MusicLi.data.preferences.GenreCardStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class QueueKeyYearAndGenreStyleTest {

    @Test
    fun `QueueKey year produces year queue key and descriptor`() {
        assertEquals("year:1994", QueueKey.year(1994))
        assertEquals("year:0", QueueKey.year(0))

        val descriptor1994 = QueueKey.yearDescriptor(1994)
        assertEquals("year:1994", descriptor1994.queueId)
        assertEquals("1994", descriptor1994.title)
        assertEquals(QueueSourceType.YEAR, descriptor1994.sourceType)
        assertEquals("1994", descriptor1994.contextRef)

        val descriptorUnknown = QueueKey.yearDescriptor(0)
        assertEquals("Unknown Year", descriptorUnknown.title)
        assertEquals(QueueSourceType.YEAR, descriptorUnknown.sourceType)
    }

    @Test
    fun `GenreCardStyle round-trips storage keys and falls back to HYBRID_MOSAIC`() {
        assertEquals(GenreCardStyle.HYBRID_MOSAIC, GenreCardStyle.default)
        GenreCardStyle.entries.forEach { style ->
            assertEquals(style, GenreCardStyle.fromStorageKey(style.storageKey))
        }
        assertEquals(GenreCardStyle.HYBRID_MOSAIC, GenreCardStyle.fromStorageKey("invalid_key"))
        assertEquals(GenreCardStyle.HYBRID_MOSAIC, GenreCardStyle.fromStorageKey(null))
    }
}
