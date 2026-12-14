@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.drliki.MusicLi.presentation.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import androidx.window.core.layout.WindowSizeClass
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.presentation.components.CollapsibleCommonTopBar
import com.drliki.MusicLi.presentation.components.DetailHeroFloatingLayer
import com.drliki.MusicLi.presentation.components.DetailHeroPinnedActionsHeight
import com.drliki.MusicLi.presentation.components.DetailSongSelectionControls
import com.drliki.MusicLi.presentation.components.DetailSongSelectionControlsHeight
import com.drliki.MusicLi.presentation.components.DetailSongsSummary
import com.drliki.MusicLi.presentation.components.ExpressiveScrollBar
import com.drliki.MusicLi.presentation.components.HeroPlayState
import com.drliki.MusicLi.presentation.components.HybridMosaicArtwork
import com.drliki.MusicLi.presentation.components.MediaDetailHero
import com.drliki.MusicLi.presentation.components.MiniPlayerHeight
import com.drliki.MusicLi.presentation.components.PlayerSheetAwareBackHandler
import com.drliki.MusicLi.presentation.components.PlaylistBottomSheet
import com.drliki.MusicLi.presentation.components.SongInfoBottomSheet
import com.drliki.MusicLi.presentation.components.queue.QueueResumePill
import com.drliki.MusicLi.presentation.components.queue.formatQueueCursorLine
import com.drliki.MusicLi.presentation.components.rememberDetailHeroDock
import com.drliki.MusicLi.presentation.components.rememberSongCollectionMenuActions
import com.drliki.MusicLi.presentation.components.rememberSwipeToQueue
import com.drliki.MusicLi.presentation.components.resolveNavBarOccupiedHeight
import com.drliki.MusicLi.presentation.components.yearDisplayLabel
import com.drliki.MusicLi.presentation.navigation.Screen
import com.drliki.MusicLi.presentation.navigation.navigateSafely
import com.drliki.MusicLi.presentation.navigation.navigateSafelyReplacing
import com.drliki.MusicLi.presentation.selection.DetailSongSelection
import com.drliki.MusicLi.presentation.viewmodel.ArtistAlbumSection
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlaylistViewModel
import com.drliki.MusicLi.presentation.viewmodel.YearDetailViewModel
import com.drliki.MusicLi.presentation.viewmodel.collapseKey
import com.drliki.MusicLi.presentation.viewmodel.isAlbumSectionExpanded
import com.drliki.MusicLi.presentation.viewmodel.isAnyAlbumSectionExpanded
import com.drliki.MusicLi.ui.theme.LocalPixelPlayerDarkTheme
import com.drliki.MusicLi.ui.theme.LocalShowScrollbar
import com.drliki.MusicLi.ui.theme.PixelPlayerStatusBarStyle
import com.drliki.MusicLi.ui.theme.RoundedSans
import com.drliki.MusicLi.utils.formatSongCount
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun YearDetailScreen(
    year: Int,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: YearDetailViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val albumExpansionOverrides = viewModel.albumExpansionOverrides.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val selection = remember(year) { DetailSongSelection<String>() }
    val isSelectionMode = selection.isActive
    val haptic = LocalHapticFeedback.current
    val onBack: () -> Unit = {
        if (selection.isActive) selection.clear() else navController.popBackStack()
    }
    PlayerSheetAwareBackHandler(
        coordinator = playerViewModel.playerSheetBackCoordinator,
        enabled = isSelectionMode,
        onBack = selection::clear
    )

    var isTransitionFinished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        isTransitionFinished = true
    }

    val lazyListState = rememberLazyListState()
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val swipeToQueue = rememberSwipeToQueue(playerViewModel)
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = MiniPlayerHeight + systemNavBarInset + 8.dp
    val selectionBottomPadding = if (stablePlayerState.currentSong != null) {
        listBottomPadding
    } else {
        systemNavBarInset + 8.dp
    }
    val useNavigationRail = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var showYearPlaylistSheet by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val isDarkTheme = LocalPixelPlayerDarkTheme.current
    val baseColorScheme = MaterialTheme.colorScheme

    val yearColorSchemePair by viewModel.yearColorScheme.collectAsStateWithLifecycle()
    val yearColorScheme = remember(yearColorSchemePair, isDarkTheme) {
        yearColorSchemePair?.let { pair -> if (isDarkTheme) pair.dark else pair.light }
            ?: baseColorScheme
    }

    LaunchedEffect(Unit) {
        playerViewModel.collapsePlayerSheet()
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 300.dp

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }

    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    LaunchedEffect(minTopBarHeightPx, maxTopBarHeightPx) {
        val clamped = topBarHeight.value.coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
        if (clamped != topBarHeight.value) topBarHeight.snapTo(clamped)
    }
    val collapseFraction by remember(minTopBarHeightPx, maxTopBarHeightPx) {
        derivedStateOf {
            1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)
        }
    }

    var lastScrollTowardsTop by remember { mutableStateOf(true) }
    val nestedScrollConnection = remember(minTopBarHeightPx, maxTopBarHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0
                if (delta != 0f) lastScrollTowardsTop = !isScrollingDown

                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch {
                        topBarHeight.snapTo(newHeight)
                    }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val shouldExpand = lastScrollTowardsTop ||
                topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2

            val targetValue = if (shouldExpand && canExpand) {
                maxTopBarHeightPx
            } else {
                minTopBarHeightPx
            }

            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    val yearLabel = yearDisplayLabel(uiState.year)

    MaterialTheme(
        colorScheme = yearColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.nestedScroll(nestedScrollConnection)) {
                when {
                    uiState.isLoading && uiState.songs.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator()
                        }
                    }

                    uiState.error != null && uiState.songs.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = uiState.error.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }

                    else -> {
                        val songs = uiState.songs
                        val totalDurationMs = remember(songs) { songs.sumOf { it.duration } }
                        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
                        val albumSections = uiState.albumSections
                        val heroOverlapPx = with(density) { ArtistHeroHeaderOverlap.toPx() }
                        val listTopPadding = minTopBarHeight + 8.dp
                        val listTopPaddingPx = with(density) { listTopPadding.toPx() }
                        val listOffsetPx: () -> Int = {
                            (topBarHeight.value - minTopBarHeightPx - heroOverlapPx * (1f - collapseFraction))
                                .roundToInt()
                                .coerceAtLeast(0)
                        }
                        val heroDock = rememberDetailHeroDock(
                            heroTopPx = {
                                if (lazyListState.firstVisibleItemIndex == 0) {
                                    listOffsetPx() + listTopPaddingPx - lazyListState.firstVisibleItemScrollOffset
                                } else {
                                    null
                                }
                            },
                            dockStartHeroTopPx = listTopPaddingPx,
                            heroStartPadding = 16.dp,
                            collapsedBarBottom = minTopBarHeight,
                            hasBarSubtitle = true,
                            collapsedTitleEndPadding = 24.dp
                        )
                        val yearQueueDescriptor = remember(year, yearLabel) {
                            QueueKey.yearDescriptor(year, yearLabel)
                        }
                        val allQueues by playerViewModel.allQueues.collectAsStateWithLifecycle()
                        val activeQueueSummary by playerViewModel.activeQueueSummary.collectAsStateWithLifecycle()
                        val savedYearQueue = remember(allQueues, activeQueueSummary, yearQueueDescriptor.queueId) {
                            allQueues.firstOrNull {
                                it.queueId == yearQueueDescriptor.queueId &&
                                    it.trackCount > 0 &&
                                    it.queueId != activeQueueSummary?.queueId
                            }
                        }
                        val yearMenuActions = rememberSongCollectionMenuActions(
                            onAddToPlaylist = { showYearPlaylistSheet = true },
                            onPlayNext = { if (songs.isNotEmpty()) playerViewModel.addSelectedAsNext(songs) },
                            onAddToQueue = { if (songs.isNotEmpty()) playerViewModel.addSelectedToQueue(songs) },
                            onResumeQueue = savedYearQueue?.let { summary ->
                                { playerViewModel.resumeQueue(summary.queueId) }
                            },
                            resumeQueueLabel = savedYearQueue?.let { "Resume • ${formatQueueCursorLine(it)}" }
                                ?: "Resume saved queue",
                        )
                        val songIdsInScope = remember(songs) { songs.mapTo(HashSet()) { it.id } }
                        val currentSongId = stablePlayerState.currentSong?.id
                        val heroPlayState = when {
                            currentSongId == null || currentSongId !in songIdsInScope -> HeroPlayState.Idle
                            stablePlayerState.isPlaying -> HeroPlayState.Playing
                            else -> HeroPlayState.Paused
                        }
                        val onHeroShuffle: () -> Unit = {
                            if (songs.isNotEmpty()) {
                                playerViewModel.playSongsShuffled(
                                    songsToPlay = songs,
                                    queueName = yearLabel,
                                    startAtZero = true,
                                    queueDescriptor = yearQueueDescriptor,
                                )
                            }
                        }
                        val onHeroPlay: () -> Unit = {
                            if (heroPlayState == HeroPlayState.Idle) {
                                songs.firstOrNull()?.let { first ->
                                    playerViewModel.showAndPlaySong(
                                        song = first,
                                        contextSongs = songs,
                                        queueName = yearLabel,
                                        queueDescriptor = yearQueueDescriptor,
                                    )
                                }
                            } else {
                                playerViewModel.playPause()
                            }
                        }
                        val barScrimFadePx = with(density) { 24.dp.toPx() }
                        val barContainerAlpha by remember(barScrimFadePx) {
                            derivedStateOf {
                                if (lazyListState.firstVisibleItemIndex > 0) 1f
                                else (lazyListState.firstVisibleItemScrollOffset / barScrimFadePx).coerceIn(0f, 1f)
                            }
                        }
                        val visibleSections = remember(albumSections) { albumSections.filter { it.songs.isNotEmpty() } }
                        val visibleSectionKeys = remember(visibleSections) { visibleSections.map { it.collapseKey() } }
                        val albumCount = visibleSections.size
                        val albumCountLabel = if (albumCount == 1) {
                            stringResource(R.string.detail_hero_album_count_one)
                        } else {
                            stringResource(R.string.detail_hero_album_count_many, albumCount)
                        }
                        val albumsCollapsedByDefault = uiState.albumsCollapsedByDefault
                        val isSectionExpanded: (String) -> Boolean = remember(
                            albumExpansionOverrides, albumsCollapsedByDefault, albumCount
                        ) {
                            { sectionKey ->
                                isAlbumSectionExpanded(
                                    key = sectionKey,
                                    overrides = albumExpansionOverrides.value,
                                    collapsedByDefault = albumsCollapsedByDefault,
                                    sectionCount = albumCount
                                )
                            }
                        }
                        val displayedSongs = remember(isTransitionFinished) {
                            { section: ArtistAlbumSection ->
                                if (isTransitionFinished) section.songs else section.songs.take(5)
                            }
                        }
                        val visibleSongs = remember(visibleSections, visibleSectionKeys, isSectionExpanded, displayedSongs) {
                            derivedStateOf {
                                buildMap {
                                    visibleSections.forEachIndexed { index, section ->
                                        if (isSectionExpanded(visibleSectionKeys[index])) {
                                            displayedSongs(section).forEach { song -> put(song.id, song) }
                                        }
                                    }
                                }
                            }
                        }
                        val anySectionExpanded = remember(
                            albumExpansionOverrides,
                            visibleSectionKeys,
                            albumsCollapsedByDefault
                        ) {
                            derivedStateOf {
                                isAnyAlbumSectionExpanded(
                                    sectionKeys = visibleSectionKeys,
                                    overrides = albumExpansionOverrides.value,
                                    collapsedByDefault = albumsCollapsedByDefault
                                )
                            }
                        }

                        val isScrollbarEnabled = LocalShowScrollbar.current
                        val showScrollBar by remember(isScrollbarEnabled) {
                            derivedStateOf {
                                isScrollbarEnabled &&
                                    collapseFraction > 0.95f &&
                                    (lazyListState.canScrollForward || lazyListState.canScrollBackward)
                            }
                        }
                        val scrollbarInset by animateDpAsState(
                            targetValue = if (showScrollBar) 8.dp else 0.dp,
                            label = "yearScrollbarInset"
                        )

                        YearHeaderBackdrop(
                            yearLabel = yearLabel,
                            artworkUris = uiState.artworkUris,
                            collapseFraction = collapseFraction,
                            headerHeight = currentTopBarHeightDp
                        )

                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(0, listOffsetPx()) },
                            contentPadding = PaddingValues(
                                top = listTopPadding,
                                start = 16.dp,
                                end = 16.dp,
                                bottom = listBottomPadding +
                                    if (isSelectionMode) DetailSongSelectionControlsHeight else 0.dp
                            )
                        ) {
                            item(key = "year_hero", contentType = "year_hero") {
                                MediaDetailHero(
                                    title = yearLabel,
                                    metaLine = albumCountLabel.takeIf { albumCount > 0 },
                                    onShuffle = onHeroShuffle,
                                    onPlay = onHeroPlay,
                                    playState = heroPlayState,
                                    menuActions = yearMenuActions,
                                    enabled = songs.isNotEmpty(),
                                    modifier = Modifier.padding(bottom = 8.dp),
                                    dock = heroDock
                                )
                            }
                            if (savedYearQueue != null) {
                                item(key = "year_resume_queue_pill") {
                                    QueueResumePill(
                                        summary = savedYearQueue,
                                        onClick = { playerViewModel.resumeQueue(savedYearQueue.queueId) },
                                        modifier = Modifier.padding(end = scrollbarInset, bottom = 8.dp),
                                    )
                                }
                            }
                            if (songs.isNotEmpty()) {
                                item(key = "year_songs_summary", contentType = "detail_songs_summary") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp, bottom = 12.dp)
                                            .padding(end = scrollbarInset),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        DetailSongsSummary(
                                            songCount = songs.size,
                                            durationMs = totalDurationMs,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (albumCount > 1) {
                                            val anyExpanded = anySectionExpanded.value
                                            ArtistAlbumsExpandAllButton(
                                                anyExpanded = anyExpanded,
                                                onClick = { viewModel.setAllAlbumSectionsExpanded(!anyExpanded) }
                                            )
                                        }
                                    }
                                }
                            }
                            visibleSections.forEachIndexed { index, section ->
                                val sectionKey = visibleSectionKeys[index]
                                val isFirstSection = index == 0
                                val isLastSection = index == visibleSections.lastIndex
                                val isExpanded = isSectionExpanded(sectionKey)
                                val sectionSongs = displayedSongs(section)

                                item(
                                    key = "${sectionKey}_header",
                                    contentType = "year_section_header"
                                ) {
                                    CollapsibleAlbumSectionHeader(
                                        modifier = Modifier.padding(end = scrollbarInset),
                                        section = section,
                                        isExpanded = isExpanded,
                                        isFirstSection = isFirstSection,
                                        isLastSection = isLastSection,
                                        onToggleExpanded = {
                                            viewModel.setAlbumSectionExpanded(sectionKey, !isExpanded)
                                        },
                                        onOpenAlbum = {
                                            if (section.albumId != 0L && section.albumId != -1L) {
                                                navController.navigateSafely(
                                                    Screen.AlbumDetail.createRoute(section.albumId)
                                                )
                                            }
                                        },
                                        onPlayAlbum = {
                                            section.songs.firstOrNull()?.let { firstSong ->
                                                val sectionDescriptor = if (section.albumId > 0L) {
                                                    QueueKey.albumDescriptor(section.albumId, section.title)
                                                } else {
                                                    yearQueueDescriptor
                                                }
                                                playerViewModel.showAndPlaySong(
                                                    song = firstSong,
                                                    contextSongs = section.songs,
                                                    queueName = sectionDescriptor.title,
                                                    queueDescriptor = sectionDescriptor,
                                                )
                                            }
                                        }
                                    )
                                }

                                if (isExpanded) {
                                    item(
                                        key = "${sectionKey}_song_group_spacer",
                                        contentType = "year_section_spacer"
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(durationMillis = 160),
                                                    fadeOutSpec = tween(durationMillis = 120),
                                                    placementSpec = tween(durationMillis = 180)
                                                )
                                                .padding(end = scrollbarInset)
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f))
                                        )
                                    }

                                    itemsIndexed(
                                        items = sectionSongs,
                                        key = { songIndex, song -> "${sectionKey}_song_${song.id}_$songIndex" },
                                        contentType = { _, _ -> "year_section_song" }
                                    ) { songIndex, song ->
                                        ArtistAlbumSectionSongItem(
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = tween(durationMillis = 180),
                                                    fadeOutSpec = tween(durationMillis = 120),
                                                    placementSpec = tween(durationMillis = 200)
                                                )
                                                .padding(end = scrollbarInset),
                                            song = song,
                                            songIndex = songIndex,
                                            songCount = section.songs.size,
                                            isLastSection = isLastSection,
                                            isCurrentSong = stablePlayerState.currentSong?.id == song.id,
                                            isPlaying = stablePlayerState.isPlaying,
                                            isSelected = song.id in selection.keys,
                                            isSelectionMode = isSelectionMode,
                                            onSelectSong = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selection.toggle(song.id)
                                            },
                                            onSongClick = {
                                                val sectionDescriptor = if (section.albumId > 0L) {
                                                    QueueKey.albumDescriptor(section.albumId, section.title)
                                                } else {
                                                    yearQueueDescriptor
                                                }
                                                playerViewModel.showAndPlaySong(
                                                    song = song,
                                                    contextSongs = section.songs,
                                                    queueName = sectionDescriptor.title,
                                                    queueDescriptor = sectionDescriptor,
                                                )
                                            },
                                            onSwipeToQueue = swipeToQueue?.let { { it(song) } },
                                            onMoreOptionsClick = {
                                                playerViewModel.selectSongForInfo(song)
                                                showSongInfoBottomSheet = true
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (showScrollBar) {
                            ExpressiveScrollBar(
                                listState = lazyListState,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(
                                        top = minTopBarHeight + DetailHeroPinnedActionsHeight + 4.dp,
                                        bottom = listBottomPadding +
                                            if (isSelectionMode) DetailSongSelectionControlsHeight else 0.dp
                                    )
                            )
                        }

                        YearDetailTopBar(
                            yearLabel = yearLabel,
                            songsCount = songs.size,
                            collapseFraction = collapseFraction,
                            titleAlpha = heroDock.barTitleAlpha,
                            subtitleAlpha = heroDock.barSubtitleAlpha,
                            containerAlpha = maxOf(barContainerAlpha, heroDock.barContainerAlpha),
                            headerHeight = currentTopBarHeightDp,
                            onBackPressed = onBack
                        )

                        DetailHeroFloatingLayer(
                            title = yearLabel,
                            dock = heroDock,
                            listState = lazyListState,
                            onShuffle = onHeroShuffle,
                            onPlay = onHeroPlay,
                            menuActions = yearMenuActions,
                            playState = heroPlayState,
                            enabled = songs.isNotEmpty(),
                            metaLine = albumCountLabel.takeIf { albumCount > 0 }
                        )

                        DetailSongSelectionControls(
                            selection = selection,
                            visibleSongs = { visibleSongs.value },
                            favoriteSongIds = favoriteIds,
                            playerViewModel = playerViewModel,
                            playlistViewModel = playlistViewModel,
                            bottomBarHeight = bottomBarHeightDp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = selectionBottomPadding)
                        )
                    }
                }
            }
        }
    }

    if (showYearPlaylistSheet && uiState.songs.isNotEmpty()) {
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        val yearSongs = remember(uiState.songs) { uiState.songs.toImmutableList() }
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = yearSongs,
            onDismiss = { showYearPlaylistSheet = false },
            bottomBarHeight = bottomBarHeightDp,
            playerViewModel = playerViewModel,
        )
    }

    if (showSongInfoBottomSheet && selectedSongForInfo != null) {
        val currentSong = selectedSongForInfo
        val isFavorite = remember(currentSong?.id, favoriteIds) {
            currentSong?.let { favoriteIds.contains(it.id) } ?: false
        }
        if (currentSong != null) {
            val removeFromListTrigger = remember(uiState.songs) {
                { viewModel.removeSongFromAlbumSection(currentSong.id) }
            }
            SongInfoBottomSheet(
                song = currentSong,
                isFavorite = isFavorite,
                onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(currentSong) },
                onDismiss = { showSongInfoBottomSheet = false },
                onPlaySong = {
                    playerViewModel.showAndPlaySong(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToQueue = {
                    playerViewModel.addSongToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddNextToQueue = {
                    playerViewModel.addSongNextToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToPlayList = { showPlaylistBottomSheet = true },
                onDeleteFromDevice = playerViewModel::deleteFromDevice,
                onNavigateToAlbum = {
                    navController.navigateSafelyReplacing(
                        route = Screen.AlbumDetail.createRoute(currentSong.albumId),
                        patternToPop = Screen.AlbumDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtist = {
                    navController.navigateSafelyReplacing(
                        route = Screen.ArtistDetail.createRoute(currentSong.artistId),
                        patternToPop = Screen.ArtistDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtistById = { artistId ->
                    navController.navigateSafelyReplacing(
                        route = Screen.ArtistDetail.createRoute(artistId),
                        patternToPop = Screen.ArtistDetail.route
                    )
                    showSongInfoBottomSheet = false
                },
                onNavigateToGenre = {
                    currentSong.genre?.let {
                        navController.navigateSafelyReplacing(
                            route = Screen.GenreDetail.createRoute(java.net.URLEncoder.encode(it, "UTF-8")),
                            patternToPop = Screen.GenreDetail.route
                        )
                    }
                    showSongInfoBottomSheet = false
                },
                onEditSong = { newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate, customMetadataChanges ->
                    playerViewModel.editSongMetadata(
                        currentSong,
                        newTitle,
                        newArtist,
                        newAlbum,
                        newAlbumArtist,
                        newComposer,
                        newGenre,
                        newLyrics,
                        newTrackNumber,
                        newDiscNumber,
                        replayGainTrackGainDb,
                        replayGainAlbumGainDb,
                        coverArtUpdate,
                        customMetadataChanges
                    )
                },
                removeFromListTrigger = removeFromListTrigger
            )
            if (showPlaylistBottomSheet) {
                val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
                PlaylistBottomSheet(
                    playlistUiState = playlistUiState,
                    songs = persistentListOf(currentSong),
                    onDismiss = { showPlaylistBottomSheet = false },
                    bottomBarHeight = bottomBarHeightDp,
                    playerViewModel = playerViewModel,
                )
            }
        }
    }
}

@Composable
private fun YearHeaderBackdrop(
    yearLabel: String,
    artworkUris: List<String>,
    collapseFraction: Float,
    headerHeight: Dp
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val expandedContentAlpha = 1f - (collapseFraction * 2f).coerceIn(0f, 1f)
    if (expandedContentAlpha <= 0.01f) return
    val headerOverlayBrush = remember(surfaceColor, expandedContentAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                surfaceColor.copy(alpha = 0.24f * expandedContentAlpha),
                surfaceColor.copy(alpha = 0.84f * expandedContentAlpha),
                surfaceColor
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
            .clipToBounds()
    ) {
        HybridMosaicArtwork(
            artworkUris = artworkUris,
            contentDescription = stringResource(R.string.cd_year_artwork, yearLabel),
            showQuickPlay = false,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = expandedContentAlpha },
            emptyContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(headerOverlayBrush)
        )
    }
}

@Composable
private fun YearDetailTopBar(
    yearLabel: String,
    songsCount: Int,
    collapseFraction: Float,
    titleAlpha: Float,
    subtitleAlpha: Float,
    containerAlpha: Float,
    headerHeight: Dp,
    onBackPressed: () -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val statusBarColor =
        if (LocalPixelPlayerDarkTheme.current) Color.Black.copy(alpha = 0.6f)
        else Color.White.copy(alpha = 0.4f)
    val solidAlpha = (collapseFraction * 2f).coerceIn(0f, 1f)
    val statusBarBrush = remember(statusBarColor) {
        Brush.verticalGradient(colors = listOf(statusBarColor, Color.Transparent))
    }
    val expandedStatusBarFallback = remember(statusBarColor, surfaceColor) {
        statusBarColor.compositeOver(surfaceColor)
    }
    val fallbackStatusBarColor = remember(expandedStatusBarFallback, surfaceColor, solidAlpha) {
        lerpColor(expandedStatusBarFallback, surfaceColor, solidAlpha)
    }

    PixelPlayerStatusBarStyle(color = fallbackStatusBarColor)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(statusBarBrush)
                .align(Alignment.TopCenter)
        )

        CollapsibleCommonTopBar(
            title = yearLabel,
            subtitle = formatSongCount(songsCount),
            collapseFraction = collapseFraction,
            headerHeight = headerHeight,
            onBackClick = onBackPressed,
            containerColor = surfaceColor.copy(alpha = containerAlpha * solidAlpha),
            collapsedTitleStartPadding = 68.dp,
            expandedTitleStartPadding = 24.dp,
            collapsedTitleEndPadding = 24.dp,
            expandedTitleEndPadding = 24.dp,
            containerHeightRange = 112.dp to 56.dp,
            titleStyle = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = RoundedSans,
                fontWeight = FontWeight.SemiBold,
                textGeometricTransform = TextGeometricTransform(scaleX = 1.08f)
            ),
            titleScaleRange = 1f to 1f,
            titleFontSizeRange = 30.sp to 18.sp,
            maxLines = 1,
            collapsedSubtitleMaxLines = 1,
            expandedSubtitleMaxLines = 1,
            contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = titleAlpha),
            subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = subtitleAlpha),
            fadeSubtitleOnCollapse = false,
            syncStatusBarWithContainer = false
        )
    }
}
