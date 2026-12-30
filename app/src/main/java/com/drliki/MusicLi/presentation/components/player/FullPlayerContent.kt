package com.drliki.MusicLi.presentation.components.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import com.drliki.MusicLi.data.model.Lyrics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Speaker
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.presentation.components.queue.sourceIcon
import androidx.compose.material3.CircularProgressIndicator
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.drliki.MusicLi.data.explore.ExploreDownloadStatus
import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.presentation.viewmodel.AudioBookmarksViewModel
import com.drliki.MusicLi.presentation.viewmodel.ExploreViewModel
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SmartDisplay
import com.drliki.MusicLi.presentation.pip.LocalEnterPictureInPicture
import com.drliki.MusicLi.presentation.pip.LocalIsInPictureInPictureMode
import com.drliki.MusicLi.data.canvas.CanvasArtwork
import com.drliki.MusicLi.presentation.canvas.CanvasArtworkOverlay
import com.drliki.MusicLi.presentation.viewmodel.CanvasArtworkViewModel
import com.drliki.MusicLi.presentation.video.SyncedVideoViewModel
import com.drliki.MusicLi.presentation.video.SyncedCoverVideoPlayer
import com.drliki.MusicLi.presentation.video.SyncedVideoDialog
import com.drliki.MusicLi.presentation.video.VideoCandidatePickerDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.AlbumArtQuality
import com.drliki.MusicLi.data.preferences.CarouselStyle
import com.drliki.MusicLi.data.preferences.FullPlayerLoadingTweaks
import com.drliki.MusicLi.data.preferences.NowPlayingLayout
import com.drliki.MusicLi.presentation.components.PlaylistBottomSheet
import com.drliki.MusicLi.presentation.viewmodel.PlaylistViewModel
import com.drliki.MusicLi.presentation.components.AlbumCarouselSection
import com.drliki.MusicLi.presentation.components.AutoScrollingTextOnDemand
import com.drliki.MusicLi.presentation.components.LocalMaterialTheme
import com.drliki.MusicLi.presentation.components.LyricsSheet
import com.drliki.MusicLi.presentation.components.scoped.rememberSmoothProgress
import com.drliki.MusicLi.presentation.components.subcomps.FetchLyricsDialog
import com.drliki.MusicLi.presentation.viewmodel.LyricsSearchUiState
import com.drliki.MusicLi.presentation.viewmodel.MixPlaybackViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlayerSheetState
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.ui.theme.RoundedSans
import com.drliki.MusicLi.utils.AudioMetaUtils.mimeTypeToFormat
import com.drliki.MusicLi.utils.LyricsImportFailureReason
import com.drliki.MusicLi.utils.LyricsImportSecurity
import com.drliki.MusicLi.utils.LyricsImportValidationResult
import com.drliki.MusicLi.utils.ValidatedLyricsImport
import com.drliki.MusicLi.utils.formatDuration
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import timber.log.Timber
import java.util.Locale
import kotlin.math.roundToLong
import com.drliki.MusicLi.presentation.components.WavySliderExpressive
import com.drliki.MusicLi.presentation.components.ToggleSegmentButton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.drliki.MusicLi.presentation.components.rememberModalSheetState

private const val SKIP_COMMAND_GUARD_MS = 96L

private enum class SkipDirection { PREVIOUS, NEXT }

private suspend fun validateLyricsImport(
    context: Context,
    uri: Uri
): LyricsImportValidationResult = withContext(Dispatchers.IO) {
    val contentResolver = context.contentResolver

    var fileName = ""
    var fileSize: Long? = null
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            fileName = if (nameIndex != -1) cursor.getString(nameIndex) else ""
            fileSize = if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                cursor.getLong(sizeIndex)
            } else {
                null
            }
        }
    }

    contentResolver.openInputStream(uri)?.use { inputStream ->
        LyricsImportSecurity.validateImportedLyricsFile(
            fileName = fileName,
            mimeType = contentResolver.getType(uri),
            inputStream = inputStream,
            reportedSizeBytes = fileSize
        )
    } ?: LyricsImportValidationResult.Invalid(LyricsImportFailureReason.EMPTY_CONTENT)
}

enum class FoldableRightPane {
    QUEUE,
    LYRICS
}

