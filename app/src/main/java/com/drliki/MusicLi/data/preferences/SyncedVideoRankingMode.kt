package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class SyncedVideoRankingMode(val storageKey: String) {
    BALANCED_OMV("balanced_omv"),
    BEST_AUDIO_SYNC("best_audio_sync"),
    LYRICS_AND_VISUALIZER("lyrics_and_visualizer"),
    UHD_4K_8K("uhd_4k_8k");

    companion object {
        val default: SyncedVideoRankingMode = BALANCED_OMV

        fun fromStorageKey(key: String?): SyncedVideoRankingMode =
            entries.firstOrNull { it.storageKey == key } ?: default
    }
}
