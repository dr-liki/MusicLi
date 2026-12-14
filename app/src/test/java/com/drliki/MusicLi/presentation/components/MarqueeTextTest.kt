package com.drliki.MusicLi.presentation.components

import com.drliki.MusicLi.data.preferences.ScrollingTextConfig
import com.drliki.MusicLi.data.preferences.ScrollingTextScope
import com.drliki.MusicLi.data.preferences.ScrollingTextSpeed
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MarqueeTextTest {

    @Test
    fun `resolveBoundedMaxWidthPx returns exact width only when bounded`() {
        assertEquals(320, resolveBoundedMaxWidthPx(hasBoundedWidth = true, maxWidthPx = 320))
        assertEquals(Int.MAX_VALUE, resolveBoundedMaxWidthPx(hasBoundedWidth = false, maxWidthPx = 320))
    }

    @Test
    fun `marquee primitive avoids SubcomposeLayout and BoxWithConstraints so intrinsic parents stay safe`() {
        val marqueeFile = listOf(
            File("src/main/java/com/drliki/MusicLi/presentation/components/MarqueeText.kt"),
            File("app/src/main/java/com/drliki/MusicLi/presentation/components/MarqueeText.kt")
        ).first(File::exists)
        val source = marqueeFile.readText()
        val codeOnly = source.lines()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")
        assertFalse(codeOnly.contains("BoxWithConstraints"), "AutoScrollingText must not use BoxWithConstraints")
        assertFalse(codeOnly.contains("SubcomposeLayout"), "AutoScrollingText must not use SubcomposeLayout")
    }

    @Test
    fun `smart scope animates focus surfaces only while everywhere animates all overflowing roles`() {
        val smart = ScrollingTextConfig(scope = ScrollingTextScope.SMART, systemAnimatorsEnabled = true)
        assertTrue(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = smart, role = ScrollingTextRole.FOCUS))
        assertFalse(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = smart, role = ScrollingTextRole.CARD))
        assertFalse(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = smart, role = ScrollingTextRole.LIST_ROW))

        val everywhere = ScrollingTextConfig(scope = ScrollingTextScope.EVERYWHERE, systemAnimatorsEnabled = true)
        assertTrue(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = everywhere, role = ScrollingTextRole.FOCUS))
        assertTrue(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = everywhere, role = ScrollingTextRole.CARD))
        assertTrue(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = everywhere, role = ScrollingTextRole.LIST_ROW))
    }

    @Test
    fun `disabled scope, system animators off, non-overflowing text, and canScroll false never animate`() {
        val off = ScrollingTextConfig(scope = ScrollingTextScope.OFF, systemAnimatorsEnabled = true)
        val noAnimators = ScrollingTextConfig(scope = ScrollingTextScope.EVERYWHERE, systemAnimatorsEnabled = false)
        val active = ScrollingTextConfig(scope = ScrollingTextScope.EVERYWHERE, systemAnimatorsEnabled = true)

        assertFalse(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = off, role = ScrollingTextRole.FOCUS))
        assertFalse(shouldAnimateScrollingText(isOverflowing = true, canScroll = true, config = noAnimators, role = ScrollingTextRole.FOCUS))
        assertFalse(shouldAnimateScrollingText(isOverflowing = false, canScroll = true, config = active, role = ScrollingTextRole.FOCUS))
        assertFalse(shouldAnimateScrollingText(isOverflowing = true, canScroll = false, config = active, role = ScrollingTextRole.FOCUS))
    }

    @Test
    fun `scrolling text speed storage keys and velocities stay strictly ordered`() {
        assertEquals(ScrollingTextSpeed.SLOW, ScrollingTextSpeed.fromStorageKey("slow"))
        assertEquals(ScrollingTextSpeed.NORMAL, ScrollingTextSpeed.fromStorageKey("unknown"))
        assertEquals(ScrollingTextSpeed.FAST, ScrollingTextSpeed.fromStorageKey("fast"))
        assertTrue(ScrollingTextSpeed.SLOW.velocityDp < ScrollingTextSpeed.NORMAL.velocityDp)
        assertTrue(ScrollingTextSpeed.NORMAL.velocityDp < ScrollingTextSpeed.FAST.velocityDp)
    }
}
