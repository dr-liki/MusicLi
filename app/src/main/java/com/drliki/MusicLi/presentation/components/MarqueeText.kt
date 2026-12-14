package com.drliki.MusicLi.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drliki.MusicLi.data.preferences.ScrollingTextConfig
import com.drliki.MusicLi.data.preferences.ScrollingTextScope
import com.drliki.MusicLi.ui.theme.LocalScrollingTextConfig

enum class ScrollingTextRole {
    FOCUS,
    CARD,
    LIST_ROW
}

internal fun resolveBoundedMaxWidthPx(
    hasBoundedWidth: Boolean,
    maxWidthPx: Int
): Int = if (hasBoundedWidth) maxWidthPx else Int.MAX_VALUE

internal fun shouldAnimateScrollingText(
    isOverflowing: Boolean,
    canScroll: Boolean,
    config: ScrollingTextConfig,
    role: ScrollingTextRole
): Boolean {
    if (!isOverflowing || !canScroll || !config.isEnabled) return false
    return when (role) {
        ScrollingTextRole.FOCUS -> true
        ScrollingTextRole.CARD,
        ScrollingTextRole.LIST_ROW -> config.scope == ScrollingTextScope.EVERYWHERE
    }
}

@Composable
internal fun Modifier.albumTitleMarquee(
    enabled: Boolean = true,
    role: ScrollingTextRole = ScrollingTextRole.FOCUS
): Modifier {
    val config = LocalScrollingTextConfig.current
    val allowed = enabled && config.isEnabled && (
        role == ScrollingTextRole.FOCUS || config.scope == ScrollingTextScope.EVERYWHERE
    )
    return if (allowed) {
        basicMarquee(
            iterations = 1,
            velocity = config.speed.velocityDp,
            initialDelayMillis = config.speed.initialDelayMillis
        )
    } else {
        this
    }
}

@Composable
fun AutoScrollingTextOnDemand(
    text: String,
    style: TextStyle,
    gradientEdgeColor: Color = Color.Unspecified,
    expansionFractionProvider: () -> Float,
    modifier: Modifier = Modifier,
    canScroll: Boolean = true,
    textAlign: TextAlign? = TextAlign.Start,
    gradientWidth: Dp = 24.dp,
    role: ScrollingTextRole = ScrollingTextRole.FOCUS
) {
    val expanded = expansionFractionProvider() > 0.99f
    AutoScrollingText(
        text = text,
        style = style,
        textAlign = textAlign,
        gradientEdgeColor = gradientEdgeColor,
        gradientWidth = gradientWidth,
        modifier = modifier,
        canScroll = canScroll && expanded,
        role = role
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AutoScrollingText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
    textAlign: TextAlign? = null,
    @Suppress("UNUSED_PARAMETER") gradientEdgeColor: Color = Color.Unspecified,
    gradientWidth: Dp = 24.dp,
    canScroll: Boolean = true,
    role: ScrollingTextRole = ScrollingTextRole.FOCUS
) {
    val config = LocalScrollingTextConfig.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fontFamilyResolver = LocalFontFamilyResolver.current
    val layoutDirection = LocalLayoutDirection.current

    val measuredWidthPx = remember(text, style, density, fontFamilyResolver, layoutDirection) {
        textMeasurer.measure(
            text = AnnotatedString(text),
            style = style,
            maxLines = 1,
            softWrap = false
        ).size.width
    }

    val boxAlignment = when (textAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }

    var availableWidthPx by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val latestMaxWidthConstraintPx = remember { intArrayOf(Int.MAX_VALUE) }

    // Use a regular Box instead of BoxWithConstraints (SubcomposeLayout) so parents that query
    // intrinsic dimensions (e.g. Row(Modifier.height(IntrinsicSize.Min)) in sheets) never throw.
    Box(
        modifier = modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                val boundedWidth = resolveBoundedMaxWidthPx(
                    hasBoundedWidth = constraints.hasBoundedWidth,
                    maxWidthPx = constraints.maxWidth
                )
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    latestMaxWidthConstraintPx[0] = boundedWidth
                    placeable.placeRelative(0, 0)
                }
            }
            .onPlaced {
                val measuredMaxWidth = latestMaxWidthConstraintPx[0]
                if (availableWidthPx != measuredMaxWidth) {
                    availableWidthPx = measuredMaxWidth
                }
            },
        contentAlignment = boxAlignment
    ) {
        val isOverflowing = measuredWidthPx > availableWidthPx
        val shouldAnimate = shouldAnimateScrollingText(
            isOverflowing = isOverflowing,
            canScroll = canScroll,
            config = config,
            role = role
        )

        if (shouldAnimate) {
            val initialDelayMillis = config.speed.initialDelayMillis
            var isScrolling by remember(text, canScroll, role, config) { mutableStateOf(false) }
            LaunchedEffect(text, canScroll, role, config) {
                isScrolling = false
                kotlinx.coroutines.delay(initialDelayMillis.toLong())
                isScrolling = true
            }

            val leftMaskFadeProgress by animateFloatAsState(
                targetValue = if (isScrolling) 1f else 0f,
                animationSpec = tween(durationMillis = 450),
                label = "LeftMaskFadeProgress"
            )

            // BlendMode.DstIn multiplies destination alpha by source alpha; keep the mask opaque
            // Black inside the content area so translucent text colors never fade uniformly.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val fadeWidthPx = gradientWidth.toPx().coerceAtMost(size.width / 2f)
                        if (fadeWidthPx > 0f) {
                            if (leftMaskFadeProgress > 0.01f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 1f - leftMaskFadeProgress),
                                            Color.Black
                                        ),
                                        startX = 0f,
                                        endX = fadeWidthPx
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = (size.width - fadeWidthPx).coerceAtLeast(0f),
                                    endX = size.width
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            ) {
                Text(
                    text = text,
                    style = style,
                    textAlign = textAlign,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE,
                        spacing = MarqueeSpacing(gradientWidth + 6.dp),
                        velocity = config.speed.velocityDp,
                        initialDelayMillis = initialDelayMillis
                    )
                )
            }
        } else {
            Text(
                text = text,
                style = style,
                textAlign = textAlign,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isOverflowing || textAlign != null) Modifier.fillMaxWidth() else Modifier
            )
        }
    }
}
