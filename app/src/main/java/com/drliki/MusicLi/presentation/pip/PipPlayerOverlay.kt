package com.drliki.MusicLi.presentation.pip

import android.view.TextureView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.player.resolveMiniLyricsLine
import com.drliki.MusicLi.presentation.video.SyncedVideoClockEffect
import com.drliki.MusicLi.presentation.video.SyncedVideoUiState
import com.drliki.MusicLi.presentation.video.SyncedVideoViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** True while [com.drliki.MusicLi.MainActivity] is actively hosted in Picture-in-Picture mode. */
val LocalIsInPictureInPictureMode = compositionLocalOf { false }

/** Callback to manually enter Picture-in-Picture mode from player or video controls, when supported. */
val LocalEnterPictureInPicture = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun PipPlayerOverlay(
    song: Song,
    syncedVideoViewModel: SyncedVideoViewModel,
    isVideoMode: Boolean,
    showLyrics: Boolean,
    lyrics: Lyrics?,
    lyricsSyncOffsetMs: Int,
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    effectivePlaybackSpeed: Float,
    isRemotePlaybackActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val videoUiState by syncedVideoViewModel.uiState.collectAsStateWithLifecycle()
    val videoAspectRatio by syncedVideoViewModel.videoAspectRatio.collectAsStateWithLifecycle()
    val readyState = videoUiState as? SyncedVideoUiState.Ready
    val showVideoSurface = isVideoMode && readyState != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (showVideoSurface) {
            SyncedVideoClockEffect(
                viewModel = syncedVideoViewModel,
                state = readyState,
                currentPositionProvider = currentPositionProvider,
                isPlayingProvider = isPlayingProvider,
                effectivePlaybackSpeed = effectivePlaybackSpeed,
                isRemotePlaybackActive = isRemotePlaybackActive,
            )

            val player = syncedVideoViewModel.player
            var pipTextureView by remember { mutableStateOf<TextureView?>(null) }

            DisposableEffect(player, readyState.bundle.videoId, readyState.activeStream.itag) {
                onDispose {
                    pipTextureView?.let { tv ->
                        player.clearVideoTextureView(tv)
                    }
                    pipTextureView = null
                }
            }

            val safeAspect = videoAspectRatio.coerceIn(
                PipParamsHelper.MIN_PIP_ASPECT_RATIO,
                PipParamsHelper.MAX_PIP_ASPECT_RATIO,
            )
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                val containerAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else safeAspect
                val videoModifier = if (containerAspect > safeAspect) {
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(safeAspect)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(safeAspect)
                }
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { tv ->
                            pipTextureView = tv
                            player.setVideoTextureView(tv)
                        }
                    },
                    update = { tv ->
                        pipTextureView = tv
                        player.setVideoTextureView(tv)
                    },
                    modifier = videoModifier,
                )
            }
        } else {
            AsyncImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        val hasSyncedLyrics = showLyrics && !lyrics?.synced.isNullOrEmpty()
        if (hasSyncedLyrics) {
            var tickPositionMs by remember(song.id) { mutableLongStateOf(currentPositionProvider()) }
            val isPlaying = isPlayingProvider()
            LaunchedEffect(song.id, isPlaying) {
                tickPositionMs = currentPositionProvider()
                if (!isPlaying) return@LaunchedEffect
                while (isActive) {
                    delay(120L)
                    tickPositionMs = currentPositionProvider()
                }
            }

            val activeLine = remember(lyrics, tickPositionMs, lyricsSyncOffsetMs, song.duration) {
                resolveMiniLyricsLine(
                    lyrics = lyrics,
                    positionMs = tickPositionMs,
                    syncOffsetMs = lyricsSyncOffsetMs,
                    durationMs = song.duration,
                )
            }

            if (activeLine != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.35f to Color.Black.copy(alpha = 0.45f),
                                1f to Color.Black.copy(alpha = 0.78f),
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = activeLine.lineIndex to activeLine.displayText,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "PipLyricLine",
                    ) { (_, lineText) ->
                        Text(
                            text = lineText,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            style = androidx.compose.ui.text.TextStyle(
                                textDirection = if (activeLine.isRtl) TextDirection.Rtl else TextDirection.Ltr,
                            ),
                        )
                    }
                }
            }
        }
    }
}
