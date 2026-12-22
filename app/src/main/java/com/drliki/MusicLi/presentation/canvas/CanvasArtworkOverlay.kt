package com.drliki.MusicLi.presentation.canvas

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.os.PowerManager
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.drliki.MusicLi.data.canvas.CANVAS_UA
import com.drliki.MusicLi.data.canvas.CanvasArtwork
import com.drliki.MusicLi.data.canvas.CanvasCache
import timber.log.Timber

private const val FADE_IN_DURATION_MS = 320

/**
 * Plays a muted, seamlessly looping Apple Music Motion HLS clip (`.m3u8`) over static album art
 * using the shared 150 MB [CanvasCache].
 *
 * Adapted from `Clash-Projects/LastWave-native` (`GPL-3.0`).
 */
@OptIn(UnstableApi::class)
@Composable
fun CanvasArtworkOverlay(
    canvas: CanvasArtwork,
    isPlaying: Boolean,
    preferTall: Boolean,
    modifier: Modifier = Modifier,
    onRenderingChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    val streamUrl = remember(canvas, preferTall) { canvas.urlForLayout(preferTall) }
    var isFirstFrameRendered by remember(streamUrl) { mutableStateOf(false) }
    var hasError by remember(streamUrl) { mutableStateOf(false) }
    var videoAspect by remember(streamUrl) { mutableFloatStateOf(if (preferTall) 9f / 16f else 1f) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val loadControl = remember {
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_000, 8_000, 1_000, 2_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    val player = remember(streamUrl) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(CANVAS_UA)
            .setAllowCrossProtocolRedirects(true)
        val cachedFactory = CanvasCache.dataSourceFactory(
            context = context,
            upstream = DefaultDataSource.Factory(context, httpFactory),
        )
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cachedFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(streamUrl)
                    .apply {
                        if (streamUrl.contains(".m3u8", ignoreCase = true)) {
                            setMimeType(MimeTypes.APPLICATION_M3U8)
                        }
                    }
                    .build()
                setMediaItem(mediaItem)
                prepare()
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
                hasError = false
                onRenderingChanged(true)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height
                    if (ratio.isFinite() && ratio > 0f) {
                        videoAspect = ratio
                        textureViewRef?.let { applyCenterCropMatrix(it, ratio) }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Timber.d(error, "Canvas artwork playback error for %s", streamUrl)
                hasError = true
                isFirstFrameRendered = false
                onRenderingChanged(false)
            }
        }
        player.addListener(listener)
        onDispose {
            onRenderingChanged(false)
            player.removeListener(listener)
            player.clearVideoTextureView(textureViewRef)
            player.release()
        }
    }

    LaunchedEffect(player, isPlaying, hasError) {
        val powerSave = powerManager?.isPowerSaveMode == true
        player.playWhenReady = isPlaying && !hasError && !powerSave
    }

    val targetAlpha = if (isFirstFrameRendered && !hasError) 1f else 0f
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = FADE_IN_DURATION_MS),
        label = "canvas_artwork_alpha",
    )

    if (!hasError) {
        AndroidView(
            modifier = modifier
                .clipToBounds()
                .graphicsLayer { this.alpha = alpha },
            factory = { ctx ->
                val container = FrameLayout(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
                val textureView = TextureView(ctx).apply {
                    isOpaque = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                        applyCenterCropMatrix(view as TextureView, videoAspect)
                    }
                }
                container.addView(textureView)
                textureViewRef = textureView
                player.setVideoTextureView(textureView)
                container
            },
            update = {
                textureViewRef?.let { view ->
                    applyCenterCropMatrix(view, videoAspect)
                }
            },
        )
    }
}

private fun applyCenterCropMatrix(view: TextureView, videoAspect: Float) {
    val viewW = view.width.toFloat()
    val viewH = view.height.toFloat()
    if (viewW <= 0f || viewH <= 0f || videoAspect <= 0f || !videoAspect.isFinite()) return

    val viewAspect = viewW / viewH
    val scaleX: Float
    val scaleY: Float
    if (videoAspect > viewAspect) {
        scaleX = videoAspect / viewAspect
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewAspect / videoAspect
    }
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    view.setTransform(matrix)
}
