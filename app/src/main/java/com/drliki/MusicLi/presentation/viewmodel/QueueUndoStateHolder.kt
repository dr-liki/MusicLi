package com.drliki.MusicLi.presentation.viewmodel

import androidx.media3.session.MediaController
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.utils.MediaItemBuilder
import com.drliki.MusicLi.utils.QueueUtils
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@ViewModelScoped
class QueueUndoStateHolder @Inject constructor() {
    private var queueItemUndoTimerJob: Job? = null

    fun removeSongFromQueue(
        scope: CoroutineScope,
        mediaController: MediaController?,
        songId: String,
        exactIndex: Int = -1,
        getUiState: () -> PlayerUiState,
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit),
    ) {
        val controller = mediaController ?: return
        val currentQueue = getUiState().currentPlaybackQueue

        val indexToRemove = if (
            exactIndex in 0 until controller.mediaItemCount &&
            controller.getMediaItemAt(exactIndex).mediaId == songId
        ) {
            exactIndex
        } else {
            var found = -1
            for (i in 0 until controller.mediaItemCount) {
                if (controller.getMediaItemAt(i).mediaId == songId) {
                    found = i
                    break
                }
            }
            found
        }

        if (indexToRemove == -1) return

        val removedSong = currentQueue.getOrNull(indexToRemove)?.takeIf { it.id == songId }
            ?: currentQueue.find { it.id == songId }
            ?: return
        val removedPlaylistId = runCatching {
            controller.getMediaItemAt(indexToRemove).mediaMetadata.extras?.getString("playlist_id")
        }.getOrNull()

        controller.removeMediaItem(indexToRemove)

        updateUiState {
            it.copy(
                showQueueItemUndoBar = true,
                lastRemovedQueueSong = removedSong,
                lastRemovedQueueIndex = indexToRemove,
                lastRemovedQueueId = "",
                dismissedPlaylistId = removedPlaylistId,
            )
        }

        queueItemUndoTimerJob?.cancel()
        queueItemUndoTimerJob = scope.launch {
            delay(4000L)
            if (getUiState().showQueueItemUndoBar) {
                updateUiState {
                    it.copy(
                        showQueueItemUndoBar = false,
                        lastRemovedQueueSong = null,
                        lastRemovedQueueIndex = -1
                    )
                }
            }
        }
    }

    fun undoRemoveSongFromQueue(
        mediaController: MediaController?,
        getUiState: () -> PlayerUiState,
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit),
    ) {
        val uiState = getUiState()
        val song = uiState.lastRemovedQueueSong ?: return
        val index = uiState.lastRemovedQueueIndex
        if (index < 0) return

        mediaController?.let { controller ->
            val mediaItem = MediaItemBuilder.withPlaylistId(
                MediaItemBuilder.build(song),
                uiState.dismissedPlaylistId
            )
            val insertAt = index.coerceAtMost(controller.mediaItemCount)
            controller.addMediaItem(insertAt, mediaItem)
        }

        hideQueueItemUndoBar(updateUiState)
    }

    fun hideQueueItemUndoBar(
        updateUiState: (((PlayerUiState) -> PlayerUiState) -> Unit),
    ) {
        queueItemUndoTimerJob?.cancel()
        updateUiState {
            it.copy(
                showQueueItemUndoBar = false,
                lastRemovedQueueSong = null,
                lastRemovedQueueIndex = -1,
                lastRemovedQueueId = "",
                dismissedPlaylistId = null,
            )
        }
    }

    fun onCleared() {
        queueItemUndoTimerJob?.cancel()
    }
}
