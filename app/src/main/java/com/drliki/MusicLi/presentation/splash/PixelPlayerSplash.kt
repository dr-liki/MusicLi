package com.drliki.MusicLi.presentation.splash

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.AppIconStyle
import com.drliki.MusicLi.ui.theme.LocalAppIconStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Size the system splash draws `windowSplashScreenAnimatedIcon` at when it has no icon
 * background (the 108dp adaptive canvas scaled to 288dp, masked to a 192dp circle).
 */
private val SystemSplashIconSize = 288.dp

private const val SystemSplashWaitTimeoutMs = 450L
private const val BeatDelayMs = 140L
private const val RevealDelayMs = 310L
private const val RevealDurationMs = 250

private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
private val VermilionAccent = Color(0xFFE54330)

/**
 * Icon-aware animated splash overlay (~560 ms total) that hands off cleanly from the OS splash:
 * - Editorial: smooth acoustic ripple ring + equalizer vermilion peak beat (no tilted dot or starbursts)
 * - Classic: mint harmonic bloom + clean M-note lift with 40% unbroken play-triangle behind it
 */
@Composable
fun PixelPlayerSplash(
    systemSplashGone: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    iconStyle: AppIconStyle = LocalAppIconStyle.current,
) {
    val activeStyle = remember { iconStyle }
    val isClassic = activeStyle == AppIconStyle.CLASSIC
    val glyph = rememberSplashGlyph(
        drawableRes = if (isClassic) R.drawable.splash_icon_classic else R.drawable.splash_icon
    )
    val scheme = MaterialTheme.colorScheme
    val startBackground = colorResource(
        if (isClassic) R.color.splash_background_classic else R.color.splash_background
    )
    val startGlyph = colorResource(
        if (isClassic) R.color.splash_glyph_classic else R.color.splash_glyph
    )
    val currentOnFinished by rememberUpdatedState(onFinished)

    val blend = remember { Animatable(0f) }
    val ripple = remember { Animatable(0f) }
    val noteBeat = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }

    val currentSystemSplashGone by rememberUpdatedState(systemSplashGone)
    LaunchedEffect(Unit) {
        withTimeoutOrNull(SystemSplashWaitTimeoutMs) {
            snapshotFlow { currentSystemSplashGone }.first { it }
        }
        coroutineScope {
            launch { blend.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
            launch { ripple.animateTo(1f, tween(420, easing = LinearOutSlowInEasing)) }
            launch {
                delay(BeatDelayMs)
                noteBeat.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
                noteBeat.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 460f))
            }
            delay(RevealDelayMs)
            reveal.animateTo(1f, tween(RevealDurationMs, easing = EmphasizedAccelerate))
        }
        currentOnFinished()
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        val t = blend.value
        val r = reveal.value
        val backgroundAlpha = (1f - r).coerceIn(0f, 1f)
        val background = lerp(startBackground, scheme.surface, t)
        val glyphColor = lerp(startGlyph, scheme.onPrimaryContainer, t)
        val emblemAlpha = (1f - r * 1.25f).coerceIn(0f, 1f)

        drawRect(background.copy(alpha = backgroundAlpha))
        if (emblemAlpha <= 0f) return@Canvas

        val unit = SystemSplashIconSize.toPx() / glyph.viewport
        val emblemDiameter = glyph.extent * unit

        val rippleProgress = ripple.value
        if (rippleProgress > 0f && rippleProgress < 1f) {
            val ringRadius = emblemDiameter * (0.58f + 0.88f * rippleProgress)
            val ringAlpha = (1f - rippleProgress) * 0.42f * emblemAlpha * t.coerceAtLeast(0.25f)
            val ringColor = if (isClassic) scheme.primary else scheme.onPrimaryContainer
            drawCircle(
                color = ringColor.copy(alpha = ringAlpha),
                radius = ringRadius,
                center = center,
                style = Stroke(width = (3.5f - 2f * rippleProgress).dp.toPx().coerceAtLeast(1f))
            )
        }

        val beat = noteBeat.value
        val emblemScale = 1f + 0.045f * beat + 0.14f * r
        val iconSize = glyph.viewport * unit
        val viewportCenter = Offset(glyph.viewport / 2f, glyph.viewport / 2f)

        withTransform({
            translate(center.x - iconSize / 2f, center.y - iconSize / 2f)
            scale(unit, unit, pivot = Offset.Zero)
            scale(emblemScale, emblemScale, pivot = viewportCenter)
        }) {
            val bodyAlpha = (if (isClassic) 0.40f else 1.0f) * emblemAlpha
            drawPath(glyph.body, glyphColor.copy(alpha = glyphColor.alpha * bodyAlpha))

            if (isClassic) {
                val noteTint = lerp(glyphColor, scheme.primary, beat * 0.55f)
                    .copy(alpha = emblemAlpha)
                withTransform({
                    translate(0f, -glyph.noteLift * 0.65f * beat)
                    scale(1f + 0.08f * beat, 1f + 0.08f * beat, pivot = glyph.notePivot)
                }) {
                    drawPath(glyph.note, noteTint)
                }
            } else if (beat > 0f) {
                val dotAlpha = (beat * 1.4f).coerceIn(0f, 1f) * emblemAlpha
                val dotColor = VermilionAccent.copy(alpha = dotAlpha)
                withTransform({
                    translate(0f, -glyph.noteLift * beat)
                    scale(1f + 0.20f * beat, 1f + 0.20f * beat, pivot = glyph.notePivot)
                }) {
                    drawPath(glyph.note, dotColor)
                }
            }
        }
    }
}