@androidx.annotation.OptIn(UnstableApi::class)
@SuppressLint("StateFlowValueCalledInComposition")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullPlayerContent(
    currentSong: Song?,
    currentPlaybackQueue: ImmutableList<Song>,
    currentQueueSourceName: String,
    currentMediaItemIndex: Int = -1,
    isShuffleEnabled: Boolean,
    shuffleTransitionInProgress: Boolean,
    repeatMode: Int,
    allowRealtimeUpdates: Boolean = true,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    carouselStyle: String,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean = false,
    playerViewModel: PlayerViewModel,
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    isFavoriteProvider: () -> Boolean,
    repeatModeProvider: () -> Int,
    isShuffleEnabledProvider: () -> Boolean,
    totalDurationProvider: () -> Long,
    lyricsProvider: () -> Lyrics? = { null }, 
    isOutputConnecting: Boolean = false,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onCollapse: () -> Unit,
    onShowQueueClicked: () -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onSongInfoClick: (Song) -> Unit = {},
    onEqualizerClick: () -> Unit = {}
) {
    var retainedSong by remember { mutableStateOf(currentSong) }
    LaunchedEffect(currentSong?.id) {
        if (currentSong != null) {
            retainedSong = currentSong
        }
    }

    val song = currentSong ?: retainedSong ?: return
    var foldableRightPane by rememberSaveable { mutableStateOf<FoldableRightPane?>(null) }
    var showSongInfoBottomSheet by rememberSaveable { mutableStateOf(false) }
    var showLyricsSheet by rememberSaveable { mutableStateOf(false) }
    var showArtistPicker by rememberSaveable { mutableStateOf(false) }
    var showSaveBookmarkDialog by rememberSaveable { mutableStateOf(false) }
    var showAudioOutputSheet by rememberSaveable { mutableStateOf(false) }
    var showAudioDetailsDialog by rememberSaveable { mutableStateOf(false) }
    var showPlaylistPickerSheet by rememberSaveable { mutableStateOf(false) }
    val nowPlayingLayout by playerViewModel.nowPlayingLayout.collectAsStateWithLifecycle()
    val fullscreenPlayerEnabled by playerViewModel.fullscreenPlayerEnabled.collectAsStateWithLifecycle()
    val playlistViewModel: PlaylistViewModel = hiltViewModel()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val bookmarksViewModel: AudioBookmarksViewModel = hiltViewModel()
    val syncedVideoViewModel: SyncedVideoViewModel = hiltViewModel()
    val canvasArtworkViewModel: CanvasArtworkViewModel = hiltViewModel()
    val animatedArtworkEnabled by canvasArtworkViewModel.animatedArtworkEnabled.collectAsStateWithLifecycle()
    val canvasCellularAllowed by canvasArtworkViewModel.cellularAllowed.collectAsStateWithLifecycle()
    val currentCanvasArtwork by canvasArtworkViewModel.currentCanvas.collectAsStateWithLifecycle()
    val exploreViewModel: ExploreViewModel = hiltViewModel()
    val exploreDownloads by exploreViewModel.downloads.collectAsStateWithLifecycle()
    val exploreDownloadedIds by exploreViewModel.downloadedSongIds.collectAsStateWithLifecycle()
    val exploreSaavnId = song.saavnId
    val isExploreStreamSong = song.isExploreStream
    val activeExploreDownload = exploreSaavnId?.let { id ->
        exploreDownloads.firstOrNull { it.song.id == id }
    }
    val isExploreDownloading = activeExploreDownload?.status == ExploreDownloadStatus.QUEUED ||
        activeExploreDownload?.status == ExploreDownloadStatus.DOWNLOADING
    val isExploreDownloaded = exploreSaavnId != null && (
        exploreSaavnId in exploreDownloadedIds ||
            activeExploreDownload?.status == ExploreDownloadStatus.COMPLETED
    )
    val isSyncedVideoActive by syncedVideoViewModel.isVideoActive.collectAsStateWithLifecycle()
    val isVideoFullscreen by syncedVideoViewModel.isFullscreen.collectAsStateWithLifecycle()
    val isPortraitBackground by syncedVideoViewModel.isPortraitBackground.collectAsStateWithLifecycle()
    val videoAspectRatio by syncedVideoViewModel.videoAspectRatio.collectAsStateWithLifecycle()
    val syncedVideoEnabled by playerViewModel.syncedVideoEnabled.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val effectivePlaybackSpeed by playerViewModel.effectivePlaybackSpeed.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    val isInPip = LocalIsInPictureInPictureMode.current
    val enterPip = LocalEnterPictureInPicture.current
    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isLifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val isSheetVisibleForVideo by remember(currentSheetState) {
        derivedStateOf {
            currentSheetState == PlayerSheetState.EXPANDED && expansionFractionProvider() > 0.05f
        }
    }
    val isVideoHostVisible = syncedVideoEnabled && (
        (isSheetVisibleForVideo && isLifecycleStarted) ||
            isVideoFullscreen ||
            (isLifecycleStarted && isInPip && isSyncedVideoActive)
        )
    val shouldShowCanvasArtwork = animatedArtworkEnabled &&
        !isSyncedVideoActive &&
        !isInPip &&
        isLifecycleStarted &&
        isSheetVisibleForVideo

    LaunchedEffect(
        song.id,
        song.title,
        song.displayArtist,
        song.album,
        shouldShowCanvasArtwork,
        canvasCellularAllowed,
    ) {
        canvasArtworkViewModel.resolveForTrack(
            trackId = song.id,
            title = song.title,
            artist = song.displayArtist,
            album = song.album,
            enabled = shouldShowCanvasArtwork,
            allowCellular = canvasCellularAllowed,
        )
    }

    LaunchedEffect(isVideoHostVisible) {
        syncedVideoViewModel.setHostVisibility(isVideoHostVisible)
    }

    LaunchedEffect(syncedVideoEnabled) {
        if (!syncedVideoEnabled) {
            syncedVideoViewModel.setVideoActive(false)
        }
    }

    LaunchedEffect(song.id, isSyncedVideoActive, syncedVideoEnabled, isVideoHostVisible) {
        if (syncedVideoEnabled && isSyncedVideoActive && isVideoHostVisible) {
            syncedVideoViewModel.loadVideo(
                song.title,
                song.displayArtist,
                song.genre,
                song.duration,
                initialPositionMs = currentPositionProvider(),
            )
        }
    }

    val onVideoClick = {
        val nextActive = !isSyncedVideoActive
        syncedVideoViewModel.setVideoActive(nextActive)
        if (nextActive) {
            if (nowPlayingLayout == NowPlayingLayout.EXPRESSIVE) {
                syncedVideoViewModel.setPortraitBackground(true)
            }
            syncedVideoViewModel.loadVideo(
                song.title,
                song.displayArtist,
                song.genre,
                song.duration,
                initialPositionMs = currentPositionProvider(),
            )
        }
    }
    
    val lyricsSearchUiState by playerViewModel.lyricsSearchUiState.collectAsStateWithLifecycle()
    val queueBadgeSlice by remember(playerViewModel) {
        playerViewModel.playerUiState
            .map { Triple(it.currentQueueSourceType, it.currentQueueIsPinned, it.currentQueueIsLocked) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = Triple(QueueSourceType.LIBRARY, false, false))
    val currentQueueSourceType = queueBadgeSlice.first
    val currentQueueIsLocked = queueBadgeSlice.third

    val fullPlayerSlice by playerViewModel.fullPlayerSlice.collectAsStateWithLifecycle()
    val currentSongArtists = fullPlayerSlice.currentSongArtists
    val lyricsSyncOffset = fullPlayerSlice.lyricsSyncOffset
    val albumArtQuality = fullPlayerSlice.albumArtQuality
    val playbackAudioMetadata = fullPlayerSlice.audioMetadata
    val showPlayerFileInfo = fullPlayerSlice.showPlayerFileInfo
    val immersiveLyricsEnabled = fullPlayerSlice.immersiveLyricsEnabled
    val immersiveLyricsTimeout = fullPlayerSlice.immersiveLyricsTimeout
    val isImmersiveTemporarilyDisabled = fullPlayerSlice.isImmersiveTemporarilyDisabled
    val nowPlayingMiniLyricsEnabled = fullPlayerSlice.nowPlayingMiniLyricsEnabled
    val isExternalOutputActive = false
    val isBluetoothEnabled = fullPlayerSlice.isBluetoothEnabled
    val bluetoothName = fullPlayerSlice.bluetoothName
    val isRemotePlaybackActive by playerViewModel.isRemotePlaybackActive.collectAsStateWithLifecycle()
    val isCastConnecting by playerViewModel.isCastConnecting.collectAsStateWithLifecycle()
    val selectedCastRouteName by playerViewModel.selectedCastRouteName.collectAsStateWithLifecycle()
    val navigationBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val queueGestureBottomExclusion = maxOf(20.dp, navigationBarBottomInset + 8.dp)
    val queueGestureBottomExclusionPx = with(LocalDensity.current) {
        queueGestureBottomExclusion.toPx()
    }

    var showFetchLyricsDialog by rememberSaveable { mutableStateOf(false) }
    var totalDrag by remember { mutableStateOf(0f) }

    val context = LocalContext.current
    val fileImportScope = rememberCoroutineScope()
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            uri?.let {
                fileImportScope.launch {
                    try {
                        val validation = validateLyricsImport(context, it)
                        val validatedImport: ValidatedLyricsImport = when (validation) {
                            is LyricsImportValidationResult.Valid -> validation.value
                            is LyricsImportValidationResult.Invalid -> {
                                playerViewModel.sendToast(
                                    LyricsImportSecurity.messageFor(validation.reason)
                                )
                                return@launch
                            }
                        }

                        val currentSongId = currentSong?.id?.takeIf { it.isNotBlank() }
                        if (currentSongId == null) {
                            playerViewModel.sendToast("No song selected for lyrics import.")
                            return@launch
                        }

                        playerViewModel.importLyricsFromFile(currentSongId, validatedImport)
                        showFetchLyricsDialog = false
                        showLyricsSheet = true
                    } catch (e: Exception) {
                        Timber.e(e, "Error reading imported lyrics file")
                        playerViewModel.sendToast("Error reading file.")
                    }
                }
            }
        }
    )

    val totalDurationValue = totalDurationProvider()

    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val isMediumOrExpandedWidth =
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val isCompactHeight =
        !windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val canFitTwoPanes = screenWidthDp >= 660.dp

    val isFoldableTwoPane = isMediumOrExpandedWidth && !isCompactHeight && canFitTwoPanes
    val isCompactLandscape = isLandscape && isCompactHeight
    val useTwoPaneLayout = isFoldableTwoPane || isCompactLandscape

    val isPortraitFullBleedVideo =
        syncedVideoEnabled && isSyncedVideoActive && isPortraitBackground && !useTwoPaneLayout

    FullscreenSystemBarsEffect(
        enabled = fullscreenPlayerEnabled &&
            currentSheetState == PlayerSheetState.EXPANDED &&
            !isInPip
    )

    LaunchedEffect(useTwoPaneLayout, syncedVideoEnabled) {
        if (useTwoPaneLayout || !syncedVideoEnabled) {
            syncedVideoViewModel.setPortraitBackground(false)
        }
    }

    val useOverlayColorScheme = isPortraitFullBleedVideo ||
        (nowPlayingLayout == NowPlayingLayout.EXPRESSIVE && !useTwoPaneLayout)
    val baseMaterialTheme = LocalMaterialTheme.current
    val activePlayerColorScheme = remember(baseMaterialTheme, useOverlayColorScheme) {
        if (useOverlayColorScheme) {
            portraitVideoOverlayColorScheme(baseMaterialTheme)
        } else {
            baseMaterialTheme
        }
    }

    val playerOnBaseColor = activePlayerColorScheme.onPrimaryContainer
    val playerAccentColor = activePlayerColorScheme.primary
    val playerOnAccentColor = activePlayerColorScheme.onPrimary
    val transportPlayPauseColors = if (useOverlayColorScheme) {
        TransportButtonColors(
            container = Color.White.copy(alpha = 0.22f),
            content = Color.White
        )
    } else {
        expressivePlayPauseButtonColors(activePlayerColorScheme)
    }
    val transportSkipColors = if (useOverlayColorScheme) {
        TransportButtonColors(
            container = Color.White.copy(alpha = 0.14f),
            content = Color.White
        )
    } else {
        expressiveSkipButtonColors(activePlayerColorScheme)
    }
    val transportSkipButtonColors = TransportButtonColors(
        container = playerAccentColor,
        content = playerOnAccentColor
    )
    val progressActiveColor = playerOnBaseColor

    val placeholderColor = playerOnBaseColor.copy(alpha = 0.1f)
    val placeholderOnColor = playerOnBaseColor.copy(alpha = 0.2f)



    val onLyricsClick = {
        if (isFoldableTwoPane) {
            foldableRightPane = if (foldableRightPane == FoldableRightPane.LYRICS) {
                null
            } else {
                FoldableRightPane.LYRICS
            }
        } else {
            val lyrics = lyricsProvider()
            if (lyrics?.synced.isNullOrEmpty() && lyrics?.plain.isNullOrEmpty()) {
                showFetchLyricsDialog = true
            } else {
                showLyricsSheet = true
            }
        }
    }

    if (showFetchLyricsDialog) {
        MaterialTheme(
            colorScheme = LocalMaterialTheme.current,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            FetchLyricsDialog(
                uiState = lyricsSearchUiState,
                currentSong = song,
                defaultForcePickResults = lyricsProvider() != null || !song.lyrics.isNullOrBlank(),
                onConfirm = { forcePick ->
                    playerViewModel.fetchLyricsForCurrentSong(forcePick)
                },
                onPickResult = { result ->
                    playerViewModel.acceptLyricsSearchResultForCurrentSong(result)
                },
                onManualSearch = { title, artist ->
                    playerViewModel.searchLyricsManually(title, artist)
                },
                onDismiss = {
                    showFetchLyricsDialog = false
                    playerViewModel.resetLyricsSearchState()
                },
                onImport = {
                    filePickerLauncher.launch(com.drliki.MusicLi.utils.LyricsImportSecurity.pickerMimeTypes())
                }
            )
        }
    }

    if (showSaveBookmarkDialog) {
        val bookmarkProgressMs = remember(showSaveBookmarkDialog) { currentPositionProvider() }
        val lyricBookmarkTitle = resolveLyricBookmarkTitle(
            lyrics = lyricsProvider(),
            timestampMs = bookmarkProgressMs,
            lyricsSyncOffsetMs = lyricsSyncOffset
        )
        MaterialTheme(
            colorScheme = LocalMaterialTheme.current,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            AddBookmarkDialog(
                currentProgressMs = bookmarkProgressMs,
                lyricTitle = lyricBookmarkTitle,
                onSave = { title ->
                    bookmarksViewModel.addBookmark(song, title, bookmarkProgressMs)
                    showSaveBookmarkDialog = false
                },
                onDismiss = { showSaveBookmarkDialog = false }
            )
        }
    }

    LaunchedEffect(lyricsSearchUiState) {
        when (val state = lyricsSearchUiState) {
            is LyricsSearchUiState.Success -> {
                if (showFetchLyricsDialog) {
                    showFetchLyricsDialog = false
                    if (!isFoldableTwoPane) {
                        showLyricsSheet = true
                    }
                    playerViewModel.resetLyricsSearchState()
                }
            }
            is LyricsSearchUiState.Error -> {
            }
            else -> Unit
        }
    }

    val onAlbumSongSelected: (Song, Int) -> Unit = { newSong, index ->
        playerViewModel.showAndPlaySong(
            song = newSong,
            contextSongs = currentPlaybackQueue,
            queueName = currentQueueSourceName,
            indexInQueue = index,
            queueDescriptor = playerViewModel.activeQueueDescriptorOrNull(),
        )
    }

    val onSongMetadataQueueClick = {
        showSongInfoBottomSheet = true
        onShowQueueClicked()
    }

    val streamingArtists: ImmutableList<Artist> = remember(isExploreStreamSong, song.id, song.displayArtist) {
        if (!isExploreStreamSong) {
            persistentListOf()
        } else {
            com.drliki.MusicLi.utils.splitStreamingArtistNames(song.displayArtist)
                .mapIndexed { idx, name ->
                    Artist(
                        id = -(idx + 1L),
                        name = name,
                        songCount = 0
                    )
                }
                .toImmutableList()
        }
    }
    val pickerArtists = remember(isExploreStreamSong, currentSongArtists, streamingArtists) {
        if (isExploreStreamSong && currentSongArtists.isEmpty()) streamingArtists else currentSongArtists
    }

    val onSongMetadataArtistClick = {
        if (isExploreStreamSong) {
            if (pickerArtists.size > 1) {
                showArtistPicker = true
            } else {
                val targetName = pickerArtists.firstOrNull()?.name ?: song.displayArtist
                playerViewModel.triggerExploreArtistNavigation(exploreSaavnId, targetName)
            }
        } else {
            val resolvedArtistId = currentSongArtists.firstOrNull { it.id != 0L && it.id != -1L }?.id ?: song.artistId
            if (currentSongArtists.size > 1) {
                showArtistPicker = true
            } else {
                playerViewModel.triggerArtistNavigationFromPlayer(resolvedArtistId)
            }
        }
    }

    var pendingCarouselIndex by remember { mutableStateOf<Int?>(null) }
    val currentQueueIndex = remember(song.id, currentMediaItemIndex, currentPlaybackQueue) {
        resolveQueueIndex(
            queue = currentPlaybackQueue,
            songId = song.id,
            currentMediaItemIndex = currentMediaItemIndex
        )
    }
    val skipRequests = remember {
        MutableSharedFlow<SkipDirection>(
            extraBufferCapacity = 16
        )
    }
    val latestQueue by rememberUpdatedState(currentPlaybackQueue)
    val latestSongId by rememberUpdatedState(song.id)
    val latestCurrentQueueIndex by rememberUpdatedState(currentQueueIndex)
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestIsExternalOutputActive by rememberUpdatedState(isExternalOutputActive)
    val latestCurrentPositionProvider by rememberUpdatedState(currentPositionProvider)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)

    LaunchedEffect(currentQueueIndex, pendingCarouselIndex) {
        if (pendingCarouselIndex == currentQueueIndex) {
            pendingCarouselIndex = null
        }
    }

    LaunchedEffect(pendingCarouselIndex, currentQueueIndex) {
        val targetIndex = pendingCarouselIndex ?: return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        if (pendingCarouselIndex == targetIndex && currentQueueIndex != targetIndex) {
            pendingCarouselIndex = null
        }
    }

    LaunchedEffect(skipRequests) {
        skipRequests.collect { direction ->
            when (direction) {
                SkipDirection.NEXT -> latestOnNext()
                SkipDirection.PREVIOUS -> latestOnPrevious()
            }

            kotlinx.coroutines.delay(SKIP_COMMAND_GUARD_MS)
        }
    }

    fun predictSkipCarouselIndex(direction: SkipDirection): Int? {
        val queueSnapshot = latestQueue
        val baseIndex = pendingCarouselIndex
            ?: latestCurrentQueueIndex
            ?: queueSnapshot.indexOfFirst { it.id == latestSongId }.takeIf { it >= 0 }

        return when (direction) {
            SkipDirection.NEXT -> predictSkipNextCarouselIndex(
                currentIndex = baseIndex,
                queue = queueSnapshot,
                repeatMode = latestRepeatMode,
                isExternalOutputActive = latestIsExternalOutputActive
            )
            SkipDirection.PREVIOUS -> predictSkipPreviousCarouselIndex(
                currentIndex = baseIndex,
                queue = queueSnapshot,
                restartsCurrentTrack = playerViewModel.previousButtonRestartsAt(
                    latestCurrentPositionProvider()
                ),
                repeatMode = latestRepeatMode,
                isExternalOutputActive = latestIsExternalOutputActive
            )
        }
    }

    fun requestSkip(direction: SkipDirection) {
        val predictedTargetIndex = predictSkipCarouselIndex(direction)
        if (skipRequests.tryEmit(direction) && predictedTargetIndex != null) {
            pendingCarouselIndex = predictedTargetIndex
        }
    }

    val onNextWithOptimisticCarousel = {
        requestSkip(SkipDirection.NEXT)
        Unit
    }

    val onPreviousWithOptimisticCarousel = {
        requestSkip(SkipDirection.PREVIOUS)
        Unit
    }

    var showPortraitTopControls by remember(song.id, isPortraitFullBleedVideo) {
        mutableStateOf(true)
    }
    var portraitTopControlsInteractionNonce by remember { mutableStateOf(0) }
    LaunchedEffect(
        isPortraitFullBleedVideo,
        song.id,
        showPortraitTopControls,
        portraitTopControlsInteractionNonce
    ) {
        if (isPortraitFullBleedVideo && showPortraitTopControls) {
            kotlinx.coroutines.delay(2_000L)
            showPortraitTopControls = false
        }
    }

    val albumCoverSection: @Composable (Modifier) -> Unit = { modifier ->
        if (isPortraitFullBleedVideo) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .pointerInput(song.id) {
                        detectTapGestures(
                            onTap = {
                                showPortraitTopControls = !showPortraitTopControls
                                if (showPortraitTopControls) {
                                    portraitTopControlsInteractionNonce++
                                }
                            },
                            onDoubleTap = { offset ->
                                val currentPos = currentPositionProvider()
                                val nextPos = if (offset.x < size.width / 2f) {
                                    (currentPos - 10_000L).coerceAtLeast(0L)
                                } else {
                                    val rawForward = currentPos + 10_000L
                                    if (song.duration > 0L) rawForward.coerceAtMost(song.duration) else rawForward
                                }
                                onSeek(nextPos)
                            }
                        )
                    }
            )
        } else if (syncedVideoEnabled && isSyncedVideoActive) {
            SyncedCoverVideoPlayer(
                viewModel = syncedVideoViewModel,
                trackTitle = song.title,
                trackArtist = song.displayArtist,
                genre = song.genre,
                currentPositionProvider = currentPositionProvider,
                audioDurationMs = song.duration,
                isPlayingProvider = isPlayingProvider,
                onSeekTo = onSeek,
                effectivePlaybackSpeed = effectivePlaybackSpeed,
                isRemotePlaybackActive = isRemotePlaybackActive,
                onEnterPortraitBackground = if (!useTwoPaneLayout) {
                    { syncedVideoViewModel.setPortraitBackground(true) }
                } else {
                    null
                },
                onEnterPip = enterPip,
                modifier = modifier,
            )
        } else {
            FullPlayerAlbumCoverSection(
                song = song,
                currentPlaybackQueue = currentPlaybackQueue,
                currentMediaItemIndex = currentQueueIndex ?: currentMediaItemIndex,
                carouselStyle = carouselStyle,
                loadingTweaks = loadingTweaks,
                isSheetDragGestureActive = isSheetDragGestureActive,
                expansionFractionProvider = expansionFractionProvider,
                currentSheetState = currentSheetState,
                isPlayingProvider = isPlayingProvider,
                playWhenReadyProvider = playWhenReadyProvider,
                placeholderColor = placeholderColor,
                placeholderOnColor = placeholderOnColor,
                albumArtQuality = albumArtQuality,
                fitCarouselToHeight = isCompactLandscape,
                forceFullWidthSquare = nowPlayingLayout == NowPlayingLayout.STUDIO_DOCK &&
                    !isPortraitFullBleedVideo &&
                    !useTwoPaneLayout,
                canvasArtwork = if (shouldShowCanvasArtwork && nowPlayingLayout != NowPlayingLayout.EXPRESSIVE) {
                    currentCanvasArtwork
                } else {
                    null
                },
                requestedScrollIndex = pendingCarouselIndex,
                onSongSelected = onAlbumSongSelected,
                onAlbumClick = { albumSong ->
                    playerViewModel.triggerAlbumNavigationFromPlayer(albumSong.albumId, albumSong.id)
                },
                modifier = modifier
            )
        }
    }

    val playerProgressSection: @Composable () -> Unit = {
        FullPlayerProgressSection(
            song = song,
            playbackMetadataMediaId = playbackAudioMetadata.mediaId,
            playbackMetadataMimeType = playbackAudioMetadata.mimeType,
            playbackMetadataBitrate = playbackAudioMetadata.bitrate,
            playbackMetadataSampleRate = playbackAudioMetadata.sampleRate,
            currentPositionProvider = currentPositionProvider,
            totalDurationValue = totalDurationValue,
            showPlayerFileInfo = showPlayerFileInfo,
            onAudioMetaClick = { showAudioDetailsDialog = true },
            onSeek = onSeek,
            expansionFractionProvider = expansionFractionProvider,
            isPlayingProvider = isPlayingProvider,
            currentSheetState = currentSheetState,
            progressActiveColor = progressActiveColor,
            playerOnBaseColor = playerOnBaseColor,
            allowRealtimeUpdates = allowRealtimeUpdates,
            isSheetDragGestureActive = isSheetDragGestureActive,
            loadingTweaks = loadingTweaks
        )
    }

    val controlsSection: @Composable () -> Unit = {
        FullPlayerControlsSection(
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isPlayingProvider = isPlayingProvider,
            onPrevious = onPreviousWithOptimisticCarousel,
            onPlayPause = onPlayPause,
            onNext = onNextWithOptimisticCarousel,
            transportPlayPauseColors = transportPlayPauseColors,
            transportSkipColors = transportSkipButtonColors,
            isShuffleEnabledProvider = isShuffleEnabledProvider,
            shuffleTransitionInProgress = shuffleTransitionInProgress,
            repeatModeProvider = repeatModeProvider,
            isFavoriteProvider = isFavoriteProvider,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle,
            isExploreStream = isExploreStreamSong,
            isExploreDownloading = isExploreDownloading,
            isExploreDownloaded = isExploreDownloaded,
            onExploreDownloadClick = {
                exploreSaavnId?.let(exploreViewModel::downloadSongBySaavnId)
            },
        )
    }

    val portraitSongMetadataSection: @Composable () -> Unit = {
        FullPlayerSongMetadataSection(
            song = song,
            currentSongArtists = currentSongArtists,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isLandscape = false,
            onLyricsClick = onLyricsClick,
            playerOnBaseColor = playerOnBaseColor,
            playerViewModel = playerViewModel,
            gradientEdgeColor = activePlayerColorScheme.primaryContainer,
            chipColor = playerOnAccentColor.copy(alpha = 0.8f),
            chipContentColor = playerAccentColor,
            onQueueClick = onSongMetadataQueueClick,
            onQueueLongClick = { playerViewModel.openSavedQueuesOrSwitcher() },
            onArtistClick = onSongMetadataArtistClick,
            isPlayingProvider = isPlayingProvider,
            isLyricsActive = isFoldableTwoPane && foldableRightPane == FoldableRightPane.LYRICS,
            showSyncedVideoButton = syncedVideoEnabled,
            isVideoActive = isSyncedVideoActive,
            onClickVideo = onVideoClick
        )
    }

    val landscapeSongMetadataSection: @Composable () -> Unit = {
        FullPlayerSongMetadataSection(
            song = song,
            currentSongArtists = currentSongArtists,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isLandscape = isCompactHeight,
            onLyricsClick = onLyricsClick,
            playerOnBaseColor = playerOnBaseColor,
            playerViewModel = playerViewModel,
            gradientEdgeColor = activePlayerColorScheme.primaryContainer,
            chipColor = playerOnAccentColor.copy(alpha = 0.8f),
            chipContentColor = playerAccentColor,
            onQueueClick = onSongMetadataQueueClick,
            onQueueLongClick = { playerViewModel.openSavedQueuesOrSwitcher() },
            onArtistClick = onSongMetadataArtistClick,
            isPlayingProvider = isPlayingProvider,
            showSyncedVideoButton = syncedVideoEnabled,
            isVideoActive = isSyncedVideoActive,
            onClickVideo = onVideoClick
        )
    }

    val miniLyricsSection: @Composable () -> Unit = {
        NowPlayingMiniLyrics(
            enabled = nowPlayingMiniLyricsEnabled,
            trackKey = song.id,
            lyricsProvider = lyricsProvider,
            positionProvider = currentPositionProvider,
            isPlayingProvider = isPlayingProvider,
            allowRealtimeUpdates = allowRealtimeUpdates && isSheetVisibleForVideo,
            syncOffsetMs = lyricsSyncOffset,
            durationProvider = totalDurationProvider,
            textColor = playerOnBaseColor,
            onOpenFullLyrics = onLyricsClick,
            playbackSpeed = effectivePlaybackSpeed
        )
    }

    CompositionLocalProvider(LocalMaterialTheme provides activePlayerColorScheme) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = Modifier.pointerInput(currentSheetState, queueGestureBottomExclusionPx) {
            val queueDragActivationThresholdPx = 4.dp.toPx()
            val quickFlickVelocityThreshold = -520f

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val isFullyExpanded = currentSheetState == PlayerSheetState.EXPANDED && expansionFractionProvider() >= 0.99f

                if (!isFullyExpanded) {
                    return@awaitEachGesture
                }

                val bottomGestureBoundaryY =
                    (size.height.toFloat() - queueGestureBottomExclusionPx).coerceAtLeast(0f)
                if (down.position.y >= bottomGestureBoundaryY) {
                    return@awaitEachGesture
                }

                var dragConsumedByQueue = false
                val velocityTracker = VelocityTracker()
                var totalDrag = 0f
                velocityTracker.addPosition(down.uptimeMillis, down.position)

                drag(down.id) { change ->
                    val dragAmount = change.positionChange().y
                    totalDrag += dragAmount
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val isDraggingUp = totalDrag < -queueDragActivationThresholdPx

                    if (!isFoldableTwoPane && isDraggingUp && !dragConsumedByQueue) {
                        dragConsumedByQueue = true
                        onQueueDragStart()
                    }

                    if (dragConsumedByQueue) {
                        change.consume()
                        onQueueDrag(dragAmount)
                    }
                }

                val velocity = velocityTracker.calculateVelocity().y
                if (dragConsumedByQueue) {
                    onQueueRelease(totalDrag, velocity)
                } else if (
                    totalDrag < -(queueDragActivationThresholdPx * 2f) &&
                    velocity < quickFlickVelocityThreshold
                ) {
                    onQueueRelease(totalDrag, velocity)
                }
            }
        },
        topBar = {
            val useClassicTopBar = isFoldableTwoPane || nowPlayingLayout == NowPlayingLayout.CLASSIC
            AnimatedVisibility(
                visible = useClassicTopBar &&
                    !isCompactHeight &&
                    (!isPortraitFullBleedVideo || showPortraitTopControls),
                enter = fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            initialOffsetY = { -it / 2 },
                            animationSpec = tween(350, easing = FastOutSlowInEasing)
                        ),
                exit = fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                       slideOutVertically(
                           targetOffsetY = { -it / 2 },
                           animationSpec = tween(220, easing = FastOutSlowInEasing)
                       )
            ) {
                TopAppBar(
                    modifier = Modifier.graphicsLayer {
                        val fraction = expansionFractionProvider()
                        val startThreshold = 0f
                        val endThreshold = 1f
                        alpha = ((fraction - startThreshold) / (endThreshold - startThreshold)).coerceIn(0f, 1f)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = LocalMaterialTheme.current.onPrimaryContainer,
                    ),
                    title = {
                        if (!isOutputConnecting) {
                            AnimatedVisibility(visible = (!isExternalOutputActive)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        modifier = Modifier
                                            .padding(start = 6.dp)
                                            .widthIn(max = 200.dp)
                                            .clip(CircleShape)
                                            .clickable { playerViewModel.openSavedQueuesOrSwitcher() },
                                        shape = CircleShape,
                                        color = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.12f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = currentQueueSourceType.sourceIcon(),
                                                contentDescription = null,
                                                tint = LocalMaterialTheme.current.onPrimaryContainer,
                                                modifier = Modifier.size(14.dp)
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
                                                text = currentQueueSourceName.ifBlank {
                                                    stringResource(R.string.setcat_now_playing)
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelLargeEmphasized,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = stringResource(R.string.cd_switch_queue),
                                                tint = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.78f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }

                                    if (currentSong != null && currentSong.contentUriString.startsWith("http")) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Rounded.Cloud,
                                            contentDescription = stringResource(R.string.presentation_batch_g_player_cd_cloud_stream),
                                            tint = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(start = 8.dp).size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(38.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(playerOnAccentColor.copy(alpha = 0.7f))
                                    .clickable(onClick = onCollapse),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_keyboard_arrow_down_24),
                                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_collapse),
                                    tint = playerAccentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        Row(
                            modifier = Modifier
                                .padding(end = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val bluetoothOutputName = bluetoothName?.takeIf { isBluetoothEnabled }
                            val isCasting = isRemotePlaybackActive || isCastConnecting
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isRemotePlaybackActive) {
                                            playerAccentColor.copy(alpha = 0.22f)
                                        } else {
                                            playerOnAccentColor.copy(alpha = 0.7f)
                                        }
                                    )
                                    .clickable { showAudioOutputSheet = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isCasting -> Icons.Rounded.CastConnected
                                        bluetoothOutputName != null -> Icons.Rounded.Bluetooth
                                        else -> Icons.Rounded.Speaker
                                    },
                                    contentDescription = when {
                                        selectedCastRouteName != null -> stringResource(
                                            R.string.player_audio_output_casting_to,
                                            selectedCastRouteName!!
                                        )
                                        isCastConnecting -> stringResource(R.string.player_audio_output_cast_connecting)
                                        bluetoothOutputName != null -> bluetoothOutputName
                                        else -> stringResource(R.string.player_audio_output_title)
                                    },
                                    tint = playerAccentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(playerOnAccentColor.copy(alpha = 0.7f))
                                    .clickable { showSaveBookmarkDialog = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = stringResource(R.string.audio_bookmarks_cd_add),
                                    tint = playerAccentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(playerOnAccentColor.copy(alpha = 0.7f))
                                    .clickable(onClick = onEqualizerClick),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = stringResource(R.string.settings_category_equalizer_title),
                                    tint = playerAccentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isFoldableTwoPane && foldableRightPane == FoldableRightPane.QUEUE) {
                                            playerAccentColor.copy(alpha = 0.9f)
                                        } else {
                                            playerOnAccentColor.copy(alpha = 0.7f)
                                        }
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (isFoldableTwoPane) {
                                                foldableRightPane = if (foldableRightPane == FoldableRightPane.QUEUE) {
                                                    null
                                                } else {
                                                    FoldableRightPane.QUEUE
                                                }
                                            } else {
                                                onShowQueueClicked()
                                            }
                                        },
                                        onLongClick = { playerViewModel.openSavedQueuesOrSwitcher() }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_queue_music_24),
                                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                                    tint = if (isFoldableTwoPane && foldableRightPane == FoldableRightPane.QUEUE) {
                                        playerOnAccentColor
                                    } else {
                                        playerAccentColor
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            val portraitTopActionBg = if (isPortraitFullBleedVideo) {
                                Color.Black.copy(alpha = 0.24f)
                            } else {
                                playerOnAccentColor.copy(alpha = 0.7f)
                            }
                            if (isPortraitFullBleedVideo) {
                                if (enterPip != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(portraitTopActionBg)
                                            .clickable { enterPip() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PictureInPictureAlt,
                                            contentDescription = stringResource(R.string.video_pip_cd),
                                            tint = playerAccentColor,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(portraitTopActionBg)
                                        .clickable { syncedVideoViewModel.setPortraitBackground(false) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FullscreenExit,
                                        contentDescription = stringResource(R.string.video_portrait_collapse_cd),
                                        tint = playerAccentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(portraitTopActionBg)
                                    .clickable { onSongInfoClick(song) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.presentation_batch_b_more_options),
                                    tint = playerAccentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        var contentVisible by remember(useTwoPaneLayout) { mutableStateOf(true) }
        LaunchedEffect(useTwoPaneLayout) { contentVisible = true }
        val contentAlpha by animateFloatAsState(
            targetValue = if (contentVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "orientationAlpha"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha }
        ) {
            if (isFoldableTwoPane) {
                FullPlayerTwoPaneFoldableContent(
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    miniLyricsSection = miniLyricsSection,
                    songMetadataSection = portraitSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection,
                    isRightPaneVisible = foldableRightPane != null,
                    rightPaneContent = { rightPaneModifier ->
                        var lastNonNullPane by remember { mutableStateOf<FoldableRightPane?>(FoldableRightPane.LYRICS) }
                        if (foldableRightPane != null) {
                            lastNonNullPane = foldableRightPane
                        }
                        val currentTargetPane = foldableRightPane ?: lastNonNullPane
                        AnimatedContent(
                            targetState = currentTargetPane,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing))
                                    .togetherWith(
                                        fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing))
                                    )
                            },
                            label = "foldableRightPaneContent"
                        ) { targetPane ->
                            when (targetPane) {
                                FoldableRightPane.QUEUE -> {
                                    EmbeddedQueuePane(
                                        queue = currentPlaybackQueue,
                                        currentQueueSourceName = currentQueueSourceName,
                                        currentSongId = song.id,
                                        currentMediaItemIndex = currentMediaItemIndex,
                                        isPlaying = isPlayingProvider(),
                                        onPlaySong = onAlbumSongSelected,
                                        onRemoveSong = { id, idx -> playerViewModel.removeSongFromQueue(id, idx) },
                                        onReorder = { from, to -> playerViewModel.reorderQueueItem(from, to) },
                                        onSongInfoClick = onSongInfoClick,
                                        onClose = { foldableRightPane = null },
                                        isShuffleOn = isShuffleEnabled,
                                        repeatMode = repeatMode,
                                        onToggleShuffle = onShuffleToggle,
                                        onToggleRepeat = onRepeatToggle,
                                        playerViewModel = playerViewModel,
                                        modifier = rightPaneModifier
                                    )
                                }
                                FoldableRightPane.LYRICS -> {
                                    EmbeddedLyricsPane(
                                        stablePlayerStateFlow = playerViewModel.stablePlayerState,
                                        playbackPositionFlow = playerViewModel.currentPlaybackPosition,
                                        lyricsSyncOffset = lyricsSyncOffset,
                                        onLyricsSyncOffsetChange = { currentSong?.id?.let { songId -> playerViewModel.setLyricsSyncOffset(songId, it) } },
                                        lyricsTextStyle = MaterialTheme.typography.titleLarge,
                                        colorScheme = LocalMaterialTheme.current,
                                        onSeekTo = { playerViewModel.seekTo(it) },
                                        onExpand = { showLyricsSheet = true },
                                        onClose = { foldableRightPane = null },
                                        onSearchLyrics = {
                                            playerViewModel.resetLyricsSearchState()
                                            showFetchLyricsDialog = true
                                        },
                                        onImportLyrics = { filePickerLauncher.launch(com.drliki.MusicLi.utils.LyricsImportSecurity.pickerMimeTypes()) },
                                        onResetLyrics = { playerViewModel.resetLyricsForCurrentSong() },
                                        onSaveLyricsToFile = playerViewModel::saveLyricsToFile,
                                        isShuffleEnabled = isShuffleEnabled,
                                        repeatMode = repeatMode,
                                        isFavoriteProvider = isFavoriteProvider,
                                        onShuffleToggle = onShuffleToggle,
                                        onRepeatToggle = onRepeatToggle,
                                        onFavoriteToggle = onFavoriteToggle,
                                        isPlayerExpanded = currentSheetState == PlayerSheetState.EXPANDED,
                                        effectivePlaybackSpeedOverride = effectivePlaybackSpeed,
                                        modifier = rightPaneModifier
                                    )
                                }
                                null -> Unit
                            }
                        }
                    }
                )
            } else if (nowPlayingLayout != NowPlayingLayout.CLASSIC) {
                val altLayoutState = NowPlayingAlternateLayoutState(
                    song = song,
                    artistsText = song.displayArtist,
                    queueName = currentQueueSourceName,
                    currentQueueSourceType = currentQueueSourceType,
                    currentQueueIsLocked = currentQueueIsLocked,
                    isLandscape = isLandscape,
                    isCompactHeight = isCompactHeight,
                    isPortraitFullBleedVideo = isPortraitFullBleedVideo,
                    showPortraitTopControls = showPortraitTopControls,
                    syncedVideoEnabled = syncedVideoEnabled,
                    isSyncedVideoActive = isSyncedVideoActive,
                    videoAspectRatio = videoAspectRatio,
                    canvasArtwork = currentCanvasArtwork,
                    showCanvasArtwork = shouldShowCanvasArtwork,
                    isBuffering = stablePlayerState.isBuffering,
                    isPlayingProvider = isPlayingProvider,
                    isFavoriteProvider = isFavoriteProvider,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    expansionFractionProvider = expansionFractionProvider,
                    enterPip = enterPip,
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    miniLyricsSection = miniLyricsSection,
                    playerProgressSection = playerProgressSection,
                    onCollapse = onCollapse,
                    onOpenSavedQueues = { playerViewModel.openSavedQueuesOrSwitcher() },
                    onShowQueue = onShowQueueClicked,
                    onVideoClick = onVideoClick,
                    onExitPortraitVideo = { syncedVideoViewModel.setPortraitBackground(false) },
                    onLyricsClick = onLyricsClick,
                    onArtistClick = onSongMetadataArtistClick,
                    onPlayPause = onPlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onShuffleToggle = onShuffleToggle,
                    onRepeatToggle = onRepeatToggle,
                    onFavoriteToggle = onFavoriteToggle,
                    onBookmarkClick = { showSaveBookmarkDialog = true },
                    onPlayOnClick = { showAudioOutputSheet = true },
                    onAddToPlaylistClick = { showPlaylistPickerSheet = true },
                    onSongInfoClick = { onSongInfoClick(song) },
                )
                when (nowPlayingLayout) {
                    NowPlayingLayout.EXPRESSIVE -> ExpressiveFullPlayerLayout(altLayoutState)
                    NowPlayingLayout.KINETIC -> KineticFullPlayerLayout(altLayoutState)
                    NowPlayingLayout.STUDIO_DOCK -> StudioDockFullPlayerLayout(altLayoutState)
                    NowPlayingLayout.CLASSIC -> Unit
                }
            } else if (isCompactLandscape) {
                FullPlayerLandscapeContent(
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    miniLyricsSection = miniLyricsSection,
                    songMetadataSection = landscapeSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection
                )
            } else {
                FullPlayerPortraitContent(
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    miniLyricsSection = miniLyricsSection,
                    songMetadataSection = portraitSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection,
                    isPortraitVideoBackdropActive = isPortraitFullBleedVideo
                )
            }
        }
    }
    }
    AnimatedVisibility(
        visible = showLyricsSheet,
        enter = slideInVertically(
            initialOffsetY = { it / 5 },
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 160)),
        exit = slideOutVertically(
            targetOffsetY = { it / 6 },
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = 120))
    ) {
        val isTranslatingLyrics by playerViewModel.isTranslatingLyrics.collectAsStateWithLifecycle()
        LyricsSheet(
            stablePlayerStateFlow = playerViewModel.stablePlayerState,
            playbackPositionFlow = playerViewModel.currentPlaybackPosition,
            lyricsSearchUiState = lyricsSearchUiState,
            resetLyricsForCurrentSong = {
                showLyricsSheet = false
                playerViewModel.resetLyricsForCurrentSong()
            },
            onSearchLyrics = { forcePick -> playerViewModel.fetchLyricsForCurrentSong(forcePick) },
            onPickResult = { playerViewModel.acceptLyricsSearchResultForCurrentSong(it) },
            onManualSearch = { title, artist -> playerViewModel.searchLyricsManually(title, artist) },
            onImportLyrics = { filePickerLauncher.launch(com.drliki.MusicLi.utils.LyricsImportSecurity.pickerMimeTypes()) },
            onDismissLyricsSearch = { playerViewModel.resetLyricsSearchState() },
            lyricsSyncOffset = lyricsSyncOffset,
            onLyricsSyncOffsetChange = { currentSong?.id?.let { songId -> playerViewModel.setLyricsSyncOffset(songId, it) } },
            lyricsTextStyle = MaterialTheme.typography.titleLarge,
            colorScheme = LocalMaterialTheme.current,
            onBackClick = { showLyricsSheet = false },
            onSaveLyricsToFile = playerViewModel::saveLyricsToFile,
            onSeekTo = { playerViewModel.seekTo(it) },
            onPlayPause = {
                playerViewModel.playPause()
            },
            onNext = onNext,
            onPrev = onPrevious,
            immersiveLyricsEnabled = immersiveLyricsEnabled,
            immersiveLyricsTimeout = immersiveLyricsTimeout,
            isImmersiveTemporarilyDisabled = isImmersiveTemporarilyDisabled,
            onSetImmersiveTemporarilyDisabled = { playerViewModel.setImmersiveTemporarilyDisabled(it) },
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            isFavoriteProvider = isFavoriteProvider,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle,
            isTranslatingLyrics = isTranslatingLyrics,
            onTranslateLyrics = { playerViewModel.translateLyricsForCurrentSong() },
            effectivePlaybackSpeedOverride = effectivePlaybackSpeed,
        )
    }

    val artistPickerSheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    if (showArtistPicker && pickerArtists.isNotEmpty()) {
        PlayerArtistPickerBottomSheet(
            song = song,
            artists = pickerArtists,
            sheetState = artistPickerSheetState,
            onDismiss = { showArtistPicker = false },
            onArtistClick = { artist ->
                if (isExploreStreamSong) {
                    playerViewModel.triggerExploreArtistNavigation(exploreSaavnId, artist.name)
                } else {
                    playerViewModel.triggerArtistNavigationFromPlayer(artist.id)
                }
                showArtistPicker = false
            }
        )
    }

    if (showAudioOutputSheet) {
        AudioOutputBottomSheet(
            sheetState = rememberModalSheetState(skipPartiallyExpanded = true),
            onDismiss = { showAudioOutputSheet = false }
        )
    }

    if (showAudioDetailsDialog) {
        SongAudioDetailsDialog(
            song = song,
            playbackMimeType = playbackAudioMetadata.mimeType.takeIf { playbackAudioMetadata.mediaId == song.id },
            playbackBitrate = playbackAudioMetadata.bitrate.takeIf { playbackAudioMetadata.mediaId == song.id },
            playbackSampleRate = playbackAudioMetadata.sampleRate.takeIf { playbackAudioMetadata.mediaId == song.id },
            hasSyncedLyrics = stablePlayerState.lyrics?.synced?.isNotEmpty() == true,
            hasPlainLyrics = stablePlayerState.lyrics?.plain?.isNotEmpty() == true,
            onDismiss = { showAudioDetailsDialog = false },
            onOpenFullSongInfo = { onSongInfoClick(song) },
        )
    }

    if (syncedVideoEnabled) {
        SyncedVideoDialog(
            viewModel = syncedVideoViewModel,
            trackTitle = song.title,
            trackArtist = song.displayArtist,
            genre = song.genre,
            currentPositionProvider = currentPositionProvider,
            audioDurationMs = song.duration,
            isPlayingProvider = isPlayingProvider,
            onPlayPause = onPlayPause,
            onSeekTo = onSeek,
            effectivePlaybackSpeed = effectivePlaybackSpeed,
            isRemotePlaybackActive = isRemotePlaybackActive,
            onEnterPip = enterPip,
        )

        if (!isVideoFullscreen) {
            VideoCandidatePickerDialog(
                viewModel = syncedVideoViewModel,
                trackTitle = song.title,
                trackArtist = song.displayArtist,
                audioDurationMs = song.duration,
            )
        }
    }

    if (showPlaylistPickerSheet) {
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = persistentListOf(song),
            onDismiss = { showPlaylistPickerSheet = false },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel,
        )
    }
}


