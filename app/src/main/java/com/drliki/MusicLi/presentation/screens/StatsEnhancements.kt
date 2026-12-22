@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.drliki.MusicLi.presentation.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import com.drliki.MusicLi.presentation.components.explore.rememberExploreCardColors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.stats.ActivityHeatmapData
import com.drliki.MusicLi.data.stats.CompletionInsights
import com.drliki.MusicLi.data.stats.PlaybackSourceCategory
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.drliki.MusicLi.data.stats.StatsTimeRange
import com.drliki.MusicLi.presentation.components.SmartImage
import com.drliki.MusicLi.utils.formatListeningDurationCompact
import kotlinx.collections.immutable.ImmutableList
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class StatsLeaderboardEntry(
    val key: String,
    val title: String,
    val subtitle: String?,
    val artUri: String?,
    val durationMs: Long,
    val playCount: Int,
)

@Composable
fun StatsOverflowMenu(
    expanded: Boolean,
    combineLocalAndStreamed: Boolean,
    hasSummary: Boolean,
    onDismiss: () -> Unit,
    onOpenCustomRange: () -> Unit,
    onToggleCombineVersions: (Boolean) -> Unit,
    onOpenDailyGoal: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onImportHistory: () -> Unit,
    onShareCard: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(
            text = { Text("Custom date range") },
            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
            onClick = {
                onDismiss()
                onOpenCustomRange()
            },
        )
        DropdownMenuItem(
            text = { Text("Daily listening goal") },
            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
            onClick = {
                onDismiss()
                onOpenDailyGoal()
            },
        )
        DropdownMenuItem(
            text = { Text("Combine local & streamed") },
            trailingIcon = {
                Checkbox(
                    checked = combineLocalAndStreamed,
                    onCheckedChange = null,
                )
            },
            onClick = {
                onToggleCombineVersions(!combineLocalAndStreamed)
            },
        )
        HorizontalDivider()
        if (hasSummary) {
            DropdownMenuItem(
                text = { Text("Share summary card") },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onShareCard()
                },
            )
            DropdownMenuItem(
                text = { Text("Export stats as CSV") },
                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onExportCsv()
                },
            )
            DropdownMenuItem(
                text = { Text("Export stats as JSON") },
                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onExportJson()
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Import history (JSON / CSV / ListenBrainz)") },
            leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
            onClick = {
                onDismiss()
                onImportHistory()
            },
        )
    }
}

@Composable
fun StatsCustomDateRangeDialog(
    initialStartMs: Long?,
    initialEndMs: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit,
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartMs,
        initialSelectedEndDateMillis = initialEndMs,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = state.selectedStartDateMillis
            val end = state.selectedEndDateMillis
            TextButton(
                enabled = start != null,
                onClick = {
                    val safeStart = start ?: return@TextButton
                    val safeEnd = (end ?: safeStart) + TimeUnit.DAYS.toMillis(1) - 1L
                    onConfirm(safeStart, safeEnd)
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .padding(horizontal = 8.dp),
            title = {
                Text(
                    text = "Select stats range",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp),
                )
            },
        )
    }
}

