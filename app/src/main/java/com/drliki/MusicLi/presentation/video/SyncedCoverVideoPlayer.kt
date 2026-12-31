package com.drliki.MusicLi.presentation.video

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.drliki.MusicLi.presentation.pip.LocalIsInPictureInPictureMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.video.YouTubeVideoStream
import kotlinx.coroutines.delay

@Composable
fun SyncedCoverVideoPlayer(
    viewModel: SyncedVideoViewModel,
    trackTitle: String,
    trackArtist: String,
    genre: String? = null,
    currentPositionProvider: () -> Long,
    audioDurationMs: Long,
    isPlayingProvider: () -> Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    effectivePlaybackSpeed: Float = 1.0f,
    isRemotePlaybackActive: Boolean = false,
    onEnterPortraitBackground: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    val isPortraitBackground by viewModel.isPortraitBackground.collectAsStateWithLifecycle()
    val isInPip = LocalIsInPictureInPictureMode.current
    val latestAudioDurationMs by rememberUpdatedState(audioDurationMs)
    val latestCurrentPositionProvider by rememberUpdatedState(currentPositionProvider)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
    var showControls by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }

    val readyState = uiState as? SyncedVideoUiState.Ready
    var videoAspectRatio by remember(readyState?.bundle?.videoId, readyState?.activeStream?.itag) {
        mutableFloatStateOf(
            readyState?.activeStream?.let { s ->
                val w = s.width?.takeIf { it > 0 }
                val h = s.height?.takeIf { it > 0 }
                if (w != null && h != null) w.toFloat() / h.toFloat() else null
            } ?: 16f / 9f
        )
    }

    if (readyState != null) {
        DisposableEffect(readyState.bundle.videoId, readyState.activeStream.itag) {
            val player = viewModel.player
            val streamRatio = readyState.activeStream.let { s ->
                val w = s.width?.takeIf { it > 0 }
                val h = s.height?.takeIf { it > 0 }
                if (w != null && h != null) w.toFloat() / h.toFloat() else null
            }
            if (streamRatio != null && streamRatio.isFinite() && streamRatio > 0f) {
                videoAspectRatio = streamRatio
            }
            val listener = object : androidx.media3.common.Player.Listener {
                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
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

    LaunchedEffect(showControls) {
        if (showControls) {
            delay(4000)
            showControls = false
        }
    }

    val containerAspectRatio = if (readyState != null) {
        videoAspectRatio.coerceIn(0.6f, 2.6f)
    } else {
        16f / 9f
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val aspectFittedModifier = if (maxHeight != androidx.compose.ui.unit.Dp.Unspecified && maxHeight < maxWidth) {
            val expectedHeightAtFullWidth = maxWidth / containerAspectRatio
            if (expectedHeightAtFullWidth > maxHeight + 1.dp) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(containerAspectRatio)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(containerAspectRatio)
            }
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(containerAspectRatio)
        }

        Box(
            modifier = aspectFittedModifier
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = uiState) {
                is SyncedVideoUiState.Loading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(36.dp),
                            color = Color.White,
                            strokeWidth = 3.dp,
                        )
                        Spacer(Modifier.padding(top = 12.dp))
                        Text(
                            text = stringResource(R.string.video_loading_official),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 13.sp,
                        )
                    }
                }
                is SyncedVideoUiState.Error -> {
                    val cooldownSec by viewModel.rateLimitCooldownSec.collectAsStateWithLifecycle()
                    SyncedVideoStatusPrompt(
                        message = state.message,
                        onRetry = {
                            viewModel.refreshCurrentVideoLink(currentPositionProvider())
                        },
                        onChooseVideo = {
                            viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs)
                        },
                        chooseVideoLabel = stringResource(R.string.video_choose_video),
                        cooldownSeconds = if (state.message == VIDEO_ERROR_RATE_LIMITED) cooldownSec else 0,
                        onResetSession = if (state.message == VIDEO_ERROR_RATE_LIMITED) {
                            { viewModel.resetYouTubeSessionAndRetry() }
                        } else null,
                    )
                }
                is SyncedVideoUiState.Ready -> {
                    val player = viewModel.player

                    // SurfaceView on API 34+, TextureView on older APIs, with resync flush on attach
                    if (!isFullscreen && !isPortraitBackground && !isInPip) {
                        AdaptiveSyncedVideoSurface(
                            player = player,
                            modifier = Modifier.fillMaxSize(),
                            onSurfaceAttached = { viewModel.resyncSurfaceOutput() },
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(32.dp),
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                )
                                Spacer(Modifier.padding(top = 8.dp))
                                Text(
                                    text = stringResource(R.string.video_refreshing_stream),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }

                    // Interpolated audio clock + speed-centered Phase-Locked Loop (50ms tick)
                    if (!isFullscreen && !isPortraitBackground && !isInPip) {
                        SyncedVideoClockEffect(
                            viewModel = viewModel,
                            state = state,
                            currentPositionProvider = currentPositionProvider,
                            isPlayingProvider = isPlayingProvider,
                            effectivePlaybackSpeed = effectivePlaybackSpeed,
                            isRemotePlaybackActive = isRemotePlaybackActive,
                        )
                    }

                    // Tap detector (single tap toggles overlay, double tap left/right seeks ±10s)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { showControls = !showControls },
                                    onDoubleTap = { offset ->
                                        val duration = latestAudioDurationMs
                                        val currentPos = latestCurrentPositionProvider()
                                        val nextPos = if (offset.x < size.width / 2f) {
                                            (currentPos - 10_000L).coerceAtLeast(0L)
                                        } else {
                                            val rawForward = currentPos + 10_000L
                                            if (duration > 0L) rawForward.coerceAtMost(duration) else rawForward
                                        }
                                        latestOnSeekTo(nextPos)
                                    },
                                )
                            }
                    )

                    AnimatedVisibility(
                        visible = showControls,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(12.dp),
                        ) {
                            // Top Bar: Quality, Choose Video, PiP, Fullscreen, Close
                            Row(
                                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    onClick = { showQualityDialog = true },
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

                                Spacer(Modifier.weight(1f))

                                IconButton(
                                    onClick = { viewModel.refreshCurrentVideoLink(currentPositionProvider()) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.video_refresh_link),
                                        tint = Color.White,
                                    )
                                }

                                Spacer(Modifier.width(4.dp))

                                IconButton(
                                    onClick = { viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = stringResource(R.string.video_choose_video),
                                        tint = Color.White,
                                    )
                                }

                                if (onEnterPip != null) {
                                    Spacer(Modifier.width(4.dp))
                                    IconButton(
                                        onClick = onEnterPip,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PictureInPictureAlt,
                                            contentDescription = stringResource(R.string.video_pip_cd),
                                            tint = Color.White,
                                        )
                                    }
                                }

                                Spacer(Modifier.width(4.dp))

                                IconButton(
                                    onClick = { viewModel.setFullscreen(true) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Fullscreen,
                                        contentDescription = stringResource(R.string.video_fullscreen_cd),
                                        tint = Color.White,
                                    )
                                }

                                Spacer(Modifier.width(4.dp))

                                IconButton(
                                    onClick = { viewModel.setVideoActive(false) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.video_close_cd),
                                        tint = Color.White,
                                    )
                                }
                            }

                            // Center Controls: Replay 10s, Forward 10s
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(32.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        val newPos = (currentPositionProvider() - 10_000L).coerceAtLeast(0L)
                                        onSeekTo(newPos)
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Replay10,
                                        contentDescription = stringResource(R.string.video_replay_10_cd),
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val rawForward = currentPositionProvider() + 10_000L
                                        val newPos = if (audioDurationMs > 0L) rawForward.coerceAtMost(audioDurationMs) else rawForward
                                        onSeekTo(newPos)
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Forward10,
                                        contentDescription = stringResource(R.string.video_forward_10_cd),
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }

                            if (onEnterPortraitBackground != null) {
                                Surface(
                                    onClick = onEnterPortraitBackground,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.22f),
                                    modifier = Modifier.align(Alignment.BottomEnd),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CropFree,
                                            contentDescription = stringResource(R.string.video_portrait_expand_cd),
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.video_portrait_expand),
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showQualityDialog) {
                        VideoQualityDialog(
                            bundle = state.bundle,
                            selectedHeight = state.selectedHeight,
                            onSelectQuality = { viewModel.selectQuality(it) },
                            onDismiss = { showQualityDialog = false },
                            autoSummaryLabel = viewModel.autoQualitySummaryLabel(),
                            durationMsFallback = audioDurationMs.takeIf { it > 0L },
                        )
                    }
                }
            }
        }
    }
}

