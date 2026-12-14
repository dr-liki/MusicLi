package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
enum class ScrollingTextScope(val storageKey: String) {
    OFF("off"),
    SMART("smart"),
    EVERYWHERE("everywhere");

    companion object {
        val default: ScrollingTextScope = SMART

        fun fromStorageKey(key: String?): ScrollingTextScope =
            entries.find { it.storageKey == key } ?: default
    }
}

@Immutable
enum class ScrollingTextSpeed(
    val storageKey: String,
    val velocityDp: Dp,
    val initialDelayMillis: Int
) {
    SLOW(
        storageKey = "slow",
        velocityDp = 20.dp,
        initialDelayMillis = 2400
    ),
    NORMAL(
        storageKey = "normal",
        velocityDp = 30.dp,
        initialDelayMillis = 1800
    ),
    FAST(
        storageKey = "fast",
        velocityDp = 45.dp,
        initialDelayMillis = 1200
    );

    companion object {
        val default: ScrollingTextSpeed = NORMAL

        fun fromStorageKey(key: String?): ScrollingTextSpeed =
            entries.find { it.storageKey == key } ?: default
    }
}

@Immutable
data class ScrollingTextConfig(
    val scope: ScrollingTextScope = ScrollingTextScope.default,
    val speed: ScrollingTextSpeed = ScrollingTextSpeed.default,
    val systemAnimatorsEnabled: Boolean = true
) {
    val isEnabled: Boolean
        get() = scope != ScrollingTextScope.OFF && systemAnimatorsEnabled
}
