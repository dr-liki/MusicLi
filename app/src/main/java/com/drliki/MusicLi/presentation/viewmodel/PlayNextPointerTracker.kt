package com.drliki.MusicLi.presentation.viewmodel

import com.drliki.MusicLi.data.preferences.PlayNextMode

enum class PlayNextInsertionStyle {
    AFTER_PLAYING,
    SEQUENTIAL
}

internal fun PlayNextMode.defaultInsertionStyle(): PlayNextInsertionStyle = when (this) {
    PlayNextMode.SEQUENTIAL -> PlayNextInsertionStyle.SEQUENTIAL
    PlayNextMode.AFTER_PLAYING,
    PlayNextMode.TAP_OR_LONG_PRESS -> PlayNextInsertionStyle.AFTER_PLAYING
}

internal data class PlayNextInsertionDecision(
    val insertOffset: Int,
    val sequentialOrdinal: Int
)

/**
 * Tracks how many tracks have already been queued immediately after the current track per queue,
 * so `SEQUENTIAL` (and long-press sequential under `TAP_OR_LONG_PRESS`) appends after previously
 * queued "Play Next" tracks while switching tracks or queues cleanly resets the cursor.
 */
internal class PlayNextPointerTracker {

    private data class AnchorState(
        val trackId: String,
        val stagedCount: Int
    )

    private val anchors = mutableMapOf<String, AnchorState>()

    @Synchronized
    fun resolveInsertion(
        queueId: String,
        anchorTrackId: String,
        remainingUpcomingCount: Int,
        addedCount: Int,
        style: PlayNextInsertionStyle
    ): PlayNextInsertionDecision {
        if (addedCount <= 0) {
            return PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1)
        }
        val safeRemaining = remainingUpcomingCount.coerceAtLeast(0)
        val existing = anchors[queueId]
        val currentStaged = if (existing != null && existing.trackId == anchorTrackId) {
            existing.stagedCount.coerceIn(0, safeRemaining)
        } else {
            0
        }

        return when (style) {
            PlayNextInsertionStyle.AFTER_PLAYING -> {
                anchors[queueId] = AnchorState(
                    trackId = anchorTrackId,
                    stagedCount = currentStaged + addedCount
                )
                PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1)
            }
            PlayNextInsertionStyle.SEQUENTIAL -> {
                anchors[queueId] = AnchorState(
                    trackId = anchorTrackId,
                    stagedCount = currentStaged + addedCount
                )
                PlayNextInsertionDecision(
                    insertOffset = currentStaged,
                    sequentialOrdinal = currentStaged + 1
                )
            }
        }
    }

    @Synchronized
    fun clampOrReset(queueId: String, currentTrackId: String?, remainingUpcomingCount: Int) {
        val existing = anchors[queueId] ?: return
        if (currentTrackId == null || existing.trackId != currentTrackId) {
            anchors.remove(queueId)
            return
        }
        val safeRemaining = remainingUpcomingCount.coerceAtLeast(0)
        if (existing.stagedCount > safeRemaining) {
            anchors[queueId] = existing.copy(stagedCount = safeRemaining)
        }
    }

    @Synchronized
    fun resetQueue(queueId: String) {
        anchors.remove(queueId)
    }

    @Synchronized
    fun resetAll() {
        anchors.clear()
    }
}
