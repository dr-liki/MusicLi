package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class HomePlayQueueDisplayMode(val storageKey: String) {
    COMPACT_SQUARE("compact_square"),
    CARD("card"),
    M3_MULTI_BROWSE("m3_multi_browse"),
    M3_HERO("m3_hero"),
    PICK_CARDS("pick_cards"),
    CARD_CLASSIC("card_classic"),
    UNCONTAINED("uncontained"),
    LIST("list");

    companion object {
        val default: HomePlayQueueDisplayMode = COMPACT_SQUARE

        fun fromStorageKey(key: String?): HomePlayQueueDisplayMode =
            entries.firstOrNull { it.storageKey == key } ?: default
    }
}
