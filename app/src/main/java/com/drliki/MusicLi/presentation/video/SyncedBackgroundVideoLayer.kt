package com.drliki.MusicLi.presentation.video

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.drliki.MusicLi.presentation.components.SmartImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.drliki.MusicLi.presentation.pip.LocalIsInPictureInPictureMode
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Fraction of the video height occupied by baked top/bottom cinema black bars (per side).
 * Returns `0f` when no symmetric bars exist or the frame is too dark to distinguish bars.
 */
internal fun letterboxBarFraction(pixels: IntArray, width: Int, height: Int): Float {
    if (width <= 0 || height < 8 || pixels.size < width * height) return 0f
    fun rowIsBlack(y: Int): Boolean {
        var sum = 0
        for (x in 0 until width) {
            val c = pixels[y * width + x]
            val luma = (((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10
            if (luma > 40) return false
            sum += luma
        }
        return sum / width <= 16
    }

    var top = 0
    while (top < height / 2 && rowIsBlack(top)) top++
    var bottom = 0
    while (bottom < height / 2 && rowIsBlack(height - 1 - bottom)) bottom++
    if (top >= height / 2 || bottom >= height / 2) return 0f

    val bar = minOf(top, bottom).toFloat() / height
    return if (bar < 0.03f) 0f else bar.coerceAtMost(0.25f)
}

private val letterboxBarCache = java.util.concurrent.ConcurrentHashMap<String, Float>()
private const val LETTERBOX_CACHE_MAX_SIZE = 128

internal fun isFrameMostlyBlack(pixels: IntArray, width: Int, height: Int): Boolean {
    if (width <= 0 || height <= 0 || pixels.size < width * height) return true
    var brightPixels = 0
    val sampleStep = maxOf(1, (width * height) / 400)
    var sampled = 0
    var i = 0
    while (i < width * height) {
        val c = pixels[i]
        val luma = (((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10
        if (luma > 28) brightPixels++
        sampled++
        i += sampleStep
    }
    return sampled == 0 || brightPixels * 20 < sampled
}

@Composable
internal fun rememberLetterboxBar(textureView: TextureView?, key: Any?): Float {
    val cacheKey = key as? String
    val cachedBar = remember(cacheKey) { cacheKey?.let(letterboxBarCache::get) }
    var bar by remember(key) { mutableFloatStateOf(cachedBar ?: 0f) }
    LaunchedEffect(textureView, key) {
        val tv = textureView ?: return@LaunchedEffect
        var seen = Float.MAX_VALUE
        var hasValidSample = false
        for (waitMs in listOf(180L, 450L, 1_100L, 2_400L)) {
            delay(waitMs)
            if (!tv.isAvailable) continue
            val bmp = runCatching { tv.getBitmap(32, 90) }.getOrNull() ?: continue
            val sample: Float? = try {
                val px = IntArray(bmp.width * bmp.height)
                bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                if (isFrameMostlyBlack(px, bmp.width, bmp.height)) {
                    null
                } else {
                    letterboxBarFraction(px, bmp.width, bmp.height)
                }
            } finally {
                bmp.recycle()
            }
            if (sample == null) continue
            seen = minOf(seen, sample)
            hasValidSample = true
            bar = seen
            if (cacheKey != null) {
                if (letterboxBarCache.size >= LETTERBOX_CACHE_MAX_SIZE) {
                    letterboxBarCache.clear()
                }
                letterboxBarCache[cacheKey] = seen
            }
            // If the first valid bright frame has no bars, keep checking briefly only once or twice.
            if (hasValidSample && seen == 0f && waitMs >= 1_100L) break
        }
    }
    return animateFloatAsState(
        targetValue = bar,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "letterboxBar",
    ).value
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun buildProgressiveBottomVideoBlur(
    radiusPx: Float,
    top: Float,
    bottom: Float,
    feather: Float
): RenderEffect {
    val span = (bottom - top).coerceAtLeast(1f)
    val edge = (feather / span).coerceIn(0.01f, 0.49f)
    val mask = LinearGradient(
        0f,
        top,
        0f,
        bottom,
        intArrayOf(0, android.graphics.Color.BLACK, android.graphics.Color.BLACK, 0),
        floatArrayOf(0f, edge, 1f - edge, 1f),
        Shader.TileMode.CLAMP
    )
    val bandEffect = AndroidRenderEffect.createShaderEffect(mask)
    val blurEffect = AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
    val maskedBlur = AndroidRenderEffect.createBlendModeEffect(blurEffect, bandEffect, BlendMode.DST_IN)
    val sharp = AndroidRenderEffect.createOffsetEffect(0f, 0f)
    return AndroidRenderEffect.createBlendModeEffect(sharp, maskedBlur, BlendMode.SRC_OVER)
        .asComposeRenderEffect()
}

@Composable
internal fun SyncedVideoClockEffect(
    viewModel: SyncedVideoViewModel,
    state: SyncedVideoUiState.Ready,
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    effectivePlaybackSpeed: Float,
    isRemotePlaybackActive: Boolean
) {
    val latestSpeed by rememberUpdatedState(effectivePlaybackSpeed.coerceIn(0.25f, 3.0f))
    val latestIsRemote by rememberUpdatedState(isRemotePlaybackActive)
    val latestPositionProvider by rememberUpdatedState(currentPositionProvider)
    val latestIsPlayingProvider by rememberUpdatedState(isPlayingProvider)
    var lastSeekTimeMs by remember { mutableLongStateOf(0L) }
    var lastParamUpdateMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.bundle.videoId) {
        val player = viewModel.player
        var anchorAudioMs = latestPositionProvider()
        var anchorElapsedMs = SystemClock.elapsedRealtime()
        var lastRawAudioMs = anchorAudioMs

        while (isActive) {
            val currentReady = viewModel.uiState.value as? SyncedVideoUiState.Ready
            val introOffset = state.bundle.introOffsetMs + state.bundle.manualOffsetMs
            val rawAudioMs = latestPositionProvider()
            val now = SystemClock.elapsedRealtime()
            val isPlaying = latestIsPlayingProvider()
            val speed = latestSpeed
            viewModel.updateBasePlaybackSpeed(speed)

            if (rawAudioMs != lastRawAudioMs ||
                !isPlaying ||
                abs((anchorAudioMs + ((now - anchorElapsedMs) * speed).toLong()) - rawAudioMs) > 350L
            ) {
                anchorAudioMs = rawAudioMs
                anchorElapsedMs = now
                lastRawAudioMs = rawAudioMs
            }

            val interpolatedAudioMs = if (isPlaying) {
                anchorAudioMs + ((now - anchorElapsedMs) * speed).toLong()
            } else {
                rawAudioMs
            }

            val mappedAudioMs = applyMidVideoOfftopicSkips(
                positionMs = (interpolatedAudioMs + introOffset).coerceAtLeast(0L),
                skips = state.bundle.midVideoSkipSegments,
            )
            val targetVideoPos = mappedAudioMs.coerceAtLeast(0L)
            viewModel.updateSabrPlayhead(targetVideoPos)
            val videoDurationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                ?: state.activeStream.durationMs
                ?: 0L

            if (currentReady?.isStreamEnded == true) {
                if (videoDurationMs > 0L && targetVideoPos < videoDurationMs - 1_500L && isPlaying) {
                    viewModel.resumeFromBackwardSeek(targetVideoPos)
                }
                delay(50)
                continue
            }

            if (viewModel.isFreeRunAfterEnd) {
                if (videoDurationMs > 0L && targetVideoPos < videoDurationMs - 1_500L) {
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

            if (isPlaying) {
                if (!player.playWhenReady) {
                    player.play()
                }
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
            } else {
                if (player.playWhenReady) {
                    player.pause()
                }
            }

            val isBuffering = player.playbackState == Player.STATE_BUFFERING
            val hardSeekThresholdMs = if (latestIsRemote) 2_200L else 1_400L
            val seekCooldownMs = if (latestIsRemote) 3_500L else 2_500L
            if (!isBuffering && absDrift > hardSeekThresholdMs && now - lastSeekTimeMs > seekCooldownMs) {
                lastSeekTimeMs = now
                lastParamUpdateMs = now
                player.seekTo(targetVideoPos)
                if (abs(player.playbackParameters.speed - speed) > 0.01f) {
                    player.playbackParameters = PlaybackParameters(speed)
                }
            } else if (!isBuffering && absDrift <= hardSeekThresholdMs) {
                // Wide 180 ms zero-churn deadband prevents hardware MediaCodec operating-rate
                // reconfiguration stutter on minor clock jitter.
                val targetMultiplier = when {
                    driftMs > 450L -> 0.88f
                    driftMs < -450L -> 1.14f
                    driftMs > 180L -> 0.94f
                    driftMs < -180L -> 1.06f
                    else -> 1.0f
                }
                val tunedSpeed = (speed * targetMultiplier).coerceIn(0.25f, 3.0f)
                val delta = abs(player.playbackParameters.speed - tunedSpeed)
                val returningToBase = targetMultiplier == 1.0f && delta > 0.01f
                if ((returningToBase || (delta > 0.025f && now - lastParamUpdateMs >= 250L))) {
                    lastParamUpdateMs = now
                    player.playbackParameters = PlaybackParameters(tunedSpeed)
                }
            }
            delay(50)
        }
    }
}

@Composable
fun FullBleedExpressiveArtworkBackdrop(
    artworkUri: String?,
    modifier: Modifier = Modifier,
    letterboxVideoId: String? = null,
) {
    val cachedCropBar = remember(letterboxVideoId) {
        letterboxVideoId?.let { letterboxBarCache[it] } ?: 0f
    }
    val cropScale = if (cachedCropBar > 0.03f) {
        1.06f / (1f - 2f * cachedCropBar).coerceAtLeast(0.5f)
    } else {
        1.06f
    }
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (!artworkUri.isNullOrBlank()) {
            SmartImage(
                model = artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Subtle zoomed-in full-bleed framing (plus cached 9:16 letterbox trim, B3).
                        scaleX = cropScale
                        scaleY = cropScale
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            renderEffect = buildProgressiveBottomVideoBlur(
                                radiusPx = 28.dp.toPx(),
                                top = size.height * 0.48f,
                                bottom = size.height * 1.5f,
                                feather = size.height * 0.20f,
                            )
                        }
                    },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.34f),
                        0.30f to Color.Transparent,
                        0.50f to Color.Black.copy(alpha = 0.16f),
                        0.68f to Color.Black.copy(alpha = 0.56f),
                        0.84f to Color.Black.copy(alpha = 0.78f),
                        1.00f to Color.Black.copy(alpha = 0.90f),
                    )
                )
        )
    }
}

@Composable
fun SyncedBackgroundVideoLayer(
    viewModel: SyncedVideoViewModel,
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    effectivePlaybackSpeed: Float,
    isRemotePlaybackActive: Boolean,
    modifier: Modifier = Modifier,
    fallbackArtworkUri: String? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    val isInPip = LocalIsInPictureInPictureMode.current
    val readyState = uiState as? SyncedVideoUiState.Ready
    val videoAspectRatio by viewModel.videoAspectRatio.collectAsStateWithLifecycle()

    if (readyState == null || isFullscreen || isInPip) {
        val currentVideoId = (uiState as? SyncedVideoUiState.Ready)?.bundle?.videoId
        if (!fallbackArtworkUri.isNullOrBlank()) {
            FullBleedExpressiveArtworkBackdrop(
                artworkUri = fallbackArtworkUri,
                modifier = modifier,
                letterboxVideoId = currentVideoId,
            )
        } else {
            Box(modifier = modifier.fillMaxSize().background(Color.Black))
        }
        return
    }

    SyncedVideoClockEffect(
        viewModel = viewModel,
        state = readyState,
        currentPositionProvider = currentPositionProvider,
        isPlayingProvider = isPlayingProvider,
        effectivePlaybackSpeed = effectivePlaybackSpeed,
        isRemotePlaybackActive = isRemotePlaybackActive
    )

    val player = viewModel.player
    var fullBleedTexture by remember { mutableStateOf<TextureView?>(null) }
    val letterboxBar = rememberLetterboxBar(fullBleedTexture, readyState.bundle.videoId)
    val safeAspect = videoAspectRatio.coerceIn(0.4f, 3.0f)

    DisposableEffect(player) {
        onDispose {
            fullBleedTexture?.let { tv ->
                player.clearVideoTextureView(tv)
            }
            fullBleedTexture = null
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        renderEffect = buildProgressiveBottomVideoBlur(
                            radiusPx = 28.dp.toPx(),
                            top = size.height * 0.48f,
                            bottom = size.height * 1.5f,
                            feather = size.height * 0.20f
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val contentAspect = safeAspect / (1f - 2f * letterboxBar).coerceAtLeast(0.4f)
            val cropWidth = maxOf(maxWidth, maxHeight * contentAspect)
            val cropHeight = cropWidth / safeAspect
            AndroidView(
                modifier = Modifier.requiredSize(cropWidth, cropHeight),
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        fullBleedTexture = tv
                        player.setVideoTextureView(tv)
                    }
                },
                update = { tv ->
                    fullBleedTexture = tv
                    player.setVideoTextureView(tv)
                }
            )
        }

        // Vertical contrast scrim: keeps TopAppBar and lower Mini Lyrics / Controls legible
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.34f),
                        0.30f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.62f to Color.Black.copy(alpha = 0.42f),
                        0.80f to Color.Black.copy(alpha = 0.72f),
                        1.00f to Color.Black.copy(alpha = 0.92f)
                    )
                )
        )

        // Compact floating pill above Mini Lyrics / controls in 9:16 mode (Q8-A).
        if (readyState.isStreamEnded && !readyState.isEndedPromptDismissed) {
            VideoEndedRepeatPrompt(
                onRepeat = { viewModel.restartEndedStream(currentPositionProvider()) },
                onStop = { viewModel.dismissEndedPrompt() },
                compactPill = true,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 320.dp, start = 16.dp, end = 16.dp),
            )
        }
    }
}

/**
 * Shifts the video timeline forward across mid-video SponsorBlock `music_offtopic` segments so
 * spoken skits inside a music video are skipped visually while the song audio plays uninterrupted.
 */
internal fun applyMidVideoOfftopicSkips(
    positionMs: Long,
    skips: List<Pair<Long, Long>>,
): Long {
    if (skips.isEmpty()) return positionMs
    var offset = 0L
    for ((startMs, endMs) in skips.sortedBy { it.first }) {
        if (endMs <= startMs) continue
        if (positionMs + offset >= startMs) {
            offset += (endMs - startMs)
        } else {
            break
        }
    }
    return positionMs + offset
}
