package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class PlayNextMode(val storageKey: String) {
    AFTER_PLAYING("after_playing"),
    SEQUENTIAL("sequential"),
    TAP_OR_LONG_PRESS("tap_or_long_press");

    companion object {
        val default: PlayNextMode = AFTER_PLAYING

        fun fromStorageKey(key: String?): PlayNextMode =
            entries.find { it.storageKey == key } ?: default
    }
}
