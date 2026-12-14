package com.drliki.MusicLi.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.PlayNextMode
import com.drliki.MusicLi.presentation.viewmodel.PlayNextInsertionStyle
import com.drliki.MusicLi.presentation.viewmodel.defaultInsertionStyle
import com.drliki.MusicLi.ui.theme.LocalPlayNextMode

@Composable
fun playNextActionLabel(
    mode: PlayNextMode = LocalPlayNextMode.current,
    compact: Boolean = false
): String = when (mode) {
    PlayNextMode.AFTER_PLAYING -> if (compact) {
        stringResource(R.string.home_discover_action_next)
    } else {
        stringResource(R.string.action_queue_next)
    }
    PlayNextMode.SEQUENTIAL -> if (compact) {
        stringResource(R.string.action_discover_next_sequential)
    } else {
        stringResource(R.string.action_queue_next_sequential)
    }
    PlayNextMode.TAP_OR_LONG_PRESS -> if (compact) {
        stringResource(R.string.home_discover_action_next)
    } else {
        stringResource(R.string.action_queue_next_hold)
    }
}

/**
 * Shared Play Next action pill supporting tap (`mode.defaultInsertionStyle()`) and haptic
 * long-press (`PlayNextInsertionStyle.SEQUENTIAL` when `mode == TAP_OR_LONG_PRESS`, or default
 * sequential insertion if desired) with adaptive scrolling label when tight on width.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayNextActionButton(
    onPlayNext: (PlayNextInsertionStyle) -> Unit,
    modifier: Modifier = Modifier,
    mode: PlayNextMode = LocalPlayNextMode.current,
    compactLabel: Boolean = false,
    icon: ImageVector = if (compactLabel) Icons.Rounded.SkipNext else Icons.AutoMirrored.Filled.QueueMusic,
    iconContentDescription: String? = null,
    iconSize: Dp = 18.dp,
    containerColor: Color = MaterialTheme.colorScheme.tertiary,
    contentColor: Color = MaterialTheme.colorScheme.onTertiary,
    shape: Shape = CircleShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    labelStyle: TextStyle = MaterialTheme.typography.labelLarge,
    labelWeight: FontWeight = FontWeight.SemiBold,
) {
    val haptic = LocalHapticFeedback.current
    val label = playNextActionLabel(mode = mode, compact = compactLabel)

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPlayNext(mode.defaultInsertionStyle())
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPlayNext(PlayNextInsertionStyle.SEQUENTIAL)
                }
            )
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = iconContentDescription,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(if (compactLabel) 4.dp else 8.dp))
            AutoScrollingText(
                text = label,
                style = labelStyle.copy(fontWeight = labelWeight, color = contentColor),
                role = ScrollingTextRole.FOCUS,
                gradientWidth = 12.dp
            )
        }
    }
}

/**
 * Compact 3-pill inline selector placed inside Song/Album/Genre/Playlist/Queue menus so users
 * can flip Play Next insertion behavior right inside the menu without visiting Settings.
 */
@Composable
fun PlayNextInlineModeStrip(
    selectedMode: PlayNextMode,
    onSelectMode: (PlayNextMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.play_next_mode_strip_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayNextMode.entries.forEach { option ->
                val isSelected = option == selectedMode
                val label = when (option) {
                    PlayNextMode.AFTER_PLAYING -> stringResource(R.string.play_next_mode_pill_after)
                    PlayNextMode.SEQUENTIAL -> stringResource(R.string.play_next_mode_pill_sequential)
                    PlayNextMode.TAP_OR_LONG_PRESS -> stringResource(R.string.play_next_mode_pill_tap_hold)
                }
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectMode(option)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {
                            role = Role.RadioButton
                            selected = isSelected
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AutoScrollingText(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            ),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            role = ScrollingTextRole.FOCUS,
                            gradientWidth = 10.dp
                        )
                    }
                }
            }
        }
    }
}
