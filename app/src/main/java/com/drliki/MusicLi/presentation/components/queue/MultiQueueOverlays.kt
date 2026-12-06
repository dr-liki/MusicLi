package com.drliki.MusicLi.presentation.components.queue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.ExploreSearchTapBehavior
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.QueueSyncMode
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.MusicLiDialog
import com.drliki.MusicLi.presentation.components.SaveQueueAsPlaylistSheet
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlaylistViewModel
import com.drliki.MusicLi.presentation.viewmodel.SplitQueueDialogRequest
import com.drliki.MusicLi.presentation.viewmodel.TargetQueuePickerRequest
import com.drliki.MusicLi.ui.theme.RoundedSans
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

/**
 * Single root host for multi-queue bottom sheets and dialogs so they remain accessible
 * from the MiniPlayer, Full Player, Queue Sheet, Home, Library, Explore, and Sidebar.
 */
@Composable
fun MultiQueueOverlaysHost(
    playerViewModel: PlayerViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
) {
    val allQueues by playerViewModel.allQueues.collectAsStateWithLifecycle()
    val playerUiState by playerViewModel.playerUiState.collectAsStateWithLifecycle()
    val showSwitcher by playerViewModel.showQueueSwitcherSheet.collectAsStateWithLifecycle()
    val targetPicker by playerViewModel.targetQueuePickerRequest.collectAsStateWithLifecycle()
    val newQueueRequest by playerViewModel.newQueueDialogRequest.collectAsStateWithLifecycle()
    val splitQueueRequest by playerViewModel.splitQueueDialogRequest.collectAsStateWithLifecycle()
    val unpinEvictRequest by playerViewModel.unpinEvictConfirmRequest.collectAsStateWithLifecycle()
    val lockPrompt by playerViewModel.queueLockPrompt.collectAsStateWithLifecycle()
    val exploreSearchSong by playerViewModel.exploreSearchTapSong.collectAsStateWithLifecycle()

    var renameTarget by remember { mutableStateOf<PlaybackQueueSummary?>(null) }
    var optionsTarget by remember { mutableStateOf<PlaybackQueueSummary?>(null) }
    var savePlaylistSongs by remember { mutableStateOf<Pair<String, List<Song>>?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    if (showSwitcher) {
        QueueSwitcherBottomSheet(
            queues = allQueues,
            activeQueueId = playerUiState.currentQueueId,
            onDismiss = playerViewModel::dismissQueueSwitcher,
            onResumeQueue = { queue ->
                playerViewModel.resumeQueue(queue.queueId)
                playerViewModel.dismissQueueSwitcher()
            },
            onPeekQueue = { queue ->
                playerViewModel.peekQueue(queue.queueId)
                playerViewModel.dismissQueueSwitcher()
                playerViewModel.openQueueFromHome(isPeek = true)
            },
            onCreateNewQueue = { playerViewModel.openNewQueueDialog() },
            onTogglePin = { queue -> playerViewModel.togglePinQueue(queue.queueId) },
            onToggleLock = { queue -> playerViewModel.toggleLockQueue(queue.queueId) },
            onRenameQueue = { queue -> renameTarget = queue },
            onDuplicateQueue = { queue -> playerViewModel.duplicateQueue(queue.queueId) },
            onSplitFromCurrent = { queue ->
                playerViewModel.openSplitQueueDialog(
                    sourceQueueId = queue.queueId,
                    sourceTitle = queue.title,
                    splitIndex = queue.safeCurrentIndex,
                    includeSplitTrack = true,
                    defaultTitle = context.getString(R.string.queue_split_part_suffix, queue.title),
                )
            },
            onMergeQueue = { queue ->
                playerViewModel.requestMergeQueue(queue.queueId, queue.title)
            },
            onSaveAsPlaylist = { queue ->
                scope.launch {
                    val detail = playerViewModel.multiQueueCoordinator.multiQueueRepository.getQueueDetail(queue.queueId)
                    if (detail != null && detail.songs.isNotEmpty()) {
                        savePlaylistSongs = queue.title to detail.songs
                    } else {
                        playerViewModel.sendToast("Queue has no songs to save")
                    }
                }
            },
            onOpenQueueOptions = { queue -> optionsTarget = queue },
            onDeleteQueue = { queue -> playerViewModel.deleteQueue(queue.queueId) },
        )
    }

    targetPicker?.let { request ->
        TargetQueuePickerBottomSheet(
            request = request,
            queues = allQueues,
            onDismiss = playerViewModel::dismissTargetQueuePicker,
            onPickQueue = { targetQueue, playNext, removeFromSource ->
                playerViewModel.dismissTargetQueuePicker()
                when (request) {
                    is TargetQueuePickerRequest.AddSongs ->
                        playerViewModel.addSongsToSpecificQueue(targetQueue.queueId, request.songs, playNext)
                    is TargetQueuePickerRequest.MoveOrCopyFromQueue ->
                        playerViewModel.moveOrCopySongToQueue(
                            sourceQueueId = request.sourceQueueId,
                            targetQueueId = targetQueue.queueId,
                            songIndices = request.songIndices,
                            removeFromSource = request.removeFromSource,
                            playNext = playNext,
                        )
                    is TargetQueuePickerRequest.MergeIntoTarget ->
                        playerViewModel.mergeQueues(request.sourceQueueId, targetQueue.queueId)
                    is TargetQueuePickerRequest.MoreQueueOptions -> {
                        val srcId = request.sourceQueueId
                        if (srcId != null && request.songIndices.isNotEmpty()) {
                            playerViewModel.moveOrCopySongToQueue(
                                sourceQueueId = srcId,
                                targetQueueId = targetQueue.queueId,
                                songIndices = request.songIndices,
                                removeFromSource = removeFromSource,
                                playNext = playNext,
                            )
                        } else {
                            playerViewModel.addSongsToSpecificQueue(targetQueue.queueId, request.songs, playNext)
                        }
                    }
                }
            },
            onCreateNewQueueAndApply = { playImmediately ->
                playerViewModel.dismissTargetQueuePicker()
                when (request) {
                    is TargetQueuePickerRequest.AddSongs ->
                        playerViewModel.openNewQueueDialog(
                            defaultTitle = request.titleHint ?: request.songs.firstOrNull()?.title.orEmpty(),
                            initialSongs = request.songs,
                            playImmediately = playImmediately,
                        )
                    is TargetQueuePickerRequest.MoveOrCopyFromQueue -> {
                        scope.launch {
                            val src = playerViewModel.multiQueueCoordinator.multiQueueRepository
                                .getQueueDetail(request.sourceQueueId) ?: return@launch
                            val picked = request.songIndices.mapNotNull { src.songs.getOrNull(it) }
                            if (picked.isNotEmpty()) {
                                playerViewModel.openNewQueueDialog(
                                    defaultTitle = request.label,
                                    initialSongs = picked,
                                    playImmediately = playImmediately,
                                )
                            }
                        }
                    }
                    is TargetQueuePickerRequest.MergeIntoTarget ->
                        playerViewModel.duplicateQueue(request.sourceQueueId)
                    is TargetQueuePickerRequest.MoreQueueOptions ->
                        playerViewModel.openNewQueueDialog(
                            defaultTitle = request.titleHint ?: request.songs.firstOrNull()?.title.orEmpty(),
                            initialSongs = request.songs,
                            playImmediately = playImmediately,
                        )
                }
            },
            onSplitFromHere = if (request is TargetQueuePickerRequest.MoreQueueOptions &&
                request.sourceQueueId != null &&
                request.songIndices.size == 1 &&
                request.sourceTrackCount > 1
            ) {
                {
                    playerViewModel.dismissTargetQueuePicker()
                    playerViewModel.openSplitQueueDialog(
                        sourceQueueId = request.sourceQueueId,
                        sourceTitle = request.sourceQueueTitle.orEmpty(),
                        splitIndex = request.songIndices.first(),
                        includeSplitTrack = true,
                        defaultTitle = context.getString(
                            R.string.queue_split_part_suffix,
                            request.sourceQueueTitle.orEmpty()
                        ),
                    )
                }
            } else null,
        )
    }

    newQueueRequest?.let { req ->
        NewQueueDialog(
            defaultTitle = req.defaultTitle,
            initialSongCount = req.initialSongs.size,
            onDismiss = playerViewModel::dismissNewQueueDialog,
            onConfirm = { name, playNow ->
                playerViewModel.createCustomQueue(
                    title = name,
                    initialSongs = req.initialSongs,
                    playImmediately = playNow,
                )
            },
            defaultPlayImmediately = req.playImmediately,
        )
    }

    splitQueueRequest?.let { req ->
        SplitQueueDialog(
            request = req,
            totalSourceTracks = allQueues.firstOrNull { it.queueId == req.sourceQueueId }?.trackCount ?: (req.splitIndex + 1),
            onDismiss = playerViewModel::dismissSplitQueueDialog,
            onConfirm = { newTitle, removeFromSource ->
                playerViewModel.splitQueueFromTrack(
                    sourceQueueId = req.sourceQueueId,
                    splitIndex = req.splitIndex,
                    includeSplitTrack = req.includeSplitTrack,
                    newTitle = newTitle,
                    removeFromSource = removeFromSource,
                )
            },
        )
    }

    unpinEvictRequest?.let { req ->
        MusicLiDialog(
            onDismissRequest = playerViewModel::dismissUnpinEvictConfirm,
            icon = Icons.Rounded.DeleteOutline,
            title = stringResource(R.string.unpin_evict_dialog_title, req.queueTitle),
            confirmText = stringResource(R.string.unpin_evict_confirm),
            onConfirm = { playerViewModel.confirmUnpinQueue(req.queueId) },
            dismissText = stringResource(R.string.cancel),
            onDismiss = playerViewModel::dismissUnpinEvictConfirm,
        ) {
            Text(
                text = stringResource(R.string.unpin_evict_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    renameTarget?.let { queue ->
        RenameQueueDialog(
            initialTitle = queue.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                playerViewModel.renameQueue(queue.queueId, newTitle)
                renameTarget = null
            },
        )
    }

    optionsTarget?.let { queue ->
        QueueOptionsDialog(
            queue = queue,
            allQueues = allQueues,
            onDismiss = { optionsTarget = null },
            onSave = { syncMode, finishAction, chainTargetId ->
                if (queue.sourceType == QueueSourceType.FOLDER || queue.sourceType == QueueSourceType.PLAYLIST) {
                    playerViewModel.setQueueSyncMode(queue.queueId, syncMode)
                }
                playerViewModel.setQueueFinishAction(queue.queueId, finishAction, chainTargetId)
                optionsTarget = null
            },
        )
    }

    savePlaylistSongs?.let { (defaultName, songs) ->
        SaveQueueAsPlaylistSheet(
            songs = songs.toImmutableList(),
            defaultName = "$defaultName Queue",
            onDismiss = { savePlaylistSongs = null },
            onConfirm = { name, selectedIds ->
                val orderedSelection = songs.filter { selectedIds.contains(it.id) }.map { it.id }
                if (orderedSelection.isNotEmpty()) {
                    playlistViewModel.createPlaylist(
                        name = name,
                        songIds = orderedSelection,
                        isQueueGenerated = true,
                    )
                }
                savePlaylistSongs = null
            },
        )
    }

    lockPrompt?.let { prompt ->
        MusicLiDialog(
            onDismissRequest = playerViewModel::dismissLockPrompt,
            icon = Icons.Rounded.Lock,
            title = "Queue is locked",
            confirmText = "Unlock & Continue",
            onConfirm = playerViewModel::resolveLockPromptUnlock,
            neutralText = "Play in New Queue",
            onNeutral = playerViewModel::resolveLockPromptPlayInNewQueue,
            dismissText = "Cancel",
            onDismiss = playerViewModel::dismissLockPrompt,
        ) {
            Text(
                text = "\"${prompt.queueTitle}\" has Strict Cursor Lock enabled. Unlock it to ${prompt.actionLabel}, or play in a new queue.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    exploreSearchSong?.let { song ->
        ExploreSearchTapDialog(
            songTitle = song.title,
            onDismiss = playerViewModel::dismissExploreSearchPrompt,
            onChoose = { action, playInNew, rememberChoice ->
                playerViewModel.resolveExploreSearchPrompt(
                    chosenAction = action,
                    playInNewQueue = playInNew,
                    rememberChoice = rememberChoice,
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TargetQueuePickerBottomSheet(
    request: TargetQueuePickerRequest,
    queues: List<PlaybackQueueSummary>,
    onDismiss: () -> Unit,
    onPickQueue: (PlaybackQueueSummary, playNext: Boolean, removeFromSource: Boolean) -> Unit,
    onCreateNewQueueAndApply: (playImmediately: Boolean) -> Unit,
    onSplitFromHere: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxSheetH = (LocalConfiguration.current.screenHeightDp.dp * 0.76f).coerceAtLeast(320.dp)
    var insertPlayNext by rememberSaveable(request) {
        mutableStateOf(
            when (request) {
                is TargetQueuePickerRequest.AddSongs -> request.playNext
                is TargetQueuePickerRequest.MoreQueueOptions -> request.playNext
                else -> false
            }
        )
    }
    var removeFromSource by rememberSaveable(request) {
        mutableStateOf(false)
    }
    val hasSourceContext = request is TargetQueuePickerRequest.MoreQueueOptions &&
        request.sourceQueueId != null &&
        request.songIndices.isNotEmpty()

    val excludedId = when (request) {
        is TargetQueuePickerRequest.MergeIntoTarget -> request.sourceQueueId
        is TargetQueuePickerRequest.MoveOrCopyFromQueue ->
            if (request.removeFromSource) request.sourceQueueId else null
        is TargetQueuePickerRequest.AddSongs -> null
        is TargetQueuePickerRequest.MoreQueueOptions ->
            if (hasSourceContext && removeFromSource) request.sourceQueueId else null
    }
    val candidateQueues = remember(queues, excludedId) {
        queues.filter { it.queueId != excludedId }
    }

    val headerTitle = when (request) {
        is TargetQueuePickerRequest.AddSongs -> stringResource(R.string.queue_target_picker_add_title)
        is TargetQueuePickerRequest.MoveOrCopyFromQueue ->
            if (request.removeFromSource) {
                stringResource(R.string.queue_target_picker_move_title)
            } else {
                stringResource(R.string.queue_target_picker_copy_title)
            }
        is TargetQueuePickerRequest.MergeIntoTarget -> "Merge \"${request.sourceTitle}\" into..."
        is TargetQueuePickerRequest.MoreQueueOptions -> stringResource(R.string.queue_options_sheet_title)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxSheetH)
                    .padding(bottom = navBottom + 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (request !is TargetQueuePickerRequest.MoreQueueOptions) {
                        FilledTonalButton(
                            onClick = { onCreateNewQueueAndApply(false) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_new_queue))
                        }
                    }
                }

                if (request is TargetQueuePickerRequest.MoreQueueOptions) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onCreateNewQueueAndApply(true) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.queue_multi_select_play_new),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        FilledTonalButton(
                            onClick = { onCreateNewQueueAndApply(false) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_new_queue),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (onSplitFromHere != null) {
                            FilledTonalButton(
                                onClick = onSplitFromHere,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                ),
                            ) {
                                Icon(Icons.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_split_queue_here),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    if (hasSourceContext) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (!removeFromSource) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable { removeFromSource = false }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.queue_mode_copy), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (removeFromSource) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable { removeFromSource = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.DriveFileMove, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.queue_mode_move), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

            if (request !is TargetQueuePickerRequest.MergeIntoTarget) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (!insertPlayNext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable { insertPlayNext = false }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to end", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (insertPlayNext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable { insertPlayNext = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play next", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(candidateQueues, key = { it.queueId }) { queue ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onPickQueue(queue, insertPlayNext, removeFromSource) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QueueArtworkCollage(
                                artworkUris = queue.artworkUris,
                                fallbackIcon = queue.sourceType.sourceIcon(),
                                size = 44.dp,
                                shape = RoundedCornerShape(10.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = queue.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (queue.isLocked) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = stringResource(R.string.cd_queue_locked),
                                            tint = QueueSemanticPalette.lockedTint(),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${queue.trackCount} tracks • ${queue.sourceType.displayLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun NewQueueDialog(
    defaultTitle: String,
    initialSongCount: Int,
    defaultPlayImmediately: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (title: String, playImmediately: Boolean) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(defaultTitle) }
    var playNow by rememberSaveable { mutableStateOf(defaultPlayImmediately && initialSongCount > 0) }

    MusicLiDialog(
        onDismissRequest = onDismiss,
        icon = Icons.AutoMirrored.Rounded.QueueMusic,
        title = "Create new queue",
        confirmText = "Create",
        confirmEnabled = title.isNotBlank(),
        onConfirm = { onConfirm(title.trim(), playNow) },
        dismissText = "Cancel",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Queue name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (initialSongCount > 0) {
                Text(
                    text = "Includes $initialSongCount selected track(s). New queues are automatically pinned.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { playNow = !playNow }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = playNow, onCheckedChange = { playNow = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Play immediately", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun RenameQueueDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }

    MusicLiDialog(
        onDismissRequest = onDismiss,
        title = "Rename queue",
        confirmText = "Save",
        confirmEnabled = title.isNotBlank(),
        onConfirm = { onConfirm(title.trim()) },
        dismissText = "Cancel",
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Queue name") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun QueueOptionsDialog(
    queue: PlaybackQueueSummary,
    allQueues: List<PlaybackQueueSummary>,
    onDismiss: () -> Unit,
    onSave: (QueueSyncMode, QueueFinishAction, String?) -> Unit,
) {
    val supportsSyncMode = queue.sourceType == QueueSourceType.FOLDER || queue.sourceType == QueueSourceType.PLAYLIST
    var syncMode by rememberSaveable { mutableStateOf(queue.syncMode) }
    var finishAction by rememberSaveable { mutableStateOf(queue.finishAction) }
    var chainTargetId by rememberSaveable { mutableStateOf(queue.chainTargetQueueId) }
    val chainCandidates = remember(allQueues, queue.queueId) {
        allQueues.filter { it.queueId != queue.queueId && it.trackCount > 0 }
    }

    MusicLiDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.action_queue_options),
        confirmText = stringResource(R.string.apply),
        onConfirm = { onSave(syncMode, finishAction, chainTargetId) },
        dismissText = stringResource(R.string.cancel),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (supportsSyncMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            syncMode = if (syncMode == QueueSyncMode.LIVE_SYNC) {
                                QueueSyncMode.FROZEN_SNAPSHOT
                            } else {
                                QueueSyncMode.LIVE_SYNC
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-sync with ${queue.sourceType.displayLabel.lowercase()}", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (syncMode == QueueSyncMode.LIVE_SYNC) {
                                "Appends new files and removes deleted ones on resume"
                            } else {
                                "Frozen snapshot — preserves exact list as queued"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = syncMode == QueueSyncMode.LIVE_SYNC,
                        onCheckedChange = { checked ->
                            syncMode = if (checked) QueueSyncMode.LIVE_SYNC else QueueSyncMode.FROZEN_SNAPSHOT
                        }
                    )
                }
                HorizontalDivider()
            }

            Text(
                text = stringResource(R.string.setcat_queue_finish_action_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            QueueFinishAction.entries.forEach { action ->
                val actionDesc = when (action) {
                    QueueFinishAction.STOP -> stringResource(R.string.setcat_finish_stop_desc)
                    QueueFinishAction.CHAIN_NEXT_QUEUE -> stringResource(R.string.setcat_finish_chain_desc)
                    QueueFinishAction.CONTINUE_SMART_MIX -> stringResource(R.string.setcat_finish_smart_mix_desc)
                    QueueFinishAction.CONTINUE_ALL_SONGS -> stringResource(R.string.setcat_finish_all_songs_desc)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { finishAction = action }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = finishAction == action, onClick = { finishAction = action })
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(action.displayLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = actionDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (finishAction == QueueFinishAction.CHAIN_NEXT_QUEUE && chainCandidates.isNotEmpty()) {
                Text(
                    text = "Target queue (optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                chainCandidates.forEach { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                chainTargetId = if (chainTargetId == target.queueId) null else target.queueId
                            }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = chainTargetId == target.queueId,
                            onClick = {
                                chainTargetId = if (chainTargetId == target.queueId) null else target.queueId
                            }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = target.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitQueueDialog(
    request: SplitQueueDialogRequest,
    totalSourceTracks: Int,
    onDismiss: () -> Unit,
    onConfirm: (newTitle: String, removeFromSource: Boolean) -> Unit,
) {
    val defaultName = request.defaultTitle.ifBlank {
        stringResource(R.string.queue_split_part_suffix, request.sourceTitle)
    }
    var title by rememberSaveable(request) { mutableStateOf(defaultName) }
    var removeFromSource by rememberSaveable(request) { mutableStateOf(true) }
    val splitCount = (totalSourceTracks - request.splitIndex - if (request.includeSplitTrack) 0 else 1).coerceAtLeast(1)

    MusicLiDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.CallSplit,
        title = stringResource(R.string.split_queue_dialog_title),
        confirmText = stringResource(R.string.split_queue_confirm),
        confirmEnabled = title.isNotBlank(),
        onConfirm = { onConfirm(title.trim(), removeFromSource) },
        dismissText = stringResource(R.string.cancel),
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(
                    R.string.split_queue_dialog_subtitle,
                    request.splitIndex + if (request.includeSplitTrack) 1 else 2,
                    splitCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.split_queue_name_label)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { removeFromSource = !removeFromSource }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = removeFromSource, onCheckedChange = { removeFromSource = it })
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.split_queue_remove_from_source, request.sourceTitle),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ExploreSearchTapDialog(
    songTitle: String,
    onDismiss: () -> Unit,
    onChoose: (action: ExploreSearchTapBehavior?, playInNewQueue: Boolean, rememberChoice: Boolean) -> Unit,
) {
    var rememberChoice by rememberSaveable { mutableStateOf(false) }

    MusicLiDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Rounded.Explore,
        title = "Explore queue is active",
        dismissText = "Cancel",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "How should \"$songTitle\" be played?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                onClick = { onChoose(ExploreSearchTapBehavior.PLAY_NEXT, false, rememberChoice) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Play next in Explore queue")
            }
            FilledTonalButton(
                onClick = { onChoose(ExploreSearchTapBehavior.ADD_TO_END, false, rememberChoice) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Add to end of Explore queue")
            }
            OutlinedButton(
                onClick = { onChoose(ExploreSearchTapBehavior.REPLACE, false, rememberChoice) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Replace Explore queue")
            }
            OutlinedButton(
                onClick = { onChoose(null, true, false) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Play in new custom queue")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { rememberChoice = !rememberChoice }
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                Spacer(Modifier.width(6.dp))
                Text("Remember my choice", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * Shared Sort & Clean Up bottom sheet used by both [QueueBottomSheet] and [EmbeddedQueuePane].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueToolsBottomSheet(
    onDismiss: () -> Unit,
    onSort: (QueueSortOption) -> Unit,
    onReverse: () -> Unit,
    onDeduplicate: () -> Unit,
    onClearPlayed: () -> Unit,
    onSplitRemaining: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = navBottom + 20.dp)
            ) {
                Text(
                    text = stringResource(R.string.action_queue_tools),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )

                if (onSplitRemaining != null) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.queue_tools_split_remaining)) },
                        leadingContent = { Icon(Icons.Rounded.CallSplit, contentDescription = null) },
                        modifier = Modifier.clickable {
                            onDismiss()
                            onSplitRemaining()
                        }
                    )
                }

                ListItem(
                    headlineContent = { Text(stringResource(R.string.queue_tools_clear_played_title)) },
                    supportingContent = { Text(stringResource(R.string.queue_tools_clear_played_subtitle)) },
                    leadingContent = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onClearPlayed()
                        onDismiss()
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.queue_tools_deduplicate)) },
                    leadingContent = { Icon(Icons.Rounded.FilterNone, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onDeduplicate()
                        onDismiss()
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.queue_tools_reverse)) },
                    leadingContent = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onReverse()
                        onDismiss()
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    text = stringResource(R.string.queue_tools_sort_by),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                QueueSortOption.entries.forEach { option ->
                    ListItem(
                        headlineContent = { Text(option.displayLabel) },
                        leadingContent = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null) },
                        modifier = Modifier.clickable {
                            onSort(option)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}