@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun FullPlayerAlbumCoverSection(
    song: Song,
    currentPlaybackQueue: ImmutableList<Song>,
    currentMediaItemIndex: Int,
    carouselStyle: String,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    placeholderColor: Color,
    placeholderOnColor: Color,
    albumArtQuality: AlbumArtQuality,
    fitCarouselToHeight: Boolean,
    forceFullWidthSquare: Boolean = false,
    canvasArtwork: CanvasArtwork? = null,
    requestedScrollIndex: Int?,
    onSongSelected: (Song, Int) -> Unit,
    onAlbumClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delayAlbumCarousel
    val shouldApplyPausedScale = !isPlayingProvider() && !playWhenReadyProvider()
    val albumArtScale by animateFloatAsState(
        targetValue = if (shouldApplyPausedScale) 0.95f else 1f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "AlbumArtScale"
    )

    val effectiveCarouselStyle = if (forceFullWidthSquare) CarouselStyle.NO_PEEK else carouselStyle
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (forceFullWidthSquare) 0.dp else 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val pageWidthFraction = when {
            forceFullWidthSquare || currentPlaybackQueue.size == 1 || effectiveCarouselStyle == CarouselStyle.NO_PEEK -> 1f
            effectiveCarouselStyle == CarouselStyle.TWO_PEEK -> 0.6f
            else -> 0.8f
        }
        val baseCarouselHeight = maxWidth * pageWidthFraction
        val carouselHeight = if (maxHeight != Dp.Infinity && maxHeight > 0.dp) {
            minOf(baseCarouselHeight, if (forceFullWidthSquare) maxHeight else maxHeight * 0.85f)
        } else {
            baseCarouselHeight
        }
        val carouselWidth = if (fitCarouselToHeight || carouselHeight < baseCarouselHeight) {
            minOf(maxWidth, carouselHeight / pageWidthFraction)
        } else {
            maxWidth
        }

        DelayedContent(
            shouldDelay = shouldDelay,
            showPlaceholders = loadingTweaks.showPlaceholders,
            applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
            switchOnDragRelease = loadingTweaks.switchOnDragRelease,
            isSheetDragGestureActive = isSheetDragGestureActive,
            sharedBoundsModifier = Modifier.width(carouselWidth).height(carouselHeight),
            expansionFractionProvider = expansionFractionProvider,
            isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
            normalStartThreshold = 0.08f,
            delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
            delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
            placeholder = {
                if (loadingTweaks.transparentPlaceholders) {
                    Box(
                        Modifier
                            .height(carouselHeight)
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = albumArtScale
                                scaleY = albumArtScale
                            }
                    )
                } else {
                    AlbumPlaceholder(
                        height = carouselHeight,
                        color = placeholderColor,
                        onColor = placeholderOnColor,
                        modifier = Modifier.graphicsLayer {
                            scaleX = albumArtScale
                            scaleY = albumArtScale
                        }
                    )
                }
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                AlbumCarouselSection(
                    currentSong = song,
                    queue = currentPlaybackQueue,
                    expansionFraction = 1f,
                    currentMediaItemIndex = currentMediaItemIndex,
                    requestedScrollIndex = requestedScrollIndex,
                    onSongSelected = { newSong, index ->
                        if (newSong.id != song.id || index != currentMediaItemIndex) {
                            onSongSelected(newSong, index)
                        }
                    },
                    onAlbumClick = onAlbumClick,
                    carouselStyle = effectiveCarouselStyle,
                    modifier = Modifier
                        .height(carouselHeight)
                        .graphicsLayer {
                            scaleX = albumArtScale
                            scaleY = albumArtScale
                        },
                    albumArtQuality = albumArtQuality
                )
                if (canvasArtwork != null && !isSheetDragGestureActive && currentSheetState == PlayerSheetState.EXPANDED) {
                    val artSide = minOf(carouselHeight, carouselWidth)
                    val cornerRadius = if (effectiveCarouselStyle == CarouselStyle.NO_PEEK) 24.dp else 18.dp
                    CanvasArtworkOverlay(
                        canvas = canvasArtwork,
                        isPlaying = isPlayingProvider(),
                        preferTall = false,
                        modifier = Modifier
                            .size(artSide)
                            .graphicsLayer {
                                scaleX = albumArtScale
                                scaleY = albumArtScale
                                shape = RoundedCornerShape(cornerRadius)
                                clip = true
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerControlsSection(
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    placeholderColor: Color,
    placeholderOnColor: Color,
    isPlayingProvider: () -> Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    transportPlayPauseColors: TransportButtonColors,
    transportSkipColors: TransportButtonColors,
    isShuffleEnabledProvider: () -> Boolean,
    shuffleTransitionInProgress: Boolean,
    repeatModeProvider: () -> Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    isExploreStream: Boolean = false,
    isExploreDownloading: Boolean = false,
    isExploreDownloaded: Boolean = false,
    onExploreDownloadClick: () -> Unit = {},
) {
    val stableControlAnimationSpec = remember {
        tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
    }
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delayControls

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks.showPlaceholders,
        applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
        switchOnDragRelease = loadingTweaks.switchOnDragRelease,
        isSheetDragGestureActive = isSheetDragGestureActive,
        sharedBoundsModifier = Modifier.fillMaxWidth().height(182.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
        normalStartThreshold = 0.42f,
        delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
        delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
        placeholder = {
            if (loadingTweaks.transparentPlaceholders) {
                Box(Modifier.fillMaxWidth().height(182.dp))
            } else {
                ControlsPlaceholder(placeholderColor, placeholderOnColor)
            }
        }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedPlaybackControls(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                isPlayingProvider = isPlayingProvider,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                height = 80.dp,
                pressAnimationSpec = stableControlAnimationSpec,
                releaseDelay = 220L,
                colorOtherButtons = transportSkipColors.container,
                colorPlayPause = transportPlayPauseColors.container,
                tintPlayPauseIcon = transportPlayPauseColors.content,
                tintOtherIcons = transportSkipColors.content,
                colorPreviousButton = transportSkipColors.container,
                colorNextButton = transportSkipColors.container,
                tintPreviousIcon = transportSkipColors.content,
                tintNextIcon = transportSkipColors.content
            )

            Spacer(modifier = Modifier.height(14.dp))

            BottomToggleRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp, max = 86.dp)
                    .padding(horizontal = 26.dp, vertical = 0.dp)
                    .padding(bottom = 6.dp),
                isShuffleEnabled = isShuffleEnabledProvider(),
                isShuffleTransitionInProgress = shuffleTransitionInProgress,
                repeatMode = repeatModeProvider(),
                isFavoriteProvider = isFavoriteProvider,
                onShuffleToggle = onShuffleToggle,
                onRepeatToggle = onRepeatToggle,
                onFavoriteToggle = onFavoriteToggle,
                isExploreStream = isExploreStream,
                isExploreDownloading = isExploreDownloading,
                isExploreDownloaded = isExploreDownloaded,
                onExploreDownloadClick = onExploreDownloadClick,
            )
        }
    }
}

@Composable
private fun FullPlayerProgressSection(
    song: Song,
    playbackMetadataMediaId: String?,
    playbackMetadataMimeType: String?,
    playbackMetadataBitrate: Int?,
    playbackMetadataSampleRate: Int?,
    currentPositionProvider: () -> Long,
    totalDurationValue: Long,
    showPlayerFileInfo: Boolean,
    onAudioMetaClick: () -> Unit,
    onSeek: (Long) -> Unit,
    expansionFractionProvider: () -> Float,
    isPlayingProvider: () -> Boolean,
    currentSheetState: PlayerSheetState,
    progressActiveColor: Color,
    playerOnBaseColor: Color,
    allowRealtimeUpdates: Boolean,
    isSheetDragGestureActive: Boolean,
    loadingTweaks: FullPlayerLoadingTweaks
) {
    val isMetadataForCurrentSong = playbackMetadataMediaId == song.id
    val audioMimeType = if (isMetadataForCurrentSong) {
        playbackMetadataMimeType ?: song.mimeType
    } else {
        song.mimeType
    }
    val audioBitrate = if (isMetadataForCurrentSong) {
        playbackMetadataBitrate ?: song.bitrate
    } else {
        song.bitrate
    }
    val audioSampleRate = if (isMetadataForCurrentSong) {
        playbackMetadataSampleRate ?: song.sampleRate
    } else {
        song.sampleRate
    }

    PlayerProgressBarSection(
        songId = song.id,
        currentPositionProvider = currentPositionProvider,
        totalDurationValue = totalDurationValue,
        songDurationHintMs = song.duration,
        audioMimeType = audioMimeType,
        audioBitrate = audioBitrate,
        audioSampleRate = audioSampleRate,
        showAudioFileInfo = showPlayerFileInfo,
        onAudioMetaClick = onAudioMetaClick,
        onSeek = onSeek,
        expansionFractionProvider = expansionFractionProvider,
        isPlayingProvider = isPlayingProvider,
        currentSheetState = currentSheetState,
        activeTrackColor = progressActiveColor,
        inactiveTrackColor = playerOnBaseColor.copy(alpha = 0.2f),
        thumbColor = progressActiveColor,
        timeTextColor = playerOnBaseColor,
        allowRealtimeUpdates = allowRealtimeUpdates,
        isSheetDragGestureActive = isSheetDragGestureActive,
        loadingTweaks = loadingTweaks
    )
}

private fun resolveQueueIndex(
    queue: ImmutableList<Song>,
    songId: String,
    currentMediaItemIndex: Int
): Int? {
    if (currentMediaItemIndex in queue.indices && queue[currentMediaItemIndex].id == songId) {
        return currentMediaItemIndex
    }
    return queue.indexOfFirst { it.id == songId }.takeIf { it >= 0 }
}

private fun predictSkipNextCarouselIndex(
    currentIndex: Int?,
    queue: ImmutableList<Song>,
    repeatMode: Int,
    isExternalOutputActive: Boolean
): Int? {
    if (isExternalOutputActive || queue.size <= 1) return null
    val safeCurrentIndex = currentIndex?.takeIf { it in queue.indices } ?: return null

    return when {
        safeCurrentIndex < queue.lastIndex -> safeCurrentIndex + 1
        repeatMode == Player.REPEAT_MODE_ALL -> 0
        else -> null
    }
}

/** Null when [restartsCurrentTrack], since previous then restarts the playing track in place. */
private fun predictSkipPreviousCarouselIndex(
    currentIndex: Int?,
    queue: ImmutableList<Song>,
    restartsCurrentTrack: Boolean,
    repeatMode: Int,
    isExternalOutputActive: Boolean
): Int? {
    if (isExternalOutputActive || queue.size <= 1) return null
    if (restartsCurrentTrack) return null
    val safeCurrentIndex = currentIndex?.takeIf { it in queue.indices } ?: return null

    return when {
        safeCurrentIndex > 0 -> safeCurrentIndex - 1
        repeatMode == Player.REPEAT_MODE_ALL -> queue.lastIndex
        else -> null
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FullPlayerSongMetadataSection(
    song: Song,
    currentSongArtists: ImmutableList<Artist>,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    placeholderColor: Color,
    placeholderOnColor: Color,
    isLandscape: Boolean,
    onLyricsClick: () -> Unit,
    playerOnBaseColor: Color,
    playerViewModel: PlayerViewModel,
    gradientEdgeColor: Color,
    chipColor: Color,
    chipContentColor: Color,
    onQueueClick: () -> Unit,
    onQueueLongClick: () -> Unit = {},
    onArtistClick: () -> Unit,
    isPlayingProvider: () -> Boolean = { true },
    isLyricsActive: Boolean = false,
    showSyncedVideoButton: Boolean = false,
    isVideoActive: Boolean = false,
    onClickVideo: () -> Unit = {}
) {
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delaySongMetadata

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks.showPlaceholders,
        applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
        switchOnDragRelease = loadingTweaks.switchOnDragRelease,
        isSheetDragGestureActive = isSheetDragGestureActive,
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
        normalStartThreshold = 0.20f,
        delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
        delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
        placeholder = {
            if (loadingTweaks.transparentPlaceholders) {
                Box(Modifier.fillMaxWidth().height(70.dp))
            } else {
                MetadataPlaceholder(
                    expansionFractionProvider = expansionFractionProvider,
                    color = placeholderColor,
                    onColor = placeholderOnColor,
                    showQueueButtons = isLandscape
                )
            }
        }
    ) {
        SongMetadataDisplaySection(
            modifier = Modifier
                .padding(start = 0.dp),
            onClickLyrics = onLyricsClick,
            song = song,
            currentSongArtists = currentSongArtists,
            expansionFractionProvider = expansionFractionProvider,
            textColor = playerOnBaseColor,
            artistTextColor = playerOnBaseColor.copy(alpha = 0.7f),
            playerViewModel = playerViewModel,
            gradientEdgeColor = gradientEdgeColor,
            chipColor = chipColor,
            chipContentColor = chipContentColor,
            showQueueButton = isLandscape,
            onClickQueue = onQueueClick,
            onQueueLongClick = onQueueLongClick,
            onClickArtist = onArtistClick,
            isPlayingProvider = isPlayingProvider,
            isLyricsActive = isLyricsActive,
            showSyncedVideoButton = showSyncedVideoButton,
            isVideoActive = isVideoActive,
            onClickVideo = onClickVideo
        )
    }
}

@Composable
private fun FullPlayerPortraitContent(
    paddingValues: PaddingValues,
    albumCoverSection: @Composable (Modifier) -> Unit,
    miniLyricsSection: @Composable () -> Unit = {},
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit,
    isPortraitVideoBackdropActive: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(
                horizontal = 24.dp,
                vertical = 0.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (isPortraitVideoBackdropActive) Arrangement.Bottom else Arrangement.SpaceAround
    ) {
        albumCoverSection(if (isPortraitVideoBackdropActive) Modifier.fillMaxWidth().weight(1f) else Modifier)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            miniLyricsSection()
            Box(Modifier.align(Alignment.Start)) {
                songMetadataSection()
            }
            playerProgressSection()
        }

        controlsSection()
    }
}

@Composable
private fun FullPlayerTwoPaneFoldableContent(
    paddingValues: PaddingValues,
    albumCoverSection: @Composable (Modifier) -> Unit,
    miniLyricsSection: @Composable () -> Unit = {},
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit,
    isRightPaneVisible: Boolean,
    rightPaneContent: @Composable (Modifier) -> Unit
) {
    val transitionProgressState = animateFloatAsState(
        targetValue = if (isRightPaneVisible) 1f else 0f,
        animationSpec = tween(
            durationMillis = 280,
            easing = FastOutSlowInEasing
        ),
        label = "foldableTwoPaneTransition"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(
                start = 24.dp,
                end = 24.dp,
                top = 8.dp,
                bottom = 16.dp
            )
    ) {
        val density = LocalDensity.current
        val horizontalSpacing = 20.dp
        val maxHalfWidth = (maxWidth - horizontalSpacing) / 2
        val openWidth = maxHalfWidth.coerceAtLeast(0.dp)
        val closedWidth = minOf(520.dp, maxWidth)

        val closedWidthPx = with(density) { closedWidth.toPx() }
        val openWidthPx = with(density) { openWidth.toPx() }
        val closedXPx = with(density) { ((maxWidth - closedWidth) / 2).toPx() }
        val rightPaneXPx = with(density) { (openWidth + horizontalSpacing).toPx() }
        val rightPaneSlideOffsetPx = with(density) { 36.dp.toPx() }

        // Left Pane: Player Controls and Album Art
        // Large & centered when closed (no empty space), transitions smoothly to left half when open
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .layout { measurable, constraints ->
                    val progress = transitionProgressState.value
                    val currentWidth = (closedWidthPx + (openWidthPx - closedWidthPx) * progress).roundToInt()
                    val placeable = measurable.measure(
                        Constraints.fixed(currentWidth, constraints.maxHeight)
                    )
                    layout(currentWidth, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
                .graphicsLayer {
                    val progress = transitionProgressState.value
                    translationX = closedXPx * (1f - progress)
                },
            contentAlignment = Alignment.Center
        ) {
            PlayerColumnContent(
                albumCoverSection = albumCoverSection,
                miniLyricsSection = miniLyricsSection,
                songMetadataSection = songMetadataSection,
                playerProgressSection = playerProgressSection,
                controlsSection = controlsSection
            )
        }

        // Right Pane: Queue or Lyrics (fixed width, GPU slide + fade, zero distortion)
        val isPaneMounted by remember(isRightPaneVisible) {
            derivedStateOf {
                isRightPaneVisible || transitionProgressState.value > 0.005f
            }
        }
        if (isPaneMounted) {
            Box(
                modifier = Modifier
                    .width(openWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val progress = transitionProgressState.value
                        translationX = rightPaneXPx + (1f - progress) * rightPaneSlideOffsetPx
                        alpha = progress.coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(24.dp))
            ) {
                rightPaneContent(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun PlayerColumnContent(
    albumCoverSection: @Composable (Modifier) -> Unit,
    miniLyricsSection: @Composable () -> Unit = {},
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            albumCoverSection(Modifier.fillMaxWidth())
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            miniLyricsSection()
            songMetadataSection()
            playerProgressSection()
            controlsSection()
        }
    }
}

@Composable
private fun FullPlayerLandscapeContent(
    paddingValues: PaddingValues,
    albumCoverSection: @Composable (Modifier) -> Unit,
    miniLyricsSection: @Composable () -> Unit = {},
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(
                horizontal = 28.dp,
                vertical = 0.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        albumCoverSection(
            Modifier
                .fillMaxHeight()
                .weight(1f)
        )
        Spacer(Modifier.width(20.dp))
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 4.dp,
                    vertical = 8.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                miniLyricsSection()
                songMetadataSection()
                playerProgressSection()
            }
            controlsSection()
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SongMetadataDisplaySection(
    song: Song?,
    currentSongArtists: ImmutableList<Artist>,
    expansionFractionProvider: () -> Float,
    textColor: Color,
    artistTextColor: Color,
    gradientEdgeColor: Color,
    playerViewModel: PlayerViewModel,
    chipColor: Color,
    chipContentColor: Color,
    onClickLyrics: () -> Unit,
    showQueueButton: Boolean,
    onClickQueue: () -> Unit,
    onQueueLongClick: () -> Unit = {},
    onClickArtist: () -> Unit,
    modifier: Modifier = Modifier,
    isPlayingProvider: () -> Boolean = { true },
    isLyricsActive: Boolean = false,
    showSyncedVideoButton: Boolean = false,
    isVideoActive: Boolean = false,
    onClickVideo: () -> Unit = {}
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        song?.let { currentSong ->
            PlayerSongInfo(
                title = currentSong.title,
                artist = currentSong.displayArtist,
                artistId = currentSong.artistId,
                artists = currentSongArtists,
                expansionFractionProvider = expansionFractionProvider,
                textColor = textColor,
                artistTextColor = artistTextColor,
                gradientEdgeColor = gradientEdgeColor,
                playerViewModel = playerViewModel,
                onClickArtist = onClickArtist,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically),
                isPlayingProvider = isPlayingProvider
            )
        }
        
        val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
        val isBuffering = stablePlayerState.isBuffering


        AnimatedVisibility(
            visible = isBuffering,
            enter = scaleIn(
                initialScale = 0.85f,
                animationSpec = tween(
                    durationMillis = 400,
                    delayMillis = 80,
                    easing = FastOutSlowInEasing
                )
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = 300,
                    delayMillis = 80
                )
            ),
            exit = scaleOut(
                targetScale = 0.85f,
                animationSpec = tween(
                    durationMillis = 300,
                    easing = FastOutSlowInEasing
                )
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = 200
                )
            )
        ) {
            Surface(
                shape = CircleShape,
                color = chipColor,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier.padding(10.dp), 
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(28.dp),
                        color = chipContentColor
                    )
                }
            }
        }

        if (showSyncedVideoButton) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 50.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 50.dp,
                                topEnd = 6.dp,
                                bottomStart = 50.dp,
                                bottomEnd = 6.dp
                            )
                        )
                        .background(if (isVideoActive) chipContentColor else chipColor)
                        .clickable { onClickVideo() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SmartDisplay,
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_video),
                        tint = if (isVideoActive) chipColor else chipContentColor
                    )
                }
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 50.dp)
                        .clip(
                            if (showQueueButton) {
                                RoundedCornerShape(6.dp)
                            } else {
                                RoundedCornerShape(
                                    topStart = 6.dp,
                                    topEnd = 50.dp,
                                    bottomStart = 6.dp,
                                    bottomEnd = 50.dp
                                )
                            }
                        )
                        .background(if (isLyricsActive) chipContentColor else chipColor)
                        .clickable { onClickLyrics() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_lyrics_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                        tint = if (isLyricsActive) chipColor else chipContentColor
                    )
                }
                if (showQueueButton) {
                    Box(
                        modifier = Modifier
                            .size(height = 42.dp, width = 50.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 6.dp,
                                    topEnd = 50.dp,
                                    bottomStart = 6.dp,
                                    bottomEnd = 50.dp
                                )
                            )
                            .background(chipColor)
                            .combinedClickable(
                                onClick = { onClickQueue() },
                                onLongClick = onQueueLongClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_queue_music_24),
                            contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                            tint = chipContentColor
                        )
                    }
                }
            }
        } else if (showQueueButton) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 50.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 50.dp,
                                topEnd = 6.dp,
                                bottomStart = 50.dp,
                                bottomEnd = 6.dp
                            )
                        )
                        .background(chipColor)
                        .clickable { onClickLyrics() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_lyrics_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                        tint = chipContentColor
                    )
                }
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 50.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 6.dp,
                                topEnd = 50.dp,
                                bottomStart = 6.dp,
                                bottomEnd = 50.dp
                            )
                        )
                        .background(chipColor)
                        .combinedClickable(
                            onClick = { onClickQueue() },
                            onLongClick = onQueueLongClick
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_queue_music_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                        tint = chipContentColor
                    )
                }
            }
        } else {
            FilledIconButton(
                modifier = Modifier
                    .size(width = 48.dp, height = 48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isLyricsActive) chipContentColor else chipColor,
                    contentColor = if (isLyricsActive) chipColor else chipContentColor
                ),
                onClick = onClickLyrics,
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_lyrics_24),
                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics)
                )
            }
        }
    }
}

