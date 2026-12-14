package com.drliki.MusicLi.data.preferences

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DiscoverGradientPreferencesTest {

    @Test
    fun `discover gradient strength and color mode resolve defaults and monotonically increase stops`() {
        assertEquals(DiscoverGradientStrength.STANDARD, DiscoverGradientStrength.fromStorageKey("invalid"))
        assertEquals(DiscoverGradientStrength.SUBTLE, DiscoverGradientStrength.fromStorageKey("subtle"))
        assertEquals(DiscoverGradientStrength.STRONG, DiscoverGradientStrength.fromStorageKey("strong"))

        assertEquals(DiscoverGradientColorMode.THEME_BACKGROUND, DiscoverGradientColorMode.fromStorageKey(null))
        assertEquals(DiscoverGradientColorMode.ALBUM_ART_PALETTE, DiscoverGradientColorMode.fromStorageKey("album_art_palette"))

        assertTrue(DiscoverGradientStrength.SUBTLE.topMaxAlpha < DiscoverGradientStrength.STANDARD.topMaxAlpha)
        assertTrue(DiscoverGradientStrength.STANDARD.topMaxAlpha < DiscoverGradientStrength.STRONG.topMaxAlpha)
        assertTrue(DiscoverGradientStrength.SUBTLE.bottomCoverageFraction < DiscoverGradientStrength.STANDARD.bottomCoverageFraction)
        assertTrue(DiscoverGradientStrength.STANDARD.bottomCoverageFraction < DiscoverGradientStrength.STRONG.bottomCoverageFraction)
    }
}
