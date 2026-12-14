package com.drliki.MusicLi.utils

import android.content.pm.PackageManager
import com.drliki.MusicLi.data.preferences.AppIconStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppIconManagerTest {

    @Test
    fun `transitionFor enables selected alias and disables sibling alias`() {
        val toClassic = AppIconManager.transitionFor("com.drliki.MusicLi", AppIconStyle.CLASSIC)
        assertEquals("com.drliki.MusicLi.MainActivityClassic", toClassic.toEnable)
        assertEquals("com.drliki.MusicLi.MainActivityEditorial", toClassic.toDisable)

        val toEditorial = AppIconManager.transitionFor("com.drliki.MusicLi", AppIconStyle.EDITORIAL)
        assertEquals("com.drliki.MusicLi.MainActivityEditorial", toEditorial.toEnable)
        assertEquals("com.drliki.MusicLi.MainActivityClassic", toEditorial.toDisable)

        val vivoToClassic = AppIconManager.transitionFor("com.tencent.qqmusic", AppIconStyle.CLASSIC)
        assertEquals("com.drliki.MusicLi.MainActivityClassic", vivoToClassic.toEnable)
        assertEquals("com.drliki.MusicLi.MainActivityEditorial", vivoToClassic.toDisable)

        val debugToEditorial = AppIconManager.transitionFor("com.drliki.MusicLi.debug", AppIconStyle.EDITORIAL)
        assertEquals("com.drliki.MusicLi.MainActivityEditorial", debugToEditorial.toEnable)
        assertEquals("com.drliki.MusicLi.MainActivityClassic", debugToEditorial.toDisable)
    }

    @Test
    fun `shouldApplyStates skips PackageManager updates when alias states already match`() {
        assertFalse(
            AppIconManager.shouldApplyStates(
                enableState = PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                disableState = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            )
        )
        assertTrue(
            AppIconManager.shouldApplyStates(
                enableState = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                disableState = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            )
        )
        assertTrue(
            AppIconManager.shouldApplyStates(
                enableState = PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                disableState = PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            )
        )
    }
}