private fun formatAudioMetaLabel(mimeType: String?, bitrate: Int?, sampleRate: Int?): String? {
    val formatLabel = mimeTypeToFormat(mimeType)
        .takeIf { it != "-" }
        ?.uppercase(Locale.getDefault())

    val parts = buildList {
        sampleRate?.takeIf { it > 0 }?.let { add(String.format(Locale.US, "%.1f kHz", it / 1000.0)) }
        bitrate?.takeIf { it > 0 }?.let { bitrateValue ->
            val kbpsLabel = "${bitrateValue / 1000} kbps"
            if (formatLabel != null) {
                add("$kbpsLabel \u2022 $formatLabel")
            } else {
                add(kbpsLabel)
            }
        } ?: formatLabel?.let { add(it) }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" \u2022 ")
}

@Composable
private fun PlayerProgressBarSection(
    songId: String,
    currentPositionProvider: () -> Long,
    totalDurationValue: Long,
    songDurationHintMs: Long,
    audioMimeType: String?,
    audioBitrate: Int?,
    audioSampleRate: Int?,
    showAudioFileInfo: Boolean,
    onAudioMetaClick: () -> Unit,
    onSeek: (Long) -> Unit,
    expansionFractionProvider: () -> Float,
    isPlayingProvider: () -> Boolean,
    currentSheetState: PlayerSheetState,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    timeTextColor: Color,
    allowRealtimeUpdates: Boolean = true,
    isSheetDragGestureActive: Boolean = false,
    loadingTweaks: FullPlayerLoadingTweaks? = null,
    modifier: Modifier = Modifier
) {
    val progressSectionHorizontalInset = 0.dp
    val isVisible by remember(expansionFractionProvider) {
        derivedStateOf { expansionFractionProvider() > 0.01f }
    }
    val isExpanded by remember(currentSheetState, expansionFractionProvider) {
        derivedStateOf {
            currentSheetState == PlayerSheetState.EXPANDED && expansionFractionProvider() >= 0.995f
        }
    }
    val shouldRunRealtimeUpdates = allowRealtimeUpdates && isVisible
    val shouldSampleProgress = isVisible

    val reportedDuration = totalDurationValue.coerceAtLeast(0L)
    val hintDuration = songDurationHintMs.coerceAtLeast(0L)
    val displayDurationValue = when {
        reportedDuration <= 0L && hintDuration <= 0L -> 0L
        reportedDuration <= 0L -> hintDuration
        hintDuration <= 0L -> reportedDuration
        kotlin.math.abs(reportedDuration - hintDuration) <= 1500L -> reportedDuration
        else -> minOf(reportedDuration, hintDuration)
    }
    val audioMetaLabel = remember(showAudioFileInfo, audioMimeType, audioBitrate, audioSampleRate) {
        if (showAudioFileInfo) {
            formatAudioMetaLabel(
                mimeType = audioMimeType,
                bitrate = audioBitrate,
                sampleRate = audioSampleRate
            )
        } else {
            null
        }
    }
    var displayAudioMetaLabel by remember(songId) { mutableStateOf<String?>(null) }
    LaunchedEffect(songId, audioMetaLabel, showAudioFileInfo) {
        if (!showAudioFileInfo) {
            displayAudioMetaLabel = null
        } else if (!audioMetaLabel.isNullOrBlank()) {
            displayAudioMetaLabel = audioMetaLabel
        } else {
            kotlinx.coroutines.delay(500)
            displayAudioMetaLabel = null
        }
    }
    // In a mix playlist the part of the song used for mixing isn't part of the bar: the bar is
    // the song up to the mix point, and the next song's cover and bar take over from there.
    val mixPlaybackViewModel: MixPlaybackViewModel = hiltViewModel()
    val scheduledMixes by mixPlaybackViewModel.mixes.collectAsStateWithLifecycle()
    val mixStartMs = scheduledMixes
        .firstOrNull { it.songId == songId }
        ?.takeIf { it.outPointMs in 1 until displayDurationValue }
        ?.outPointMs
    val barDurationValue = mixStartMs ?: displayDurationValue
    val durationForCalc = barDurationValue.coerceAtLeast(1L)

    val (smoothProgressState, _) = rememberSmoothProgress(
        isPlayingProvider = isPlayingProvider,
        currentPositionProvider = currentPositionProvider,
        totalDuration = barDurationValue,
        sampleWhilePlayingMs = if (shouldRunRealtimeUpdates && isExpanded) 180L else 500L,
        sampleWhilePausedMs = 800L,
        isVisible = shouldSampleProgress
    )

    var sliderDragValue by remember { mutableStateOf<Float?>(null) }
    var targetSeekFraction by remember { mutableFloatStateOf(-1f) }
    var lastSeekFinishedTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(songId) {
        sliderDragValue = null
        targetSeekFraction = -1f
        lastSeekFinishedTime = 0L
    }

    LaunchedEffect(songId) {
        snapshotFlow { smoothProgressState.value }.collect { progress ->
            if (sliderDragValue != null) return@collect
            val target = targetSeekFraction
            if (target < 0f) return@collect
            val timeSinceSeek = System.currentTimeMillis() - lastSeekFinishedTime
            val diff = kotlin.math.abs(progress - target)
            if (timeSinceSeek > 5000L || diff < 0.04f) {
                targetSeekFraction = -1f
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val shouldAnimateWavyProgress by remember(shouldRunRealtimeUpdates, isPlayingProvider) {
        derivedStateOf { shouldRunRealtimeUpdates && isPlayingProvider() }
    }

    val animatedProgressState = remember(smoothProgressState) {
        derivedStateOf {
            when {
                sliderDragValue != null -> sliderDragValue!!
                targetSeekFraction >= 0f -> targetSeekFraction
                else -> smoothProgressState.value
            }
        }
    }

    val effectivePositionState = remember(durationForCalc, animatedProgressState, isVisible, barDurationValue) {
        derivedStateOf {
             val progress = animatedProgressState.value
             (progress * durationForCalc).roundToLong().coerceIn(0L, barDurationValue)
        }
    }

    val shouldDelay = loadingTweaks?.let { it.delayAll || it.delayProgressBar } ?: false

    val placeholderColor = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.25f)
    val placeholderOnColor = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.2f)

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks?.showPlaceholders ?: false,
        applyPlaceholderDelayOnClose = loadingTweaks?.applyPlaceholdersOnClose ?: true,
        switchOnDragRelease = loadingTweaks?.switchOnDragRelease ?: false,
        isSheetDragGestureActive = isSheetDragGestureActive,
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
        normalStartThreshold = 0.08f,
        delayAppearThreshold = (loadingTweaks?.contentAppearThresholdPercent ?: 0) / 100f,
        delayCloseThreshold = 1f - ((loadingTweaks?.contentCloseThresholdPercent ?: 0) / 100f),
        placeholder = {
             if (loadingTweaks?.transparentPlaceholders == true) {
                 Box(Modifier.fillMaxWidth().heightIn(min = 70.dp))
             } else {
                 ProgressPlaceholder(
                     color = placeholderColor,
                     onColor = placeholderOnColor,
                     showAudioMetaChip = showAudioFileInfo && !displayAudioMetaLabel.isNullOrBlank()
                 )
             }
        }
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(onVerticalDrag = { _, _ -> })
                    }
            ) {
                EfficientSlider(
                    valueState = animatedProgressState,
                    onValueChange = { sliderDragValue = it },
                    onValueCommit = { finalValue ->
                        val targetMs = (finalValue * durationForCalc).roundToLong()
                        targetSeekFraction = finalValue
                        lastSeekFinishedTime = System.currentTimeMillis()
                        onSeek(targetMs)
                        sliderDragValue = null
                    },
                    thumbColor = thumbColor,
                    activeTrackColor = activeTrackColor,
                    inactiveTrackColor = inactiveTrackColor,
                    interactionSource = interactionSource,
                    isPlaying = shouldAnimateWavyProgress,
                    isVisible = isVisible,
                    trackEdgePadding = progressSectionHorizontalInset
                )
            }

            val fallbackMetaLabel = LocalFallbackAudioMetaLabel.current
            EfficientTimeLabels(
                positionState = effectivePositionState,
                duration = barDurationValue,
                isVisible = isVisible,
                textColor = timeTextColor,
                audioMetaLabel = displayAudioMetaLabel ?: fallbackMetaLabel,
                onAudioMetaClick = onAudioMetaClick,
                horizontalTrackInset = progressSectionHorizontalInset
            )
        }
    }
}