internal fun computeVideoAspectRatio(
    player: androidx.media3.common.Player,
    stream: YouTubeVideoStream?,
): Float {
    val vs = player.videoSize
    if (vs.width > 0 && vs.height > 0) {
        val ratio = (vs.width.toFloat() * vs.pixelWidthHeightRatio) / vs.height.toFloat()
        if (ratio > 0f && ratio.isFinite()) return ratio
    }
    val w = stream?.width
    val h = stream?.height
    if (w != null && h != null && w > 0 && h > 0) {
        return w.toFloat() / h.toFloat()
    }
    return 16f / 9f
}

@Composable
internal fun VideoEndedRepeatPrompt(
    onRepeat: () -> Unit,
    onStop: () -> Unit,
    onChooseVideo: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    compactPill: Boolean = false,
) {
    if (compactPill) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.74f),
            modifier = modifier,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Video ended",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    onClick = onRepeat,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.22f),
                ) {
                    Text(
                        text = "Repeat",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Surface(
                    onClick = onStop,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "Stop",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (onChooseVideo != null) {
                    IconButton(
                        onClick = onChooseVideo,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Choose video",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(16.dp),
    ) {
        Text(
            text = "Video ended before song finished",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onRepeat,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.White.copy(alpha = 0.22f),
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Repeat")
            }
            FilledTonalButton(
                onClick = onStop,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                ),
            ) {
                Text("Stop")
            }
            if (onChooseVideo != null) {
                FilledTonalButton(
                    onClick = onChooseVideo,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Change")
                }
            }
        }
    }
}

@Composable
internal fun SyncedVideoStatusPrompt(
    message: String,
    onRetry: () -> Unit,
    onChooseVideo: () -> Unit,
    chooseVideoLabel: String,
    modifier: Modifier = Modifier,
    cooldownSeconds: Int = 0,
    onResetSession: (() -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(16.dp),
    ) {
        Text(
            text = if (cooldownSeconds > 0) "$message (retry in ${cooldownSeconds}s)" else message,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = onRetry,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.cloud_download_retry))
            }
            if (onResetSession != null) {
                FilledTonalButton(
                    onClick = onResetSession,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.22f),
                        contentColor = Color.White,
                    ),
                ) {
                    Text("Reset Session")
                }
            }
            FilledTonalButton(
                onClick = onChooseVideo,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(chooseVideoLabel)
            }
        }
    }
}
