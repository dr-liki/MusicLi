package com.drliki.MusicLi.presentation.components.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.size.Size
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.presentation.components.SmartImage
import com.drliki.MusicLi.utils.formatDuration
import kotlin.math.max

/**
 * Maps each [QueueSourceType] to a consistent Material icon across queue badges, cards,
 * the Queue Switcher, Home Resume Queues, and the Full Player context chip.
 */
fun QueueSourceType.sourceIcon(): ImageVector = when (this) {
    QueueSourceType.LIBRARY -> Icons.Rounded.LibraryMusic
    QueueSourceType.LIKED -> Icons.Rounded.Favorite
    QueueSourceType.FOLDER -> Icons.Rounded.Folder
    QueueSourceType.ALBUM -> Icons.Rounded.Album
    QueueSourceType.ARTIST -> Icons.Rounded.Person
    QueueSourceType.PLAYLIST -> Icons.Rounded.PlaylistPlay
    QueueSourceType.GENRE -> Icons.Rounded.Category
    QueueSourceType.MIX -> Icons.Rounded.AutoAwesome
    QueueSourceType.EXPLORE -> Icons.Rounded.Explore
    QueueSourceType.JELLYFIN -> Icons.Rounded.Cloud
    QueueSourceType.NAVIDROME -> Icons.Rounded.Cloud
    QueueSourceType.RECENTLY_PLAYED -> Icons.Rounded.History
    QueueSourceType.SEARCH -> Icons.Rounded.Search
    QueueSourceType.CUSTOM -> Icons.AutoMirrored.Rounded.QueueMusic
}

/**
 * Renders 1-to-4 distinct cover thumbnails for a queue card, falling back to the source icon.
 */
@Composable
fun QueueArtworkCollage(
    artworkUris: List<String>,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    shape: Shape = RoundedCornerShape(14.dp),
) {
    val distinctArts = artworkUris.filter { it.isNotBlank() }.take(4)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        when {
            distinctArts.isEmpty() -> {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(size * 0.45f)
                )
            }
            distinctArts.size == 1 -> {
                SmartImage(
                    model = distinctArts.first(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    targetSize = Size(256, 256),
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                val cellGap = 1.5.dp
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(cellGap)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(cellGap)
                    ) {
                        SmartImage(
                            model = distinctArts[0],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            targetSize = Size(160, 160),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        SmartImage(
                            model = distinctArts.getOrElse(1) { distinctArts[0] },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            targetSize = Size(160, 160),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(cellGap)
                    ) {
                        SmartImage(
                            model = distinctArts.getOrElse(2) { distinctArts.last() },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            targetSize = Size(160, 160),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        SmartImage(
                            model = distinctArts.getOrElse(3) { distinctArts[0] },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            targetSize = Size(160, 160),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

fun formatQueueRemainingSummary(summary: PlaybackQueueSummary): String {
    if (summary.trackCount <= 0) return "Empty queue"
    val remaining = summary.remainingTrackCount
    val durationLabel = formatCompactDuration(summary.remainingDurationMs)
    return "$remaining left • $durationLabel"
}

fun formatQueueCursorLine(summary: PlaybackQueueSummary): String {
    if (summary.trackCount <= 0) return "No tracks"
    val posLabel = formatDuration(summary.currentPositionMs.coerceAtLeast(0L))
    val durLabel = if (summary.currentDurationMs > 0L) formatDuration(summary.currentDurationMs) else "--:--"
    return "Track ${summary.safeCurrentIndex + 1}/${summary.trackCount} • $posLabel / $durLabel"
}

fun formatCompactDuration(durationMs: Long): String {
    val totalSeconds = max(0L, durationMs / 1000L)
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        totalMinutes > 0L -> "${totalMinutes}m"
        totalSeconds > 0L -> "${totalSeconds}s"
        else -> "0m"
    }
}

fun formatRelativeQueueTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return ""
    val diffSec = max(0L, (nowMs - timestampMs) / 1000L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86_400L}d ago"
    }
}

fun queueProgressFraction(summary: PlaybackQueueSummary): Float {
    if (summary.trackCount <= 0) return 0f
    val total = summary.totalDurationMs
    if (total > 0L) {
        val elapsed = (total - summary.remainingDurationMs).coerceIn(0L, total)
        return (elapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
    return ((summary.safeCurrentIndex + 1).toFloat() / summary.trackCount.toFloat()).coerceIn(0f, 1f)
}

/**
 * Compact one-tap pill shown inside albums, artists, playlists, folders, Mixes, and Explore
 * whenever a saved queue exists for that context and isn't currently active.
 */
@Composable
fun QueueResumePill(
    summary: PlaybackQueueSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = colors.secondaryContainer.copy(alpha = 0.78f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = summary.sourceType.sourceIcon(),
                contentDescription = null,
                tint = colors.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Resume saved queue",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (summary.isLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = colors.error,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(
                    text = "${summary.currentTitle?.takeIf { it.isNotBlank() } ?: summary.title} • ${formatQueueCursorLine(summary)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSecondaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.primary,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume queue",
                    tint = colors.onPrimary,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(16.dp),
                )
            }
        }
    }
}
