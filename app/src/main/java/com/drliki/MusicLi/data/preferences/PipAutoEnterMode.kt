package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class PipAutoEnterMode(val storageKey: String) {
    VIDEO_ONLY("video_only"),
    VIDEO_AND_ART("video_and_art"),
    MANUAL_ONLY("manual_only");

    companion object {
        val default: PipAutoEnterMode = VIDEO_ONLY

        fun fromStorageKey(key: String?): PipAutoEnterMode =
            entries.find { it.storageKey == key } ?: default
    }
}
