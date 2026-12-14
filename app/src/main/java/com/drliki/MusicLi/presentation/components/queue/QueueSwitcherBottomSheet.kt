package com.drliki.MusicLi.presentation.components.queue

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.QueueSwitcherSortOption
import com.drliki.MusicLi.presentation.components.MusicLiDialog
import com.drliki.MusicLi.ui.theme.RoundedSans

enum class QueueSwitcherFilter {
    ALL,
    PINNED,
    CUSTOM,
    FOLDERS,
    ALBUMS_ARTISTS,
    PLAYLISTS,
    MIXES,
    EXPLORE,
    CLOUD;

    @Composable
    fun localizedLabel(): String = when (this) {
        ALL -> stringResource(R.string.queue_filter_all)
        PINNED -> stringResource(R.string.queue_filter_pinned)
        CUSTOM -> stringResource(R.string.queue_filter_custom)
        FOLDERS -> stringResource(R.string.queue_filter_folders)
        ALBUMS_ARTISTS -> stringResource(R.string.queue_filter_albums_artists)
        PLAYLISTS -> stringResource(R.string.queue_filter_playlists)
        MIXES -> stringResource(R.string.queue_filter_mixes)
        EXPLORE -> stringResource(R.string.queue_filter_explore)
        CLOUD -> stringResource(R.string.queue_filter_cloud)
    }
}

@Composable
private fun QueueSwitcherSortOption.localizedLabel(): String = when (this) {
    QueueSwitcherSortOption.RECENT -> stringResource(R.string.queue_sort_recent)
    QueueSwitcherSortOption.PINNED_FIRST -> stringResource(R.string.queue_sort_pinned)
    QueueSwitcherSortOption.TITLE_ASC -> stringResource(R.string.queue_sort_title)
    QueueSwitcherSortOption.MOST_TRACKS -> stringResource(R.string.queue_sort_tracks)
    QueueSwitcherSortOption.REMAINING_TIME -> stringResource(R.string.queue_sort_remaining)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSwitcherBottomSheet(
    queues: List<PlaybackQueueSummary>,
    activeQueueId: String,
    onDismiss: () -> Unit,
    onResumeQueue: (PlaybackQueueSummary) -> Unit,
    onPeekQueue: (PlaybackQueueSummary) -> Unit,
    onCreateNewQueue: () -> Unit,
    onTogglePin: (PlaybackQueueSummary) -> Unit,
    onToggleLock: (PlaybackQueueSummary) -> Unit,
    onRenameQueue: (PlaybackQueueSummary) -> Unit,
    onDuplicateQueue: (PlaybackQueueSummary) -> Unit,
    onSplitFromCurrent: (PlaybackQueueSummary) -> Unit = {},
    onMergeQueue: (PlaybackQueueSummary) -> Unit,
    onSaveAsPlaylist: (PlaybackQueueSummary) -> Unit,
    onOpenQueueOptions: (PlaybackQueueSummary) -> Unit,
    onDeleteQueue: (PlaybackQueueSummary) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val config = LocalConfiguration.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val maxSheetHeight = (config.screenHeightDp.dp - statusTop - 24.dp).coerceAtLeast(360.dp)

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
            QueueExplorerContent(
                queues = queues,
                activeQueueId = activeQueueId,
                onResumeQueue = onResumeQueue,
                onPeekQueue = onPeekQueue,
                onCreateNewQueue = onCreateNewQueue,
                onTogglePin = onTogglePin,
                onToggleLock = onToggleLock,
                onRenameQueue = onRenameQueue,
                onDuplicateQueue = onDuplicateQueue,
                onSplitFromCurrent = onSplitFromCurrent,
                onMergeQueue = onMergeQueue,
                onSaveAsPlaylist = onSaveAsPlaylist,
                onOpenQueueOptions = onOpenQueueOptions,
                onDeleteQueue = onDeleteQueue,
                showHeader = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxSheetHeight)
                    .padding(bottom = navBottom + 12.dp),
            )
        }
    }
}

/**
 * Shared saved-queue browser (Search + Sort + Filter + Multi-select bulk bar + Clear unpinned)
 * used by both [QueueSwitcherBottomSheet] and the dedicated [QueuesScreen].
 */
