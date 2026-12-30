package com.drliki.MusicLi.presentation.screens

import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.QueueSourceType

import com.drliki.MusicLi.ui.theme.withInterfaceFont

import com.drliki.MusicLi.presentation.components.scoped.navigateToSongAlbum
import com.drliki.MusicLi.presentation.components.scoped.navigateToSongArtist
import com.drliki.MusicLi.presentation.navigation.navigateSafely
import com.drliki.MusicLi.presentation.navigation.navigateSafelyReplacing

import android.content.Intent
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.window.core.layout.WindowSizeClass
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.BetaInfoBottomSheet
import com.drliki.MusicLi.presentation.components.DailyMixSection
import com.drliki.MusicLi.presentation.components.DiscoverCarouselPlaceholder
import com.drliki.MusicLi.presentation.components.DiscoverCarouselSection
import com.drliki.MusicLi.presentation.components.HomeGradientTopBar
import com.drliki.MusicLi.presentation.components.HomeOptionsBottomSheet
import com.drliki.MusicLi.presentation.components.HomePlayQueueSection
import com.drliki.MusicLi.presentation.components.queue.HomeResumeQueuesSection
import com.drliki.MusicLi.presentation.components.MiniPlayerHeight
import com.drliki.MusicLi.presentation.components.RecentlyAddedSection
import com.drliki.MusicLi.presentation.components.RecentlyPlayedSection
import com.drliki.MusicLi.presentation.components.RecentlyPlayedSectionMinSongsToShow
import com.drliki.MusicLi.presentation.components.RecentlyPlayedSongOptionsSheet
import com.drliki.MusicLi.presentation.components.SmartImage
import com.drliki.MusicLi.presentation.components.StatsOverviewCard
import com.drliki.MusicLi.presentation.components.resolveMainScreenBottomGradientHeight
import com.drliki.MusicLi.presentation.model.collectRecentlyPlayedSongIds
import com.drliki.MusicLi.presentation.model.mapRecentlyPlayedSongs
import com.drliki.MusicLi.presentation.model.withUpdatedSongs
import com.drliki.MusicLi.presentation.model.withoutSong
import com.drliki.MusicLi.presentation.components.subcomps.PlayingEqIcon
import com.drliki.MusicLi.presentation.navigation.Screen
import com.drliki.MusicLi.presentation.components.StreamingProviderSheet
import com.drliki.MusicLi.presentation.recap.RecapHomeCard
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.presentation.viewmodel.RecapEntryViewModel
import com.drliki.MusicLi.presentation.viewmodel.SettingsViewModel
import com.drliki.MusicLi.presentation.viewmodel.StatsViewModel
import com.drliki.MusicLi.presentation.viewmodel.StreamingProviderLoginViewModel
import com.drliki.MusicLi.presentation.viewmodel.sharedPlayerViewModel
import com.drliki.MusicLi.ui.theme.ExpTitleTypography
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.drliki.MusicLi.ui.theme.ShapeCache
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import androidx.compose.ui.res.stringResource
import com.drliki.MusicLi.presentation.components.rememberModalSheetState

private const val HomeScrollRestoreGraceMillis = 1_500L

