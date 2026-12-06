package com.drliki.MusicLi.presentation.viewmodel

import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.data.model.ExploreSearchTapBehavior
import com.drliki.MusicLi.data.model.LockedQueueBlockedAction
import com.drliki.MusicLi.data.model.PlaybackQueueDetail
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.model.QueueLockPromptState
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.QueueSyncMode
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

sealed interface TargetQueuePickerRequest {
    data class AddSongs(
        val songs: List<Song>,
        val playNext: Boolean,
        val titleHint: String? = null,
    ) : TargetQueuePickerRequest

    data class MoveOrCopyFromQueue(
        val sourceQueueId: String,
        val songIndices: List<Int>,
        val label: String,
        val removeFromSource: Boolean,
    ) : TargetQueuePickerRequest

    data class MergeIntoTarget(
        val sourceQueueId: String,
        val sourceTitle: String,
    ) : TargetQueuePickerRequest

    data class MoreQueueOptions(
        val songs: List<Song>,
        val titleHint: String? = null,
        val sourceQueueId: String? = null,
        val sourceQueueTitle: String? = null,
        val songIndices: List<Int> = emptyList(),
        val sourceTrackCount: Int = 0,
        val playNext: Boolean = false,
    ) : TargetQueuePickerRequest
}

data class NewQueueDialogRequest(
    val defaultTitle: String = "",
    val initialSongs: List<Song> = emptyList(),
    val playImmediately: Boolean = false,
)

data class SplitQueueDialogRequest(
    val sourceQueueId: String,
    val sourceTitle: String,
    val splitIndex: Int,
    val includeSplitTrack: Boolean = true,
    val defaultTitle: String = "",
)

data class UnpinEvictConfirmRequest(
    val queueId: String,
    val queueTitle: String,
)

/**
 * Coordinates multi-queue UI overlays (Queue Switcher, Peek/Edit mode, Lock prompts,
 * Target Queue picker, New Queue creation, Explore Search tap prompt) and repository operations
 * for [PlayerViewModel].
 */
