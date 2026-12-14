package com.drliki.MusicLi.presentation.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.SyncedLine
import com.drliki.MusicLi.data.preferences.LyricsWordHighlightStyle
import com.drliki.MusicLi.data.preferences.LYRICS_WORD_HIGHLIGHT_STYLE_KEY
import com.drliki.MusicLi.data.preferences.dataStore
import com.drliki.MusicLi.presentation.components.LyricClusterText
import com.drliki.MusicLi.presentation.components.SyncedWordFlow
import com.drliki.MusicLi.presentation.components.buildLyricClusters
import kotlin.math.abs
import kotlinx.coroutines.flow.map

private const val MINI_LYRICS_TRAILING_WORD_END_BUFFER_MS = 2_500L
private const val MINI_LYRICS_DEFAULT_LINE_WINDOW_MS = 10_000L
private const val MINI_LYRICS_MIN_SCALE = 0.72f

@Immutable
internal data class MiniLyricsLine(
    val lineIndex: Int,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val displayText: String,
    val line: SyncedLine,
    val isRtl: Boolean
)

internal fun resolveMiniLyricsLine(
    lyrics: Lyrics?,
    positionMs: Long,
    syncOffsetMs: Int,
    durationMs: Long
): MiniLyricsLine? {
    val lines = lyrics?.synced?.takeIf { it.isNotEmpty() } ?: return null
    val adjustedMs = (positionMs + syncOffsetMs).coerceAtLeast(0L)
    val index = lines.indexOfLast { it.time.toLong() <= adjustedMs }
    if (index !in lines.indices) return null

    val current = lines[index]
    val displayText = current.line.replace('\r', ' ').replace('\n', ' ').trim()
    if (displayText.isEmpty()) {
        return null
    }

    val startMs = current.time.toLong()
    val nextStartMs = lines.getOrNull(index + 1)?.time?.toLong()
    val wordTailEndMs = current.words
        ?.lastOrNull()
        ?.let { word -> (word.endTime?.toLong() ?: (word.time.toLong() + 3_500L)) }

    if (index == lines.lastIndex &&
        wordTailEndMs != null &&
        adjustedMs > wordTailEndMs + MINI_LYRICS_TRAILING_WORD_END_BUFFER_MS
    ) {
        return null
    }

    val endMs = nextStartMs
        ?.coerceAtLeast(startMs + 1L)
        ?: durationMs.takeIf { it > startMs }
        ?: wordTailEndMs?.let { it + 500L }
        ?: (startMs + MINI_LYRICS_DEFAULT_LINE_WINDOW_MS)

    return MiniLyricsLine(
        lineIndex = index,
        startTimeMs = startMs,
        endTimeMs = endMs,
        displayText = displayText,
        line = current,
        isRtl = containsStrongRtl(displayText)
    )
}

internal fun containsStrongRtl(text: String): Boolean = text.any { ch ->
    when (Character.getDirectionality(ch)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT,
        Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
        Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
        Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE -> true
        else -> false
    }
}