@Composable
private fun EfficientSlider(
    valueState: androidx.compose.runtime.State<Float>,
    onValueChange: (Float) -> Unit,
    onValueCommit: (Float) -> Unit,
    thumbColor: Color,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    interactionSource: MutableInteractionSource,
    isPlaying: Boolean,
    isVisible: Boolean,
    trackEdgePadding: Dp
) {
    val haptics = LocalHapticFeedback.current
    val currentOnValueChange = rememberUpdatedState(onValueChange)
    val currentHaptics = rememberUpdatedState(haptics)
    val lastHapticStep = remember { intArrayOf(-1) }
    val onValueChangeWithHaptics = remember {
        { newValue: Float ->
            val quantized = (newValue.coerceIn(0f, 1f) * 20f).toInt()
            if (quantized != lastHapticStep[0]) {
                lastHapticStep[0] = quantized
                currentHaptics.value.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentOnValueChange.value(newValue)
        }
    }

    WavySliderExpressive(
        value = { valueState.value },
        onValueChange = onValueChangeWithHaptics,
        onValueCommit = onValueCommit,
        interactionSource = interactionSource,
        activeTrackColor = activeTrackColor,
        inactiveTrackColor = inactiveTrackColor,
        thumbColor = thumbColor,
        isPlaying = isPlaying,
        isVisible = isVisible,
        trackEdgePadding = trackEdgePadding,
        semanticsLabel = stringResource(R.string.cd_playback_position),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 0.dp)
    )
}

