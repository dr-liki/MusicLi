package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class GenreCardStyle(val storageKey: String) {
    HYBRID_MOSAIC("hybrid_mosaic"),
    TONAL_MOSAIC("tonal_mosaic"),
    CLASSIC_ILLUSTRATED("classic_illustrated");

    companion object {
        val default: GenreCardStyle = HYBRID_MOSAIC

        fun fromStorageKey(key: String?): GenreCardStyle =
            entries.find { it.storageKey == key } ?: default
    }
}