@Composable
internal fun NowPlayingMiniLyrics(
    enabled: Boolean,
    trackKey: String,
    lyricsProvider: () -> Lyrics?,
    positionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    allowRealtimeUpdates: Boolean,
    syncOffsetMs: Int,
    durationProvider: () -> Long,
    textColor: Color,
    onOpenFullLyrics: () -> Unit,
    modifier: Modifier = Modifier,
    playbackSpeed: Float = 1f
) {
    if (!enabled || trackKey.isBlank()) return

    val context = LocalContext.current
    val highlightStyleFlow = remember(context) {
        context.dataStore.data.map { LyricsWordHighlightStyle.fromStorage(it[LYRICS_WORD_HIGHLIGHT_STYLE_KEY]) }
    }
    val highlightStyle by highlightStyleFlow.collectAsStateWithLifecycle(
        initialValue = LyricsWordHighlightStyle.DEFAULT
    )

    key(trackKey) {
        val lyrics = lyricsProvider()
        val hasSynced = !lyrics?.synced.isNullOrEmpty()
        val isPlaying = isPlayingProvider()
        val clockActive = allowRealtimeUpdates && isPlaying && hasSynced
        val latestPos = positionProvider()
        val framePositionMs = remember(trackKey) { mutableLongStateOf(latestPos) }
        val latestSyncOffset by rememberUpdatedState(syncOffsetMs)
        val latestSpeed by rememberUpdatedState(playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f)
        val latestDuration by rememberUpdatedState(durationProvider())

        LaunchedEffect(clockActive, latestPos) {
            if (!clockActive) {
                framePositionMs.longValue = positionProvider()
                return@LaunchedEffect
            }
            var anchorPos = positionProvider()
            var anchorNanos = System.nanoTime()
            var lastRawPos = anchorPos
            framePositionMs.longValue = anchorPos

            while (true) {
                withFrameNanos { frameNanos ->
                    val rawPos = positionProvider()
                    val speed = latestSpeed
                    val extrapolated = anchorPos + ((frameNanos - anchorNanos) / 1_000_000.0 * speed).toLong()
                    if (rawPos != lastRawPos || abs(extrapolated - rawPos) > 250L) {
                        anchorPos = rawPos
                        anchorNanos = frameNanos
                        lastRawPos = rawPos
                        framePositionMs.longValue = rawPos
                    } else {
                        framePositionMs.longValue = extrapolated.coerceAtLeast(anchorPos)
                    }
                }
            }
        }

        val currentLyricsState by rememberUpdatedState(lyrics)
        val activeLine by remember {
            derivedStateOf {
                resolveMiniLyricsLine(
                    lyrics = currentLyricsState,
                    positionMs = if (clockActive) framePositionMs.longValue else positionProvider(),
                    syncOffsetMs = latestSyncOffset,
                    durationMs = latestDuration
                )
            }
        }

        val density = LocalDensity.current
        val glowRadius = with(density) { 6.dp.toPx() }
        val baseBodyStyle = MaterialTheme.typography.bodyMedium
        val textStyle = remember(baseBodyStyle, glowRadius, textColor) {
            baseBodyStyle.copy(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.1).sp,
                shadow = Shadow(
                    color = textColor.copy(alpha = 0.35f),
                    offset = Offset.Zero,
                    blurRadius = glowRadius
                )
            )
        }
        val adjustedPositionProvider = remember(clockActive) {
            {
                val raw = if (clockActive) framePositionMs.longValue else positionProvider()
                (raw + latestSyncOffset).coerceAtLeast(0L)
            }
        }

        AnimatedVisibility(
            visible = activeLine != null,
            enter = expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + fadeIn(
                animationSpec = tween(durationMillis = 150, delayMillis = 60, easing = LinearOutSlowInEasing)
            ),
            exit = shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            ) + fadeOut(
                animationSpec = tween(durationMillis = 90, easing = FastOutLinearInEasing)
            ),
            modifier = modifier.fillMaxWidth()
        ) {
            val displayLine = activeLine ?: return@AnimatedVisibility
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (pressed) 0.98f else 1f,
                animationSpec = spring(stiffness = 600f),
                label = "miniLyricsPressScale"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClickLabel = stringResource(R.string.player_mini_lyrics_open_cd),
                        role = Role.Button,
                        onClick = onOpenFullLyrics
                    )
                    .padding(bottom = 4.dp)
            ) {
                AnimatedContent(
                    targetState = displayLine,
                    contentKey = { "${it.lineIndex}:${it.displayText}" },
                    transitionSpec = {
                        val direction = if (targetState.lineIndex >= initialState.lineIndex) 1 else -1
                        (fadeIn(
                            animationSpec = tween(durationMillis = 150, delayMillis = 80, easing = LinearOutSlowInEasing)
                        ) + slideInVertically(
                            animationSpec = tween(durationMillis = 190, delayMillis = 60, easing = FastOutSlowInEasing)
                        ) { direction * it / 3 }) togetherWith
                            (fadeOut(
                                animationSpec = tween(durationMillis = 90, easing = FastOutLinearInEasing)
                            ) + slideOutVertically(
                                animationSpec = tween(durationMillis = 110, easing = FastOutLinearInEasing)
                            ) { -direction * it / 3 }) using
                            SizeTransform(
                                clip = false,
                                sizeAnimationSpec = { _, _ -> tween(durationMillis = 180, easing = FastOutSlowInEasing) }
                            )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds(),
                    label = "nowPlayingMiniLyricsLine"
                ) { lineItem ->
                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (lineItem.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        MiniLyricsLineContent(
                            item = lineItem,
                            positionProvider = adjustedPositionProvider,
                            baseStyle = textStyle,
                            textColor = textColor,
                            highlightStyle = highlightStyle
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniLyricsLineContent(
    item: MiniLyricsLine,
    positionProvider: () -> Long,
    baseStyle: TextStyle,
    textColor: Color,
    highlightStyle: LyricsWordHighlightStyle
) {
    val measurer = rememberTextMeasurer()
    val clusters = remember(item.line.words) { buildLyricClusters(item.line.words) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val fittedStyle = remember(item.displayText, baseStyle, measurer, maxWidthPx) {
            if (maxWidthPx <= 0) {
                baseStyle
            } else {
                fun scaled(scale: Float): TextStyle = baseStyle.copy(
                    fontSize = baseStyle.fontSize * scale,
                    lineHeight = baseStyle.lineHeight * scale
                )
                fun fits(candidate: TextStyle): Boolean = !measurer.measure(
                    text = item.displayText,
                    style = candidate,
                    maxLines = 2,
                    constraints = Constraints(maxWidth = maxWidthPx)
                ).hasVisualOverflow

                if (fits(baseStyle)) {
                    baseStyle
                } else {
                    var low = MINI_LYRICS_MIN_SCALE
                    var high = 1f
                    repeat(8) {
                        val mid = (low + high) / 2f
                        if (fits(scaled(mid))) low = mid else high = mid
                    }
                    scaled(low)
                }
            }
        }

        if (!clusters.isNullOrEmpty()) {
            val wordClusters: List<LyricClusterText> = clusters
            SyncedWordFlow(
                clusters = wordClusters,
                positionProvider = positionProvider,
                rangeStartMs = item.startTimeMs,
                rangeEndMs = item.endTimeMs,
                style = fittedStyle,
                fontWeight = FontWeight.Bold,
                reserveBoldWidth = false,
                highlightedColor = textColor.copy(alpha = 0.96f),
                unhighlightedColor = textColor.copy(alpha = 0.42f),
                highlightStyle = highlightStyle,
                emphasisEnabled = false,
                lyricsAlignment = "left",
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text(
                text = item.displayText,
                style = fittedStyle,
                color = textColor.copy(alpha = 0.92f),
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
