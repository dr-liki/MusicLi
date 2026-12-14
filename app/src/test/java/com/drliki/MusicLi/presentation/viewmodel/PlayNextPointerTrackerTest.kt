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
    fun `sequential mode stacks tracks one after another and preserves remaining block across track advances`() {
        val tracker = PlayNextPointerTracker()

        // Queue: [A(0, playing), X(1), Y(2)]
        val first = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 2, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        assertEquals(PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1), first)
        // Queue: [A(0), S1(1), X(2), Y(3)]

        val second = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 3, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        assertEquals(PlayNextInsertionDecision(insertOffset = 1, sequentialOrdinal = 2), second)
        // Queue: [A(0), S1(1), S2(2), X(3), Y(4)]

        val batch = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 2, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        assertEquals(PlayNextInsertionDecision(insertOffset = 2, sequentialOrdinal = 3), batch)
        // Queue: [A(0), S1(1), S2(2), S3(3), S4(4), X(5), Y(6)]

        // Track advances A(0) -> S1(1): S2, S3, S4 remain staged ahead of X, Y.
        tracker.onPlaybackTransition("q1", newIndex = 1, newTrackId = "trackS1", isPlaylistChange = false)
        val fifthAfterAdvance = tracker.resolveInsertion("q1", "trackS1", remainingUpcomingCount = 5, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 1)
        assertEquals(PlayNextInsertionDecision(insertOffset = 3, sequentialOrdinal = 4), fifthAfterAdvance)
        // Queue: [A(0), S1(1), S2(2), S3(3), S4(4), S5(5), X(6), Y(7)]

        // Jumping completely past the staged block clears the tail.
        tracker.onPlaybackTransition("q1", newIndex = 6, newTrackId = "trackX", isPlaylistChange = false)
        val afterPastJump = tracker.resolveInsertion("q1", "trackX", remainingUpcomingCount = 1, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 6)
        assertEquals(PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1), afterPastJump)
    }

    @Test
    fun `same index restart and playlist prepend rebase anchor without dropping staged tracks`() {
        val tracker = PlayNextPointerTracker()

        tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 2, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        tracker.onPlaybackTransition("q1", newIndex = 0, newTrackId = "trackA", isPlaylistChange = false)
        // Async queue segment prepend shifts A from index 0 to index 5 with PLAYLIST_CHANGED.
        tracker.onPlaybackTransition("q1", newIndex = 5, newTrackId = "trackA", isPlaylistChange = true)

        val next = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 6, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 5)
        assertEquals(PlayNextInsertionDecision(insertOffset = 2, sequentialOrdinal = 3), next)
    }

    @Test
    fun `item removal, undo insertion, and drag reorder keep staged sequential tail accurate`() {
        val tracker = PlayNextPointerTracker()

        // [0:A, 1:S1, 2:S2, 3:S3, 4:R1] -> anchor=0, staged=3
        tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 3, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)

        // Remove S2 at index 2 -> staged drops from 3 to 2.
        tracker.onItemRemoved("q1", removedIndex = 2, newCurrentIndex = 0, newCurrentTrackId = "trackA")
        // Undo restores S2 -> staged rises back to 3.
        tracker.onItemInserted("q1", insertedIndex = 2)
        // Reorder S1 (index 1) past end to index 4 -> staged drops to 2.
        tracker.onItemMoved("q1", fromIndex = 1, toIndex = 4)
        // Reorder R1 (index 3) into index 1 -> staged grows to 3 (after R1, S2, S3).
        tracker.onItemMoved("q1", fromIndex = 3, toIndex = 1)

        val decision = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        assertEquals(PlayNextInsertionDecision(insertOffset = 3, sequentialOrdinal = 4), decision)
    }

    @Test
    fun `after playing always inserts at offset zero while preserving staged tail for long press sequential`() {
        val tracker = PlayNextPointerTracker()

        val tap1 = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 2, addedCount = 1, style = PlayNextInsertionStyle.AFTER_PLAYING, currentIndex = 0)
        val tap2 = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 3, addedCount = 1, style = PlayNextInsertionStyle.AFTER_PLAYING, currentIndex = 0)
        val holdSeq = tracker.resolveInsertion("q1", "trackA", remainingUpcomingCount = 4, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)

        assertEquals(0, tap1.insertOffset)
        assertEquals(0, tap2.insertOffset)
        assertEquals(PlayNextInsertionDecision(insertOffset = 2, sequentialOrdinal = 3), holdSeq)
    }

    @Test
    fun `tracker isolates queues independently and resets cleanly`() {
        val tracker = PlayNextPointerTracker()

        tracker.resolveInsertion("q1", "t1", remainingUpcomingCount = 3, addedCount = 2, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        val q2First = tracker.resolveInsertion("q2", "t9", remainingUpcomingCount = 3, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        assertEquals(0, q2First.insertOffset)

        tracker.resetQueue("q1")
        val q1AfterReset = tracker.resolveInsertion("q1", "t1", remainingUpcomingCount = 5, addedCount = 1, style = PlayNextInsertionStyle.SEQUENTIAL, currentIndex = 0)
        assertEquals(0, q1AfterReset.insertOffset)
    }
}
