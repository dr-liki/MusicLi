package com.drliki.MusicLi.presentation.components

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.drliki.MusicLi.data.preferences.DiscoverGradientColorMode
import com.drliki.MusicLi.data.preferences.DiscoverGradientStrength
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DiscoverCarouselSectionTest {

    @Test
    fun `resolveDiscoverGradientColor blends album art palette only when palette mode is selected`() {
        val baseColor = Color(0xFF101010)
        val albumScheme = lightColorScheme(primaryContainer = Color(0xFFE54330))

        assertEquals(
            baseColor,
            resolveDiscoverGradientColor(baseColor, albumScheme, DiscoverGradientColorMode.THEME_BACKGROUND)
        )
        assertEquals(
            baseColor,
            resolveDiscoverGradientColor(baseColor, null, DiscoverGradientColorMode.ALBUM_ART_PALETTE)
        )

        val blended = resolveDiscoverGradientColor(baseColor, albumScheme, DiscoverGradientColorMode.ALBUM_ART_PALETTE)
        assertNotEquals(baseColor, blended)
        assertTrue(blended.red > baseColor.red)
    }

    @Test
    fun `buildDiscoverTopStops scales smoothly with coverage and animated intensity`() {
        val stops = buildDiscoverTopStops(
            scrimColor = Color.Black,
            strength = DiscoverGradientStrength.STANDARD,
            intensityAlpha = 0.5f
        )

        assertEquals(4, stops.size)
        assertEquals(0.0f, stops.first().first, 0.0001f)
        assertEquals(DiscoverGradientStrength.STANDARD.topMaxAlpha * 0.5f, stops.first().second.alpha, 0.005f)
        assertEquals(DiscoverGradientStrength.STANDARD.topCoverageFraction, stops.last().first, 0.0001f)
        assertEquals(Color.Transparent, stops.last().second)
    }

    @Test
    fun `buildDiscoverBottomStops preserves seam color on phone and uses scrim color on tablet`() {
        val scrim = Color(0xFF224433)
        val edge = Color(0xFF121212)

        val phoneStops = buildDiscoverBottomStops(
            scrimColor = scrim,
            edgeColor = edge,
            strength = DiscoverGradientStrength.STRONG,
            isTablet = false,
            intensityAlpha = 1.0f
        )
        assertEquals(0.40f, phoneStops.first().first, 0.0001f)
        assertEquals(Color.Transparent, phoneStops.first().second)
        assertEquals(edge.copy(alpha = DiscoverGradientStrength.STRONG.bottomPhoneEndAlpha), phoneStops.last().second)

        val tabletStops = buildDiscoverBottomStops(
            scrimColor = scrim,
            edgeColor = edge,
            strength = DiscoverGradientStrength.STRONG,
            isTablet = true,
            intensityAlpha = 1.0f
        )
        assertEquals(scrim.copy(alpha = DiscoverGradientStrength.STRONG.bottomTabletEndAlpha), tabletStops.last().second)
    }
}
