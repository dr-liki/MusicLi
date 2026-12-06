package com.drliki.MusicLi.presentation.components.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.presentation.components.PlaybackSpeedControls
import com.drliki.MusicLi.presentation.components.rememberModalSheetState
import com.drliki.MusicLi.ui.theme.RoundedSans
import com.drliki.MusicLi.utils.PlaybackSpeedUtils
import kotlinx.coroutines.launch

/**
 * The playback speed picker, reachable from the player. Supports both per-queue custom
 * playback speeds (when enabled) and updating the global default speed preference.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSpeedBottomSheet(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    activeQueueTitle: String? = null,
    perQueueSpeedEnabled: Boolean = false,
    queueCustomSpeed: Float? = null,
    globalSpeed: Float = speed,
    onQueueSpeedChange: ((Float?) -> Unit)? = null,
    onGlobalSpeedChange: ((Float) -> Unit)? = null,
) {
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val supportsQueueScope = perQueueSpeedEnabled && !activeQueueTitle.isNullOrBlank() && onQueueSpeedChange != null
    var editingQueueScope by rememberSaveable(supportsQueueScope) { mutableStateOf(supportsQueueScope) }

    val displayedSpeed = if (supportsQueueScope && editingQueueScope) {
        queueCustomSpeed ?: globalSpeed
    } else if (supportsQueueScope) {
        globalSpeed
    } else {
        speed
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        },
        containerColor = colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (supportsQueueScope) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = editingQueueScope,
                        onClick = { editingQueueScope = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text(
                            text = stringResource(R.string.playback_speed_scope_queue),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SegmentedButton(
                        selected = !editingQueueScope,
                        onClick = { editingQueueScope = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text(
                            text = stringResource(R.string.playback_speed_scope_global),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (editingQueueScope) {
                    Text(
                        text = stringResource(R.string.playback_speed_per_queue_hint, activeQueueTitle.orEmpty()),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            PlaybackSpeedControls(
                speed = displayedSpeed,
                onSpeedChange = { updated ->
                    if (supportsQueueScope && editingQueueScope) {
                        onQueueSpeedChange?.invoke(updated)
                    } else if (supportsQueueScope && onGlobalSpeedChange != null) {
                        onGlobalSpeedChange.invoke(updated)
                    } else {
                        onSpeedChange(updated)
                    }
                },
                titleStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold
                )
            )

            if (supportsQueueScope && editingQueueScope && queueCustomSpeed != null) {
                OutlinedButton(
                    onClick = { onQueueSpeedChange?.invoke(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(
                            R.string.playback_speed_reset_global,
                            PlaybackSpeedUtils.formatCompact(globalSpeed, locale)
                        )
                    )
                }
            }

            Button(
                onClick = {
                    scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_done))
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
