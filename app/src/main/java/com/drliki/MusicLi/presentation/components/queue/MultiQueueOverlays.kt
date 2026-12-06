package com.drliki.MusicLi.presentation.components.queue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlaylistPlay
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val lockPrompt by playerViewModel.queueLockPrompt.collectAsStateWithLifecycle()
    val exploreSearchSong by playerViewModel.exploreSearchTapSong.collectAsStateWithLifecycle()

    var renameTarget by remember { mutableStateOf<PlaybackQueueSummary?>(null) }
    var optionsTarget by remember { mutableStateOf<PlaybackQueueSummary?>(null) }
    var savePlaylistSongs by remember { mutableStateOf<Pair<String, List<Song>>?>(null) }
    val scope = rememberCoroutineScope()

    if (showSwitcher) {
        QueueSwitcherBottomSheet(
            queues = allQueues,
            activeQueueId = playerUiState.currentQueueId,
            onDismiss = playerViewModel::dismissQueueSwitcher,
            onResumeQueue = { queue -> playerViewModel.resumeQueue(queue.queueId) },
            onPeekQueue = { queue ->
                playerViewModel.peekQueue(queue.queueId)
                playerViewModel.openQueueFromHome()
            },
            onCreateNewQueue = { playerViewModel.openNewQueueDialog() },
            onTogglePin = { queue -> playerViewModel.togglePinQueue(queue.queueId) },
            onToggleLock = { queue -> playerViewModel.toggleLockQueue(queue.queueId) },
            onRenameQueue = { queue -> renameTarget = queue },
            onDuplicateQueue = { queue -> playerViewModel.duplicateQueue(queue.queueId) },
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
            onPickQueue = { targetQueue, playNext ->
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
                }
            },
            onCreateNewQueueAndApply = {
                playerViewModel.dismissTargetQueuePicker()
                when (request) {
                    is TargetQueuePickerRequest.AddSongs ->
                        playerViewModel.openNewQueueDialog(
                            defaultTitle = request.titleHint ?: request.songs.firstOrNull()?.title.orEmpty(),
                            initialSongs = request.songs,
                            playImmediately = false,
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
                                    playImmediately = false,
                                )
                            }
                        }
                    }
                    is TargetQueuePickerRequest.MergeIntoTarget ->
                        playerViewModel.duplicateQueue(request.sourceQueueId)
                }
            },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetQueuePickerBottomSheet(
    request: TargetQueuePickerRequest,
    queues: List<PlaybackQueueSummary>,
    onDismiss: () -> Unit,
    onPickQueue: (PlaybackQueueSummary, playNext: Boolean) -> Unit,
    onCreateNewQueueAndApply: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxSheetH = (LocalConfiguration.current.screenHeightDp.dp * 0.72f).coerceAtLeast(300.dp)
    var insertPlayNext by rememberSaveable {
        mutableStateOf((request as? TargetQueuePickerRequest.AddSongs)?.playNext ?: false)
    }

    val excludedId = when (request) {
        is TargetQueuePickerRequest.MergeIntoTarget -> request.sourceQueueId
        is TargetQueuePickerRequest.MoveOrCopyFromQueue ->
            if (request.removeFromSource) request.sourceQueueId else null
        is TargetQueuePickerRequest.AddSongs -> null
    }
    val candidateQueues = remember(queues, excludedId) {
        queues.filter { it.queueId != excludedId }
    }

    val headerTitle = when (request) {
        is TargetQueuePickerRequest.AddSongs -> "Add to queue..."
        is TargetQueuePickerRequest.MoveOrCopyFromQueue ->
            if (request.removeFromSource) "Move to queue..." else "Copy to queue..."
        is TargetQueuePickerRequest.MergeIntoTarget -> "Merge \"${request.sourceTitle}\" into..."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                FilledTonalButton(
                    onClick = onCreateNewQueueAndApply,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Queue")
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
                            .clickable { onPickQueue(queue, insertPlayNext) }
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
                                            contentDescription = "Locked",
                                            tint = MaterialTheme.colorScheme.tertiary,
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
private fun RenameQueueDialog(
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
private fun QueueOptionsDialog(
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
        title = "Queue options",
        confirmText = "Apply",
        onConfirm = { onSave(syncMode, finishAction, chainTargetId) },
        dismissText = "Cancel",
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

            Text("When queue finishes (Repeat off)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            QueueFinishAction.entries.forEach { action ->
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
                    Text(action.displayLabel, style = MaterialTheme.typography.bodyMedium)
                }
            }

            if (finishAction == QueueFinishAction.CHAIN_NEXT_QUEUE && chainCandidates.isNotEmpty()) {
                Text("Target queue (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                chainCandidates.take(6).forEach { target ->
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
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = navBottom + 20.dp)
        ) {
            Text(
                text = "Sort & clean up queue",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            ListItem(
                headlineContent = { Text("Clear already-played tracks") },
                supportingContent = { Text("Remove tracks before the current song") },
                leadingContent = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
                modifier = Modifier.clickable {
                    onClearPlayed()
                    onDismiss()
                }
            )
            ListItem(
                headlineContent = { Text("Remove duplicate tracks") },
                leadingContent = { Icon(Icons.Rounded.FilterNone, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDeduplicate()
                    onDismiss()
                }
            )
            ListItem(
                headlineContent = { Text("Reverse queue order") },
                leadingContent = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                modifier = Modifier.clickable {
                    onReverse()
                    onDismiss()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text(
                text = "Sort queue by",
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