@Composable
fun StatsDailyGoalDialog(
    currentGoalMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var sliderValue by remember(currentGoalMinutes) {
        mutableFloatStateOf(currentGoalMinutes.coerceIn(5, 240).toFloat())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily listening goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${sliderValue.roundToInt()} minutes per day",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    valueRange = 5f..240f,
                    steps = 46,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(15, 30, 45, 60, 90, 120).forEach { preset ->
                        FilterChip(
                            selected = sliderValue.roundToInt() == preset,
                            onClick = { sliderValue = preset.toFloat() },
                            label = { Text("${preset}m") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(sliderValue.roundToInt()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun StatsHeroInsightsRow(
    summary: PlaybackStatsSummary,
    dailyGoalMinutes: Int,
    onDailyGoalClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val goalTargetMs = TimeUnit.MINUTES.toMillis(dailyGoalMinutes.coerceAtLeast(5).toLong())
    val goalProgress = (summary.todayDurationMs.toFloat() / goalTargetMs.toFloat()).coerceIn(0f, 1f)
    val todayMinutes = TimeUnit.MILLISECONDS.toMinutes(summary.todayDurationMs)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Active Streak Card
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Column {
                        Text(
                            text = "${summary.currentStreakDays}d streak",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        val deltaPct = summary.periodDelta?.durationDeltaPercent
                        Text(
                            text = if (deltaPct != null) {
                                val sign = if (deltaPct >= 0) "+" else "-"
                                "$sign${abs(deltaPct)}% vs prior"
                            } else {
                                "Best ${summary.longestStreakDays}d"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            // Daily Goal Progress Card
            Card(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onDailyGoalClick),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            progress = { goalProgress },
                            modifier = Modifier.size(40.dp),
                            strokeWidth = 4.dp,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
                        )
                        Text(
                            text = "${(goalProgress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(
                            text = "${todayMinutes}m / ${dailyGoalMinutes}m",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                        Text(
                            text = "Daily goal",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }

        if (summary.sourceBreakdown.size > 1 || summary.sourceBreakdown.any { it.category != PlaybackSourceCategory.OFFLINE }) {
            val totalMs = summary.sourceBreakdown.sumOf { it.durationMs }.coerceAtLeast(1L)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                summary.sourceBreakdown.forEach { src ->
                    val pct = ((src.durationMs.toDouble() / totalMs.toDouble()) * 100.0).roundToInt()
                    AssistChip(
                        onClick = {},
                        label = {
                            Text("${src.category.label} $pct% · ${formatListeningDurationCompact(src.durationMs)}")
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun CompletionInsightsCard(
    insights: CompletionInsights,
    modifier: Modifier = Modifier,
) {
    val total = insights.totalClassifiedPlays
    if (total <= 0) return

    val fullFraction = insights.fullPlayCount.toFloat() / total.toFloat()
    val partialFraction = insights.partialPlayCount.toFloat() / total.toFloat()
    val skipFraction = insights.earlySkipCount.toFloat() / total.toFloat()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Completion & Skips",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${insights.completionRatePercent}% of tracks finished",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${insights.completionRatePercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (fullFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(fullFraction.coerceAtLeast(0.01f))
                            .height(12.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                if (partialFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(partialFraction.coerceAtLeast(0.01f))
                            .height(12.dp)
                            .background(MaterialTheme.colorScheme.tertiary),
                    )
                }
                if (skipFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(skipFraction.coerceAtLeast(0.01f))
                            .height(12.dp)
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.72f)),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Full ${insights.fullPlayCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Partial ${insights.partialPlayCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    text = "Skipped ${insights.earlySkipCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun ActivityHeatmapsCard(
    heatmap: ActivityHeatmapData,
    modifier: Modifier = Modifier,
) {
    var showYearMode by remember { mutableStateOf(false) }
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val baseColor = MaterialTheme.colorScheme.primary

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Listening Activity Heatmap",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (showYearMode) "Last 52 weeks by day" else "Day of week × hour of day",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !showYearMode,
                        onClick = { showYearMode = false },
                        label = { Text("7×24") },
                    )
                    FilterChip(
                        selected = showYearMode,
                        onClick = { showYearMode = true },
                        label = { Text("Year") },
                    )
                }
            }

            if (!showYearMode) {
                val maxCell = heatmap.hourDayMatrixMs.flatten().maxOrNull()?.coerceAtLeast(1L) ?: 1L
                val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        dayLabels.forEach { d ->
                            Text(
                                text = d,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.height(12.dp),
                            )
                        }
                    }
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(102.dp)
                    ) {
                        val gap = 2.dp.toPx()
                        val cellW = ((size.width - gap * 23f) / 24f).coerceAtLeast(2f)
                        val cellH = ((size.height - gap * 6f) / 7f).coerceAtLeast(2f)
                        for (row in 0 until 7) {
                            val hours = heatmap.hourDayMatrixMs.getOrNull(row)
                            for (col in 0 until 24) {
                                val v = hours?.getOrNull(col) ?: 0L
                                val ratio = (v.toFloat() / maxCell.toFloat()).coerceIn(0f, 1f)
                                val cellColor = if (v <= 0L) {
                                    emptyColor
                                } else {
                                    baseColor.copy(alpha = 0.25f + 0.75f * ratio)
                                }
                                drawRoundRect(
                                    color = cellColor,
                                    topLeft = Offset(col * (cellW + gap), row * (cellH + gap)),
                                    size = Size(cellW, cellH),
                                    cornerRadius = CornerRadius(3f, 3f),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("12a", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("6a", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("12p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("6p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("11p", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val cells = heatmap.yearlyCells
                val maxDay = cells.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
                val columns = 52
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                ) {
                    val gap = 1.5.dp.toPx()
                    val cellW = ((size.width - gap * (columns - 1)) / columns).coerceAtLeast(2f)
                    val cellH = ((size.height - gap * 6f) / 7f).coerceAtLeast(2f)
                    cells.forEachIndexed { idx, cell ->
                        val col = idx / 7
                        val row = idx % 7
                        if (col < columns) {
                            val ratio = (cell.durationMs.toFloat() / maxDay.toFloat()).coerceIn(0f, 1f)
                            val color = if (cell.durationMs <= 0L) {
                                emptyColor
                            } else {
                                baseColor.copy(alpha = 0.25f + 0.75f * ratio)
                            }
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(col * (cellW + gap), row * (cellH + gap)),
                                size = Size(cellW, cellH),
                                cornerRadius = CornerRadius(2f, 2f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiscoveryShelvesSection(
    forgottenFavorites: ImmutableList<Song>,
    risingThisWeek: ImmutableList<Song>,
    onPlaySong: (Song, List<Song>, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (forgottenFavorites.isEmpty() && risingThisWeek.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (risingThisWeek.isNotEmpty()) {
            DiscoveryShelfRow(
                title = "Rising This Week",
                subtitle = "Tracks gaining momentum over your baseline",
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                songs = risingThisWeek,
                onSongClick = { song -> onPlaySong(song, risingThisWeek, "Rising This Week") },
                onPlayAll = { onPlaySong(risingThisWeek.first(), risingThisWeek, "Rising This Week") },
            )
        }
        if (forgottenFavorites.isNotEmpty()) {
            DiscoveryShelfRow(
                title = "Rediscover Favorites",
                subtitle = "Past favorites untouched for 3+ weeks",
                icon = Icons.Outlined.History,
                songs = forgottenFavorites,
                onSongClick = { song -> onPlaySong(song, forgottenFavorites, "Rediscover Favorites") },
                onPlayAll = { onPlaySong(forgottenFavorites.first(), forgottenFavorites, "Rediscover Favorites") },
            )
        }
    }
}

@Composable
private fun DiscoveryShelfRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    songs: ImmutableList<Song>,
    onSongClick: (Song) -> Unit,
    onPlayAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onPlayAll,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play Mix", style = MaterialTheme.typography.labelLarge)
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(songs, key = { it.id }) { song ->
                val cardColors = rememberExploreCardColors(song.albumArtUriString)
                Card(
                    modifier = Modifier
                        .width(136.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSongClick(song) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = cardColors.container,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SmartImage(
                            model = song.albumArtUriString,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            placeholderResId = R.drawable.ic_music_placeholder,
                            errorResId = R.drawable.ic_music_placeholder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cardColors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.displayArtist,
                            style = MaterialTheme.typography.labelSmall,
                            color = cardColors.subContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HeavyRotationFullSheet(
    dimensionLabel: String,
    entries: List<StatsLeaderboardEntry>,
    onDismiss: () -> Unit,
    onEntryClick: (StatsLeaderboardEntry) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sortByPlays by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val filteredAndSorted = remember(entries, sortByPlays, query) {
        val base = if (query.isBlank()) {
            entries
        } else {
            entries.filter {
                it.title.contains(query, ignoreCase = true) ||
                    (it.subtitle?.contains(query, ignoreCase = true) == true)
            }
        }
        val sorted = if (sortByPlays) {
            base.sortedWith(compareByDescending<StatsLeaderboardEntry> { it.playCount }.thenByDescending { it.durationMs })
        } else {
            base.sortedWith(compareByDescending<StatsLeaderboardEntry> { it.durationMs }.thenByDescending { it.playCount })
        }
        sorted.take(100)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Top $dimensionLabel (${filteredAndSorted.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !sortByPlays,
                        onClick = { sortByPlays = false },
                        leadingIcon = if (!sortByPlays) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text("Time") },
                    )
                    FilterChip(
                        selected = sortByPlays,
                        onClick = { sortByPlays = true },
                        leadingIcon = if (sortByPlays) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text("Plays") },
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search $dimensionLabel...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(filteredAndSorted, key = { index, item -> "${item.key}-$index" }) { index, entry ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onEntryClick(entry) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = NumberFormat.getIntegerInstance().format(index + 1),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (index < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(26.dp),
                            )
                            if (entry.artUri != null) {
                                SmartImage(
                                    model = entry.artUri,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    placeholderResId = R.drawable.ic_music_placeholder,
                                    errorResId = R.drawable.ic_music_placeholder,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                entry.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatListeningDurationCompact(entry.durationMs),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = pluralStringResource(R.plurals.stats_plays_count, entry.playCount, entry.playCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun shareStatsSummaryCardPng(
    context: Context,
    summary: PlaybackStatsSummary,
    colorScheme: ColorScheme,
) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorScheme.surface.toArgb() }
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorScheme.primaryContainer.toArgb() }
    val subCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorScheme.surfaceContainerHigh.toArgb() }
    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorScheme.primary.toArgb() }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorScheme.onSurface.toArgb()
        textSize = 54f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val heroTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorScheme.onPrimaryContainer.toArgb()
        textSize = 84f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorScheme.onSurfaceVariant.toArgb()
        textSize = 34f
    }
    val rowTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorScheme.onSurface.toArgb()
        textSize = 40f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    canvas.drawText("MusicLi", 72f, 118f, accentPaint.apply {
        textSize = 46f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    })
    val subtitle = when (summary.range) {
        StatsTimeRange.CUSTOM -> {
            val fmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
            val startStr = summary.startTimestamp?.let {
                fmt.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
            }.orEmpty()
            val endStr = fmt.format(Instant.ofEpochMilli(summary.endTimestamp).atZone(ZoneId.systemDefault()))
            "Listening Summary · $startStr – $endStr"
        }
        else -> "Listening Summary · ${summary.range.displayName}"
    }
    canvas.drawText(subtitle, 72f, 174f, labelPaint)

    // Hero pill card
    val totalMins = TimeUnit.MILLISECONDS.toMinutes(summary.totalDurationMs)
    val durationLabel = if (totalMins >= 60L) {
        "${totalMins / 60L}h ${totalMins % 60L}m"
    } else {
        "${totalMins}m"
    }
    canvas.drawRoundRect(RectF(64f, 224f, width - 64f, 520f), 44f, 44f, cardPaint)
    canvas.drawText(durationLabel, 108f, 344f, heroTextPaint)
    canvas.drawText(
        "${summary.totalPlayCount} plays · ${summary.uniqueSongs} unique songs · ${summary.currentStreakDays}d streak",
        108f,
        420f,
        Paint(labelPaint).apply { color = colorScheme.onPrimaryContainer.toArgb(); textSize = 34f }
    )
    canvas.drawText(
        "${summary.completionInsights.completionRatePercent}% completion rate",
        108f,
        476f,
        Paint(labelPaint).apply { color = colorScheme.onPrimaryContainer.toArgb(); textSize = 30f }
    )

    val highlights = listOf(
        "Top Song" to (summary.topSongs.firstOrNull()?.let { "${it.title} — ${it.artist}" } ?: "—"),
        "Top Artist" to (summary.topArtists.firstOrNull()?.artist ?: "—"),
        "Top Album" to (summary.topAlbums.firstOrNull()?.album ?: "—"),
        "Top Genre" to (summary.topGenres.firstOrNull()?.genre ?: "—"),
    )

    var y = 570f
    highlights.forEach { (heading, value) ->
        canvas.drawRoundRect(RectF(64f, y, width - 64f, y + 150f), 32f, 32f, subCardPaint)
        canvas.drawText(heading, 108f, y + 54f, labelPaint)
        val clipped = if (value.length > 34) value.take(33) + "…" else value
        canvas.drawText(clipped, 108f, y + 112f, rowTitlePaint)
        y += 174f
    }

    canvas.drawText("Generated by MusicLi", 72f, height - 48f, labelPaint)

    val outFile = File(context.cacheDir, "musicli_stats_card.png")
    runCatching {
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share listening stats"))
    }.also {
        bitmap.recycle()
    }
}
