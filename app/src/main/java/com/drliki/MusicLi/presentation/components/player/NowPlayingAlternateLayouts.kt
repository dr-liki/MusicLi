package com.drliki.MusicLi.presentation.components.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.AutoScrollingTextOnDemand
import com.drliki.MusicLi.presentation.components.LocalMaterialTheme
import com.drliki.MusicLi.presentation.components.queue.sourceIcon
import com.drliki.MusicLi.data.canvas.CanvasArtwork
import com.drliki.MusicLi.presentation.canvas.CanvasArtworkOverlay
import com.drliki.MusicLi.presentation.video.FullBleedExpressiveArtworkBackdrop
import com.drliki.MusicLi.ui.theme.RoundedSans
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal val LocalFallbackAudioMetaLabel = staticCompositionLocalOf<String?> { null }

internal data class NowPlayingAlternateLayoutState(
    val song: Song,
    val artistsText: String,
    val queueName: String,
    val currentQueueSourceType: QueueSourceType,
    val currentQueueIsLocked: Boolean,
    val isLandscape: Boolean,
    val isCompactHeight: Boolean,
    val isPortraitFullBleedVideo: Boolean,
    val showPortraitTopControls: Boolean,
    val syncedVideoEnabled: Boolean,
    val isSyncedVideoActive: Boolean,
    val videoAspectRatio: Float = 16f / 9f,
    val canvasArtwork: CanvasArtwork? = null,
    val showCanvasArtwork: Boolean = false,
    val isBuffering: Boolean,
    val isPlayingProvider: () -> Boolean,
    val isFavoriteProvider: () -> Boolean,
    val isShuffleEnabled: Boolean,
    val repeatMode: Int,
    val expansionFractionProvider: () -> Float,
    val enterPip: (() -> Unit)?,
    val paddingValues: PaddingValues,
    val albumCoverSection: @Composable (Modifier) -> Unit,
    val miniLyricsSection: @Composable () -> Unit,
    val playerProgressSection: @Composable () -> Unit,
    val onCollapse: () -> Unit,
    val onOpenSavedQueues: () -> Unit,
    val onShowQueue: () -> Unit,
    val onVideoClick: () -> Unit,
    val onExitPortraitVideo: () -> Unit,
    val onLyricsClick: () -> Unit,
    val onArtistClick: () -> Unit,
    val onPlayPause: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onShuffleToggle: () -> Unit,
    val onRepeatToggle: () -> Unit,
    val onFavoriteToggle: () -> Unit,
    val onBookmarkClick: () -> Unit,
    val onPlayOnClick: () -> Unit,
    val onAddToPlaylistClick: () -> Unit,
    val onSongInfoClick: () -> Unit,
)