@ViewModelScoped
class MultiQueueCoordinator @Inject constructor(
    val multiQueueRepository: MultiQueueRepository,
    private val exploreRepository: ExploreRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val _showQueueSwitcher = MutableStateFlow(false)
    val showQueueSwitcher: StateFlow<Boolean> = _showQueueSwitcher.asStateFlow()

    private val _peekedQueueId = MutableStateFlow<String?>(null)
    val peekedQueueId: StateFlow<String?> = _peekedQueueId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val peekedQueueDetailFlow: Flow<PlaybackQueueDetail?> = _peekedQueueId.flatMapLatest { queueId ->
        if (queueId == null) flowOf(null) else multiQueueRepository.observeQueueDetail(queueId)
    }

    private val _targetQueuePicker = MutableStateFlow<TargetQueuePickerRequest?>(null)
    val targetQueuePicker: StateFlow<TargetQueuePickerRequest?> = _targetQueuePicker.asStateFlow()

    private val _newQueueDialog = MutableStateFlow<NewQueueDialogRequest?>(null)
    val newQueueDialog: StateFlow<NewQueueDialogRequest?> = _newQueueDialog.asStateFlow()

    private val _queueLockPrompt = MutableStateFlow<QueueLockPromptState?>(null)
    val queueLockPrompt: StateFlow<QueueLockPromptState?> = _queueLockPrompt.asStateFlow()

    private val _exploreSearchTapSong = MutableStateFlow<Song?>(null)
    val exploreSearchTapSong: StateFlow<Song?> = _exploreSearchTapSong.asStateFlow()

    private val _splitQueueDialog = MutableStateFlow<SplitQueueDialogRequest?>(null)
    val splitQueueDialog: StateFlow<SplitQueueDialogRequest?> = _splitQueueDialog.asStateFlow()

    private val _unpinEvictConfirm = MutableStateFlow<UnpinEvictConfirmRequest?>(null)
    val unpinEvictConfirm: StateFlow<UnpinEvictConfirmRequest?> = _unpinEvictConfirm.asStateFlow()

    private var pendingLockedAction: LockedQueueBlockedAction? = null

    val allQueuesFlow: Flow<List<PlaybackQueueSummary>> = multiQueueRepository.allQueuesFlow
    val activeQueueSummaryFlow: Flow<PlaybackQueueSummary?> = multiQueueRepository.activeQueueSummaryFlow

    fun openQueueSwitcher() {
        _showQueueSwitcher.value = true
    }

    fun closeQueueSwitcher() {
        _showQueueSwitcher.value = false
    }

    fun startPeekingQueue(queueId: String) {
        _peekedQueueId.value = queueId
        _showQueueSwitcher.value = false
    }

    fun stopPeekingQueue() {
        _peekedQueueId.value = null
    }

    fun requestAddSongsToAnotherQueue(
        songs: List<Song>,
        playNext: Boolean = false,
        titleHint: String? = null,
    ) {
        if (songs.isEmpty()) return
        _targetQueuePicker.value = TargetQueuePickerRequest.AddSongs(songs, playNext, titleHint)
    }

    fun requestMoveOrCopySong(
        sourceQueueId: String,
        songIndex: Int,
        label: String,
        removeFromSource: Boolean,
    ) {
        _targetQueuePicker.value = TargetQueuePickerRequest.MoveOrCopyFromQueue(
            sourceQueueId = sourceQueueId,
            songIndices = listOf(songIndex),
            label = label,
            removeFromSource = removeFromSource,
        )
    }

    fun requestMergeQueue(sourceQueueId: String, sourceTitle: String) {
        _targetQueuePicker.value = TargetQueuePickerRequest.MergeIntoTarget(sourceQueueId, sourceTitle)
    }

    fun requestMoreQueueOptions(
        songs: List<Song>,
        titleHint: String? = null,
        sourceQueueId: String? = null,
        sourceQueueTitle: String? = null,
        songIndices: List<Int> = emptyList(),
        sourceTrackCount: Int = 0,
        playNext: Boolean = false,
    ) {
        if (songs.isEmpty()) return
        _targetQueuePicker.value = TargetQueuePickerRequest.MoreQueueOptions(
            songs = songs,
            titleHint = titleHint,
            sourceQueueId = sourceQueueId,
            sourceQueueTitle = sourceQueueTitle,
            songIndices = songIndices,
            sourceTrackCount = sourceTrackCount,
            playNext = playNext,
        )
    }

    fun dismissTargetQueuePicker() {
        _targetQueuePicker.value = null
    }

    fun openNewQueueDialog(
        defaultTitle: String = "",
        initialSongs: List<Song> = emptyList(),
        playImmediately: Boolean = false,
    ) {
        _newQueueDialog.value = NewQueueDialogRequest(
            defaultTitle = defaultTitle,
            initialSongs = initialSongs,
            playImmediately = playImmediately,
        )
    }

    fun dismissNewQueueDialog() {
        _newQueueDialog.value = null
    }

    fun promptExploreSearchTap(song: Song) {
        _exploreSearchTapSong.value = song
    }

    fun dismissExploreSearchTapPrompt() {
        _exploreSearchTapSong.value = null
    }

    fun openSplitQueueDialog(
        sourceQueueId: String,
        sourceTitle: String,
        splitIndex: Int,
        includeSplitTrack: Boolean = true,
        defaultTitle: String = "",
    ) {
        _splitQueueDialog.value = SplitQueueDialogRequest(
            sourceQueueId = sourceQueueId,
            sourceTitle = sourceTitle,
            splitIndex = splitIndex,
            includeSplitTrack = includeSplitTrack,
            defaultTitle = defaultTitle.ifBlank { "$sourceTitle (Split)" },
        )
    }

    fun dismissSplitQueueDialog() {
        _splitQueueDialog.value = null
    }

    fun requestUnpinEvictConfirm(queueId: String, queueTitle: String) {
        _unpinEvictConfirm.value = UnpinEvictConfirmRequest(queueId, queueTitle)
    }

    fun dismissUnpinEvictConfirm() {
        _unpinEvictConfirm.value = null
    }

    fun showLockPrompt(
        queueId: String,
        queueTitle: String,
        actionLabel: String,
        action: LockedQueueBlockedAction,
    ) {
        pendingLockedAction = action
        _queueLockPrompt.value = QueueLockPromptState(
            queueId = queueId,
            queueTitle = queueTitle,
            actionLabel = actionLabel,
        )
    }

    fun takePendingLockedAction(): LockedQueueBlockedAction? {
        val action = pendingLockedAction
        pendingLockedAction = null
        _queueLockPrompt.value = null
        return action
    }

    fun dismissLockPrompt() {
        pendingLockedAction = null
        _queueLockPrompt.value = null
    }

    suspend fun refreshExploreStreamsNearCursor(
        songs: List<Song>,
        cursorIndex: Int,
    ): List<Song> {
        if (songs.isEmpty()) return songs
        val indicesToRefresh = listOf(cursorIndex, cursorIndex + 1)
            .filter { it in songs.indices && songs[it].isExploreStream }
        if (indicesToRefresh.isEmpty()) return songs

        val kbps = runCatching { userPreferencesRepository.exploreStreamQualityFlow.first() }.getOrDefault(320)
        val mutable = songs.toMutableList()
        for (idx in indicesToRefresh) {
            val original = mutable[idx]
            val rawId = original.saavnId ?: continue
            val resolved = runCatching {
                exploreRepository.resolveSong(rawId, includeLyrics = false).getOrNull()
            }.getOrNull()?.toPlayerSong(kbps)
            if (resolved != null && resolved.contentUriString.isNotBlank()) {
                mutable[idx] = resolved
            }
        }
        return mutable
    }

    suspend fun updateSort(queueId: String, sortOption: QueueSortOption, bypassLock: Boolean = false) =
        multiQueueRepository.sortQueue(queueId, sortOption, bypassLock)

    suspend fun reverse(queueId: String, bypassLock: Boolean = false) =
        multiQueueRepository.reverseQueue(queueId, bypassLock)

    suspend fun deduplicate(queueId: String, bypassLock: Boolean = false) =
        multiQueueRepository.deduplicateQueue(queueId, bypassLock)

    suspend fun clearPlayed(queueId: String, bypassLock: Boolean = false) =
        multiQueueRepository.clearPlayedSongs(queueId, bypassLock)

    suspend fun setSyncMode(queueId: String, syncMode: QueueSyncMode) =
        multiQueueRepository.setSyncMode(queueId, syncMode)

    suspend fun setFinishAction(queueId: String, finishAction: QueueFinishAction, targetId: String?) =
        multiQueueRepository.setFinishAction(queueId, finishAction, targetId)

    suspend fun setPlaybackSpeed(queueId: String, playbackSpeed: Float?) =
        multiQueueRepository.setPlaybackSpeed(queueId, playbackSpeed)

    suspend fun splitQueueAt(
        sourceQueueId: String,
        splitIndex: Int,
        includeSplitTrack: Boolean = true,
        newTitle: String? = null,
        removeFromSource: Boolean = true,
        bypassLock: Boolean = false,
    ) = multiQueueRepository.splitQueueAt(
        sourceQueueId = sourceQueueId,
        splitIndex = splitIndex,
        includeSplitTrack = includeSplitTrack,
        newTitle = newTitle,
        removeFromSource = removeFromSource,
        bypassLock = bypassLock,
    )

    suspend fun checkLockedContextPlay(
        descriptor: QueueContextDescriptor,
        song: Song,
        songs: List<Song>,
        shuffled: Boolean,
    ): Boolean {
        val existing = multiQueueRepository.getQueueSummary(descriptor.queueId) ?: return false
        if (!existing.isLocked) return false
        // Allowing tap on the already-active locked track itself? Strict Cursor Lock freezes cursor & list:
        // playing a different track or replacing the list is blocked and prompts.
        showLockPrompt(
            queueId = existing.queueId,
            queueTitle = existing.title,
            actionLabel = "play \"${song.title}\"",
            action = LockedQueueBlockedAction.PlayTrackInContext(
                song = song,
                songs = songs,
                descriptor = descriptor,
                shuffled = shuffled,
            ),
        )
        return true
    }

    suspend fun guardQueueMutation(
        queueId: String,
        actionLabel: String,
        onProceedAfterUnlock: suspend (targetQueueId: String) -> Unit,
    ): Boolean {
        val existing = multiQueueRepository.getQueueSummary(queueId) ?: return false
        if (!existing.isLocked) return false
        showLockPrompt(
            queueId = existing.queueId,
            queueTitle = existing.title,
            actionLabel = actionLabel,
            action = LockedQueueBlockedAction.MutateQueue(
                queueId = existing.queueId,
                label = actionLabel,
                onProceedAfterUnlock = onProceedAfterUnlock,
            ),
        )
        return true
    }

    suspend fun getExploreSearchBehavior(): ExploreSearchTapBehavior =
        userPreferencesRepository.exploreSearchTapBehaviorFlow.first()

    suspend fun setExploreSearchBehavior(behavior: ExploreSearchTapBehavior) {
        userPreferencesRepository.setExploreSearchTapBehavior(behavior)
    }
}