/** A Home song a long press opened options for, with the queue that playing it from there uses. */
private data class HomeSongOptions(
    val song: Song,
    val queueSongs: ImmutableList<Song>,
    val queueName: String,
    /** Play builds the full library queue, as tapping a Home library preview does. */
    val playFromLibrary: Boolean = false
)

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    paddingValuesParent: PaddingValues,
    playerViewModel: PlayerViewModel = sharedPlayerViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    streamingLoginViewModel: StreamingProviderLoginViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isBenchmarkMode = remember {
        (context as? android.app.Activity)?.intent?.getBooleanExtra("is_benchmark", false) ?: false
    }
    val statsViewModel: StatsViewModel = hiltViewModel()
    val recapEntryViewModel: RecapEntryViewModel = hiltViewModel()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val discoverAlbums by playerViewModel.discoverAlbums.collectAsStateWithLifecycle()
    val dailyMixSongs by playerViewModel.dailyMixSongs.collectAsStateWithLifecycle()
    val homeMixPreviewSongs by playerViewModel.homeMixPreviewSongs.collectAsStateWithLifecycle()
    val playbackHistory by playerViewModel.playbackHistory.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val recentSongIds = remember(playbackHistory) {
        collectRecentlyPlayedSongIds(
            playbackHistory = playbackHistory,
            maxItems = 64
        )
    }
    val recentlyPlayedSourceSongsInitialValue = remember(recentSongIds) {
        if (recentSongIds.isEmpty()) persistentListOf<Song>() else null
    }
    val recentlyPlayedSourceSongs by remember(recentSongIds, playerViewModel) {
        playerViewModel.observeSongs(recentSongIds)
            .map<List<Song>, List<Song>?> { it }
    }.collectAsStateWithLifecycle(initialValue = recentlyPlayedSourceSongsInitialValue)
    val latestRecentlyPlayedSongs = remember(playbackHistory, recentlyPlayedSourceSongs) {
        val sourceSongs = recentlyPlayedSourceSongs ?: return@remember emptyList()
        mapRecentlyPlayedSongs(
            playbackHistory = playbackHistory,
            songs = sourceSongs,
            maxItems = 64
        )
    }
    var recentlyPlayedSongs by rememberSaveable { mutableStateOf(latestRecentlyPlayedSongs) }
    val latestRecentlyPlayedSongsState = rememberUpdatedState(latestRecentlyPlayedSongs)

    LaunchedEffect(latestRecentlyPlayedSongs, lifecycleOwner) {
        val isHomeVisible = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        recentlyPlayedSongs = if (recentlyPlayedSongs.isEmpty() || !isHomeVisible) {
            latestRecentlyPlayedSongs
        } else {
            // Keep the pills in place while Home is on screen, but show edits to their songs.
            recentlyPlayedSongs.withUpdatedSongs(latestRecentlyPlayedSongs)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                recentlyPlayedSongs = latestRecentlyPlayedSongsState.value
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val recentlyPlayedQueue = remember(recentlyPlayedSongs) {
        recentlyPlayedSongs.map { it.song }.toImmutableList()
    }

    ReportDrawnWhen {
        discoverAlbums.isNotEmpty() || dailyMixSongs.isNotEmpty() || isBenchmarkMode
    }

    val recentlyPlayedQueueName = stringResource(R.string.presentation_batch_b_queue_recently_played)
    val recentlyAddedQueueName = stringResource(R.string.home_recently_added_title)

    // Seed with the live value: starting from null made the bottom padding grow one frame
    // after returning to Home, once the scroll position was already restored, which left the
    // last section under the mini player and nav bar. The seed is read once inside remember
    // so the StateFlow is not read during composition.
    val initialCurrentSong = remember(playerViewModel) {
        playerViewModel.stablePlayerState.value.currentSong
    }
    val currentSong by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong }
    }.collectAsStateWithLifecycle(initialValue = initialCurrentSong)
    val isPlaybackPlaying by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val albumArtPaletteStyle by playerViewModel.albumArtPaletteStyle.collectAsStateWithLifecycle()
    val currentQueue by playerViewModel.queueFlow.collectAsStateWithLifecycle()
    val allSavedQueues by playerViewModel.allQueues.collectAsStateWithLifecycle()
    val currentQueueId by remember(playerViewModel.playerUiState) {
        playerViewModel.playerUiState
            .map { it.currentQueueId }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = "library")

    val isShuffleEnabled by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState
            .map { it.isShuffleEnabled }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val bottomPadding = if (currentSong != null) MiniPlayerHeight else 0.dp
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val useNavigationRail = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomGradientHeight = resolveMainScreenBottomGradientHeight(navBarCompactMode, useNavigationRail)

    var showOptionsBottomSheet by remember { mutableStateOf(false) }
    var showStreamingProviderSheet by remember { mutableStateOf(false) }
    var songForOptions by remember { mutableStateOf<HomeSongOptions?>(null) }
    val sheetState = rememberModalSheetState()
    val scope = rememberCoroutineScope()
    val onRecentSongClick: (Song) -> Unit = { song ->
        if (recentlyPlayedQueue.isNotEmpty()) {
            scope.launch {
                val refreshedQueue = statsViewModel.refreshExploreSongsIfNeeded(recentlyPlayedQueue)
                val targetSong = refreshedQueue.firstOrNull { it.id == song.id } ?: song
                playerViewModel.playSongs(
                    songsToPlay = refreshedQueue,
                    startSong = targetSong,
                    queueName = recentlyPlayedQueueName,
                    queueDescriptor = QueueContextDescriptor(
                        queueId = QueueKey.recentlyPlayed(),
                        title = recentlyPlayedQueueName,
                        sourceType = QueueSourceType.RECENTLY_PLAYED,
                        contextRef = "recently_played",
                    ),
                )
            }
        }
    }
    LocalContext.current

    val homeStatsOverviewState by statsViewModel.homeOverviewState.collectAsStateWithLifecycle()
    val recapHomeCard by recapEntryViewModel.homeCard.collectAsStateWithLifecycle()

    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val density = LocalDensity.current
    val scrollThresholdPx = remember(density) { with(density) { 180.dp.toPx() } }
    val isScrolledPastThreshold = remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > scrollThresholdPx }
    }

    var savedScrollIndex by rememberSaveable { mutableIntStateOf(0) }
    var savedScrollOffset by rememberSaveable { mutableIntStateOf(0) }
    var needsScrollRestore by rememberSaveable { mutableStateOf(false) }
    // ON_PAUSE fires while Home is still composed (during its exit transition, or before the
    // window hides), so restoring right away would only re-apply the current position and save
    // the flag as false. Wait until Home is resumed again; the grace window starts there too.
    val lifecycleState = lifecycleOwner.lifecycle.currentStateAsState()
    val isHomeResumed by remember(lifecycleState) {
        derivedStateOf { lifecycleState.value.isAtLeast(Lifecycle.State.RESUMED) }
    }

    DisposableEffect(lifecycleOwner, listState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                savedScrollIndex = listState.firstVisibleItemIndex
                savedScrollOffset = listState.firstVisibleItemScrollOffset
                needsScrollRestore = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Sections can re-emit empty values for a moment when returning, so the list is briefly
    // shorter than when we left it. Keep re-applying the saved position as content arrives
    // until it is actually reached, the user drags the list, or a short grace window ends.
    LaunchedEffect(
        needsScrollRestore,
        isHomeResumed,
        discoverAlbums.isNotEmpty(),
        dailyMixSongs.isNotEmpty(),
        homeMixPreviewSongs.isNotEmpty(),
        recentlyPlayedSongs.size,
        homeStatsOverviewState,
        recapHomeCard,
        bottomPadding
    ) {
        if (!needsScrollRestore || !isHomeResumed) return@LaunchedEffect
        val totalItems = listState.layoutInfo.totalItemsCount
        if (totalItems == 0) return@LaunchedEffect
        val targetIndex = savedScrollIndex.coerceIn(0, (totalItems - 1).coerceAtLeast(0))
        listState.scrollToItem(targetIndex, savedScrollOffset)
        if (listState.firstVisibleItemIndex == savedScrollIndex &&
            listState.firstVisibleItemScrollOffset == savedScrollOffset
        ) {
            needsScrollRestore = false
        }
    }

    LaunchedEffect(needsScrollRestore, isHomeResumed) {
        if (!needsScrollRestore || !isHomeResumed) return@LaunchedEffect
        launch {
            listState.interactionSource.interactions
                .filterIsInstance<DragInteraction.Start>()
                .first()
            needsScrollRestore = false
        }
        delay(HomeScrollRestoreGraceMillis)
        needsScrollRestore = false
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                HomeGradientTopBar(
                    onNavigationIconClick = {
                        navController.navigateSafely(Screen.Settings.route)
                    },
                    onStreamingClick = {
                        showStreamingProviderSheet = true
                    },
                    isScrolled = isScrolledPastThreshold.value
                )
            }
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = paddingValuesParent.calculateBottomPadding()
                            + 38.dp + bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (discoverAlbums.isNotEmpty()) {
                    item(
                        key = "discover_carousel",
                        contentType = "discover_carousel"
                    ) {
                        DiscoverCarouselSection(
                            albums = discoverAlbums,
                            onAlbumClick = { album ->
                                navController.navigateSafely(Screen.AlbumDetail.createRoute(album.id))
                            },
                            onPlayAlbum = { album ->
                                playerViewModel.playAlbum(album)
                            },
                            onPlayAlbumNext = { album, insertionStyle ->
                                playerViewModel.playAlbumNext(album, overrideStyle = insertionStyle)
                            },
                            onAddAlbumToQueue = { album ->
                                playerViewModel.addAlbumToQueue(album)
                            },
                            useNavigationRail = useNavigationRail,
                            autoScroll = settingsUiState.discoverAutoScroll,
                            showAlbumName = settingsUiState.discoverShowAlbumName,
                            showArtistName = settingsUiState.discoverShowArtistName,
                            showYear = settingsUiState.discoverShowYear,
                            showPlayButton = settingsUiState.discoverShowPlayButton,
                            showNextButton = settingsUiState.discoverShowNextButton,
                            showQueueButton = settingsUiState.discoverShowQueueButton,
                            showBottomGradient = settingsUiState.discoverShowBottomGradient,
                            showTopGradient = settingsUiState.discoverShowTopGradient,
                            gradientStrength = settingsUiState.discoverGradientStrength,
                            gradientColorMode = settingsUiState.discoverGradientColorMode,
                            themeStateHolder = playerViewModel.themeStateHolder
                        )
                    }
                } else {
                    item(
                        key = "discover_carousel_placeholder",
                        contentType = "discover_carousel_placeholder"
                    ) {
                        DiscoverCarouselPlaceholder(
                            onRefresh = {
                                settingsViewModel.refreshLibrary()
                            }
                        )
                    }
                }

                // Seasonal: December to mid-January, until dismissed for that year.
                recapHomeCard?.let { entry ->
                    item(
                        key = "recap_home_card",
                        contentType = "recap_home_card"
                    ) {
                        RecapHomeCard(
                            entry = entry,
                            onOpen = { navController.navigateSafely(Screen.Recap.createRoute(entry.year)) },
                            onDismiss = { recapEntryViewModel.dismissHomeCard(entry.year) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }

                if (settingsUiState.showHomePlayQueue && currentQueue.isNotEmpty()) {
                    item(
                        key = "home_play_queue_section",
                        contentType = "home_play_queue_section"
                    ) {
                        val playQueueLabel = stringResource(R.string.home_play_queue_title)
                        HomePlayQueueSection(
                            queue = currentQueue,
                            currentSongId = currentSong?.id,
                            onOpenQueueClick = { playerViewModel.openQueueFromHome() },
                            onArtworkClick = { song, isCurrent ->
                                if (isCurrent) {
                                    playerViewModel.expandPlayerSheet()
                                } else {
                                    playerViewModel.showAndPlaySong(
                                        song = song,
                                        contextSongs = currentQueue,
                                        queueName = playQueueLabel,
                                        queueDescriptor = playerViewModel.activeQueueDescriptorOrNull(),
                                    )
                                }
                            },
                            onTextClick = { song ->
                                songForOptions = HomeSongOptions(
                                    song = song,
                                    queueSongs = currentQueue,
                                    queueName = playQueueLabel
                                )
                            },
                            onRemoveSong = { songId ->
                                playerViewModel.removeSongFromQueue(songId)
                            },
                            displayMode = settingsUiState.homePlayQueueDisplayMode,
                            isPlaybackPlaying = isPlaybackPlaying,
                            albumArtPaletteStyle = albumArtPaletteStyle,
                        )
                    }
                }

                if (settingsUiState.showHomeResumeQueues && allSavedQueues.any { it.trackCount > 0 }) {
                    item(
                        key = "home_resume_queues_section",
                        contentType = "home_resume_queues_section"
                    ) {
                        HomeResumeQueuesSection(
                            queues = allSavedQueues,
                            activeQueueId = currentQueueId,
                            onOpenAllQueues = { playerViewModel.openSavedQueuesOrSwitcher() },
                            onResumeQueue = { summary -> playerViewModel.resumeQueue(summary.queueId) },
                            onPeekQueue = { summary ->
                                playerViewModel.peekQueue(summary.queueId)
                                playerViewModel.openQueueFromHome(isPeek = true)
                            },
                            onTogglePin = { summary -> playerViewModel.togglePinQueue(summary.queueId) },
                            onToggleLock = { summary -> playerViewModel.toggleLockQueue(summary.queueId) },
                            onDeleteQueue = { summary -> playerViewModel.deleteQueue(summary.queueId) },
                            albumArtPaletteStyle = albumArtPaletteStyle,
                        )
                    }
                }

                if (useNavigationRail && dailyMixSongs.isNotEmpty()) {
                    if (recentlyPlayedSongs.size >= RecentlyPlayedSectionMinSongsToShow) {
                        item(
                            key = "recently_played_section",
                            contentType = "recently_played_section"
                        ) {
                            RecentlyPlayedSection(
                                songs = remember(recentlyPlayedSongs) { recentlyPlayedSongs.toImmutableList() },
                                onSongClick = onRecentSongClick,
                                onSongLongClick = { song ->
                                    songForOptions = HomeSongOptions(song, recentlyPlayedQueue, recentlyPlayedQueueName)
                                },
                                onOpenAllClick = {
                                    navController.navigateSafely(Screen.RecentlyPlayed.route)
                                },
                                themeStateHolder = playerViewModel.themeStateHolder,
                                currentSongId = currentSong?.id,
                                contentPadding = PaddingValues(start = 8.dp, end = 24.dp)
                            )
                        }
                    }

                    item(
                        key = "foldable_dashboard_row",
                        contentType = "foldable_dashboard_row"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                DailyMixSection(
                                    songs = dailyMixSongs,
                                    onClickOpen = {
                                        navController.navigateSafely(Screen.DailyMixScreen.route)
                                    },
                                    onNavigateToAlbum = { song ->
                                        navigateToSongAlbum(song, navController, playerViewModel)
                                    },
                                    onNavigateToArtist = { song ->
                                        navigateToSongArtist(song, navController, playerViewModel)
                                    },
                                    onNavigateToGenre = { song ->
                                        song.genre?.let {
                                            navController.navigateSafely(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")))
                                        }
                                    },
                                    playerViewModel = playerViewModel,
                                    topSpacing = 0.dp
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                StatsOverviewCard(
                                    state = homeStatsOverviewState,
                                    onClick = { navController.navigateSafely(Screen.Stats.route) }
                                )
                            }
                        }
                    }

                    if (homeMixPreviewSongs.isNotEmpty()) {
                        item(
                            key = "recently_added_section",
                            contentType = "recently_added_section"
                        ) {
                            RecentlyAddedSection(
                                songs = homeMixPreviewSongs,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(
                                        song = song,
                                        contextSongs = homeMixPreviewSongs,
                                        queueName = recentlyAddedQueueName,
                                        queueDescriptor = QueueContextDescriptor(
                                            queueId = QueueKey.mixRecentlyAdded(),
                                            title = recentlyAddedQueueName,
                                            sourceType = QueueSourceType.MIX,
                                            contextRef = "recently_added",
                                        ),
                                    )
                                },
                                onSongLongClick = { song ->
                                    songForOptions = HomeSongOptions(
                                        song = song,
                                        queueSongs = homeMixPreviewSongs,
                                        queueName = recentlyAddedQueueName
                                    )
                                },
                                onPlayAllClick = {
                                    homeMixPreviewSongs.firstOrNull()?.let { firstSong ->
                                        playerViewModel.showAndPlaySong(
                                            song = firstSong,
                                            contextSongs = homeMixPreviewSongs,
                                            queueName = recentlyAddedQueueName,
                                            queueDescriptor = QueueContextDescriptor(
                                                queueId = QueueKey.mixRecentlyAdded(),
                                                title = recentlyAddedQueueName,
                                                sourceType = QueueSourceType.MIX,
                                                contextRef = "recently_added",
                                            ),
                                        )
                                    }
                                },
                                currentSongId = currentSong?.id,
                                isPlaybackPlaying = isPlaybackPlaying,
                                albumArtPaletteStyle = albumArtPaletteStyle,
                                contentPadding = PaddingValues(start = 16.dp, end = 24.dp)
                            )
                        }
                    }
                } else {
                    if (dailyMixSongs.isNotEmpty()) {
                        item(
                            key = "daily_mix_section",
                            contentType = "daily_mix_section"
                        ) {
                            DailyMixSection(
                                songs = dailyMixSongs,
                                onClickOpen = {
                                    navController.navigateSafely(Screen.DailyMixScreen.route)
                                },
                                onNavigateToAlbum = { song ->
                                    navigateToSongAlbum(song, navController, playerViewModel)
                                },
                                onNavigateToArtist = { song ->
                                    navigateToSongArtist(song, navController, playerViewModel)
                                },
                                onNavigateToGenre = { song ->
                                    song.genre?.let {
                                        navController.navigateSafely(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")))
                                    }
                                },
                                playerViewModel = playerViewModel
                            )
                        }
                    }

                    if (recentlyPlayedSongs.size >= RecentlyPlayedSectionMinSongsToShow) {
                        item(
                            key = "recently_played_section",
                            contentType = "recently_played_section"
                        ) {
                            RecentlyPlayedSection(
                                songs = remember(recentlyPlayedSongs) { recentlyPlayedSongs.toImmutableList() },
                                onSongClick = onRecentSongClick,
                                onSongLongClick = { song ->
                                    songForOptions = HomeSongOptions(song, recentlyPlayedQueue, recentlyPlayedQueueName)
                                },
                                onOpenAllClick = {
                                    navController.navigateSafely(Screen.RecentlyPlayed.route)
                                },
                                themeStateHolder = playerViewModel.themeStateHolder,
                                currentSongId = currentSong?.id,
                                contentPadding = PaddingValues(start = 8.dp, end = 24.dp)
                            )
                        }
                    }

                    if (homeMixPreviewSongs.isNotEmpty()) {
                        item(
                            key = "recently_added_section",
                            contentType = "recently_added_section"
                        ) {
                            RecentlyAddedSection(
                                songs = homeMixPreviewSongs,
                                onSongClick = { song ->
                                    playerViewModel.showAndPlaySong(
                                        song = song,
                                        contextSongs = homeMixPreviewSongs,
                                        queueName = recentlyAddedQueueName,
                                        queueDescriptor = QueueContextDescriptor(
                                            queueId = QueueKey.mixRecentlyAdded(),
                                            title = recentlyAddedQueueName,
                                            sourceType = QueueSourceType.MIX,
                                            contextRef = "recently_added",
                                        ),
                                    )
                                },
                                onSongLongClick = { song ->
                                    songForOptions = HomeSongOptions(
                                        song = song,
                                        queueSongs = homeMixPreviewSongs,
                                        queueName = recentlyAddedQueueName
                                    )
                                },
                                onPlayAllClick = {
                                    homeMixPreviewSongs.firstOrNull()?.let { firstSong ->
                                        playerViewModel.showAndPlaySong(
                                            song = firstSong,
                                            contextSongs = homeMixPreviewSongs,
                                            queueName = recentlyAddedQueueName,
                                            queueDescriptor = QueueContextDescriptor(
                                                queueId = QueueKey.mixRecentlyAdded(),
                                                title = recentlyAddedQueueName,
                                                sourceType = QueueSourceType.MIX,
                                                contextRef = "recently_added",
                                            ),
                                        )
                                    }
                                },
                                currentSongId = currentSong?.id,
                                isPlaybackPlaying = isPlaybackPlaying,
                                albumArtPaletteStyle = albumArtPaletteStyle,
                                contentPadding = PaddingValues(start = 16.dp, end = 24.dp)
                            )
                        }
                    }

                    // Always shown, even before any listening history, so Stats stays reachable.
                    item(
                        key = "listening_stats_preview",
                        contentType = "listening_stats_preview"
                    ) {
                        StatsOverviewCard(
                            state = homeStatsOverviewState,
                            onClick = { navController.navigateSafely(Screen.Stats.route) }
                        )
                    }
                }
            }
        }
        if (bottomGradientHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(bottomGradientHeight)
                    .background(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.2f to Color.Transparent,
                                0.8f to MaterialTheme.colorScheme.surfaceContainerLowest,
                                1.0f to MaterialTheme.colorScheme.surfaceContainerLowest
                            )
                        )
                    )
            )
        }
    }
    if (showOptionsBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsBottomSheet = false },
            sheetState = sheetState
        ) {
            HomeOptionsBottomSheet(
                showHomePlayQueue = settingsUiState.showHomePlayQueue,
                onToggleShowHomePlayQueue = { settingsViewModel.setShowHomePlayQueue(it) },
                homePlayQueueDisplayMode = settingsUiState.homePlayQueueDisplayMode,
                onSelectHomePlayQueueDisplayMode = { settingsViewModel.setHomePlayQueueDisplayMode(it) },
                showHomeResumeQueues = settingsUiState.showHomeResumeQueues,
                onToggleShowHomeResumeQueues = { settingsViewModel.setShowHomeResumeQueues(it) },
                onNavigateToMashup = {
                    scope.launch {
                        sheetState.hide()
                    }.invokeOnCompletion {
                        if (!sheetState.isVisible) {
                            showOptionsBottomSheet = false
                            navController.navigateSafely(Screen.DJSpace.route)
                        }
                    }
                }
            )
        }
    }
    if (showStreamingProviderSheet) {
        val isNavidromeLoggedIn by streamingLoginViewModel.isNavidromeLoggedIn.collectAsStateWithLifecycle()
        val isJellyfinLoggedIn by streamingLoginViewModel.isJellyfinLoggedIn.collectAsStateWithLifecycle()
        StreamingProviderSheet(
            onDismissRequest = { showStreamingProviderSheet = false },
            isNavidromeLoggedIn = isNavidromeLoggedIn,
            onNavigateToNavidromeDashboard = {
                navController.navigateSafely(Screen.NavidromeDashboard.route)
            },
            isJellyfinLoggedIn = isJellyfinLoggedIn,
            onNavigateToJellyfinDashboard = {
                navController.navigateSafely(Screen.JellyfinDashboard.route)
            }
        )
    }
    songForOptions?.let { (song, queueSongs, queueName, playFromLibrary) ->
        RecentlyPlayedSongOptionsSheet(
            song = song,
            queueSongs = queueSongs,
            queueName = queueName,
            playFromLibrary = playFromLibrary,
            playerViewModel = playerViewModel,
            onDismiss = { songForOptions = null },
            onSongDeleted = { deletedSong ->
                recentlyPlayedSongs = recentlyPlayedSongs.withoutSong(deletedSong.id)
            },
            onNavigateToAlbum = { selectedSong ->
                navigateToSongAlbum(selectedSong, navController, playerViewModel)
            },
            onNavigateToArtist = { artistId ->
                navController.navigateSafelyReplacing(
                    route = Screen.ArtistDetail.createRoute(artistId),
                    patternToPop = Screen.ArtistDetail.route
                )
            },
            onNavigateToGenre = { selectedSong ->
                selectedSong.genre?.let {
                    navController.navigateSafely(Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")))
                }
            }
        )
    }
}