@Composable
internal fun FullscreenSystemBarsEffect(enabled: Boolean) {
    val view = LocalView.current
    val activity = remember(view.context) { view.context.findActivity() }
    DisposableEffect(enabled, view, activity) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (controller != null && enabled) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ExpressiveFullPlayerLayout(state: NowPlayingAlternateLayoutState) {
    val scheme = LocalMaterialTheme.current
    val isPlaying = state.isPlayingProvider()
    val isFavorite = state.isFavoriteProvider()
    val useFullBleedArtwork = !state.isLandscape && !state.isPortraitFullBleedVideo
    val useLightOverlayControls = state.isPortraitFullBleedVideo || useFullBleedArtwork

    Box(modifier = Modifier.fillMaxSize()) {
        if (useFullBleedArtwork) {
            FullBleedExpressiveArtworkBackdrop(
                artworkUri = state.song.albumArtUriString,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = state.expansionFractionProvider().coerceIn(0f, 1f) },
            )
            val canvas = state.canvasArtwork
            if (state.showCanvasArtwork && canvas != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = state.expansionFractionProvider().coerceIn(0f, 1f) }
                ) {
                    CanvasArtworkOverlay(
                        canvas = canvas,
                        isPlaying = isPlaying,
                        preferTall = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Keep top controls and lower mini-lyrics / transport legible over bright motion art.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Black.copy(alpha = 0.34f),
                                    0.28f to Color.Transparent,
                                    0.48f to Color.Transparent,
                                    0.66f to Color.Black.copy(alpha = 0.45f),
                                    0.84f to Color.Black.copy(alpha = 0.74f),
                                    1.00f to Color.Black.copy(alpha = 0.90f),
                                )
                            )
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(state.paddingValues)
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp)
                .graphicsLayer { alpha = state.expansionFractionProvider().coerceIn(0f, 1f) }
        ) {
            AnimatedVisibility(
                visible = !state.isCompactHeight &&
                    (!state.isPortraitFullBleedVideo || state.showPortraitTopControls),
                enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                    slideInVertically(initialOffsetY = { -it / 2 }, animationSpec = tween(260)),
                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                    slideOutVertically(targetOffsetY = { -it / 2 }, animationSpec = tween(180)),
            ) {
                AlternatePlayerHeader(
                    queueName = state.queueName,
                    currentQueueSourceType = state.currentQueueSourceType,
                    currentQueueIsLocked = state.currentQueueIsLocked,
                    syncedVideoEnabled = state.syncedVideoEnabled,
                    isSyncedVideoActive = state.isSyncedVideoActive,
                    isPortraitFullBleedVideo = state.isPortraitFullBleedVideo,
                    enterPip = state.enterPip,
                    centerSubtitle = false,
                    showVideoButton = false,
                    showMoreButton = false,
                    transparentControls = useLightOverlayControls,
                    onCollapse = state.onCollapse,
                    onQueuePillClick = state.onOpenSavedQueues,
                    onVideoClick = state.onVideoClick,
                    onExitPortraitVideo = state.onExitPortraitVideo,
                    onMoreClick = state.onSongInfoClick,
                )
            }

            if (state.isLandscape) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        state.albumCoverSection(Modifier)
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        state.miniLyricsSection()
                        AlternateMetadataRow(
                            song = state.song,
                            artistsText = state.artistsText,
                            isFavorite = isFavorite,
                            compact = true,
                            expansionFractionProvider = state.expansionFractionProvider,
                            onArtistClick = state.onArtistClick,
                            onBookmarkClick = state.onBookmarkClick,
                            onFavoriteToggle = state.onFavoriteToggle,
                        )
                        state.playerProgressSection()
                        ExpressivePlayerControls(
                            isPlayingProvider = { isPlaying },
                            isBufferingProvider = { state.isBuffering },
                            onPlayPause = state.onPlayPause,
                            onPrevious = state.onPrevious,
                            onNext = state.onNext,
                            isShuffleEnabled = state.isShuffleEnabled,
                            repeatMode = state.repeatMode,
                            onShuffleToggle = state.onShuffleToggle,
                            onRepeatToggle = state.onRepeatToggle,
                            onLyricsClick = state.onLyricsClick,
                            showVideoButton = state.syncedVideoEnabled,
                            isVideoActive = state.isSyncedVideoActive,
                            onVideoClick = state.onVideoClick,
                            onMoreClick = state.onSongInfoClick,
                            playPauseContainer = if (state.isPortraitFullBleedVideo) {
                                Color.White.copy(alpha = 0.24f)
                            } else {
                                scheme.primary
                            },
                            playPauseContent = if (state.isPortraitFullBleedVideo) {
                                Color.White
                            } else {
                                scheme.onPrimary
                            },
                            skipContainer = if (state.isPortraitFullBleedVideo) {
                                Color.White.copy(alpha = 0.14f)
                            } else {
                                scheme.secondaryContainer
                            },
                            skipContent = if (state.isPortraitFullBleedVideo) {
                                Color.White
                            } else {
                                scheme.onSecondaryContainer
                            },
                            isBlurActive = true,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(state.song.id, useFullBleedArtwork) {
                            if (!useFullBleedArtwork) return@pointerInput
                            var dragTotal = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragTotal = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                onDragEnd = {
                                    when {
                                        dragTotal < -90f -> state.onNext()
                                        dragTotal > 90f -> state.onPrevious()
                                    }
                                    dragTotal = 0f
                                },
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isPortraitFullBleedVideo) {
                        state.albumCoverSection(Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(6.dp))
                state.miniLyricsSection()
                Spacer(Modifier.height(4.dp))
                AlternateMetadataRow(
                    song = state.song,
                    artistsText = state.artistsText,
                    isFavorite = isFavorite,
                    compact = false,
                    expansionFractionProvider = state.expansionFractionProvider,
                    onArtistClick = state.onArtistClick,
                    onBookmarkClick = state.onBookmarkClick,
                    onFavoriteToggle = state.onFavoriteToggle,
                )
                Spacer(Modifier.height(6.dp))
                state.playerProgressSection()
                Spacer(Modifier.height(6.dp))
                ExpressivePlayerControls(
                    isPlayingProvider = { isPlaying },
                    isBufferingProvider = { state.isBuffering },
                    onPlayPause = state.onPlayPause,
                    onPrevious = state.onPrevious,
                    onNext = state.onNext,
                    isShuffleEnabled = state.isShuffleEnabled,
                    repeatMode = state.repeatMode,
                    onShuffleToggle = state.onShuffleToggle,
                    onRepeatToggle = state.onRepeatToggle,
                    onLyricsClick = state.onLyricsClick,
                    showVideoButton = state.syncedVideoEnabled,
                    isVideoActive = state.isSyncedVideoActive,
                    onVideoClick = state.onVideoClick,
                    onMoreClick = state.onSongInfoClick,
                    playPauseContainer = if (useLightOverlayControls) {
                        Color.White.copy(alpha = 0.24f)
                    } else {
                        scheme.primary
                    },
                    playPauseContent = if (useLightOverlayControls) {
                        Color.White
                    } else {
                        scheme.onPrimary
                    },
                    skipContainer = if (useLightOverlayControls) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        scheme.secondaryContainer
                    },
                    skipContent = if (useLightOverlayControls) {
                        Color.White
                    } else {
                        scheme.onSecondaryContainer
                    },
                    isBlurActive = true,
                )
            }
        }
    }
}