@Composable
private fun EfficientTimeLabels(
    positionState: androidx.compose.runtime.State<Long>,
    duration: Long,
    isVisible: Boolean,
    textColor: Color,
    audioMetaLabel: String?,
    onAudioMetaClick: () -> Unit,
    horizontalTrackInset: Dp
) {
    val coarsePositionMs by remember(isVisible, positionState) {
        derivedStateOf {
            if (!isVisible) 0L
            else (positionState.value.coerceAtLeast(0L) / 1000L) * 1000L
        }
    }
    val posStr by remember(isVisible, coarsePositionMs) {
        derivedStateOf { if (isVisible) formatDuration(coarsePositionMs) else "--:--" }
    }
    val durStr = remember(isVisible, duration) {
        if (isVisible) formatDuration(duration.coerceAtLeast(0L)) else "--:--"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalTrackInset)
    ) {
        // Match the always-LTR seek bar: elapsed under its start, duration under its end.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    posStr,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
                Text(
                    durStr,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
            }
        }

        if (!audioMetaLabel.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 58.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onAudioMetaClick),
                shape = RoundedCornerShape(999.dp),
                color = textColor.copy(alpha = 0.14f),
                contentColor = textColor.copy(alpha = 0.96f)
            ) {
                Text(
                    text = audioMetaLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun DelayedContent(
    shouldDelay: Boolean,
    showPlaceholders: Boolean,
    applyPlaceholderDelayOnClose: Boolean,
    switchOnDragRelease: Boolean,
    isSheetDragGestureActive: Boolean,
    sharedBoundsModifier: Modifier = Modifier,
    expansionFractionProvider: () -> Float,
    isExpandedOverride: Boolean = false,
    normalStartThreshold: Float,
    delayAppearThreshold: Float,
    delayCloseThreshold: Float,
    placeholder: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val appearThreshold = delayAppearThreshold.coerceIn(0f, 1f)
    val closeThreshold = delayCloseThreshold.coerceIn(0f, 1f)
    var isDelayGateOpen by remember(shouldDelay) { mutableStateOf(!shouldDelay) }

    LaunchedEffect(
        shouldDelay,
        appearThreshold,
        closeThreshold,
        applyPlaceholderDelayOnClose,
        switchOnDragRelease,
        isSheetDragGestureActive,
        isExpandedOverride,
        expansionFractionProvider
    ) {
        if (!shouldDelay) {
            isDelayGateOpen = true
            return@LaunchedEffect
        }

        if (switchOnDragRelease) {
            if (isSheetDragGestureActive) {
                return@LaunchedEffect
            }

            if (isExpandedOverride) {
                isDelayGateOpen = true
            } else {
                snapshotFlow { expansionFractionProvider().coerceIn(0f, 1f) }
                    .first { fraction -> fraction <= 0.001f }
                isDelayGateOpen = false
            }
            return@LaunchedEffect
        }

        var previousExpansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
        var previousExpandedOverride = isExpandedOverride

        snapshotFlow {
            val rawExpansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
            val effectiveExpansionFraction =
                if (isExpandedOverride && rawExpansionFraction >= 0.985f) 1f else rawExpansionFraction
            DelayedContentFrame(
                rawExpansionFraction = rawExpansionFraction,
                effectiveExpansionFraction = effectiveExpansionFraction,
                isExpandedOverride = isExpandedOverride
            )
        }.collect { frame ->
            val isCollapsingByFraction =
                frame.rawExpansionFraction < previousExpansionFraction - 0.001f
            val isExpandingByFraction =
                frame.rawExpansionFraction > previousExpansionFraction + 0.001f
            val justStartedCollapsing =
                previousExpandedOverride && !frame.isExpandedOverride
            val justStartedExpanding =
                !previousExpandedOverride && frame.isExpandedOverride
            val isCollapsing = isCollapsingByFraction || justStartedCollapsing
            val isExpanding = isExpandingByFraction || justStartedExpanding
            val isFullyExpanded =
                frame.isExpandedOverride && frame.effectiveExpansionFraction >= 0.985f

            if (frame.effectiveExpansionFraction <= 0.001f && !frame.isExpandedOverride) {
                isDelayGateOpen = false
            } else if (isFullyExpanded) {
                isDelayGateOpen = true
            } else if (isDelayGateOpen) {
                if (applyPlaceholderDelayOnClose &&
                    isCollapsing &&
                    frame.effectiveExpansionFraction <= closeThreshold
                ) {
                    isDelayGateOpen = false
                }
            } else if (
                frame.effectiveExpansionFraction >= appearThreshold &&
                    (!applyPlaceholderDelayOnClose || isExpanding || frame.isExpandedOverride)
            ) {
                isDelayGateOpen = true
            }

            previousExpansionFraction = frame.rawExpansionFraction
            previousExpandedOverride = frame.isExpandedOverride
        }
    }

    val baseAlphaProvider = remember(normalStartThreshold, expansionFractionProvider) {
        {
            ((expansionFractionProvider().coerceIn(0f, 1f) - normalStartThreshold) /
                (1f - normalStartThreshold).coerceAtLeast(0.001f))
                .coerceIn(0f, 1f)
        }
    }
    val contentBlendAlpha by animateFloatAsState(
        targetValue = if (isDelayGateOpen) 1f else 0f,
        animationSpec = if (isDelayGateOpen) {
            tween(durationMillis = 260, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 140, easing = FastOutSlowInEasing)
        },
        label = "DelayedContentBlendAlpha"
    )
    val placeholderBlendAlpha by animateFloatAsState(
        targetValue = if (isDelayGateOpen) 0f else 1f,
        animationSpec = if (isDelayGateOpen) {
            tween(durationMillis = 360, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 140, easing = FastOutSlowInEasing)
        },
        label = "DelayedPlaceholderBlendAlpha"
    )

    if (shouldDelay) {
        Box(modifier = sharedBoundsModifier) {
            val shouldComposeContent = isDelayGateOpen

            if (shouldComposeContent) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = contentBlendAlpha * baseAlphaProvider()
                    }
                ) {
                    content()
                }
            }
            if (showPlaceholders && placeholderBlendAlpha > 0.001f) {
                Box(
                    modifier = Modifier.graphicsLayer { alpha = placeholderBlendAlpha }
                ) {
                    placeholder()
                }
            }
        }
    } else {
        Box(
            modifier = sharedBoundsModifier.graphicsLayer { alpha = baseAlphaProvider() }
        ) {
            content()
        }
    }
}

