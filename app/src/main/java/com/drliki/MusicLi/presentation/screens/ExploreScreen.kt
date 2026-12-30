package com.drliki.MusicLi.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.explore.EXPLORE_LANGUAGE_OPTIONS
import com.drliki.MusicLi.data.explore.ExploreAlbum
import com.drliki.MusicLi.data.explore.ExploreArtist
import com.drliki.MusicLi.data.explore.ExploreDownloadItem
import com.drliki.MusicLi.data.explore.ExploreDownloadStatus
import com.drliki.MusicLi.data.explore.ExploreMoodItem
import com.drliki.MusicLi.data.explore.ExplorePlaylist
import com.drliki.MusicLi.data.explore.ExploreSong
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.presentation.components.MiniPlayerHeight
import com.drliki.MusicLi.presentation.components.SongInfoBottomSheet
import com.drliki.MusicLi.presentation.components.explore.ExploreArtistCircleRail
import com.drliki.MusicLi.presentation.components.explore.ExploreCardItem
import com.drliki.MusicLi.presentation.components.explore.ExploreFeedShimmerSkeleton
import com.drliki.MusicLi.presentation.components.explore.ExploreHeaderAction
import com.drliki.MusicLi.presentation.components.explore.ExplorePickRail
import com.drliki.MusicLi.presentation.components.explore.ExplorePlaylistPocketSheet
import com.drliki.MusicLi.presentation.components.explore.ExploreSeeAllScreen
import com.drliki.MusicLi.presentation.components.explore.ExploreShelfHeader
import com.drliki.MusicLi.presentation.components.explore.ExploreTintedTileRail
import com.drliki.MusicLi.presentation.components.explore.ExploreVinylMixRail
import com.drliki.MusicLi.presentation.components.explore.LocalExplorePaletteStyle
import com.drliki.MusicLi.presentation.components.explore.exploreBounceClick
import com.drliki.MusicLi.presentation.components.explore.hapticPress
import com.drliki.MusicLi.presentation.components.explore.prefetchExploreCardColors
import com.drliki.MusicLi.presentation.components.explore.pressScale
import com.drliki.MusicLi.presentation.components.explore.rememberExploreCardColors
import com.drliki.MusicLi.presentation.components.explore.rememberScrollStretch
import com.drliki.MusicLi.presentation.components.explore.scrollStretch
import com.drliki.MusicLi.presentation.components.explore.tiltOnPress
import com.drliki.MusicLi.presentation.components.queue.QueueResumePill
import com.drliki.MusicLi.presentation.components.rememberModalSheetState
import com.drliki.MusicLi.presentation.viewmodel.ExploreDetailState
import com.drliki.MusicLi.presentation.viewmodel.ExploreFilterTab
import com.drliki.MusicLi.presentation.viewmodel.ExploreSeeAllKind
import com.drliki.MusicLi.presentation.viewmodel.ExploreSeeAllState
import com.drliki.MusicLi.presentation.viewmodel.ExploreViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlaylistViewModel
import com.drliki.MusicLi.presentation.viewmodel.sharedPlayerViewModel
import com.drliki.MusicLi.data.model.isSmartPlaylist
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import java.util.Locale

private val EXPLORE_LANGUAGES = EXPLORE_LANGUAGE_OPTIONS