private class SplashGlyph(
    val body: Path,
    val note: Path,
    val notePivot: Offset,
    val noteLift: Float,
    val viewport: Float,
    val extent: Float,
)

@Composable
private fun rememberSplashGlyph(@DrawableRes drawableRes: Int): SplashGlyph {
    val vector = ImageVector.vectorResource(drawableRes)
    return remember(vector) {
        val paths = mutableListOf<android.graphics.Path>()
        collectPaths(vector.root, android.graphics.Matrix(), paths)
        val body = paths.first()
        val note = paths.last()

        val bodyBounds = android.graphics.RectF().also { body.computeBounds(it, true) }
        val noteBounds = android.graphics.RectF().also { note.computeBounds(it, true) }
        val all = android.graphics.RectF(bodyBounds).apply { union(noteBounds) }
        SplashGlyph(
            body = body.asComposePath(),
            note = note.asComposePath(),
            notePivot = Offset(noteBounds.centerX(), noteBounds.centerY()),
            noteLift = noteBounds.height() * 0.14f,
            viewport = vector.viewportWidth,
            extent = maxOf(all.width(), all.height())
        )
    }
}

private fun collectPaths(
    group: VectorGroup,
    parent: android.graphics.Matrix,
    out: MutableList<android.graphics.Path>,
) {
    val matrix = android.graphics.Matrix().apply {
        setTranslate(-group.pivotX, -group.pivotY)
        postScale(group.scaleX, group.scaleY)
        postRotate(group.rotation)
        postTranslate(group.translationX + group.pivotX, group.translationY + group.pivotY)
        postConcat(parent)
    }
    for (node in group) {
        when (node) {
            is VectorGroup -> collectPaths(node, matrix, out)
            is VectorPath -> {
                val composePath = node.pathData.toPath().apply {
                    fillType = node.pathFillType
                }
                out += composePath.asAndroidPath().apply {
                    fillType = if (node.pathFillType == androidx.compose.ui.graphics.PathFillType.EvenOdd) {
                        android.graphics.Path.FillType.EVEN_ODD
                    } else {
                        android.graphics.Path.FillType.WINDING
                    }
                    transform(matrix)
                }
            }
        }
    }
}
