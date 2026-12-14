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
 * Tracks the pending "Play Next" block per queue so `SEQUENTIAL` (and long-press sequential under
 * `TAP_OR_LONG_PRESS`) stacks newly queued tracks one after another at the tail of that block
 * rather than right behind the currently playing track — even when playback advances into the
 * stacked tracks or queue items are removed/reordered.
 */
internal class PlayNextPointerTracker {

    private data class AnchorState(
        val anchorIndex: Int,
        val anchorTrackId: String?,
        val stagedCount: Int
    )

    private val anchors = mutableMapOf<String, AnchorState>()

    @Synchronized
    fun resolveInsertion(
        queueId: String,
        anchorTrackId: String?,
        remainingUpcomingCount: Int,
        addedCount: Int,
        style: PlayNextInsertionStyle,
        currentIndex: Int? = null
    ): PlayNextInsertionDecision {
        if (addedCount <= 0) {
            return PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1)
        }
        val safeRemaining = remainingUpcomingCount.coerceAtLeast(0)
        val existing = anchors[queueId]
        val resolvedAnchorIndex = currentIndex ?: existing?.anchorIndex ?: 0
        val currentStaged = resolveActiveStagedCount(
            existing = existing,
            currentIndex = currentIndex,
            currentTrackId = anchorTrackId,
            safeRemaining = safeRemaining
        )