/** PixelMusic-style animated pill for the language selector row. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExploreLanguagePill(
    language: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionScheme = remember { MotionScheme.expressive() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.tertiary
        else MaterialTheme.colorScheme.surface,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "LangPillContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onTertiary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "LangPillContent",
    )
    val iconSlotWidth by animateDpAsState(
        targetValue = if (selected) 22.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "LangPillIconWidth",
    )
    val iconProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "LangPillIconProgress",
    )
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        color = containerColor,
        border = if (selected) null else BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .hapticPress(interactionSource)
            .pressScale(interactionSource, pressedScale = 0.94f),
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (selected) 12.dp else 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconSlotWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(iconSlotWidth)
                        .graphicsLayer {
                            alpha = iconProgress
                            scaleX = 0.6f + 0.4f * iconProgress
                            scaleY = 0.6f + 0.4f * iconProgress
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = language,
                color = contentColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExploreScreen(
    paddingValuesParent: PaddingValues,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (String) -> Unit = {},
    pendingArtistRequest: PlayerViewModel.ExploreArtistNavigationRequest? = null,
    onConsumeArtistRequest: () -> Unit = {},
    pendingAlbumRequest: PlayerViewModel.ExploreAlbumNavigationRequest? = null,
    onConsumeAlbumRequest: () -> Unit = {},
    pendingDeepLink: com.drliki.MusicLi.data.explore.ExploreDeepLink? = null,
    onConsumeDeepLink: () -> Unit = {},
    playerViewModel: PlayerViewModel = sharedPlayerViewModel(),
    exploreViewModel: ExploreViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
) {
    val uiState by exploreViewModel.uiState.collectAsStateWithLifecycle()
    val detailState by exploreViewModel.detailState.collectAsStateWithLifecycle()
    val seeAllState by exploreViewModel.seeAllState.collectAsStateWithLifecycle()
    val downloads by exploreViewModel.downloads.collectAsStateWithLifecycle()
    val downloadedIds by exploreViewModel.downloadedSongIds.collectAsStateWithLifecycle()
    val optionsState by exploreViewModel.optionsState.collectAsStateWithLifecycle()
    val allQueues by playerViewModel.allQueues.collectAsStateWithLifecycle()
    val activeQueueSummary by playerViewModel.activeQueueSummary.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val playerUiState by playerViewModel.playerUiState.collectAsStateWithLifecycle()
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val albumArtPaletteStyle by playerViewModel.albumArtPaletteStyle.collectAsStateWithLifecycle()
    val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
    val currentYear = remember { java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) }
    val snackbarHostState = remember { SnackbarHostState() }
    var playlistPickerSongs by remember { mutableStateOf<List<ExploreSong>?>(null) }
    var savePlaylistPromptTarget by remember { mutableStateOf<Pair<ExplorePlaylist, List<ExploreSong>>?>(null) }
    var savePlaylistDuplicate by remember { mutableStateOf<Triple<ExplorePlaylist, List<ExploreSong>, com.drliki.MusicLi.data.model.Playlist>?>(null) }
    var trendingInfoSong by remember { mutableStateOf<ExploreSong?>(null) }
    val savedExploreQueue = remember(allQueues, activeQueueSummary) {
        allQueues.firstOrNull {
            it.queueId == QueueKey.explore() &&
                it.trackCount > 0 &&
                it.queueId != activeQueueSummary?.queueId
        }
    }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current

    LaunchedEffect(exploreViewModel) {
        exploreViewModel.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    LaunchedEffect(uiState.feed) {
        val feed = uiState.feed
        val artworkUrls = buildList {
            feed.trendingSongs.forEach { (it.artworkUrl ?: it.thumbnailUrl)?.let(::add) }
            feed.topAlbums.forEach { it.artworkUrl?.let(::add) }
            feed.featuredPlaylists.forEach { it.artworkUrl?.let(::add) }
            feed.popularPlaylists.forEach { it.artworkUrl?.let(::add) }
            feed.topArtists.forEach { it.artworkUrl?.let(::add) }
            feed.dynamicShelves.forEach { s ->
                s.songs.firstOrNull()?.artworkUrl?.let(::add)
                s.albums.firstOrNull()?.artworkUrl?.let(::add)
                s.playlists.firstOrNull()?.artworkUrl?.let(::add)
            }
        }
        if (artworkUrls.isNotEmpty()) {
            prefetchExploreCardColors(context, artworkUrls)
        }
    }

    LaunchedEffect(uiState.searchResults) {
        val res = uiState.searchResults
        val urls = buildList {
            res.songs.forEach { (it.artworkUrl ?: it.thumbnailUrl)?.let(::add) }
            res.albums.forEach { it.artworkUrl?.let(::add) }
            res.playlists.forEach { it.artworkUrl?.let(::add) }
            res.artists.forEach { it.artworkUrl?.let(::add) }
        }
        if (urls.isNotEmpty()) {
            prefetchExploreCardColors(context, urls)
        }
    }

    LaunchedEffect(pendingArtistRequest) {
        val req = pendingArtistRequest ?: return@LaunchedEffect
        exploreViewModel.openArtistFromStream(req.saavnSongId, req.artistName)
        onConsumeArtistRequest()
    }

    LaunchedEffect(pendingAlbumRequest) {
        val req = pendingAlbumRequest ?: return@LaunchedEffect
        exploreViewModel.openAlbumFromStream(req.saavnSongId, req.albumName, req.artistName)
        onConsumeAlbumRequest()
    }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        exploreViewModel.openDeepLink(
            deepLink = link,
            onPlaySong = { song ->
                scope.launch {
                    val kbps = exploreViewModel.currentPreferredBitrateKbps()
                    val resolved = exploreViewModel.resolvePlayableSong(song)
                    val playerSong = resolved.toPlayerSong(kbps)
                    if (playerSong.contentUriString.isNotBlank()) {
                        playerViewModel.showAndPlaySong(
                            song = playerSong,
                            contextSongs = listOf(playerSong),
                            queueName = resolved.title,
                            queueDescriptor = QueueKey.exploreDescriptor("Explore"),
                        )
                    }
                }
            },
            onError = { msg -> playerViewModel.sendToast(msg) },
        )
        onConsumeDeepLink()
    }

    val activeDownloadCount = downloads.count {
        it.status == ExploreDownloadStatus.QUEUED || it.status == ExploreDownloadStatus.DOWNLOADING
    }
    val activeQueueId = activeQueueSummary?.queueId ?: ""
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val streamSongsWithDescriptor: (List<ExploreSong>, ExploreSong, String, QueueContextDescriptor) -> Unit =
        { queue, startSong, queueName, descriptor ->
            scope.launch {
                val kbps = exploreViewModel.currentPreferredBitrateKbps()
                // Resolve tapped song first for instant playback (4-E / B8)
                val resolvedStart = exploreViewModel.resolvePlayableSong(startSong)
                val startPlayerSong = resolvedStart.toPlayerSong(kbps)
                if (startPlayerSong.contentUriString.isBlank()) return@launch
                playerViewModel.showAndPlaySong(
                    song = startPlayerSong,
                    contextSongs = listOf(startPlayerSong),
                    queueName = queueName,
                    queueDescriptor = descriptor,
                )
                if (queue.size > 1) {
                    val resolvedQueue = exploreViewModel.resolvePlayableQueue(queue)
                    val playerSongs = resolvedQueue
                        .filter { it.selectStreamUrl(kbps) != null }
                        .map { it.toPlayerSong(kbps) }
                    if (playerSongs.size > 1) {
                        val activeStart = playerSongs.firstOrNull { it.id == startPlayerSong.id } ?: startPlayerSong
                        playerViewModel.showAndPlaySong(
                            song = activeStart,
                            contextSongs = playerSongs,
                            queueName = queueName,
                            queueDescriptor = descriptor,
                        )
                    }
                }
            }
        }

    val streamSongs: (List<ExploreSong>, ExploreSong, String) -> Unit = { queue, startSong, queueName ->
        streamSongsWithDescriptor(queue, startSong, queueName, QueueKey.exploreDescriptor("Explore"))
    }

    val enqueueSong: (ExploreSong, Boolean) -> Unit = { song, playNext ->
        scope.launch {
            val kbps = exploreViewModel.currentPreferredBitrateKbps()
            val resolved = exploreViewModel.resolvePlayableSong(song)
            val playerSong = resolved.toPlayerSong(kbps)
            if (playerSong.contentUriString.isNotBlank()) {
                val exploreQueueId = QueueKey.explore()
                val currentActiveId = playerViewModel.playerUiState.value.currentQueueId
                when {
                    currentActiveId == exploreQueueId -> {
                        if (playNext) {
                            playerViewModel.addSongNextToQueue(playerSong)
                        } else {
                            playerViewModel.addSongToQueue(playerSong)
                            playerViewModel.sendToast(context.getString(R.string.toast_added_to_queue))
                        }
                    }
                    currentActiveId.isBlank() -> {
                        playerViewModel.showAndPlaySong(
                            song = playerSong,
                            contextSongs = listOf(playerSong),
                            queueName = "Explore",
                            queueDescriptor = QueueKey.exploreDescriptor("Explore"),
                        )
                    }
                    allQueues.any { it.queueId == exploreQueueId } -> {
                        playerViewModel.addSongsToSpecificQueue(
                            targetQueueId = exploreQueueId,
                            songs = listOf(playerSong),
                            playNext = playNext,
                        )
                    }
                    else -> {
                        playerViewModel.multiQueueCoordinator.multiQueueRepository.saveOrUpdateQueue(
                            descriptor = QueueKey.exploreDescriptor("Explore"),
                            activeSongs = listOf(playerSong),
                            originalSongs = listOf(playerSong),
                            currentIndex = 0,
                            currentPositionMs = 0L,
                            markActive = false,
                        )
                        playerViewModel.sendToast(
                            context.getString(
                                if (playNext) R.string.toast_playing_next else R.string.toast_added_to_queue
                            )
                        )
                    }
                }
            }
        }
    }

    val openArtistFromExplore: (ExploreSong, String?) -> Unit = { song, artistName ->
        exploreViewModel.openArtistFromStream(
            saavnSongId = song.id,
            artistName = artistName?.takeIf { it.isNotBlank() } ?: song.artist,
        )
    }

    val openAlbumFromExplore: (ExploreSong) -> Unit = { song ->
        if (song.albumId.isNotBlank()) {
            exploreViewModel.openAlbum(
                ExploreAlbum(
                    id = song.albumId,
                    title = song.albumName.ifBlank { song.title },
                    artist = song.artist,
                    year = song.year,
                    language = song.language,
                    songCount = 0,
                    artworkUrl = song.artworkUrl ?: song.thumbnailUrl,
                )
            )
        } else {
            exploreViewModel.openAlbumFromStream(song.id, song.albumName, song.artist)
        }
    }

    val pullToRefreshState = rememberPullToRefreshState()
    val isRefreshing = uiState.isRefreshingFeed
    val feedListState = rememberLazyListState()
    val scrollStretch = rememberScrollStretch(feedListState)
    val currentPlayingSaavnId = stablePlayerState.currentSong?.id?.removePrefix("saavn_")
    val isPlayerPlaying = stablePlayerState.isPlaying

    val openPlaylistPickerForSong: (ExploreSong) -> Unit = { song ->
        playlistPickerSongs = listOf(song)
    }

    val startRadioForSong: (ExploreSong) -> Unit = { song ->
        val activeIds = playerUiState.currentPlaybackQueue
            .map { it.id.removePrefix("saavn_") }
            .toSet()
        exploreViewModel.startRadio(
            seed = song,
            activeQueueIds = activeIds,
            onReady = { radioSongs ->
                if (radioSongs.size <= 1) {
                    playerViewModel.sendToast(context.getString(R.string.explore_radio_empty))
                } else {
                    playerViewModel.sendToast(context.getString(R.string.explore_radio_started, song.title))
                }
                streamSongsWithDescriptor(
                    radioSongs,
                    song,
                    "Radio: ${song.title}",
                    QueueKey.exploreDescriptor("Radio: ${song.title}"),
                )
            },
        )
    }

    val shuffleSongsWithDescriptor: (List<ExploreSong>, String, QueueContextDescriptor) -> Unit =
        { queue, queueName, descriptor ->
            scope.launch {
                val kbps = exploreViewModel.currentPreferredBitrateKbps()
                val resolvedQueue = exploreViewModel.resolvePlayableQueue(queue)
                    .filter { it.selectStreamUrl(kbps) != null }
                    .map { it.toPlayerSong(kbps) }
                if (resolvedQueue.isNotEmpty()) {
                    playerViewModel.playSongsShuffled(
                        songsToPlay = resolvedQueue,
                        queueName = queueName,
                        queueDescriptor = descriptor,
                    )
                }
            }
        }

    val performSaveExplorePlaylist: (ExplorePlaylist, List<ExploreSong>, String, String?, Boolean) -> Unit =
        { playlist, songs, targetName, existingIdToUpdate, mergeWithExisting ->
            scope.launch {
                val kbps = exploreViewModel.currentPreferredBitrateKbps()
                val resolved = exploreViewModel.resolvePlayableQueue(songs)
                    .map { it.toPlayerSong(kbps) }
                playlistViewModel.saveExplorePlaylist(
                    name = targetName,
                    artworkUrl = playlist.artworkUrl,
                    songsToSnapshot = resolved,
                    existingPlaylistIdToUpdate = existingIdToUpdate,
                    mergeWithExisting = mergeWithExisting,
                    onSaved = { savedId, savedName ->
                        scope.launch {
                            val messageRes = if (existingIdToUpdate != null) {
                                R.string.explore_save_playlist_updated
                            } else {
                                R.string.explore_save_playlist_saved
                            }
                            val result = snackbarHostState.showSnackbar(
                                message = context.getString(messageRes, savedName),
                                actionLabel = context.getString(R.string.explore_save_playlist_open),
                                duration = SnackbarDuration.Short,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                exploreViewModel.dismissDetail()
                                onOpenPlaylist(savedId)
                            }
                        }
                    },
                )
            }
        }

    val requestSaveExplorePlaylist: (ExplorePlaylist, List<ExploreSong>, String?) -> Unit =
        { playlist, songs, overrideName ->
            val desiredName = (overrideName ?: playlist.title).trim().ifBlank { "Explore Playlist" }
            val existing = playlistUiState.playlists.firstOrNull {
                !it.isSmartPlaylist && it.name.equals(desiredName, ignoreCase = true)
            }
            if (existing != null) {
                savePlaylistDuplicate = Triple(playlist.copy(title = desiredName), songs, existing)
            } else {
                performSaveExplorePlaylist(playlist, songs, desiredName, null, false)
            }
        }

    val onSavePlaylistClicked: (ExplorePlaylist, List<ExploreSong>) -> Unit = { playlist, songs ->
        if (optionsState.promptSavePlaylist) {
            savePlaylistPromptTarget = playlist to songs
        } else {
            requestSaveExplorePlaylist(playlist, songs, null)
        }
    }

    CompositionLocalProvider(LocalExplorePaletteStyle provides albumArtPaletteStyle) {
    Box(modifier = Modifier.fillMaxSize()) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = exploreViewModel::refreshExplore,
        state = pullToRefreshState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullToRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusBarTop + 8.dp),
            )
        },
    ) {
        LazyColumn(
            state = feedListState,
            modifier = Modifier
                .fillMaxSize()
                .scrollStretch(scrollStretch),
            contentPadding = PaddingValues(
                top = statusBarTop + 12.dp,
                bottom = paddingValuesParent.calculateBottomPadding() + navBarBottom + MiniPlayerHeight + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Header row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.explore_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = exploreViewModel::refreshExplore,
                            enabled = !uiState.isLoadingFeed && !uiState.isRefreshingFeed,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.home_empty_placeholder_refresh),
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onOpenDownloads,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                        ) {
                            BadgedBox(
                                badge = {
                                    if (activeDownloadCount > 0) {
                                        Badge { Text("$activeDownloadCount") }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = stringResource(R.string.explore_downloads_title),
                                )
                            }
                        }
                        FilledIconButton(
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            onClick = onOpenSettings,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.rounded_settings_24),
                                contentDescription = stringResource(R.string.presentation_batch_d_open_settings_cd),
                            )
                        }
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = exploreViewModel::onQueryChange,
                    placeholder = {
                        Text(
                            stringResource(R.string.explore_search_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (uiState.query.isNotEmpty()) {
                            IconButton(onClick = exploreViewModel::clearSearch) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            exploreViewModel.submitSearch()
                        }
                    ),
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }

            if (savedExploreQueue != null) {
                item(key = "explore_resume_queue_pill") {
                    QueueResumePill(
                        summary = savedExploreQueue,
                        onClick = { playerViewModel.resumeQueue(savedExploreQueue.queueId) },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            // Multi-select Language chips stay visible on Home AND during Search (1C, Q3-A)
            item(key = "explore_language_chips") {
                val langListState = rememberLazyListState()
                val motionScheme = remember { MotionScheme.expressive() }
                LazyRow(
                    state = langListState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(EXPLORE_LANGUAGES, key = { it }) { language ->
                        val isSelected = if (language.equals("All", ignoreCase = true)) {
                            uiState.selectedLanguages.isEmpty()
                        } else {
                            language.lowercase() in uiState.selectedLanguages
                        }
                        ExploreLanguagePill(
                            language = language,
                            selected = isSelected,
                            onClick = { exploreViewModel.toggleLanguage(language) },
                            modifier = Modifier.animateItem(
                                placementSpec = motionScheme.fastSpatialSpec()
                            ),
                        )
                    }
                }
            }

            if (uiState.query.isBlank()) {
                // Vertical Recent searches
                if (uiState.recentSearches.isNotEmpty()) {
                    item {
                        ExploreRecentSearchesSection(
                            recentSearches = uiState.recentSearches,
                            onSearchClick = { recent -> exploreViewModel.submitSearch(recent) },
                            onRemoveClick = exploreViewModel::removeRecentSearch,
                            onClearAllClick = exploreViewModel::clearRecentSearches,
                        )
                    }
                }

                if (uiState.isLoadingFeed) {
                    item(key = "explore_loading_skeleton") {
                        ExploreFeedShimmerSkeleton()
                    }
                } else if (uiState.feedError != null) {
                    item {
                        ExploreErrorCard(
                            message = uiState.feedError.orEmpty(),
                            onRetry = { exploreViewModel.loadFeed(forceRefresh = true) },
                        )
                    }
                } else {
                    val feed = uiState.feed
                    if (feed.trendingSongs.isNotEmpty()) {
                        val trendingCards = feed.trendingSongs.map { s ->
                            val isCurrent = currentPlayingSaavnId == s.id
                            val dl = downloads.firstOrNull { it.song.id == s.id }
                            val isDownloading = dl?.status == ExploreDownloadStatus.QUEUED ||
                                dl?.status == ExploreDownloadStatus.DOWNLOADING
                            ExploreCardItem(
                                key = s.id,
                                title = s.title,
                                subtitle = s.artist,
                                artworkUrl = s.artworkUrl ?: s.thumbnailUrl,
                                badge = when {
                                    s.explicitContent -> "E"
                                    s.year >= currentYear -> "NEW"
                                    else -> null
                                },
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlayerPlaying,
                                isDownloaded = downloadedIds.contains(s.id),
                                isDownloading = isDownloading,
                                downloadProgress = dl?.progress,
                            )
                        }
                        item(key = "explore_trending_header") {
                            ExploreShelfHeader(
                                title = "Trending Songs",
                                subtitle = "Hot tracks playing now",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Trending Songs",
                                            subtitle = uiState.selectedLanguage,
                                            kind = ExploreSeeAllKind.SONGS,
                                            paginationQuery = if (uiState.selectedLanguages.isEmpty()) "trending hits" else "${uiState.selectedLanguages.first()} hits",
                                            songs = feed.trendingSongs,
                                            isRanked = true,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "explore_trending_rail") {
                            ExplorePickRail(
                                items = trendingCards,
                                onItemClick = { index ->
                                    feed.trendingSongs.getOrNull(index)?.let { song ->
                                        streamSongs(feed.trendingSongs, song, "Explore: Trending")
                                    }
                                },
                                onItemDownloadClick = { index ->
                                    feed.trendingSongs.getOrNull(index)?.let { song ->
                                        exploreViewModel.downloadSong(song)
                                    }
                                },
                                onItemMoreClick = { index ->
                                    trendingInfoSong = feed.trendingSongs.getOrNull(index)
                                },
                            )
                        }
                    }

                    if (feed.topAlbums.isNotEmpty()) {
                        val albumCards = feed.topAlbums.map { album ->
                            val isCurrent = activeQueueId == QueueKey.exploreAlbumDescriptor(album.id, album.title).queueId
                            ExploreCardItem(
                                key = album.id,
                                title = album.title,
                                subtitle = album.artist,
                                artworkUrl = album.artworkUrl,
                                badge = album.year.takeIf { it >= currentYear }?.let { "NEW" },
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlayerPlaying,
                            )
                        }
                        item(key = "explore_albums_header") {
                            ExploreShelfHeader(
                                title = "Top Albums",
                                subtitle = "Popular albums & EPs",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Top Albums",
                                            subtitle = uiState.selectedLanguage,
                                            kind = ExploreSeeAllKind.ALBUMS,
                                            paginationQuery = if (uiState.selectedLanguages.isEmpty()) "top albums" else "${uiState.selectedLanguages.first()} album",
                                            albums = feed.topAlbums,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "explore_albums_rail") {
                            ExploreVinylMixRail(
                                items = albumCards,
                                onItemClick = { index ->
                                    feed.topAlbums.getOrNull(index)?.let(exploreViewModel::openAlbum)
                                },
                            )
                        }
                    }

                    if (feed.featuredPlaylists.isNotEmpty()) {
                        val playlistCards = feed.featuredPlaylists.map { playlist ->
                            val isCurrent = activeQueueId == QueueKey.explorePlaylistDescriptor(playlist.id, playlist.title).queueId
                            ExploreCardItem(
                                key = playlist.id,
                                title = playlist.title,
                                subtitle = playlist.subtitle,
                                artworkUrl = playlist.artworkUrl,
                                badge = "MIX",
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlayerPlaying,
                            )
                        }
                        item(key = "explore_playlists_header") {
                            ExploreShelfHeader(
                                title = "Featured Playlists",
                                subtitle = "Curated mixes & charts",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Featured Playlists",
                                            subtitle = uiState.selectedLanguage,
                                            kind = ExploreSeeAllKind.PLAYLISTS,
                                            paginationQuery = if (uiState.selectedLanguages.isEmpty()) "top playlists" else "${uiState.selectedLanguages.first()} playlists",
                                            playlists = feed.featuredPlaylists,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "explore_playlists_rail") {
                            ExploreTintedTileRail(
                                items = playlistCards,
                                onItemClick = { index ->
                                    feed.featuredPlaylists.getOrNull(index)?.let(exploreViewModel::openPlaylist)
                                },
                            )
                        }
                    }

                    if (feed.popularPlaylists.isNotEmpty()) {
                        val popularCards = feed.popularPlaylists.map { playlist ->
                            val isCurrent = activeQueueId == QueueKey.explorePlaylistDescriptor(playlist.id, playlist.title).queueId
                            ExploreCardItem(
                                key = playlist.id,
                                title = playlist.title,
                                subtitle = playlist.subtitle,
                                artworkUrl = playlist.artworkUrl,
                                badge = "HOT",
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlayerPlaying,
                            )
                        }
                        item(key = "explore_popular_playlists_header") {
                            ExploreShelfHeader(
                                title = "Popular Playlists",
                                subtitle = "Trending & listener favorites",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Popular Playlists",
                                            subtitle = uiState.selectedLanguage,
                                            kind = ExploreSeeAllKind.PLAYLISTS,
                                            paginationQuery = if (uiState.selectedLanguages.isEmpty()) "popular playlists" else "${uiState.selectedLanguages.first()} popular playlists",
                                            playlists = feed.popularPlaylists,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "explore_popular_playlists_rail") {
                            ExploreTintedTileRail(
                                items = popularCards,
                                onItemClick = { index ->
                                    feed.popularPlaylists.getOrNull(index)?.let(exploreViewModel::openPlaylist)
                                },
                            )
                        }
                    }

                    if (feed.topArtists.isNotEmpty()) {
                        val artistCards = feed.topArtists.map { artist ->
                            ExploreCardItem(
                                key = artist.id,
                                title = artist.name,
                                subtitle = "",
                                artworkUrl = artist.artworkUrl,
                            )
                        }
                        item(key = "explore_artists_header") {
                            ExploreShelfHeader(
                                title = "Artists",
                                subtitle = "Spotlight voices & creators",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Artists",
                                            subtitle = uiState.selectedLanguage,
                                            kind = ExploreSeeAllKind.ARTISTS,
                                            paginationQuery = if (uiState.selectedLanguages.isEmpty()) "popular artists" else "${uiState.selectedLanguages.first()} singers",
                                            artists = feed.topArtists,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "explore_artists_rail") {
                            ExploreArtistCircleRail(
                                items = artistCards,
                                onItemClick = { index ->
                                    feed.topArtists.getOrNull(index)?.let(exploreViewModel::openArtist)
                                },
                            )
                        }
                    }

                    // 4-C: Mornye-style colored Moods & Vibes grid
                    if (feed.moods.isNotEmpty()) {
                        item(key = "explore_moods_header") {
                            ExploreShelfHeader(
                                title = stringResource(R.string.explore_moods_title),
                                subtitle = stringResource(R.string.explore_moods_subtitle),
                            )
                        }
                        item(key = "explore_moods_grid") {
                            ExploreMoodsGrid(
                                moods = feed.moods,
                                onMoodClick = { mood ->
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = mood.title,
                                            subtitle = mood.subtitle,
                                            kind = ExploreSeeAllKind.MOOD,
                                            paginationQuery = mood.query,
                                        )
                                    )
                                },
                            )
                        }
                    }

                    // 4-B: Dynamic JioSaavn launch modules (deduplicated against core shelves)
                    feed.dynamicShelves.forEach { shelf ->
                        item(key = "dyn_hdr_${shelf.id}") {
                            ExploreShelfHeader(
                                title = shelf.title,
                                subtitle = shelf.subtitle,
                                action = when {
                                    shelf.playlists.isNotEmpty() -> ExploreHeaderAction.SeeAll {
                                        exploreViewModel.openSeeAll(
                                            ExploreSeeAllState(
                                                title = shelf.title,
                                                subtitle = shelf.subtitle,
                                                kind = ExploreSeeAllKind.PLAYLISTS,
                                                paginationQuery = shelf.title,
                                                playlists = shelf.playlists,
                                            )
                                        )
                                    }
                                    shelf.albums.isNotEmpty() -> ExploreHeaderAction.SeeAll {
                                        exploreViewModel.openSeeAll(
                                            ExploreSeeAllState(
                                                title = shelf.title,
                                                subtitle = shelf.subtitle,
                                                kind = ExploreSeeAllKind.ALBUMS,
                                                paginationQuery = shelf.title,
                                                albums = shelf.albums,
                                            )
                                        )
                                    }
                                    shelf.songs.isNotEmpty() -> ExploreHeaderAction.SeeAll {
                                        exploreViewModel.openSeeAll(
                                            ExploreSeeAllState(
                                                title = shelf.title,
                                                subtitle = shelf.subtitle,
                                                kind = ExploreSeeAllKind.SONGS,
                                                paginationQuery = shelf.title,
                                                songs = shelf.songs,
                                            )
                                        )
                                    }
                                    else -> null
                                },
                            )
                        }
                        if (shelf.songs.isNotEmpty()) {
                            item(key = "dyn_songs_${shelf.id}") {
                                ExplorePickRail(
                                    items = shelf.songs.map { s ->
                                        ExploreCardItem(
                                            key = "${shelf.id}_${s.id}",
                                            title = s.title,
                                            subtitle = s.artist,
                                            artworkUrl = s.artworkUrl ?: s.thumbnailUrl,
                                        )
                                    },
                                    onItemClick = { idx ->
                                        shelf.songs.getOrNull(idx)?.let { streamSongs(shelf.songs, it, shelf.title) }
                                    },
                                    onItemDownloadClick = { idx ->
                                        shelf.songs.getOrNull(idx)?.let { exploreViewModel.downloadSong(it) }
                                    },
                                    onItemMoreClick = { idx -> trendingInfoSong = shelf.songs.getOrNull(idx) },
                                )
                            }
                        } else if (shelf.albums.isNotEmpty()) {
                            item(key = "dyn_albums_${shelf.id}") {
                                ExploreVinylMixRail(
                                    items = shelf.albums.map { a ->
                                        ExploreCardItem(a.id, a.title, a.artist, a.artworkUrl, badge = a.year.takeIf { it >= currentYear }?.let { "NEW" })
                                    },
                                    onItemClick = { idx -> shelf.albums.getOrNull(idx)?.let(exploreViewModel::openAlbum) },
                                )
                            }
                        } else if (shelf.playlists.isNotEmpty()) {
                            item(key = "dyn_pl_${shelf.id}") {
                                ExploreTintedTileRail(
                                    items = shelf.playlists.map { p ->
                                        ExploreCardItem(p.id, p.title, p.subtitle, p.artworkUrl, badge = "MIX")
                                    },
                                    onItemClick = { idx -> shelf.playlists.getOrNull(idx)?.let(exploreViewModel::openPlaylist) },
                                )
                            }
                        } else if (shelf.artists.isNotEmpty()) {
                            item(key = "dyn_art_${shelf.id}") {
                                ExploreArtistCircleRail(
                                    items = shelf.artists.map { a -> ExploreCardItem(a.id, a.name, "", a.artworkUrl) },
                                    onItemClick = { idx -> shelf.artists.getOrNull(idx)?.let(exploreViewModel::openArtist) },
                                )
                            }
                        }
                    }

                    if (!feed.hasAnyContent) {
                        item {
                            ExploreErrorCard(
                                message = "No tracks returned from Explore catalog.",
                                onRetry = { exploreViewModel.loadFeed(forceRefresh = true) },
                            )
                        }
                    }
                }
            } else {
                // Search Filter Tabs (hide empty tabs once results have loaded)
                item {
                    val res = uiState.searchResults
                    val visibleTabs = if (uiState.isSearching || uiState.searchError != null) {
                        ExploreFilterTab.entries
                    } else {
                        ExploreFilterTab.entries.filter { tab ->
                            when (tab) {
                                ExploreFilterTab.ALL -> true
                                ExploreFilterTab.SONGS -> res.songs.isNotEmpty()
                                ExploreFilterTab.ALBUMS -> res.albums.isNotEmpty()
                                ExploreFilterTab.PLAYLISTS -> res.playlists.isNotEmpty()
                                ExploreFilterTab.ARTISTS -> res.artists.isNotEmpty()
                            } || tab == uiState.selectedFilter
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        visibleTabs.forEach { tab ->
                            FilterChip(
                                selected = uiState.selectedFilter == tab,
                                onClick = { exploreViewModel.selectFilterTab(tab) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                if (uiState.isSearching) {
                    item(key = "explore_search_skeleton") {
                        ExploreFeedShimmerSkeleton()
                    }
                } else if (uiState.searchError != null) {
                    item {
                        ExploreErrorCard(
                            message = uiState.searchError.orEmpty(),
                            onRetry = { exploreViewModel.submitSearch() },
                        )
                    }
                } else {
                    val res = uiState.searchResults
                    val showSongs = uiState.selectedFilter == ExploreFilterTab.ALL || uiState.selectedFilter == ExploreFilterTab.SONGS
                    val showAlbums = uiState.selectedFilter == ExploreFilterTab.ALL || uiState.selectedFilter == ExploreFilterTab.ALBUMS
                    val showPlaylists = uiState.selectedFilter == ExploreFilterTab.ALL || uiState.selectedFilter == ExploreFilterTab.PLAYLISTS
                    val showArtists = uiState.selectedFilter == ExploreFilterTab.ALL || uiState.selectedFilter == ExploreFilterTab.ARTISTS

                    if (showSongs && res.songs.isNotEmpty()) {
                        item(key = "search_songs_header") {
                            ExploreShelfHeader(
                                title = "Songs",
                                subtitle = "${res.songs.size} matches",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Songs",
                                            subtitle = uiState.query,
                                            kind = ExploreSeeAllKind.SONGS,
                                            paginationQuery = uiState.query,
                                            songs = res.songs,
                                        )
                                    )
                                },
                            )
                        }
                        items(res.songs, key = { "res_song_${it.id}" }) { song ->
                            ExploreSongRowItem(
                                song = song,
                                downloadItem = downloads.firstOrNull { it.song.id == song.id },
                                isDownloaded = downloadedIds.contains(song.id),
                                isCurrent = currentPlayingSaavnId == song.id,
                                onPlayClick = {
                                    scope.launch {
                                        val kbps = exploreViewModel.currentPreferredBitrateKbps()
                                        val resolvedSong = exploreViewModel.resolvePlayableSong(song)
                                        val playerSong = resolvedSong.toPlayerSong(kbps)
                                        if (playerSong.contentUriString.isNotBlank()) {
                                            playerViewModel.playExploreSearchSong(playerSong)
                                        }
                                    }
                                },
                                onDownloadClick = { exploreViewModel.downloadSong(song) },
                                onAddToPlaylistClick = { openPlaylistPickerForSong(song) },
                                onPlayNextClick = { enqueueSong(song, true) },
                                onAddToQueueClick = { enqueueSong(song, false) },
                                onStartRadioClick = { startRadioForSong(song) },
                                onOpenArtistExplore = { artistName -> openArtistFromExplore(song, artistName) },
                                onOpenAlbumExplore = { openAlbumFromExplore(song) },
                            )
                        }
                    }

                    if (showAlbums && res.albums.isNotEmpty()) {
                        val albumCards = res.albums.map { album ->
                            val isCurrent = activeQueueId == QueueKey.exploreAlbumDescriptor(album.id, album.title).queueId
                            ExploreCardItem(
                                key = album.id,
                                title = album.title,
                                subtitle = album.artist,
                                artworkUrl = album.artworkUrl,
                                badge = album.year.takeIf { it >= currentYear }?.let { "NEW" },
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlayerPlaying,
                            )
                        }
                        item(key = "search_albums_header") {
                            ExploreShelfHeader(
                                title = "Albums",
                                subtitle = "${res.albums.size} albums",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Albums",
                                            subtitle = uiState.query,
                                            kind = ExploreSeeAllKind.ALBUMS,
                                            paginationQuery = uiState.query,
                                            albums = res.albums,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "search_albums_rail") {
                            ExploreVinylMixRail(
                                items = albumCards,
                                onItemClick = { index ->
                                    res.albums.getOrNull(index)?.let(exploreViewModel::openAlbum)
                                },
                            )
                        }
                    }

                    if (showPlaylists && res.playlists.isNotEmpty()) {
                        val playlistCards = res.playlists.map { playlist ->
                            val isCurrent = activeQueueId == QueueKey.explorePlaylistDescriptor(playlist.id, playlist.title).queueId
                            ExploreCardItem(
                                key = playlist.id,
                                title = playlist.title,
                                subtitle = playlist.subtitle,
                                artworkUrl = playlist.artworkUrl,
                                badge = "MIX",
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlayerPlaying,
                            )
                        }
                        item(key = "search_playlists_header") {
                            ExploreShelfHeader(
                                title = "Playlists",
                                subtitle = "${res.playlists.size} curated mixes",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Playlists",
                                            subtitle = uiState.query,
                                            kind = ExploreSeeAllKind.PLAYLISTS,
                                            paginationQuery = uiState.query,
                                            playlists = res.playlists,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "search_playlists_rail") {
                            ExploreTintedTileRail(
                                items = playlistCards,
                                onItemClick = { index ->
                                    res.playlists.getOrNull(index)?.let(exploreViewModel::openPlaylist)
                                },
                            )
                        }
                    }

                    if (showArtists && res.artists.isNotEmpty()) {
                        val artistCards = res.artists.map { artist ->
                            ExploreCardItem(
                                key = artist.id,
                                title = artist.name,
                                subtitle = "",
                                artworkUrl = artist.artworkUrl,
                            )
                        }
                        item(key = "search_artists_header") {
                            ExploreShelfHeader(
                                title = "Artists",
                                subtitle = "Voices & creators",
                                action = ExploreHeaderAction.SeeAll {
                                    exploreViewModel.openSeeAll(
                                        ExploreSeeAllState(
                                            title = "Artists",
                                            subtitle = uiState.query,
                                            kind = ExploreSeeAllKind.ARTISTS,
                                            paginationQuery = uiState.query,
                                            artists = res.artists,
                                        )
                                    )
                                },
                            )
                        }
                        item(key = "search_artists_rail") {
                            ExploreArtistCircleRail(
                                items = artistCards,
                                onItemClick = { index ->
                                    res.artists.getOrNull(index)?.let(exploreViewModel::openArtist)
                                },
                            )
                        }
                    }

                    val hasVisibleSearchItems = (showSongs && res.songs.isNotEmpty()) ||
                        (showAlbums && res.albums.isNotEmpty()) ||
                        (showPlaylists && res.playlists.isNotEmpty()) ||
                        (showArtists && res.artists.isNotEmpty())
                    if (!hasVisibleSearchItems) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.search_no_results_found),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (detailState != ExploreDetailState.Hidden) {
        val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = exploreViewModel::dismissDetail,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            ExploreDetailSheetContent(
                detailState = detailState,
                downloads = downloads,
                downloadedIds = downloadedIds,
                allQueues = allQueues,
                activeQueueId = activeQueueId,
                onStreamSong = { list, song, name, descriptor ->
                    streamSongsWithDescriptor(list, song, name, descriptor)
                },
                onShuffleSongs = { list, name, descriptor ->
                    shuffleSongsWithDescriptor(list, name, descriptor)
                },
                onSavePlaylist = onSavePlaylistClicked,
                onResumeSavedQueue = { summary, rawSongs ->
                    scope.launch {
                        val kbps = exploreViewModel.currentPreferredBitrateKbps()
                        val resolved = exploreViewModel.resolvePlayableQueue(rawSongs)
                            .filter { it.selectStreamUrl(kbps) != null }
                            .map { it.toPlayerSong(kbps) }
                        playerViewModel.resumeQueue(
                            queueId = summary.queueId,
                            latestContextSongs = resolved.ifEmpty { null },
                        )
                    }
                },
                onDownloadSong = { song, folder -> exploreViewModel.downloadSong(song, folder) },
                onDownloadAll = { name, songs -> exploreViewModel.downloadCollection(name, songs) },
                onAddSongToPlaylist = openPlaylistPickerForSong,
                onOpenAlbum = exploreViewModel::openAlbum,
                onPlayNextSong = { enqueueSong(it, true) },
                onAddToQueueSong = { enqueueSong(it, false) },
                onStartRadioSong = startRadioForSong,
                onOpenArtistExplore = openArtistFromExplore,
                onOpenAlbumExplore = openAlbumFromExplore,
                onRetryDetail = exploreViewModel::retryDetail,
                onClose = exploreViewModel::dismissDetail,
            )
        }
    }

    trendingInfoSong?.let { song ->
        val isFav = favoriteSongIds.contains("saavn_${song.id}")
        ExploreSongInfoSheet(
            song = song,
            preferredBitrateKbps = optionsState.streamQualityKbps,
            isFavorite = isFav,
            onToggleFavorite = {
                scope.launch {
                    val resolved = exploreViewModel.resolvePlayableSong(song)
                        .toPlayerSong(optionsState.streamQualityKbps)
                    playerViewModel.toggleFavoriteExploreSong(resolved)
                }
            },
            onDismiss = { trendingInfoSong = null },
            onPlayClick = { streamSongs(uiState.feed.trendingSongs, song, "Explore: Trending") },
            onDownloadClick = { exploreViewModel.downloadSong(song) },
            onAddToPlaylistClick = { openPlaylistPickerForSong(song) },
            onPlayNextClick = { enqueueSong(song, true) },
            onAddToQueueClick = { enqueueSong(song, false) },
            onStartRadioClick = { startRadioForSong(song) },
            onOpenArtistExplore = { artistName -> openArtistFromExplore(song, artistName) },
            onOpenAlbumExplore = { openAlbumFromExplore(song) },
        )
    }

    savePlaylistPromptTarget?.let { (playlist, songs) ->
        var nameInput by remember(playlist.id) { mutableStateOf(playlist.title) }
        AlertDialog(
            onDismissRequest = { savePlaylistPromptTarget = null },
            title = { Text(stringResource(R.string.explore_save_playlist_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(stringResource(R.string.explore_save_playlist_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            savePlaylistPromptTarget = null
                            playlistPickerSongs = songs
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.explore_save_playlist_add_existing))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        savePlaylistPromptTarget = null
                        requestSaveExplorePlaylist(playlist, songs, nameInput)
                    },
                    enabled = nameInput.isNotBlank(),
                ) {
                    Text(stringResource(R.string.explore_save_as_playlist))
                }
            },
            dismissButton = {
                TextButton(onClick = { savePlaylistPromptTarget = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    savePlaylistDuplicate?.let { (playlist, songs, existingPlaylist) ->
        AlertDialog(
            onDismissRequest = { savePlaylistDuplicate = null },
            title = { Text(stringResource(R.string.explore_save_playlist_duplicate_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.explore_save_playlist_duplicate_message, existingPlaylist.name))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = {
                                savePlaylistDuplicate = null
                                performSaveExplorePlaylist(playlist, songs, existingPlaylist.name, existingPlaylist.id, true)
                            },
                        ) {
                            Text(stringResource(R.string.explore_save_playlist_merge))
                        }
                        TextButton(
                            onClick = {
                                savePlaylistDuplicate = null
                                performSaveExplorePlaylist(playlist, songs, "${playlist.title} (Copy)", null, false)
                            },
                        ) {
                            Text(stringResource(R.string.explore_save_playlist_create_copy))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        savePlaylistDuplicate = null
                        performSaveExplorePlaylist(playlist, songs, existingPlaylist.name, existingPlaylist.id, false)
                    }
                ) {
                    Text(stringResource(R.string.explore_save_playlist_update))
                }
            },
            dismissButton = {
                TextButton(onClick = { savePlaylistDuplicate = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    playlistPickerSongs?.let { songs ->
        var resolvedPlayerSongs by remember(songs, optionsState.streamQualityKbps) {
            mutableStateOf(songs.map { it.toPlayerSong(optionsState.streamQualityKbps) })
        }
        LaunchedEffect(songs, optionsState.streamQualityKbps) {
            val kbps = optionsState.streamQualityKbps
            val resolved = exploreViewModel.resolvePlayableQueue(songs)
            if (resolved.isNotEmpty()) {
                resolvedPlayerSongs = resolved.map { it.toPlayerSong(kbps) }
            }
        }
        ExplorePlaylistPocketSheet(
            playlists = playlistUiState.playlists,
            songs = resolvedPlayerSongs,
            onAddSongsToPlaylist = { playlistId, songsToAdd ->
                playlistViewModel.addSongsToPlaylist(
                    playlistId = playlistId,
                    songIdsToAdd = songsToAdd.map { it.id },
                    songsToSnapshot = songsToAdd,
                )
            },
            onRemoveSongsFromPlaylist = { playlistId, songIds ->
                playlistViewModel.removeSongsFromPlaylist(playlistId, songIds)
            },
            onCreateExplorePlaylist = { name, songsToAdd ->
                playlistViewModel.createPlaylist(
                    name = name,
                    songIds = songsToAdd.map { it.id },
                    source = "EXPLORE",
                    songsToSnapshot = songsToAdd,
                )
            },
            onDismiss = { playlistPickerSongs = null },
        )
    }

    // 2A: Full-screen Mornye-style FeedWall + FeedMosaic See All destination
    seeAllState?.let { pageState ->
        ExploreSeeAllScreen(
            state = pageState,
            downloads = downloads,
            downloadedIds = downloadedIds,
            currentPlayingSaavnId = currentPlayingSaavnId,
            activeQueueId = activeQueueId,
            isPlayerPlaying = isPlayerPlaying,
            onBack = exploreViewModel::dismissSeeAll,
            onLoadMore = exploreViewModel::loadMoreSeeAll,
            onSongClick = { songList, song ->
                streamSongs(songList, song, pageState.title)
            },
            onSongDownload = { song -> exploreViewModel.downloadSong(song) },
            onSongAddToPlaylist = openPlaylistPickerForSong,
            onShuffleAllSongs = { songs ->
                val shuffled = songs.shuffled()
                shuffled.firstOrNull()?.let { streamSongs(shuffled, it, pageState.title) }
            },
            onDownloadAllSongs = { songs -> exploreViewModel.downloadCollection(pageState.title, songs) },
            onAlbumClick = { album ->
                exploreViewModel.dismissSeeAll()
                exploreViewModel.openAlbum(album)
            },
            onPlaylistClick = { playlist ->
                exploreViewModel.dismissSeeAll()
                exploreViewModel.openPlaylist(playlist)
            },
            onArtistClick = { artist ->
                exploreViewModel.dismissSeeAll()
                exploreViewModel.openArtist(artist)
            },
        )
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = navBarBottom + MiniPlayerHeight + 16.dp),
    )
    }
    }
}

@Composable
private fun ExploreSectionHeader(
    title: String,
    subtitle: String? = null,
    onShuffleClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onShuffleClick != null) {
            Spacer(Modifier.width(12.dp))
            FilledTonalButton(
                onClick = onShuffleClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Shuffle",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExploreRecentSearchesSection(
    recentSearches: List<String>,
    onSearchClick: (String) -> Unit,
    onRemoveClick: (String) -> Unit,
    onClearAllClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recent searches",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onClearAllClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp),
            ) {
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            recentSearches.take(10).forEach { recent ->
                InputChip(
                    selected = false,
                    onClick = { onSearchClick(recent) },
                    label = {
                        Text(
                            text = recent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove search",
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onRemoveClick(recent) },
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                )
            }
        }
    }
}

/** Shared Queue-style two-tab Options/Info bottom sheet for Explore streaming tracks. */
@Composable
private fun ExploreMoodsGrid(
    moods: List<ExploreMoodItem>,
    onMoodClick: (ExploreMoodItem) -> Unit,
) {
    val palette = listOf(
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
        MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        moods.take(8).chunked(2).forEachIndexed { rowIdx, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEachIndexed { colIdx, mood ->
                    val (bg, fg) = palette[(rowIdx * 2 + colIdx) % palette.size]
                    Surface(
                        onClick = { onMoodClick(mood) },
                        shape = RoundedCornerShape(18.dp),
                        color = bg,
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = mood.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (mood.subtitle.isNotBlank()) {
                                Text(
                                    text = mood.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExploreSongInfoSheet(
    song: ExploreSong,
    preferredBitrateKbps: Int = 320,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onDismiss: () -> Unit,
    onPlayClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylistClick: (() -> Unit)? = null,
    onPlayNextClick: (() -> Unit)?,
    onAddToQueueClick: (() -> Unit)?,
    onStartRadioClick: (() -> Unit)? = null,
    onOpenArtistExplore: ((String) -> Unit)?,
    onOpenAlbumExplore: (() -> Unit)?,
) {
    val playerSong = remember(song, preferredBitrateKbps) { song.toPlayerSong(preferredBitrateKbps) }
    SongInfoBottomSheet(
        song = playerSong,
        isFavorite = isFavorite,
        onToggleFavorite = onToggleFavorite,
        onDismiss = onDismiss,
        onPlaySong = {
            onDismiss()
            onPlayClick()
        },
        onAddToQueue = {
            onDismiss()
            onAddToQueueClick?.invoke()
        },
        onAddNextToQueue = {
            onDismiss()
            onPlayNextClick?.invoke()
        },
        onAddToPlayList = {
            onDismiss()
            onAddToPlaylistClick?.invoke()
        },
        onDeleteFromDevice = { _, _, _ -> },
        onNavigateToAlbum = {
            onDismiss()
            onOpenAlbumExplore?.invoke()
        },
        onNavigateToArtist = {
            onDismiss()
            onOpenArtistExplore?.invoke(song.artist)
        },
        onNavigateToGenre = {},
        onEditSong = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
        removeFromListTrigger = {},
        showAddToPlaylist = onAddToPlaylistClick != null,
        onNavigateToExploreArtist = { artistName ->
            onDismiss()
            onOpenArtistExplore?.invoke(artistName)
        },
        onDownloadExploreTrack = onDownloadClick,
        onStartRadio = onStartRadioClick?.let { cb ->
            {
                onDismiss()
                cb()
            }
        },
        explicitExploreSong = song,
    )
}

@Composable
private fun ExploreSongRowItem(
    song: ExploreSong,
    downloadItem: ExploreDownloadItem?,
    isDownloaded: Boolean,
    isCurrent: Boolean = false,
    onPlayClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylistClick: (() -> Unit)? = null,
    onPlayNextClick: (() -> Unit)? = null,
    onAddToQueueClick: (() -> Unit)? = null,
    onStartRadioClick: (() -> Unit)? = null,
    onOpenArtistExplore: ((String) -> Unit)? = null,
    onOpenAlbumExplore: (() -> Unit)? = null,
    subfolder: String? = null,
) {
    var showSongInfo by remember { mutableStateOf(false) }
    val tinted = rememberExploreCardColors(song.artworkUrl ?: song.thumbnailUrl)
    val rowBg = if (isCurrent) {
        tinted.container
    } else {
        tinted.container.copy(alpha = 0.42f)
    }
    val rowContentColor = if (isCurrent) tinted.content else MaterialTheme.colorScheme.onSurface
    val rowSubColor = if (isCurrent) tinted.subContent else MaterialTheme.colorScheme.onSurfaceVariant

    if (showSongInfo) {
        ExploreSongInfoSheet(
            song = song,
            onDismiss = { showSongInfo = false },
            onPlayClick = onPlayClick,
            onDownloadClick = onDownloadClick,
            onAddToPlaylistClick = onAddToPlaylistClick,
            onPlayNextClick = onPlayNextClick,
            onAddToQueueClick = onAddToQueueClick,
            onStartRadioClick = onStartRadioClick,
            onOpenArtistExplore = onOpenArtistExplore,
            onOpenAlbumExplore = onOpenAlbumExplore,
        )
    }
    Surface(
        shape = RoundedCornerShape(if (isCurrent) 24.dp else 18.dp),
        color = rowBg,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .exploreBounceClick(scaleDown = 0.98f, onClick = onPlayClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(if (isCurrent) 28.dp else 12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = song.thumbnailUrl ?: song.artworkUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                ArtworkDownloadBadgeButton(
                    downloadItem = downloadItem,
                    isDownloaded = isDownloaded,
                    onClick = onDownloadClick,
                    sizeDp = 24,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = rowContentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        if (song.durationSeconds > 0) {
                            append(formatDurationSec(song.durationSeconds)).append(" • ")
                        }
                        append(song.artist)
                        if (song.albumName.isNotBlank()) {
                            append(" • ").append(song.albumName)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = rowSubColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onAddToPlaylistClick != null) {
                IconButton(onClick = onAddToPlaylistClick) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAdd,
                        contentDescription = stringResource(R.string.cd_add_to_playlist),
                        tint = rowContentColor,
                    )
                }
            }
            IconButton(onClick = { showSongInfo = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = rowContentColor,
                )
            }
        }
    }
}

@Composable
private fun ArtworkDownloadBadgeButton(
    downloadItem: ExploreDownloadItem?,
    isDownloaded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 30,
) {
    val active = downloadItem?.status == ExploreDownloadStatus.QUEUED ||
        downloadItem?.status == ExploreDownloadStatus.DOWNLOADING
    val bgColor = when {
        isDownloaded -> MaterialTheme.colorScheme.primary
        active -> Color.Black.copy(alpha = 0.72f)
        else -> Color.Black.copy(alpha = 0.65f)
    }
    Surface(
        onClick = { if (!isDownloaded && !active) onClick() },
        shape = CircleShape,
        color = bgColor,
        modifier = modifier.size(sizeDp.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                active -> {
                    val progress = downloadItem?.progress ?: 0f
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0.1f, 1f) },
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size((sizeDp - 8).dp),
                    )
                }
                isDownloaded -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.explore_downloaded),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size((sizeDp - 10).dp),
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.explore_download_song),
                        tint = Color.White,
                        modifier = Modifier.size((sizeDp - 10).dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExploreDetailSheetContent(
    detailState: ExploreDetailState,
    downloads: List<ExploreDownloadItem>,
    downloadedIds: Set<String>,
    allQueues: List<PlaybackQueueSummary>,
    activeQueueId: String,
    onStreamSong: (List<ExploreSong>, ExploreSong, String, QueueContextDescriptor) -> Unit,
    onShuffleSongs: (List<ExploreSong>, String, QueueContextDescriptor) -> Unit,
    onSavePlaylist: (ExplorePlaylist, List<ExploreSong>) -> Unit,
    onResumeSavedQueue: (PlaybackQueueSummary, List<ExploreSong>) -> Unit,
    onDownloadSong: (ExploreSong, String?) -> Unit,
    onDownloadAll: (String, List<ExploreSong>) -> Unit,
    onAddSongToPlaylist: (ExploreSong) -> Unit,
    onOpenAlbum: (ExploreAlbum) -> Unit,
    onPlayNextSong: (ExploreSong) -> Unit,
    onAddToQueueSong: (ExploreSong) -> Unit,
    onStartRadioSong: (ExploreSong) -> Unit,
    onOpenArtistExplore: (ExploreSong, String?) -> Unit,
    onOpenAlbumExplore: (ExploreSong) -> Unit,
    onRetryDetail: () -> Unit,
    onClose: () -> Unit,
) {
    val config = LocalConfiguration.current
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val maxSheetH = (config.screenHeightDp.dp - safeInsets.calculateTopPadding() - 24.dp).coerceAtLeast(300.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = maxSheetH)
            .padding(bottom = 24.dp),
    ) {
        when (detailState) {
            ExploreDetailState.Hidden -> Unit
            is ExploreDetailState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(detailState.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
            }
            is ExploreDetailState.Error -> {
                ExploreErrorCard(message = detailState.message, onRetry = onRetryDetail)
            }
            is ExploreDetailState.AlbumDetail -> {
                val album = detailState.album
                val descriptor = QueueKey.exploreAlbumDescriptor(album.id, album.title)
                val savedQueue = allQueues.firstOrNull {
                    it.queueId == descriptor.queueId && it.trackCount > 0 && it.queueId != activeQueueId
                }
                var showFilter by remember(album.id) { mutableStateOf(false) }
                var filterQuery by remember(album.id) { mutableStateOf("") }
                val filterFocusRequester = remember(album.id) { FocusRequester() }
                val filteredSongs = remember(album.songs, filterQuery) {
                    val q = filterQuery.trim()
                    if (q.isEmpty()) album.songs else album.songs.filter {
                        it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
                    }
                }
                LaunchedEffect(showFilter) {
                    if (showFilter) runCatching { filterFocusRequester.requestFocus() }
                }
                CollectionDetailHeader(
                    title = album.title,
                    subtitle = "${album.artist}${if (album.year > 0) " • ${album.year}" else ""}",
                    artworkUrl = album.artworkUrl,
                    isSearchActive = showFilter,
                    onPlayAll = {
                        filteredSongs.firstOrNull()?.let { first ->
                            onStreamSong(filteredSongs, first, album.title, descriptor)
                        }
                    },
                    onShufflePlay = {
                        if (filteredSongs.isNotEmpty()) {
                            onShuffleSongs(filteredSongs, album.title, descriptor)
                        }
                    },
                    onSearchToggle = {
                        showFilter = !showFilter
                        if (!showFilter) filterQuery = ""
                    },
                    onSaveAsPlaylist = {
                        if (filteredSongs.isNotEmpty()) {
                            onSavePlaylist(
                                ExplorePlaylist(
                                    id = album.id,
                                    title = album.title,
                                    subtitle = album.artist,
                                    language = album.language,
                                    songCount = filteredSongs.size,
                                    artworkUrl = album.artworkUrl,
                                    songs = filteredSongs,
                                ),
                                filteredSongs,
                            )
                        }
                    },
                    onDownloadAll = { onDownloadAll(album.title, filteredSongs) },
                )
                if (showFilter) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text(stringResource(R.string.explore_filter_in_collection)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = {
                                if (filterQuery.isNotEmpty()) filterQuery = "" else showFilter = false
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(filterFocusRequester)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                if (savedQueue != null) {
                    QueueResumePill(
                        summary = savedQueue,
                        onClick = { onResumeSavedQueue(savedQueue, album.songs) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(filteredSongs, key = { "det_album_song_${it.id}" }) { song ->
                        ExploreSongRowItem(
                            song = song,
                            downloadItem = downloads.firstOrNull { it.song.id == song.id },
                            isDownloaded = downloadedIds.contains(song.id),
                            onPlayClick = { onStreamSong(filteredSongs, song, album.title, descriptor) },
                            onDownloadClick = { onDownloadSong(song, album.title) },
                            onAddToPlaylistClick = { onAddSongToPlaylist(song) },
                            onPlayNextClick = { onPlayNextSong(song) },
                            onAddToQueueClick = { onAddToQueueSong(song) },
                            onStartRadioClick = { onStartRadioSong(song) },
                            onOpenArtistExplore = { artistName -> onOpenArtistExplore(song, artistName) },
                            onOpenAlbumExplore = { onOpenAlbumExplore(song) },
                            subfolder = album.title,
                        )
                    }
                }
            }
            is ExploreDetailState.PlaylistDetail -> {
                val playlist = detailState.playlist
                val descriptor = QueueKey.explorePlaylistDescriptor(playlist.id, playlist.title)
                val savedQueue = allQueues.firstOrNull {
                    it.queueId == descriptor.queueId && it.trackCount > 0 && it.queueId != activeQueueId
                }
                var showFilter by remember(playlist.id) { mutableStateOf(false) }
                var filterQuery by remember(playlist.id) { mutableStateOf("") }
                val filterFocusRequester = remember(playlist.id) { FocusRequester() }
                val filteredSongs = remember(playlist.songs, filterQuery) {
                    val q = filterQuery.trim()
                    if (q.isEmpty()) playlist.songs else playlist.songs.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.artist.contains(q, ignoreCase = true) ||
                            it.albumName.contains(q, ignoreCase = true)
                    }
                }
                LaunchedEffect(showFilter) {
                    if (showFilter) runCatching { filterFocusRequester.requestFocus() }
                }
                CollectionDetailHeader(
                    title = playlist.title,
                    subtitle = playlist.subtitle,
                    artworkUrl = playlist.artworkUrl,
                    isSearchActive = showFilter,
                    onPlayAll = {
                        filteredSongs.firstOrNull()?.let { first ->
                            onStreamSong(filteredSongs, first, playlist.title, descriptor)
                        }
                    },
                    onShufflePlay = {
                        if (filteredSongs.isNotEmpty()) {
                            onShuffleSongs(filteredSongs, playlist.title, descriptor)
                        }
                    },
                    onSearchToggle = {
                        showFilter = !showFilter
                        if (!showFilter) filterQuery = ""
                    },
                    onSaveAsPlaylist = {
                        if (playlist.songs.isNotEmpty()) {
                            onSavePlaylist(playlist, filteredSongs)
                        }
                    },
                    onDownloadAll = { onDownloadAll(playlist.title, filteredSongs) },
                )
                if (showFilter) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text(stringResource(R.string.explore_filter_in_collection)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = {
                                if (filterQuery.isNotEmpty()) filterQuery = "" else showFilter = false
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(filterFocusRequester)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                if (savedQueue != null) {
                    QueueResumePill(
                        summary = savedQueue,
                        onClick = { onResumeSavedQueue(savedQueue, playlist.songs) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(filteredSongs, key = { "det_pl_song_${it.id}" }) { song ->
                        ExploreSongRowItem(
                            song = song,
                            downloadItem = downloads.firstOrNull { it.song.id == song.id },
                            isDownloaded = downloadedIds.contains(song.id),
                            onPlayClick = { onStreamSong(filteredSongs, song, playlist.title, descriptor) },
                            onDownloadClick = { onDownloadSong(song, playlist.title) },
                            onAddToPlaylistClick = { onAddSongToPlaylist(song) },
                            onPlayNextClick = { onPlayNextSong(song) },
                            onAddToQueueClick = { onAddToQueueSong(song) },
                            onStartRadioClick = { onStartRadioSong(song) },
                            onOpenArtistExplore = { artistName -> onOpenArtistExplore(song, artistName) },
                            onOpenAlbumExplore = { onOpenAlbumExplore(song) },
                            subfolder = playlist.title,
                        )
                    }
                }
            }
            is ExploreDetailState.ArtistDetail -> {
                val artist = detailState.artist
                val descriptor = QueueKey.exploreArtistDescriptor(artist.name, artist.name)
                val savedQueue = allQueues.firstOrNull {
                    it.queueId == descriptor.queueId && it.trackCount > 0 && it.queueId != activeQueueId
                }
                var artistSort by remember(artist.id) { mutableStateOf("popular") }
                var showFilter by remember(artist.id) { mutableStateOf(false) }
                var filterQuery by remember(artist.id) { mutableStateOf("") }
                val filterFocusRequester = remember(artist.id) { FocusRequester() }
                val displayedSongs = remember(artist.topSongs, artistSort, filterQuery) {
                    val sorted = when (artistSort) {
                        "title" -> artist.topSongs.sortedBy { it.title.lowercase() }
                        "year" -> artist.topSongs.sortedByDescending { it.year }
                        else -> artist.topSongs
                    }
                    val q = filterQuery.trim()
                    if (q.isEmpty()) sorted else sorted.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.albumName.contains(q, ignoreCase = true)
                    }
                }
                val displayedAlbums = remember(artist.topAlbums, artistSort) {
                    when (artistSort) {
                        "title" -> artist.topAlbums.sortedBy { it.title.lowercase() }
                        "year" -> artist.topAlbums.sortedByDescending { it.year }
                        else -> artist.topAlbums
                    }
                }
                LaunchedEffect(showFilter) {
                    if (showFilter) runCatching { filterFocusRequester.requestFocus() }
                }
                val artistSubtitle = remember(artist.role, artist.followerCount) {
                    val followers = artist.followerCount.takeIf { it > 0 }?.let { count ->
                        when {
                            count >= 1_000_000 -> String.format(Locale.US, "%.1fM followers", count / 1_000_000f)
                            count >= 1_000 -> String.format(Locale.US, "%.1fK followers", count / 1_000f)
                            else -> "$count followers"
                        }
                    }
                    listOfNotNull(artist.role.takeIf { it.isNotBlank() }, followers).joinToString(" · ")
                }
                CollectionDetailHeader(
                    title = artist.name,
                    subtitle = artistSubtitle,
                    artworkUrl = artist.artworkUrl,
                    isSearchActive = showFilter,
                    onPlayAll = {
                        displayedSongs.firstOrNull()?.let { first ->
                            onStreamSong(displayedSongs, first, artist.name, descriptor)
                        }
                    },
                    onShufflePlay = {
                        if (displayedSongs.isNotEmpty()) {
                            onShuffleSongs(displayedSongs, artist.name, descriptor)
                        }
                    },
                    onSearchToggle = {
                        showFilter = !showFilter
                        if (!showFilter) filterQuery = ""
                    },
                    onSaveAsPlaylist = {
                        if (displayedSongs.isNotEmpty()) {
                            onSavePlaylist(
                                ExplorePlaylist(
                                    id = artist.id,
                                    title = artist.name,
                                    subtitle = artist.role,
                                    language = "",
                                    songCount = displayedSongs.size,
                                    artworkUrl = artist.artworkUrl,
                                    songs = displayedSongs,
                                ),
                                displayedSongs,
                            )
                        }
                    },
                    onDownloadAll = { onDownloadAll(artist.name, displayedSongs) },
                )
                if (showFilter) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text(stringResource(R.string.explore_filter_in_collection)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = {
                                if (filterQuery.isNotEmpty()) filterQuery = "" else showFilter = false
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(filterFocusRequester)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = artistSort == "popular",
                        onClick = { artistSort = "popular" },
                        label = { Text(stringResource(R.string.explore_artist_sort_popular)) },
                    )
                    FilterChip(
                        selected = artistSort == "title",
                        onClick = { artistSort = "title" },
                        label = { Text(stringResource(R.string.explore_artist_sort_title)) },
                    )
                    FilterChip(
                        selected = artistSort == "year",
                        onClick = { artistSort = "year" },
                        label = { Text(stringResource(R.string.explore_artist_sort_year)) },
                    )
                }
                if (savedQueue != null) {
                    QueueResumePill(
                        summary = savedQueue,
                        onClick = { onResumeSavedQueue(savedQueue, displayedSongs) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    if (displayedSongs.isNotEmpty()) {
                        item { ExploreSectionHeader("Top Songs") }
                        items(displayedSongs, key = { "det_art_song_${it.id}" }) { song ->
                            ExploreSongRowItem(
                                song = song,
                                downloadItem = downloads.firstOrNull { it.song.id == song.id },
                                isDownloaded = downloadedIds.contains(song.id),
                                onPlayClick = { onStreamSong(displayedSongs, song, artist.name, descriptor) },
                                onDownloadClick = { onDownloadSong(song, null) },
                                onAddToPlaylistClick = { onAddSongToPlaylist(song) },
                                onPlayNextClick = { onPlayNextSong(song) },
                                onAddToQueueClick = { onAddToQueueSong(song) },
                                onStartRadioClick = { onStartRadioSong(song) },
                                onOpenArtistExplore = { artistName -> onOpenArtistExplore(song, artistName) },
                                onOpenAlbumExplore = { onOpenAlbumExplore(song) },
                            )
                        }
                    }
                    if (displayedAlbums.isNotEmpty()) {
                        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                        item { Spacer(Modifier.height(12.dp)) }
                        item { ExploreShelfHeader(title = "Albums") }
                        item {
                            val albumCards = displayedAlbums.map { album ->
                                ExploreCardItem(
                                    key = album.id,
                                    title = album.title,
                                    subtitle = album.artist,
                                    artworkUrl = album.artworkUrl,
                                    badge = album.year.takeIf { it >= currentYear }?.let { "NEW" },
                                )
                            }
                            ExploreVinylMixRail(
                                items = albumCards,
                                onItemClick = { index ->
                                    displayedAlbums.getOrNull(index)?.let(onOpenAlbum)
                                },
                            )
                        }
                    }
                    if (artist.singles.isNotEmpty()) {
                        item { Spacer(Modifier.height(12.dp)) }
                        item { ExploreShelfHeader(title = stringResource(R.string.explore_singles_title)) }
                        item {
                            val singleCards = artist.singles.map { single ->
                                ExploreCardItem(
                                    key = "single_${single.id}",
                                    title = single.title,
                                    subtitle = single.artist,
                                    artworkUrl = single.artworkUrl,
                                )
                            }
                            ExploreVinylMixRail(
                                items = singleCards,
                                onItemClick = { index ->
                                    artist.singles.getOrNull(index)?.let(onOpenAlbum)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionDetailHeader(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    isSearchActive: Boolean,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onSearchToggle: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onDownloadAll: () -> Unit,
) {
    val colors = rememberExploreCardColors(artworkUrl)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.container,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.content,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.subContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // Row 1: Play | Shuffle | Search (icon)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onPlayAll,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onShufflePlay,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.content.copy(alpha = 0.14f),
                        contentColor = colors.content,
                    ),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.explore_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalIconButton(
                    onClick = onSearchToggle,
                    modifier = Modifier.size(40.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isSearchActive) colors.accent else colors.content.copy(alpha = 0.14f),
                        contentColor = if (isSearchActive) colors.onAccent else colors.content,
                    ),
                ) {
                    Icon(
                        imageVector = if (isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            // Row 2: Save as playlist | Download all
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onSaveAsPlaylist,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.content.copy(alpha = 0.14f),
                        contentColor = colors.content,
                    ),
                ) {
                    Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.explore_save_as_playlist), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = onDownloadAll,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.content.copy(alpha = 0.14f),
                        contentColor = colors.content,
                    ),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.explore_download_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ExploreErrorCard(message: String, onRetry: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry")
            }
        }
    }
}

private fun formatDurationSec(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", m, s)
}
