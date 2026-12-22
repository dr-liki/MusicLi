package com.drliki.MusicLi.presentation.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Offline animated fluid backdrop sampled from the active song's static album artwork.
 * Uses an AGSL [RuntimeShader] swirl on Android 13+ (`API 33+`) and layered blurred Canvas blobs
 * on Android 11–12 (`API 30–32`).
 *
 * Adapted from `Clash-Projects/LastWave-native` (`GPL-3.0`).
 */
@Composable
fun FluidArtworkBackground(
    artworkUri: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    fallbackColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
) {
    val context = LocalContext.current
    val powerManager = remember(context) {
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }
    var sampledBitmap by remember(artworkUri) { mutableStateOf<Bitmap?>(null) }
    var timeSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(artworkUri) {
        sampledBitmap = if (artworkUri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                loadSmallArtworkBitmap(context, artworkUri)
            }
        }
    }

    LaunchedEffect(isPlaying, sampledBitmap) {
        val powerSave = powerManager?.isPowerSaveMode == true
        if (!isPlaying || sampledBitmap == null || powerSave) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val deltaSec = ((frameNanos - lastFrameNanos) / 1_000_000_000.0).toFloat()
                        .coerceIn(0f, 0.05f)
                    timeSeconds += deltaSec * 0.45f
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(fallbackColor),
    ) {
        val bitmap = sampledBitmap
        if (bitmap != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                FluidShaderLayerApi33(
                    bitmap = bitmap,
                    time = timeSeconds,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                FluidCanvasLayerLegacy(
                    bitmap = bitmap,
                    time = timeSeconds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Soft vertical contrast scrim so player text & icons remain crisp on bright covers.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to fallbackColor.copy(alpha = 0.25f),
                        0.5f to fallbackColor.copy(alpha = 0.45f),
                        1f to fallbackColor.copy(alpha = 0.72f),
                    )
                )
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun FluidShaderLayerApi33(
    bitmap: Bitmap,
    time: Float,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(FLUID_AGSL_SHADER) }
    val bitmapShader = remember(bitmap) {
        BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val blurEffect = remember {
        RenderEffect.createBlurEffect(88f, 88f, Shader.TileMode.MIRROR).asComposeRenderEffect()
    }

    Canvas(
        modifier = modifier
            .alpha(0.9f)
            .graphicsLayer { renderEffect = blurEffect }
    ) {
        shader.setFloatUniform("iResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("iTime", time)
        shader.setInputShader("iImage", bitmapShader)
        paint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
    }
}

@Composable
private fun FluidCanvasLayerLegacy(
    bitmap: Bitmap,
    time: Float,
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val blurEffect = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RenderEffect.createBlurEffect(70f, 70f, Shader.TileMode.MIRROR).asComposeRenderEffect()
        } else {
            null
        }
    }
    Canvas(
        modifier = modifier
            .alpha(0.75f)
            .graphicsLayer { if (blurEffect != null) renderEffect = blurEffect }
    ) {
        val w = size.width
        val h = size.height
        val angle1 = (time * 18f) % 360f
        val angle2 = (-time * 13f) % 360f
        val driftX = (sin(time.toDouble()) * w * 0.08).toFloat()
        val driftY = (cos(time.toDouble() * 0.8) * h * 0.06).toFloat()

        rotate(degrees = angle1, pivot = Offset(w * 0.4f + driftX, h * 0.35f + driftY)) {
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset((-w * 0.25f).roundToInt(), (-h * 0.15f).roundToInt()),
                dstSize = IntSize((w * 1.5f).roundToInt(), (h * 1.3f).roundToInt()),
                alpha = 0.72f,
            )
        }
        rotate(degrees = angle2, pivot = Offset(w * 0.65f - driftX, h * 0.7f - driftY)) {
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset((-w * 0.2f).roundToInt(), (-h * 0.1f).roundToInt()),
                dstSize = IntSize((w * 1.4f).roundToInt(), (h * 1.25f).roundToInt()),
                alpha = 0.52f,
            )
        }
    }
}

private suspend fun loadSmallArtworkBitmap(context: Context, uri: String): Bitmap? = runCatching {
    val request = ImageRequest.Builder(context)
        .data(uri)
        .size(Size(96, 96))
        .allowHardware(false)
        .build()
    val result = ImageLoader(context).execute(request)
    if (result is SuccessResult) {
        (result.drawable as? BitmapDrawable)?.bitmap
    } else {
        null
    }
}.getOrNull()

private const val FLUID_AGSL_SHADER = """
    uniform shader iImage;
    uniform float2 iResolution;
    uniform float iTime;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(iResolution, float2(1.0));
        float2 center = float2(0.5, 0.5);
        float2 p = uv - center;
        float angle = iTime * 0.35 + 0.65 * sin(iTime * 0.4 + p.y * 3.14159);
        float s = sin(angle);
        float c = cos(angle);
        float2 rotated = float2(p.x * c - p.y * s, p.x * s + p.y * c);
        float2 swirl = rotated + float2(
            0.09 * sin(uv.y * 4.2 + iTime * 0.7),
            0.09 * cos(uv.x * 3.8 - iTime * 0.6)
        );
        float2 sampleUv = clamp((swirl * 0.85 + center) * iResolution, float2(0.0), iResolution);
        half4 col1 = iImage.eval(sampleUv);

        float2 shiftUv = clamp(
            ((float2(-rotated.y, rotated.x) * 0.75 + center) + float2(0.06 * cos(iTime), 0.06 * sin(iTime))) * iResolution,
            float2(0.0),
            iResolution
        );
        half4 col2 = iImage.eval(shiftUv);
        half4 mixed = mix(col1, col2, 0.42);
        return half4(mixed.rgb * 0.92, 1.0);
    }
"""