private data class DelayedContentFrame(
    val rawExpansionFraction: Float,
    val effectiveExpansionFraction: Float,
    val isExpandedOverride: Boolean
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSongInfo(
    title: String,
    artist: String,
    artistId: Long,
    artists: ImmutableList<Artist>,
    expansionFractionProvider: () -> Float,
    textColor: Color,
    artistTextColor: Color,
    gradientEdgeColor: Color,
    playerViewModel: PlayerViewModel,
    onClickArtist: () -> Unit,
    modifier: Modifier = Modifier,
    isPlayingProvider: () -> Boolean = { true }
) {
    val coroutineScope = rememberCoroutineScope()
    var isNavigatingToArtist by remember { mutableStateOf(false) }
    val resolvedArtistId by remember(artists, artistId) {
        derivedStateOf { artists.firstOrNull { it.id != 0L && it.id != -1L }?.id ?: artistId }
    }
    val titleStyle = MaterialTheme.typography.headlineSmall.copy(
        fontWeight = FontWeight.Bold,
        fontFamily = RoundedSans,
        color = textColor
    )

    val artistStyle = MaterialTheme.typography.titleMedium.copy(
        letterSpacing = 0.sp,
        color = artistTextColor
    )

    Column(
        horizontalAlignment = Alignment.Start,
            modifier = modifier
                .padding(vertical = 4.dp)
                .fillMaxWidth()
            .graphicsLayer {
                val fraction = expansionFractionProvider()
                alpha = fraction
                translationY = (1f - fraction) * 24f
            }
    ) {
        AutoScrollingTextOnDemand(
            text = title,
            style = titleStyle,
            gradientEdgeColor = gradientEdgeColor,
            expansionFractionProvider = expansionFractionProvider,
            modifier = Modifier.fillMaxWidth(),
            canScroll = true
        )
        Spacer(modifier = Modifier.height(2.dp))



        AutoScrollingTextOnDemand(
            text = artist,
            style = artistStyle,
            gradientEdgeColor = gradientEdgeColor,
            expansionFractionProvider = expansionFractionProvider,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (isNavigatingToArtist) return@combinedClickable
                        coroutineScope.launch {
                            isNavigatingToArtist = true
                            try {
                                onClickArtist()
                            } finally {
                                isNavigatingToArtist = false
                            }
                        }
                    },

                onLongClick = {
                    if (isNavigatingToArtist) return@combinedClickable
                    coroutineScope.launch {
                        isNavigatingToArtist = true
                        try {
                            playerViewModel.triggerArtistNavigationFromPlayer(resolvedArtistId)
                        } finally {
                            isNavigatingToArtist = false
                        }
                    }
                }
            ),
            canScroll = true
        )
    }
}

