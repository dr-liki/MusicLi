package com.drliki.MusicLi.presentation.components.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.lerp as lerpFloat
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.blur.ArtworkGaussianBlur
import com.drliki.MusicLi.presentation.components.blur.BlurredArtworkImage
import com.drliki.MusicLi.ui.theme.LocalPixelPlayerDarkTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import timber.log.Timber

private val AtmosphereEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

/**
 * 650ms dual-layer GPU Gaussian blur crossfade backdrop for the expanded player sheet.
 * Keeps the previous track's blurred artwork visible until the next artwork finishes decoding.
 */
@Composable
fun FullPlayerAtmosphereBackground(
    currentSong: Song?,
    albumColorScheme: ColorScheme,
    blurRadiusDp: Float = 28f,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = LocalPixelPlayerDarkTheme.current,
    expansionFractionProvider: (() -> Float)? = null,
    showTopVignette: Boolean = true,
) {
    val context = LocalContext.current.applicationContext
    val artwork = currentSong?.albumArtUriString?.takeIf(String::isNotBlank)
    val sigma = remember(blurRadiusDp) { (blurRadiusDp / 5.5f).coerceIn(2f, 9f) }
    var readyArtwork by remember { mutableStateOf(ArtworkGaussianBlur.cached(artwork, sigma)) }
    var displayedBlur by remember { mutableStateOf(readyArtwork) }
    var previousBlur by remember { mutableStateOf<ImageBitmap?>(null) }
    val crossfadeProgress = remember { Animatable(1f) }

    LaunchedEffect(context, artwork, sigma) {
        readyArtwork = if (artwork == null) {
            delay(180L)
            null
        } else {
            try {
                ArtworkGaussianBlur.load(context, artwork, sigma)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.w(error, "Unable to load player background artwork")
                null
            }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { readyArtwork }.collect { incoming ->
            if (incoming === displayedBlur) return@collect
            crossfadeProgress.snapTo(0f)
            previousBlur = displayedBlur
            displayedBlur = incoming
            crossfadeProgress.animateTo(1f, tween(durationMillis = 650, easing = AtmosphereEasing))
            previousBlur = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(albumColorScheme.primaryContainer),
    ) {
        val outgoing = previousBlur
        val incoming = displayedBlur
        val compositeGroup = outgoing != null && incoming != null &&
            remember(incoming) { incoming.asAndroidBitmap().hasAlpha() }
        val artworkOpacity = {
            val expansion = expansionFractionProvider?.invoke() ?: 1f
            if (isDarkTheme) lerpFloat(0.45f, 0.65f, expansion) else lerpFloat(0.18f, 0.45f, expansion)
        }
        val artworkLayer = if (compositeGroup) {
            Modifier.graphicsLayer { alpha = artworkOpacity() }
        } else {
            Modifier
        }
        Box(modifier = artworkLayer.fillMaxSize()) {
            if (outgoing != null) {
                BlurredArtworkImage(
                    image = outgoing,
                    modifier = Modifier.fillMaxSize(),
                    alphaProvider = {
                        val progress = crossfadeProgress.value
                        val opacity = artworkOpacity()
                        when {
                            compositeGroup -> 1f
                            incoming == null -> opacity * (1f - progress)
                            else -> opacity * (1f - progress) / (1f - opacity * progress)
                        }
                    },
                )
            }
            if (incoming != null) {
                BlurredArtworkImage(
                    image = incoming,
                    modifier = Modifier.fillMaxSize(),
                    alphaProvider = {
                        crossfadeProgress.value * if (compositeGroup) 1f else artworkOpacity()
                    },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val expansionFraction = expansionFractionProvider?.invoke() ?: 1f
                    val fullPlayerAlpha = ((expansionFraction - 0.20f) / 0.80f).coerceIn(0f, 1f)
                    val scrimAlpha = ((expansionFraction - 0.30f) / 0.70f).coerceIn(0f, 1f)
                    if (!isDarkTheme) {
                        if (fullPlayerAlpha > 0f) {
                            drawRect(color = albumColorScheme.primaryContainer.copy(alpha = 0.20f * fullPlayerAlpha))
                        }
                    } else {
                        if (fullPlayerAlpha > 0f) {
                            drawRect(color = Color(0xFF090D14).copy(alpha = 0.28f * fullPlayerAlpha))
                            if (showTopVignette) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.18f * fullPlayerAlpha),
                                        0.35f to Color.Transparent,
                                        1.0f to Color.Transparent,
                                    ),
                                )
                            }
                        }
                        if (scrimAlpha > 0f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.65f to Color.Transparent,
                                    0.82f to Color.Black.copy(alpha = 0.42f * scrimAlpha),
                                    0.92f to Color.Black.copy(alpha = 0.68f * scrimAlpha),
                                    1.0f to Color(0xFF090D13).copy(alpha = 0.82f * scrimAlpha),
                                ),
                            )
                        }
                    }
                },
        )
    }
}
