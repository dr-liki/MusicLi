package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class NowPlayingLayout(val storageKey: String) {
    CLASSIC("classic"),
    EXPRESSIVE("expressive"),
    KINETIC("kinetic"),
    STUDIO_DOCK("studio_dock");

    companion object {
        val default: NowPlayingLayout = CLASSIC

        fun fromStorageKey(key: String?): NowPlayingLayout =
            entries.firstOrNull { it.storageKey == key } ?: default
    }
}
