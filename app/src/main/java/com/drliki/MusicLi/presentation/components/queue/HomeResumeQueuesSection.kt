package com.drliki.MusicLi.presentation.components.queue

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.ui.theme.RoundedSans

/**
 * Horizontal Home shelf surfacing saved multi-queues with artwork collage, saved track cursor,
 * remaining duration, and one-tap resume or peek actions.
 */
@Composable
fun HomeResumeQueuesSection(
    queues: List<PlaybackQueueSummary>,
    activeQueueId: String,
    onOpenAllQueues: () -> Unit,
    onResumeQueue: (PlaybackQueueSummary) -> Unit,
    onPeekQueue: (PlaybackQueueSummary) -> Unit,
    onTogglePin: (PlaybackQueueSummary) -> Unit,
    onToggleLock: (PlaybackQueueSummary) -> Unit,
    onDeleteQueue: (PlaybackQueueSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleQueues = remember(queues) {
        queues.filter { it.trackCount > 0 }.take(15)
    }
    if (visibleQueues.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Resume queues",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = onOpenAllQueues,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                ),
            ) {
                Text(
                    text = "All (${queues.size})",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = visibleQueues,
                key = { it.queueId },
                contentType = { "home_resume_queue_card" },
            ) { summary ->
                val isActive = summary.queueId == activeQueueId
                HomeResumeQueueCard(
                    summary = summary,
                    isActive = isActive,
                    onClick = { onResumeQueue(summary) },
                    onPeek = { onPeekQueue(summary) },
                    onTogglePin = { onTogglePin(summary) },
                    onToggleLock = { onToggleLock(summary) },
                    onDelete = { onDeleteQueue(summary) },
                )
            }
        }
    }
}

@Composable
private fun HomeResumeQueueCard(
    summary: PlaybackQueueSummary,
    isActive: Boolean,
    onClick: () -> Unit,
    onPeek: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .width(214.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                colors.primaryContainer.copy(alpha = 0.45f)
            } else {
                colors.surfaceContainerHigh
            }
        ),
        border = if (isActive) {
            BorderStroke(1.2.dp, colors.primary.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QueueArtworkCollage(
                    artworkUris = summary.artworkUris,
                    fallbackIcon = summary.sourceType.sourceIcon(),
                    size = 46.dp,
                    shape = RoundedCornerShape(12.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = summary.sourceType.sourceIcon(),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        if (summary.isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = colors.tertiary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        if (summary.isLocked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        if (isActive) {
                            Surface(
                                shape = CircleShape,
                                color = colors.primary,
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = summary.title.ifBlank { "Queue" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Queue options",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Resume") },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            onClick = {
                                menuExpanded = false
                                onClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Peek & edit") },
                            leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                            onClick = {
                                menuExpanded = false
                                onPeek()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (summary.isPinned) "Unpin" else "Pin") },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                            onClick = {
                                menuExpanded = false
                                onTogglePin()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (summary.isLocked) "Unlock" else "Lock") },
                            leadingIcon = {
                                Icon(
                                    if (summary.isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                    null
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleLock()
                            },
                        )
                        if (!isActive) {
                            DropdownMenuItem(
                                text = { Text("Delete queue") },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }

            Text(
                text = summary.currentTitle?.takeIf { it.isNotBlank() } ?: formatQueueCursorLine(summary),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val remaining = formatQueueRemainingSummary(summary)
            val relative = formatRelativeQueueTime(summary.lastPlayedAtMs)
            Text(
                text = if (relative.isNotBlank()) "$remaining • $relative" else remaining,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(1.dp))
            LinearProgressIndicator(
                progress = { queueProgressFraction(summary) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = if (isActive) colors.primary else colors.secondary,
                trackColor = colors.surfaceContainerHighest,
            )
        }
    }
}
