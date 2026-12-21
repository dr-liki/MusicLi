package com.drliki.MusicLi.presentation.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.drliki.MusicLi.R
import com.drliki.MusicLi.presentation.components.LocalMaterialTheme
import com.drliki.MusicLi.ui.theme.LocalPixelPlayerDarkTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePlayerControls(
    isPlayingProvider: () -> Boolean,
    isBufferingProvider: () -> Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onLyricsClick: () -> Unit,
    showVideoButton: Boolean,
    isVideoActive: Boolean,
    onVideoClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    playPauseContainer: Color,
    playPauseContent: Color,
    skipContainer: Color,
    skipContent: Color,
    isBlurActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val isPlaying = isPlayingProvider()
    val isBuffering = isBufferingProvider()
    val isDark = LocalPixelPlayerDarkTheme.current
    val currentTheme = LocalMaterialTheme.current

    val toolbarContainer = if (isDark) {
        if (isBlurActive) Color.Black.copy(alpha = 0.32f) else currentTheme.surfaceContainer.copy(alpha = 0.90f)
    } else {
        if (isBlurActive) Color.White.copy(alpha = 0.84f) else Color.White
    }
    val segmentInactive = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFF1F1F1F).copy(alpha = 0.08f)
    val segmentInactiveContent = if (isDark) Color.White.copy(alpha = 0.78f) else Color(0xFF1F1F1F).copy(alpha = 0.78f)

    BoxWithConstraints(modifier = modifier) {
        val transportHeight = (maxWidth * 0.28f).coerceIn(66.dp, 112.dp)
        val toolbarHeight = (maxWidth * 0.17f).coerceIn(50.dp, 64.dp)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(transportHeight),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val playCorner by animateDpAsState(
                    targetValue = if (isPlaying) 26.dp else transportHeight / 2,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "playPauseCorner",
                )
                ExpressiveTile(
                    modifier = Modifier.weight(1.75f),
                    shape = RoundedCornerShape(playCorner),
                    color = playPauseContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayPause()
                    },
                ) {
                    if (isBuffering) {
                        LoadingIndicator(modifier = Modifier.size(48.dp), color = playPauseContent)
                    } else {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith
                                    (fadeOut() + scaleOut(targetScale = 0.7f))
                            },
                            label = "playPauseIcon",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(if (playing) R.string.cd_pause else R.string.cd_play),
                                tint = playPauseContent,
                                modifier = Modifier.size(42.dp),
                            )
                        }
                    }
                }
                ExpressiveTile(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                    color = skipContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevious()
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_skip_previous_filled_24),
                        contentDescription = stringResource(R.string.previous_track),
                        tint = skipContent,
                        modifier = Modifier.size(34.dp),
                    )
                }
                ExpressiveTile(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                    color = skipContainer,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_skip_next_filled_24),
                        contentDescription = stringResource(R.string.cd_next_step),
                        tint = skipContent,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(toolbarHeight),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(toolbarContainer)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val repeatIcon = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> R.drawable.rounded_repeat_one_24
                        else -> R.drawable.rounded_repeat_24
                    }
                    ToolbarPainterSegment(
                        position = ExpressiveSegmentPos.First,
                        iconRes = R.drawable.rounded_shuffle_24,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        active = isShuffleEnabled,
                        activeColor = skipContainer,
                        activeContent = skipContent,
                        inactiveColor = segmentInactive,
                        inactiveContent = segmentInactiveContent,
                        onClick = onShuffleToggle,
                    )
                    ToolbarPainterSegment(
                        position = ExpressiveSegmentPos.Middle,
                        iconRes = repeatIcon,
                        contentDescription = stringResource(R.string.cd_repeat),
                        active = repeatMode != Player.REPEAT_MODE_OFF,
                        activeColor = skipContainer,
                        activeContent = skipContent,
                        inactiveColor = segmentInactive,
                        inactiveContent = segmentInactiveContent,
                        onClick = onRepeatToggle,
                    )
                    ToolbarVectorSegment(
                        position = if (showVideoButton) ExpressiveSegmentPos.Middle else ExpressiveSegmentPos.Last,
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                        active = false,
                        activeColor = skipContainer,
                        activeContent = skipContent,
                        inactiveColor = segmentInactive,
                        inactiveContent = segmentInactiveContent,
                        onClick = onLyricsClick,
                    )
                    if (showVideoButton) {
                        ToolbarVectorSegment(
                            position = ExpressiveSegmentPos.Last,
                            imageVector = Icons.Filled.OndemandVideo,
                            contentDescription = stringResource(R.string.setcat_synced_video_title),
                            active = isVideoActive,
                            activeColor = skipContainer,
                            activeContent = skipContent,
                            inactiveColor = segmentInactive,
                            inactiveContent = segmentInactiveContent,
                            onClick = onVideoClick,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                        .clip(CircleShape)
                        .background(toolbarContainer)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAddToPlaylistClick()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_add_to_playlist),
                        tint = segmentInactiveContent,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

private enum class ExpressiveSegmentPos { First, Middle, Last }

@Composable
private fun RowScope.ToolbarPainterSegment(
    position: ExpressiveSegmentPos,
    iconRes: Int,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    activeContent: Color,
    inactiveColor: Color,
    inactiveContent: Color,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(if (active) activeColor else inactiveColor, label = "segBg")
    val fg by animateColorAsState(if (active) activeContent else inactiveContent, label = "segFg")
    val shape = segmentShape(position)
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(shape)
            .background(bg)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun RowScope.ToolbarVectorSegment(
    position: ExpressiveSegmentPos,
    imageVector: ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    activeContent: Color,
    inactiveColor: Color,
    inactiveContent: Color,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(if (active) activeColor else inactiveColor, label = "segVBg")
    val fg by animateColorAsState(if (active) activeContent else inactiveContent, label = "segVFg")
    val shape = segmentShape(position)
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(shape)
            .background(bg)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(22.dp),
        )
    }
}

private fun segmentShape(position: ExpressiveSegmentPos): Shape {
    val pill = 28.dp
    val inner = 12.dp
    return when (position) {
        ExpressiveSegmentPos.First -> RoundedCornerShape(topStart = pill, bottomStart = pill, topEnd = inner, bottomEnd = inner)
        ExpressiveSegmentPos.Middle -> RoundedCornerShape(inner)
        ExpressiveSegmentPos.Last -> RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = pill, bottomEnd = pill)
    }
}

@Composable
private fun ExpressiveTile(
    modifier: Modifier,
    shape: Shape,
    color: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "expressiveTileScale",
    )
    val animatedColor by animateColorAsState(color, label = "expressiveTileColor")
    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(animatedColor)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