@Composable
fun QueueExplorerContent(
    queues: List<PlaybackQueueSummary>,
    activeQueueId: String,
    onResumeQueue: (PlaybackQueueSummary) -> Unit,
    onPeekQueue: (PlaybackQueueSummary) -> Unit,
    onCreateNewQueue: () -> Unit,
    onTogglePin: (PlaybackQueueSummary) -> Unit,
    onToggleLock: (PlaybackQueueSummary) -> Unit,
    onRenameQueue: (PlaybackQueueSummary) -> Unit,
    onDuplicateQueue: (PlaybackQueueSummary) -> Unit,
    onSplitFromCurrent: (PlaybackQueueSummary) -> Unit,
    onMergeQueue: (PlaybackQueueSummary) -> Unit,
    onSaveAsPlaylist: (PlaybackQueueSummary) -> Unit,
    onOpenQueueOptions: (PlaybackQueueSummary) -> Unit,
    onDeleteQueue: (PlaybackQueueSummary) -> Unit,
    modifier: Modifier = Modifier,
    selectedPeekQueueId: String? = null,
    isTwoPanePreview: Boolean = false,
    showHeader: Boolean = true,
    onCardClickOverride: ((PlaybackQueueSummary) -> Unit)? = null,
    bottomListPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(QueueSwitcherFilter.ALL) }
    var sortOption by rememberSaveable { mutableStateOf(QueueSwitcherSortOption.RECENT) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var isSelectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedQueueIds by remember { mutableStateOf(emptySet<String>()) }
    var showClearUnpinnedConfirm by rememberSaveable { mutableStateOf(false) }

    val clearableUnpinned = remember(queues, activeQueueId) {
        queues.filter { !it.isPinned && !it.isLocked && it.queueId != activeQueueId && !it.isActive }
    }

    val filteredQueues = remember(queues, searchQuery, selectedFilter, sortOption) {
        val base = queues.filter { queue ->
            val matchesFilter = when (selectedFilter) {
                QueueSwitcherFilter.ALL -> true
                QueueSwitcherFilter.PINNED -> queue.isPinned
                QueueSwitcherFilter.CUSTOM -> queue.sourceType == QueueSourceType.CUSTOM
                QueueSwitcherFilter.FOLDERS -> queue.sourceType == QueueSourceType.FOLDER
                QueueSwitcherFilter.ALBUMS_ARTISTS ->
                    queue.sourceType == QueueSourceType.ALBUM || queue.sourceType == QueueSourceType.ARTIST
                QueueSwitcherFilter.PLAYLISTS -> queue.sourceType == QueueSourceType.PLAYLIST
                QueueSwitcherFilter.MIXES -> queue.sourceType == QueueSourceType.MIX
                QueueSwitcherFilter.EXPLORE -> queue.sourceType == QueueSourceType.EXPLORE
                QueueSwitcherFilter.CLOUD ->
                    queue.hasStreamingItems ||
                        queue.sourceType == QueueSourceType.JELLYFIN ||
                        queue.sourceType == QueueSourceType.NAVIDROME
            }
            val matchesQuery = searchQuery.isBlank() ||
                queue.title.contains(searchQuery, ignoreCase = true) ||
                (queue.currentTitle?.contains(searchQuery, ignoreCase = true) == true) ||
                (queue.currentArtist?.contains(searchQuery, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }
        when (sortOption) {
            QueueSwitcherSortOption.RECENT ->
                base.sortedWith(compareByDescending<PlaybackQueueSummary> { it.lastPlayedAtMs }.thenByDescending { it.updatedAtMs })
            QueueSwitcherSortOption.PINNED_FIRST ->
                base.sortedWith(compareByDescending<PlaybackQueueSummary> { it.isPinned }.thenByDescending { it.lastPlayedAtMs })
            QueueSwitcherSortOption.TITLE_ASC ->
                base.sortedWith(compareBy { it.title.lowercase() })
            QueueSwitcherSortOption.MOST_TRACKS ->
                base.sortedWith(compareByDescending<PlaybackQueueSummary> { it.trackCount }.thenByDescending { it.lastPlayedAtMs })
            QueueSwitcherSortOption.REMAINING_TIME ->
                base.sortedWith(compareByDescending<PlaybackQueueSummary> { it.remainingDurationMs }.thenByDescending { it.lastPlayedAtMs })
        }
    }

    Column(modifier = modifier) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.queue_switcher_title, queues.size),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.queue_switcher_subtitle_count, queues.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (queues.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                if (isSelectionMode) {
                                    isSelectionMode = false
                                    selectedQueueIds = emptySet()
                                } else {
                                    isSelectionMode = true
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isSelectionMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                                contentDescription = stringResource(
                                    if (isSelectionMode) R.string.queue_switcher_cancel_select else R.string.queue_switcher_multi_select
                                )
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onCreateNewQueue,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_new_queue), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }

        if (isSelectionMode) {
            val selectedQueues = queues.filter { selectedQueueIds.contains(it.queueId) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.queue_bulk_selected_count, selectedQueues.size),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            enabled = selectedQueues.any { !it.isPinned },
                            onClick = {
                                selectedQueues.filter { !it.isPinned }.forEach(onTogglePin)
                                isSelectionMode = false
                                selectedQueueIds = emptySet()
                            }
                        ) {
                            Text(stringResource(R.string.queue_bulk_pin))
                        }
                        TextButton(
                            enabled = selectedQueues.any { it.isLocked },
                            onClick = {
                                selectedQueues.filter { it.isLocked }.forEach(onToggleLock)
                                isSelectionMode = false
                                selectedQueueIds = emptySet()
                            }
                        ) {
                            Text(stringResource(R.string.queue_bulk_unlock))
                        }
                        TextButton(
                            enabled = selectedQueues.isNotEmpty(),
                            onClick = {
                                selectedQueues.forEach(onDeleteQueue)
                                isSelectionMode = false
                                selectedQueueIds = emptySet()
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.queue_bulk_delete),
                                color = if (selectedQueues.isNotEmpty()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.queue_switcher_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.queue_switcher_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f)
            )

            if (queues.isNotEmpty() && !showHeader) {
                FilledTonalIconButton(
                    onClick = {
                        if (isSelectionMode) {
                            isSelectionMode = false
                            selectedQueueIds = emptySet()
                        } else {
                            isSelectionMode = true
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isSelectionMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                        contentDescription = stringResource(
                            if (isSelectionMode) R.string.queue_switcher_cancel_select else R.string.queue_switcher_multi_select
                        )
                    )
                }
            }

            Box {
                FilledTonalIconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = stringResource(R.string.queue_sort_by_label),
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    QueueSwitcherSortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.localizedLabel(),
                                    fontWeight = if (option == sortOption) FontWeight.Bold else FontWeight.Normal,
                                    color = if (option == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            onClick = {
                                sortOption = option
                                sortMenuExpanded = false
                            }
                        )
                    }
                    if (clearableUnpinned.isNotEmpty()) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.queue_switcher_clear_unpinned),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                sortMenuExpanded = false
                                showClearUnpinnedConfirm = true
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QueueSwitcherFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.localizedLabel()) },
                    shape = CircleShape,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filteredQueues.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.queue_switcher_empty_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.queue_switcher_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = bottomListPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredQueues, key = { it.queueId }) { queue ->
                    val isActive = queue.queueId == activeQueueId || queue.isActive
                    val isSelectedInBulk = selectedQueueIds.contains(queue.queueId)
                    val isSelectedPeek = isTwoPanePreview && queue.queueId == selectedPeekQueueId
                    QueueSwitcherCard(
                        queue = queue,
                        isActive = isActive,
                        isPeekSelected = isSelectedPeek,
                        isSelectionMode = isSelectionMode,
                        isBulkSelected = isSelectedInBulk,
                        showResumePlayButton = isTwoPanePreview && !isActive,
                        onPrimaryClick = {
                            if (isSelectionMode) {
                                selectedQueueIds = if (isSelectedInBulk) {
                                    selectedQueueIds - queue.queueId
                                } else {
                                    selectedQueueIds + queue.queueId
                                }
                            } else if (onCardClickOverride != null) {
                                onCardClickOverride(queue)
                            } else {
                                onResumeQueue(queue)
                            }
                        },
                        onLongClick = {
                            if (!isSelectionMode) {
                                isSelectionMode = true
                                selectedQueueIds = setOf(queue.queueId)
                            }
                        },
                        onResume = { onResumeQueue(queue) },
                        onPeek = { onPeekQueue(queue) },
                        onTogglePin = { onTogglePin(queue) },
                        onToggleLock = { onToggleLock(queue) },
                        onRename = { onRenameQueue(queue) },
                        onDuplicate = { onDuplicateQueue(queue) },
                        onSplitFromCurrent = { onSplitFromCurrent(queue) },
                        onMerge = { onMergeQueue(queue) },
                        onSaveAsPlaylist = { onSaveAsPlaylist(queue) },
                        onOpenOptions = { onOpenQueueOptions(queue) },
                        onDelete = { onDeleteQueue(queue) },
                    )
                }
            }
        }
    }

    if (showClearUnpinnedConfirm) {
        MusicLiDialog(
            onDismissRequest = { showClearUnpinnedConfirm = false },
            icon = Icons.Rounded.CleaningServices,
            title = stringResource(R.string.queue_switcher_clear_unpinned_confirm_title),
            confirmText = stringResource(R.string.queue_switcher_clear_unpinned),
            onConfirm = {
                clearableUnpinned.forEach(onDeleteQueue)
                showClearUnpinnedConfirm = false
            },
            dismissText = stringResource(R.string.cancel),
            onDismiss = { showClearUnpinnedConfirm = false },
        ) {
            Text(
                text = stringResource(R.string.queue_switcher_clear_unpinned_confirm_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueSwitcherCard(
    queue: PlaybackQueueSummary,
    isActive: Boolean,
    isPeekSelected: Boolean,
    isSelectionMode: Boolean,
    isBulkSelected: Boolean,
    showResumePlayButton: Boolean,
    onPrimaryClick: () -> Unit,
    onLongClick: () -> Unit,
    onResume: () -> Unit,
    onPeek: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onSplitFromCurrent: () -> Unit,
    onMerge: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onOpenOptions: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    val containerColor = when {
        isBulkSelected -> colors.secondaryContainer.copy(alpha = 0.7f)
        isActive -> QueueSemanticPalette.activeContainer().copy(alpha = 0.44f)
        isPeekSelected -> colors.tertiaryContainer.copy(alpha = 0.34f)
        else -> colors.surfaceContainerHigh
    }
    val border = when {
        isBulkSelected -> BorderStroke(1.5.dp, colors.secondary)
        isActive -> BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.8f))
        isPeekSelected -> BorderStroke(1.5.dp, colors.tertiary.copy(alpha = 0.75f))
        else -> null
    }
    val isCloudSource = queue.hasStreamingItems ||
        queue.sourceType == QueueSourceType.JELLYFIN ||
        queue.sourceType == QueueSourceType.NAVIDROME
    val speedLabel = formatQueueSpeedLabel(queue.playbackSpeed)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onPrimaryClick,
                onLongClick = onLongClick,
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QueueArtworkCollage(
                    artworkUris = queue.artworkUris,
                    fallbackIcon = queue.sourceType.sourceIcon(),
                    size = 58.dp,
                    shape = RoundedCornerShape(14.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = queue.sourceType.sourceIcon(),
                            contentDescription = null,
                            tint = if (isActive) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        com.drliki.MusicLi.presentation.components.AutoScrollingText(
                            text = queue.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface
                            ),
                            role = com.drliki.MusicLi.presentation.components.ScrollingTextRole.CARD,
                            gradientWidth = 14.dp,
                            modifier = Modifier.weight(1f)
                        )
                        if (isActive) {
                            QueueSemanticBadge(
                                label = stringResource(R.string.queue_badge_active),
                                containerColor = QueueSemanticPalette.activeContainer(),
                                contentColor = QueueSemanticPalette.activeContent(),
                            )
                        }
                    }

                    val currentSongLine = queue.currentTitle?.takeIf { it.isNotBlank() }?.let { songTitle ->
                        val artistPart = queue.currentArtist?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        "$songTitle$artistPart"
                    } ?: queue.sourceType.displayLabel
                    com.drliki.MusicLi.presentation.components.AutoScrollingText(
                        text = currentSongLine,
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
                        role = com.drliki.MusicLi.presentation.components.ScrollingTextRole.CARD,
                        gradientWidth = 14.dp
                    )

                    Text(
                        text = formatQueueCursorLine(queue),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val relative = formatRelativeQueueTime(queue.lastPlayedAtMs)
                    val secondaryMeta = buildString {
                        append(formatQueueRemainingDurationSummary(queue))
                        if (relative.isNotEmpty() && !isActive) {
                            append(" • ")
                            append(relative)
                        }
                    }
                    Text(
                        text = secondaryMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (queue.isPinned || queue.isLocked || isCloudSource || speedLabel != null) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (queue.isPinned) {
                                QueueSemanticBadge(
                                    label = stringResource(R.string.queue_badge_pinned),
                                    containerColor = QueueSemanticPalette.pinnedContainer(),
                                    contentColor = QueueSemanticPalette.pinnedContent(),
                                    icon = Icons.Rounded.PushPin,
                                )
                            }
                            if (queue.isLocked) {
                                QueueSemanticBadge(
                                    label = stringResource(R.string.queue_badge_locked),
                                    containerColor = QueueSemanticPalette.lockedContainer(),
                                    contentColor = QueueSemanticPalette.lockedContent(),
                                    icon = Icons.Rounded.Lock,
                                )
                            }
                            if (isCloudSource) {
                                QueueSemanticBadge(
                                    label = stringResource(R.string.queue_badge_cloud),
                                    containerColor = QueueSemanticPalette.cloudContainer(),
                                    contentColor = QueueSemanticPalette.cloudContent(),
                                    icon = Icons.Rounded.Cloud,
                                )
                            }
                            if (speedLabel != null) {
                                QueueSemanticBadge(
                                    label = speedLabel,
                                    containerColor = colors.surfaceContainerHighest,
                                    contentColor = colors.onSurfaceVariant,
                                    icon = Icons.Rounded.Speed,
                                )
                            }
                        }
                    }
                }

                if (isSelectionMode) {
                    IconButton(
                        onClick = onPrimaryClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isBulkSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isBulkSelected) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showResumePlayButton) {
                            FilledTonalIconButton(
                                onClick = onResume,
                                modifier = Modifier.size(40.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colors.primaryContainer,
                                    contentColor = colors.onPrimaryContainer,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.tile_resume_queue),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else if (!isActive) {
                            FilledTonalIconButton(
                                onClick = onPeek,
                                modifier = Modifier.size(40.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (isPeekSelected) colors.secondaryContainer else colors.surfaceContainerHighest,
                                    contentColor = if (isPeekSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = stringResource(R.string.queue_badge_preview),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Box {
                            FilledTonalIconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(40.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colors.surfaceContainerHighest,
                                    contentColor = colors.onSurfaceVariant,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.action_queue_options),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                if (!isActive) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tile_resume_queue)) },
                                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                        onClick = {
                                            menuExpanded = false
                                            onResume()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.queue_badge_preview)) },
                                        leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                                        onClick = {
                                            menuExpanded = false
                                            onPeek()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (queue.isPinned) R.string.action_unpin_queue else R.string.action_pin_queue
                                            )
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onTogglePin()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (queue.isLocked) R.string.action_unlock_queue else R.string.action_lock_queue
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (queue.isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                            null
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onToggleLock()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rename)) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onRename()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_duplicate_queue)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onDuplicate()
                                    }
                                )
                                if (queue.trackCount > 1) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_split_from_current)) },
                                        leadingIcon = { Icon(Icons.Rounded.CallSplit, null) },
                                        onClick = {
                                            menuExpanded = false
                                            onSplitFromCurrent()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Merge into another queue...") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MergeType, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onMerge()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_as_playlist)) },
                                    leadingIcon = { Icon(Icons.Rounded.LibraryAdd, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onSaveAsPlaylist()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_queue_options)) },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenOptions()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.action_delete_queue),
                                            color = colors.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            null,
                                            tint = colors.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (queue.trackCount > 0) {
                LinearProgressIndicator(
                    progress = { queueProgressFraction(queue) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = if (isActive) colors.primary else colors.secondary,
                    trackColor = colors.surfaceContainerHighest,
                )
            }
        }
    }
}

