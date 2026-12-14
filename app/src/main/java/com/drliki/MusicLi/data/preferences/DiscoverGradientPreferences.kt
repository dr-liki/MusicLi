package com.drliki.MusicLi.data.preferences

import androidx.compose.runtime.Immutable

@Immutable
enum class DiscoverGradientStrength(
    val storageKey: String,
    val topCoverageFraction: Float,
    val topMaxAlpha: Float,
    val topMidAlpha: Float,
    val topSoftAlpha: Float,
    val bottomCoverageFraction: Float,
    val bottomSoftAlpha: Float,
    val bottomMidAlpha: Float,
    val bottomStrongAlpha: Float,
    val bottomPhoneEndAlpha: Float,
    val bottomTabletEndAlpha: Float
) {
    SUBTLE(
        storageKey = "subtle",
        topCoverageFraction = 0.24f,
        topMaxAlpha = 0.45f,
        topMidAlpha = 0.28f,
        topSoftAlpha = 0.12f,
        bottomCoverageFraction = 0.42f,
        bottomSoftAlpha = 0.20f,
        bottomMidAlpha = 0.48f,
        bottomStrongAlpha = 0.68f,
        bottomPhoneEndAlpha = 0.80f,
        bottomTabletEndAlpha = 0.78f
    ),
    STANDARD(
        storageKey = "standard",
        topCoverageFraction = 0.30f,
        topMaxAlpha = 0.70f,
        topMidAlpha = 0.45f,
        topSoftAlpha = 0.18f,
        bottomCoverageFraction = 0.50f,
        bottomSoftAlpha = 0.30f,
        bottomMidAlpha = 0.70f,
        bottomStrongAlpha = 0.90f,
        bottomPhoneEndAlpha = 1.0f,
        bottomTabletEndAlpha = 0.95f
    ),
    STRONG(
        storageKey = "strong",
        topCoverageFraction = 0.38f,
        topMaxAlpha = 0.88f,
        topMidAlpha = 0.62f,
        topSoftAlpha = 0.28f,
        bottomCoverageFraction = 0.60f,
        bottomSoftAlpha = 0.42f,
        bottomMidAlpha = 0.80f,
        bottomStrongAlpha = 0.96f,
        bottomPhoneEndAlpha = 1.0f,
        bottomTabletEndAlpha = 1.0f
    );

    companion object {
        val default: DiscoverGradientStrength = STANDARD

        fun fromStorageKey(key: String?): DiscoverGradientStrength =
            entries.find { it.storageKey == key } ?: default
    }
}

@Immutable
enum class DiscoverGradientColorMode(val storageKey: String) {
    THEME_BACKGROUND("theme_background"),
    ALBUM_ART_PALETTE("album_art_palette");

    companion object {
        val default: DiscoverGradientColorMode = THEME_BACKGROUND

        fun fromStorageKey(key: String?): DiscoverGradientColorMode =
            entries.find { it.storageKey == key } ?: default
    }
}