        return when (style) {
            PlayNextInsertionStyle.AFTER_PLAYING -> {
                anchors[queueId] = AnchorState(
                    anchorIndex = resolvedAnchorIndex,
                    anchorTrackId = anchorTrackId,
                    stagedCount = currentStaged + addedCount
                )
                PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1)
            }
            PlayNextInsertionStyle.SEQUENTIAL -> {
                anchors[queueId] = AnchorState(
                    anchorIndex = resolvedAnchorIndex,
                    anchorTrackId = anchorTrackId,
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
    fun onPlaybackTransition(
        queueId: String,
        newIndex: Int?,
        newTrackId: String?,
        isPlaylistChange: Boolean
    ) {
        val existing = anchors[queueId] ?: return
        if (newIndex == null || newTrackId == null) {
            anchors.remove(queueId)
            return
        }
        if (isPlaylistChange) {
            if (existing.anchorTrackId == null || existing.anchorTrackId == newTrackId) {
                anchors[queueId] = existing.copy(anchorIndex = newIndex, anchorTrackId = newTrackId)
            } else {
                anchors.remove(queueId)
            }
            return
        }
        when {
            newIndex == existing.anchorIndex -> {
                if (existing.anchorTrackId == null) {
                    anchors[queueId] = existing.copy(anchorTrackId = newTrackId)
                }
            }
            newIndex in (existing.anchorIndex + 1)..(existing.anchorIndex + existing.stagedCount) -> {
                val remaining = (existing.anchorIndex + existing.stagedCount) - newIndex
                if (remaining > 0) {
                    anchors[queueId] = AnchorState(
                        anchorIndex = newIndex,
                        anchorTrackId = newTrackId,
                        stagedCount = remaining
                    )
                } else {
                    anchors.remove(queueId)
                }
            }
            else -> {
                anchors.remove(queueId)
            }
        }
    }

    @Synchronized
    fun onItemRemoved(
        queueId: String,
        removedIndex: Int,
        newCurrentIndex: Int?,
        newCurrentTrackId: String?
    ) {
        val existing = anchors[queueId] ?: return
        val oldStart = existing.anchorIndex + 1
        val oldEnd = existing.anchorIndex + existing.stagedCount
        when {
            removedIndex < existing.anchorIndex -> {
                anchors[queueId] = existing.copy(anchorIndex = (existing.anchorIndex - 1).coerceAtLeast(0))
            }
            removedIndex == existing.anchorIndex -> {
                val remaining = (existing.stagedCount - 1).coerceAtLeast(0)
                if (remaining > 0 && newCurrentIndex != null) {
                    anchors[queueId] = AnchorState(
                        anchorIndex = newCurrentIndex,
                        anchorTrackId = newCurrentTrackId,
                        stagedCount = remaining
                    )
                } else {
                    anchors.remove(queueId)
                }
            }
            removedIndex in oldStart..oldEnd -> {
                val remaining = (existing.stagedCount - 1).coerceAtLeast(0)
                if (remaining > 0) {
                    anchors[queueId] = existing.copy(stagedCount = remaining)
                } else {
                    anchors.remove(queueId)
                }
            }
        }
    }

    @Synchronized
    fun onItemInserted(
        queueId: String,
        insertedIndex: Int
    ) {
        val existing = anchors[queueId] ?: return
        val oldStart = existing.anchorIndex + 1
        val oldEnd = existing.anchorIndex + existing.stagedCount
        when {
            insertedIndex <= existing.anchorIndex -> {
                anchors[queueId] = existing.copy(anchorIndex = existing.anchorIndex + 1)
            }
            insertedIndex in oldStart..oldEnd -> {
                anchors[queueId] = existing.copy(stagedCount = existing.stagedCount + 1)
            }
        }
    }

    @Synchronized
    fun onItemMoved(
        queueId: String,
        fromIndex: Int,
        toIndex: Int
    ) {
        if (fromIndex == toIndex) return
        val existing = anchors[queueId] ?: return
        if (existing.stagedCount <= 0) {
            anchors.remove(queueId)
            return
        }
        val oldAnchor = existing.anchorIndex
        val oldStart = oldAnchor + 1
        val oldEnd = oldAnchor + existing.stagedCount
        val newAnchor = moveIndex(oldAnchor, fromIndex, toIndex)

        val newStaged = if (fromIndex in oldStart..oldEnd) {
            val remainingEnd = (oldStart..oldEnd)
                .filter { it != fromIndex }
                .maxOfOrNull { moveIndex(it, fromIndex, toIndex) }
                ?: newAnchor
            if (toIndex > newAnchor && toIndex <= remainingEnd + 1) {
                existing.stagedCount
            } else {
                (existing.stagedCount - 1).coerceAtLeast(0)
            }
        } else {
            val mappedEnd = moveIndex(oldEnd, fromIndex, toIndex)
            (mappedEnd - newAnchor).coerceAtLeast(0)
        }

        if (newStaged > 0) {
            anchors[queueId] = existing.copy(
                anchorIndex = newAnchor,
                stagedCount = newStaged
            )
        } else {
            anchors.remove(queueId)
        }
    }

    @Synchronized
    fun clampOrReset(queueId: String, currentTrackId: String?, remainingUpcomingCount: Int) {
        val existing = anchors[queueId] ?: return
        if (currentTrackId == null || (existing.anchorTrackId != null && existing.anchorTrackId != currentTrackId)) {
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

    private fun resolveActiveStagedCount(
        existing: AnchorState?,
        currentIndex: Int?,
        currentTrackId: String?,
        safeRemaining: Int
    ): Int {
        if (existing == null || existing.stagedCount <= 0) return 0
        if (currentIndex == null) {
            val sameTrack = existing.anchorTrackId == null || currentTrackId == null || existing.anchorTrackId == currentTrackId
            return if (sameTrack) existing.stagedCount.coerceIn(0, safeRemaining) else 0
        }
        return when {
            currentIndex == existing.anchorIndex -> {
                val sameTrack = existing.anchorTrackId == null || currentTrackId == null || existing.anchorTrackId == currentTrackId
                if (sameTrack) existing.stagedCount.coerceIn(0, safeRemaining) else 0
            }
            currentIndex in (existing.anchorIndex + 1)..(existing.anchorIndex + existing.stagedCount) -> {
                ((existing.anchorIndex + existing.stagedCount) - currentIndex).coerceIn(0, safeRemaining)
            }
            else -> 0
        }
    }

    private fun moveIndex(index: Int, fromIndex: Int, toIndex: Int): Int {
        if (fromIndex == toIndex) return index
        return when {
            index == fromIndex -> toIndex
            fromIndex < toIndex && index in (fromIndex + 1)..toIndex -> index - 1
            toIndex < fromIndex && index in toIndex until fromIndex -> index + 1
            else -> index
        }
    }
}
