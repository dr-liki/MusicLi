package com.drliki.MusicLi.presentation.video

import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.video.StoryboardSpec
import com.drliki.MusicLi.data.video.VideoResizeMode
import kotlinx.coroutines.launch
import com.drliki.MusicLi.presentation.pip.LocalIsInPictureInPictureMode
import com.drliki.MusicLi.utils.PhoneOrientationPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs

@OptIn(UnstableApi::class)
@Composable
fun SyncedVideoDialog(
    viewModel: SyncedVideoViewModel,
    trackTitle: String,
    trackArtist: String,
    genre: String? = null,
    currentPositionProvider: () -> Long,
    audioDurationMs: Long,
    isPlayingProvider: () -> Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    effectivePlaybackSpeed: Float = 1.0f,
    isRemotePlaybackActive: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
) {
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    val isInPip = LocalIsInPictureInPictureMode.current
    LaunchedEffect(isInPip) {
        if (isInPip && isFullscreen) {
            viewModel.setFullscreen(false)
        }
    }
    if (!isFullscreen || isInPip) return

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resizeMode by viewModel.resizeMode.collectAsStateWithLifecycle()
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current

    var showControls by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showSyncPopover by remember { mutableStateOf(false) }
    var playerHostView by remember { mutableStateOf<View?>(null) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val cooldownSec by viewModel.rateLimitCooldownSec.collectAsStateWithLifecycle()
    var isSeeking by remember { mutableStateOf(false) }
    var seekPositionMs by remember { mutableFloatStateOf(0f) }
    var currentPositionMs by remember { mutableLongStateOf(currentPositionProvider()) }
    var isPlaying by remember { mutableStateOf(isPlayingProvider()) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffsetX by remember { mutableFloatStateOf(0f) }
    var zoomOffsetY by remember { mutableFloatStateOf(0f) }
    var statusBadgeText by remember { mutableStateOf<String?>(null) }
    var statusBadgeSeq by remember { mutableIntStateOf(0) }

    val latestAudioDurationMs by rememberUpdatedState(audioDurationMs)
    val latestCurrentPositionProvider by rememberUpdatedState(currentPositionProvider)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
    val latestResizeMode by rememberUpdatedState(resizeMode)

    val readyState = uiState as? SyncedVideoUiState.Ready
    var videoAspectRatio by remember(readyState?.bundle?.videoId, readyState?.activeStream?.itag) {
        mutableFloatStateOf(
            if (readyState != null) computeVideoAspectRatio(viewModel.player, readyState.activeStream) else 16f / 9f,
        )
    }

    if (readyState != null) {
        DisposableEffect(readyState.bundle.videoId, readyState.activeStream.itag) {
            val player = viewModel.player
            videoAspectRatio = computeVideoAspectRatio(player, readyState.activeStream)
            val listener = object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                        if (ratio > 0f && ratio.isFinite()) {
                            videoAspectRatio = ratio
                        }
                    }
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
            }
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            if (!isSeeking) {
                currentPositionMs = currentPositionProvider()
            }
            isPlaying = isPlayingProvider()
            delay(200)
        }
    }

    // Auto-hide controls after 3 seconds of inactivity when not scrubbing or choosing quality/sync
    LaunchedEffect(showControls, isSeeking, showQualityDialog, showSyncPopover, hudInteractionTick) {
        if (showControls && !isSeeking && !showQualityDialog && !showSyncPopover) {
            delay(3_000L)
            showControls = false
        }
    }

    // Fade out floating Video Size / Zoom / Double-tap seek pill after 1.1s
    LaunchedEffect(statusBadgeSeq) {
        if (statusBadgeSeq > 0) {
            delay(1_100L)
            statusBadgeText = null
        }
    }

    DisposableEffect(view) {
        val activity = (view.context as? Activity)
            ?: generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>().firstOrNull()
        val isLargeScreen = PhoneOrientationPolicy.isLargeScreen(activity)
        val prevOrientation = activity?.requestedOrientation
        if (activity != null && !isLargeScreen) {
            PhoneOrientationPolicy.setFullscreenLandscapeOverride(activity, true)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevBehavior = insetsController?.systemBarsBehavior
        insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            if (!PhoneOrientationPolicy.isLargeScreen(activity)) {
                PhoneOrientationPolicy.setFullscreenLandscapeOverride(activity, false)
                if (prevOrientation != null) {
                    activity?.requestedOrientation = prevOrientation
                }
            }
            if (prevBehavior != null) insetsController.systemBarsBehavior = prevBehavior
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun showBadge(label: String) {
        statusBadgeText = label
        statusBadgeSeq++
    }

    Dialog(
        onDismissRequest = { viewModel.setFullscreen(false) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            val dialogController = dialogWindow?.let { WindowCompat.getInsetsController(it, dialogView) }
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                dialogController?.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                dialogController?.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                dialogController?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        BackHandler {
            viewModel.setFullscreen(false)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = uiState) {
                is SyncedVideoUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        IconButton(
                            onClick = { viewModel.setFullscreen(false) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.displayCutout))
                                .padding(16.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.video_close_cd),
                                tint = Color.White,
                            )
                        }
                    }
                }
                is SyncedVideoUiState.Error -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        SyncedVideoStatusPrompt(
                            message = state.message,
                            onRetry = { viewModel.refreshCurrentVideoLink(currentPositionProvider()) },
                            onChooseVideo = { viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs) },
                            chooseVideoLabel = stringResource(R.string.video_choose_video),
                            cooldownSeconds = if (state.message == VIDEO_ERROR_RATE_LIMITED) cooldownSec else 0,
                            onResetSession = if (state.message == VIDEO_ERROR_RATE_LIMITED) {
                                { viewModel.resetYouTubeSessionAndRetry() }
                            } else null,
                        )
                        Spacer(Modifier.height(16.dp))
                        IconButton(onClick = { viewModel.setFullscreen(false) }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.video_close_cd), tint = Color.White)
                        }
                    }
                }
                is SyncedVideoUiState.Ready -> {
                    SyncedVideoClockEffect(
                        viewModel = viewModel,
                        state = state,
                        currentPositionProvider = currentPositionProvider,
                        isPlayingProvider = isPlayingProvider,
                        effectivePlaybackSpeed = effectivePlaybackSpeed,
                        isRemotePlaybackActive = isRemotePlaybackActive,
                    )
                    val player = viewModel.player
                    val layoutRes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        R.layout.synced_video_player_surface
                    } else {
                        R.layout.synced_video_player_texture
                    }
                    val latestAspect by rememberUpdatedState(videoAspectRatio)

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                (LayoutInflater.from(ctx).inflate(layoutRes, null) as PlayerView).apply {
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    useController = false
                                    subtitleView?.visibility = View.GONE
                                    setKeepContentOnPlayerReset(true)
                                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                    setBackgroundColor(android.graphics.Color.BLACK)
                                    this.player = player
                                    playerHostView = this
                                    viewModel.resyncSurfaceOutput()
                                }
                            },
                            update = { pv ->
                                if (pv.player !== player) {
                                    pv.player = player
                                    viewModel.resyncSurfaceOutput()
                                }
                                pv.subtitleView?.visibility = View.GONE
                                val desiredMode = when (resizeMode) {
                                    VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                }
                                if (pv.resizeMode != desiredMode) {
                                    pv.resizeMode = desiredMode
                                }
                            },
                            onRelease = { pv ->
                                pv.player = null
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = zoomOffsetX
                                    translationY = zoomOffsetY
                                },
                        )
                    }

                    if (state.isStreamEnded && !state.isEndedPromptDismissed) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            VideoEndedRepeatPrompt(
                                onRepeat = { viewModel.restartEndedStream(currentPositionProvider()) },
                                onStop = { viewModel.dismissEndedPrompt() },
                                onChooseVideo = {
                                    viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs)
                                },
                            )
                        }
                    } else if (state.isRefreshing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Color.White)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.video_refreshing_stream),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    // Pinch-to-Zoom & Pan + Single Tap (HUD) + Double Tap (±10s seek)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    val startScale = zoomScale
                                    val startMode = latestResizeMode
                                    var didTransform = false
                                    var crossedFillSnap = false

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount == 0) break

                                        if (pressedCount >= 2 || (zoomScale > 1.02f && didTransform)) {
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            if (zoomChange != 1f || panChange != androidx.compose.ui.geometry.Offset.Zero) {
                                                didTransform = true
                                                val nextScale = (zoomScale * zoomChange).coerceIn(0.75f, 4.0f)
                                                val fillTarget = computeFillScale(
                                                    width = size.width,
                                                    height = size.height,
                                                    videoAspectRatio = latestAspect,
                                                )
                                                if (startMode == VideoResizeMode.FIT &&
                                                    fillTarget != null &&
                                                    !crossedFillSnap &&
                                                    abs(nextScale - fillTarget) / fillTarget <= 0.05f
                                                ) {
                                                    crossedFillSnap = true
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                zoomScale = nextScale
                                                val maxPanX = ((size.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                                val maxPanY = ((size.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                                zoomOffsetX = (zoomOffsetX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                                zoomOffsetY = (zoomOffsetY + panChange.y).coerceIn(-maxPanY, maxPanY)
                                                showBadge(String.format(Locale.getDefault(), "%.1f×", nextScale))
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }

                                    if (didTransform) {
                                        val fillTarget = computeFillScale(
                                            width = size.width,
                                            height = size.height,
                                            videoAspectRatio = latestAspect,
                                        )
                                        when {
                                            startMode == VideoResizeMode.FIT &&
                                                fillTarget != null &&
                                                zoomScale in (fillTarget * 0.90f)..(fillTarget * 1.25f) &&
                                                startScale <= 1.05f -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.setVideoResizeMode(VideoResizeMode.ZOOM)
                                                zoomScale = 1f
                                                zoomOffsetX = 0f
                                                zoomOffsetY = 0f
                                                showBadge(VideoResizeMode.ZOOM.label)
                                            }
                                            startMode != VideoResizeMode.FIT &&
                                                startScale <= 1.05f &&
                                                zoomScale < 0.88f -> {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.setVideoResizeMode(VideoResizeMode.FIT)
                                                zoomScale = 1f
                                                zoomOffsetX = 0f
                                                zoomOffsetY = 0f
                                                showBadge(VideoResizeMode.FIT.label)
                                            }
                                            zoomScale < 1.05f -> {
                                                zoomScale = 1f
                                                zoomOffsetX = 0f
                                                zoomOffsetY = 0f
                                            }
                                        }
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        showControls = !showControls
                                        if (showControls) hudInteractionTick++
                                    },
                                    onDoubleTap = { offset ->
                                        val duration = latestAudioDurationMs
                                        val currentPos = latestCurrentPositionProvider()
                                        val isBackward = offset.x < size.width / 2f
                                        val nextPos = if (isBackward) {
                                            (currentPos - 10_000L).coerceAtLeast(0L)
                                        } else {
                                            val rawForward = currentPos + 10_000L
                                            if (duration > 0L) rawForward.coerceAtMost(duration) else rawForward
                                        }
                                        currentPositionMs = nextPos
                                        latestOnSeekTo(nextPos)
                                        showBadge(if (isBackward) "-10s" else "+10s")
                                        if (showControls) hudInteractionTick++
                                    },
                                )
                            },
                    )

                    AnimatedVisibility(
                        visible = showControls,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.5f))
                                .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.displayCutout))
                                .padding(20.dp),
                        ) {
                            // Top HUD: 3 distinct lines
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter),
                            ) {
                                // Line 1: Song title on left, Exit Fullscreen on right
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = trackTitle,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    IconButton(
                                        onClick = { viewModel.setFullscreen(false) },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FullscreenExit,
                                            contentDescription = "Exit Fullscreen",
                                            tint = Color.White,
                                        )
                                    }
                                }

                                // Line 2: Artist name
                                Text(
                                    text = trackArtist,
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                Spacer(Modifier.height(8.dp))

                                // Line 3: Quality pill + Video Size pill + Rotate + Refresh + Search + PiP
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Quality Badge Pill
                                    Surface(
                                        onClick = {
                                            hudInteractionTick++
                                            showQualityDialog = true
                                        },
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.2f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.HighQuality,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = state.currentQualityLabel,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }

                                    // Video Size Pill (Fit -> Fill -> Zoom)
                                    Surface(
                                        onClick = {
                                            hudInteractionTick++
                                            zoomScale = 1f
                                            zoomOffsetX = 0f
                                            zoomOffsetY = 0f
                                            val nextMode = viewModel.cycleVideoResizeMode()
                                            showBadge(nextMode.label)
                                        },
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.2f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = when (resizeMode) {
                                                    VideoResizeMode.FIT -> Icons.Rounded.AspectRatio
                                                    VideoResizeMode.FILL -> Icons.Rounded.Fullscreen
                                                    VideoResizeMode.ZOOM -> Icons.Rounded.ZoomIn
                                                },
                                                contentDescription = "Video size",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = resizeMode.label,
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }

                                    // Sync Offset Pill / Popover (Q8-A)
                                    Surface(
                                        onClick = {
                                            hudInteractionTick++
                                            showSyncPopover = !showSyncPopover
                                        },
                                        shape = CircleShape,
                                        color = if (showSyncPopover || state.bundle.manualOffsetMs != 0L) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                        } else {
                                            Color.White.copy(alpha = 0.2f)
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Sync offset",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Sync",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }

                                    // Save Current Frame Button (C4)
                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            coroutineScope.launch {
                                                val savedUri = VideoFrameSaver.saveCurrentFrame(
                                                    context = view.context,
                                                    rootView = playerHostView,
                                                    title = trackTitle,
                                                )
                                                android.widget.Toast.makeText(
                                                    view.context,
                                                    if (savedUri != null) "Frame saved to Pictures/MusicLi" else "Unable to save frame",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CameraAlt,
                                            contentDescription = "Save frame",
                                            tint = Color.White,
                                        )
                                    }

                                    // Screen Rotation Button
                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            val activity = (view.context as? Activity)
                                                ?: generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
                                                    .filterIsInstance<Activity>().firstOrNull()
                                            val currentOrientation = activity?.resources?.configuration?.orientation
                                            val targetOrientation = if (currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                            } else {
                                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                            }
                                            activity?.requestedOrientation = targetOrientation
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ScreenRotation,
                                            contentDescription = stringResource(R.string.video_rotate_screen),
                                            tint = Color.White,
                                        )
                                    }

                                    // Refresh Link Button
                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            viewModel.refreshCurrentVideoLink(currentPositionProvider())
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = stringResource(R.string.video_refresh_link),
                                            tint = Color.White,
                                        )
                                    }

                                    // Search / Choose Video Button
                                    IconButton(
                                        onClick = {
                                            hudInteractionTick++
                                            viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs)
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = stringResource(R.string.video_choose_video),
                                            tint = Color.White,
                                        )
                                    }

                                    if (onEnterPip != null) {
                                        IconButton(
                                            onClick = {
                                                hudInteractionTick++
                                                onEnterPip()
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PictureInPictureAlt,
                                                contentDescription = stringResource(R.string.video_pip_cd),
                                                tint = Color.White,
                                            )
                                        }
                                    }
                                }

                                if (showSyncPopover) {
                                    Spacer(Modifier.height(8.dp))
                                    SyncOffsetNudgeBar(
                                        currentOffsetMs = state.bundle.manualOffsetMs,
                                        onAdjust = {
                                            hudInteractionTick++
                                            viewModel.adjustManualOffsetMs(it)
                                        },
                                        onReset = {
                                            hudInteractionTick++
                                            viewModel.resetManualOffsetMs()
                                        },
                                        darkSurface = true,
                                    )
                                }
                            }

                            // Center Play/Pause & Replay/Forward
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(40.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        val newPos = (currentPositionMs - 10_000L).coerceAtLeast(0L)
                                        currentPositionMs = newPos
                                        onSeekTo(newPos)
                                    },
                                    modifier = Modifier.size(56.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Replay10,
                                        contentDescription = "Replay 10s",
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onPlayPause()
                                        isPlaying = !isPlaying
                                    },
                                    modifier = Modifier.size(72.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(56.dp),
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        val rawForward = currentPositionMs + 10_000L
                                        val newPos = if (audioDurationMs > 0L) rawForward.coerceAtMost(audioDurationMs) else rawForward
                                        currentPositionMs = newPos
                                        onSeekTo(newPos)
                                    },
                                    modifier = Modifier.size(56.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Forward10,
                                        contentDescription = stringResource(R.string.video_forward_10_cd),
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }

                            // Bottom Timeline & Duration
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter),
                            ) {
                                val currentMs = if (isSeeking) seekPositionMs.toLong() else currentPositionMs
                                val storyboard = remember(state.bundle.storyboardSpec) {
                                    StoryboardSpec.parse(state.bundle.storyboardSpec)
                                }
                                if (isSeeking && storyboard != null) {
                                    val tile = storyboard.tileAt(currentMs + state.bundle.introOffsetMs + state.bundle.manualOffsetMs)
                                    if (tile != null) {
                                        val density = androidx.compose.ui.platform.LocalDensity.current
                                        val thumbW = with(density) { tile.width.toDp() }.coerceIn(96.dp, 180.dp)
                                        val thumbH = with(density) { tile.height.toDp() }.coerceIn(54.dp, 108.dp)
                                        val sheetW = thumbW * (tile.sheetWidth.toFloat() / tile.width.coerceAtLeast(1))
                                        val sheetH = thumbH * (tile.sheetHeight.toFloat() / tile.height.coerceAtLeast(1))
                                        val offsetX = -thumbW * (tile.left.toFloat() / tile.width.coerceAtLeast(1))
                                        val offsetY = -thumbH * (tile.top.toFloat() / tile.height.coerceAtLeast(1))
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(thumbW, thumbH)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.Black),
                                            ) {
                                                coil.compose.AsyncImage(
                                                    model = tile.sheetUrl,
                                                    contentDescription = null,
                                                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                                                    modifier = Modifier
                                                        .requiredSize(sheetW, sheetH)
                                                        .offset(x = offsetX, y = offsetY),
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = formatTime(currentMs),
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                                Slider(
                                    value = if (audioDurationMs > 0) (currentMs.toFloat() / audioDurationMs).coerceIn(0f, 1f) else 0f,
                                    enabled = audioDurationMs > 0L,
                                    onValueChange = { frac ->
                                        if (audioDurationMs > 0L) {
                                            isSeeking = true
                                            seekPositionMs = frac * audioDurationMs
                                        }
                                    },
                                    onValueChangeFinished = {
                                        if (audioDurationMs > 0L) {
                                            viewModel.onSeekDispatched()
                                            onSeekTo(seekPositionMs.toLong())
                                            currentPositionMs = seekPositionMs.toLong()
                                        }
                                        isSeeking = false
                                        hudInteractionTick++
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = Color.White,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = formatTime(currentMs),
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 12.sp,
                                    )
                                    Text(
                                        text = formatTime(audioDurationMs),
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }

                    // Transient floating Resize / Zoom / Seek badge
                    AnimatedVisibility(
                        visible = statusBadgeText != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.displayCutout))
                            .padding(top = 24.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.72f),
                        ) {
                            Text(
                                text = statusBadgeText.orEmpty(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }

                    if (showQualityDialog) {
                        VideoQualityDialog(
                            bundle = state.bundle,
                            selectedHeight = state.selectedHeight,
                            onSelectQuality = { viewModel.selectQuality(it) },
                            onDismiss = {
                                showQualityDialog = false
                                hudInteractionTick++
                            },
                            autoSummaryLabel = viewModel.autoQualitySummaryLabel(),
                            durationMsFallback = audioDurationMs.takeIf { it > 0L },
                        )
                    }
                }
            }

            VideoCandidatePickerDialog(
                viewModel = viewModel,
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                audioDurationMs = audioDurationMs,
            )
        }
    }
}

private fun computeFillScale(width: Int, height: Int, videoAspectRatio: Float): Float? {
    if (width <= 0 || height <= 0 || videoAspectRatio <= 0f) return null
    val containerAspect = width.toFloat() / height.toFloat()
    val fill = maxOf(containerAspect / videoAspectRatio, videoAspectRatio / containerAspect)
    return fill.takeIf { it >= 1.03f }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