@Composable
private fun PlaceholderBox(
    modifier: Modifier,
    cornerRadius: Dp = 12.dp,
    color: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = color,
        tonalElevation = 0.dp
    ) {}
}

@Composable
private fun AlbumPlaceholder(
    height: Dp,
    color: Color,
    onColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            color = color,
            tonalElevation = 0.dp
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                val placeholderIconRes = if (
                    com.drliki.MusicLi.ui.theme.LocalAppIconStyle.current ==
                        com.drliki.MusicLi.data.preferences.AppIconStyle.CLASSIC
                ) {
                    R.drawable.pixelplayer_base_monochrome_classic
                } else {
                    R.drawable.pixelplayer_base_monochrome
                }
                Icon(
                    modifier = Modifier.size(86.dp),
                    painter = painterResource(placeholderIconRes),
                    contentDescription = null,
                    tint = onColor
                )
            }
        }
    }
}

@Composable
private fun MetadataPlaceholder(
    expansionFractionProvider: () -> Float,
    color: Color,
    onColor: Color,
    showQueueButtons: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp)
            .graphicsLayer {
                val expansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
                alpha = expansionFraction.coerceIn(0f, 1f)
                translationY = (1f - expansionFraction.coerceIn(0f, 1f)) * 24f
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(27.dp),
                cornerRadius = 8.dp,
                color = color
            )
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .height(17.dp),
                cornerRadius = 8.dp,
                color = onColor
            )
        }

        if (showQueueButtons) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(height = 42.dp, width = 50.dp),
                    shape = RoundedCornerShape(
                        topStart = 50.dp,
                        topEnd = 6.dp,
                        bottomStart = 50.dp,
                        bottomEnd = 6.dp
                    ),
                    color = onColor,
                    tonalElevation = 0.dp
                ) {}
                Surface(
                    modifier = Modifier.size(height = 42.dp, width = 50.dp),
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 50.dp,
                        bottomStart = 6.dp,
                        bottomEnd = 50.dp
                    ),
                    color = onColor,
                    tonalElevation = 0.dp
                ) {}
            }
        } else {
            PlaceholderBox(
                modifier = Modifier.size(width = 48.dp, height = 48.dp),
                cornerRadius = 24.dp,
                color = onColor
            )
        }
    }
}

@Composable
private fun ProgressPlaceholder(
    color: Color,
    onColor: Color,
    showAudioMetaChip: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                cornerRadius = 3.dp,
                color = onColor.copy(alpha = 0.15f)
            )
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.34f)
                    .height(6.dp)
                    .graphicsLayer { alpha = 0f },
                cornerRadius = 3.dp,
                color = color
            )
            PlaceholderBox(
                modifier = Modifier
                    .padding(start = 92.dp)
                    .size(14.dp)
                    .graphicsLayer { alpha = 0f },
                cornerRadius = 7.dp,
                color = onColor
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaceholderBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(12.dp),
                    cornerRadius = 2.dp,
                    color = onColor
                )
                PlaceholderBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(12.dp),
                    cornerRadius = 2.dp,
                    color = onColor
                )
            }

            if (showAudioMetaChip) {
                PlaceholderBox(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(min = 96.dp, max = 180.dp)
                        .height(18.dp),
                    cornerRadius = 999.dp,
                    color = onColor.copy(alpha = 0.15f)
                )
            }
        }
    }
}

@Composable
private fun ControlsPlaceholder(color: Color, onColor: Color) {
    val rowCorners = 60.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(80.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaceholderBox(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerRadius = 60.dp,
                    color = onColor
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTL = rowCorners,
                        smoothnessAsPercentTR = 60,
                        cornerRadiusBL = rowCorners,
                        smoothnessAsPercentTL = 60,
                        cornerRadiusTR = rowCorners,
                        smoothnessAsPercentBL = 60,
                        cornerRadiusBR = rowCorners,
                        smoothnessAsPercentBR = 60
                    ),
                    color = color,
                    tonalElevation = 0.dp
                ) {}
                PlaceholderBox(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerRadius = 60.dp,
                    color = onColor
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp, max = 86.dp)
                .padding(horizontal = 26.dp)
                .padding(bottom = 6.dp)
                .background(
                    color = onColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(rowCorners)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) {
                    PlaceholderBox(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        cornerRadius = rowCorners,
                        color = onColor.copy(alpha = 0.1f)
                    )
                }
            }
        }
    }
}

private data class TransportButtonColors(
    val container: Color,
    val content: Color
)

private fun portraitVideoOverlayColorScheme(base: ColorScheme): ColorScheme {
    return base.copy(
        primary = Color.White,
        onPrimary = Color.Black.copy(alpha = 0.34f),
        primaryContainer = Color.Black,
        onPrimaryContainer = Color.White,
        surfaceContainerLowest = Color.Black.copy(alpha = 0.68f),
        onSurface = Color.White,
        primaryFixed = Color.White.copy(alpha = 0.90f),
        onPrimaryFixed = Color.Black,
        secondaryFixed = Color.White.copy(alpha = 0.90f),
        onSecondaryFixed = Color.Black,
        tertiaryFixed = Color.White.copy(alpha = 0.90f),
        onTertiaryFixed = Color.Black
    )
}

private fun expressivePlayPauseButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.tertiaryFixedDim,
        content = colorScheme.onTertiaryFixed
    )
}

private fun expressiveSkipButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.secondaryFixedDim,
        content = colorScheme.onSecondaryFixed
    )
}

@Composable
private fun BottomToggleRow(
    modifier: Modifier,
    isShuffleEnabled: Boolean,
    isShuffleTransitionInProgress: Boolean,
    repeatMode: Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    isExploreStream: Boolean = false,
    isExploreDownloading: Boolean = false,
    isExploreDownloaded: Boolean = false,
    onExploreDownloadClick: () -> Unit = {},
) {
    val isFavorite = isFavoriteProvider()
    val rowCorners = 60.dp
    val inactiveBg = LocalMaterialTheme.current.onSurface.copy(alpha = 0.07f)
    val inactiveContentColor = LocalMaterialTheme.current.onSurface


    Box(
        modifier = modifier.background(
            color = LocalMaterialTheme.current.surfaceContainerLowest.copy(alpha = 0.7f),
            shape = AbsoluteSmoothCornerShape(
                cornerRadiusBL = rowCorners,
                smoothnessAsPercentTR = 60,
                cornerRadiusBR = rowCorners,
                smoothnessAsPercentBL = 60,
                cornerRadiusTL = rowCorners,
                smoothnessAsPercentBR = 60,
                cornerRadiusTR = rowCorners,
                smoothnessAsPercentTL = 60
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
                .clip(
                    AbsoluteSmoothCornerShape(
                        cornerRadiusBL = rowCorners,
                        smoothnessAsPercentTR = 60,
                        cornerRadiusBR = rowCorners,
                        smoothnessAsPercentBL = 60,
                        cornerRadiusTL = rowCorners,
                        smoothnessAsPercentBR = 60,
                        cornerRadiusTR = rowCorners,
                        smoothnessAsPercentTL = 60
                    )
                )
                .background(Color.Transparent),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val commonModifier = Modifier.weight(1f)

            ToggleSegmentButton(
                modifier = commonModifier,
                active = isShuffleEnabled,
                enabled = !isShuffleTransitionInProgress,
                activeColor = LocalMaterialTheme.current.primaryFixed,
                activeCornerRadius = rowCorners,
                activeContentColor = LocalMaterialTheme.current.onPrimaryFixed,
                inactiveColor = inactiveBg,
                inactiveContentColor = inactiveContentColor,
                onClick = onShuffleToggle,
                iconId = R.drawable.rounded_shuffle_24,
                contentDesc = stringResource(R.string.cd_shuffle)
            )
            val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
            val repeatIcon = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> R.drawable.rounded_repeat_one_24
                Player.REPEAT_MODE_ALL -> R.drawable.rounded_repeat_24
                else -> R.drawable.rounded_repeat_24
            }
            ToggleSegmentButton(
                modifier = commonModifier,
                active = repeatActive,
                activeColor = LocalMaterialTheme.current.secondaryFixed,
                activeCornerRadius = rowCorners,
                activeContentColor = LocalMaterialTheme.current.onSecondaryFixed,
                inactiveColor = inactiveBg,
                inactiveContentColor = inactiveContentColor,
                onClick = onRepeatToggle,
                iconId = repeatIcon,
                contentDesc = stringResource(R.string.cd_repeat)
            )
            if (isExploreStream) {
                ToggleSegmentButton(
                    modifier = commonModifier,
                    active = isExploreDownloaded,
                    enabled = !isExploreDownloading,
                    activeColor = LocalMaterialTheme.current.tertiaryFixed,
                    activeCornerRadius = rowCorners,
                    activeContentColor = LocalMaterialTheme.current.onTertiaryFixed,
                    inactiveColor = inactiveBg,
                    inactiveContentColor = inactiveContentColor,
                    onClick = onExploreDownloadClick,
                ) { contentColor ->
                    if (isExploreDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = contentColor,
                        )
                    } else {
                        Icon(
                            imageVector = if (isExploreDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = stringResource(
                                if (isExploreDownloaded) R.string.explore_downloaded else R.string.cloud_download_action
                            ),
                            tint = contentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else {
                ToggleSegmentButton(
                    modifier = commonModifier,
                    active = isFavorite,
                    activeColor = LocalMaterialTheme.current.tertiaryFixed,
                    activeCornerRadius = rowCorners,
                    activeContentColor = LocalMaterialTheme.current.onTertiaryFixed,
                    inactiveColor = inactiveBg,
                    inactiveContentColor = inactiveContentColor,
                    onClick = onFavoriteToggle,
                    iconId = if (isFavorite) R.drawable.round_favorite_24 else R.drawable.rounded_favorite_24,
                    contentDesc = stringResource(R.string.cd_favorite)
                )
            }
        }
    }
}
