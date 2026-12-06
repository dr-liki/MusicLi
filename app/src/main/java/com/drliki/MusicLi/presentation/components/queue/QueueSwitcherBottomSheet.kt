package com.drliki.MusicLi.presentation.components.queue

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.ui.theme.RoundedSans

private enum class QueueSwitcherFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    FOLDERS("Folders"),
    ALBUMS_ARTISTS("Albums & Artists"),
    PLAYLISTS("Playlists"),
    MIXES_CLOUD("Mixes & Cloud"),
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

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(QueueSwitcherFilter.ALL) }

    val filteredQueues = remember(queues, searchQuery, selectedFilter) {
        queues.filter { queue ->
            val matchesFilter = when (selectedFilter) {
                QueueSwitcherFilter.ALL -> true
                QueueSwitcherFilter.PINNED -> queue.isPinned
                QueueSwitcherFilter.FOLDERS -> queue.sourceType == QueueSourceType.FOLDER
                QueueSwitcherFilter.ALBUMS_ARTISTS ->
                    queue.sourceType == QueueSourceType.ALBUM || queue.sourceType == QueueSourceType.ARTIST
                QueueSwitcherFilter.PLAYLISTS -> queue.sourceType == QueueSourceType.PLAYLIST
                QueueSwitcherFilter.MIXES_CLOUD -> queue.sourceType in setOf(
                    QueueSourceType.MIX,
                    QueueSourceType.EXPLORE,
                    QueueSourceType.JELLYFIN,
                    QueueSourceType.NAVIDROME,
                )
            }
            val matchesQuery = searchQuery.isBlank() ||
                queue.title.contains(searchQuery, ignoreCase = true) ||
                (queue.currentTitle?.contains(searchQuery, ignoreCase = true) == true) ||
                (queue.currentArtist?.contains(searchQuery, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }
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
                .heightIn(max = maxSheetHeight)
                .padding(bottom = navBottom + 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Queues",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${queues.size} saved • Tap to resume anytime",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    Text("New Queue", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search queues or tracks...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )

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
                        label = { Text(filter.label) },
                        shape = CircleShape,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (filteredQueues.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (queues.isEmpty()) "No saved queues yet. Play any folder, album, mix, or playlist to start one." else "No matching queues found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredQueues, key = { it.queueId }) { queue ->
                        val isActive = queue.queueId == activeQueueId || queue.isActive
                        QueueSwitcherCard(
                            queue = queue,
                            isActive = isActive,
                            onResume = { onResumeQueue(queue) },
                            onPeek = { onPeekQueue(queue) },
                            onTogglePin = { onTogglePin(queue) },
                            onToggleLock = { onToggleLock(queue) },
                            onRename = { onRenameQueue(queue) },
                            onDuplicate = { onDuplicateQueue(queue) },
                            onMerge = { onMergeQueue(queue) },
                            onSaveAsPlaylist = { onSaveAsPlaylist(queue) },
                            onOpenOptions = { onOpenQueueOptions(queue) },
                            onDelete = { onDeleteQueue(queue) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSwitcherCard(
    queue: PlaybackQueueSummary,
    isActive: Boolean,
    onResume: () -> Unit,
    onPeek: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onMerge: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onOpenOptions: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val border = if (isActive) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onResume)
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
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = queue.sourceType.sourceIcon(),
                            contentDescription = null,
                            tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = queue.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (queue.isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (queue.isLocked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Locked",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (queue.hasStreamingItems) {
                            Icon(
                                imageVector = Icons.Rounded.Cloud,
                                contentDescription = "Contains streaming tracks",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    val currentSongLine = queue.currentTitle?.takeIf { it.isNotBlank() }?.let { songTitle ->
                        val artistPart = queue.currentArtist?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        "$songTitle$artistPart"
                    } ?: queue.sourceType.displayLabel
                    Text(
                        text = currentSongLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val relative = formatRelativeQueueTime(queue.lastPlayedAtMs)
                    val statusMeta = buildString {
                        if (isActive) append("Active • ")
                        append(formatQueueCursorLine(queue))
                        append(" • ")
                        append(formatQueueRemainingSummary(queue))
                        if (relative.isNotEmpty() && !isActive) {
                            append(" • ")
                            append(relative)
                        }
                    }
                    Text(
                        text = statusMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isActive) {
                        IconButton(
                            onClick = onPeek,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Visibility,
                                contentDescription = "View / Edit queue",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Queue options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (!isActive) {
                                DropdownMenuItem(
                                    text = { Text("Resume queue") },
                                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onResume()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("View & edit without stopping") },
                                    leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onPeek()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (queue.isPinned) "Unpin queue" else "Pin queue") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePin()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (queue.isLocked) "Unlock queue" else "Lock queue (strict)") },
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
                                text = { Text("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                onClick = {
                                    menuExpanded = false
                                    onRename()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Duplicate") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = {
                                    menuExpanded = false
                                    onDuplicate()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Merge into another queue...") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MergeType, null) },
                                onClick = {
                                    menuExpanded = false
                                    onMerge()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save as playlist") },
                                leadingIcon = { Icon(Icons.Rounded.LibraryAdd, null) },
                                onClick = {
                                    menuExpanded = false
                                    onSaveAsPlaylist()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sync & end-of-queue options") },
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
                                        "Delete queue",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        null,
                                        tint = MaterialTheme.colorScheme.error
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

            if (queue.trackCount > 0) {
                LinearProgressIndicator(
                    progress = { queueProgressFraction(queue) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}