@Composable
internal fun KineticFullPlayerLayout(state: NowPlayingAlternateLayoutState) {
    val scheme = LocalMaterialTheme.current
    val isPlaying = state.isPlayingProvider()
    val isFavorite = state.isFavoriteProvider()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(state.paddingValues)
            .padding(horizontal = 18.dp)
            .padding(bottom = 14.dp)
            .graphicsLayer { alpha = state.expansionFractionProvider().coerceIn(0f, 1f) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = !state.isCompactHeight &&
                (!state.isPortraitFullBleedVideo || state.showPortraitTopControls),
            enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                slideInVertically(initialOffsetY = { -it / 2 }, animationSpec = tween(260)),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                slideOutVertically(targetOffsetY = { -it / 2 }, animationSpec = tween(180)),
        ) {
            AlternatePlayerHeader(
                queueName = state.queueName,
                currentQueueSourceType = state.currentQueueSourceType,
                currentQueueIsLocked = state.currentQueueIsLocked,
                syncedVideoEnabled = state.syncedVideoEnabled,
                isSyncedVideoActive = state.isSyncedVideoActive,
                isPortraitFullBleedVideo = state.isPortraitFullBleedVideo,
                enterPip = state.enterPip,
                centerSubtitle = true,
                showVideoButton = false,
                showMoreButton = true,
                onCollapse = state.onCollapse,
                onQueuePillClick = state.onOpenSavedQueues,
                onVideoClick = state.onVideoClick,
                onExitPortraitVideo = state.onExitPortraitVideo,
                onMoreClick = state.onSongInfoClick,
            )
        }

        if (state.isLandscape) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center
                ) {
                    KineticArtworkStage(state = state, isPlaying = isPlaying)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    state.miniLyricsSection()
                    KineticTitleRow(
                        song = state.song,
                        artistsText = state.artistsText,
                        isFavorite = isFavorite,
                        compact = true,
                        expansionFractionProvider = state.expansionFractionProvider,
                        onArtistClick = state.onArtistClick,
                        onBookmarkClick = state.onBookmarkClick,
                        onFavoriteToggle = state.onFavoriteToggle,
                    )
                    state.playerProgressSection()
                    KineticTransportRow(
                        isPlaying = isPlaying,
                        isBuffering = state.isBuffering,
                        height = 56.dp,
                        isPortraitVideo = state.isPortraitFullBleedVideo,
                        onPrevious = state.onPrevious,
                        onPlayPause = state.onPlayPause,
                        onNext = state.onNext,
                    )
                    KineticBottomToolbar(
                        isShuffleEnabled = state.isShuffleEnabled,
                        repeatMode = state.repeatMode,
                        syncedVideoEnabled = state.syncedVideoEnabled,
                        isSyncedVideoActive = state.isSyncedVideoActive,
                        isPortraitVideo = state.isPortraitFullBleedVideo,
                        height = 50.dp,
                        onShuffleToggle = state.onShuffleToggle,
                        onRepeatToggle = state.onRepeatToggle,
                        onLyricsClick = state.onLyricsClick,
                        onVideoClick = state.onVideoClick,
                        onAddToPlaylistClick = state.onAddToPlaylistClick,
                        onShowQueue = state.onShowQueue,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (state.isPortraitFullBleedVideo) {
                    state.albumCoverSection(Modifier.fillMaxSize())
                } else {
                    val side = min(maxWidth.value, maxHeight.value).dp
                    KineticArtworkStage(
                        state = state,
                        isPlaying = isPlaying,
                        modifier = Modifier.size(side)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            state.miniLyricsSection()
            Spacer(Modifier.height(6.dp))
            KineticTitleRow(
                song = state.song,
                artistsText = state.artistsText,
                isFavorite = isFavorite,
                compact = false,
                expansionFractionProvider = state.expansionFractionProvider,
                onArtistClick = state.onArtistClick,
                onBookmarkClick = state.onBookmarkClick,
                onFavoriteToggle = state.onFavoriteToggle,
            )
            Spacer(Modifier.height(8.dp))
            state.playerProgressSection()
            Spacer(Modifier.height(10.dp))
            KineticTransportRow(
                isPlaying = isPlaying,
                isBuffering = state.isBuffering,
                height = 70.dp,
                isPortraitVideo = state.isPortraitFullBleedVideo,
                onPrevious = state.onPrevious,
                onPlayPause = state.onPlayPause,
                onNext = state.onNext,
            )
            Spacer(Modifier.height(14.dp))
            KineticBottomToolbar(
                isShuffleEnabled = state.isShuffleEnabled,
                repeatMode = state.repeatMode,
                syncedVideoEnabled = state.syncedVideoEnabled,
                isSyncedVideoActive = state.isSyncedVideoActive,
                isPortraitVideo = state.isPortraitFullBleedVideo,
                height = 58.dp,
                onShuffleToggle = state.onShuffleToggle,
                onRepeatToggle = state.onRepeatToggle,
                onLyricsClick = state.onLyricsClick,
                onVideoClick = state.onVideoClick,
                onAddToPlaylistClick = state.onAddToPlaylistClick,
                onShowQueue = state.onShowQueue,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StudioDockFullPlayerLayout(state: NowPlayingAlternateLayoutState) {
    val isPlaying = state.isPlayingProvider()
    val isFavorite = state.isFavoriteProvider()
    val songInfoFallback = stringResource(R.string.player_studio_song_info_chip)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(state.paddingValues)
            .graphicsLayer { alpha = state.expansionFractionProvider().coerceIn(0f, 1f) }
    ) {
        val availableHeight = maxHeight
        val isCompactVertical = availableHeight < 680.dp
        val transportHeight = if (state.isPortraitFullBleedVideo) {
            80.dp
        } else if (availableHeight < 620.dp) {
            72.dp
        } else {
            80.dp
        }
        val dockHeight = if (state.isPortraitFullBleedVideo) {
            54.dp
        } else {
            (availableHeight * 0.074f).coerceIn(48.dp, 54.dp)
        }
        val sectionGap = if (state.isPortraitFullBleedVideo) {
            8.dp
        } else if (isCompactVertical) {
            6.dp
        } else {
            10.dp
        }

        if (state.isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    state.albumCoverSection(Modifier)
                }
                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    StudioPortraitVideoMiniControls(
                        visible = state.isPortraitFullBleedVideo && state.showPortraitTopControls,
                        enterPip = state.enterPip,
                        onExitPortraitVideo = state.onExitPortraitVideo,
                        modifier = Modifier.align(Alignment.End)
                    )
                    state.miniLyricsSection()
                    StudioMetadataAndMediaRow(state = state, compact = true)
                    CompositionLocalProvider(LocalFallbackAudioMetaLabel provides songInfoFallback) {
                        state.playerProgressSection()
                    }
                    StudioQueueAndInfoRow(
                        queueName = state.queueName,
                        queueSourceType = state.currentQueueSourceType,
                        isQueueLocked = state.currentQueueIsLocked,
                        isPortraitVideo = state.isPortraitFullBleedVideo,
                        onShowQueue = state.onShowQueue,
                        onLongClickSavedQueues = state.onOpenSavedQueues,
                        onInfoClick = state.onSongInfoClick,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    StudioTransportRow(
                        isPlaying = isPlaying,
                        isBuffering = state.isBuffering,
                        isPortraitVideo = state.isPortraitFullBleedVideo,
                        onPrevious = state.onPrevious,
                        onPlayPause = state.onPlayPause,
                        onNext = state.onNext,
                        height = 68.dp,
                    )
                    StudioBottomDockRow(
                        isFavorite = isFavorite,
                        isShuffleEnabled = state.isShuffleEnabled,
                        repeatMode = state.repeatMode,
                        isPortraitVideo = state.isPortraitFullBleedVideo,
                        height = 50.dp,
                        onShuffleToggle = state.onShuffleToggle,
                        onRepeatToggle = state.onRepeatToggle,
                        onBookmarkClick = state.onBookmarkClick,
                        onFavoriteToggle = state.onFavoriteToggle,
                        onPlayOnClick = state.onPlayOnClick,
                    )
                }
            }
        } else if (state.isPortraitFullBleedVideo) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    state.albumCoverSection(Modifier.fillMaxSize())
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(sectionGap)
                ) {
                    StudioPortraitVideoMiniControls(
                        visible = state.showPortraitTopControls,
                        enterPip = state.enterPip,
                        onExitPortraitVideo = state.onExitPortraitVideo,
                        modifier = Modifier.align(Alignment.End)
                    )
                    state.miniLyricsSection()
                    StudioMetadataAndMediaRow(state = state, compact = isCompactVertical)
                    CompositionLocalProvider(LocalFallbackAudioMetaLabel provides songInfoFallback) {
                        state.playerProgressSection()
                    }
                    StudioQueueAndInfoRow(
                        queueName = state.queueName,
                        queueSourceType = state.currentQueueSourceType,
                        isQueueLocked = state.currentQueueIsLocked,
                        isPortraitVideo = true,
                        onShowQueue = state.onShowQueue,
                        onLongClickSavedQueues = state.onOpenSavedQueues,
                        onInfoClick = state.onSongInfoClick,
                    )
                    StudioTransportRow(
                        isPlaying = isPlaying,
                        isBuffering = state.isBuffering,
                        isPortraitVideo = true,
                        onPrevious = state.onPrevious,
                        onPlayPause = state.onPlayPause,
                        onNext = state.onNext,
                        height = transportHeight,
                    )
                    StudioBottomDockRow(
                        isFavorite = isFavorite,
                        isShuffleEnabled = state.isShuffleEnabled,
                        repeatMode = state.repeatMode,
                        isPortraitVideo = true,
                        height = dockHeight,
                        onShuffleToggle = state.onShuffleToggle,
                        onRepeatToggle = state.onRepeatToggle,
                        onBookmarkClick = state.onBookmarkClick,
                        onFavoriteToggle = state.onFavoriteToggle,
                        onPlayOnClick = state.onPlayOnClick,
                    )
                }
            }
        } else {
            // Keep top margin compact and add generous bottom breathing room below the 5-button dock.
            // Equal flexible spacers around Set 2 keep Set 1 and Set 3 equidistant from Set 2.
            val topPadding = 24.dp
            val bottomPadding = 24.dp
            val contentWidth = (maxWidth - 48.dp).coerceAtLeast(0.dp)
            val transportToDockGap = 24.dp
            val reservedForControls = transportHeight + transportToDockGap + dockHeight +
                (if (isCompactVertical) 152.dp else 172.dp) + topPadding + bottomPadding
            val maxMediaHeight = (availableHeight - reservedForControls).coerceAtLeast(0.dp)
            // Keep Set 1 fixed at the square album-art slot height so the video sits dead-center
            // in the album art position and Set 2 never shifts when toggling video on or off.
            val artSlotHeight = minOf(contentWidth, maxMediaHeight)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 24.dp, end = 24.dp, top = topPadding, bottom = bottomPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Set 1: Album art / centered full-width inline video slot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(artSlotHeight),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isSyncedVideoActive) {
                        val safeVideoAspect = state.videoAspectRatio.coerceIn(0.6f, 2.6f)
                        val targetVideoHeight = (contentWidth / safeVideoAspect).coerceAtMost(artSlotHeight)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(targetVideoHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            state.albumCoverSection(Modifier.fillMaxWidth())
                        }
                    } else {
                        state.albumCoverSection(Modifier.fillMaxSize())
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Set 2: Mini lyrics, Song name, Artist name, Video & Lyrics buttons, Slider, Queue + Info buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(sectionGap)
                ) {
                    state.miniLyricsSection()
                    StudioMetadataAndMediaRow(state = state, compact = isCompactVertical)
                    CompositionLocalProvider(LocalFallbackAudioMetaLabel provides songInfoFallback) {
                        state.playerProgressSection()
                    }
                    StudioQueueAndInfoRow(
                        queueName = state.queueName,
                        queueSourceType = state.currentQueueSourceType,
                        isQueueLocked = state.currentQueueIsLocked,
                        isPortraitVideo = false,
                        onShowQueue = state.onShowQueue,
                        onLongClickSavedQueues = state.onOpenSavedQueues,
                        onInfoClick = state.onSongInfoClick,
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Set 3: Classic-sized Previous / Play / Next + full-width bottom action dock
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(transportToDockGap)
                ) {
                    StudioTransportRow(
                        isPlaying = isPlaying,
                        isBuffering = state.isBuffering,
                        isPortraitVideo = false,
                        onPrevious = state.onPrevious,
                        onPlayPause = state.onPlayPause,
                        onNext = state.onNext,
                        height = transportHeight,
                    )
                    StudioBottomDockRow(
                        isFavorite = isFavorite,
                        isShuffleEnabled = state.isShuffleEnabled,
                        repeatMode = state.repeatMode,
                        isPortraitVideo = false,
                        height = dockHeight,
                        onShuffleToggle = state.onShuffleToggle,
                        onRepeatToggle = state.onRepeatToggle,
                        onBookmarkClick = state.onBookmarkClick,
                        onFavoriteToggle = state.onFavoriteToggle,
                        onPlayOnClick = state.onPlayOnClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioPortraitVideoMiniControls(
    visible: Boolean,
    enterPip: (() -> Unit)?,
    onExitPortraitVideo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (enterPip != null) {
                Surface(
                    onClick = enterPip,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.28f),
                    contentColor = Color.White,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.cd_pip_mode),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            Surface(
                onClick = onExitPortraitVideo,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.28f),
                contentColor = Color.White,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.cd_exit_portrait_video),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlternatePlayerHeader(
    queueName: String,
    currentQueueSourceType: QueueSourceType,
    currentQueueIsLocked: Boolean,
    syncedVideoEnabled: Boolean,
    isSyncedVideoActive: Boolean,
    isPortraitFullBleedVideo: Boolean,
    enterPip: (() -> Unit)?,
    centerSubtitle: Boolean,
    showVideoButton: Boolean = true,
    showMoreButton: Boolean = true,
    transparentControls: Boolean = false,
    onCollapse: () -> Unit,
    onQueuePillClick: () -> Unit,
    onVideoClick: () -> Unit,
    onExitPortraitVideo: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val scheme = LocalMaterialTheme.current
    val tint = scheme.onPrimaryContainer
    val pillBg = when {
        transparentControls -> Color.Transparent
        isPortraitFullBleedVideo -> Color.Black.copy(alpha = 0.22f)
        else -> tint.copy(alpha = 0.12f)
    }
    val actionIconBg = when {
        transparentControls -> Color.Transparent
        else -> Color.Black.copy(alpha = 0.22f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCollapse, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.presentation_batch_g_player_cd_collapse),
                tint = tint,
                modifier = Modifier.size(28.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = if (centerSubtitle) Alignment.CenterHorizontally else Alignment.Start
        ) {
            if (centerSubtitle) {
                Text(
                    text = stringResource(R.string.player_now_playing_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = 0.75f),
                    maxLines = 1
                )
            }
            if (queueName.isNotBlank()) {
                Surface(
                    onClick = onQueuePillClick,
                    shape = CircleShape,
                    color = pillBg,
                    modifier = Modifier.widthIn(max = 190.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = currentQueueSourceType.sourceIcon(),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(13.dp)
                        )
                        if (currentQueueIsLocked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.cd_queue_locked),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = queueName,
                            style = MaterialTheme.typography.labelMedium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isPortraitFullBleedVideo && enterPip != null) {
                Surface(
                    onClick = enterPip,
                    shape = CircleShape,
                    color = actionIconBg,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.cd_pip_mode),
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (isPortraitFullBleedVideo) {
                Surface(
                    onClick = onExitPortraitVideo,
                    shape = CircleShape,
                    color = actionIconBg,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = stringResource(R.string.cd_exit_portrait_video),
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else if (showVideoButton && syncedVideoEnabled) {
                Surface(
                    onClick = onVideoClick,
                    shape = CircleShape,
                    color = if (isSyncedVideoActive) scheme.primary else tint.copy(alpha = 0.12f),
                    contentColor = if (isSyncedVideoActive) scheme.onPrimary else tint,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SmartDisplay,
                            contentDescription = stringResource(R.string.presentation_batch_g_player_cd_video),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
            if (showMoreButton) {
                IconButton(onClick = onMoreClick, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlternateMetadataRow(
    song: Song,
    artistsText: String,
    isFavorite: Boolean,
    compact: Boolean,
    expansionFractionProvider: () -> Float,
    onArtistClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
) {
    val scheme = LocalMaterialTheme.current
    val onContainer = scheme.onPrimaryContainer
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AutoScrollingTextOnDemand(
                text = song.title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 20.sp else 24.sp
                ),
                gradientEdgeColor = Color.Transparent,
                expansionFractionProvider = expansionFractionProvider,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onArtistClick)
            ) {
                AutoScrollingTextOnDemand(
                    text = artistsText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = onContainer.copy(alpha = 0.8f),
                        fontSize = if (compact) 14.sp else 16.sp
                    ),
                    gradientEdgeColor = Color.Transparent,
                    expansionFractionProvider = expansionFractionProvider,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            onClick = onBookmarkClick,
            shape = CircleShape,
            color = onContainer.copy(alpha = 0.12f),
            contentColor = onContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = stringResource(R.string.cd_add_bookmark),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            onClick = onFavoriteToggle,
            shape = CircleShape,
            color = if (isFavorite) scheme.primary else onContainer.copy(alpha = 0.12f),
            contentColor = if (isFavorite) scheme.onPrimary else onContainer,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_favorite),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun KineticArtworkStage(
    state: NowPlayingAlternateLayoutState,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    if (state.isSyncedVideoActive) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            state.albumCoverSection(Modifier)
        }
        return
    }
    val scheme = LocalMaterialTheme.current
    val shapeColor = scheme.secondaryContainer
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                val start = rotation.value % 360f
                rotation.snapTo(start)
                rotation.animateTo(start + 360f, tween(durationMillis = 24_000, easing = LinearEasing))
            }
        } else {
            rotation.animateTo(
                rotation.value + 8f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow)
            )
        }
    }
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.96f,
        animationSpec = tween(420),
        label = "kineticArtScale"
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation.value }
        ) {
            drawPath(cookiePath(size.width, size.height), shapeColor)
        }
        Box(
            modifier = Modifier
                .fillMaxSize(0.8f)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                    shape = RoundedCornerShape(26.dp)
                    clip = true
                },
            contentAlignment = Alignment.Center
        ) {
            state.albumCoverSection(Modifier)
        }
    }
}

private const val KINETIC_LOBES = 9

private fun cookiePath(width: Float, height: Float): Path {
    val center = Offset(width / 2f, height / 2f)
    val outer = min(width, height) / 2f
    val amplitude = outer * 0.055f
    val base = outer - amplitude
    val path = Path()
    val steps = 360
    for (i in 0..steps) {
        val angle = (i.toFloat() / steps) * 2f * PI.toFloat()
        val r = base + amplitude * cos(KINETIC_LOBES * angle)
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
private fun KineticTitleRow(
    song: Song,
    artistsText: String,
    isFavorite: Boolean,
    compact: Boolean,
    expansionFractionProvider: () -> Float,
    onArtistClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
) {
    val scheme = LocalMaterialTheme.current
    val onContainer = scheme.onPrimaryContainer
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AutoScrollingTextOnDemand(
                text = song.title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Normal,
                    fontSize = if (compact) 22.sp else 27.sp
                ),
                gradientEdgeColor = Color.Transparent,
                expansionFractionProvider = expansionFractionProvider,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onArtistClick)
            ) {
                AutoScrollingTextOnDemand(
                    text = artistsText,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = onContainer.copy(alpha = 0.85f),
                        fontSize = if (compact) 14.sp else 16.sp
                    ),
                    gradientEdgeColor = Color.Transparent,
                    expansionFractionProvider = expansionFractionProvider,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            onClick = onBookmarkClick,
            shape = CircleShape,
            color = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            modifier = Modifier.size(if (compact) 40.dp else 44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = stringResource(R.string.cd_add_bookmark),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val likeContainer by animateColorAsState(
            if (isFavorite) scheme.primary else scheme.secondaryContainer,
            label = "kineticLikeBg"
        )
        val likeContent by animateColorAsState(
            if (isFavorite) scheme.onPrimary else scheme.onSecondaryContainer,
            label = "kineticLikeFg"
        )
        val likeScale by animateFloatAsState(
            targetValue = if (isFavorite) 1f else 0.94f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "kineticLikeScale"
        )
        Surface(
            onClick = onFavoriteToggle,
            shape = CircleShape,
            color = likeContainer,
            modifier = Modifier
                .size(if (compact) 46.dp else 52.dp)
                .graphicsLayer {
                    scaleX = likeScale
                    scaleY = likeScale
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = likeContent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun KineticTransportRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    height: Dp,
    isPortraitVideo: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val scheme = LocalMaterialTheme.current
    val sideContainer = if (isPortraitVideo) Color.White.copy(alpha = 0.16f) else scheme.secondaryContainer
    val sideContent = if (isPortraitVideo) Color.White else scheme.primary
    val mainContainer = if (isPortraitVideo) Color.White.copy(alpha = 0.28f) else scheme.primary
    val mainContent = if (isPortraitVideo) Color.White else scheme.onPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StudioPillPressButton(
            onClick = onPrevious,
            container = sideContainer,
            shape = RoundedCornerShape(percent = 50),
            modifier = Modifier
                .weight(0.8f)
                .fillMaxHeight()
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_skip_previous_filled_24),
                contentDescription = stringResource(R.string.previous_track),
                tint = sideContent,
                modifier = Modifier.size(30.dp)
            )
        }
        StudioPillPressButton(
            onClick = onPlayPause,
            container = mainContainer,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .weight(1.45f)
                .fillMaxHeight()
        ) {
            if (isBuffering && !isPlaying) {
                CircularProgressIndicator(
                    color = mainContent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(26.dp)
                )
            } else {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.rounded_pause_filled_24
                        else R.drawable.rounded_play_arrow_filled_24
                    ),
                    contentDescription = if (isPlaying) {
                        stringResource(R.string.cd_pause)
                    } else {
                        stringResource(R.string.cd_play)
                    },
                    tint = mainContent,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        StudioPillPressButton(
            onClick = onNext,
            container = sideContainer,
            shape = RoundedCornerShape(percent = 50),
            modifier = Modifier
                .weight(0.8f)
                .fillMaxHeight()
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_skip_next_filled_24),
                contentDescription = stringResource(R.string.cd_next_step),
                tint = sideContent,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun KineticBottomToolbar(
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    syncedVideoEnabled: Boolean,
    isSyncedVideoActive: Boolean,
    isPortraitVideo: Boolean,
    height: Dp,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onLyricsClick: () -> Unit,
    onVideoClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    onShowQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = LocalMaterialTheme.current
    val pillContainer = if (isPortraitVideo) Color.White.copy(alpha = 0.18f) else scheme.primary
    val pillContent = if (isPortraitVideo) Color.White else scheme.onPrimary

    Surface(
        color = pillContainer,
        contentColor = pillContent,
        shape = CircleShape,
        modifier = modifier.height(height)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KineticPillIconItem(
                description = stringResource(R.string.presentation_batch_e_cd_toggle_shuffle),
                painter = R.drawable.rounded_shuffle_24,
                selected = isShuffleEnabled,
                pillContainer = pillContainer,
                pillContent = pillContent,
                onClick = onShuffleToggle,
            )
            KineticPillIconItem(
                description = stringResource(R.string.presentation_batch_e_cd_toggle_repeat),
                painter = if (repeatMode == Player.REPEAT_MODE_ONE) {
                    R.drawable.rounded_repeat_one_24
                } else {
                    R.drawable.rounded_repeat_24
                },
                selected = repeatMode != Player.REPEAT_MODE_OFF,
                pillContainer = pillContainer,
                pillContent = pillContent,
                onClick = onRepeatToggle,
            )
            KineticPillIconItem(
                description = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                painter = R.drawable.rounded_lyrics_24,
                selected = false,
                pillContainer = pillContainer,
                pillContent = pillContent,
                onClick = onLyricsClick,
            )
            if (syncedVideoEnabled) {
                KineticPillIconItem(
                    description = stringResource(R.string.presentation_batch_g_player_cd_video),
                    vector = Icons.Filled.SmartDisplay,
                    selected = isSyncedVideoActive,
                    pillContainer = pillContainer,
                    pillContent = pillContent,
                    onClick = onVideoClick,
                )
            } else {
                KineticPillIconItem(
                    description = stringResource(R.string.cd_add_to_playlist),
                    vector = Icons.Rounded.Add,
                    selected = false,
                    pillContainer = pillContainer,
                    pillContent = pillContent,
                    onClick = onAddToPlaylistClick,
                )
            }
            KineticPillIconItem(
                description = stringResource(R.string.presentation_batch_g_player_cd_queue),
                painter = R.drawable.rounded_queue_music_24,
                selected = false,
                pillContainer = pillContainer,
                pillContent = pillContent,
                onClick = onShowQueue,
            )
        }
    }
}

@Composable
private fun KineticPillIconItem(
    description: String,
    onClick: () -> Unit,
    painter: Int? = null,
    vector: ImageVector? = null,
    selected: Boolean,
    pillContainer: Color,
    pillContent: Color,
) {
    val bg by animateColorAsState(
        if (selected) pillContent else Color.Transparent,
        label = "kineticPillBg"
    )
    val tint by animateColorAsState(
        if (selected) pillContainer else pillContent,
        label = "kineticPillTint"
    )
    Box(
        modifier = Modifier
            .size(width = 50.dp, height = 38.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (vector != null) {
            Icon(vector, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
        } else if (painter != null) {
            Icon(painterResource(painter), contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun StudioMetadataAndMediaRow(
    state: NowPlayingAlternateLayoutState,
    compact: Boolean
) {
    val scheme = LocalMaterialTheme.current
    val onContainer = scheme.onPrimaryContainer
    val btnBg = if (state.isPortraitFullBleedVideo) {
        Color.White.copy(alpha = 0.16f)
    } else {
        onContainer.copy(alpha = 0.12f)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AutoScrollingTextOnDemand(
                text = state.song.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 19.sp else 23.sp
                ),
                gradientEdgeColor = Color.Transparent,
                expansionFractionProvider = state.expansionFractionProvider,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = state.onArtistClick)
            ) {
                AutoScrollingTextOnDemand(
                    text = state.artistsText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = onContainer.copy(alpha = 0.78f),
                        fontSize = if (compact) 13.sp else 15.sp
                    ),
                    gradientEdgeColor = Color.Transparent,
                    expansionFractionProvider = state.expansionFractionProvider,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.syncedVideoEnabled) {
                Surface(
                    onClick = state.onVideoClick,
                    shape = RoundedCornerShape(14.dp),
                    color = if (state.isSyncedVideoActive) scheme.primary else btnBg,
                    contentColor = if (state.isSyncedVideoActive) scheme.onPrimary else onContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SmartDisplay,
                            contentDescription = stringResource(R.string.presentation_batch_g_player_cd_video),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Surface(
                onClick = state.onLyricsClick,
                shape = RoundedCornerShape(14.dp),
                color = btnBg,
                contentColor = onContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_lyrics_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioQueueAndInfoRow(
    queueName: String,
    queueSourceType: QueueSourceType,
    isQueueLocked: Boolean,
    isPortraitVideo: Boolean,
    onShowQueue: () -> Unit,
    onLongClickSavedQueues: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalMaterialTheme.current
    val onContainer = scheme.onPrimaryContainer
    val pillBg = if (isPortraitVideo) Color.White.copy(alpha = 0.16f) else onContainer.copy(alpha = 0.12f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StudioExpandableQueueButton(
            queueName = queueName,
            queueSourceType = queueSourceType,
            isQueueLocked = isQueueLocked,
            onShowQueue = onShowQueue,
            onLongClickSavedQueues = onLongClickSavedQueues,
        )
        Surface(
            onClick = onInfoClick,
            shape = CircleShape,
            color = pillBg,
            contentColor = onContainer,
            modifier = Modifier.size(34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.cd_more_options),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioExpandableQueueButton(
    queueName: String,
    queueSourceType: QueueSourceType,
    isQueueLocked: Boolean,
    onShowQueue: () -> Unit,
    onLongClickSavedQueues: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = LocalMaterialTheme.current
    val onContainer = scheme.onPrimaryContainer
    val label = queueName.ifBlank { stringResource(R.string.player_studio_play_queue_fallback) }

    Surface(
        shape = CircleShape,
        color = onContainer.copy(alpha = 0.12f),
        contentColor = onContainer,
        modifier = modifier
            .widthIn(max = 220.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = onShowQueue,
                onLongClick = onLongClickSavedQueues
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = queueSourceType.sourceIcon(),
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            if (isQueueLocked) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.cd_queue_locked),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StudioTransportRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    isPortraitVideo: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    height: Dp,
) {
    val scheme = LocalMaterialTheme.current
    val sideContainer = if (isPortraitVideo) Color.White.copy(alpha = 0.16f) else scheme.secondaryContainer
    val sideContent = if (isPortraitVideo) Color.White else scheme.onSecondaryContainer
    val centerContainer = if (isPortraitVideo) Color.White.copy(alpha = 0.28f) else scheme.primary
    val centerContent = if (isPortraitVideo) Color.White else scheme.onPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StudioPillPressButton(
            onClick = onPrevious,
            container = sideContainer,
            shape = CircleShape,
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_skip_previous_filled_24),
                contentDescription = stringResource(R.string.previous_track),
                tint = sideContent,
                modifier = Modifier.size(32.dp)
            )
        }
        StudioPillPressButton(
            onClick = onPlayPause,
            container = centerContainer,
            shape = CircleShape,
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight()
        ) {
            if (isBuffering && !isPlaying) {
                CircularProgressIndicator(
                    color = centerContent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp)
                )
            } else {
                Icon(
                    painter = painterResource(
                        if (isPlaying) R.drawable.rounded_pause_filled_24
                        else R.drawable.rounded_play_arrow_filled_24
                    ),
                    contentDescription = if (isPlaying) {
                        stringResource(R.string.cd_pause)
                    } else {
                        stringResource(R.string.cd_play)
                    },
                    tint = centerContent,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        StudioPillPressButton(
            onClick = onNext,
            container = sideContainer,
            shape = CircleShape,
            modifier = Modifier
                .weight(0.9f)
                .fillMaxHeight()
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_skip_next_filled_24),
                contentDescription = stringResource(R.string.cd_next_step),
                tint = sideContent,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
private fun StudioBottomDockRow(
    isFavorite: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    isPortraitVideo: Boolean,
    height: Dp = 54.dp,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onBookmarkClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onPlayOnClick: () -> Unit,
) {
    val scheme = LocalMaterialTheme.current
    val onContainer = scheme.onPrimaryContainer
    val capsuleBg = if (isPortraitVideo) {
        Color.White.copy(alpha = 0.16f)
    } else {
        onContainer.copy(alpha = 0.13f)
    }
    val activeBg = if (isPortraitVideo) Color.White.copy(alpha = 0.28f) else scheme.primary
    val activeFg = if (isPortraitVideo) Color.White else scheme.onPrimary

    Surface(
        shape = CircleShape,
        color = capsuleBg,
        contentColor = onContainer,
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioDockIconButton(
                selected = isShuffleEnabled,
                activeBg = activeBg,
                activeFg = activeFg,
                inactiveFg = onContainer,
                contentDescription = stringResource(R.string.presentation_batch_e_cd_toggle_shuffle),
                painter = R.drawable.rounded_shuffle_24,
                onClick = onShuffleToggle,
            )
            StudioDockIconButton(
                selected = repeatMode != Player.REPEAT_MODE_OFF,
                activeBg = activeBg,
                activeFg = activeFg,
                inactiveFg = onContainer,
                contentDescription = stringResource(R.string.presentation_batch_e_cd_toggle_repeat),
                painter = if (repeatMode == Player.REPEAT_MODE_ONE) {
                    R.drawable.rounded_repeat_one_24
                } else {
                    R.drawable.rounded_repeat_24
                },
                onClick = onRepeatToggle,
            )
            StudioDockIconButton(
                selected = false,
                activeBg = activeBg,
                activeFg = activeFg,
                inactiveFg = onContainer,
                contentDescription = stringResource(R.string.cd_add_bookmark),
                vector = Icons.Rounded.Bookmark,
                onClick = onBookmarkClick,
            )
            StudioDockIconButton(
                selected = isFavorite,
                activeBg = activeBg,
                activeFg = activeFg,
                inactiveFg = onContainer,
                contentDescription = stringResource(R.string.cd_favorite),
                vector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                onClick = onFavoriteToggle,
            )
            StudioDockIconButton(
                selected = false,
                activeBg = activeBg,
                activeFg = activeFg,
                inactiveFg = onContainer,
                contentDescription = stringResource(R.string.player_audio_output_title),
                painter = R.drawable.rounded_speaker_24,
                onClick = onPlayOnClick,
            )
        }
    }
}

@Composable
private fun StudioDockIconButton(
    selected: Boolean,
    activeBg: Color,
    activeFg: Color,
    inactiveFg: Color,
    contentDescription: String,
    painter: Int? = null,
    vector: ImageVector? = null,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        if (selected) activeBg else Color.Transparent,
        label = "studioDockItemBg"
    )
    val fg by animateColorAsState(
        if (selected) activeFg else inactiveFg,
        label = "studioDockItemFg"
    )
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (vector != null) {
            Icon(vector, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(21.dp))
        } else if (painter != null) {
            Icon(painterResource(painter), contentDescription = contentDescription, tint = fg, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun StudioPillPressButton(
    onClick: () -> Unit,
    container: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.93f else 1f,
        animationSpec = tween(120),
        label = "studioTransportScale"
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        interactionSource = interaction,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
