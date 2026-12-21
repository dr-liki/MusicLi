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
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.presentation.components.explore.LocalExplorePaletteStyle
import com.drliki.MusicLi.presentation.components.explore.rememberExploreCardColors
import com.drliki.MusicLi.ui.theme.RoundedSans

/**
 * Horizontal Home shelf surfacing saved multi-queues (excluding the currently active queue)
 * with dynamic MD3 cover-art tinting, artwork collage, progress bar, Play/Resume + View pills,
 * and quick menu.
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
    albumArtPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
) {
    val resumableQueues = remember(queues, activeQueueId) {
        queues.filter { it.trackCount > 0 && it.queueId != activeQueueId && !it.isActive }
    }
    val visibleQueues = remember(resumableQueues) {
        resumableQueues.take(15)
    }
    if (visibleQueues.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalExplorePaletteStyle provides albumArtPaletteStyle) {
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
                    text = stringResource(R.string.home_resume_queues_title),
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
                        text = stringResource(R.string.home_resume_queues_all_count, resumableQueues.size),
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
                    HomeResumeQueueCard(
                        summary = summary,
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
}

@Composable
private fun HomeResumeQueueCard(
    summary: PlaybackQueueSummary,
    onClick: () -> Unit,
    onPeek: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
) {
    val cardColors = rememberExploreCardColors(summary.artworkUris.firstOrNull())
    var menuExpanded by remember { mutableStateOf(false) }
    val isCloudSource = summary.hasStreamingItems ||
        summary.sourceType == QueueSourceType.JELLYFIN ||
        summary.sourceType == QueueSourceType.NAVIDROME
    val speedLabel = formatQueueSpeedLabel(summary.playbackSpeed)

    Card(
        modifier = Modifier
            .width(336.dp)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardColors.container,
        ),
        border = if (summary.isPinned) {
            BorderStroke(1.5.dp, cardColors.accent.copy(alpha = 0.65f))
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Line 1: Queue source + compact Pin / Lock / Cloud / Speed icons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = summary.sourceType.sourceIcon(),
                                contentDescription = null,
                                tint = cardColors.accent,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = summary.sourceType.displayLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = cardColors.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (summary.isPinned || summary.isLocked || isCloudSource || speedLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (summary.isPinned) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = stringResource(R.string.queue_badge_pinned),
                                        tint = cardColors.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                if (summary.isLocked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = stringResource(R.string.cd_queue_locked),
                                        tint = cardColors.content.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                if (isCloudSource) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cloud,
                                        contentDescription = stringResource(R.string.queue_badge_cloud),
                                        tint = cardColors.subContent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                                if (speedLabel != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Speed,
                                            contentDescription = null,
                                            tint = cardColors.subContent,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = speedLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = cardColors.subContent,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Line 2: Queue name (Bold)
                    com.drliki.MusicLi.presentation.components.AutoScrollingText(
                        text = summary.title.ifBlank { stringResource(R.string.queue_title) },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            color = cardColors.content,
                        ),
                        role = com.drliki.MusicLi.presentation.components.ScrollingTextRole.CARD,
                        gradientWidth = 14.dp,
                    )

                    // Line 3: Song name
                    com.drliki.MusicLi.presentation.components.AutoScrollingText(
                        text = summary.currentTitle?.takeIf { it.isNotBlank() } ?: formatQueueCursorLine(summary),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = cardColors.content.copy(alpha = 0.92f),
                        ),
                        role = com.drliki.MusicLi.presentation.components.ScrollingTextRole.CARD,
                        gradientWidth = 14.dp,
                    )

                    // Line 4: Track number & duration details
                    val trackLine = stringResource(
                        R.string.home_resume_queue_track_progress,
                        summary.safeCurrentIndex + 1,
                        summary.trackCount,
                    )
                    val remaining = formatQueueRemainingDurationSummary(summary)
                    Text(
                        text = "$trackLine • $remaining",
                        style = MaterialTheme.typography.labelMedium,
                        color = cardColors.subContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                QueueArtworkCollage(
                    artworkUris = summary.artworkUris,
                    fallbackIcon = summary.sourceType.sourceIcon(),
                    size = 96.dp,
                    shape = RoundedCornerShape(18.dp),
                )
            }

            LinearProgressIndicator(
                progress = { queueProgressFraction(summary) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape),
                color = cardColors.accent,
                trackColor = cardColors.content.copy(alpha = 0.14f),
            )

            // Bottom Action Bar: Play/Resume pill + View pill + 3-dot menu button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = onClick,
                    shape = CircleShape,
                    color = cardColors.accent,
                    contentColor = cardColors.onAccent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = stringResource(R.string.tile_resume_queue),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }

                Surface(
                    onClick = onPeek,
                    shape = CircleShape,
                    color = cardColors.content.copy(alpha = 0.12f),
                    contentColor = cardColors.content,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.queue_badge_preview),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                Box {
                    Surface(
                        onClick = { menuExpanded = true },
                        shape = CircleShape,
                        color = cardColors.content.copy(alpha = 0.12f),
                        contentColor = cardColors.content,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.action_queue_options),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tile_resume_queue)) },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                            onClick = {
                                menuExpanded = false
                                onClick()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.queue_badge_preview)) },
                            leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                            onClick = {
                                menuExpanded = false
                                onPeek()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (summary.isPinned) R.string.action_unpin_queue else R.string.action_pin_queue,
                                    ),
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                            onClick = {
                                menuExpanded = false
                                onTogglePin()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (summary.isLocked) R.string.action_unlock_queue else R.string.action_lock_queue,
                                    ),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (summary.isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                    null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleLock()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete_queue),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}
