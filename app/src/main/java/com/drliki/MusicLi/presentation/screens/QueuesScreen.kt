package com.drliki.MusicLi.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.MiniPlayerHeight
import com.drliki.MusicLi.presentation.components.SaveQueueAsPlaylistSheet
import com.drliki.MusicLi.presentation.components.SmartImage
import com.drliki.MusicLi.presentation.components.SmartImageCompactListTargetSize
import com.drliki.MusicLi.presentation.components.queue.QueueArtworkCollage
import com.drliki.MusicLi.presentation.components.queue.QueueExplorerContent
import com.drliki.MusicLi.presentation.components.queue.QueueOptionsDialog
import com.drliki.MusicLi.presentation.components.queue.QueueSemanticBadge
import com.drliki.MusicLi.presentation.components.queue.QueueSemanticPalette
import com.drliki.MusicLi.presentation.components.queue.QueueToolsBottomSheet
import com.drliki.MusicLi.presentation.components.queue.RenameQueueDialog
import com.drliki.MusicLi.presentation.components.queue.formatQueueCursorLine
import com.drliki.MusicLi.presentation.components.queue.formatQueueRemainingSummary
import com.drliki.MusicLi.presentation.components.queue.formatQueueSpeedLabel
import com.drliki.MusicLi.presentation.components.queue.sourceIcon
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlaylistViewModel
import com.drliki.MusicLi.ui.theme.RoundedSans
import com.drliki.MusicLi.utils.formatDuration
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

