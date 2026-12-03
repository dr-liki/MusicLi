package com.drliki.MusicLi.presentation.video

import android.os.SystemClock
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackParameters
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.video.YouTubeVideoStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs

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
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    var showControls by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastSeekTimeMs by remember { mutableLongStateOf(0L) }

    val readyState = uiState as? SyncedVideoUiState.Ready
    var videoAspectRatio by remember(readyState?.bundle?.videoId, readyState?.activeStream?.itag) {
        mutableFloatStateOf(
            if (readyState != null) computeVideoAspectRatio(viewModel.player, readyState.activeStream) else 16f / 9f
        )
    }

    DisposableEffect(viewModel.player, readyState?.bundle?.videoId, readyState?.activeStream?.itag) {
        if (readyState != null) {
            videoAspectRatio = computeVideoAspectRatio(viewModel.player, readyState.activeStream)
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
        viewModel.player.addListener(listener)
        onDispose {
            viewModel.player.removeListener(listener)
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

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(containerAspectRatio)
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
                        text = "Loading official video…",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                    )
                }
            }
            is SyncedVideoUiState.Error -> {
                SyncedVideoStatusPrompt(
                    message = state.message,
                    onRetry = {
                        viewModel.loadVideo(
                            trackTitle,
                            trackArtist,
                            genre,
                            audioDurationMs,
                            initialPositionMs = currentPositionProvider(),
                        )
                    },
                    onChooseVideo = {
                        viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs)
                    },
                    chooseVideoLabel = "Choose Video",
                )
            }
            is SyncedVideoUiState.Ready -> {
                val player = viewModel.player

                // High-frame-rate TextureView fitted directly to container aspect ratio (zero black bars)
                if (!isFullscreen) {
                    val inlineTextureView = remember { mutableStateOf<TextureView?>(null) }
                    AndroidView(
                        factory = { ctx ->
                            TextureView(ctx).also { tv ->
                                inlineTextureView.value = tv
                                player.setVideoTextureView(tv)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    DisposableEffect(Unit) {
                        onDispose {
                            inlineTextureView.value?.let { tv ->
                                player.clearVideoTextureView(tv)
                            }
                            inlineTextureView.value = null
                        }
                    }
                }

                if (state.isStreamEnded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.78f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        SyncedVideoStatusPrompt(
                            message = VIDEO_STREAM_ENDED_MESSAGE,
                            onRetry = { viewModel.restartEndedStream(currentPositionProvider()) },
                            onChooseVideo = { viewModel.openVideoPicker(trackTitle, trackArtist, genre, audioDurationMs) },
                            chooseVideoLabel = "Choose Video",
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

                // Phase-Locked Loop (PLL) Drift Correction Loop (50ms tick)
                LaunchedEffect(state.bundle.videoId) {
                    while (isActive) {
                        val currentReady = viewModel.uiState.value as? SyncedVideoUiState.Ready
                        val introOffset = state.bundle.introOffsetMs
                        val audioPositionMs = currentPositionProvider()
                        val isPlaying = isPlayingProvider()
                        val targetVideoPos = (audioPositionMs + introOffset).coerceAtLeast(0L)
                        val videoDurationMs = player.duration.takeIf { it > 0L && it != androidx.media3.common.C.TIME_UNSET }
                            ?: state.activeStream.durationMs
                            ?: 0L

                        if (currentReady?.isStreamEnded == true) {
                            if (videoDurationMs > 0L && targetVideoPos < videoDurationMs - 1500L && isPlaying) {
                                viewModel.resumeFromBackwardSeek(targetVideoPos)
                            }
                            delay(50)
                            continue
                        }

                        if (viewModel.isFreeRunAfterEnd) {
                            if (videoDurationMs > 0L && targetVideoPos < videoDurationMs - 1500L) {
                                viewModel.clearFreeRunAfterEnd()
                            } else {
                                if (isPlaying && !player.playWhenReady) {
                                    player.play()
                                } else if (!isPlaying && player.playWhenReady) {
                                    player.pause()
                                }
                                delay(50)
                                continue
                            }
                        }

                        val currentVideoPos = player.currentPosition
                        val driftMs = currentVideoPos - targetVideoPos
                        val absDrift = abs(driftMs)
                        val now = SystemClock.elapsedRealtime()

                        if (isPlaying) {
                            if (!player.playWhenReady) {
                                player.play()
                            }
                            if (player.playbackState == androidx.media3.common.Player.STATE_IDLE) {
                                player.prepare()
                            }
                        } else {
                            if (player.playWhenReady) {
                                player.pause()
                            }
                        }

                        val isBuffering = player.playbackState == androidx.media3.common.Player.STATE_BUFFERING
                        if (!isBuffering && absDrift > 600L && now - lastSeekTimeMs > 1000L) {
                            // Hard drift: seek directly to target position
                            lastSeekTimeMs = now
                            player.seekTo(targetVideoPos)
                            player.playbackParameters = PlaybackParameters(1.0f)
                        } else if (!isBuffering && absDrift <= 600L) {
                            when {
                                driftMs > 200L -> player.playbackParameters = PlaybackParameters(0.85f)
                                driftMs < -200L -> player.playbackParameters = PlaybackParameters(1.15f)
                                driftMs > 60L -> player.playbackParameters = PlaybackParameters(0.95f)
                                driftMs < -60L -> player.playbackParameters = PlaybackParameters(1.05f)
                                else -> {
                                    if (player.playbackParameters.speed != 1.0f) {
                                        player.playbackParameters = PlaybackParameters(1.0f)
                                    }
                                }
                            }
                        }
                        delay(50)
                    }
                }

                // Tap detector and control overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                        ) {
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastTapTimeMs < 300L) {
                                // Double tap handled
                            } else {
                                showControls = !showControls
                            }
                            lastTapTimeMs = now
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
                        // Top Bar: Quality, Choose Video, Fullscreen, Close
                        Row(
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Quality Badge Pill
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

                            // "Refresh Link" Button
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

                            // "Choose Video" Candidate Picker Icon Button (Option 3)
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

                            Spacer(Modifier.width(4.dp))

                            // Fullscreen Expand Button
                            IconButton(
                                onClick = { viewModel.setFullscreen(true) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White,
                                )
                            }

                            Spacer(Modifier.width(4.dp))

                            // Close Video Button (Returns to Album Cover)
                            IconButton(
                                onClick = { viewModel.setVideoActive(false) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close Video",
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
                                    contentDescription = "Replay 10s",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    val newPos = (currentPositionProvider() + 10_000L).coerceAtMost(audioDurationMs)
                                    onSeekTo(newPos)
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Forward10,
                                    contentDescription = "Forward 10s",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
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
                    )
                }
            }
        }
    }

    // Video Candidate Picker Dialog (Option 3) - only render here when not fullscreen
    // (SyncedVideoDialog hosts its own picker dialog when fullscreen is active).
    if (!isFullscreen) {
        VideoCandidatePickerDialog(
            viewModel = viewModel,
            trackTitle = trackTitle,
            trackArtist = trackArtist,
            audioDurationMs = audioDurationMs,
        )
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
internal fun SyncedVideoStatusPrompt(
    message: String,
    onRetry: () -> Unit,
    onChooseVideo: () -> Unit,
    chooseVideoLabel: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(16.dp),
    ) {
        Text(
            text = message,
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
