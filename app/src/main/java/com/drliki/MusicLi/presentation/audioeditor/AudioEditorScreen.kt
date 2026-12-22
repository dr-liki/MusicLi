package com.drliki.MusicLi.presentation.audioeditor

import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drliki.MusicLi.data.audioeditor.AudioEditorMode
import com.drliki.MusicLi.data.audioeditor.AudioEffectsConfig
import com.drliki.MusicLi.data.audioeditor.AudioExportFormat
import com.drliki.MusicLi.data.audioeditor.AudioMetadataDraft
import com.drliki.MusicLi.data.audioeditor.AudioWaveformData
import com.drliki.MusicLi.data.audioeditor.NoiseProfileData
import com.drliki.MusicLi.data.audioeditor.PreparedEditResult
import com.drliki.MusicLi.data.audioeditor.formatCompactDuration
import com.drliki.MusicLi.data.audioeditor.formatEditorTimestamp
import com.drliki.MusicLi.data.audioeditor.formatFileSizeMb
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.ui.theme.RoundedSans
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlin.math.abs

private val NudgeStepOptionsMs = listOf(100L, 250L, 500L, 1_000L)

private enum class DragTarget { START, END, PLAYHEAD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioEditorDialog(
    song: Song,
    sourcePath: String?,
    allowReplaceOriginal: Boolean,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workspace = remember(song.id, sourcePath) {
        AudioEditorWorkspace(context.applicationContext, song, sourcePath)
    }

    var isCancelled by remember { mutableStateOf(false) }
    var isDecoding by remember { mutableStateOf(true) }
    var decodeProgress by remember { mutableIntStateOf(0) }
    var decodeError by remember { mutableStateOf<String?>(null) }
    var waveform by remember { mutableStateOf<AudioWaveformData?>(null) }

    var editorMode by remember { mutableStateOf(AudioEditorMode.TRIM) }
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(song.duration.coerceAtLeast(1_000L)) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var nudgeStepIndex by remember { mutableIntStateOf(1) } // 250 ms (.25 s) default
    var selectedFormat by remember {
        mutableStateOf(AudioExportFormat.defaultForMimeOrPath(song.mimeType, sourcePath ?: song.path))
    }

    var effects by remember { mutableStateOf(AudioEffectsConfig()) }
    var effectsExpanded by remember { mutableStateOf(false) }
    var noiseProfile by remember { mutableStateOf<NoiseProfileData?>(null) }
    var isCapturingNoise by remember { mutableStateOf(false) }

    var isPreparing by remember { mutableStateOf(false) }
    var prepareProgress by remember { mutableIntStateOf(0) }
    var prepareStatus by remember { mutableStateOf("") }
    var preparedResult by remember { mutableStateOf<PreparedEditResult?>(null) }

    var showJumpMenu by remember { mutableStateOf(false) }
    var showMetadataSheet by remember { mutableStateOf(false) }
    var pendingReplaceMode by remember { mutableStateOf(false) }
    var metadataDraft by remember(song.id) { mutableStateOf(workspace.initialMetadataDraft()) }
    var isSaving by remember { mutableStateOf(false) }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Original replaced successfully", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Edited copy saved; original kept", Toast.LENGTH_SHORT).show()
        }
        onSaved()
        onDismiss()
    }

    DisposableEffect(workspace) {
        onDispose {
            isCancelled = true
            workspace.cleanup()
        }
    }

    LaunchedEffect(workspace) {
        try {
            val data = workspace.loadWaveformAndArtwork(
                cancelled = { isCancelled },
                onProgress = { decodeProgress = it },
            )
            waveform = data
            startMs = 0L
            endMs = data.durationMs.coerceAtLeast(500L)
            playheadMs = 0L
            workspace.preparePlayerFor(
                path = workspace.decodedWavFile.absolutePath,
                onPrepared = {},
                onComplete = { isPlaying = false },
            )
            isDecoding = false
        } catch (e: Exception) {
            decodeError = e.message ?: "Failed to decode audio file"
            isDecoding = false
        }
    }

    LaunchedEffect(isPlaying, preparedResult, startMs, endMs, editorMode) {
        while (isActive && isPlaying) {
            val pos = workspace.currentPositionMs()
            playheadMs = pos
            if (preparedResult == null && editorMode == AudioEditorMode.TRIM && pos >= endMs) {
                workspace.pause()
                workspace.seekTo(startMs)
                playheadMs = startMs
                isPlaying = false
            }
            delay(40)
        }
    }

    val totalDurationMs = waveform?.durationMs ?: song.duration.coerceAtLeast(1_000L)
    val nudgeStepMs = NudgeStepOptionsMs[nudgeStepIndex]
    val nudgeLabel = when (nudgeStepMs) {
        100L -> ".10 s"
        250L -> ".25 s"
        500L -> ".50 s"
        else -> "1 s"
    }

    fun togglePlayback() {
        val targetPath = preparedResult?.filePath ?: workspace.decodedWavFile.absolutePath
        workspace.preparePlayerFor(
            path = targetPath,
            onPrepared = {
                if (workspace.isPlaying()) {
                    workspace.pause()
                    isPlaying = false
                } else {
                    val resumeFrom = if (preparedResult == null && editorMode == AudioEditorMode.TRIM &&
                        (playheadMs < startMs || playheadMs >= endMs)
                    ) startMs else playheadMs
                    workspace.play(resumeFrom)
                    playheadMs = resumeFrom
                    isPlaying = true
                }
            },
            onComplete = {
                isPlaying = false
                playheadMs = if (preparedResult == null && editorMode == AudioEditorMode.TRIM) startMs else 0L
            },
        )
    }

    fun seekPlayback(targetMs: Long) {
        val maxPos = preparedResult?.durationMs ?: totalDurationMs
        val clamped = targetMs.coerceIn(0L, maxPos)
        playheadMs = clamped
        workspace.seekTo(clamped)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background,
            contentColor = colors.onBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // MD3 Expressive Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Audio cutter",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = workspace.displayFileName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                when {
                    isDecoding -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(horizontal = 32.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Analyzing waveform… $decodeProgress%",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = RoundedSans),
                                )
                                LinearProgressIndicator(
                                    progress = { decodeProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            }
                        }
                    }

                    decodeError != null -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text(
                                    text = decodeError ?: "Unable to open audio file",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.error,
                                    textAlign = TextAlign.Center,
                                )
                                FilledTonalButton(onClick = onDismiss) {
                                    Text("Close")
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            // Waveform Card
                            Surface(
                                shape = AbsoluteSmoothCornerShape(24.dp, 60),
                                color = colors.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                InteractiveAudioWaveform(
                                    peaks = waveform?.peaks ?: FloatArray(0),
                                    totalDurationMs = totalDurationMs,
                                    startMs = startMs,
                                    endMs = endMs,
                                    playheadMs = playheadMs,
                                    mode = editorMode,
                                    enabled = preparedResult == null && !isPreparing,
                                    onStartChanged = { newStart ->
                                        startMs = newStart.coerceIn(0L, (endMs - 200L).coerceAtLeast(0L))
                                    },
                                    onEndChanged = { newEnd ->
                                        endMs = newEnd.coerceIn((startMs + 200L).coerceAtMost(totalDurationMs), totalDurationMs)
                                    },
                                    onPlayheadChanged = { seekPlayback(it) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(176.dp)
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                )
                            }

                            // Trim / Cut-out Mode Segmented Pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AudioEditorMode.entries.forEach { m ->
                                    val selected = editorMode == m
                                    Surface(
                                        onClick = {
                                            if (preparedResult == null) editorMode = m
                                        },
                                        shape = CircleShape,
                                        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
                                        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                        ) {
                                            Icon(
                                                imageVector = if (m == AudioEditorMode.TRIM) Icons.Rounded.ContentCut else Icons.Rounded.SwapHoriz,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = m.label,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }

                            // Transport Row (Play, RW, FW, Timestamp Jump)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilledTonalIconButton(
                                    onClick = ::togglePlayback,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play / Pause",
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { seekPlayback(playheadMs - 5_000L) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Rounded.FastRewind, contentDescription = "Rewind 5 seconds")
                                }
                                FilledTonalIconButton(
                                    onClick = { seekPlayback(playheadMs + 5_000L) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Rounded.FastForward, contentDescription = "Forward 5 seconds")
                                }
                                Box {
                                    Surface(
                                        onClick = { showJumpMenu = true },
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceContainerHigh,
                                        contentColor = colors.onSurface,
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = formatEditorTimestamp(playheadMs),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "Jump",
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showJumpMenu,
                                        onDismissRequest = { showJumpMenu = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Jump to beginning") },
                                            onClick = { showJumpMenu = false; seekPlayback(0L) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Jump to start (${formatEditorTimestamp(startMs)})") },
                                            onClick = { showJumpMenu = false; seekPlayback(startMs) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Jump to end (${formatEditorTimestamp(endMs)})") },
                                            onClick = { showJumpMenu = false; seekPlayback(endMs) },
                                        )
                                    }
                                }
                            }

                            // Start from / End at Steppers
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TimeStepperCard(
                                    label = "Start from",
                                    timeMs = startMs,
                                    stepLabel = nudgeLabel,
                                    enabled = preparedResult == null && !isPreparing,
                                    onMinus = { startMs = (startMs - nudgeStepMs).coerceAtLeast(0L) },
                                    onPlus = { startMs = (startMs + nudgeStepMs).coerceAtMost((endMs - 200L).coerceAtLeast(0L)) },
                                    onCycleStep = { nudgeStepIndex = (nudgeStepIndex + 1) % NudgeStepOptionsMs.size },
                                    modifier = Modifier.weight(1f),
                                )
                                TimeStepperCard(
                                    label = "End at",
                                    timeMs = endMs,
                                    stepLabel = nudgeLabel,
                                    enabled = preparedResult == null && !isPreparing,
                                    onMinus = { endMs = (endMs - nudgeStepMs).coerceAtLeast((startMs + 200L).coerceAtMost(totalDurationMs)) },
                                    onPlus = { endMs = (endMs + nudgeStepMs).coerceAtMost(totalDurationMs) },
                                    onCycleStep = { nudgeStepIndex = (nudgeStepIndex + 1) % NudgeStepOptionsMs.size },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            // Collapsible MD3 Effects Card (Cera Effects.kt DSP)
                            EffectsAccordionCard(
                                config = effects,
                                expanded = effectsExpanded,
                                hasNoiseProfile = noiseProfile != null,
                                isCapturingNoise = isCapturingNoise,
                                enabled = preparedResult == null && !isPreparing,
                                onToggleExpanded = { effectsExpanded = !effectsExpanded },
                                onConfigChanged = { effects = it },
                                onCaptureNoiseProfile = {
                                    scope.launch {
                                        isCapturingNoise = true
                                        val prof = workspace.captureNoiseProfile(startMs, endMs)
                                        isCapturingNoise = false
                                        if (prof != null) {
                                            noiseProfile = prof
                                            Toast.makeText(context, "Noise profile captured from selection", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Select a slightly longer noise stretch", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            )

                            // Format Selector
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Format",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurfaceVariant,
                                    ),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AudioExportFormat.entries.forEach { fmt ->
                                        val selected = selectedFormat == fmt
                                        Surface(
                                            onClick = {
                                                if (preparedResult == null && !isPreparing) {
                                                    selectedFormat = fmt
                                                }
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
                                            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
                                            modifier = Modifier
                                                .weight(1f)
                                                .border(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.5f),
                                                    shape = RoundedCornerShape(16.dp),
                                                ),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                Text(
                                                    text = fmt.title,
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                )
                                                Text(
                                                    text = fmt.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Stage 1 / Stage 2 Actions
                            AnimatedContent(
                                targetState = preparedResult,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "editorStage",
                            ) { prepared ->
                                if (prepared == null) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp, bottom = 18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (isPreparing) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = "$prepareStatus $prepareProgress%",
                                                    style = MaterialTheme.typography.labelLarge,
                                                )
                                                LinearProgressIndicator(
                                                    progress = { prepareProgress / 100f },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(CircleShape),
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        isPreparing = true
                                                        isPlaying = false
                                                        try {
                                                            val res = workspace.prepareEdit(
                                                                startMs = startMs,
                                                                endMs = endMs,
                                                                mode = editorMode,
                                                                effects = effects,
                                                                noiseProfile = noiseProfile,
                                                                format = selectedFormat,
                                                                cancelled = { isCancelled },
                                                                onProgress = { pct, label ->
                                                                    prepareProgress = pct
                                                                    prepareStatus = label
                                                                },
                                                            )
                                                            preparedResult = res
                                                            playheadMs = 0L
                                                            workspace.preparePlayerFor(
                                                                path = res.filePath,
                                                                onPrepared = {},
                                                                onComplete = { isPlaying = false },
                                                            )
                                                        } catch (e: Exception) {
                                                            Toast.makeText(
                                                                context,
                                                                e.message ?: "Prepare failed",
                                                                Toast.LENGTH_LONG,
                                                            ).show()
                                                        } finally {
                                                            isPreparing = false
                                                        }
                                                    }
                                                },
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(54.dp),
                                            ) {
                                                Text(
                                                    text = "Prepare",
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                                            }
                                        }
                                        TextButton(
                                            onClick = onDismiss,
                                            enabled = !isPreparing,
                                        ) {
                                            Text("Cancel")
                                        }
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp, bottom = 18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        // Preview Pill Card
                                        Surface(
                                            onClick = ::togglePlayback,
                                            shape = RoundedCornerShape(18.dp),
                                            color = colors.secondaryContainer,
                                            contentColor = colors.onSecondaryContainer,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Preview",
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = "Preview",
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    )
                                                    Text(
                                                        text = "${formatCompactDuration(prepared.durationMs)}  ·  ${formatFileSizeMb(prepared.fileSizeBytes)}  ·  ${prepared.actualExtension.uppercase()}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.onSecondaryContainer.copy(alpha = 0.8f),
                                                    )
                                                }
                                            }
                                        }

                                        Button(
                                            onClick = {
                                                pendingReplaceMode = false
                                                showMetadataSheet = true
                                            },
                                            enabled = !isSaving,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(54.dp),
                                        ) {
                                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(19.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "Save as a new file",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            )
                                        }

                                        if (allowReplaceOriginal) {
                                            OutlinedButton(
                                                onClick = {
                                                    pendingReplaceMode = true
                                                    showMetadataSheet = true
                                                },
                                                enabled = !isSaving,
                                                shape = CircleShape,
                                                modifier = Modifier.fillMaxWidth(),
                                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(
                                                        text = "Replace original file",
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    )
                                                    Text(
                                                        text = workspace.displayFileName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            TextButton(
                                                onClick = {
                                                    workspace.stopPlayback()
                                                    isPlaying = false
                                                    preparedResult = null
                                                    playheadMs = startMs
                                                    workspace.preparePlayerFor(
                                                        path = workspace.decodedWavFile.absolutePath,
                                                        onPrepared = {},
                                                        onComplete = { isPlaying = false },
                                                    )
                                                },
                                                enabled = !isSaving,
                                            ) {
                                                Text("Back to edit")
                                            }
                                            TextButton(onClick = onDismiss, enabled = !isSaving) {
                                                Text("Cancel")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMetadataSheet && preparedResult != null) {
        SaveMetadataSheet(
            draft = metadataDraft,
            extension = preparedResult!!.actualExtension,
            isReplace = pendingReplaceMode,
            isSaving = isSaving,
            onDraftChange = { metadataDraft = it },
            onDismiss = { if (!isSaving) showMetadataSheet = false },
            onConfirmSave = {
                val res = preparedResult ?: return@SaveMetadataSheet
                scope.launch {
                    isSaving = true
                    val outcome = if (pendingReplaceMode) {
                        workspace.replaceOriginal(res, metadataDraft)
                    } else {
                        workspace.saveAsNewFile(res, metadataDraft)
                    }
                    isSaving = false
                    when (outcome) {
                        is AudioEditorSaveOutcome.Success -> {
                            showMetadataSheet = false
                            Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                            onSaved()
                            onDismiss()
                        }
                        is AudioEditorSaveOutcome.RequiresDeleteApproval -> {
                            showMetadataSheet = false
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val pi = MediaStore.createDeleteRequest(
                                    context.contentResolver,
                                    listOf(outcome.originalUri),
                                )
                                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                            } else {
                                Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                                onSaved()
                                onDismiss()
                            }
                        }
                        is AudioEditorSaveOutcome.Failure -> {
                            Toast.makeText(context, outcome.error, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun InteractiveAudioWaveform(
    peaks: FloatArray,
    totalDurationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    mode: AudioEditorMode,
    enabled: Boolean,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onPlayheadChanged: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val safeTotal = totalDurationMs.coerceAtLeast(1L).toFloat()
    val startFrac = (startMs / safeTotal).coerceIn(0f, 1f)
    val endFrac = (endMs / safeTotal).coerceIn(startFrac, 1f)
    val headFrac = (playheadMs / safeTotal).coerceIn(0f, 1f)
    var dragTarget by remember { mutableStateOf<DragTarget?>(null) }

    Box(
        modifier = modifier
            .pointerInput(enabled, totalDurationMs, startFrac, endFrac) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onPlayheadChanged((frac * safeTotal).toLong())
                }
            }
            .pointerInput(enabled, totalDurationMs) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val sx = startFrac * w
                        val ex = endFrac * w
                        val hx = headFrac * w
                        dragTarget = when {
                            offset.y < size.height * 0.36f -> {
                                if (abs(offset.x - sx) <= abs(offset.x - ex)) DragTarget.START else DragTarget.END
                            }
                            offset.y > size.height * 0.72f -> DragTarget.PLAYHEAD
                            else -> {
                                val dS = abs(offset.x - sx)
                                val dE = abs(offset.x - ex)
                                val dH = abs(offset.x - hx)
                                when (minOf(dS, dE, dH)) {
                                    dS -> DragTarget.START
                                    dE -> DragTarget.END
                                    else -> DragTarget.PLAYHEAD
                                }
                            }
                        }
                    },
                    onDragEnd = { dragTarget = null },
                    onDragCancel = { dragTarget = null },
                    onDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val ms = (frac * safeTotal).toLong()
                        when (dragTarget) {
                            DragTarget.START -> onStartChanged(ms)
                            DragTarget.END -> onEndChanged(ms)
                            DragTarget.PLAYHEAD -> onPlayheadChanged(ms)
                            null -> Unit
                        }
                    },
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val trackTop = 18.dp.toPx()
            val trackBottom = h - 18.dp.toPx()
            val trackHeight = (trackBottom - trackTop).coerceAtLeast(1f)
            val centerY = (trackTop + trackBottom) / 2f
            val sx = startFrac * w
            val ex = endFrac * w
            val hx = headFrac * w

            // Background band
            drawRoundRect(
                color = colors.surfaceContainerHighest.copy(alpha = 0.7f),
                topLeft = Offset(0f, trackTop),
                size = Size(w, trackHeight),
                cornerRadius = CornerRadius(12.dp.toPx()),
            )
            // Selected highlight band
            if (mode == AudioEditorMode.TRIM) {
                drawRect(
                    color = colors.primaryContainer.copy(alpha = 0.55f),
                    topLeft = Offset(sx, trackTop),
                    size = Size((ex - sx).coerceAtLeast(1f), trackHeight),
                )
            } else {
                drawRect(
                    color = colors.errorContainer.copy(alpha = 0.5f),
                    topLeft = Offset(sx, trackTop),
                    size = Size((ex - sx).coerceAtLeast(1f), trackHeight),
                )
            }

            // Waveform bars
            if (peaks.isNotEmpty()) {
                val barGap = w / peaks.size
                val barStroke = (barGap * 0.65f).coerceIn(1.5f, 6f)
                peaks.forEachIndexed { idx, amp ->
                    val x = idx * barGap + barGap / 2f
                    val inRange = x in sx..ex
                    val active = if (mode == AudioEditorMode.TRIM) inRange else !inRange
                    val halfBar = (amp * trackHeight * 0.44f).coerceAtLeast(3f)
                    drawLine(
                        color = if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.35f),
                        start = Offset(x, centerY - halfBar),
                        end = Offset(x, centerY + halfBar),
                        strokeWidth = barStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Start & End handles
            val handleColor = if (mode == AudioEditorMode.TRIM) colors.primary else colors.error
            drawLine(handleColor, Offset(sx, trackTop - 6.dp.toPx()), Offset(sx, trackBottom), strokeWidth = 3f)
            drawCircle(handleColor, radius = 8.dp.toPx(), center = Offset(sx, 8.dp.toPx()))
            drawLine(handleColor, Offset(ex, trackTop - 6.dp.toPx()), Offset(ex, trackBottom), strokeWidth = 3f)
            drawCircle(handleColor, radius = 8.dp.toPx(), center = Offset(ex, 8.dp.toPx()))

            // Playhead scrubber
            drawLine(colors.onSurface, Offset(hx, trackTop), Offset(hx, h - 10.dp.toPx()), strokeWidth = 2.5f)
            drawCircle(colors.onSurface, radius = 7.dp.toPx(), center = Offset(hx, h - 8.dp.toPx()))
        }
    }
}

@Composable
private fun TimeStepperCard(
    label: String,
    timeMs: Long,
    stepLabel: String,
    enabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onCycleStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = AbsoluteSmoothCornerShape(20.dp, 60),
        color = colors.surfaceContainerLow,
        modifier = modifier.border(
            1.dp,
            colors.outlineVariant.copy(alpha = 0.45f),
            AbsoluteSmoothCornerShape(20.dp, 60),
        ),
    ) {
        Column(
            modifier = Modifier.padding(top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatEditorTimestamp(timeMs),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceContainerHigh)
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onMinus),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onCycleStep),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primary,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(enabled = enabled, onClick = onPlus),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun EffectsAccordionCard(
    config: AudioEffectsConfig,
    expanded: Boolean,
    hasNoiseProfile: Boolean,
    isCapturingNoise: Boolean,
    enabled: Boolean,
    onToggleExpanded: () -> Unit,
    onConfigChanged: (AudioEffectsConfig) -> Unit,
    onCaptureNoiseProfile: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = AbsoluteSmoothCornerShape(20.dp, 60),
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Effects",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                if (config.activeCount > 0) {
                    Badge(containerColor = colors.primary, contentColor = colors.onPrimary) {
                        Text(config.activeCount.toString())
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Toggle chips grid
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = config.normalize,
                            enabled = enabled,
                            onClick = { onConfigChanged(config.copy(normalize = !config.normalize)) },
                            label = { Text("Normalize", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = config.compressor,
                            enabled = enabled,
                            onClick = { onConfigChanged(config.copy(compressor = !config.compressor)) },
                            label = { Text("Compressor", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = config.highPass,
                            enabled = enabled,
                            onClick = { onConfigChanged(config.copy(highPass = !config.highPass)) },
                            label = { Text("High-pass", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = config.voiceEq,
                            enabled = enabled,
                            onClick = { onConfigChanged(config.copy(voiceEq = !config.voiceEq)) },
                            label = { Text("Voice EQ", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = config.deEss,
                            enabled = enabled,
                            onClick = { onConfigChanged(config.copy(deEss = !config.deEss)) },
                            label = { Text("De-esser", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = config.level,
                            enabled = enabled,
                            onClick = { onConfigChanged(config.copy(level = !config.level)) },
                            label = { Text("Level", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FilterChip(
                        selected = config.dereverb,
                        enabled = enabled,
                        onClick = { onConfigChanged(config.copy(dereverb = !config.dereverb)) },
                        label = { Text("Dereverb (reduce echo)", fontSize = 12.sp) },
                    )

                    // Amplify slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Amplify", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = String.format("%+.1f dB", config.amplifyDb),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        Slider(
                            value = config.amplifyDb,
                            onValueChange = { onConfigChanged(config.copy(amplifyDb = it)) },
                            valueRange = -12f..12f,
                            enabled = enabled,
                        )
                    }

                    // Fade in/out slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Fade in & out", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = if (config.fadeSeconds < 0.1f) "Off" else String.format("%.1f s", config.fadeSeconds),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        Slider(
                            value = config.fadeSeconds,
                            onValueChange = { onConfigChanged(config.copy(fadeSeconds = it)) },
                            valueRange = 0f..10f,
                            enabled = enabled,
                        )
                    }

                    // Noise reduction + profile capture
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Noise reduction", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = if (config.noiseReductionDb < 1f) "Off" else "${config.noiseReductionDb.toInt()} dB",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        Slider(
                            value = config.noiseReductionDb,
                            onValueChange = { onConfigChanged(config.copy(noiseReductionDb = it)) },
                            valueRange = 0f..24f,
                            enabled = enabled && hasNoiseProfile,
                        )
                        FilledTonalButton(
                            onClick = onCaptureNoiseProfile,
                            enabled = enabled && !isCapturingNoise,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCapturingNoise) "Capturing…"
                                else if (hasNoiseProfile) "Recapture noise profile"
                                else "Capture noise profile from selection",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    if (config.activeCount > 0) {
                        TextButton(
                            onClick = { onConfigChanged(AudioEffectsConfig()) },
                            enabled = enabled,
                        ) {
                            Text("Reset effects")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveMetadataSheet(
    draft: AudioMetadataDraft,
    extension: String,
    isReplace: Boolean,
    isSaving: Boolean,
    onDraftChange: (AudioMetadataDraft) -> Unit,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (isReplace) "Replace & edit metadata" else "Save & edit metadata",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold,
                ),
            )
            OutlinedTextField(
                value = draft.fileBaseName,
                onValueChange = { onDraftChange(draft.copy(fileBaseName = it)) },
                label = { Text("File name (.$extension)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.title,
                onValueChange = { onDraftChange(draft.copy(title = it)) },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.artist,
                onValueChange = { onDraftChange(draft.copy(artist = it)) },
                label = { Text("Artist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.album,
                onValueChange = { onDraftChange(draft.copy(album = it)) },
                label = { Text("Album") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draft.genre,
                    onValueChange = { onDraftChange(draft.copy(genre = it)) },
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = draft.year,
                    onValueChange = { onDraftChange(draft.copy(year = it)) },
                    label = { Text("Year") },
                    singleLine = true,
                    modifier = Modifier.width(108.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draft.trackNumber,
                    onValueChange = { onDraftChange(draft.copy(trackNumber = it)) },
                    label = { Text("Track") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = draft.discNumber,
                    onValueChange = { onDraftChange(draft.copy(discNumber = it)) },
                    label = { Text("Disc") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = draft.lyrics,
                onValueChange = { onDraftChange(draft.copy(lyrics = it)) },
                label = { Text("Embedded lyrics (optional)") },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Original cover art is preserved automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onConfirmSave,
                enabled = !isSaving && draft.fileBaseName.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving…")
                } else {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isReplace) "Replace & save" else "Save edited song")
                }
            }
        }
    }
}