/**
 * Full-page Saved Queues browser launched from the navigation drawer or rail.
 * Displays an adaptive two-pane peek & track-edit workspace on tablets and foldables (>= 840dp).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueuesScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
) {
    val allQueues by playerViewModel.allQueues.collectAsStateWithLifecycle()
    val playerUiState by playerViewModel.playerUiState.collectAsStateWithLifecycle()
    val activeQueueSummary by playerViewModel.activeQueueSummary.collectAsStateWithLifecycle()
    val peekedQueueDetail by playerViewModel.peekedQueueDetail.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasMiniPlayer = stablePlayerState.currentSong != null
    val listBottomPad = navBottom + if (hasMiniPlayer) MiniPlayerHeight + 16.dp else 20.dp

    var selectedTwoPaneQueueId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<PlaybackQueueSummary?>(null) }
    var optionsTarget by remember { mutableStateOf<PlaybackQueueSummary?>(null) }
    var savePlaylistTarget by remember { mutableStateOf<Pair<String, List<Song>>?>(null) }
    var showToolsForQueueId by remember { mutableStateOf<Pair<String, PlaybackQueueSummary>?>(null) }

    val effectivePreviewId = remember(selectedTwoPaneQueueId, allQueues, playerUiState.currentQueueId) {
        when {
            selectedTwoPaneQueueId != null && allQueues.any { it.queueId == selectedTwoPaneQueueId } ->
                selectedTwoPaneQueueId
            playerUiState.currentQueueId.isNotBlank() && allQueues.any { it.queueId == playerUiState.currentQueueId } ->
                playerUiState.currentQueueId
            else -> allQueues.firstOrNull()?.queueId
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.queues_screen_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.queues_screen_subtitle_count, allQueues.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_navigate_back)
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { playerViewModel.openNewQueueDialog() },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_new_queue), fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                windowInsets = WindowInsets.statusBars
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            DisposableEffect(playerViewModel) {
                onDispose {
                    if (!playerViewModel.pendingOpenQueueSheet.value) {
                        playerViewModel.closePeekQueue()
                    }
                }
            }
            val isTwoPane = maxWidth >= 840.dp

            LaunchedEffect(isTwoPane, effectivePreviewId, playerUiState.currentQueueId) {
                if (isTwoPane && effectivePreviewId != null && effectivePreviewId != playerUiState.currentQueueId) {
                    playerViewModel.peekQueue(effectivePreviewId)
                }
            }

            if (isTwoPane) {
                Row(
                    modifier = Modifier.fillMaxSize()
                ) {
                    QueueExplorerContent(
                        queues = allQueues,
                        activeQueueId = playerUiState.currentQueueId,
                        selectedPeekQueueId = effectivePreviewId,
                        isTwoPanePreview = true,
                        showHeader = false,
                        onCardClickOverride = { queue ->
                            selectedTwoPaneQueueId = queue.queueId
                            if (queue.queueId == playerUiState.currentQueueId) {
                                playerViewModel.closePeekQueue()
                            } else {
                                playerViewModel.peekQueue(queue.queueId)
                            }
                        },
                        onResumeQueue = { queue -> playerViewModel.resumeQueue(queue.queueId) },
                        onPeekQueue = { queue ->
                            selectedTwoPaneQueueId = queue.queueId
                            playerViewModel.peekQueue(queue.queueId)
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
                                val detail = playerViewModel.multiQueueCoordinator.multiQueueRepository
                                    .getQueueDetail(queue.queueId)
                                if (detail != null && detail.songs.isNotEmpty()) {
                                    savePlaylistTarget = queue.title to detail.songs
                                } else {
                                    playerViewModel.sendToast("Queue has no songs to save")
                                }
                            }
                        },
                        onOpenQueueOptions = { queue -> optionsTarget = queue },
                        onDeleteQueue = { queue -> playerViewModel.deleteQueue(queue.queueId) },
                        bottomListPadding = PaddingValues(start = 16.dp, end = 12.dp, top = 8.dp, bottom = listBottomPad),
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight()
                    )

                    VerticalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxHeight()
                    )

                    val previewSummary = when {
                        effectivePreviewId == null -> null
                        effectivePreviewId == playerUiState.currentQueueId ->
                            activeQueueSummary ?: allQueues.firstOrNull { it.queueId == effectivePreviewId }
                        else ->
                            peekedQueueDetail?.summary?.takeIf { it.queueId == effectivePreviewId }
                                ?: allQueues.firstOrNull { it.queueId == effectivePreviewId }
                    }
                    val previewIsActive = previewSummary != null && previewSummary.queueId == playerUiState.currentQueueId
                    val previewSongs = when {
                        previewIsActive -> playerUiState.currentPlaybackQueue
                        previewSummary != null && peekedQueueDetail?.summary?.queueId == previewSummary.queueId ->
                            peekedQueueDetail!!.songs
                        else -> emptyList()
                    }
                    val previewCursorIndex = when {
                        previewIsActive -> {
                            val liveIdx = stablePlayerState.currentMediaItemIndex
                            if (liveIdx in previewSongs.indices) liveIdx else (previewSummary?.safeCurrentIndex ?: 0)
                        }
                        else -> previewSummary?.safeCurrentIndex ?: 0
                    }

                    TwoPaneQueuePreviewPanel(
                        summary = previewSummary,
                        songs = previewSongs,
                        cursorIndex = previewCursorIndex,
                        isActive = previewIsActive,
                        bottomPadding = listBottomPad,
                        onResume = {
                            if (previewSummary != null) {
                                playerViewModel.resumeQueue(previewSummary.queueId)
                            }
                        },
                        onOpenTools = {
                            if (previewSummary != null) {
                                showToolsForQueueId = previewSummary.queueId to previewSummary
                            }
                        },
                        onPlayTrackAt = { song, index ->
                            if (previewSummary != null) {
                                if (previewIsActive) {
                                    playerViewModel.showAndPlaySong(
                                        song = song,
                                        contextSongs = previewSongs,
                                        queueName = previewSummary.title,
                                        playlistId = previewSummary.playlistId,
                                        indexInQueue = index,
                                        queueDescriptor = QueueContextDescriptor(
                                            queueId = previewSummary.queueId,
                                            title = previewSummary.title,
                                            sourceType = previewSummary.sourceType,
                                            contextRef = previewSummary.contextRef,
                                            playlistId = previewSummary.playlistId,
                                            defaultSyncMode = previewSummary.syncMode,
                                        ),
                                    )
                                } else {
                                    playerViewModel.playFromPeekedQueue(song, index)
                                }
                            }
                        },
                        onMoveTrack = { fromIdx, toIdx ->
                            if (previewSummary != null) {
                                if (previewIsActive) {
                                    playerViewModel.reorderQueueItem(fromIdx, toIdx)
                                } else {
                                    playerViewModel.reorderAnyQueueItem(previewSummary.queueId, fromIdx, toIdx)
                                }
                            }
                        },
                        onCopyTrackToQueue = { song, index ->
                            if (previewSummary != null) {
                                playerViewModel.requestMoveOrCopySong(
                                    sourceQueueId = previewSummary.queueId,
                                    songIndex = index,
                                    songTitle = song.title,
                                    removeFromSource = false,
                                )
                            }
                        },
                        onMoveTrackToQueue = { song, index ->
                            if (previewSummary != null) {
                                playerViewModel.requestMoveOrCopySong(
                                    sourceQueueId = previewSummary.queueId,
                                    songIndex = index,
                                    songTitle = song.title,
                                    removeFromSource = true,
                                )
                            }
                        },
                        onSplitFromTrack = { index ->
                            if (previewSummary != null) {
                                playerViewModel.openSplitQueueDialog(
                                    sourceQueueId = previewSummary.queueId,
                                    sourceTitle = previewSummary.title,
                                    splitIndex = index,
                                    includeSplitTrack = true,
                                    defaultTitle = context.getString(R.string.queue_split_part_suffix, previewSummary.title),
                                )
                            }
                        },
                        onRemoveTrack = { song, index ->
                            if (previewSummary != null) {
                                if (previewIsActive) {
                                    playerViewModel.removeSongFromQueue(song.id, index)
                                } else {
                                    playerViewModel.removeSongFromAnyQueue(previewSummary.queueId, song.id, index)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                    )
                }
            } else {
                QueueExplorerContent(
                    queues = allQueues,
                    activeQueueId = playerUiState.currentQueueId,
                    showHeader = false,
                    onResumeQueue = { queue -> playerViewModel.resumeQueue(queue.queueId) },
                    onPeekQueue = { queue ->
                        playerViewModel.peekQueue(queue.queueId)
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
                            val detail = playerViewModel.multiQueueCoordinator.multiQueueRepository
                                .getQueueDetail(queue.queueId)
                            if (detail != null && detail.songs.isNotEmpty()) {
                                savePlaylistTarget = queue.title to detail.songs
                            } else {
                                playerViewModel.sendToast("Queue has no songs to save")
                            }
                        }
                    },
                    onOpenQueueOptions = { queue -> optionsTarget = queue },
                    onDeleteQueue = { queue -> playerViewModel.deleteQueue(queue.queueId) },
                    bottomListPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = listBottomPad),
                    modifier = Modifier.fillMaxSize()
                )
            }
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

    savePlaylistTarget?.let { (defaultName, songs) ->
        SaveQueueAsPlaylistSheet(
            songs = songs.toImmutableList(),
            defaultName = "$defaultName Queue",
            onDismiss = { savePlaylistTarget = null },
            onConfirm = { name, selectedIds ->
                val orderedSelection = songs.filter { selectedIds.contains(it.id) }.map { it.id }
                if (orderedSelection.isNotEmpty()) {
                    playlistViewModel.createPlaylist(
                        name = name,
                        songIds = orderedSelection,
                        isQueueGenerated = true,
                    )
                }
                savePlaylistTarget = null
            },
        )
    }

    showToolsForQueueId?.let { (queueId, summary) ->
        val splitIndex = if (queueId == playerUiState.currentQueueId) {
            stablePlayerState.currentMediaItemIndex.takeIf { it >= 0 } ?: summary.safeCurrentIndex
        } else {
            summary.safeCurrentIndex
        }
        QueueToolsBottomSheet(
            onDismiss = { showToolsForQueueId = null },
            onSort = { option -> playerViewModel.sortQueue(queueId, option) },
            onReverse = { playerViewModel.reverseQueue(queueId) },
            onDeduplicate = { playerViewModel.deduplicateQueue(queueId) },
            onClearPlayed = { playerViewModel.clearPlayedSongs(queueId) },
            onSelectPlayNextMode = playerViewModel::setPlayNextMode,
            onSplitRemaining = if (summary.trackCount > 1 && splitIndex < summary.trackCount - 1) {
                {
                    playerViewModel.openSplitQueueDialog(
                        sourceQueueId = queueId,
                        sourceTitle = summary.title,
                        splitIndex = splitIndex,
                        includeSplitTrack = false,
                        defaultTitle = context.getString(R.string.queue_split_part_suffix, summary.title),
                    )
                }
            } else {
                null
            },
        )
    }
}

@Composable
private fun TwoPaneQueuePreviewPanel(
    summary: PlaybackQueueSummary?,
    songs: List<Song>,
    cursorIndex: Int,
    isActive: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onResume: () -> Unit,
    onOpenTools: () -> Unit,
    onPlayTrackAt: (Song, Int) -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    onCopyTrackToQueue: (Song, Int) -> Unit,
    onMoveTrackToQueue: (Song, Int) -> Unit,
    onSplitFromTrack: (Int) -> Unit,
    onRemoveTrack: (Song, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    if (summary == null) {
        Box(
            modifier = modifier.padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.queues_screen_empty_peek),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        return
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QueueArtworkCollage(
                    artworkUris = summary.artworkUris,
                    fallbackIcon = summary.sourceType.sourceIcon(),
                    size = 64.dp,
                    shape = RoundedCornerShape(16.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = summary.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatQueueCursorLine(summary)} • ${formatQueueRemainingSummary(summary)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val speedLabel = formatQueueSpeedLabel(summary.playbackSpeed)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QueueSemanticBadge(
                            label = stringResource(
                                if (isActive) R.string.queue_badge_active else R.string.queue_badge_preview
                            ),
                            containerColor = if (isActive) QueueSemanticPalette.activeContainer() else QueueSemanticPalette.pinnedContainer(),
                            contentColor = if (isActive) QueueSemanticPalette.activeContent() else QueueSemanticPalette.pinnedContent(),
                        )
                        if (summary.isLocked) {
                            QueueSemanticBadge(
                                label = stringResource(R.string.queue_badge_locked),
                                containerColor = QueueSemanticPalette.lockedContainer(),
                                contentColor = QueueSemanticPalette.lockedContent(),
                            )
                        }
                        if (speedLabel != null) {
                            QueueSemanticBadge(
                                label = speedLabel,
                                containerColor = colors.surfaceContainerHighest,
                                contentColor = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                FilledTonalIconButton(
                    onClick = onOpenTools,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = stringResource(R.string.action_queue_tools))
                }
                Button(
                    onClick = onResume,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    enabled = summary.trackCount > 0,
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isActive) R.string.queue_badge_active else R.string.tile_resume_queue
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(
                items = songs,
                key = { idx, song -> "${summary.queueId}_${song.id}_$idx" }
            ) { index, song ->
                val isCurrent = index == cursorIndex
                var rowMenuExpanded by remember { mutableStateOf(false) }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isCurrent) {
                        colors.primaryContainer.copy(alpha = 0.52f)
                    } else {
                        colors.surfaceContainerLow
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPlayTrackAt(song, index) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isCurrent) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.width(26.dp)
                        )
                        SmartImage(
                            model = song.albumArtUriString,
                            contentDescription = null,
                            targetSize = SmartImageCompactListTargetSize,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerHigh)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isCurrent) colors.onPrimaryContainer else colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${song.displayArtist} • ${formatDuration(song.duration)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { rowMenuExpanded = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = rowMenuExpanded,
                                onDismissRequest = { rowMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tile_resume_queue)) },
                                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                    onClick = {
                                        rowMenuExpanded = false
                                        onPlayTrackAt(song, index)
                                    }
                                )
                                if (index > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Move up") },
                                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) },
                                        onClick = {
                                            rowMenuExpanded = false
                                            onMoveTrack(index, index - 1)
                                        }
                                    )
                                }
                                if (index < songs.lastIndex) {
                                    DropdownMenuItem(
                                        text = { Text("Move down") },
                                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                        onClick = {
                                            rowMenuExpanded = false
                                            onMoveTrack(index, index + 1)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_copy_to_queue)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                    onClick = {
                                        rowMenuExpanded = false
                                        onCopyTrackToQueue(song, index)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_move_to_queue)) },
                                    leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null) },
                                    onClick = {
                                        rowMenuExpanded = false
                                        onMoveTrackToQueue(song, index)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_split_queue_here)) },
                                    leadingIcon = { Icon(Icons.Rounded.CallSplit, null) },
                                    onClick = {
                                        rowMenuExpanded = false
                                        onSplitFromTrack(index)
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.remove_from_queue), color = colors.error) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.error) },
                                    onClick = {
                                        rowMenuExpanded = false
                                        onRemoveTrack(song, index)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
