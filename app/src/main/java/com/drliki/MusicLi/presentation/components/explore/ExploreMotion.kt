package com.drliki.MusicLi.presentation.components.explore

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

@Stable
class ScrollStretch {
    var velocity by mutableFloatStateOf(0f)
    var scaleX by mutableFloatStateOf(1f)
    var scaleY by mutableFloatStateOf(1f)
}

@Composable
fun rememberScrollStretch(
    listState: LazyListState,
    maxStretch: Float = 0.012f,
): ScrollStretch {
    val state = remember { ScrollStretch() }

    LaunchedEffect(listState, maxStretch) {
        var lastPos = Long.MIN_VALUE
        var lastNanos = 0L
        var smoothed = 0f

        snapshotFlow {
            listState.firstVisibleItemIndex.toLong() * 1_000_000L +
                listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { pos ->
                val nanos = System.nanoTime()
                if (lastPos != Long.MIN_VALUE && nanos > lastNanos) {
                    val dtMs = ((nanos - lastNanos) / 1_000_000f).coerceAtLeast(1f)
                    val pxPerMs = (pos - lastPos).toFloat() / dtMs
                    val target = (pxPerMs / 3f).coerceIn(-1f, 1f)
                    smoothed = smoothed * 0.55f + target * 0.45f
                }
                lastPos = pos
                lastNanos = nanos

                val magnitude = abs(smoothed)
                state.velocity = smoothed
                state.scaleY = 1f + magnitude * maxStretch
                state.scaleX = 1f - magnitude * maxStretch * 0.6f
            }
    }

    LaunchedEffect(listState, maxStretch) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) return@collect
                val startScaleX = state.scaleX
                val startScaleY = state.scaleY
                val startVelocity = state.velocity
                if (
                    abs(startScaleX - 1f) < 0.0005f &&
                    abs(startScaleY - 1f) < 0.0005f &&
                    abs(startVelocity) < 0.005f
                ) {
                    return@collect
                }
                val startNanos = withFrameNanos { it }
                while (true) {
                    val elapsed = (withFrameNanos { it } - startNanos) / 1_000_000f
                    val t = (elapsed / 220f).coerceIn(0f, 1f)
                    val eased = 1f - (1f - t) * (1f - t)
                    state.scaleX = lerp(startScaleX, 1f, eased)
                    state.scaleY = lerp(startScaleY, 1f, eased)
                    state.velocity = lerp(startVelocity, 0f, eased)
                    if (t >= 1f) break
                }
            }
    }

    return state
}

fun Modifier.scrollStretch(state: ScrollStretch): Modifier =
    this.graphicsLayer {
        scaleX = state.scaleX
        scaleY = state.scaleY
    }

@Composable
fun Modifier.itemScrollMotion(
    listState: LazyListState,
    itemKey: Any,
    shrink: Float = 0.05f,
    fade: Float = 0.22f,
    tiltDeg: Float = 2.5f,
    parallax: Float = 0.03f,
): Modifier {
    val density = LocalDensity.current.density
    return this.graphicsLayer {
        cameraDistance = 28f * density
        val layout = listState.layoutInfo
        val info = layout.visibleItemsInfo.firstOrNull { it.key == itemKey } ?: return@graphicsLayer
        val viewportStart = layout.viewportStartOffset
        val viewportHeight = (layout.viewportEndOffset - viewportStart).coerceAtLeast(1)
        val itemCentre = (info.offset - viewportStart) + info.size * 0.5f
        val viewportCentre = viewportHeight * 0.5f
        val distance = ((itemCentre - viewportCentre) / (viewportHeight * 0.5f)).coerceIn(-1.4f, 1.4f)
        val magnitude = abs(distance).coerceAtMost(1f)

        scaleX = 1f - magnitude * shrink
        scaleY = 1f - magnitude * shrink
        alpha = 1f - magnitude * fade
        rotationX = -distance * tiltDeg
        translationY = -distance * parallax * info.size
    }
}

@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.955f,
    bouncy: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale: State<Float> = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (bouncy) {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        } else {
            spring(stiffness = Spring.StiffnessMedium)
        },
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

@Composable
fun Modifier.tiltOnPress(
    interactionSource: MutableInteractionSource,
    maxDegrees: Float = 5f,
    squash: Float = 0.018f,
): Modifier {
    val density = LocalDensity.current.density
    val pressed by interactionSource.collectIsPressedAsState()
    val progress: State<Float> = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tiltProgress",
    )
    return this.graphicsLayer {
        cameraDistance = 22f * density
        val p = progress.value
        rotationX = -p * maxDegrees
        scaleX = 1f + p * squash
        scaleY = 1f - p * squash
    }
}

@Composable
fun Modifier.hapticPress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val pressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(pressed) {
        if (pressed && enabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    return this
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.exploreBounceClick(
    scaleDown: Float = 0.965f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .pressScale(interactionSource = interactionSource, pressedScale = scaleDown)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
}

@Composable
fun Modifier.revealOnEnter(
    index: Int,
    staggerMillis: Int = 45,
    travelDp: Float = 18f,
    durationMillis: Int = 320,
): Modifier {
    val density = LocalDensity.current.density
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, 10) * staggerMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis, easing = FastOutSlowInEasing),
        )
    }
    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * travelDp * density
        val s = 0.975f + 0.025f * p
        scaleX = s
        scaleY = s
    }
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    highlightColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val sweep: State<Float> = transition.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerSweep",
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(baseColor),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = sweep.value * size.width
                }
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.5f to highlightColor.copy(alpha = 0.55f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}
