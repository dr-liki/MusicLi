package com.drliki.MusicLi.presentation.viewmodel

import com.drliki.MusicLi.data.preferences.PlayNextMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PlayNextPointerTrackerTest {

    @Test
    fun `defaultInsertionStyle maps AFTER_PLAYING and TAP_OR_LONG_PRESS to immediate after playing`() {
        assertEquals(PlayNextInsertionStyle.AFTER_PLAYING, PlayNextMode.AFTER_PLAYING.defaultInsertionStyle())
        assertEquals(PlayNextInsertionStyle.SEQUENTIAL, PlayNextMode.SEQUENTIAL.defaultInsertionStyle())
        assertEquals(PlayNextInsertionStyle.AFTER_PLAYING, PlayNextMode.TAP_OR_LONG_PRESS.defaultInsertionStyle())
    }

    @Test
    fun `sequential mode appends after previously queued next tracks until active song changes`() {
        val tracker = PlayNextPointerTracker()

        val first = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL)
        assertEquals(PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1), first)

        val second = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 5, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL)
        assertEquals(PlayNextInsertionDecision(insertOffset = 1, sequentialOrdinal = 2), second)

        val batch = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 6, addedCount = 2, style = PlayNextInsertionStyle.SEQUENTIAL)
        assertEquals(PlayNextInsertionDecision(insertOffset = 2, sequentialOrdinal = 3), batch)

        // Switching the playing track resets staged cursor back to 0.
        val nextTrack = tracker.resolveInsertion("q1", "trackB", remainingUpcomingCount = 7, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL)
        assertEquals(PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1), nextTrack)
    }

    @Test
    fun `after playing always inserts at offset zero while preserving staged tail for long press sequential`() {
        val tracker = PlayNextPointerTracker()

        val tap1 = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 2, addedCount = 1, style = PlayNextInsertionStyle.AFTER_PLAYING)
        val tap2 = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 3, addedCount = 1, style = PlayNextInsertionStyle.AFTER_PLAYING)
        val holdSeq = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL)

        assertEquals(0, tap1.insertOffset)
        assertEquals(0, tap2.insertOffset)
        assertEquals(PlayNextInsertionDecision(insertOffset = 2, sequentialOrdinal = 3), holdSeq)
    }

    @Test
    fun `tracker isolates queues independently and resets cleanly`() {
        val tracker = PlayNextPointerTracker()

        tracker.resolveInsertion("q1", "t1", remainingUpcomingCount = 3, addedCount = 2, style = PlayNextInsertionStyle.SEQUENTIAL)
        val q2First = tracker.resolveInsertion("q2", "t9", remainingUpcomingCount = 3, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL)
        assertEquals(0, q2First.insertOffset)

        tracker.resetQueue("q1")
        val q1AfterReset = tracker.resolveInsertion("q1", "t1", remainingUpcomingCount = 5, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL)
        assertEquals(0, q1AfterReset.insertOffset)
    }
}