@Composable
fun SongListItemFavs(
    modifier: Modifier = Modifier,
    cardCorners: Dp = 12.dp,
    title: String,
    artist: String,
    albumArtUrl: String?,
    isPlaying: Boolean,
    isCurrentSong: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val containerColor = if (isCurrentSong) colors.primaryContainer.copy(alpha = 0.46f) else colors.surfaceContainer
    val contentColor = if (isCurrentSong) colors.primary else colors.onSurface

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(cardCorners),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(0.9f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmartImage(
                    model = albumArtUrl,
                    contentDescription = stringResource(R.string.cd_album_art_for_title, title),
                    contentScale = ContentScale.Crop,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isCurrentSong) FontWeight.Bold else FontWeight.Normal,
                        color = contentColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist, style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.7f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            if (isCurrentSong) {
                PlayingEqIcon(
                    modifier = Modifier
                        .weight(0.1f)
                        .padding(start = 8.dp)
                        .size(width = 18.dp, height = 16.dp),
                    color = colors.primary,
                    isPlaying = isPlaying
                )
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun SongListItemFavsWrapper(
    song: Song,
    playerViewModel: PlayerViewModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()

    val isThisSongPlaying = remember(song.id, stablePlayerState.currentSong?.id, stablePlayerState.isPlaying) {
        song.id == stablePlayerState.currentSong?.id
    }

    SongListItemFavs(
        modifier = modifier,
        cardCorners = 0.dp,
        title = song.title,
        artist = song.displayArtist,
        albumArtUrl = song.albumArtUriString,
        isPlaying = stablePlayerState.isPlaying,
        isCurrentSong = song.id == stablePlayerState.currentSong?.id,
        onClick = onClick
    )
}
