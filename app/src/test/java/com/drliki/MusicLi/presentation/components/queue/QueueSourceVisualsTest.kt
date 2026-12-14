package com.drliki.MusicLi.presentation.components.queue

import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class QueueSourceVisualsTest {

    @Test
    fun `formatQueueRemainingDurationSummary omits remaining track count prefix`() {
        val summary = PlaybackQueueSummary(
            queueId = "album:1",
            title = "Album Queue",
            sourceType = QueueSourceType.ALBUM,
            trackCount = 5,
            currentIndex = 1,
            currentPositionMs = 83_000L,
            currentDurationMs = 225_000L,
            remainingDurationMs = 720_000L,
        )

        assertEquals("12m", formatQueueRemainingDurationSummary(summary))
        assertEquals("Track 2/5 • 01:23 / 03:45", formatQueueCursorLine(summary))
    }

    @Test
    fun `formatQueueRemainingDurationSummary returns Empty queue when queue has no tracks`() {
        val emptySummary = PlaybackQueueSummary(
            queueId = "default",
            title = "Empty",
            sourceType = QueueSourceType.CUSTOM,
            trackCount = 0,
        )

        assertEquals("Empty queue", formatQueueRemainingDurationSummary(emptySummary))
    }
}
