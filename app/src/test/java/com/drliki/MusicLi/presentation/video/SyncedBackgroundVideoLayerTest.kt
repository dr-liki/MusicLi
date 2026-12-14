package com.drliki.MusicLi.presentation.video

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncedBackgroundVideoLayerTest {

    @Test
    fun letterboxBarFraction_returnsZeroWhenNoBarsPresent() {
        val width = 8
        val height = 20
        val pixels = IntArray(width * height) { 0xFFFFFFFF.toInt() }

        assertEquals(0f, letterboxBarFraction(pixels, width, height), 0.0001f)
    }

    @Test
    fun letterboxBarFraction_detectsSymmetricCinemaBarsAndClampsMax() {
        val width = 4
        val height = 20
        val pixels = IntArray(width * height) { index ->
            val y = index / width
            if (y < 4 || y >= 16) 0xFF000000.toInt() else 0xFFE0E0E0.toInt()
        }

        assertEquals(0.20f, letterboxBarFraction(pixels, width, height), 0.001f)
    }

    @Test
    fun letterboxBarFraction_returnsZeroForAllBlackScene() {
        val width = 4
        val height = 20
        val pixels = IntArray(width * height) { 0xFF000000.toInt() }

        assertEquals(0f, letterboxBarFraction(pixels, width, height), 0.0001f)
    }
}
