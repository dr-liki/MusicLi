package com.drliki.MusicLi.presentation.viewmodel

import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.os.Trace
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.Animatable
import androidx.core.content.ContextCompat
import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.data.model.LibraryTabId
import androidx.core.net.toUri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.Timeline
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.database.AlbumArtThemeDao
import com.drliki.MusicLi.data.media.CoverArtUpdate
import com.drliki.MusicLi.data.media.CustomMetadataChanges
import com.drliki.MusicLi.data.model.Album
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.ExploreSearchTapBehavior
import com.drliki.MusicLi.data.model.FolderSource
import com.drliki.MusicLi.data.model.Genre
import com.drliki.MusicLi.data.model.LockedQueueBlockedAction
import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.LyricsSourcePreference
import com.drliki.MusicLi.data.model.PlaybackQueueDetail
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.QueueLockPromptState
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.QueueSyncMode
import com.drliki.MusicLi.data.network.lyrics.LyricsTranslator
import com.drliki.MusicLi.data.model.SearchFilterType
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.SongTapAction
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.YearGroup
import com.drliki.MusicLi.data.model.toLibraryTabIdOrNull
import com.drliki.MusicLi.data.provider.SharedArtworkContentProvider
import com.drliki.MusicLi.data.preferences.CarouselStyle
import com.drliki.MusicLi.data.preferences.GenreCardStyle
import com.drliki.MusicLi.data.repository.sortYearGroups
import com.drliki.MusicLi.data.preferences.LibraryNavigationMode
import com.drliki.MusicLi.data.preferences.NavBarStyle
import com.drliki.MusicLi.data.preferences.PlayNextMode
import com.drliki.MusicLi.data.preferences.FullPlayerLoadingTweaks
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.data.preferences.ThemePreferencesRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.preferences.dataStore
import com.drliki.MusicLi.data.preferences.AlbumArtQuality
import com.drliki.MusicLi.data.preferences.ThemePreference
import com.drliki.MusicLi.data.preferences.restartsAtPosition
import com.drliki.MusicLi.data.preferences.SwipeToQueueAction
import com.drliki.MusicLi.data.repository.LyricsSearchResult
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import com.drliki.MusicLi.data.service.MusicNotificationProvider
import com.drliki.MusicLi.data.service.MusicService
import com.drliki.MusicLi.data.service.http.MediaFileHttpServerService
import com.drliki.MusicLi.data.service.player.DualPlayerEngine
import com.drliki.MusicLi.data.worker.SyncManager
import com.drliki.MusicLi.di.DispatcherProvider
import com.drliki.MusicLi.utils.AppShortcutManager
import com.drliki.MusicLi.utils.ValidatedLyricsImport
import com.drliki.MusicLi.utils.QueueUtils
import com.drliki.MusicLi.utils.MediaItemBuilder
import com.drliki.MusicLi.utils.LocalArtworkUri
import com.drliki.MusicLi.utils.LyricsUtils
import com.drliki.MusicLi.utils.StorageType
import com.drliki.MusicLi.utils.StorageUtils
import com.drliki.MusicLi.utils.traceSection
import com.drliki.MusicLi.utils.ZipShareHelper
import com.drliki.MusicLi.presentation.selection.flattenDistinctGroups
import com.drliki.MusicLi.presentation.navigation.PlayerSheetBackCoordinator
import com.drliki.MusicLi.presentation.selection.effectiveLibraryStorageFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import androidx.paging.PagingData
import androidx.paging.cachedIn
import coil.memory.MemoryCache
import com.drliki.MusicLi.data.diagnostics.AdvancedPerformanceDiagnostics

private const val ENABLE_FOLDERS_SOURCE_SWITCHING = true
private const val MAX_ALBUM_BATCH_SELECTION = 6
private const val SONG_ID_QUERY_CHUNK_SIZE = 900
private const val HOME_MIX_PREVIEW_LIMIT = 48
private const val EXTERNAL_SONG_ID_PREFIX = "external:"
private val LOCAL_PLAYBACK_SCHEMES = setOf("content", "file", "android.resource")
// Shuffle All, the shuffle tile and play-random queue up to this many random songs. The queue is
// attached in batches and the crossfade window is spliced back after each swap, so large queues
// stay intact.
private const val SHUFFLE_ALL_SONG_LIMIT = 10_000
// How long the current queue index has to hold still before the neighbours' palettes are preloaded.
internal const val PALETTE_NEIGHBOR_PRELOAD_DEBOUNCE_MS = 220L

private fun List<Song>.toPlaybackQueue(): ImmutableList<Song> = when (this) {
    is PersistentList<Song> -> this
    is ImmutableList<Song> -> this
    else -> this.toPersistentList()
}

private fun ImmutableList<Song>.asPersistentPlaybackQueue(): PersistentList<Song> =
    this as? PersistentList<Song> ?: this.toPersistentList()

private fun ImmutableList<Song>.replaceSong(updatedSong: Song): ImmutableList<Song> {
    val index = indexOfFirst { it.id == updatedSong.id }
    if (index == -1) return this
    return asPersistentPlaybackQueue().replacingAt(index, updatedSong)
}

private fun ImmutableList<Song>.removeSongById(songId: String): ImmutableList<Song> {
    val index = indexOfFirst { it.id == songId }
    if (index == -1) return this
    return asPersistentPlaybackQueue().removingAt(index)
}

private fun ImmutableList<Song>.moveSong(fromIndex: Int, toIndex: Int): ImmutableList<Song> {
    if (fromIndex == toIndex || fromIndex !in indices || toIndex !in indices) return this
    val movedSong = this[fromIndex]
    return asPersistentPlaybackQueue()
        .removingAt(fromIndex)
        .addingAt(toIndex, movedSong)
}

private fun moveQueueIndex(index: Int, fromIndex: Int, toIndex: Int): Int {
    if (index == C.INDEX_UNSET || fromIndex == toIndex) return index
    return when {
        index == fromIndex -> toIndex
        fromIndex < toIndex && index in (fromIndex + 1)..toIndex -> index - 1
        toIndex < fromIndex && index in toIndex until fromIndex -> index + 1
        else -> index
    }
}

private data class QueueTimelineSignature(
    val count: Int,
    val orderHash: Long,
    val firstMediaId: String?,
    val lastMediaId: String?
)

data class PlaybackAudioMetadata(
    val mediaId: String? = null,
    val mimeType: String? = null,
    val bitrate: Int? = null,
    val sampleRate: Int? = null,
    val channelCount: Int? = null,
    val bitDepth: Int? = null
)

/**
 * A Locate request for one Library list. [index] is the current song's position in [tab]'s own
 * order, so only that tab's list scrolls; a neighbouring pager page keeps its position.
 */
data class LocateScrollRequest(
    val tab: LibraryTabId,
    val index: Int
)

private data class SortOptionsSnapshot(
    val songSort: SortOption,
    val albumSort: SortOption,
    val artistSort: SortOption,
    val folderSort: SortOption,
    val favoriteSort: SortOption,
)

private data class PreparedPlaybackQueueSegments(
    val beforeCurrent: List<MediaItem>,
    val afterCurrent: List<MediaItem>,
    val currentIndex: Int
)

private data class PendingMetadataEdit(
    val song: Song,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val composer: String,
    val genre: String,
    val lyrics: String,
    val trackNumber: Int,
    val discNumber: Int?,
    val replayGainTrackGainDb: String?,
    val replayGainAlbumGainDb: String?,
    val coverArtUpdate: CoverArtUpdate?,
    val customMetadataChanges: CustomMetadataChanges
)

private data class PendingBatchMetadataEdit(
    val songs: List<Song>,
    val title: String?,
    val artist: String?,
    val album: String?,
    val albumArtist: String?,
    val composer: String?,
    val genre: String?,
    val lyrics: String?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val replayGainTrackGainDb: String?,
    val replayGainAlbumGainDb: String?,
    val coverArtUpdate: CoverArtUpdate?,
    val onSelectionFinished: () -> Unit
)

private data class PendingLyricsSave(
    val song: Song,
    val lyrics: Lyrics,
    val preferSynced: Boolean
)

private data class ResolvedAlbumSelection(
    val albums: List<Album>,
    val songs: List<Song>,
    val wasTrimmed: Boolean
)

@androidx.annotation.OptIn(UnstableApi::class)
@SuppressLint("LogNotTimber")
@OptIn(coil.annotation.ExperimentalCoilApi::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val albumArtThemeDao: AlbumArtThemeDao,
    val syncManager: SyncManager,

    private val dualPlayerEngine: DualPlayerEngine,
    private val appShortcutManager: AppShortcutManager,
    private val listeningStatsTracker: ListeningStatsTracker,
    private val dailyMixStateHolder: DailyMixStateHolder,
    private val lyricsStateHolder: LyricsStateHolder,
    private val lyricsTranslator: LyricsTranslator,
    private val queueStateHolder: QueueStateHolder,
    private val queueUndoStateHolder: QueueUndoStateHolder,
    private val playlistDismissUndoStateHolder: PlaylistDismissUndoStateHolder,
    private val playbackStateHolder: PlaybackStateHolder,
    val multiQueueCoordinator: MultiQueueCoordinator,
    private val connectivityStateHolder: ConnectivityStateHolder,
    private val sleepTimerStateHolder: SleepTimerStateHolder,
    private val castStateHolder: CastStateHolder,
    private val castRouteStateHolder: CastRouteStateHolder,
    private val castTransferStateHolder: CastTransferStateHolder,
    private val searchStateHolder: SearchStateHolder,
    private val libraryStateHolder: LibraryStateHolder,
    private val folderNavigationStateHolder: FolderNavigationStateHolder,
    private val libraryTabsStateHolder: LibraryTabsStateHolder,
    private val metadataEditStateHolder: MetadataEditStateHolder,
    private val songRemovalStateHolder: SongRemovalStateHolder,
    private val externalMediaStateHolder: ExternalMediaStateHolder,
    val themeStateHolder: ThemeStateHolder,
    val multiSelectionStateHolder: MultiSelectionStateHolder,
    val playlistSelectionStateHolder: PlaylistSelectionStateHolder,
    private val sessionToken: SessionToken,
    private val mediaControllerFactory: com.drliki.MusicLi.data.media.MediaControllerFactory,
    private val dispatchers: DispatcherProvider,
    @com.drliki.MusicLi.di.AppScope private val appScope: kotlinx.coroutines.CoroutineScope,
) : ViewModel() {

    private val queueSwitchGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val activeQueueMutationChannel =
        kotlinx.coroutines.channels.Channel<suspend () -> Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED)

    private val _playerUiState = MutableStateFlow(PlayerUiState())
    val playerUiState: StateFlow<PlayerUiState> = _playerUiState.asStateFlow()

    val queueFlow: StateFlow<ImmutableList<Song>> = _playerUiState
        .map { it.currentPlaybackQueue }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = persistentListOf()
        )

    val allQueues: StateFlow<List<PlaybackQueueSummary>> = multiQueueCoordinator.allQueuesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeQueueSummary: StateFlow<PlaybackQueueSummary?> = multiQueueCoordinator.activeQueueSummaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val peekedQueueDetail: StateFlow<PlaybackQueueDetail?> = multiQueueCoordinator.peekedQueueDetailFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val showQueueSwitcherSheet: StateFlow<Boolean> = multiQueueCoordinator.showQueueSwitcher
    val targetQueuePickerRequest: StateFlow<TargetQueuePickerRequest?> = multiQueueCoordinator.targetQueuePicker
    val newQueueDialogRequest: StateFlow<NewQueueDialogRequest?> = multiQueueCoordinator.newQueueDialog
    val splitQueueDialogRequest: StateFlow<SplitQueueDialogRequest?> = multiQueueCoordinator.splitQueueDialog
    val unpinEvictConfirmRequest: StateFlow<UnpinEvictConfirmRequest?> = multiQueueCoordinator.unpinEvictConfirm
    val exploreSearchTapSong: StateFlow<Song?> = multiQueueCoordinator.exploreSearchTapSong
    val queueLockPrompt: StateFlow<QueueLockPromptState?> = multiQueueCoordinator.queueLockPrompt

    val showHomeResumeQueues: StateFlow<Boolean> = userPreferencesRepository.showHomeResumeQueuesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val perQueuePlaybackSpeedEnabled: StateFlow<Boolean> =
        userPreferencesRepository.perQueuePlaybackSpeedEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val queuesNavigationMode: StateFlow<com.drliki.MusicLi.data.model.QueuesNavigationMode> =
        userPreferencesRepository.queuesNavigationModeFlow
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                com.drliki.MusicLi.data.model.QueuesNavigationMode.DEFAULT
            )

    val resumeQueueTileAction: StateFlow<com.drliki.MusicLi.data.model.ResumeQueueTileAction> =
        userPreferencesRepository.resumeQueueTileActionFlow
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                com.drliki.MusicLi.data.model.ResumeQueueTileAction.DEFAULT
            )

    val effectivePlaybackSpeed: StateFlow<Float> = combine(
        userPreferencesRepository.playbackSpeedFlow,
        perQueuePlaybackSpeedEnabled,
        activeQueueSummary,
    ) { globalSpeed, perQueueEnabled, activeSummary ->
        val queueSpeed = if (perQueueEnabled) activeSummary?.playbackSpeed else null
        queueSpeed ?: globalSpeed
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.0f)

    val chromecastEnabled: StateFlow<Boolean> = userPreferencesRepository.chromecastEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val isRemotePlaybackActive: StateFlow<Boolean> = castStateHolder.isRemotePlaybackActive
    val isCastConnecting: StateFlow<Boolean> = castStateHolder.isCastConnecting
    val selectedCastRouteName: StateFlow<String?> = combine(
        castStateHolder.isRemotePlaybackActive,
        castStateHolder.selectedRoute
    ) { active, route ->
        if (active) route?.name?.takeIf { it.isNotBlank() } else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val stablePlayerState: StateFlow<StablePlayerState> = playbackStateHolder.stablePlayerState
    val albumArtPaletteStyle: StateFlow<AlbumArtPaletteStyle> = themePreferencesRepository
        .albumArtPaletteStyleFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AlbumArtPaletteStyle.default
        )
    /**
     * High-frequency playback position should not force global UI recomposition.
     * Keep a dedicated position flow for real-time UI elements (seek bars, lyrics timing).
     */
    val currentPlaybackPosition: StateFlow<Long> = playbackStateHolder.currentPosition
    val playbackHistory = listeningStatsTracker.playbackHistory

    private val lyricsLoadCallback = object : LyricsLoadCallback {
        override fun onLoadingStarted(songId: String) {
            playbackStateHolder.updateStablePlayerState { state ->
                if (state.currentSong?.id != songId) state
                else state.copy(isLoadingLyrics = true, lyrics = null)
            }
        }

        override fun onLyricsLoaded(songId: String, lyrics: Lyrics?) {
            playbackStateHolder.updateStablePlayerState { state ->
                if (state.currentSong?.id != songId) state
                else {
                    com.drliki.MusicLi.data.service.origin.OriginOsMusicCard.publishPlayerLyrics(
                        songId = songId,
                        lines = lyrics?.synced,
                    )
                    state.copy(isLoadingLyrics = false, lyrics = lyrics)
                }
            }
        }
    }



    private val _playlistPickerStorageFilter = MutableStateFlow(com.drliki.MusicLi.data.model.StorageFilter.OFFLINE)
    val playlistPickerStorageFilter: StateFlow<com.drliki.MusicLi.data.model.StorageFilter> = _playlistPickerStorageFilter.asStateFlow()

    /**
     * Paginated songs for efficient display in LibraryScreen.
     * Uses Paging 3 for memory-efficient loading of large libraries.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val paginatedSongs: Flow<PagingData<Song>> = libraryStateHolder.songsPagingFlow
        .cachedIn(viewModelScope)

    val secondarySongSortOption = userPreferencesRepository.songsSecondarySortOptionFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setSecondarySongSortOption(option: SortOption?) {
        viewModelScope.launch {
            userPreferencesRepository.setSongsSecondarySortOption(option)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val playlistPickerFavoriteSongs: Flow<PagingData<Song>> = combine(
        libraryStateHolder.currentSongSortOption,
        _playlistPickerStorageFilter
    ) { sortOption, storageFilter ->
        sortOption to storageFilter
    }
        .flatMapLatest { (sortOption, storageFilter) ->
            musicRepository.getPaginatedFavoriteSongs(
                sortOption = sortOption,
                storageFilter = storageFilter
            )
        }
        .cachedIn(viewModelScope)

    @OptIn(ExperimentalCoroutinesApi::class)
    val playlistPickerSongs: Flow<PagingData<Song>> = combine(
        libraryStateHolder.currentSongSortOption,
        _playlistPickerStorageFilter
    ) { sortOption, storageFilter ->
        sortOption to storageFilter
    }
        .flatMapLatest { (sortOption, storageFilter) ->
            musicRepository.getPaginatedSongs(
                sortOption = sortOption,
                storageFilter = storageFilter
            )
        }
        .cachedIn(viewModelScope)

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentSongArtists: StateFlow<ImmutableList<Artist>> = stablePlayerState
        .map { it.currentSong?.id }
        .distinctUntilChanged()
        .flatMapLatest { songId ->
            val idLong = songId?.toLongOrNull()
            if (idLong == null) flowOf<ImmutableList<Artist>>(persistentListOf())
            else musicRepository.getArtistsForSong(idLong).map { it.toImmutableList() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), persistentListOf())

    private val _sheetState = MutableStateFlow(PlayerSheetState.COLLAPSED)
    val sheetState: StateFlow<PlayerSheetState> = _sheetState.asStateFlow()
    private val _isSheetVisible = MutableStateFlow(false)
    private val _bottomBarHeight = MutableStateFlow(0)
    val bottomBarHeight: StateFlow<Int> = _bottomBarHeight.asStateFlow()
    private val _predictiveBackCollapseFraction = MutableStateFlow(0f)
    val predictiveBackCollapseFraction: StateFlow<Float> = _predictiveBackCollapseFraction.asStateFlow()
    private val _predictiveBackSwipeEdge = MutableStateFlow<Int?>(null)
    val predictiveBackSwipeEdge: StateFlow<Int?> = _predictiveBackSwipeEdge.asStateFlow()
    private val _isQueueSheetVisible = MutableStateFlow(false)
    val isQueueSheetVisible: StateFlow<Boolean> = _isQueueSheetVisible.asStateFlow()
    internal val playerSheetBackCoordinator = PlayerSheetBackCoordinator()

    val playerContentExpansionFraction = Animatable(0f)

    private val _isMiniPlayerDismissing = MutableStateFlow(false)
    val isMiniPlayerDismissing: StateFlow<Boolean> = _isMiniPlayerDismissing.asStateFlow()

    fun setMiniPlayerDismissing(dismissing: Boolean) {
        _isMiniPlayerDismissing.value = dismissing
    }

    private val _selectedSongForInfo = MutableStateFlow<Song?>(null)
    val selectedSongForInfo: StateFlow<Song?> = _selectedSongForInfo.asStateFlow()

    val currentAlbumArtColorSchemePair: StateFlow<ColorSchemePair?> = themeStateHolder.currentAlbumArtColorSchemePair
    val activePlayerColorSchemePair: StateFlow<ColorSchemePair?> = themeStateHolder.activePlayerColorSchemePair
    val currentThemedAlbumArtUri: StateFlow<String?> = themeStateHolder.currentAlbumArtUri

    val playerThemePreference: StateFlow<String> = themePreferencesRepository.playerThemePreferenceFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ThemePreference.ALBUM_ART
        )

    val navBarCornerRadius: StateFlow<Int> = userPreferencesRepository.navBarCornerRadiusFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 32)

    val navBarStyle: StateFlow<String> = userPreferencesRepository.navBarStyleFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = NavBarStyle.DEFAULT
        )

    val swipeToQueueAction: StateFlow<SwipeToQueueAction> = userPreferencesRepository.swipeToQueueActionFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SwipeToQueueAction.OFF
        )

    // Eagerly: the tap decision reads this value synchronously, with no UI subscriber guaranteed.
    val songTapAction: StateFlow<SongTapAction> = userPreferencesRepository.songTapActionFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SongTapAction.DEFAULT
        )

    /** A list tap waiting for the user to pick Play now / Play next / Add to queue (ASK setting). */
    data class PendingSongTap(val song: Song, val playNow: () -> Unit)

    private val _pendingSongTap = MutableStateFlow<PendingSongTap?>(null)
    val pendingSongTap: StateFlow<PendingSongTap?> = _pendingSongTap.asStateFlow()

    private val playNextPointerTracker = PlayNextPointerTracker()

    val playNextMode: StateFlow<PlayNextMode> = userPreferencesRepository.playNextModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = PlayNextMode.default
        )

    fun setPlayNextMode(mode: PlayNextMode) {
        viewModelScope.launch {
            userPreferencesRepository.setPlayNextMode(mode)
        }
    }

    val navBarCompactMode: StateFlow<Boolean> = userPreferencesRepository.navBarCompactModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val libraryNavigationMode: StateFlow<String> = userPreferencesRepository.libraryNavigationModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LibraryNavigationMode.TAB_ROW
        )

    val carouselStyle: StateFlow<String> = userPreferencesRepository.carouselStyleFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = CarouselStyle.NO_PEEK
        )

    val fullPlayerLoadingTweaks: StateFlow<FullPlayerLoadingTweaks> = userPreferencesRepository.fullPlayerLoadingTweaksFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = FullPlayerLoadingTweaks()
        )

    val showPlayerFileInfo: StateFlow<Boolean> = userPreferencesRepository.showPlayerFileInfoFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val syncedVideoEnabled: StateFlow<Boolean> = userPreferencesRepository.syncedVideoEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    /**
     * Whether tapping the background of the player sheet toggles its state.
     * When disabled, users must use gestures or buttons to expand/collapse.
     */
    val tapBackgroundClosesPlayer: StateFlow<Boolean> = userPreferencesRepository.tapBackgroundClosesPlayerFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val hapticsEnabled: StateFlow<Boolean> = userPreferencesRepository.hapticsEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val currentSongLyricsSyncOffset: StateFlow<Int> = lyricsStateHolder.currentSongSyncOffset

    val lyricsSourcePreference: StateFlow<LyricsSourcePreference> = userPreferencesRepository.lyricsSourcePreferenceFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = LyricsSourcePreference.EMBEDDED_FIRST
        )

    val immersiveLyricsEnabled: StateFlow<Boolean> = userPreferencesRepository.immersiveLyricsEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val nowPlayingMiniLyricsEnabled: StateFlow<Boolean> = userPreferencesRepository.nowPlayingMiniLyricsEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val pipAutoEnterMode: StateFlow<com.drliki.MusicLi.data.preferences.PipAutoEnterMode> =
        userPreferencesRepository.pipAutoEnterModeFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = com.drliki.MusicLi.data.preferences.PipAutoEnterMode.default
            )

    val pipShowLyrics: StateFlow<Boolean> = userPreferencesRepository.pipShowLyricsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val nowPlayingLayout: StateFlow<com.drliki.MusicLi.data.preferences.NowPlayingLayout> =
        userPreferencesRepository.nowPlayingLayoutFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = com.drliki.MusicLi.data.preferences.NowPlayingLayout.default
            )

    val fullscreenPlayerEnabled: StateFlow<Boolean> =
        userPreferencesRepository.fullscreenPlayerEnabledFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = false
            )

    val immersiveLyricsTimeout: StateFlow<Long> = userPreferencesRepository.immersiveLyricsTimeoutFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 4000L
        )

    private val _isImmersiveTemporarilyDisabled = MutableStateFlow(false)
    val isImmersiveTemporarilyDisabled: StateFlow<Boolean> = _isImmersiveTemporarilyDisabled.asStateFlow()

    fun setImmersiveTemporarilyDisabled(disabled: Boolean) {
        _isImmersiveTemporarilyDisabled.value = disabled
    }

    val albumArtQuality: StateFlow<AlbumArtQuality> = userPreferencesRepository.albumArtQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumArtQuality.MEDIUM)

    fun setLyricsSyncOffset(songId: String, offsetMs: Int) {
        lyricsStateHolder.setSyncOffset(songId, offsetMs)
    }

    val useSmoothCorners: StateFlow<Boolean> = userPreferencesRepository.useSmoothCornersFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )



    private val _isInitialThemePreloadComplete = MutableStateFlow(false)

    val isEndOfTrackTimerActive: StateFlow<Boolean> = sleepTimerStateHolder.isEndOfTrackTimerActive
    val activeTimerValueDisplay: StateFlow<String?> = sleepTimerStateHolder.activeTimerValueDisplay
    val activeTimerDurationMinutes: StateFlow<Int?> = sleepTimerStateHolder.activeTimerDurationMinutes
    val playCount: StateFlow<Float> = sleepTimerStateHolder.playCount

    val lyricsSearchUiState: StateFlow<LyricsSearchUiState> = lyricsStateHolder.searchUiState

    private var bufferingDebounceJob: Job? = null



    private val _toastEvents = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val toastEvents = _toastEvents.asSharedFlow()

    private val _writePermissionRequest = MutableSharedFlow<android.content.IntentSender>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val writePermissionRequest: SharedFlow<android.content.IntentSender> = _writePermissionRequest.asSharedFlow()

    private val _deletePermissionRequest = MutableSharedFlow<android.content.IntentSender>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val deletePermissionRequest: SharedFlow<android.content.IntentSender> = _deletePermissionRequest.asSharedFlow()

    private var pendingMetadataEdit: PendingMetadataEdit? = null
    private var pendingBatchMetadataEdit: PendingBatchMetadataEdit? = null
    private var pendingLyricsSave: PendingLyricsSave? = null
    private var pendingLyricsMetadataWrite: com.drliki.MusicLi.presentation.viewmodel.PendingLyricsMetadataWrite? = null
    /** A write request for songs left cut off by an interrupted save is waiting for its result. */
    private var pendingInterruptedSaveRestore = false
    /** Cut-off songs already asked about, so a denied request is not repeated while this ViewModel lives. */
    private val askedInterruptedSaveRestoreUris = mutableSetOf<String>()
    /** Counts answered write requests, so a waiting restore prompt can tell one has finished. */
    private val answeredWriteRequests = MutableStateFlow(0)
    private var pendingDeleteSong: Song? = null
    private var pendingDeleteCallback: ((Boolean) -> Unit)? = null

    data class ExploreArtistNavigationRequest(
        val saavnSongId: String?,
        val artistName: String,
    )

    data class ExploreAlbumNavigationRequest(
        val saavnSongId: String?,
        val albumName: String,
        val artistName: String = "",
    )

    private val _albumNavigationRequests = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val albumNavigationRequests = _albumNavigationRequests.asSharedFlow()
    private val _artistNavigationRequests = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val artistNavigationRequests = _artistNavigationRequests.asSharedFlow()
    private val _exploreArtistNavigationRequests = MutableStateFlow<ExploreArtistNavigationRequest?>(null)
    val exploreArtistNavigationRequests: StateFlow<ExploreArtistNavigationRequest?> =
        _exploreArtistNavigationRequests.asStateFlow()
    private val _exploreAlbumNavigationRequests = MutableStateFlow<ExploreAlbumNavigationRequest?>(null)
    val exploreAlbumNavigationRequests: StateFlow<ExploreAlbumNavigationRequest?> =
        _exploreAlbumNavigationRequests.asStateFlow()
    private val _exploreDeepLinkRequests =
        MutableStateFlow<com.drliki.MusicLi.data.explore.ExploreDeepLink?>(null)
    val exploreDeepLinkRequests: StateFlow<com.drliki.MusicLi.data.explore.ExploreDeepLink?> =
        _exploreDeepLinkRequests.asStateFlow()
    private val _searchNavDoubleTapEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val searchNavDoubleTapEvents = _searchNavDoubleTapEvents.asSharedFlow()
    
    private val _scrollToIndexEvent = MutableSharedFlow<LocateScrollRequest>(extraBufferCapacity = 1)
    val scrollToIndexEvent = _scrollToIndexEvent.asSharedFlow()
    
    private var albumNavigationJob: Job? = null
    private var artistNavigationJob: Job? = null
    private var fullQueuePlaybackJob: Job? = null
    private var fullQueuePlaybackToken: Long = 0L
    private var directPlaybackJob: Job? = null
    private var directPlaybackToken: Long = 0L
    private var pendingQueueSegmentsJob: Job? = null

    /**
     * Finds the current song in [tab]'s list and emits its index on [scrollToIndexEvent].
     * Liked only holds favourites in its own sort, so its index comes from that order rather
     * than from the full Songs order.
     */
    fun requestLocateCurrentSong(tab: LibraryTabId) {
        val currentSong = stablePlayerState.value.currentSong ?: return

        viewModelScope.launch {
            try {
                val state = playerUiState.value
                val storageFilter = currentEffectiveLibraryStorageFilter(state)

                val sortedIds = if (tab == LibraryTabId.LIKED) {
                    musicRepository.getFavoriteSongIdsSorted(state.currentFavoriteSortOption, storageFilter)
                } else {
                    musicRepository.getSongIdsSorted(state.currentSongSortOption, storageFilter)
                }

                val unifiedId = currentSong.id.toLongOrNull()
                    ?: currentSong.contentUriString
                        .takeIf { it.isNotBlank() }
                        ?.let { musicRepository.getSongIdByContentUri(it) }

                val index = unifiedId?.let { sortedIds.indexOf(it) } ?: -1

                if (index != -1) {
                    _scrollToIndexEvent.emit(LocateScrollRequest(tab = tab, index = index))
                } else {
                    sendToast(context.getString(R.string.player_song_not_found_in_list))
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to locate current song")
                sendToast(context.getString(R.string.player_could_not_locate_song))
            }
        }
    }

    fun showAndPlaySongFromLibrary(
        song: Song,
        queueName: String = context.getString(R.string.tab_library),
        isVoluntaryPlay: Boolean = true
    ) {
        launchLatestFullQueuePlayback(
            song = song,
            queueName = queueName,
            isVoluntaryPlay = isVoluntaryPlay,
            queueDescriptor = QueueContextDescriptor(
                queueId = QueueKey.library(),
                title = queueName,
                sourceType = QueueSourceType.LIBRARY,
                contextRef = "library",
            ),
            failureMessage = "Failed to build full library queue for songId=%s"
        ) {
            val sortOption = playerUiState.value.currentSongSortOption
            val storageFilter = currentEffectiveLibraryStorageFilter()
            musicRepository.getSongIdsSorted(sortOption, storageFilter)
        }
    }

    fun showAndPlaySongFromFavorites(
        song: Song,
        queueName: String = context.getString(R.string.queue_name_liked_songs),
        isVoluntaryPlay: Boolean = true
    ) {
        launchLatestFullQueuePlayback(
            song = song,
            queueName = queueName,
            isVoluntaryPlay = isVoluntaryPlay,
            queueDescriptor = QueueContextDescriptor(
                queueId = QueueKey.liked(),
                title = queueName,
                sourceType = QueueSourceType.LIKED,
                contextRef = "liked",
            ),
            failureMessage = "Failed to build favorites queue for songId=%s"
        ) {
            val sortOption = playerUiState.value.currentFavoriteSortOption
            val storageFilter = currentEffectiveLibraryStorageFilter()
            musicRepository.getFavoriteSongIdsSorted(sortOption, storageFilter)
        }
    }

    suspend fun getSongsForCurrentLibrarySelection(): List<Song> {
        val state = playerUiState.value
        val sortedIds = musicRepository.getSongIdsSorted(
            state.currentSongSortOption,
            currentEffectiveLibraryStorageFilter(state),
        )
        return resolvePlaybackQueueFromSortedIds(sortedIds)
    }

    suspend fun getArtistsForCurrentLibrarySelection(): List<Artist> {
        val state = playerUiState.value
        return musicRepository.getArtistsPage(
            limit = -1,
            offset = 0,
            sortOption = state.currentArtistSortOption,
            storageFilter = currentEffectiveLibraryStorageFilter(state),
        )
    }

    /** Every song in the Liked list as it is sorted and filtered on screen, not just the loaded pages. */
    suspend fun getSongsForCurrentFavoriteSelection(): List<Song> {
        val state = playerUiState.value
        val sortedIds = musicRepository.getFavoriteSongIdsSorted(
            state.currentFavoriteSortOption,
            currentEffectiveLibraryStorageFilter(state),
        )
        return resolvePlaybackQueueFromSortedIds(sortedIds)
    }

    private fun currentEffectiveLibraryStorageFilter(
        state: PlayerUiState = playerUiState.value,
    ): com.drliki.MusicLi.data.model.StorageFilter {
        return effectiveLibraryStorageFilter(
            selected = state.currentStorageFilter,
            hideLocalMedia = state.hideLocalMedia,
        )
    }

    private fun launchLatestFullQueuePlayback(
        song: Song,
        queueName: String,
        isVoluntaryPlay: Boolean,
        queueDescriptor: QueueContextDescriptor? = null,
        failureMessage: String,
        sortedIdsProvider: suspend () -> List<Long>
    ) {
        cancelPendingFullQueuePlayback()
        cancelPendingDirectPlayback()
        val requestToken = fullQueuePlaybackToken

        fullQueuePlaybackJob = viewModelScope.launch {
            try {
                val sortedIds = sortedIdsProvider()
                throwIfFullQueuePlaybackRequestIsStale(requestToken)

                val fullQueue = resolvePlaybackQueueFromSortedIds(sortedIds)
                throwIfFullQueuePlaybackRequestIsStale(requestToken)

                showAndPlaySong(
                    song = song,
                    contextSongs = fullQueue.ifEmpty { listOf(song) },
                    queueName = queueName,
                    isVoluntaryPlay = isVoluntaryPlay,
                    cancelPendingQueueBuild = false,
                    queueDescriptor = queueDescriptor,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (requestToken != fullQueuePlaybackToken) {
                    return@launch
                }

                Timber.e(error, failureMessage, song.id)
                val fallbackQueue = libraryStateHolder.allSongs.value.takeIf { songs ->
                    songs.isNotEmpty() && songs.any { it.id == song.id }
                } ?: listOf(song)
                showAndPlaySong(
                    song = song,
                    contextSongs = fallbackQueue,
                    queueName = queueName,
                    isVoluntaryPlay = isVoluntaryPlay,
                    cancelPendingQueueBuild = false,
                    queueDescriptor = queueDescriptor,
                )
            }
        }
    }

    private fun cancelPendingFullQueuePlayback() {
        fullQueuePlaybackToken += 1L
        fullQueuePlaybackJob?.cancel()
        fullQueuePlaybackJob = null
    }

    private fun throwIfFullQueuePlaybackRequestIsStale(requestToken: Long) {
        if (requestToken != fullQueuePlaybackToken) {
            throw CancellationException("Stale full-queue playback request")
        }
    }

    private fun beginDirectPlaybackRequest(): Long {
        directPlaybackToken += 1L
        directPlaybackJob?.cancel()
        directPlaybackJob = null
        pendingQueueSegmentsJob?.cancel()
        pendingQueueSegmentsJob = null
        return directPlaybackToken
    }

    private fun cancelPendingDirectPlayback() {
        cancelPendingDirectPlaybackBuild()
        pendingQueueSegmentsJob?.cancel()
        pendingQueueSegmentsJob = null
    }

    private fun cancelPendingDirectPlaybackBuild() {
        directPlaybackToken += 1L
        directPlaybackJob?.cancel()
        directPlaybackJob = null
    }

    private fun throwIfDirectPlaybackRequestIsStale(requestToken: Long) {
        if (requestToken != directPlaybackToken) {
            throw CancellationException("Stale direct playback request")
        }
    }

    private suspend fun resolvePlaybackQueueFromSortedIds(sortedIds: List<Long>): List<Song> {
        if (sortedIds.isEmpty()) return emptyList()

        val orderedIds = sortedIds.map(Long::toString)
        val cachedSongsById = libraryStateHolder.allSongsById.value
        val missingIds = ArrayList<String>()
        val cachedQueue = ArrayList<Song>(orderedIds.size)

        withContext(dispatchers.default) {
            orderedIds.forEach { songId ->
                val cachedSong = cachedSongsById[songId]
                if (cachedSong != null) {
                    cachedQueue.add(cachedSong)
                } else {
                    missingIds.add(songId)
                }
            }
        }

        if (missingIds.isEmpty()) {
            return cachedQueue
        }

        val missingSongsById = getSongsByIdsChunked(missingIds).associateBy { it.id }
        return withContext(dispatchers.default) {
            val finalQueue = ArrayList<Song>(orderedIds.size)
            orderedIds.forEach { songId ->
                val resolvedSong = cachedSongsById[songId] ?: missingSongsById[songId]
                if (resolvedSong != null) {
                    finalQueue.add(resolvedSong)
                }
            }
            finalQueue
        }
    }

    private suspend fun getSongsByIdsChunked(songIds: List<String>): List<Song> {
        if (songIds.isEmpty()) return emptyList()
        if (songIds.size <= SONG_ID_QUERY_CHUNK_SIZE) {
            return musicRepository.getSongsByIds(songIds).first()
        }

        return withContext(dispatchers.io) {
            buildList(songIds.size) {
                songIds.chunked(SONG_ID_QUERY_CHUNK_SIZE).forEach { chunk ->
                    addAll(musicRepository.getSongsByIds(chunk).first())
                }
            }
        }
    }

    val isWifiEnabled: StateFlow<Boolean> = connectivityStateHolder.isWifiEnabled
    val isWifiRadioOn: StateFlow<Boolean> = connectivityStateHolder.isWifiRadioOn
    val wifiName: StateFlow<String?> = connectivityStateHolder.wifiName
    val isBluetoothEnabled: StateFlow<Boolean> = connectivityStateHolder.isBluetoothEnabled
    val bluetoothName: StateFlow<String?> = connectivityStateHolder.bluetoothName
    val bluetoothAudioDeviceStates: StateFlow<List<BluetoothAudioDeviceState>> = connectivityStateHolder.bluetoothAudioDeviceStates
    val bluetoothAudioDevices: StateFlow<List<String>> = connectivityStateHolder.bluetoothAudioDevices



    @Inject
    lateinit var mediaMapper: com.drliki.MusicLi.data.media.MediaMapper

    @Inject
    lateinit var imageCacheManager: com.drliki.MusicLi.data.media.ImageCacheManager

    init {
        viewModelScope.launch { offerToRestoreInterruptedSaves() }
        listeningStatsTracker.initialize(viewModelScope)
        dailyMixStateHolder.initialize(viewModelScope)
        lyricsStateHolder.initialize(viewModelScope, lyricsLoadCallback, playbackStateHolder.stablePlayerState)
        playbackStateHolder.initialize(
            coroutineScope = viewModelScope,
            onCastSeekBlocked = {
                sendToast(context.getString(R.string.cast_seek_unavailable_for_format))
            }
        )
        themeStateHolder.initialize(viewModelScope)
        userPreferencesRepository.chromecastEnabledFlow
            .distinctUntilChanged()
            .onEach { enabled ->
                if (enabled) {
                    castTransferStateHolder.initialize(
                        scope = viewModelScope,
                        getCurrentQueue = { _playerUiState.value.currentPlaybackQueue },
                        updateQueue = { newQueue ->
                            _playerUiState.update { state ->
                                state.copy(currentPlaybackQueue = newQueue.toPlaybackQueue())
                            }
                            persistActiveQueueMutationSoon()
                        },
                        getSongsByIdMap = { libraryStateHolder.allSongsById.value },
                        getPlaybackSpeed = { effectivePlaybackSpeed.value },
                        onTransferBackComplete = {
                            startProgressUpdates()
                            persistActiveQueueMutationSoon()
                        },
                        onSheetVisible = { _isSheetVisible.value = true },
                        onDisconnect = { },
                        onCastError = { message -> sendToast(message) },
                        onSongChanged = { }
                    )
                } else {
                    castTransferStateHolder.disableChromecast()
                }
            }
            .launchIn(viewModelScope)
        effectivePlaybackSpeed
            .onEach { speed ->
                if (castStateHolder.isRemotePlaybackActive.value) {
                    castStateHolder.castPlayer?.setPlaybackSpeed(speed)
                }
            }
            .launchIn(viewModelScope)
        initDiscoverAlbums()

        viewModelScope.launch {
            val activeSummary = runCatching {
                multiQueueCoordinator.multiQueueRepository.migrateLegacySnapshotIfNeeded()
                multiQueueCoordinator.multiQueueRepository.getActiveQueueDetail()?.summary
            }.getOrNull()
            val artworkUri = activeSummary?.currentArtworkUri?.takeIf { it.isNotBlank() }
                ?: runCatching {
                    val snapshot = userPreferencesRepository.getPlaybackQueueSnapshotOnce()
                    val currentItem = if (snapshot?.currentMediaId != null) {
                        snapshot.items.find { it.mediaId == snapshot.currentMediaId }
                    } else {
                        snapshot?.items?.getOrNull(snapshot.currentIndex)
                    }
                    currentItem?.artworkUri?.takeIf { it.isNotBlank() }
                }.getOrNull()
                ?: return@launch

            themeStateHolder.extractAndGenerateColorScheme(
                albumArtUriAsUri = artworkUri.toUri(),
                currentSongUriString = artworkUri,
                isPreload = false
            )
        }

        multiQueueCoordinator.activeQueueSummaryFlow
            .onEach { summary ->
                if (summary != null) {
                    _playerUiState.update { state ->
                        state.copy(
                            currentQueueId = summary.queueId,
                            currentQueueSourceName = summary.title,
                            currentQueueSourceType = summary.sourceType,
                            currentQueueIsPinned = summary.isPinned,
                            currentQueueIsLocked = summary.isLocked,
                            currentQueuePlaybackSpeed = summary.playbackSpeed,
                        )
                    }
                }
            }
            .launchIn(viewModelScope)

        appScope.launch {
            for (mutation in activeQueueMutationChannel) {
                runCatching { mutation() }
                    .onFailure { e -> Timber.tag("PlayerViewModel").w(e, "Ordered queue mutation persist failed") }
            }
        }

        multiQueueCoordinator.allQueuesFlow
            .map { queues -> queues.filter { it.isPinned && it.trackCount > 0 }.take(2).map { it.queueId to it.title } }
            .distinctUntilChanged()
            .onEach { pinned -> appShortcutManager.pushPinnedQueueShortcuts(pinned) }
            .launchIn(viewModelScope)

        multiQueueCoordinator.peekedQueueDetailFlow
            .onEach { detail ->
                _playerUiState.update { state -> state.copy(peekedQueueDetail = detail) }
            }
            .launchIn(viewModelScope)

        multiQueueCoordinator.queueLockPrompt
            .onEach { prompt ->
                _playerUiState.update { state -> state.copy(queueLockPrompt = prompt) }
            }
            .launchIn(viewModelScope)

        dailyMixStateHolder.dailyMixSongs
            .drop(1)
            .onEach { songs ->
                if (songs.isNotEmpty()) {
                    syncRefreshedDailyMixQueue(songs)
                }
            }
            .launchIn(viewModelScope)

        stablePlayerState
            .map { it.currentSong?.albumArtUriString?.takeIf { uri -> uri.isNotBlank() } }
            .distinctUntilChanged()
            // mapLatest cancels the in-flight extraction for songs skipped over during a rapid
            // next/previous burst, so only the latest song's palette is computed. With the
            // neighbour preload below, that song is usually a cache hit already.
            .mapLatest { artworkUri ->
                themeStateHolder.extractAndGenerateColorScheme(
                    albumArtUriAsUri = artworkUri?.toUri(),
                    currentSongUriString = artworkUri,
                    isPreload = false
                )
            }
            .launchIn(viewModelScope)

        // Preload the ±1 queue neighbours' palettes so a skip lands on a cached color scheme and
        // the color animation starts with the carousel instead of trailing it. The debounce
        // (mapLatest restarts the delay on every index change) keeps a skip burst from
        // quantizing every song flicked past. The queue slice is read from _playerUiState rather
        // than queueFlow so this permanent collector doesn't keep queueFlow subscribed.
        combine(
            stablePlayerState.map { it.currentMediaItemIndex }.distinctUntilChanged(),
            _playerUiState.map { it.currentPlaybackQueue }.distinctUntilChanged()
        ) { index, queue -> index to queue }
            .mapLatest { indexAndQueue ->
                delay(PALETTE_NEIGHBOR_PRELOAD_DEBOUNCE_MS)
                indexAndQueue
            }
            .onEach { (index, queue) ->
                QueueUtils.neighborArtworkUris(queue, index)
                    .forEach(themeStateHolder::ensureAlbumColorScheme)
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            lyricsStateHolder.songUpdates.collect { update: Pair<com.drliki.MusicLi.data.model.Song, com.drliki.MusicLi.data.model.Lyrics?> ->
                val song = update.first
                val lyrics = update.second
                if (lyrics == null) {
                    lyricsTranslator.clearCacheForSong(song.id)
                }
                if (playbackStateHolder.stablePlayerState.value.currentSong?.id == song.id) {
                    val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
                    val safeSong = if (song.title.isEmpty() && currentSong != null) {
                        currentSong.copy(lyrics = "")
                    } else {
                        song
                    }
                    updateSongInStates(safeSong, lyrics)
                }
                if (_selectedSongForInfo.value?.id == song.id) {
                    val currentSelected = _selectedSongForInfo.value
                    if (song.title.isEmpty() && currentSelected != null) {
                        _selectedSongForInfo.value = currentSelected.copy(lyrics = "")
                    } else {
                        _selectedSongForInfo.value = song
                    }
                }
            }
        }

        lyricsStateHolder.messageEvents
            .onEach { msg: String -> _toastEvents.emit(msg) }
            .launchIn(viewModelScope)

        lyricsStateHolder.pendingMetadataWriteRequests
            .onEach { request ->
                val songId = request.song.id.toLongOrNull() ?: return@onEach
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && songId > 0L) {
                    val intentSender = com.drliki.MusicLi.utils.MediaStorePermissionHelper
                        .createWriteRequestForSong(context, songId)
                    if (intentSender != null) {
                        pendingLyricsMetadataWrite = request
                        _writePermissionRequest.emit(intentSender)
                    }
                }
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            stablePlayerState
                .map { it.currentSong?.id }
                .distinctUntilChanged()
                .flatMapLatest { songId ->
                    if (songId.isNullOrBlank()) flowOf(null)
                    else musicRepository.getSong(songId)
                }
                .collect { repositorySong ->
                    val currentState = playbackStateHolder.stablePlayerState.value
                    val currentSong = currentState.currentSong ?: return@collect
                    if (repositorySong == null || repositorySong.id != currentSong.id) {
                        return@collect
                    }

                    val hydratedSong = currentSong.withRepositoryHydration(repositorySong)
                    val persistedLyrics = parsePersistedLyrics(hydratedSong.lyrics)
                    val shouldApplyPersistedLyrics = currentState.lyrics == null && persistedLyrics != null
                    val shouldRefreshSong = hydratedSong != currentSong
                    val shouldReloadLyrics =
                        !shouldApplyPersistedLyrics &&
                            currentState.lyrics == null &&
                            hydratedSong.improvesLyricsLookupComparedTo(currentSong)

                    if (shouldApplyPersistedLyrics || shouldReloadLyrics) {
                        lyricsStateHolder.cancelLoading()
                    }

                    if (shouldRefreshSong || shouldApplyPersistedLyrics) {
                        updateSongInStates(
                            updatedSong = hydratedSong,
                            newLyrics = if (shouldApplyPersistedLyrics) persistedLyrics else null,
                            isLoadingLyrics = if (shouldApplyPersistedLyrics) false else null
                        )

                        if (_selectedSongForInfo.value?.id == hydratedSong.id) {
                            _selectedSongForInfo.value = hydratedSong
                        }
                    }

                    if (shouldReloadLyrics) {
                        lyricsStateHolder.loadLyricsForSong(hydratedSong, lyricsSourcePreference.value)
                    }
                }
        }
    }

    fun sendToast(message: String) {
        viewModelScope.launch {
            _toastEvents.emit(message)
        }
    }

    fun onSearchNavIconDoubleTapped() {
        _searchNavDoubleTapEvents.tryEmit(Unit)
    }


    val lastLibraryTabIndexFlow: StateFlow<Int> =
        userPreferencesRepository.lastLibraryTabIndexFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    private val defaultLibraryTabs: ImmutableList<String> =
        LibraryTabId.entries.map { it.storageKey }.toImmutableList()

    val libraryTabsFlow: StateFlow<ImmutableList<String>> = userPreferencesRepository.libraryTabsOrderFlow
        .map { orderJson ->
            if (orderJson != null) {
                try {
                    // An empty saved order (hand-edited or restored) would leave the library without pages.
                    Json.decodeFromString<List<String>>(orderJson).toImmutableList()
                        .ifEmpty { defaultLibraryTabs }
                } catch (e: Exception) {
                    defaultLibraryTabs
                }
            } else {
                defaultLibraryTabs
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), defaultLibraryTabs)

    private val _loadedTabs = MutableStateFlow(emptySet<String>())
    private var lastBlockedDirectories: Set<String>? = null

    private val _currentLibraryTabId = MutableStateFlow(LibraryTabId.SONGS)
    val currentLibraryTabId: StateFlow<LibraryTabId> = _currentLibraryTabId.asStateFlow()

    private val _isSortingSheetVisible = MutableStateFlow(false)
    val isSortingSheetVisible: StateFlow<Boolean> = _isSortingSheetVisible.asStateFlow()

    val availableSortOptions: StateFlow<List<SortOption>> =
        currentLibraryTabId.map { tabId ->
            Trace.beginSection("PlayerViewModel.availableSortOptionsMapping")
            try {
                when (tabId) {
                    LibraryTabId.SONGS -> SortOption.SONGS
                    LibraryTabId.ALBUMS -> SortOption.ALBUMS
                    LibraryTabId.ARTISTS -> SortOption.ARTISTS
                    LibraryTabId.PLAYLISTS -> SortOption.PLAYLISTS
                    LibraryTabId.FOLDERS -> SortOption.FOLDERS
                    LibraryTabId.LIKED -> SortOption.LIKED
                    LibraryTabId.GENRES -> SortOption.GENRES
                    LibraryTabId.YEARS -> SortOption.YEARS
                }
            } finally {
                Trace.endSection()
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SortOption.SONGS
        )

    val isSyncingStateFlow: StateFlow<Boolean> = syncManager.isSyncing
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    private val _isInitialDataLoaded = MutableStateFlow(false)

    val allSongsFlow: StateFlow<ImmutableList<Song>> = libraryStateHolder.allSongs

    /** Null until the first genre list arrives, so the Genres tab can tell loading from empty. */
    private val loadedGenres: StateFlow<ImmutableList<Genre>?> = libraryStateHolder.genres
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val genres: StateFlow<ImmutableList<Genre>> = loadedGenres
        .map { it ?: persistentListOf() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = persistentListOf()
        )

    val currentGenreSortOption: StateFlow<SortOption> = libraryStateHolder.currentGenreSortOption

    /** The Library's Genres tab: [genres] in the chosen sort, or null while still loading. */
    val libraryGenres: StateFlow<LibraryGenresState?> =
        combine(loadedGenres, currentGenreSortOption) { genres, sortOption ->
            genres?.let {
                LibraryGenresState(
                    genres = sortGenresList(it, sortOption).toImmutableList(),
                    sortOption = sortOption
                )
            }
        }
            .flowOn(dispatchers.default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null
            )

    private val loadedYears: StateFlow<ImmutableList<YearGroup>?> = libraryStateHolder.years
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val currentYearSortOption: StateFlow<SortOption> = libraryStateHolder.currentYearSortOption

    /** The Library's Years tab: [years] in the chosen sort, or null while still loading. */
    val libraryYears: StateFlow<LibraryYearsState?> =
        combine(loadedYears, currentYearSortOption) { years, sortOption ->
            years?.let {
                LibraryYearsState(
                    years = sortYearGroups(it, sortOption).toImmutableList(),
                    sortOption = sortOption
                )
            }
        }
            .flowOn(dispatchers.default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = null
            )

    val paletteRegenerationTargets: StateFlow<List<Song>> = musicRepository.getDistinctAlbumArtSongs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val homeMixPreviewSongs: StateFlow<ImmutableList<Song>> = musicRepository.getHomeMixPreviewSongs(
        limit = HOME_MIX_PREVIEW_LIMIT
    ).map { it.toImmutableList() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = persistentListOf()
        )

    val songCountFlow: StateFlow<Int> = musicRepository.getSongCountFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val hasCloudSongsFlow: StateFlow<Boolean?> = musicRepository.getCloudSongCountFlow()
        .map<Int, Boolean?> { it > 0 }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val albumsFlow: StateFlow<ImmutableList<Album>> = libraryStateHolder.albums
    val artistsFlow: StateFlow<ImmutableList<Artist>> = libraryStateHolder.artists

    var searchQuery by mutableStateOf("")
        private set

    fun updateSearchQuery(query: String) {
        searchQuery = query
    }

    private var mediaController: MediaController? = null
    private var mediaControllerPlaybackListener: Player.Listener? = null
    private val _isMediaControllerReady = MutableStateFlow(false)
    val isMediaControllerReady: StateFlow<Boolean> = _isMediaControllerReady.asStateFlow()
    private val mediaControllerListener = object : MediaController.Listener {
        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (command.customAction == MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE) {
                val enabled = args.getBoolean(
                    MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED,
                    false
                )
                viewModelScope.launch {
                    if (enabled != playbackStateHolder.stablePlayerState.value.isShuffleEnabled) {
                        toggleShuffle()
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }
    }
    private val mediaControllerFuture: ListenableFuture<MediaController> =
        mediaControllerFactory.create(context, sessionToken, mediaControllerListener)
    private var pendingRepeatMode: Int? = null

    private var pendingPlaybackAction: (() -> Unit)? = null
    private var metadataProbeJob: Job? = null
    private var metadataProbeMediaId: String? = null

    private val _playbackAudioMetadata = MutableStateFlow(PlaybackAudioMetadata())
    val playbackAudioMetadata: StateFlow<PlaybackAudioMetadata> = _playbackAudioMetadata.asStateFlow()

    val favoriteSongIds: StateFlow<Set<String>> = musicRepository
        .getFavoriteSongIdsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val isCurrentSongFavorite: StateFlow<Boolean> = combine(
        stablePlayerState
            .map { it.currentSong }
            .distinctUntilChanged { old, new ->
                old?.id == new?.id &&
                    old?.contentUriString == new?.contentUriString &&
                    old?.path == new?.path
            }
            .flatMapLatest { song ->
                kotlinx.coroutines.flow.flow {
                    emit(resolveFavoriteSongId(song))
                }
            },
        favoriteSongIds
    ) { favoriteSongId, ids ->
        favoriteSongId?.let { ids.contains(it) } ?: false
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    data class FullPlayerSlice(
        val currentSongArtists: ImmutableList<Artist> = persistentListOf(),
        val lyricsSyncOffset: Int = 0,
        val albumArtQuality: AlbumArtQuality = AlbumArtQuality.MEDIUM,
        val audioMetadata: PlaybackAudioMetadata = PlaybackAudioMetadata(),
        val showPlayerFileInfo: Boolean = true,
        val immersiveLyricsEnabled: Boolean = false,
        val immersiveLyricsTimeout: Long = 4000L,
        val isImmersiveTemporarilyDisabled: Boolean = false,
        val nowPlayingMiniLyricsEnabled: Boolean = true,
        val isBluetoothEnabled: Boolean = false,
        val bluetoothName: String? = null
    )

    private val fullPlayerSlicePart1 = combine(
        currentSongArtists,
        currentSongLyricsSyncOffset,
        albumArtQuality,
        playbackAudioMetadata,
        showPlayerFileInfo
    ) { artists: ImmutableList<Artist>, syncOffset: Int, artQuality: AlbumArtQuality,
        audioMeta: PlaybackAudioMetadata, showFileInfo: Boolean ->
        FullPlayerSlicePart1(artists, syncOffset, artQuality, audioMeta, showFileInfo)
    }

    private data class BluetoothSlice(val enabled: Boolean, val name: String?)

    private val bluetoothSlice = combine(isBluetoothEnabled, bluetoothName) { bt, btName ->
        BluetoothSlice(bt, btName)
    }

    private data class FullPlayerSlicePart2(
        val immersiveLyricsEnabled: Boolean,
        val immersiveLyricsTimeout: Long,
        val isImmersiveTemporarilyDisabled: Boolean,
        val nowPlayingMiniLyricsEnabled: Boolean,
        val isBluetoothEnabled: Boolean,
        val bluetoothName: String?
    )

    private val fullPlayerSlicePart2 = combine(
        immersiveLyricsEnabled,
        immersiveLyricsTimeout,
        isImmersiveTemporarilyDisabled,
        nowPlayingMiniLyricsEnabled,
        bluetoothSlice
    ) { immersive: Boolean, immersiveTimeout: Long, immersiveDisabled: Boolean, miniLyrics: Boolean, bt: BluetoothSlice ->
        FullPlayerSlicePart2(immersive, immersiveTimeout, immersiveDisabled, miniLyrics, bt.enabled, bt.name)
    }

    private data class FullPlayerSlicePart1(
        val currentSongArtists: ImmutableList<Artist>,
        val lyricsSyncOffset: Int,
        val albumArtQuality: AlbumArtQuality,
        val audioMetadata: PlaybackAudioMetadata,
        val showPlayerFileInfo: Boolean
    )

    val fullPlayerSlice: StateFlow<FullPlayerSlice> = combine(
        fullPlayerSlicePart1,
        fullPlayerSlicePart2
    ) { p1, p2 ->
        FullPlayerSlice(
            currentSongArtists = p1.currentSongArtists,
            lyricsSyncOffset = p1.lyricsSyncOffset,
            albumArtQuality = p1.albumArtQuality,
            audioMetadata = p1.audioMetadata,
            showPlayerFileInfo = p1.showPlayerFileInfo,
            immersiveLyricsEnabled = p2.immersiveLyricsEnabled,
            immersiveLyricsTimeout = p2.immersiveLyricsTimeout,
            isImmersiveTemporarilyDisabled = p2.isImmersiveTemporarilyDisabled,
            nowPlayingMiniLyricsEnabled = p2.nowPlayingMiniLyricsEnabled,
            isBluetoothEnabled = p2.isBluetoothEnabled,
            bluetoothName = p2.bluetoothName
        )
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FullPlayerSlice())

    data class PlayerConfigSlice(
        val navBarCornerRadius: Int = 32,
        val navBarStyle: String = NavBarStyle.DEFAULT,
        val carouselStyle: String = CarouselStyle.NO_PEEK,
        val fullPlayerLoadingTweaks: FullPlayerLoadingTweaks = FullPlayerLoadingTweaks(),
        val tapBackgroundClosesPlayer: Boolean = false,
        val useSmoothCorners: Boolean = true,
        val playerThemePreference: String = ThemePreference.ALBUM_ART,
        val miniPlayerSwipeToSkip: Boolean = false
    )

    private val playerConfigSlicePart1 = combine(
        navBarCornerRadius,
        navBarStyle,
        carouselStyle,
        fullPlayerLoadingTweaks,
        tapBackgroundClosesPlayer
    ) { radius, style, carousel, tweaks, tapClose ->
        PlayerConfigSlicePart1(radius, style, carousel, tweaks, tapClose)
    }

    private data class PlayerConfigSlicePart1(
        val navBarCornerRadius: Int,
        val navBarStyle: String,
        val carouselStyle: String,
        val fullPlayerLoadingTweaks: FullPlayerLoadingTweaks,
        val tapBackgroundClosesPlayer: Boolean
    )

    val playerConfigSlice: StateFlow<PlayerConfigSlice> = combine(
        playerConfigSlicePart1,
        useSmoothCorners,
        playerThemePreference,
        userPreferencesRepository.miniPlayerSwipeToSkipFlow
    ) { p1, smoothCorners, themePref, swipeToSkip ->
        PlayerConfigSlice(
            navBarCornerRadius = p1.navBarCornerRadius,
            navBarStyle = p1.navBarStyle,
            carouselStyle = p1.carouselStyle,
            fullPlayerLoadingTweaks = p1.fullPlayerLoadingTweaks,
            tapBackgroundClosesPlayer = p1.tapBackgroundClosesPlayer,
            useSmoothCorners = smoothCorners,
            playerThemePreference = themePref,
            miniPlayerSwipeToSkip = swipeToSkip
        )
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerConfigSlice())

    val favoritesPagingFlow = libraryStateHolder.favoritesPagingFlow

    val dailyMixSongs: StateFlow<ImmutableList<Song>> = dailyMixStateHolder.dailyMixSongs
    val yourMixSongs: StateFlow<ImmutableList<Song>> = dailyMixStateHolder.yourMixSongs

    private val _discoverAlbums = MutableStateFlow<ImmutableList<Album>>(persistentListOf())
    val discoverAlbums: StateFlow<ImmutableList<Album>> = _discoverAlbums.asStateFlow()

    private fun initDiscoverAlbums() {
        viewModelScope.launch {
            combine(
                musicRepository.getAlbums(com.drliki.MusicLi.data.model.StorageFilter.ALL, minTracks = 1),
                userPreferencesRepository.discoverItemCountFlow
            ) { allAlbums: List<Album>, targetCount: Int ->
                allAlbums to targetCount.coerceAtLeast(1)
            }.conflate().collect { pair: Pair<List<Album>, Int> ->
                val allAlbums = pair.first
                val targetCount = pair.second
                if (allAlbums.isEmpty()) {
                    _discoverAlbums.value = persistentListOf()
                    return@collect
                }
                val current = _discoverAlbums.value
                if (current.isEmpty()) {
                    _discoverAlbums.value = allAlbums.shuffled().take(targetCount).toImmutableList()
                } else {
                    val mapById = allAlbums.associateBy { it.id }
                    val updated = current.mapNotNull { mapById[it.id] }
                    if (updated.size < targetCount && allAlbums.size > updated.size) {
                        val existingIds = updated.map { it.id }.toSet()
                        val remaining = allAlbums.filter { it.id !in existingIds }.shuffled()
                        _discoverAlbums.value = (updated + remaining).take(targetCount).toImmutableList()
                    } else if (updated.size > targetCount) {
                        _discoverAlbums.value = updated.take(targetCount).toImmutableList()
                    } else if (updated.isNotEmpty()) {
                        _discoverAlbums.value = updated.toImmutableList()
                    } else {
                        _discoverAlbums.value = allAlbums.shuffled().take(targetCount).toImmutableList()
                    }
                }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverRefreshIntervalMinutesFlow.collectLatest { minutes ->
                val intervalMillis = minutes.coerceIn(1, 20) * 60_000L
                while (isActive) {
                    delay(intervalMillis)
                    val allAlbums = musicRepository.getAlbums(com.drliki.MusicLi.data.model.StorageFilter.ALL, minTracks = 1).first()
                    val targetCount = userPreferencesRepository.discoverItemCountFlow.first().coerceAtLeast(1)
                    if (allAlbums.isNotEmpty()) {
                        _discoverAlbums.value = allAlbums.shuffled().take(targetCount).toImmutableList()
                    }
                }
            }
        }
    }

    fun removeFromDailyMix(songId: String) {
        dailyMixStateHolder.removeFromDailyMix(songId)
    }

    /**
     * Observes a song by ID from Room DB, combined with the latest favorite status.
     * Uses direct Room query instead of scanning the full in-memory list.
     */
    fun observeSong(songId: String?): Flow<Song?> {
        if (songId == null) return flowOf(null)
        return combine(
            musicRepository.getSong(songId),
            favoriteSongIds
        ) { song, favorites ->
            song?.copy(isFavorite = favorites.contains(songId))
        }.distinctUntilChanged()
    }



    /** Your Mix shuffle plays the shown mix, never excluded songs from the library. */
    fun shuffleYourMix(songs: List<Song>, queueName: String) {
        viewModelScope.launch {
            val eligible = dailyMixStateHolder.eligibleMixSongs(songs)
            if (eligible.isNotEmpty()) {
                playSongsShuffled(eligible, queueName, startAtZero = true)
            }
        }
    }

    fun shuffleAllSongs(queueName: String = context.getString(R.string.queue_name_all_songs_shuffled)) {
        Timber.tag("ShuffleDebug").d("shuffleAllSongs called.")
        
        viewModelScope.launch {
            val randomSongs = musicRepository.getRandomSongs(limit = SHUFFLE_ALL_SONG_LIMIT)
            if (randomSongs.isNotEmpty()) {
                playSongsShuffled(randomSongs, queueName, startAtZero = true)
            }
        }
    }

    /**
     * Called from Quick Settings tile. Unlike shuffleAllSongs(), this always starts
     * fresh playback regardless of current state, and correctly handles the case
     * where the MediaController isn't ready yet (cold start from tile).
     *
     * Queries a bounded random sample directly from the repository so the tile does
     * not depend on the eager in-memory song cache being populated first.
     */
    fun triggerShuffleAllFromTile() {
        Timber.d("[TileDebug] triggerShuffleAllFromTile called. mediaController=${mediaController != null}")
        val action: () -> Unit = {
            Timber.d("[TileDebug] action() invoked")
            viewModelScope.launch {
                var songs = musicRepository.getRandomSongs(limit = SHUFFLE_ALL_SONG_LIMIT)
                Timber.d("[TileDebug] Repository returned ${songs.size} random songs immediately")

                if (songs.isEmpty()) {
                    Timber.d("[TileDebug] No songs available yet, triggering sync and retrying repository sample")
                    syncManager.sync()
                    songs = withTimeoutOrNull(30_000L) {
                        var refreshedSongs = emptyList<Song>()
                        while (refreshedSongs.isEmpty()) {
                            refreshedSongs = musicRepository.getRandomSongs(limit = SHUFFLE_ALL_SONG_LIMIT)
                            if (refreshedSongs.isEmpty()) {
                                delay(500L)
                            }
                        }
                        refreshedSongs
                    }
                        ?: emptyList()
                    Timber.d("[TileDebug] After retry, repository returned ${songs.size} songs")
                }

                if (songs.isNotEmpty()) {
                    Timber.d("[TileDebug] Calling playSongsShuffled with ${songs.size} songs")
                    playSongsShuffled(
                        songs,
                        context.getString(R.string.queue_name_all_songs_shuffled),
                        startAtZero = true
                    )
                } else {
                    Timber.w("[TileDebug] No songs found even after sync - library may be empty")
                    sendToast(context.getString(R.string.player_no_songs_in_library_toast))
                }
            }
        }

        if (mediaController == null) {
            Timber.d("[TileDebug] mediaController null, queuing as pendingPlaybackAction")
            pendingPlaybackAction = action
        } else {
            Timber.d("[TileDebug] mediaController ready, calling action immediately")
            action()
        }
    }

    fun playRandomSong() {
        viewModelScope.launch {
            val randomSongs = musicRepository.getRandomSongs(limit = SHUFFLE_ALL_SONG_LIMIT)
            if (randomSongs.isNotEmpty()) {
                playSongsShuffled(
                    randomSongs,
                    context.getString(R.string.queue_name_all_songs_shuffled),
                    startAtZero = true
                )
            }
        }
    }

    fun shuffleFavoriteSongs(
        likedFilter: com.drliki.MusicLi.data.model.LikedSourceFilter = com.drliki.MusicLi.data.model.LikedSourceFilter.ALL
    ) {
        Timber.tag("ShuffleDebug").d("shuffleFavoriteSongs called (filter=%s).", likedFilter)

        viewModelScope.launch {
            val dbFavs = when (likedFilter) {
                com.drliki.MusicLi.data.model.LikedSourceFilter.JIOSAAVN -> emptyList()
                com.drliki.MusicLi.data.model.LikedSourceFilter.OFFLINE ->
                    musicRepository.getFavoriteSongsOnce(com.drliki.MusicLi.data.model.StorageFilter.OFFLINE)
                com.drliki.MusicLi.data.model.LikedSourceFilter.ONLINE ->
                    musicRepository.getFavoriteSongsOnce(com.drliki.MusicLi.data.model.StorageFilter.ONLINE)
                com.drliki.MusicLi.data.model.LikedSourceFilter.ALL ->
                    musicRepository.getFavoriteSongsOnce(com.drliki.MusicLi.data.model.StorageFilter.ALL)
            }
            val streamedFavs = if (
                likedFilter == com.drliki.MusicLi.data.model.LikedSourceFilter.ALL ||
                likedFilter == com.drliki.MusicLi.data.model.LikedSourceFilter.JIOSAAVN
            ) {
                musicRepository.getStreamedFavoritesOnce()
            } else {
                emptyList()
            }
            val favSongs = dbFavs + streamedFavs
            if (favSongs.isNotEmpty()) {
                val queueTitle = if (likedFilter == com.drliki.MusicLi.data.model.LikedSourceFilter.ALL) {
                    context.getString(R.string.queue_name_liked_songs_shuffled)
                } else {
                    "${likedFilter.label} Liked"
                }
                playSongsShuffled(
                    favSongs,
                    queueTitle,
                    startAtZero = true
                )
            }
        }
    }

    /** Only the album pick is random; its tracks play in album order. */
    fun playRandomAlbum() {
        libraryStateHolder.albums.value.randomOrNull()?.let(::playAlbum)
    }

    fun shuffleRandomGenre() {
        viewModelScope.launch {
            val allGenres = loadedGenres.value ?: libraryStateHolder.genres.first()
            // Unknown is the bucket of untagged songs, so it is only picked when nothing else is.
            val randomGenre = allGenres
                .filterNot { it.id == UNKNOWN_GENRE_ID }
                .ifEmpty { allGenres }
                .randomOrNull() ?: return@launch
            val genreSongs = musicRepository.getMusicByGenre(randomGenre.name).first()
            if (genreSongs.isNotEmpty()) {
                playSongsShuffled(genreSongs, randomGenre.name, startAtZero = true)
            }
        }
    }

    fun shuffleRandomArtist() {
        viewModelScope.launch {
            val allArtists = libraryStateHolder.artists.value
            if (allArtists.isNotEmpty()) {
                val randomArtist = allArtists.random()
                val artistSongs = musicRepository.getSongsForArtist(randomArtist.id).first()
                if (artistSongs.isNotEmpty()) {
                    playSongsShuffled(artistSongs, randomArtist.name, startAtZero = true)
                }
            }
        }
    }

    fun shuffleRandomYear() {
        viewModelScope.launch {
            val allYears = loadedYears.value ?: libraryStateHolder.years.first()
            val randomYear = allYears
                .filterNot { it.isUnknownYear }
                .ifEmpty { allYears }
                .randomOrNull() ?: return@launch
            shuffleYear(randomYear.year)
        }
    }

    fun playYear(year: Int) {
        viewModelScope.launch {
            try {
                val label = resolveYearDisplayLabel(year)
                val songsList = withContext(dispatchers.io) {
                    musicRepository.getSongsForYear(year, libraryStateHolder.currentStorageFilter.value).first()
                }
                if (songsList.isNotEmpty()) {
                    playSongs(
                        songsList,
                        songsList.first(),
                        label,
                        null,
                        QueueKey.yearDescriptor(year, label)
                    )
                    _isSheetVisible.value = true
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing year $year")
            }
        }
    }

    fun shuffleYear(year: Int) {
        viewModelScope.launch {
            try {
                val label = resolveYearDisplayLabel(year)
                val songsList = withContext(dispatchers.io) {
                    musicRepository.getSongsForYear(year, libraryStateHolder.currentStorageFilter.value).first()
                }
                if (songsList.isNotEmpty()) {
                    playSongsShuffled(
                        songsToPlay = songsList,
                        queueName = label,
                        startAtZero = true,
                        queueDescriptor = QueueKey.yearDescriptor(year, label)
                    )
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error shuffling year $year")
            }
        }
    }

    fun playYearNext(year: Int, overrideStyle: PlayNextInsertionStyle? = null) {
        viewModelScope.launch {
            try {
                val label = resolveYearDisplayLabel(year)
                val songsList = withContext(dispatchers.io) {
                    musicRepository.getSongsForYear(year, libraryStateHolder.currentStorageFilter.value).first()
                }
                if (songsList.isNotEmpty()) {
                    if (stablePlayerState.value.currentSong == null) {
                        playSongs(
                            songsList,
                            songsList.first(),
                            label,
                            null,
                            QueueKey.yearDescriptor(year, label)
                        )
                        _isSheetVisible.value = true
                    } else {
                        addSelectedAsNext(songsList, overrideStyle = overrideStyle)
                    }
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing year next $year")
            }
        }
    }

    fun addYearToQueue(year: Int) {
        viewModelScope.launch {
            try {
                val label = resolveYearDisplayLabel(year)
                val songsList = withContext(dispatchers.io) {
                    musicRepository.getSongsForYear(year, libraryStateHolder.currentStorageFilter.value).first()
                }
                if (songsList.isNotEmpty()) {
                    if (stablePlayerState.value.currentSong == null) {
                        playSongs(
                            songsList,
                            songsList.first(),
                            label,
                            null,
                            QueueKey.yearDescriptor(year, label)
                        )
                        _isSheetVisible.value = true
                    } else {
                        addSelectedToQueue(songsList) {}
                    }
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error adding year to queue $year")
            }
        }
    }

    private fun resolveYearDisplayLabel(year: Int): String =
        if (year > 0) year.toString() else context.getString(com.drliki.MusicLi.R.string.year_unknown)


    private fun loadPersistedDailyMix() {
        dailyMixStateHolder.loadPersistedDailyMix()
    }

    fun forceUpdateDailyMix() {
        dailyMixStateHolder.forceUpdate(
            favoriteSongIdsFlow = favoriteSongIds
        )
    }

    private var transitionSchedulerJob: Job? = null

    private fun incrementSongScore(song: Song) {
        listeningStatsTracker.onVoluntarySelection(song.id)
    }

    fun updatePredictiveBackCollapseFraction(fraction: Float) {
        _predictiveBackCollapseFraction.value = fraction.coerceIn(0f, 1f)
    }

    fun updatePredictiveBackSwipeEdge(edge: Int?) {
        _predictiveBackSwipeEdge.value = edge
    }

    fun resetPredictiveBackState() {
        _predictiveBackCollapseFraction.value = 0f
        _predictiveBackSwipeEdge.value = null
    }

    fun updateQueueSheetVisibility(visible: Boolean) {
        _isQueueSheetVisible.value = visible
    }

    private fun resolveSortOption(
        optionKey: String?,
        allowed: Collection<SortOption>,
        fallback: SortOption
    ): SortOption {
        return SortOption.fromStorageKey(optionKey, allowed, fallback)
    }

    private data class FolderSourceState(
        val source: FolderSource,
        val rootPath: String,
        val isSdCardAvailable: Boolean
    )

    private fun resolveFolderSourceState(preferredSource: FolderSource): FolderSourceState {
        val storages = StorageUtils.getAvailableStorages(context)
        val internalPath = storages
            .firstOrNull { it.storageType == StorageType.INTERNAL }
            ?.path
            ?.path
            ?: android.os.Environment.getExternalStorageDirectory().path
        val sdPath = StorageUtils.getSdCardStorage(context)
            ?.path
            ?.path

        val effectiveSource = if (!ENABLE_FOLDERS_SOURCE_SWITCHING) {
            FolderSource.INTERNAL
        } else if (preferredSource == FolderSource.SD_CARD && sdPath == null) {
            FolderSource.INTERNAL
        } else {
            preferredSource
        }

        val resolvedRootPath = if (effectiveSource == FolderSource.SD_CARD) sdPath!! else internalPath
        return FolderSourceState(
            source = effectiveSource,
            rootPath = resolvedRootPath,
            isSdCardAvailable = sdPath != null
        )
    }

    init {
        traceSection("PlayerViewModel.init") {
            Timber.tag("PlayerViewModel").i("init started.")


            viewModelScope.launch {
                userPreferencesRepository.migrateTabOrder()
                userPreferencesRepository.migrateGenresTab()
                userPreferencesRepository.migrateYearsTab()
            }

            viewModelScope.launch {
                userPreferencesRepository.ensureLibrarySortDefaults()
            }

            viewModelScope.launch {
                val legacyFavoriteIds = userPreferencesRepository.favoriteSongIdsFlow.first()
                if (legacyFavoriteIds.isNotEmpty()) {
                    val roomFavoriteIds = musicRepository.getFavoriteSongIdsOnce()
                    if (roomFavoriteIds.isEmpty()) {
                        legacyFavoriteIds.forEach { songId ->
                            musicRepository.setFavoriteStatus(songId, true)
                        }
                    }
                    userPreferencesRepository.clearFavoriteSongIds()
                }
            }

            viewModelScope.launch {
                userPreferencesRepository.isFoldersPlaylistViewFlow.collect { isPlaylistView ->
                    folderNavigationStateHolder.setFoldersPlaylistViewState(
                        isPlaylistView = isPlaylistView,
                        updateUiState = { mutation -> _playerUiState.update(mutation) }
                    )
                }
            }

            viewModelScope.launch {
                userPreferencesRepository.foldersSourceFlow.collect { preferredSource ->
                    val resolved = resolveFolderSourceState(preferredSource)
                    if (resolved.source != preferredSource) {
                        userPreferencesRepository.setFoldersSource(resolved.source)
                    }

                    _playerUiState.update { currentState ->
                        val sourceChanged = currentState.folderSource != resolved.source ||
                                currentState.folderSourceRootPath != resolved.rootPath
                        currentState.copy(
                            folderSource = resolved.source,
                            folderSourceRootPath = resolved.rootPath,
                            isSdCardAvailable = resolved.isSdCardAvailable,
                            currentFolderPath = if (sourceChanged) null else currentState.currentFolderPath,
                            currentFolder = if (sourceChanged) null else currentState.currentFolder
                        )
                    }
                }
            }

            viewModelScope.launch {
                combine(
                    userPreferencesRepository.folderBackGestureNavigationFlow,
                    userPreferencesRepository.isAlbumsListViewFlow,
                    userPreferencesRepository.isPlaylistsGridViewFlow,
                ) { gestureNav, albumsList, playlistsGrid ->
                    Triple(gestureNav, albumsList, playlistsGrid)
                }.collect { (gestureNav, albumsList, playlistsGrid) ->
                    _playerUiState.update {
                        it.copy(
                            folderBackGestureNavigationEnabled = gestureNav,
                            isAlbumsListView = albumsList,
                            isPlaylistsGridView = playlistsGrid,
                        )
                    }
                }
            }

            viewModelScope.launch {
                userPreferencesRepository.blockedDirectoriesFlow
                    .distinctUntilChanged()
                    .collect { blocked ->
                        if (lastBlockedDirectories == null) {
                            lastBlockedDirectories = blocked
                            return@collect
                        }

                        if (blocked != lastBlockedDirectories) {
                            lastBlockedDirectories = blocked
                            onBlockedDirectoriesChanged()
                        }
                    }
            }

            viewModelScope.launch {
                combine(libraryTabsFlow, lastLibraryTabIndexFlow) { tabs, index ->
                    // Wrap a saved index that outlived a shorter tab list, as LibraryScreen does.
                    tabs.getOrNull(index.mod(tabs.size.coerceAtLeast(1)))?.toLibraryTabIdOrNull()
                        ?: LibraryTabId.SONGS
                }.collect { tabId ->
                    _currentLibraryTabId.value = tabId
                }
            }

            viewModelScope.launch {
                val initialSongSort = resolveSortOption(
                    userPreferencesRepository.songsSortOptionFlow.first(),
                    SortOption.SONGS,
                    SortOption.SongTitleAZ
                )
                val initialAlbumSort = resolveSortOption(
                    userPreferencesRepository.albumsSortOptionFlow.first(),
                    SortOption.ALBUMS,
                    SortOption.AlbumTitleAZ
                )
                val initialArtistSort = resolveSortOption(
                    userPreferencesRepository.artistsSortOptionFlow.first(),
                    SortOption.ARTISTS,
                    SortOption.ArtistNameAZ
                )
                val initialFolderSort = resolveSortOption(
                    userPreferencesRepository.foldersSortOptionFlow.first(),
                    SortOption.FOLDERS,
                    SortOption.FolderNameAZ
                )
                val initialFolderSongSort = resolveSortOption(
                    userPreferencesRepository.folderSongsSortOptionFlow.first(),
                    SortOption.FOLDER_SONGS,
                    SortOption.FolderSongTitleAZ
                )
                val initialLikedSort = resolveSortOption(
                    userPreferencesRepository.likedSongsSortOptionFlow.first(),
                    SortOption.LIKED,
                    SortOption.LikedSongDateLiked
                )

                _playerUiState.update {
                    it.copy(
                        currentSongSortOption = initialSongSort,
                        currentAlbumSortOption = initialAlbumSort,
                        currentArtistSortOption = initialArtistSort,
                        currentFolderSortOption = initialFolderSort,
                        currentFolderSongSortOption = initialFolderSongSort,
                        currentFavoriteSortOption = initialLikedSort
                    )
                }

                sortSongs(initialSongSort, persist = false)
                sortAlbums(initialAlbumSort, persist = false)
                sortArtists(initialArtistSort, persist = false)
                sortFolders(initialFolderSort, persist = false)
                sortFolderSongs(initialFolderSongSort, persist = false)
                sortFavoriteSongs(initialLikedSort, persist = false)
            }

            viewModelScope.launch {
                val isPersistent = userPreferencesRepository.persistentShuffleEnabledFlow.first()
                if (isPersistent) {
                    val savedShuffle = userPreferencesRepository.isShuffleOnFlow.first()
                    playbackStateHolder.updateStablePlayerState { it.copy(isShuffleEnabled = savedShuffle) }
                }
            }

            loadPersistedDailyMix()
            loadSearchHistory()

            viewModelScope.launch {
                isSyncingStateFlow.collect { isSyncing ->
                    val oldSyncingLibraryState = _playerUiState.value.isSyncingLibrary
                    _playerUiState.update { it.copy(isSyncingLibrary = isSyncing) }

                    if (oldSyncingLibraryState && !isSyncing) {
                        Timber.tag("PlayerViewModel").i("Sync completed. Calling resetAndLoadInitialData from isSyncingStateFlow observer.")
                        resetAndLoadInitialData("isSyncingStateFlow observer")
                    }
                }
            }

            viewModelScope.launch {
                if (!isSyncingStateFlow.value && !_isInitialDataLoaded.value && libraryStateHolder.allSongs.value.isEmpty()) {
                    Timber.tag("PlayerViewModel").i("Initial check: Sync not active and initial data not loaded. Calling resetAndLoadInitialData.")
                    resetAndLoadInitialData("Initial Check")
                }
            }

            mediaControllerFuture.addListener({
                try {
                    mediaController = mediaControllerFuture.get()
                    playbackStateHolder.setMediaController(mediaController)
                    _isMediaControllerReady.value = true


                    setupMediaControllerListeners()
                    flushPendingRepeatMode()
                    syncShuffleStateWithSession(playbackStateHolder.stablePlayerState.value.isShuffleEnabled)
                    pendingPlaybackAction?.invoke()
                    pendingPlaybackAction = null
                } catch (e: Exception) {
                    _playerUiState.update { it.copy(isLoadingInitialSongs = false, isLoadingLibraryCategories = false) }
                    Timber.tag("PlayerViewModel").e(e, "Error setting up MediaController")
                }
            }, ContextCompat.getMainExecutor(context))


            connectivityStateHolder.initialize(viewModelScope)

            sleepTimerStateHolder.initialize(
                scope = viewModelScope,
                toastEmitter = { msg -> _toastEvents.emit(msg) },
                mediaControllerProvider = { mediaController },
                songTitleResolver = { songId -> libraryStateHolder.allSongsById.value[songId]?.title }
            )

            searchStateHolder.initialize(viewModelScope)

            viewModelScope.launch {
                combine(
                    searchStateHolder.searchResults,
                    searchStateHolder.selectedSearchFilter,
                    searchStateHolder.searchHistory,
                ) { results, filter, history ->
                    Triple(results, filter, history)
                }.collect { (results, filter, history) ->
                    _playerUiState.update {
                        it.copy(
                            searchResults = results,
                            selectedSearchFilter = filter,
                            searchHistory = history,
                        )
                    }
                }
            }

            libraryStateHolder.initialize(viewModelScope)

            viewModelScope.launch {
                combine(
                    libraryStateHolder.musicFolders,
                    libraryStateHolder.isLoadingLibrary,
                    libraryStateHolder.isLoadingCategories,
                ) { folders, loadingLibrary, loadingCategories ->
                    Triple(folders, loadingLibrary, loadingCategories)
                }.collect { (folders, loadingLibrary, loadingCategories) ->
                    _playerUiState.update {
                        it.copy(
                            musicFolders = folders,
                            isLoadingInitialSongs = loadingLibrary,
                            isLoadingLibraryCategories = loadingCategories,
                        )
                    }
                }
            }

            viewModelScope.launch {
                combine(
                    libraryStateHolder.currentSongSortOption,
                    libraryStateHolder.currentAlbumSortOption,
                    libraryStateHolder.currentArtistSortOption,
                    libraryStateHolder.currentFolderSortOption,
                    libraryStateHolder.currentFavoriteSortOption,
                ) { songSort, albumSort, artistSort, folderSort, favoriteSort ->
                    SortOptionsSnapshot(songSort, albumSort, artistSort, folderSort, favoriteSort)
                }.collect { snapshot ->
                    _playerUiState.update {
                        it.copy(
                            currentSongSortOption = snapshot.songSort,
                            currentAlbumSortOption = snapshot.albumSort,
                            currentArtistSortOption = snapshot.artistSort,
                            currentFolderSortOption = snapshot.folderSort,
                            currentFavoriteSortOption = snapshot.favoriteSort,
                        )
                    }
                }
            }
            viewModelScope.launch {
                libraryStateHolder.currentFolderSongSortOption.collect { folderSongSort ->
                    _playerUiState.update { it.copy(currentFolderSongSortOption = folderSongSort) }
                }
            }
            viewModelScope.launch {
                libraryStateHolder.currentStorageFilter.collect { filter ->
                    _playerUiState.update { it.copy(currentStorageFilter = filter) }
                }
            }
            viewModelScope.launch {
                userPreferencesRepository.hideLocalMediaFlow.collect { hide ->
                    _playerUiState.update { it.copy(hideLocalMedia = hide) }
                }
            }


            viewModelScope.launch {
                val savedRepeatMode = userPreferencesRepository.repeatModeFlow.first()
                applyPreferredRepeatMode(savedRepeatMode)
            }

            viewModelScope.launch {
                stablePlayerState
                    .map { it.isShuffleEnabled }
                    .distinctUntilChanged()
                    .collect { enabled ->
                        syncShuffleStateWithSession(enabled)
                    }
            }

            playlistDismissUndoStateHolder.observeUndoStateAgainstPlayback(
                scope = viewModelScope,
                currentSongIdFlow = stablePlayerState.map { it.currentSong?.id },
                getUiState = { _playerUiState.value },
                onHideDismissUndoBar = { hideDismissUndoBar() }
            )
        }
    }

    fun onMainActivityStart() {
        Trace.beginSection("PlayerViewModel.onMainActivityStart")
        try {
            preloadThemesAndInitialData()
            checkAndUpdateDailyMixIfNeeded()
        } finally {
            Trace.endSection()
        }
    }


    private fun checkAndUpdateDailyMixIfNeeded() {
        dailyMixStateHolder.checkAndUpdateIfNeeded(
            favoriteSongIdsFlow = favoriteSongIds
        )
    }

    private fun preloadThemesAndInitialData() {
        Trace.beginSection("PlayerViewModel.preloadThemesAndInitialData")
        try {
            viewModelScope.launch {
                _isInitialThemePreloadComplete.value = false
                if (isSyncingStateFlow.value && !_isInitialDataLoaded.value) {
                } else if (!_isInitialDataLoaded.value && libraryStateHolder.allSongs.value.isEmpty()) {
                    resetAndLoadInitialData("preloadThemesAndInitialData")
                }
                _isInitialThemePreloadComplete.value = true
            }
        } finally {
            Trace.endSection()
        }
    }

    private fun loadInitialLibraryDataParallel() {
        libraryStateHolder.loadSongsFromRepository()
        libraryStateHolder.loadAlbumsFromRepository()
        libraryStateHolder.loadArtistsFromRepository()
        libraryStateHolder.loadFoldersFromRepository()
    }

    private fun resetAndLoadInitialData(caller: String = "Unknown") {
        Trace.beginSection("PlayerViewModel.resetAndLoadInitialData")
        try {
            Timber.tag("PlayerViewModel").d("resetAndLoadInitialData called by $caller")
            loadInitialLibraryDataParallel()
            checkAndUpdateDailyMixIfNeeded()
        } finally {
            Trace.endSection()
        }
    }

    fun loadSongsIfNeeded() = libraryStateHolder.loadSongsIfNeeded()
    fun loadAlbumsIfNeeded() = libraryStateHolder.loadAlbumsIfNeeded()
    fun loadArtistsIfNeeded() = libraryStateHolder.loadArtistsIfNeeded()
    fun loadFoldersFromRepository() = libraryStateHolder.loadFoldersFromRepository()

    fun setStorageFilter(filter: com.drliki.MusicLi.data.model.StorageFilter) {
        libraryStateHolder.setStorageFilter(filter)
    }

    fun setPlaylistPickerStorageFilter(filter: com.drliki.MusicLi.data.model.StorageFilter) {
        _playlistPickerStorageFilter.value = filter
    }

    fun setHideLocalMedia(hide: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHideLocalMedia(hide)
        }
    }

    fun toggleStorageFilter() {
        val current = _playerUiState.value.currentStorageFilter
        val next = when (current) {
            com.drliki.MusicLi.data.model.StorageFilter.ALL -> com.drliki.MusicLi.data.model.StorageFilter.ONLINE
            com.drliki.MusicLi.data.model.StorageFilter.ONLINE -> com.drliki.MusicLi.data.model.StorageFilter.OFFLINE
            com.drliki.MusicLi.data.model.StorageFilter.OFFLINE -> com.drliki.MusicLi.data.model.StorageFilter.ALL
        }
        setStorageFilter(next)
    }

    fun showAndPlaySong(
        song: Song,
        contextSongs: List<Song>,
        queueName: String = "Current Context",
        isVoluntaryPlay: Boolean = true,
        cancelPendingQueueBuild: Boolean = true,
        playlistId: String? = null,
        indexInQueue: Int? = null,
        queueDescriptor: QueueContextDescriptor? = null,
    ) {
        if (cancelPendingQueueBuild) {
            cancelPendingFullQueuePlayback()
        }
        val playbackContext =
            if (contextSongs.any { it.id == song.id }) contextSongs else listOf(song)
        val currentUiState = _playerUiState.value
        val activeQueueFallbackDescriptor = if (
            queueDescriptor == null &&
            currentUiState.currentQueueId.isNotBlank() &&
            currentUiState.currentPlaybackQueue.isNotEmpty() &&
            currentUiState.currentPlaybackQueue.matchesSongOrder(playbackContext)
        ) {
            activeQueueDescriptorOrNull()
        } else {
            null
        }
        val resolvedDescriptor = queueDescriptor
            ?: activeQueueFallbackDescriptor
            ?: QueueKey.inferFromSongs(playbackContext, queueName, playlistId)
        val activeCastSession = castStateHolder.castSession.value
        if (activeCastSession != null && activeCastSession.remoteMediaClient != null) {
            val remoteStatus = activeCastSession.remoteMediaClient?.mediaStatus
            val matchesRemoteQueue = castTransferStateHolder.lastRemoteQueue.matchesSongOrder(playbackContext)
            val targetItemId = remoteStatus
                ?.queueItems
                ?.firstOrNull { it.customData?.optString("songId") == song.id }
                ?.itemId
                ?.takeIf { it > 0 }
            when {
                matchesRemoteQueue && targetItemId != null -> {
                    castTransferStateHolder.markPendingRemoteSong(song)
                    castStateHolder.castPlayer?.jumpToItem(targetItemId, 0L)
                }
                matchesRemoteQueue && castTransferStateHolder.lastRemoteSongId == song.id -> {
                    castTransferStateHolder.markPendingRemoteSong(song)
                }
                else -> {
                    if (isVoluntaryPlay) incrementSongScore(song)
                    playSongs(playbackContext, song, queueName, playlistId, resolvedDescriptor)
                    resetPredictiveBackState()
                    return
                }
            }
            if (isVoluntaryPlay) {
                incrementSongScore(song)
                if (playlistId != null && queueName != "None") {
                    appShortcutManager.updateLastPlaylistShortcut(playlistId, queueName)
                }
            }
            resetPredictiveBackState()
            return
        }
        val controller = mediaController
        val currentQueue = _playerUiState.value.currentPlaybackQueue
        val songIndexInQueue = indexInQueue ?: currentQueue.indexOfFirst { it.id == song.id }
        val queueMatchesContext = currentQueue.matchesSongOrder(playbackContext) &&
            _playerUiState.value.currentQueueId == resolvedDescriptor.queueId
        val reusableTargetIndex = if (
            controller != null &&
            controller.isConnected &&
            !dualPlayerEngine.isTransitionRunning() &&
            songIndexInQueue != -1 &&
            queueMatchesContext
        ) {
            controller.resolveReusablePlaybackTargetIndex(
                songIndexInQueue = songIndexInQueue,
                songId = song.id,
                isExplicitQueueTarget = indexInQueue != null
            )
        } else {
            null
        }

        if (controller != null && reusableTargetIndex != null) {
            val activeIndexNow = controller.currentMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: 0
            if (_playerUiState.value.currentQueueIsLocked && reusableTargetIndex != activeIndexNow) {
                viewModelScope.launch {
                    multiQueueCoordinator.checkLockedContextPlay(
                        descriptor = resolvedDescriptor,
                        song = song,
                        songs = playbackContext,
                        shuffled = false,
                    )
                }
                return
            }
            cancelPendingDirectPlaybackBuild()
            playLoadedControllerItem(controller, reusableTargetIndex)
            if (isVoluntaryPlay) {
                incrementSongScore(song)
                if (playlistId != null && queueName != "None") {
                    appShortcutManager.updateLastPlaylistShortcut(playlistId, queueName)
                }
            }
        } else {
            if (isVoluntaryPlay) incrementSongScore(song)
            playSongs(playbackContext, song, queueName, playlistId, resolvedDescriptor)
        }
        resetPredictiveBackState()
    }

    fun showAndPlaySong(song: Song) {
        Timber.tag("ShuffleDebug").d("showAndPlaySong (single song overload) called for '${song.title}'")
        showAndPlaySong(song, listOf(song), context.getString(R.string.tab_library))
    }

    fun playSongAtPosition(song: Song, startPositionMs: Long) {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            val bookmarkStartPositionMs = startPositionMs.coerceAtLeast(0L)
            if (controller.currentMediaItem?.mediaId == song.id) {
                controller.seekTo(bookmarkStartPositionMs)
                controller.play()
            } else {
                val mediaItem = buildResolvedPlaybackMediaItem(song)
                controller.setMediaItem(mediaItem, bookmarkStartPositionMs)
                controller.prepare()
                controller.play()
            }
            _isSheetVisible.value = true
            _sheetState.value = PlayerSheetState.EXPANDED
        }
    }

    private fun List<Song>.matchesSongOrder(contextSongs: List<Song>): Boolean {
        if (size != contextSongs.size) return false
        return indices.all { this[it].id == contextSongs[it].id }
    }

    private fun MediaController.resolveReusablePlaybackTargetIndex(
        songIndexInQueue: Int,
        songId: String,
        isExplicitQueueTarget: Boolean = false
    ): Int? {
        if (!isExplicitQueueTarget) {
            currentMediaItem?.takeIf { it.mediaId == songId }?.let {
                return currentMediaItemIndex.takeIf { index -> index != C.INDEX_UNSET } ?: 0
            }
        }

        if (songIndexInQueue !in 0 until mediaItemCount) return null

        val mediaIdAtTarget = runCatching { getMediaItemAt(songIndexInQueue).mediaId }.getOrNull()
        return songIndexInQueue.takeIf { mediaIdAtTarget == songId }
    }

    private fun playLoadedControllerItem(controller: MediaController, targetIndex: Int) {
        val shouldSeekToStart =
            controller.currentMediaItemIndex != targetIndex ||
                controller.playbackState == Player.STATE_ENDED

        if (shouldSeekToStart) {
            controller.seekTo(targetIndex, 0L)
        }
        if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
            controller.prepare()
        }
        controller.play()
    }

    private fun Song.requiresHydration(): Boolean {
        return contentUriString.isBlank()
    }

    private suspend fun hydrateSongsIfNeeded(songs: List<Song>): List<Song> {
        if (songs.isEmpty() || songs.none { it.requiresHydration() }) return songs
        val hydratedSongs = getSongsByIdsChunked(songs.map { it.id })
        if (hydratedSongs.isEmpty()) return songs
        val hydratedById = hydratedSongs.associateBy { it.id }
        return songs.mapNotNull { original ->
            hydratedById[original.id] ?: original.takeIf { !original.requiresHydration() }
        }
    }

    fun playAlbum(album: Album) {
        Timber.tag("ShuffleDebug").d("playAlbum called for album: ${album.title}")
        viewModelScope.launch {
            try {
                val songsList: List<Song> = withContext(dispatchers.io) {
                    musicRepository.getSongsForAlbum(album.id).first()
                }

                if (songsList.isNotEmpty()) {
                    val sortedSongs = songsList.sortedWith(
                        compareBy<Song> { it.discNumber ?: 1 }
                            .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                            .thenBy { it.title.lowercase() }
                    )

                    playSongs(
                        sortedSongs,
                        sortedSongs.first(),
                        album.title,
                        null,
                        QueueKey.albumDescriptor(album.id, album.title)
                    )
                    _isSheetVisible.value = true
                } else {
                    Timber.tag("PlayerViewModel").w("Album '${album.title}' has no playable songs.")
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing album ${album.title}")
            }
        }
    }

    fun playAlbumNext(album: Album, overrideStyle: PlayNextInsertionStyle? = null) {
        Timber.tag("PlayerViewModel").d("playAlbumNext called for album: ${album.title}")
        viewModelScope.launch {
            try {
                val songsList: List<Song> = withContext(dispatchers.io) {
                    musicRepository.getSongsForAlbum(album.id).first()
                }

                if (songsList.isNotEmpty()) {
                    val sortedSongs = songsList.sortedWith(
                        compareBy<Song> { it.discNumber ?: 1 }
                            .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                            .thenBy { it.title.lowercase() }
                    )

                    if (stablePlayerState.value.currentSong == null) {
                        playSongs(
                            sortedSongs,
                            sortedSongs.first(),
                            album.title,
                            null,
                            QueueKey.albumDescriptor(album.id, album.title)
                        )
                        _isSheetVisible.value = true
                    } else {
                        addSelectedAsNext(sortedSongs, overrideStyle = overrideStyle)
                    }
                } else {
                    Timber.tag("PlayerViewModel").w("Album '${album.title}' has no playable songs.")
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing album next ${album.title}")
            }
        }
    }

    fun addAlbumToQueue(album: Album) {
        Timber.tag("PlayerViewModel").d("addAlbumToQueue called for album: ${album.title}")
        viewModelScope.launch {
            try {
                val songsList: List<Song> = withContext(dispatchers.io) {
                    musicRepository.getSongsForAlbum(album.id).first()
                }

                if (songsList.isNotEmpty()) {
                    val sortedSongs = songsList.sortedWith(
                        compareBy<Song> { it.discNumber ?: 1 }
                            .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                            .thenBy { it.title.lowercase() }
                    )

                    if (stablePlayerState.value.currentSong == null) {
                        playSongs(
                            sortedSongs,
                            sortedSongs.first(),
                            album.title,
                            null,
                            QueueKey.albumDescriptor(album.id, album.title)
                        )
                        _isSheetVisible.value = true
                    } else {
                        addSelectedToQueue(sortedSongs) {}
                    }
                } else {
                    Timber.tag("PlayerViewModel").w("Album '${album.title}' has no playable songs.")
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error adding album to queue ${album.title}")
            }
        }
    }

    fun playArtist(artist: Artist) {
        Timber.tag("ShuffleDebug").d("playArtist called for artist: ${artist.name}")
        viewModelScope.launch {
            try {
                val songsList: List<Song> = withContext(dispatchers.io) {
                    musicRepository.getSongsForArtist(artist.id).first()
                }

                if (songsList.isNotEmpty()) {
                    playSongs(
                        songsList,
                        songsList.first(),
                        artist.name,
                        null,
                        QueueKey.artistDescriptor(artist.id, artist.name)
                    )
                    _isSheetVisible.value = true
                } else {
                    Timber.tag("PlayerViewModel").w("Artist '${artist.name}' has no playable songs.")
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing artist ${artist.name}")
            }
        }
    }

    fun removeSongFromQueue(songId: String, exactIndex: Int = -1) {
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "remove a track"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        removeSongFromQueue(songId, exactIndex)
                    } else {
                        removeSongFromAnyQueue(targetQueueId, songId, exactIndex.takeIf { it >= 0 })
                    }
                }
            }
            return
        }
        val currentList = _playerUiState.value.currentPlaybackQueue.toList()
        val resolvedIdx = if (exactIndex in currentList.indices && currentList[exactIndex].id == songId) {
            exactIndex
        } else {
            currentList.indexOfFirst { it.id == songId }
        }
        queueUndoStateHolder.removeSongFromQueue(
            scope = viewModelScope,
            mediaController = mediaController,
            songId = songId,
            exactIndex = resolvedIdx,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) }
        )
        if (resolvedIdx in currentList.indices) {
            val updatedList = currentList.toMutableList().apply { removeAt(resolvedIdx) }
            val currentIdxBefore = playbackStateHolder.stablePlayerState.value.currentMediaItemIndex
            val nextIdx = when {
                updatedList.isEmpty() -> 0
                resolvedIdx < currentIdxBefore -> (currentIdxBefore - 1).coerceAtLeast(0)
                else -> currentIdxBefore.coerceIn(0, updatedList.lastIndex)
            }
            playNextPointerTracker.onItemRemoved(
                queueId = _playerUiState.value.currentQueueId.ifBlank { "default" },
                removedIndex = resolvedIdx,
                newCurrentIndex = if (updatedList.isEmpty()) null else nextIdx,
                newCurrentTrackId = updatedList.getOrNull(nextIdx)?.id,
            )
            _playerUiState.update { it.copy(currentPlaybackQueue = updatedList.toPlaybackQueue()) }
            persistActiveQueueMutationSoon(updatedList, nextIdx)
        }
    }

    fun undoRemoveSongFromQueue() {
        val state = _playerUiState.value
        val peekedOrOtherQueueId = state.lastRemovedQueueId
        val song = state.lastRemovedQueueSong
        val idx = state.lastRemovedQueueIndex
        if (peekedOrOtherQueueId.isNotBlank() && song != null && idx >= 0) {
            queueUndoStateHolder.hideQueueItemUndoBar { mutation -> _playerUiState.update(mutation) }
            viewModelScope.launch {
                val outcome = multiQueueCoordinator.multiQueueRepository.mutateQueueSongs(
                    queueId = peekedOrOtherQueueId,
                    bypassLock = true,
                ) { detail ->
                    val mutable = detail.songs.toMutableList()
                    val insertAt = idx.coerceIn(0, mutable.size)
                    mutable.add(insertAt, song)
                    val oldCursor = detail.summary.safeCurrentIndex
                    val newCursor = if (insertAt <= oldCursor && detail.songs.isNotEmpty()) {
                        (oldCursor + 1).coerceIn(0, mutable.lastIndex)
                    } else {
                        oldCursor.coerceIn(0, mutable.lastIndex)
                    }
                    MultiQueueRepository.QueueMutationPlan(
                        activeSongs = mutable,
                        originalSongs = mutable,
                        originalPlaylistIds = List(mutable.size) { detail.summary.playlistId },
                        currentIndex = newCursor,
                        currentPositionMs = detail.summary.currentPositionMs,
                    )
                }
                if (outcome is MultiQueueRepository.MutationOutcome.Success &&
                    peekedOrOtherQueueId == _playerUiState.value.currentQueueId
                ) {
                    applyDetailToActivePlayerWithoutRestart(outcome.detail)
                }
            }
            return
        }
        val activeInsertAt = idx
        val insertedSong = song
        queueUndoStateHolder.undoRemoveSongFromQueue(
            mediaController = mediaController,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) }
        )
        if (insertedSong != null && activeInsertAt >= 0) {
            val currentList = _playerUiState.value.currentPlaybackQueue.toMutableList()
            val clamped = activeInsertAt.coerceIn(0, currentList.size)
            currentList.add(clamped, insertedSong)
            playNextPointerTracker.onItemInserted(
                queueId = _playerUiState.value.currentQueueId.ifBlank { "default" },
                insertedIndex = clamped,
            )
            val curIdx = playbackStateHolder.stablePlayerState.value.currentMediaItemIndex
            val updatedIdx = if (clamped <= curIdx && currentList.size > 1) {
                (curIdx + 1).coerceIn(0, currentList.lastIndex)
            } else {
                curIdx.coerceIn(0, currentList.lastIndex)
            }
            _playerUiState.update { it.copy(currentPlaybackQueue = currentList.toPlaybackQueue()) }
            persistActiveQueueMutationSoon(currentList, updatedIdx)
        }
    }

    fun hideQueueItemUndoBar() {
        queueUndoStateHolder.hideQueueItemUndoBar { mutation ->
            _playerUiState.update(mutation)
        }
    }

    fun reorderQueueItem(fromIndex: Int, toIndex: Int) {
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "reorder tracks"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        reorderQueueItem(fromIndex, toIndex)
                    } else {
                        reorderAnyQueueItem(targetQueueId, fromIndex, toIndex)
                    }
                }
            }
            return
        }
        mediaController?.let { controller ->
            if (fromIndex >= 0 && fromIndex < controller.mediaItemCount &&
                toIndex >= 0 && toIndex < controller.mediaItemCount) {
                val currentIndexBeforeMove = controller.currentMediaItemIndex
                    .takeIf { it != C.INDEX_UNSET }
                    ?: playbackStateHolder.stablePlayerState.value.currentMediaItemIndex
                val updatedCurrentIndex = moveQueueIndex(currentIndexBeforeMove, fromIndex, toIndex)

                controller.moveMediaItem(fromIndex, toIndex)
                dualPlayerEngine.syncQueueMove(fromIndex, toIndex)
                playNextPointerTracker.onItemMoved(
                    queueId = _playerUiState.value.currentQueueId.ifBlank { "default" },
                    fromIndex = fromIndex,
                    toIndex = toIndex,
                )

                var updatedSongsSnapshot: List<Song>? = null
                _playerUiState.update { state ->
                    val updatedQueue = state.currentPlaybackQueue.moveSong(fromIndex, toIndex)
                    updatedSongsSnapshot = updatedQueue
                    if (updatedQueue === state.currentPlaybackQueue) {
                        state
                    } else {
                        state.copy(currentPlaybackQueue = updatedQueue)
                    }
                }

                playbackStateHolder.updateStablePlayerState { state ->
                    if (updatedCurrentIndex == C.INDEX_UNSET ||
                        state.currentMediaItemIndex == updatedCurrentIndex
                    ) {
                        state
                    } else {
                        state.copy(currentMediaItemIndex = updatedCurrentIndex)
                    }
                }
                persistActiveQueueMutationSoon(
                    explicitSongs = updatedSongsSnapshot,
                    explicitIndex = updatedCurrentIndex.takeIf { it != C.INDEX_UNSET },
                )
            }
        }
    }

    fun togglePlayerSheetState(resetPredictiveState: Boolean = true) {
        _sheetState.value = if (_sheetState.value == PlayerSheetState.COLLAPSED) {
            PlayerSheetState.EXPANDED
        } else {
            PlayerSheetState.COLLAPSED
        }
        if (resetPredictiveState) {
            resetPredictiveBackState()
        }
    }

    private val _pendingOpenQueueSheet = MutableStateFlow(false)
    val pendingOpenQueueSheet: StateFlow<Boolean> = _pendingOpenQueueSheet.asStateFlow()

    fun openQueueFromHome(isPeek: Boolean = false) {
        if (!isPeek) {
            closePeekQueue()
        }
        _pendingOpenQueueSheet.value = true
        expandPlayerSheet()
    }

    fun consumePendingOpenQueueSheet() {
        _pendingOpenQueueSheet.value = false
    }

    fun expandPlayerSheet(resetPredictiveState: Boolean = true) {
        _sheetState.value = PlayerSheetState.EXPANDED
        if (resetPredictiveState) {
            resetPredictiveBackState()
        }
    }

    fun collapsePlayerSheet(resetPredictiveState: Boolean = true) {
        _sheetState.value = PlayerSheetState.COLLAPSED
        if (resetPredictiveState) {
            resetPredictiveBackState()
        }
    }

    internal suspend fun resolveIndexedAlbumId(albumId: Long, songId: String?): Long {
        if (songId == null || (songId.toLongOrNull() ?: 0L) <= 0L) return albumId
        return musicRepository.getSongsByIdsOnce(listOf(songId)).firstOrNull()?.albumId ?: albumId
    }

    fun triggerAlbumNavigationFromPlayer(albumId: Long, songId: String? = null) {
        val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
        if (currentSong != null && currentSong.isExploreStream && (songId == null || songId == currentSong.id)) {
            triggerExploreAlbumNavigation(
                saavnSongId = currentSong.saavnId,
                albumName = currentSong.album,
                artistName = currentSong.displayArtist,
            )
            return
        }

        if (albumId == -1L) {
            Timber.tag("AlbumDebug").d("triggerAlbumNavigationFromPlayer ignored invalid albumId=$albumId")
            return
        }

        val existingJob = albumNavigationJob
        if (existingJob != null && existingJob.isActive) {
            Timber.tag("AlbumDebug").d("triggerAlbumNavigationFromPlayer ignored; navigation already in progress for albumId=$albumId")
            return
        }

        albumNavigationJob?.cancel()
        albumNavigationJob = viewModelScope.launch {
            val indexedAlbumId = resolveIndexedAlbumId(albumId, songId)
            if (indexedAlbumId == -1L) return@launch
            val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
            Timber.tag("AlbumDebug").d(
                "triggerAlbumNavigationFromPlayer: albumId=$indexedAlbumId, songId=${currentSong?.id}, title=${currentSong?.title}"
            )
            collapsePlayerSheet()

            withTimeoutOrNull(900) {
                awaitSheetState(PlayerSheetState.COLLAPSED)
                awaitPlayerCollapse()
            }

            _albumNavigationRequests.emit(indexedAlbumId)
        }
    }

    fun triggerArtistNavigationFromPlayer(artistId: Long) {
        val initialSong = playbackStateHolder.stablePlayerState.value.currentSong
        if (initialSong != null && initialSong.id.startsWith("saavn_")) {
            val saavnId = initialSong.id.removePrefix("saavn_").takeIf { it.isNotBlank() }
            triggerExploreArtistNavigation(saavnId, initialSong.displayArtist)
            return
        }

        if (artistId == 0L) {
            Timber.tag("ArtistDebug").d("triggerArtistNavigationFromPlayer ignored invalid artistId=$artistId")
            return
        }

        val existingJob = artistNavigationJob
        if (existingJob != null && existingJob.isActive) {
            Timber.tag("ArtistDebug").d("triggerArtistNavigationFromPlayer ignored; navigation already in progress for artistId=$artistId")
            return
        }

        artistNavigationJob?.cancel()
        artistNavigationJob = viewModelScope.launch {
            var resolvedId = artistId
            val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
            
            if (resolvedId == -1L && currentSong != null) {
                val idFromName = musicRepository.getArtistIdByName(currentSong.artist)
                if (idFromName != null) {
                    resolvedId = idFromName
                }
            }

            if (resolvedId == 0L || resolvedId == -1L) {
                Timber.tag("ArtistDebug").d("triggerArtistNavigationFromPlayer: could not resolve artistId for name=${currentSong?.artist}")
                return@launch
            }

            Timber.tag("ArtistDebug").d(
                "triggerArtistNavigationFromPlayer: artistId=$resolvedId, songId=${currentSong?.id}, title=${currentSong?.title}"
            )
            collapsePlayerSheet()

            withTimeoutOrNull(900) {
                awaitSheetState(PlayerSheetState.COLLAPSED)
                awaitPlayerCollapse()
            }

            _artistNavigationRequests.emit(resolvedId)
        }
    }

    /**
     * Collapses the player sheet and opens the matching artist page in JioSaavn Explore
     * when the user taps an artist on a streaming track.
     */
    fun triggerExploreArtistNavigation(saavnSongId: String?, artistName: String) {
        val cleanName = artistName.trim()
        if (saavnSongId.isNullOrBlank() && cleanName.isBlank()) return

        artistNavigationJob?.cancel()
        artistNavigationJob = collapseAndEmitAfterPlayerCollapse {
            _exploreArtistNavigationRequests.value = ExploreArtistNavigationRequest(
                saavnSongId = saavnSongId,
                artistName = cleanName,
            )
        }
    }

    fun consumeExploreArtistNavigation() {
        _exploreArtistNavigationRequests.value = null
    }

    /**
     * Collapses the player sheet and opens the matching album page in JioSaavn Explore
     * when the user taps an album on a streaming track.
     */
    fun triggerExploreAlbumNavigation(
        saavnSongId: String?,
        albumName: String,
        artistName: String = "",
    ) {
        val cleanAlbum = albumName.trim()
        if (saavnSongId.isNullOrBlank() && cleanAlbum.isBlank()) return

        albumNavigationJob?.cancel()
        albumNavigationJob = collapseAndEmitAfterPlayerCollapse {
            _exploreAlbumNavigationRequests.value = ExploreAlbumNavigationRequest(
                saavnSongId = saavnSongId,
                albumName = cleanAlbum,
                artistName = artistName.trim(),
            )
        }
    }

    fun consumeExploreAlbumNavigation() {
        _exploreAlbumNavigationRequests.value = null
    }

    fun requestExploreDeepLink(deepLink: com.drliki.MusicLi.data.explore.ExploreDeepLink) {
        _exploreDeepLinkRequests.value = deepLink
    }

    fun consumeExploreDeepLink() {
        _exploreDeepLinkRequests.value = null
    }

    private fun collapseAndEmitAfterPlayerCollapse(emitRequest: () -> Unit): Job =
        viewModelScope.launch {
            collapsePlayerSheet()
            withTimeoutOrNull(900) {
                awaitSheetState(PlayerSheetState.COLLAPSED)
                awaitPlayerCollapse()
            }
            emitRequest()
        }

    suspend fun awaitSheetState(target: PlayerSheetState) {
        sheetState.first { it == target }
    }

    suspend fun awaitPlayerCollapse(threshold: Float = 0.1f, timeoutMillis: Long = 800L) {
        withTimeoutOrNull(timeoutMillis) {
            snapshotFlow { playerContentExpansionFraction.value }
                .first { it <= threshold }
        }
    }

    private fun resolveSongFromMediaItem(
        mediaItem: MediaItem,
        allSongsById: Map<String, Song>? = null
    ): Song? {
        val resolvedSong =
            allSongsById?.get(mediaItem.mediaId)
                ?: libraryStateHolder.allSongsById.value[mediaItem.mediaId]
                ?: _playerUiState.value.currentPlaybackQueue.find { it.id == mediaItem.mediaId }
                ?: mediaMapper.resolveSongFromMediaItem(mediaItem)

        return resolvedSong?.let { normalizeArtworkForResolvedSong(it, mediaItem) }
    }

    private fun normalizeArtworkForResolvedSong(song: Song, mediaItem: MediaItem): Song {
        val metadataArtwork =
            mediaItem.mediaMetadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }
                ?: mediaItem.mediaMetadata.extras
                    ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
                    ?.takeIf { it.isNotBlank() }

        return when {
            metadataArtwork == null && song.albumArtUriString != null -> song.copy(albumArtUriString = null)
            metadataArtwork != null && song.albumArtUriString != metadataArtwork ->
                song.copy(albumArtUriString = metadataArtwork)
            else -> song
        }
    }

    private var lastQueueUpdateRequestId = 0L
    private var lastQueueSignature: QueueTimelineSignature? = null
    private var lastQueueUpdateJob: Job? = null

    private fun updateCurrentPlaybackQueueFromPlayer(playerCtrl: MediaController?) {
        val currentMediaController = playerCtrl ?: mediaController ?: return
        val requestId = ++lastQueueUpdateRequestId
        lastQueueUpdateJob?.cancel()
        lastQueueUpdateJob = viewModelScope.launch {
            delay(100)

            val isWindowed = dualPlayerEngine.isUsingWindowedQueue()
            val mediaItems = if (isWindowed) {
                dualPlayerEngine.getFullQueue()
            } else {
                val timeline = currentMediaController.currentTimeline
                val windowCount = timeline.windowCount
                val list = ArrayList<MediaItem>(windowCount)
                val window = Timeline.Window()
                for (i in 0 until windowCount) {
                    list.add(timeline.getWindow(i, window).mediaItem)
                    if (i % 500 == 0) yield()
                }
                list
            }

            val count = mediaItems.size
            if (count == 0) {
                if (requestId != lastQueueUpdateRequestId) return@launch
                val emptySignature = QueueTimelineSignature(
                    count = 0,
                    orderHash = 0L,
                    firstMediaId = null,
                    lastMediaId = null
                )
                if (lastQueueSignature != emptySignature) {
                    lastQueueSignature = emptySignature
                    _playerUiState.update { it.copy(currentPlaybackQueue = persistentListOf()) }
                }
                return@launch
            }

            var orderHash = 1125899906842597L
            var firstMediaId: String? = null
            var lastMediaId: String? = null

            for (i in 0 until count) {
                val mediaItem = mediaItems[i]
                val mediaId = mediaItem.mediaId
                if (i == 0) firstMediaId = mediaId
                if (i == count - 1) lastMediaId = mediaId
                orderHash = (orderHash * 31) + mediaId.hashCode()
                if (i % 500 == 0) yield()
            }

            val signature = QueueTimelineSignature(
                count = count,
                orderHash = orderHash,
                firstMediaId = firstMediaId,
                lastMediaId = lastMediaId
            )
            if (requestId != lastQueueUpdateRequestId) return@launch
            if (signature == lastQueueSignature) return@launch

            val allSongsById = libraryStateHolder.allSongsById.value
            
            val queue = withContext(dispatchers.default) {
                mediaItems.mapNotNull { mediaItem ->
                    resolveSongFromMediaItem(mediaItem, allSongsById)
                }
            }

            if (requestId != lastQueueUpdateRequestId) return@launch

            lastQueueSignature = signature
            _playerUiState.update { it.copy(currentPlaybackQueue = queue.toPlaybackQueue()) }
            if (queue.isNotEmpty()) {
                _isSheetVisible.value = true
            }
        }
    }

    private fun applyPreferredRepeatMode(@Player.RepeatMode mode: Int) {
        playbackStateHolder.updateStablePlayerState { it.copy(repeatMode = mode) }

        val controller = mediaController
        if (controller == null) {
            pendingRepeatMode = mode
            return
        }

        if (controller.repeatMode != mode) {
            controller.repeatMode = mode
        }
        pendingRepeatMode = null
    }

    private fun flushPendingRepeatMode() {
        pendingRepeatMode?.let { applyPreferredRepeatMode(it) }
    }

    private fun resetPlaybackAudioMetadata() {
        metadataProbeJob?.cancel()
        metadataProbeJob = null
        metadataProbeMediaId = null
        _playbackAudioMetadata.value = PlaybackAudioMetadata()
    }

    private fun preparePlaybackAudioMetadataForMedia(mediaId: String?) {
        // Queue-only changes (shuffle/unshuffle, reordering, repeat toggles) re-announce
        // the same media id while the same track keeps playing. No tracks-changed event
        // follows, so wiping here would blank the player file info until the next real
        // transition. Keep the already-resolved format info instead.
        if (mediaId != null && _playbackAudioMetadata.value.mediaId == mediaId) return
        metadataProbeJob?.cancel()
        metadataProbeJob = null
        metadataProbeMediaId = null
        _playbackAudioMetadata.value = PlaybackAudioMetadata(mediaId = mediaId)
    }

    private fun extractBitDepthFromPcmEncoding(pcmEncoding: Int): Int? {
        return when (pcmEncoding) {
            C.ENCODING_PCM_8BIT -> 8
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT -> 24
            C.ENCODING_PCM_32BIT -> 32
            C.ENCODING_PCM_FLOAT -> 32
            else -> null
        }
    }

    private fun refreshPlaybackAudioMetadata(player: Player, tracks: Tracks = player.currentTracks) {
        runCatching {
            val mediaId = player.currentMediaItem?.mediaId
            if (mediaId == null) {
                resetPlaybackAudioMetadata()
                return@runCatching
            }

            val selectedAudioFormat = tracks.groups
                .asSequence()
                .filter { it.type == C.TRACK_TYPE_AUDIO }
                .flatMap { group ->
                    (0 until group.length)
                        .asSequence()
                        .filter { index -> group.isTrackSelected(index) }
                        .map { index -> group.getTrackFormat(index) }
                }
                .firstOrNull()

            val current = _playbackAudioMetadata.value.takeIf { it.mediaId == mediaId }
            val metadata = PlaybackAudioMetadata(
                mediaId = mediaId,
                mimeType = selectedAudioFormat?.sampleMimeType
                    ?: selectedAudioFormat?.containerMimeType
                    ?: current?.mimeType,
                bitrate = selectedAudioFormat?.bitrate?.takeIf { it > 0 }
                    ?: current?.bitrate,
                sampleRate = selectedAudioFormat?.sampleRate?.takeIf { it > 0 }
                    ?: current?.sampleRate,
                channelCount = selectedAudioFormat?.channelCount?.takeIf { it > 0 } ?: current?.channelCount,
                bitDepth = selectedAudioFormat?.pcmEncoding?.let(::extractBitDepthFromPcmEncoding) ?: current?.bitDepth
            )

            _playbackAudioMetadata.value = metadata
            maybeProbeMissingPlaybackAudioMetadata(player, metadata)
        }.onFailure { throwable ->
            Timber.w(throwable, "Failed to refresh playback audio metadata")
        }
    }

    private fun maybeProbeMissingPlaybackAudioMetadata(
        player: Player,
        metadata: PlaybackAudioMetadata
    ) {
        val shouldProbe = metadata.mimeType.isNullOrBlank() || metadata.bitrate == null || metadata.sampleRate == null
        if (!shouldProbe) return

        val mediaItem = player.currentMediaItem ?: return
        val mediaId = mediaItem.mediaId
        val uri = mediaItem.localConfiguration?.uri ?: return

        if (metadataProbeMediaId == mediaId && metadataProbeJob?.isActive == true) return

        metadataProbeJob?.cancel()
        metadataProbeMediaId = mediaId
        metadataProbeJob = viewModelScope.launch(dispatchers.io) {
            val probedMetadata = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val mimeType = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                        ?.takeIf { it.isNotBlank() }
                        ?: context.contentResolver.getType(uri)
                    val bitrate = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                        ?.toIntOrNull()
                        ?.takeIf { it > 0 }
                    val sampleRate = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                            ?.toIntOrNull()
                            ?.takeIf { it > 0 }
                    } else null
                    PlaybackAudioMetadata(
                        mediaId = mediaId,
                        mimeType = mimeType,
                        bitrate = bitrate,
                        sampleRate = sampleRate
                    )
                } finally {
                    retriever.release()
                }
            }.getOrNull() ?: return@launch

            _playbackAudioMetadata.update { current ->
                val isSameMediaItem = current.mediaId == mediaId
                if (!isSameMediaItem) return@update current
                current.copy(
                    mimeType = current.mimeType ?: probedMetadata.mimeType,
                    bitrate = current.bitrate ?: probedMetadata.bitrate,
                    sampleRate = current.sampleRate ?: probedMetadata.sampleRate
                )
            }
        }
    }

    private fun syncPlaybackPositionFromPlayer(
        mediaId: String?,
        reportedPositionMs: Long
    ): Long {
        playbackStateHolder.syncCurrentPositionFromPlayer(mediaId, reportedPositionMs)
        return playbackStateHolder.currentPosition.value
    }

    private fun syncDisplayedMediaItemIfChanged(player: Player) {

        val mediaItem = player.currentMediaItem ?: return
        val currentSongId = playbackStateHolder.stablePlayerState.value.currentSong?.id
        val currentIndex = playbackStateHolder.stablePlayerState.value.currentMediaItemIndex
        val expectedIndex = if (dualPlayerEngine.isUsingWindowedQueue()) {
            dualPlayerEngine.getCurrentAbsoluteIndex()
        } else {
            player.currentMediaItemIndex
        }
        if (currentSongId == mediaItem.mediaId && currentIndex == expectedIndex) return

        playbackStateHolder.onPlaybackOccurrenceTransition(mediaItem.mediaId)
        preparePlaybackAudioMetadataForMedia(mediaItem.mediaId)
        transitionSchedulerJob?.cancel()
        lyricsStateHolder.cancelLoading()
        resetLyricsSearchState()

        val song = resolveSongFromMediaItem(mediaItem)
        val currentPosition = player.currentPosition.coerceAtLeast(0L)
        val resolvedDuration = if (song != null) {
            playbackStateHolder.resolveDurationForPlaybackState(
                reportedDurationMs = player.duration,
                songDurationHintMs = song.duration.coerceAtLeast(0L),
                currentPositionMs = currentPosition
            )
        } else {
            0L
        }

        playbackStateHolder.updateStablePlayerState {
            it.copy(
                currentSong = song,
                currentMediaItemIndex = expectedIndex,
                totalDuration = resolvedDuration,
                lyrics = null,
                isLoadingLyrics = song != null,
                isPlaying = player.isPlaying,
                playWhenReady = player.playWhenReady
            )
        }
        syncPlaybackPositionFromPlayer(mediaItem.mediaId, currentPosition)

        song?.let { currentSongValue ->
            viewModelScope.launch {
                val uri = currentSongValue.albumArtUriString?.toUri()
                val currentUri = playbackStateHolder.stablePlayerState.value.currentSong?.albumArtUriString
                themeStateHolder.extractAndGenerateColorScheme(uri, currentUri)
            }
            loadLyricsForCurrentSong()
        }
    }

    private fun setupMediaControllerListeners(): Unit = traceSection("PlayerViewModel.setupMediaControllerListeners") {
        val playerCtrl = mediaController ?: return
        playbackStateHolder.updateStablePlayerState {
            it.copy(
                isShuffleEnabled = it.isShuffleEnabled,
                repeatMode = playerCtrl.repeatMode,
                isPlaying = playerCtrl.isPlaying,
                playWhenReady = playerCtrl.playWhenReady
            )
        }
        preparePlaybackAudioMetadataForMedia(playerCtrl.currentMediaItem?.mediaId)
        refreshPlaybackAudioMetadata(playerCtrl)

        updateCurrentPlaybackQueueFromPlayer(playerCtrl)

        playerCtrl.currentMediaItem?.let { mediaItem ->
            playbackStateHolder.ensureCurrentPlaybackOccurrence(mediaItem.mediaId)
            val song = resolveSongFromMediaItem(mediaItem)

            if (song != null) {
                val initialPosition = playerCtrl.currentPosition.coerceAtLeast(0L)
                val resolvedDuration = playbackStateHolder.resolveDurationForPlaybackState(
                    reportedDurationMs = playerCtrl.duration,
                    songDurationHintMs = song.duration.coerceAtLeast(0L),
                    currentPositionMs = initialPosition
                )
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentSong = song,
                        totalDuration = resolvedDuration
                    )
                }
                syncPlaybackPositionFromPlayer(mediaItem.mediaId, initialPosition)
                viewModelScope.launch {
                    val uri = song.albumArtUriString?.toUri()
                    val currentUri = playbackStateHolder.stablePlayerState.value.currentSong?.albumArtUriString
                    themeStateHolder.extractAndGenerateColorScheme(uri, currentUri)
                }
                loadLyricsForCurrentSong()
                if (playerCtrl.isPlaying) {
                    _isSheetVisible.value = true
                    startProgressUpdates()
                }
            } else {
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentSong = null,
                        isPlaying = false,
                        playWhenReady = false
                    )
                }
                playbackStateHolder.clearCurrentPositionHints()
                playbackStateHolder.setCurrentPosition(0L)
                resetPlaybackAudioMetadata()
            }
        }

        mediaControllerPlaybackListener?.let(playerCtrl::removeListener)
        mediaControllerPlaybackListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                viewModelScope.launch {
                    _toastEvents.emit(context.getString(R.string.player_error_skipping))
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        isPlaying = isPlaying,
                        playWhenReady = playerCtrl.playWhenReady
                    )
                }
                val shouldKeepSampling = playerCtrl.playWhenReady &&
                    playerCtrl.playbackState != Player.STATE_IDLE &&
                    playerCtrl.playbackState != Player.STATE_ENDED
                if (isPlaying || shouldKeepSampling) {
                    _isSheetVisible.value = true
                    if (isPlaying) {
                        clearPreparingSongIfMatching(playerCtrl.currentMediaItem?.mediaId)
                    }
                    startProgressUpdates()
                } else {
                    stopProgressUpdates()
                    val pausedPosition = playerCtrl.currentPosition.coerceAtLeast(0L)
                    syncPlaybackPositionFromPlayer(playerCtrl.currentMediaItem?.mediaId, pausedPosition)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playbackStateHolder.updateStablePlayerState { it.copy(playWhenReady = playWhenReady) }
                if (
                    playWhenReady &&
                    playerCtrl.playbackState != Player.STATE_IDLE &&
                    playerCtrl.playbackState != Player.STATE_ENDED
                ) {
                    startProgressUpdates()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                playbackStateHolder.onPlaybackOccurrenceTransition(mediaItem?.mediaId)
                val transitionIdx = if (dualPlayerEngine.isUsingWindowedQueue()) {
                    dualPlayerEngine.getCurrentAbsoluteIndex()
                } else {
                    playerCtrl.currentMediaItemIndex.takeIf {
                        it != C.INDEX_UNSET && it in 0 until playerCtrl.mediaItemCount
                    }
                }
                playNextPointerTracker.onPlaybackTransition(
                    queueId = _playerUiState.value.currentQueueId.ifBlank { "default" },
                    newIndex = transitionIdx,
                    newTrackId = mediaItem?.mediaId,
                    isPlaylistChange = reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                )
                // An automatic move to the first entry means a repeat-all queue started over.
                if (
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    playerCtrl.repeatMode == Player.REPEAT_MODE_ALL &&
                    playerCtrl.currentMediaItemIndex == 0 &&
                    !dualPlayerEngine.isUsingWindowedQueue()
                ) {
                    reshuffleForRepeat()
                }
                preparePlaybackAudioMetadataForMedia(mediaItem?.mediaId)
                transitionSchedulerJob?.cancel()
                lyricsStateHolder.cancelLoading()
                transitionSchedulerJob = viewModelScope.launch {
                    mediaItem?.let { transitionedItem ->
                        val song = resolveSongFromMediaItem(transitionedItem)
                        
                        val resolvedDuration = if (song != null) {
                            playbackStateHolder.resolveDurationForPlaybackState(
                                reportedDurationMs = playerCtrl.duration,
                                songDurationHintMs = song.duration.coerceAtLeast(0L),
                                currentPositionMs = playerCtrl.currentPosition.coerceAtLeast(0L)
                            )
                        } else {
                            0L
                        }
                        resetLyricsSearchState()
                        playbackStateHolder.updateStablePlayerState {
                            it.copy(
                                currentSong = song,
                                currentMediaItemIndex = if (dualPlayerEngine.isUsingWindowedQueue()) {
                                    dualPlayerEngine.getCurrentAbsoluteIndex()
                                } else {
                                    playerCtrl.currentMediaItemIndex
                                },
                                totalDuration = resolvedDuration,
                                lyrics = null,
                                isLoadingLyrics = song != null,
                                playWhenReady = playerCtrl.playWhenReady
                            )
                        }
                        val transitionPosition = syncPlaybackPositionFromPlayer(
                            transitionedItem.mediaId,
                            playerCtrl.currentPosition.coerceAtLeast(0L)
                        )

                        song?.let { currentSongValue ->
                            launch {
                                val uri = currentSongValue.albumArtUriString?.toUri()
                                val currentUri = playbackStateHolder.stablePlayerState.value.currentSong?.albumArtUriString
                                themeStateHolder.extractAndGenerateColorScheme(uri, currentUri)
                            }
                            loadLyricsForCurrentSong()
                        }
                    } ?: run {
                        lyricsStateHolder.cancelLoading()
                        playbackStateHolder.updateStablePlayerState {
                            it.copy(
                                currentSong = null,
                                isPlaying = false,
                                playWhenReady = false,
                                lyrics = null,
                                isLoadingLyrics = false,
                                totalDuration = 0L
                            )
                        }
                        playbackStateHolder.clearCurrentPositionHints()
                        resetPlaybackAudioMetadata()
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                refreshPlaybackAudioMetadata(playerCtrl)
                syncDisplayedMediaItemIfChanged(playerCtrl)

                bufferingDebounceJob?.cancel()
                if (playbackState == Player.STATE_BUFFERING) {
                    bufferingDebounceJob = viewModelScope.launch {
                        delay(500)
                        playbackStateHolder.updateStablePlayerState { state ->
                            state.copy(isBuffering = true)
                        }
                    }
                } else {
                    playbackStateHolder.updateStablePlayerState { state ->
                        state.copy(isBuffering = false)
                    }
                }

                if (playbackState == Player.STATE_READY) {
                    clearPreparingSongIfMatching(playerCtrl.currentMediaItem?.mediaId)
                    val readyPosition = playerCtrl.currentPosition.coerceAtLeast(0L)
                    val songDurationHint = playbackStateHolder.stablePlayerState.value.currentSong?.duration ?: 0L
                    val resolvedDuration = playbackStateHolder.resolveDurationForPlaybackState(
                        reportedDurationMs = playerCtrl.duration,
                        songDurationHintMs = songDurationHint,
                        currentPositionMs = readyPosition
                    )
                    syncPlaybackPositionFromPlayer(playerCtrl.currentMediaItem?.mediaId, readyPosition)
                    playbackStateHolder.updateStablePlayerState { it.copy(totalDuration = resolvedDuration) }
                    startProgressUpdates()
                }
                if (playbackState == Player.STATE_IDLE && playerCtrl.mediaItemCount == 0) {
                    clearPreparingSongIfMatching()
                    lyricsStateHolder.cancelLoading()
                    playbackStateHolder.updateStablePlayerState {
                        it.copy(
                            currentSong = null,
                            isPlaying = false,
                            playWhenReady = false,
                            lyrics = null,
                            isLoadingLyrics = false,
                            totalDuration = 0L
                        )
                    }
                    playbackStateHolder.clearCurrentPositionHints()
                    playbackStateHolder.setCurrentPosition(0L)
                    resetPlaybackAudioMetadata()
                }
            }
            override fun onTracksChanged(tracks: Tracks) {
                refreshPlaybackAudioMetadata(playerCtrl, tracks)
            }
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                syncDisplayedMediaItemIfChanged(playerCtrl)
            }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) {
                    playerCtrl.shuffleModeEnabled = false
                    if (!playbackStateHolder.stablePlayerState.value.isShuffleEnabled) {
                        toggleShuffle()
                    }
                }
            }
            override fun onRepeatModeChanged(repeatMode: Int) {
                playbackStateHolder.updateStablePlayerState { it.copy(repeatMode = repeatMode) }
                viewModelScope.launch { userPreferencesRepository.setRepeatMode(repeatMode) }
            }
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                syncDisplayedMediaItemIfChanged(playerCtrl)
                if (dualPlayerEngine.isTransitionRunning()) return

                transitionSchedulerJob?.cancel()
                
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED ||
                    reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) {
                    updateCurrentPlaybackQueueFromPlayer(mediaController)
                    dualPlayerEngine.triggerAdjacentPreResolution()
                }
            }
        }
        playerCtrl.addListener(checkNotNull(mediaControllerPlaybackListener))
    }


    fun playSongs(
        songsToPlay: List<Song>,
        startSong: Song,
        queueName: String = "None",
        playlistId: String? = null,
        queueDescriptor: QueueContextDescriptor? = null,
        bypassLock: Boolean = false,
        forceShuffleOff: Boolean = false,
    ) {
        cancelPendingFullQueuePlayback()
        val requestToken = beginDirectPlaybackRequest()
        directPlaybackJob = viewModelScope.launch {
            transitionSchedulerJob?.cancel()

            val validSongs = hydrateSongsIfNeeded(songsToPlay)
            throwIfDirectPlaybackRequestIsStale(requestToken)

            if (validSongs.isEmpty()) {
                _toastEvents.emit(context.getString(R.string.no_valid_songs))
                return@launch
            }

            val validStartSong =
                validSongs.firstOrNull { it.id == startSong.id } ?: validSongs.first()
            val resolvedDescriptor = queueDescriptor
                ?: QueueKey.inferFromSongs(validSongs, queueName, playlistId)

            if (!bypassLock && multiQueueCoordinator.checkLockedContextPlay(
                    descriptor = resolvedDescriptor,
                    song = validStartSong,
                    songs = validSongs,
                    shuffled = false,
                )
            ) {
                if (requestToken == directPlaybackToken) {
                    directPlaybackJob = null
                }
                return@launch
            }

            // Every entry is queued from playlistId, so shuffle off can put each tag back in place.
            queueStateHolder.setOriginalQueueOrder(validSongs, List(validSongs.size) { playlistId })

            val isPersistent = userPreferencesRepository.persistentShuffleEnabledFlow.first()
            throwIfDirectPlaybackRequestIsStale(requestToken)
            val isShuffleOn = !forceShuffleOff && playbackStateHolder.stablePlayerState.value.isShuffleEnabled

            if (!isPersistent || forceShuffleOff) {
                playbackStateHolder.updateStablePlayerState { it.copy(isShuffleEnabled = false) }
                if (forceShuffleOff) {
                    syncShuffleStateWithSession(false)
                    launch { userPreferencesRepository.setShuffleOn(false) }
                }
            }

            val finalSongsToPlay = if (isPersistent && isShuffleOn) {
                withContext(dispatchers.default) {
                    QueueUtils.buildAnchoredShuffleQueueSuspending(
                        validSongs,
                        validSongs.indexOfFirst { it.id == validStartSong.id }.coerceAtLeast(0)
                    )
                }
            } else {
                validSongs
            }
            throwIfDirectPlaybackRequestIsStale(requestToken)

            internalPlaySongs(
                songsToPlay = finalSongsToPlay,
                startSong = validStartSong,
                queueName = resolvedDescriptor.title,
                playlistId = playlistId,
                queueDescriptor = resolvedDescriptor,
            )
            if (requestToken == directPlaybackToken) {
                directPlaybackJob = null
            }
        }
    }

    fun playSongsShuffled(
        songsToPlay: List<Song>,
        queueName: String = "None",
        playlistId: String? = null,
        startAtZero: Boolean = false,
        queueDescriptor: QueueContextDescriptor? = null,
        bypassLock: Boolean = false,
    ) {
        cancelPendingFullQueuePlayback()
        val requestToken = beginDirectPlaybackRequest()
        directPlaybackJob = viewModelScope.launch {
            val resolvedDescriptor = queueDescriptor
                ?: QueueKey.inferFromSongs(songsToPlay, queueName, playlistId)
            val firstFallback = songsToPlay.firstOrNull()
            if (!bypassLock && firstFallback != null && multiQueueCoordinator.checkLockedContextPlay(
                    descriptor = resolvedDescriptor,
                    song = firstFallback,
                    songs = songsToPlay,
                    shuffled = true,
                )
            ) {
                if (requestToken == directPlaybackToken) {
                    directPlaybackJob = null
                }
                return@launch
            }

            val result = queueStateHolder.prepareShuffledQueueSuspending(
                songsToPlay,
                startAtZero,
                playlistId
            )
            throwIfDirectPlaybackRequestIsStale(requestToken)
            if (result == null) {
                sendToast(context.getString(R.string.player_no_songs_to_shuffle))
                return@launch
            }

            val (shuffledQueue, startSong) = result
            transitionSchedulerJob?.cancel()

            playbackStateHolder.updateStablePlayerState { it.copy(isShuffleEnabled = true) }
            launch { userPreferencesRepository.setShuffleOn(true) }

            internalPlaySongs(
                songsToPlay = shuffledQueue,
                startSong = startSong,
                queueName = resolvedDescriptor.title,
                playlistId = playlistId,
                queueDescriptor = resolvedDescriptor,
            )
            if (requestToken == directPlaybackToken) {
                directPlaybackJob = null
            }
        }
    }

    fun playExternalUri(uri: Uri) {
        viewModelScope.launch {
            val externalResult = externalMediaStateHolder.buildExternalSongFromUri(uri)
            if (externalResult == null) {
                sendToast(context.getString(R.string.external_playback_error))
                return@launch
            }

            transitionSchedulerJob?.cancel()

            val queueSongs = externalMediaStateHolder.buildExternalQueue(externalResult, uri)
            val immutableQueue = queueSongs.toPlaybackQueue()

            _playerUiState.update { state ->
                state.copy(
                    currentPlaybackQueue = immutableQueue,
                    currentQueueSourceName = context.getString(R.string.external_queue_label),
                    showDismissUndoBar = false,
                    dismissedSong = null,
                    dismissedQueue = persistentListOf(),
                    dismissedQueueName = "",
                    dismissedPosition = 0L
                )
            }
            playbackStateHolder.setCurrentPosition(0L)

            playbackStateHolder.updateStablePlayerState { state ->
                state.copy(
                    currentSong = externalResult.song,
                    isPlaying = true,
                    playWhenReady = true,
                    totalDuration = externalResult.song.duration,
                    lyrics = null,
                    isLoadingLyrics = false
                )
            }

            _sheetState.value = PlayerSheetState.COLLAPSED
            _isSheetVisible.value = true

            internalPlaySongs(queueSongs, externalResult.song, context.getString(R.string.external_queue_label), null)
            showPlayer()
        }
    }

    fun showPlayer() {
        if (stablePlayerState.value.currentSong != null) {
            _isSheetVisible.value = true
        }
    }

    private fun setPreparingSong(songId: String?) {
        _playerUiState.update { state ->
            if (state.preparingSongId == songId) state else state.copy(preparingSongId = songId)
        }
    }

    private fun beginPreparingSong(song: Song) {
        if (!isLocalPlaybackSong(song)) {
            setPreparingSong(song.id)
        } else {
            setPreparingSong(null)
        }
        viewModelScope.launch(dispatchers.io) {
            val albumArtUri = song.albumArtUriString
            if (albumArtUri.isNullOrBlank()) {
                themeStateHolder.extractAndGenerateColorScheme(
                    albumArtUriAsUri = null,
                    currentSongUriString = null,
                    isPreload = false
                )
            } else {
                themeStateHolder.extractAndGenerateColorScheme(
                    albumArtUriAsUri = albumArtUri.toUri(),
                    currentSongUriString = albumArtUri,
                    isPreload = false
                )
            }
        }
    }

    private fun isLocalPlaybackSong(song: Song): Boolean {
        val scheme = MediaItemBuilder.playbackUri(song).scheme?.lowercase()
        return scheme == null || scheme in LOCAL_PLAYBACK_SCHEMES
    }

    private fun clearPreparingSongIfMatching(mediaId: String? = null) {
        val preparingSongId = _playerUiState.value.preparingSongId ?: return
        if (mediaId == null || preparingSongId == mediaId) {
            setPreparingSong(null)
        }
    }

    private suspend fun preparePlaybackQueueSegments(
        songsToPlay: List<Song>,
        startSongId: String,
        playlistId: String?,
        explicitStartIndex: Int? = null,
    ): PreparedPlaybackQueueSegments = withContext(dispatchers.default) {
        val currentIndex = explicitStartIndex
            ?.takeIf { it in songsToPlay.indices }
            ?: songsToPlay
                .indexOfFirst { it.id == startSongId }
                .takeIf { it >= 0 }
            ?: 0

        val beforeCurrent = List(currentIndex) { index ->
            buildPlaybackMediaItem(songsToPlay[index], playlistId)
        }
        val afterStartIndex = currentIndex + 1
        val afterCurrent = List((songsToPlay.size - afterStartIndex).coerceAtLeast(0)) { offset ->
            buildPlaybackMediaItem(songsToPlay[afterStartIndex + offset], playlistId)
        }

        PreparedPlaybackQueueSegments(
            beforeCurrent = beforeCurrent,
            afterCurrent = afterCurrent,
            currentIndex = currentIndex
        )
    }

    private suspend fun attachPreparedQueueSegmentsIfCurrent(
        player: Player,
        startSongId: String,
        preparedSegments: PreparedPlaybackQueueSegments
    ) {
        try {
            if (player.currentMediaItem?.mediaId != startSongId) return
            if (player.mediaItemCount != 1) return
            if (player.getMediaItemAt(0).mediaId != startSongId) return

            val batchSize = 200

            if (preparedSegments.beforeCurrent.isNotEmpty()) {
                var insertedCount = 0
                while (insertedCount < preparedSegments.beforeCurrent.size) {
                    val end = (insertedCount + batchSize).coerceAtMost(preparedSegments.beforeCurrent.size)
                    val batch = preparedSegments.beforeCurrent.subList(insertedCount, end)
                    player.addMediaItems(insertedCount, batch)
                    insertedCount = end
                    yield()
                }
            }

            if (preparedSegments.afterCurrent.isNotEmpty()) {
                var insertedCount = 0
                while (insertedCount < preparedSegments.afterCurrent.size) {
                    val end = (insertedCount + batchSize).coerceAtMost(preparedSegments.afterCurrent.size)
                    val batch = preparedSegments.afterCurrent.subList(insertedCount, end)
                    player.addMediaItems(preparedSegments.beforeCurrent.size + 1 + insertedCount, batch)
                    insertedCount = end
                    yield()
                }
            }

            playbackStateHolder.updateStablePlayerState {
                it.copy(currentMediaItemIndex = preparedSegments.currentIndex)
            }
        } finally {
            dualPlayerEngine.isAttachingQueueSegments = false
        }
    }



    private suspend fun snapshotOutgoingActiveQueueNow() {
        val state = _playerUiState.value
        val activeSongs = state.currentPlaybackQueue.toList()
        val activeId = state.currentQueueId
        if (activeSongs.isEmpty() || activeId.isBlank()) return

        val playerCtrl = mediaController
        val stable = playbackStateHolder.stablePlayerState.value
        val currentIndex = when {
            dualPlayerEngine.isUsingWindowedQueue() -> dualPlayerEngine.getCurrentAbsoluteIndex()
            playerCtrl != null && playerCtrl.currentMediaItemIndex != C.INDEX_UNSET -> playerCtrl.currentMediaItemIndex
            else -> stable.currentMediaItemIndex
        }.coerceIn(0, activeSongs.lastIndex)

        val currentPos = (playerCtrl?.currentPosition ?: playbackStateHolder.currentPosition.value).coerceAtLeast(0L)
        val repeatMode = playerCtrl?.repeatMode ?: stable.repeatMode
        val shuffleEnabled = stable.isShuffleEnabled
        val existingSummary = multiQueueCoordinator.multiQueueRepository.getQueueSummary(activeId)
        val descriptor = QueueContextDescriptor(
            queueId = activeId,
            title = state.currentQueueSourceName.ifBlank { existingSummary?.title ?: "All Songs" },
            sourceType = state.currentQueueSourceType,
            contextRef = existingSummary?.contextRef,
            playlistId = existingSummary?.playlistId,
            defaultSyncMode = existingSummary?.syncMode,
        )
        val origSongs = if (shuffleEnabled && queueStateHolder.hasOriginalQueue()) {
            queueStateHolder.originalQueueOrder
        } else {
            activeSongs
        }
        val origPlaylistIds = if (shuffleEnabled && queueStateHolder.hasOriginalQueue()) {
            queueStateHolder.originalQueuePlaylistIds ?: List(origSongs.size) { existingSummary?.playlistId }
        } else {
            List(origSongs.size) { existingSummary?.playlistId }
        }
        multiQueueCoordinator.multiQueueRepository.saveOrUpdateQueue(
            descriptor = descriptor,
            activeSongs = activeSongs,
            originalSongs = origSongs,
            originalPlaylistIds = origPlaylistIds,
            currentIndex = currentIndex,
            currentPositionMs = currentPos,
            isShuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            markActive = false,
            preserveExistingFlags = true,
        )
    }

    fun activeQueueDescriptorOrNull(): QueueContextDescriptor? {
        val state = _playerUiState.value
        val activeId = state.currentQueueId.takeIf { it.isNotBlank() } ?: return null
        val summary = activeQueueSummary.value?.takeIf { it.queueId == activeId }
        return QueueContextDescriptor(
            queueId = activeId,
            title = summary?.title ?: state.currentQueueSourceName.ifBlank { "All Songs" },
            sourceType = summary?.sourceType ?: state.currentQueueSourceType,
            contextRef = summary?.contextRef,
            playlistId = summary?.playlistId,
            defaultSyncMode = summary?.syncMode ?: QueueSyncMode.FROZEN_SNAPSHOT,
        )
    }

    private fun persistActiveQueueMutationSoon(
        explicitSongs: List<Song>? = null,
        explicitIndex: Int? = null,
    ) {
        val capturedGeneration = queueSwitchGeneration.get()
        val capturedQueueId = _playerUiState.value.currentQueueId
        activeQueueMutationChannel.trySend {
            if (queueSwitchGeneration.get() != capturedGeneration) return@trySend
            if (_playerUiState.value.currentQueueId != capturedQueueId) return@trySend
            snapshotOutgoingActiveQueueNowAndKeepActive(explicitSongs, explicitIndex)
        }
    }

    private suspend fun snapshotOutgoingActiveQueueNowAndKeepActive(
        explicitSongs: List<Song>? = null,
        explicitIndex: Int? = null,
    ) {
        val state = _playerUiState.value
        val activeSongs = explicitSongs ?: state.currentPlaybackQueue.toList()
        val activeId = state.currentQueueId
        if (activeId.isBlank()) return
        val existing = multiQueueCoordinator.multiQueueRepository.getQueueSummary(activeId) ?: return
        val playerCtrl = mediaController
        val stable = playbackStateHolder.stablePlayerState.value
        val currentIndex = when {
            activeSongs.isEmpty() -> 0
            explicitIndex != null -> explicitIndex
            dualPlayerEngine.isUsingWindowedQueue() -> dualPlayerEngine.getCurrentAbsoluteIndex()
            playerCtrl != null && playerCtrl.currentMediaItemIndex != C.INDEX_UNSET -> playerCtrl.currentMediaItemIndex
            else -> stable.currentMediaItemIndex
        }.coerceIn(0, (activeSongs.size - 1).coerceAtLeast(0))
        val currentPos = (playerCtrl?.currentPosition ?: playbackStateHolder.currentPosition.value).coerceAtLeast(0L)
        val repeatMode = playerCtrl?.repeatMode ?: stable.repeatMode
        val shuffleEnabled = stable.isShuffleEnabled
        val descriptor = QueueContextDescriptor(
            queueId = activeId,
            title = existing.title,
            sourceType = existing.sourceType,
            contextRef = existing.contextRef,
            playlistId = existing.playlistId,
            defaultSyncMode = existing.syncMode,
        )
        multiQueueCoordinator.multiQueueRepository.saveOrUpdateQueue(
            descriptor = descriptor,
            activeSongs = activeSongs,
            originalSongs = if (shuffleEnabled && queueStateHolder.hasOriginalQueue()) {
                queueStateHolder.originalQueueOrder
            } else {
                activeSongs
            },
            originalPlaylistIds = if (shuffleEnabled && queueStateHolder.hasOriginalQueue()) {
                queueStateHolder.originalQueuePlaylistIds ?: List(activeSongs.size) { existing.playlistId }
            } else {
                List(activeSongs.size) { existing.playlistId }
            },
            currentIndex = currentIndex,
            currentPositionMs = currentPos,
            isShuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            markActive = true,
            preserveExistingFlags = true,
        )
    }

    private suspend fun internalPlaySongs(
        songsToPlay: List<Song>,
        startSong: Song,
        queueName: String = "None",
        playlistId: String? = null,
        queueDescriptor: QueueContextDescriptor? = null,
        explicitStartIndex: Int? = null,
        startPositionMs: Long = 0L,
        repeatModeOverride: Int? = null,
    ) {
        if (songsToPlay.isEmpty()) {
            clearPreparingSongIfMatching()
            return
        }
        val effectiveStartIndex = explicitStartIndex
            ?.takeIf { it in songsToPlay.indices }
            ?: songsToPlay.indexOfFirst { it.id == startSong.id }.takeIf { it >= 0 }
            ?: 0
        val effectiveStartSong = songsToPlay[effectiveStartIndex]
        val resolvedDescriptor = queueDescriptor
            ?: QueueKey.inferFromSongs(songsToPlay, queueName, playlistId)
        playNextPointerTracker.resetQueue(resolvedDescriptor.queueId.ifBlank { "default" })

        if (_playerUiState.value.currentQueueId != resolvedDescriptor.queueId) {
            snapshotOutgoingActiveQueueNow()
        }
        queueSwitchGeneration.incrementAndGet()
        dualPlayerEngine.expectedActiveQueueId = resolvedDescriptor.queueId

        val existingTarget = multiQueueCoordinator.multiQueueRepository.getQueueSummary(resolvedDescriptor.queueId)
        val effectiveRepeatMode = repeatModeOverride
            ?: existingTarget?.repeatMode
            ?: playbackStateHolder.stablePlayerState.value.repeatMode
        val effectiveShuffle = playbackStateHolder.stablePlayerState.value.isShuffleEnabled

        val savedSummary = multiQueueCoordinator.multiQueueRepository.saveOrUpdateQueue(
            descriptor = resolvedDescriptor,
            activeSongs = songsToPlay,
            originalSongs = if (effectiveShuffle && queueStateHolder.hasOriginalQueue()) {
                queueStateHolder.originalQueueOrder
            } else {
                songsToPlay
            },
            originalPlaylistIds = if (effectiveShuffle && queueStateHolder.hasOriginalQueue()) {
                queueStateHolder.originalQueuePlaylistIds ?: List(songsToPlay.size) { playlistId }
            } else {
                List(songsToPlay.size) { playlistId }
            },
            currentIndex = effectiveStartIndex,
            currentPositionMs = startPositionMs.coerceAtLeast(0L),
            isShuffleEnabled = effectiveShuffle,
            repeatMode = effectiveRepeatMode,
            markActive = true,
            preserveExistingFlags = true,
        )

        if (playlistId != null && queueName != "None") {
            appShortcutManager.updateLastPlaylistShortcut(playlistId, queueName)
        }
        appShortcutManager.updateActiveQueueShortcut(savedSummary.queueId, savedSummary.title)

        beginPreparingSong(effectiveStartSong)
        listeningStatsTracker.recordStreamedSongSnapshots(songsToPlay)
        _playerUiState.update {
            it.copy(
                currentPlaybackQueue = songsToPlay.toPlaybackQueue(),
                currentQueueSourceName = savedSummary.title,
                currentQueueId = savedSummary.queueId,
                currentQueueSourceType = savedSummary.sourceType,
                currentQueueIsPinned = savedSummary.isPinned,
                currentQueueIsLocked = savedSummary.isLocked,
                currentQueuePlaybackSpeed = savedSummary.playbackSpeed,
            )
        }
        playbackStateHolder.setCurrentPosition(startPositionMs.coerceAtLeast(0L))
        playbackStateHolder.updateStablePlayerState {
            it.copy(
                currentSong = effectiveStartSong,
                currentMediaItemIndex = effectiveStartIndex,
                isPlaying = true,
                playWhenReady = true,
                repeatMode = effectiveRepeatMode,
                totalDuration = effectiveStartSong.duration.coerceAtLeast(0L)
            )
        }
        _isSheetVisible.value = true

        val activeCastSession = castStateHolder.castSession.value
        if (activeCastSession != null && activeCastSession.remoteMediaClient != null) {
            clearPreparingSongIfMatching()
            val remoteLoaded = castTransferStateHolder.playRemoteQueue(
                songsToPlay = songsToPlay,
                startSong = effectiveStartSong,
                isShuffleEnabled = effectiveShuffle
            )
            _playerUiState.update { it.copy(isLoadingInitialSongs = false) }
            if (!remoteLoaded) {
                Timber.tag("PlayerCastTransfer").w(
                    "Remote queue load failed in internalPlaySongs (songId=%s queueSize=%d).",
                    effectiveStartSong.id,
                    songsToPlay.size
                )
                activeCastSession.remoteMediaClient?.requestStatus()
            }
            return
        }

        val startMediaItem = buildResolvedPlaybackMediaItem(effectiveStartSong, playlistId)

        val playSongsAction = {
            dualPlayerEngine.cancelNext()
            val enginePlayer = dualPlayerEngine.masterPlayer

            dualPlayerEngine.expectedActiveQueueId = savedSummary.queueId
            dualPlayerEngine.isAttachingQueueSegments = songsToPlay.size > 1
            enginePlayer.repeatMode = effectiveRepeatMode
            enginePlayer.setMediaItem(startMediaItem, startPositionMs.coerceAtLeast(0L))
            enginePlayer.prepare()
            enginePlayer.play()
            _playerUiState.update { it.copy(isLoadingInitialSongs = false) }

            if (songsToPlay.size > 1) {
                pendingQueueSegmentsJob?.cancel()
                pendingQueueSegmentsJob = viewModelScope.launch {
                    try {
                        val preparedSegments = preparePlaybackQueueSegments(
                            songsToPlay = songsToPlay,
                            startSongId = effectiveStartSong.id,
                            playlistId = playlistId,
                            explicitStartIndex = effectiveStartIndex,
                        )
                        withContext(Dispatchers.Main.immediate) {
                            attachPreparedQueueSegmentsIfCurrent(
                                player = dualPlayerEngine.masterPlayer,
                                startSongId = effectiveStartSong.id,
                                preparedSegments = preparedSegments
                            )
                        }
                    } finally {
                        dualPlayerEngine.isAttachingQueueSegments = false
                    }
                }
            }
        }

        if (mediaController == null) {
            Timber.w("MediaController not available. Queuing playback action.")
            pendingPlaybackAction = playSongsAction
        } else {
            playSongsAction()
        }
    }

    private suspend fun buildResolvedPlaybackMediaItem(
        song: Song,
        playlistId: String? = null,
    ): MediaItem {
        val mediaItem = buildPlaybackMediaItem(song, playlistId)
        return dualPlayerEngine.resolveMediaItem(mediaItem)
    }


    private fun loadAndPlaySong(song: Song) {
        cancelPendingFullQueuePlayback()
        beginPreparingSong(song)
        listeningStatsTracker.recordStreamedSongSnapshot(song)
        playbackStateHolder.updateStablePlayerState {
            it.copy(
                currentSong = song,
                isPlaying = true,
                playWhenReady = true
            )
        }
        _isSheetVisible.value = true

        val controller = mediaController
        if (controller == null) {
            pendingPlaybackAction = {
                loadAndPlaySong(song)
            }
            return
        }

        viewModelScope.launch {
            val mediaItem = buildResolvedPlaybackMediaItem(song)
            if (controller.currentMediaItem?.mediaId == song.id) {
                if (!controller.isPlaying) controller.play()
            } else {
                controller.setMediaItem(mediaItem)
                controller.prepare()
                controller.play()
            }
        }
    }

    private fun syncShuffleStateWithSession(enabled: Boolean) {
        val controller = mediaController ?: return
        val args = Bundle().apply {
            putBoolean(MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED, enabled)
        }
        controller.sendCustomCommand(
            SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE, Bundle()),
            args
        )
    }

    private fun reshuffleForRepeat() {
        playbackStateHolder.reshuffleForRepeat(
            currentSongs = _playerUiState.value.currentPlaybackQueue.toList(),
            currentSong = playbackStateHolder.stablePlayerState.value.currentSong,
            updateQueueCallback = { newQueue ->
                _playerUiState.update { it.copy(currentPlaybackQueue = newQueue.toPlaybackQueue()) }
            }
        )
    }

    fun toggleShuffle(currentSongOverride: Song? = null) {
        cancelPendingFullQueuePlayback()
        val currentQueue = _playerUiState.value.currentPlaybackQueue.toList()
        val currentSong = currentSongOverride
            ?: playbackStateHolder.stablePlayerState.value.currentSong
            ?: mediaController?.currentMediaItem?.let { resolveSongFromMediaItem(it) }
            ?: currentQueue.firstOrNull()

        playbackStateHolder.toggleShuffle(
            currentSongs = currentQueue,
            currentSong = currentSong,
            updateQueueCallback = { newQueue ->
                playNextPointerTracker.resetQueue(_playerUiState.value.currentQueueId.ifBlank { "default" })
                _playerUiState.update { it.copy(currentPlaybackQueue = newQueue.toPlaybackQueue()) }
                persistActiveQueueMutationSoon()
            }
        )
    }

    fun cycleRepeatMode() {
        playbackStateHolder.cycleRepeatMode()
        persistActiveQueueMutationSoon()
    }

    private suspend fun setFavoriteStatusEverywhere(songId: String, isFavorite: Boolean) {
        musicRepository.setFavoriteStatus(songId, isFavorite)
    }

    fun toggleFavorite() {
        val currentSong = playbackStateHolder.stablePlayerState.value.currentSong ?: return
        viewModelScope.launch {
            val favoriteSongId = resolveFavoriteSongId(currentSong) ?: return@launch
            val currentlyFavorite = favoriteSongIds.value.contains(favoriteSongId)
            if (favoriteSongId.startsWith(com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX)) {
                musicRepository.setStreamedFavorite(currentSong, !currentlyFavorite)
            } else {
                setFavoriteStatusEverywhere(favoriteSongId, !currentlyFavorite)
            }
        }
    }

    fun toggleFavoriteExploreSong(song: Song) {
        viewModelScope.launch {
            val currentlyFavorite = favoriteSongIds.value.contains(song.id)
            val target = !currentlyFavorite
            if (target) {
                listeningStatsTracker.recordStreamedSongSnapshot(song)
            }
            musicRepository.setStreamedFavorite(song, target)
        }
    }

    fun toggleFavoriteSpecificSong(song: Song, removing: Boolean = false) {
        viewModelScope.launch {
            val favoriteSongId = resolveFavoriteSongId(song) ?: return@launch
            val currentlyFavorite = favoriteSongIds.value.contains(favoriteSongId)
            val targetFavoriteState = if (removing) false else !currentlyFavorite
            if (favoriteSongId.startsWith(com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX)) {
                musicRepository.setStreamedFavorite(song, targetFavoriteState)
            } else {
                setFavoriteStatusEverywhere(favoriteSongId, targetFavoriteState)
            }
        }
    }

    private suspend fun resolveFavoriteSongId(song: Song?): String? {
        song ?: return null
        if (song.id.startsWith(com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX)) {
            return song.id
        }
        if (song.id.toLongOrNull() != null) {
            return song.id
        }

        val contentUriCandidates = buildList {
            if (song.id.startsWith(EXTERNAL_SONG_ID_PREFIX)) {
                add(song.id.removePrefix(EXTERNAL_SONG_ID_PREFIX))
            }
            add(song.contentUriString)
        }.filter { it.isNotBlank() }.distinct()

        for (candidate in contentUriCandidates) {
            musicRepository.getSongIdByContentUri(candidate)?.let { return it.toString() }
            parseMediaStoreAudioId(candidate)?.let { return it.toString() }
        }

        val pathCandidates = buildList {
            add(song.path)
            contentUriCandidates.forEach { candidate ->
                parseFileUriPath(candidate)?.let(::add)
            }
        }.filter { it.isNotBlank() }.distinct()

        for (candidate in pathCandidates) {
            musicRepository.getSongByPath(candidate)?.id?.takeIf { it.toLongOrNull() != null }?.let {
                return it
            }
        }

        return null
    }

    private fun parseMediaStoreAudioId(uriString: String): Long? {
        val normalizedUri = uriString.substringBefore('?').substringBefore('#')
        if (
            !normalizedUri.startsWith("content://media/", ignoreCase = true) ||
            !normalizedUri.contains("/audio/media/", ignoreCase = true)
        ) {
            return null
        }

        return normalizedUri.substringAfterLast('/').toLongOrNull()?.takeIf { it > 0L }
    }

    private fun parseFileUriPath(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return uri.takeIf { it.scheme == "file" }?.path?.takeIf { it.isNotBlank() }
    }

    /** Queues [song] the way the swipe-to-queue setting says, and confirms it with a toast. */
    fun queueSongFromSwipe(song: Song) {
        when (swipeToQueueAction.value) {
            SwipeToQueueAction.OFF -> return
            SwipeToQueueAction.ADD_TO_QUEUE -> {
                addSongToQueue(song)
                sendToast(context.getString(R.string.toast_added_to_queue))
            }
            SwipeToQueueAction.PLAY_NEXT -> {
                addSongNextToQueue(song)
            }
        }
    }

    private fun handleSongListTap(song: Song, playNow: () -> Unit) {
        val currentSong = stablePlayerState.value.currentSong
        val playbackState = mediaController?.playbackState
        val hasSession = playbackState != null &&
            playbackState != Player.STATE_ENDED &&
            playbackState != Player.STATE_IDLE
        if (currentSong == null || currentSong.id == song.id || !hasSession) {
            playNow()
            return
        }
        when (songTapAction.value) {
            SongTapAction.PLAY_NOW -> playNow()
            SongTapAction.PLAY_NEXT -> {
                addSongNextToQueue(song)
                sendToast(context.getString(R.string.toast_playing_next))
            }
            SongTapAction.ADD_TO_QUEUE -> {
                addSongToQueue(song)
                sendToast(context.getString(R.string.toast_added_to_queue))
            }
            SongTapAction.ASK -> _pendingSongTap.value = PendingSongTap(song, playNow)
        }
    }

    fun onSongListTap(
        song: Song,
        contextSongs: List<Song>,
        queueName: String = "Current Context",
        isVoluntaryPlay: Boolean = true,
        playlistId: String? = null,
        queueDescriptor: QueueContextDescriptor? = null,
    ) {
        handleSongListTap(song) {
            showAndPlaySong(
                song = song,
                contextSongs = contextSongs,
                queueName = queueName,
                isVoluntaryPlay = isVoluntaryPlay,
                playlistId = playlistId,
                queueDescriptor = queueDescriptor,
            )
        }
    }

    fun onSongListTapFromLibrary(
        song: Song,
        queueName: String = context.getString(R.string.tab_library),
        isVoluntaryPlay: Boolean = true
    ) {
        handleSongListTap(song) { showAndPlaySongFromLibrary(song, queueName, isVoluntaryPlay) }
    }

    fun onSongListTapFromFavorites(
        song: Song,
        queueName: String = context.getString(R.string.queue_name_liked_songs),
        isVoluntaryPlay: Boolean = true
    ) {
        handleSongListTap(song) { showAndPlaySongFromFavorites(song, queueName, isVoluntaryPlay) }
    }

    fun onSongListTapPlaySongs(
        songsToPlay: List<Song>,
        startSong: Song,
        queueName: String = "None",
        playlistId: String? = null,
        queueDescriptor: QueueContextDescriptor? = null,
    ) {
        handleSongListTap(startSong) {
            playSongs(
                songsToPlay = songsToPlay,
                startSong = startSong,
                queueName = queueName,
                playlistId = playlistId,
                queueDescriptor = queueDescriptor,
            )
        }
    }

    fun resolvePendingSongTap(action: SongTapAction) {
        val pending = _pendingSongTap.value ?: return
        _pendingSongTap.value = null
        when (action) {
            SongTapAction.PLAY_NOW -> pending.playNow()
            SongTapAction.PLAY_NEXT -> {
                addSongNextToQueue(pending.song)
                sendToast(context.getString(R.string.toast_playing_next))
            }
            SongTapAction.ADD_TO_QUEUE -> {
                addSongToQueue(pending.song)
                sendToast(context.getString(R.string.toast_added_to_queue))
            }
            SongTapAction.ASK -> Unit
        }
    }

    fun dismissPendingSongTap() {
        _pendingSongTap.value = null
    }

    fun addSongToQueue(song: Song) {
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "add \"${song.title}\" to queue"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        addSongToQueue(song)
                    } else {
                        addSongsToSpecificQueue(targetQueueId, listOf(song), playNext = false)
                    }
                }
            }
            return
        }
        mediaController?.let { controller ->
            val mediaItem = buildPlaybackMediaItem(song)
            controller.addMediaItem(mediaItem)
            val updatedQueue = _playerUiState.value.currentPlaybackQueue + song
            _playerUiState.update { it.copy(currentPlaybackQueue = updatedQueue.toPlaybackQueue()) }
            persistActiveQueueMutationSoon(explicitSongs = updatedQueue)
        }
    }

    fun addSongNextToQueue(
        song: Song,
        overrideStyle: PlayNextInsertionStyle? = null,
        showToast: Boolean = true,
    ) {
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "play \"${song.title}\" next"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        addSongNextToQueue(song, overrideStyle = overrideStyle, showToast = showToast)
                    } else {
                        addSongsToSpecificQueue(
                            targetQueueId = targetQueueId,
                            songs = listOf(song),
                            playNext = true,
                            overrideStyle = overrideStyle,
                        )
                    }
                }
            }
            return
        }
        val effectiveStyle = overrideStyle ?: playNextMode.value.defaultInsertionStyle()
        val controller = mediaController ?: return
        val mediaItem = buildPlaybackMediaItem(song)
        val currentIdx = controller.currentMediaItemIndex.takeIf {
            it != C.INDEX_UNSET && it in 0 until controller.mediaItemCount
        }
        val anchorSongId = controller.currentMediaItem?.mediaId
            ?: playbackStateHolder.stablePlayerState.value.currentSong?.id
            ?: _playerUiState.value.currentPlaybackQueue.getOrNull(currentIdx ?: -1)?.id
        val remainingAfterCurrent = if (currentIdx != null) {
            (controller.mediaItemCount - currentIdx - 1).coerceAtLeast(0)
        } else {
            0
        }
        val decision = playNextPointerTracker.resolveInsertion(
            queueId = _playerUiState.value.currentQueueId.ifBlank { "default" },
            anchorTrackId = anchorSongId,
            remainingUpcomingCount = remainingAfterCurrent,
            addedCount = 1,
            style = effectiveStyle,
            currentIndex = currentIdx,
        )
        val insertionIndex = if (currentIdx != null) {
            (currentIdx + 1 + decision.insertOffset).coerceIn(0, controller.mediaItemCount)
        } else {
            controller.mediaItemCount
        }

        controller.addMediaItem(insertionIndex, mediaItem)
        val currentList = _playerUiState.value.currentPlaybackQueue.toMutableList()
        val safeUiInsert = insertionIndex.coerceIn(0, currentList.size)
        currentList.add(safeUiInsert, song)
        _playerUiState.update { it.copy(currentPlaybackQueue = currentList.toPlaybackQueue()) }
        persistActiveQueueMutationSoon(explicitSongs = currentList)
        if (showToast) {
            val toastMessage = if (effectiveStyle == PlayNextInsertionStyle.SEQUENTIAL) {
                context.getString(R.string.toast_queued_sequential_single, decision.sequentialOrdinal)
            } else {
                context.getString(R.string.toast_playing_next)
            }
            sendToast(toastMessage)
        }
    }

    private fun buildPlaybackMediaItem(song: Song, playlistId: String? = null): MediaItem =
        MediaItemBuilder.withPlaylistId(MediaItemBuilder.build(song), playlistId)

    /**
     * Plays all selected songs, preserving their selection order.
     * Clears selection after starting playback.
     */
    fun playSelectedSongs(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        if (songs.isEmpty()) return
        playSongs(songs, songs.first(), context.getString(R.string.queue_name_selected_songs))
        onSelectionFinished()
    }

    /**
     * Adds all selected songs to the end of the queue.
     * Clears selection after adding.
     */
    fun addSelectedToQueue(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        if (songs.isEmpty()) return
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "add ${songs.size} tracks to queue"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        addSelectedToQueue(songs, onSelectionFinished)
                    } else {
                        addSongsToSpecificQueue(targetQueueId, songs, playNext = false)
                        onSelectionFinished()
                    }
                }
            }
            return
        }
        songs.forEach { song ->
            mediaController?.addMediaItem(buildPlaybackMediaItem(song))
        }
        val updatedQueue = _playerUiState.value.currentPlaybackQueue + songs
        _playerUiState.update { it.copy(currentPlaybackQueue = updatedQueue.toPlaybackQueue()) }
        persistActiveQueueMutationSoon(explicitSongs = updatedQueue)
        viewModelScope.launch {
            val n = songs.size
            _toastEvents.emit(
                context.resources.getQuantityString(R.plurals.n_songs_added_to_queue, n, n),
            )
        }
        onSelectionFinished()
    }

    /**
     * Adds all selected songs to play next, preserving selection order.
     * Songs are inserted in reverse order so they play in the correct sequence.
     * Clears selection after adding.
     */
    fun addSelectedAsNext(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection,
        overrideStyle: PlayNextInsertionStyle? = null,
    ) {
        if (songs.isEmpty()) return
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "play ${songs.size} tracks next"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        addSelectedAsNext(songs, onSelectionFinished, overrideStyle)
                    } else {
                        addSongsToSpecificQueue(targetQueueId, songs, playNext = true, overrideStyle = overrideStyle)
                        onSelectionFinished()
                    }
                }
            }
            return
        }
        val effectiveStyle = overrideStyle ?: playNextMode.value.defaultInsertionStyle()
        val controller = mediaController
        val currentIdx = controller?.currentMediaItemIndex?.takeIf {
            it != C.INDEX_UNSET && it in 0 until controller.mediaItemCount
        }
        val anchorSongId = controller?.currentMediaItem?.mediaId
            ?: playbackStateHolder.stablePlayerState.value.currentSong?.id
            ?: _playerUiState.value.currentPlaybackQueue.getOrNull(currentIdx ?: -1)?.id
        val queueSize = controller?.mediaItemCount ?: _playerUiState.value.currentPlaybackQueue.size
        val remainingAfterCurrent = if (currentIdx != null) {
            (queueSize - currentIdx - 1).coerceAtLeast(0)
        } else {
            0
        }
        val decision = playNextPointerTracker.resolveInsertion(
            queueId = _playerUiState.value.currentQueueId.ifBlank { "default" },
            anchorTrackId = anchorSongId,
            remainingUpcomingCount = remainingAfterCurrent,
            addedCount = songs.size,
            style = effectiveStyle,
            currentIndex = currentIdx,
        )
        val baseInsertIndex = if (currentIdx != null) {
            (currentIdx + 1 + decision.insertOffset).coerceIn(0, queueSize)
        } else {
            queueSize
        }
        if (controller != null) {
            val mediaItems = songs.map { buildPlaybackMediaItem(it) }
            controller.addMediaItems(
                baseInsertIndex.coerceIn(0, controller.mediaItemCount),
                mediaItems,
            )
        }
        val updatedList = _playerUiState.value.currentPlaybackQueue.toMutableList()
        updatedList.addAll(baseInsertIndex.coerceIn(0, updatedList.size), songs)
        _playerUiState.update { it.copy(currentPlaybackQueue = updatedList.toPlaybackQueue()) }
        persistActiveQueueMutationSoon(explicitSongs = updatedList)
        val toastMessage = if (effectiveStyle == PlayNextInsertionStyle.SEQUENTIAL) {
            if (songs.size == 1) {
                context.getString(R.string.toast_queued_sequential_single, decision.sequentialOrdinal)
            } else {
                context.getString(R.string.toast_queued_sequential_plural, songs.size)
            }
        } else {
            context.resources.getQuantityString(R.plurals.n_songs_will_play_next, songs.size, songs.size)
        }
        sendToast(toastMessage)
        onSelectionFinished()
    }

    fun playSelectedAlbums(albums: List<Album>) {
        if (albums.isEmpty()) return
        viewModelScope.launch {
            try {
                val resolvedSelection = resolveSelectedAlbumSongs(albums)
                if (resolvedSelection.songs.isEmpty()) {
                    _toastEvents.emit(context.getString(R.string.player_no_playable_songs_in_albums))
                    return@launch
                }

                val queueName = if (resolvedSelection.albums.size == 1) {
                    resolvedSelection.albums.first().title
                } else {
                    context.getString(R.string.player_queue_name_selected_albums)
                }

                playSongs(resolvedSelection.songs, resolvedSelection.songs.first(), queueName, null)
                _isSheetVisible.value = true

                if (resolvedSelection.wasTrimmed) {
                    _toastEvents.emit(
                        context.getString(R.string.player_only_first_n_albums_queued, MAX_ALBUM_BATCH_SELECTION),
                    )
                } else {
                    _toastEvents.emit(
                        context.getString(
                            R.string.player_albums_queued_format,
                            resolvedSelection.albums.size,
                            resolvedSelection.songs.size,
                        ),
                    )
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing selected albums")
                _toastEvents.emit(context.getString(R.string.player_could_not_queue_albums))
            }
        }
    }

    fun addSelectedAlbumsAsNext(
        albums: List<Album>,
        overrideStyle: PlayNextInsertionStyle? = null,
    ) {
        if (albums.isEmpty()) return

        viewModelScope.launch {
            try {
                val resolvedSelection = resolveSelectedAlbumSongs(albums)
                if (resolvedSelection.songs.isEmpty()) {
                    _toastEvents.emit(context.getString(R.string.player_no_playable_songs_in_albums))
                    return@launch
                }

                addSelectedAsNext(resolvedSelection.songs, onSelectionFinished = {}, overrideStyle = overrideStyle)
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error adding selected albums as next")
                _toastEvents.emit(context.getString(R.string.player_could_not_add_albums_next))
            }
        }
    }

    fun addSelectedAlbumsToQueue(albums: List<Album>) {
        if (albums.isEmpty()) return

        viewModelScope.launch {
            try {
                val resolvedSelection = resolveSelectedAlbumSongs(albums)
                if (resolvedSelection.songs.isEmpty()) {
                    _toastEvents.emit(context.getString(R.string.player_no_playable_songs_in_albums))
                    return@launch
                }

                addSelectedToQueue(resolvedSelection.songs) {}
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error adding selected albums to queue")
                _toastEvents.emit(context.getString(R.string.player_could_not_add_albums_queue))
            }
        }
    }

    suspend fun getSongsForAlbums(albums: List<Album>): List<Song> {
        return resolveSelectedAlbumSongs(albums).songs
    }

    /** Resolves the selected genres to their songs, in selection order and without duplicates. */
    suspend fun getSongsForGenres(genres: List<Genre>): List<Song> {
        return withContext(dispatchers.io) {
            genres.flatMap { genre ->
                musicRepository.getMusicByGenre(genre.name).first()
            }.distinctBy { it.id }
        }
    }

    fun playSelectedGenres(genres: List<Genre>) {
        if (genres.isEmpty()) return
        viewModelScope.launch {
            try {
                val songs = getSongsForGenres(genres)
                if (songs.isNotEmpty()) {
                    playSongs(songs, songs.first(), context.getString(R.string.player_queue_name_selected_genres))
                    _isSheetVisible.value = true
                } else {
                    _toastEvents.emit(context.getString(R.string.player_no_playable_songs_in_genres))
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error playing selected genres")
                _toastEvents.emit(context.getString(R.string.player_could_not_queue_genres))
            }
        }
    }

    fun addSelectedGenresToQueue(genres: List<Genre>) {
        if (genres.isEmpty()) return
        viewModelScope.launch {
            try {
                val songs = getSongsForGenres(genres)
                if (songs.isNotEmpty()) {
                    addSelectedToQueue(songs) {}
                } else {
                    _toastEvents.emit(context.getString(R.string.player_no_playable_songs_in_genres))
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error adding selected genres to queue")
                _toastEvents.emit(context.getString(R.string.player_could_not_queue_genres))
            }
        }
    }

    fun addSelectedGenresAsNext(
        genres: List<Genre>,
        overrideStyle: PlayNextInsertionStyle? = null,
    ) {
        if (genres.isEmpty()) return
        viewModelScope.launch {
            try {
                val songs = getSongsForGenres(genres)
                if (songs.isNotEmpty()) {
                    addSelectedAsNext(songs, onSelectionFinished = {}, overrideStyle = overrideStyle)
                } else {
                    _toastEvents.emit(context.getString(R.string.player_no_playable_songs_in_genres))
                }
            } catch (e: Exception) {
                Timber.tag("PlayerViewModel").e(e, "Error adding selected genres as next")
                _toastEvents.emit(context.getString(R.string.player_could_not_queue_genres))
            }
        }
    }

    /**
     * Adds all selected songs to favorites.
     * Clears selection after liking.
     */
    fun likeSelectedSongs(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        viewModelScope.launch {
            val favIds = favoriteSongIds.value.toMutableSet()
            var likedCount = 0
            songs.forEach { song ->
                if (!favIds.contains(song.id)) {
                    setFavoriteStatusEverywhere(song.id, true)
                    favIds.add(song.id)
                    likedCount++
                }
            }
            if (likedCount > 0) {
                _toastEvents.emit(
                    context.resources.getQuantityString(R.plurals.n_songs_added_to_favorites, likedCount, likedCount),
                )
            } else {
                _toastEvents.emit(context.getString(R.string.player_all_songs_already_in_favorites))
            }
            onSelectionFinished()
        }
    }

    /**
     * Removes all selected songs from favorites.
     * Clears selection after unliking.
     */
    fun unlikeSelectedSongs(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        viewModelScope.launch {
            val favIds = favoriteSongIds.value.toMutableSet()
            var unlikedCount = 0
            songs.forEach { song ->
                if (favIds.contains(song.id)) {
                    setFavoriteStatusEverywhere(song.id, false)
                    favIds.remove(song.id)
                    unlikedCount++
                }
            }
            if (unlikedCount > 0) {
                _toastEvents.emit(
                    context.resources.getQuantityString(
                        R.plurals.n_songs_removed_from_favorites,
                        unlikedCount,
                        unlikedCount,
                    ),
                )
            } else {
                _toastEvents.emit(context.getString(R.string.player_no_songs_were_in_favorites))
            }
            onSelectionFinished()
        }
    }

    /**
     * Shares all selected songs as a ZIP file.
     * Clears selection after initiating share.
     */
    fun shareSelectedAsZip(
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        viewModelScope.launch {
            _toastEvents.emit(context.getString(R.string.player_creating_zip))

            val result = ZipShareHelper.createAndShareZip(context, songs)

            result.onSuccess {
                onSelectionFinished()
            }.onFailure { error ->
                _toastEvents.emit(
                    context.getString(R.string.player_share_zip_failed_format, error.localizedMessage ?: ""),
                )
                Timber.tag("PlayerViewModel").e(error, "Failed to share selection as zip")
            }
        }
    }

    private suspend fun resolveSelectedAlbumSongs(albums: List<Album>): ResolvedAlbumSelection {
        val albumsToProcess = albums.take(MAX_ALBUM_BATCH_SELECTION)
        val wasTrimmed = albums.size > albumsToProcess.size

        val songs = withContext(dispatchers.io) {
            buildList {
                albumsToProcess.forEach { album ->
                    val albumSongs = musicRepository.getSongsForAlbum(album.id).first()
                    if (albumSongs.isNotEmpty()) {
                        addAll(sortSongsForAlbumSelection(albumSongs))
                    }
                }
            }
        }

        return ResolvedAlbumSelection(
            albums = albumsToProcess,
            songs = songs,
            wasTrimmed = wasTrimmed
        )
    }

    /** Resolves whole albums to the currently visible songs consumed by the batch-action sheet. */
    suspend fun resolveAlbumSongsForBatchActions(albums: List<Album>): List<Song> {
        if (albums.isEmpty()) return emptyList()
        val visibleSongIds = currentLibrarySelectionSongIds()
        return withContext(dispatchers.io) {
            flattenDistinctGroups(
                groups = albums.map { album ->
                    sortSongsForAlbumSelection(musicRepository.getSongsForAlbum(album.id).first())
                        .filter { it.id in visibleSongIds }
                },
                keyOf = Song::id
            )
        }
    }

    /**
     * Resolves whole artists to songs and removes overlaps from multi-artist tracks so delete,
     * edit, queue and playlist actions are each applied once per file.
     */
    suspend fun resolveArtistSongsForBatchActions(artists: List<Artist>): List<Song> {
        if (artists.isEmpty()) return emptyList()
        val visibleSongIds = currentLibrarySelectionSongIds()
        return withContext(dispatchers.io) {
            flattenDistinctGroups(
                groups = artists.map { artist ->
                    musicRepository.getSongsForArtist(artist.id).first()
                        .filter { it.id in visibleSongIds }
                },
                keyOf = Song::id
            )
        }
    }

    private suspend fun currentLibrarySelectionSongIds(): Set<String> {
        val state = playerUiState.value
        return musicRepository.getSongIdsSorted(
            sortOption = state.currentSongSortOption,
            storageFilter = currentEffectiveLibraryStorageFilter(state),
        ).mapTo(hashSetOf()) { it.toString() }
    }

    private fun sortSongsForAlbumSelection(songs: List<Song>): List<Song> {
        return songs.sortedWith(
            compareBy<Song> { it.discNumber ?: 1 }
                .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.getDefault()) }
        )
    }

    /**
     * Deletes all selected songs from device with confirmation.
     * Shows a single confirmation dialog for all songs.
     */
    private var pendingBatchDeleteSongs: List<Song>? = null
    private var pendingBatchDeleteSkippedCount: Int = 0
    private var pendingBatchDeleteOnComplete: (() -> Unit)? = null

    fun deleteSelectedFromDevice(
        activity: Activity,
        songs: List<Song>,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            val currentSongId = playbackStateHolder.stablePlayerState.value.currentSong?.id
            val deletableSongs = songs.filter { it.id != currentSongId }

            if (deletableSongs.isEmpty()) {
                _toastEvents.emit(context.getString(R.string.player_cannot_delete_currently_playing))
                return@launch
            }

            val skippedCount = songs.size - deletableSongs.size

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val deleteRequests = withContext(dispatchers.io) {
                    deletableSongs.mapNotNull { song ->
                        com.drliki.MusicLi.utils.MediaStorePermissionHelper
                            .resolveDeleteRequestUri(
                                context = activity,
                                songId = song.id.toLongOrNull(),
                                contentUriString = song.contentUriString,
                                filePath = song.path,
                            )?.let { uri -> song to uri }
                    }
                }
                if (deleteRequests.size == deletableSongs.size) {
                    val uris = deleteRequests.map { it.second }.distinctBy { it.toString() }
                    val deleteRequest = com.drliki.MusicLi.utils.MediaStorePermissionHelper
                        .createDeleteRequest(activity, uris)
                    if (deleteRequest != null) {
                        val acceptedUriStrings = deleteRequest.acceptedUris
                            .mapTo(mutableSetOf()) { it.toString() }
                        val acceptedSongs = deleteRequests
                            .filter { (_, uri) -> uri.toString() in acceptedUriStrings }
                            .map { it.first }
                        val invalidRequestCount = deletableSongs.size - acceptedSongs.size

                        pendingBatchDeleteSongs = acceptedSongs
                        pendingBatchDeleteSkippedCount = skippedCount + invalidRequestCount
                        pendingBatchDeleteOnComplete = {
                            onSelectionFinished()
                            onComplete()
                        }
                        _deletePermissionRequest.emit(deleteRequest.intentSender)
                        return@launch
                    }
                }
            }

            val confirmed = showMultiDeleteConfirmation(activity, deletableSongs.size)
            if (!confirmed) {
                onComplete()
                return@launch
            }

            var successCount = 0
            deletableSongs.forEach { song ->
                val success = metadataEditStateHolder.deleteSong(song)
                if (success) {
                    removeFromMediaControllerQueue(song.id)
                    removeSong(song)
                    successCount++
                }
            }

            when {
                successCount == deletableSongs.size && skippedCount == 0 ->
                    _toastEvents.emit(
                        context.resources.getQuantityString(R.plurals.n_files_deleted, successCount, successCount),
                    )
                successCount == deletableSongs.size && skippedCount > 0 ->
                    _toastEvents.emit(
                        context.getString(
                            R.string.player_batch_delete_files_deleted_skipped_format,
                            successCount,
                            skippedCount,
                        ),
                    )
                successCount > 0 ->
                    _toastEvents.emit(
                        context.getString(
                            R.string.player_batch_delete_partial_format,
                            successCount,
                            deletableSongs.size,
                        ),
                    )
                else ->
                    _toastEvents.emit(context.getString(R.string.player_delete_files_failed))
            }

            onSelectionFinished()
            onComplete()
        }
    }

    private suspend fun showMultiDeleteConfirmation(activity: Activity, count: Int): Boolean {
        return withContext(Dispatchers.Main) {
            try {
                if (activity.isFinishing || activity.isDestroyed) {
                    return@withContext false
                }

                val userChoice = CompletableDeferred<Boolean>()

                val dialog = MaterialAlertDialogBuilder(activity)
                    .setTitle(
                        context.resources.getQuantityString(
                            R.plurals.delete_songs_confirmation_title,
                            count,
                            count,
                        ),
                    )
                    .setMessage(context.getString(R.string.delete_songs_permanent_message))
                    .setPositiveButton(context.getString(R.string.delete_action)) { _, _ ->
                        userChoice.complete(true)
                    }
                    .setNegativeButton(context.getString(R.string.cancel)) { _, _ ->
                        userChoice.complete(false)
                    }
                    .setOnCancelListener {
                        userChoice.complete(false)
                    }
                    .setCancelable(true)
                    .create()

                dialog.show()
                userChoice.await()
            } catch (e: Exception) {
                false
            }
        }
    }

    fun deleteFromDevice(activity: Activity, song: Song, onResult: (Boolean) -> Unit = {}){
        viewModelScope.launch {
            if (playbackStateHolder.stablePlayerState.value.currentSong?.id == song.id) {
                _toastEvents.emit(context.getString(R.string.player_cannot_delete_currently_playing))
                onResult(false)
                return@launch
            }

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val intentSender = withContext(dispatchers.io) {
                    com.drliki.MusicLi.utils.MediaStorePermissionHelper
                        .resolveDeleteRequestUri(
                            context = activity,
                            songId = song.id.toLongOrNull(),
                            contentUriString = song.contentUriString,
                            filePath = song.path,
                        )?.let { uri ->
                            com.drliki.MusicLi.utils.MediaStorePermissionHelper
                                .createDeleteRequestIntentSender(activity, listOf(uri))
                        }
                }
                if (intentSender != null) {
                    pendingDeleteSong = song
                    pendingDeleteCallback = onResult
                    _deletePermissionRequest.emit(intentSender)
                    return@launch
                }
            }

            val userConfirmed = songRemovalStateHolder.showDeleteConfirmation(activity, song)
            if (!userConfirmed) {
                onResult(false)
                return@launch
            }

            val success = songRemovalStateHolder.deleteSongFile(song)
            if (success) {
                _toastEvents.emit(context.getString(R.string.player_file_deleted))
                removeFromMediaControllerQueue(song.id)
                removeSong(song)
                onResult(true)
            } else {
                _toastEvents.emit(context.getString(R.string.player_delete_file_not_found))
                onResult(false)
            }
        }
    }

    /** Called from the UI after the user approves or denies the MediaStore delete request. */
    fun onDeletePermissionResult(granted: Boolean) {
        val batchSongs = pendingBatchDeleteSongs
        if (batchSongs != null) {
            val skippedCount = pendingBatchDeleteSkippedCount
            val onComplete = pendingBatchDeleteOnComplete
            pendingBatchDeleteSongs = null
            pendingBatchDeleteSkippedCount = 0
            pendingBatchDeleteOnComplete = null
            viewModelScope.launch {
                if (granted) {
                    batchSongs.forEach { song ->
                        removeFromMediaControllerQueue(song.id)
                        removeSong(song)
                    }
                    val count = batchSongs.size
                    if (skippedCount > 0) {
                        _toastEvents.emit(
                            context.getString(
                                R.string.player_batch_delete_files_deleted_skipped_format,
                                count,
                                skippedCount,
                            ),
                        )
                    } else {
                        _toastEvents.emit(
                            context.resources.getQuantityString(R.plurals.n_files_deleted, count, count),
                        )
                    }
                } else {
                    _toastEvents.emit(context.getString(R.string.player_deletion_cancelled))
                }
                onComplete?.invoke()
            }
            return
        }

        val song = pendingDeleteSong ?: return
        val callback = pendingDeleteCallback
        pendingDeleteSong = null
        pendingDeleteCallback = null
        viewModelScope.launch {
            if (granted) {
                _toastEvents.emit(context.getString(R.string.player_file_deleted))
                removeFromMediaControllerQueue(song.id)
                removeSong(song)
                callback?.invoke(true)
            } else {
                callback?.invoke(false)
            }
        }
    }

    suspend fun removeSong(song: Song) {
        toggleFavoriteSpecificSong(song, true)
        playbackStateHolder.setCurrentPosition(0L)
        _playerUiState.update { currentState ->
            currentState.copy(
                currentPlaybackQueue = currentState.currentPlaybackQueue.removeSongById(song.id),
                currentQueueSourceName = ""
            )
        }
        _isSheetVisible.value = false
        songRemovalStateHolder.removeSongFromLibrary(song)
    }

    private fun removeFromMediaControllerQueue(songId: String) {
        val controller = mediaController ?: return

        try {
            val timeline = controller.currentTimeline
            val mediaItemCount = timeline.windowCount

            for (i in 0 until mediaItemCount) {
                val window = timeline.getWindow(i, Timeline.Window())
                if (window.mediaItem.mediaId == songId) {
                    controller.removeMediaItem(i)
                    break
                }
            }
        } catch (e: Exception) {
            Timber.tag("MediaController").e("Error removing from queue: ${e.message}")
        }
    }

    /**
     * Signal from the player sheet whether the slider-bearing UI is currently
     * rendered. Drives the position-ticker's resolution (250 ms vs 1 s).
     */
    fun setSliderUiMounted(mounted: Boolean) {
        playbackStateHolder.setSliderUiMounted(mounted)
    }

    fun playPause() {
        val castSession = castStateHolder.castSession.value
        val remoteMediaClient = castSession?.remoteMediaClient
        if (castSession != null && remoteMediaClient != null) {
            val isRemotePlaying = remoteMediaClient.isPlaying ||
                playbackStateHolder.stablePlayerState.value.playWhenReady
            val hasRemoteItems = remoteMediaClient.mediaQueue.itemCount > 0 ||
                (remoteMediaClient.mediaStatus?.queueItems?.isNotEmpty() == true) ||
                castTransferStateHolder.lastRemoteQueue.isNotEmpty()
            val localQueue = _playerUiState.value.currentPlaybackQueue.toList()
            val startSong = playbackStateHolder.stablePlayerState.value.currentSong ?: localQueue.firstOrNull()
            if (!isRemotePlaying && !hasRemoteItems && localQueue.isNotEmpty() && startSong != null) {
                viewModelScope.launch {
                    internalPlaySongs(localQueue, startSong, _playerUiState.value.currentQueueSourceName)
                }
            } else {
                playbackStateHolder.playPause()
            }
            return
        }

        val controller = mediaController
        if (controller == null || !controller.isConnected) {
            playbackStateHolder.playPause()
            return
        }

        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.currentMediaItem == null) {
                val currentQueue = _playerUiState.value.currentPlaybackQueue
                val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
                when {
                    currentQueue.isNotEmpty() && currentSong != null -> {
                        viewModelScope.launch {
                            transitionSchedulerJob?.cancel()
                            internalPlaySongs(
                                currentQueue.toList(),
                                currentSong,
                                _playerUiState.value.currentQueueSourceName
                            )
                        }
                    }
                    currentSong != null -> loadAndPlaySong(currentSong)
                    else -> {
                        viewModelScope.launch {
                            val fallbackSong = musicRepository.getFirstPlayableSong()
                            if (fallbackSong != null) {
                                loadAndPlaySong(fallbackSong)
                            } else {
                                controller.play()
                            }
                        }
                    }
                }
            } else {
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                }
                controller.play()
            }
        }
    }

    fun seekTo(position: Long) {
        playbackStateHolder.seekTo(position)
    }

    fun nextSong() {
        AdvancedPerformanceDiagnostics.recordEventIfEnabled(
            type = AdvancedPerformanceDiagnostics.EventTypes.PLAYBACK,
            name = "next_requested",
        )
        playbackStateHolder.nextSong()
    }

    fun previousSong() {
        AdvancedPerformanceDiagnostics.recordEventIfEnabled(
            type = AdvancedPerformanceDiagnostics.EventTypes.PLAYBACK,
            name = "previous_requested",
        )
        playbackStateHolder.previousSong()
    }

    /**
     * Whether [previousSong] at [positionMs] restarts the current track under the "Previous
     * button" preference, ignoring queue bounds. Read at event time, so it adds no UI state.
     */
    fun previousButtonRestartsAt(positionMs: Long): Boolean =
        playbackStateHolder.currentPreviousButtonBehavior().restartsAtPosition(positionMs)

    /** Steps back to the previous track even past the restart threshold of [previousSong]. */
    fun forcePreviousSong() {
        AdvancedPerformanceDiagnostics.recordEventIfEnabled(
            type = AdvancedPerformanceDiagnostics.EventTypes.PLAYBACK,
            name = "previous_requested",
        )
        playbackStateHolder.forcePreviousSong()
    }

    private fun startProgressUpdates() {
        playbackStateHolder.startProgressUpdates()
    }

    private fun stopProgressUpdates() {
        playbackStateHolder.stopProgressUpdates()
    }

    fun observeSongs(songIds: List<String>): Flow<List<Song>> {
        return musicRepository.getSongsByIds(songIds)
    }

    fun searchSongs(query: String): Flow<List<Song>> {
        return musicRepository.searchSongs(query)
    }

    suspend fun getSongs(songIds: List<String>) : List<Song>{
        return musicRepository.getSongsByIds(songIds).first()
    }

    fun sortSongs(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortSongs(sortOption, persist)
    }

    fun sortAlbums(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortAlbums(sortOption, persist)
    }

    fun sortArtists(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortArtists(sortOption, persist)
    }

    fun sortFavoriteSongs(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortFavoriteSongs(sortOption, persist)
    }

    fun sortFolders(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortFolders(sortOption, persist)
    }

    fun sortFolderSongs(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortFolderSongs(sortOption, persist)
    }

    fun sortGenres(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortGenres(sortOption, persist)
    }

    fun sortYears(sortOption: SortOption, persist: Boolean = true) {
        libraryStateHolder.sortYears(sortOption, persist)
    }

    fun setFoldersPlaylistView(isPlaylistView: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFoldersPlaylistView(isPlaylistView)
            folderNavigationStateHolder.setFoldersPlaylistViewState(
                isPlaylistView = isPlaylistView,
                updateUiState = { mutation -> _playerUiState.update(mutation) }
            )
        }
    }

    fun setFoldersSource(source: FolderSource) {
        if (!ENABLE_FOLDERS_SOURCE_SWITCHING) return
        viewModelScope.launch {
            userPreferencesRepository.setFoldersSource(source)
        }
    }

    fun navigateToFolder(path: String) {
        folderNavigationStateHolder.navigateToFolder(
            path = path,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            cachedSongsById = { libraryStateHolder.allSongsById.value },
            onFolderChanged = { folderPath ->
                folderNavigationStateHolder.hydrateCurrentFolderSongsIfNeeded(
                    scope = viewModelScope,
                    folderPath = folderPath,
                    getUiState = { _playerUiState.value },
                    updateUiState = { mutation -> _playerUiState.update(mutation) },
                    requiresHydration = { song -> song.requiresHydration() },
                    hydrateSongs = { songs -> hydrateSongsIfNeeded(songs) }
                )
            }
        )
    }

    fun navigateBackFolder() {
        folderNavigationStateHolder.navigateBackFolder(
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            cachedSongsById = { libraryStateHolder.allSongsById.value },
            onFolderChanged = { folderPath ->
                folderNavigationStateHolder.hydrateCurrentFolderSongsIfNeeded(
                    scope = viewModelScope,
                    folderPath = folderPath,
                    getUiState = { _playerUiState.value },
                    updateUiState = { mutation -> _playerUiState.update(mutation) },
                    requiresHydration = { song -> song.requiresHydration() },
                    hydrateSongs = { songs -> hydrateSongsIfNeeded(songs) }
                )
            }
        )
    }

    fun setAlbumsListView(isList: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumsListView(isList)
        }
    }

    fun setPlaylistsGridView(isGrid: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPlaylistsGridView(isGrid)
        }
    }

    fun updateSearchFilter(filterType: SearchFilterType) {
        searchStateHolder.updateSearchFilter(filterType)
    }

    fun loadSearchHistory(limit: Int = 15) {
        searchStateHolder.loadSearchHistory(limit)
    }

    fun onSearchQuerySubmitted(query: String) {
        searchStateHolder.onSearchQuerySubmitted(query)
    }

    fun performSearch(query: String) {
        searchStateHolder.performSearch(query)
    }

    fun deleteSearchHistoryItem(query: String) {
        searchStateHolder.deleteSearchHistoryItem(query)
    }

    fun clearSearchHistory() {
        searchStateHolder.clearSearchHistory()
    }

    fun clearQueueExceptCurrent() {
        if (_playerUiState.value.currentQueueIsLocked) {
            val activeId = _playerUiState.value.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "clear the queue"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        clearQueueExceptCurrent()
                    } else {
                        clearAnyQueue(targetQueueId)
                    }
                }
            }
            return
        }
        val controller = mediaController ?: return
        val activeSong = playbackStateHolder.stablePlayerState.value.currentSong
        if (dualPlayerEngine.isUsingWindowedQueue()) {
            val currentItem = controller.currentMediaItem
            val pos = controller.currentPosition.coerceAtLeast(0L)
            val wasPlaying = controller.isPlaying || controller.playWhenReady
            if (currentItem != null) {
                controller.setMediaItems(listOf(currentItem), 0, pos)
                controller.prepare()
                if (wasPlaying) controller.play()
            }
            val single = listOfNotNull(activeSong)
            _playerUiState.update { it.copy(currentPlaybackQueue = single.toPlaybackQueue()) }
            playNextPointerTracker.resetQueue(_playerUiState.value.currentQueueId.ifBlank { "default" })
            persistActiveQueueMutationSoon(explicitSongs = single, explicitIndex = 0)
            return
        }
        val currentSongIndex = controller.currentMediaItemIndex
        if (currentSongIndex == C.INDEX_UNSET) return
        val totalCount = controller.mediaItemCount
        if (totalCount <= 1) return

        if (currentSongIndex + 1 < totalCount) {
            controller.removeMediaItems(currentSongIndex + 1, totalCount)
        }

        if (currentSongIndex > 0) {
            controller.removeMediaItems(0, currentSongIndex)
        }
        val keptSong = _playerUiState.value.currentPlaybackQueue.getOrNull(currentSongIndex) ?: activeSong
        val single = listOfNotNull(keptSong)
        _playerUiState.update { it.copy(currentPlaybackQueue = single.toPlaybackQueue()) }
        playNextPointerTracker.resetQueue(_playerUiState.value.currentQueueId.ifBlank { "default" })
        persistActiveQueueMutationSoon(explicitSongs = single, explicitIndex = 0)
    }

    // --- MULTI-QUEUE MANAGEMENT & RESUME OPERATIONS ---

    private val _openQueuesScreenEvents = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openQueuesScreenEvents: kotlinx.coroutines.flow.SharedFlow<Unit> = _openQueuesScreenEvents

    fun openQueueSwitcher() = multiQueueCoordinator.openQueueSwitcher()

    fun openSavedQueuesOrSwitcher() {
        if (queuesNavigationMode.value == com.drliki.MusicLi.data.model.QueuesNavigationMode.DEDICATED_SCREEN) {
            multiQueueCoordinator.closeQueueSwitcher()
            collapsePlayerSheet()
            _openQueuesScreenEvents.tryEmit(Unit)
        } else {
            multiQueueCoordinator.openQueueSwitcher()
        }
    }

    fun dismissQueueSwitcher() = multiQueueCoordinator.closeQueueSwitcher()
    fun peekQueue(queueId: String) = multiQueueCoordinator.startPeekingQueue(queueId)
    fun closePeekQueue() = multiQueueCoordinator.stopPeekingQueue()

    fun openNewQueueDialog(
        defaultTitle: String = "",
        initialSongs: List<Song> = emptyList(),
        playImmediately: Boolean = false,
    ) = multiQueueCoordinator.openNewQueueDialog(defaultTitle, initialSongs, playImmediately)

    fun dismissNewQueueDialog() = multiQueueCoordinator.dismissNewQueueDialog()

    fun requestAddSongsToAnotherQueue(
        songs: List<Song>,
        playNext: Boolean = false,
        titleHint: String? = null,
    ) = multiQueueCoordinator.requestAddSongsToAnotherQueue(songs, playNext, titleHint)

    fun requestMoveOrCopySong(
        sourceQueueId: String,
        songIndex: Int,
        songTitle: String,
        removeFromSource: Boolean,
    ) = multiQueueCoordinator.requestMoveOrCopySong(sourceQueueId, songIndex, songTitle, removeFromSource)

    fun requestMergeQueue(sourceQueueId: String, sourceTitle: String) =
        multiQueueCoordinator.requestMergeQueue(sourceQueueId, sourceTitle)

    fun requestMoreQueueOptions(
        songs: List<Song>,
        titleHint: String? = null,
        sourceQueueId: String? = null,
        sourceQueueTitle: String? = null,
        songIndices: List<Int> = emptyList(),
        sourceTrackCount: Int = 0,
        playNext: Boolean = false,
    ) = multiQueueCoordinator.requestMoreQueueOptions(
        songs = songs,
        titleHint = titleHint,
        sourceQueueId = sourceQueueId,
        sourceQueueTitle = sourceQueueTitle,
        songIndices = songIndices,
        sourceTrackCount = sourceTrackCount,
        playNext = playNext,
    )

    fun dismissTargetQueuePicker() = multiQueueCoordinator.dismissTargetQueuePicker()

    fun openSplitQueueDialog(
        sourceQueueId: String,
        sourceTitle: String,
        splitIndex: Int,
        includeSplitTrack: Boolean = true,
        defaultTitle: String = "",
    ) = multiQueueCoordinator.openSplitQueueDialog(
        sourceQueueId = sourceQueueId,
        sourceTitle = sourceTitle,
        splitIndex = splitIndex,
        includeSplitTrack = includeSplitTrack,
        defaultTitle = defaultTitle,
    )

    fun dismissSplitQueueDialog() = multiQueueCoordinator.dismissSplitQueueDialog()
    fun dismissUnpinEvictConfirm() = multiQueueCoordinator.dismissUnpinEvictConfirm()

    private var nonActiveQueueUndoJob: Job? = null

    private suspend fun resolveLatestContextSongsForLiveSync(detail: PlaybackQueueDetail): List<Song>? {
        return when (detail.summary.sourceType) {
            QueueSourceType.FOLDER -> {
                val rawRef = detail.summary.contextRef ?: return null
                val targetPath = rawRef.substringAfter(':').takeIf { it.isNotBlank() } ?: return null
                val normalizedTarget = QueueKey.normalizeFolderPath(targetPath)
                val folders = withContext(dispatchers.io) { musicRepository.getMusicFolders().first() }
                val stack = ArrayDeque(folders)
                while (stack.isNotEmpty()) {
                    val folder = stack.removeFirst()
                    if (QueueKey.normalizeFolderPath(folder.path) == normalizedTarget) {
                        return folder.songs
                    }
                    folder.subFolders.forEach(stack::addLast)
                }
                null
            }
            QueueSourceType.PLAYLIST -> {
                val pid = detail.summary.playlistId ?: return null
                musicRepository.resolvePlaylistSongsForQueue(pid)
            }
            else -> null
        }
    }

    fun resumeQueue(
        queueId: String,
        latestContextSongs: List<Song>? = null,
        startIndexOverride: Int? = null,
        positionMsOverride: Long? = null,
        expandSheet: Boolean = false,
        forceReloadIfActive: Boolean = false,
    ) {
        if (!forceReloadIfActive &&
            startIndexOverride == null &&
            positionMsOverride == null &&
            queueId == _playerUiState.value.currentQueueId &&
            (mediaController?.mediaItemCount ?: 0) > 0 &&
            playbackStateHolder.stablePlayerState.value.currentSong != null
        ) {
            multiQueueCoordinator.closeQueueSwitcher()
            if (multiQueueCoordinator.peekedQueueId.value == queueId) {
                multiQueueCoordinator.stopPeekingQueue()
            }
            _isSheetVisible.value = true
            expandPlayerSheet()
            return
        }
        cancelPendingFullQueuePlayback()
        cancelPendingDirectPlayback()
        viewModelScope.launch {
            val repo = multiQueueCoordinator.multiQueueRepository
            if (_playerUiState.value.currentQueueId != queueId) {
                snapshotOutgoingActiveQueueNow()
            }
            val initialDetail = repo.getQueueDetail(queueId) ?: run {
                sendToast("Queue not found")
                return@launch
            }
            val effectiveContextSongs = latestContextSongs
                ?: if (initialDetail.summary.syncMode == QueueSyncMode.LIVE_SYNC) {
                    resolveLatestContextSongsForLiveSync(initialDetail)
                } else {
                    null
                }
            val detail = if (effectiveContextSongs != null) {
                repo.reconcileLiveSyncIfEnabled(queueId, effectiveContextSongs) ?: initialDetail
            } else {
                initialDetail
            }

            if (detail.songs.isEmpty()) {
                sendToast("Queue is empty")
                return@launch
            }

            val targetIndex = (startIndexOverride ?: detail.summary.safeCurrentIndex)
                .coerceIn(0, detail.songs.lastIndex)
            val targetPosition = (positionMsOverride ?: detail.summary.currentPositionMs).coerceAtLeast(0L)
            val refreshedSongs = multiQueueCoordinator.refreshExploreStreamsNearCursor(detail.songs, targetIndex)
            val targetSong = refreshedSongs[targetIndex]

            queueStateHolder.setOriginalQueueOrder(
                detail.originalSongs.ifEmpty { refreshedSongs },
                detail.originalPlaylistIds.ifEmpty { List(refreshedSongs.size) { detail.summary.playlistId } }
            )
            playbackStateHolder.updateStablePlayerState {
                it.copy(
                    isShuffleEnabled = detail.summary.isShuffleEnabled,
                    repeatMode = detail.summary.repeatMode,
                )
            }
            syncShuffleStateWithSession(detail.summary.isShuffleEnabled)

            val descriptor = QueueContextDescriptor(
                queueId = detail.summary.queueId,
                title = detail.summary.title,
                sourceType = detail.summary.sourceType,
                contextRef = detail.summary.contextRef,
                playlistId = detail.summary.playlistId,
                defaultSyncMode = detail.summary.syncMode,
            )
            internalPlaySongs(
                songsToPlay = refreshedSongs,
                startSong = targetSong,
                queueName = detail.summary.title,
                playlistId = detail.summary.playlistId,
                queueDescriptor = descriptor,
                explicitStartIndex = targetIndex,
                startPositionMs = targetPosition,
                repeatModeOverride = detail.summary.repeatMode,
            )
            multiQueueCoordinator.closeQueueSwitcher()
            if (multiQueueCoordinator.peekedQueueId.value == queueId) {
                multiQueueCoordinator.stopPeekingQueue()
            }
            if (expandSheet) {
                _isSheetVisible.value = true
                expandPlayerSheet()
            }
        }
    }

    fun playFromPeekedQueue(song: Song, index: Int) {
        val peeked = peekedQueueDetail.value ?: return
        if (peeked.summary.isLocked && index != peeked.summary.safeCurrentIndex) {
            multiQueueCoordinator.showLockPrompt(
                queueId = peeked.summary.queueId,
                queueTitle = peeked.summary.title,
                actionLabel = "play \"${song.title}\"",
                action = LockedQueueBlockedAction.MutateQueue(
                    queueId = peeked.summary.queueId,
                    label = "play from track ${index + 1}",
                ) { targetQueueId ->
                    resumeQueue(
                        queueId = targetQueueId,
                        startIndexOverride = index,
                        positionMsOverride = 0L,
                        forceReloadIfActive = true,
                    )
                }
            )
            return
        }
        resumeQueue(
            queueId = peeked.summary.queueId,
            startIndexOverride = index,
            positionMsOverride = 0L,
            forceReloadIfActive = true,
        )
    }

    fun playExploreSearchSong(song: Song) {
        viewModelScope.launch {
            val repo = multiQueueCoordinator.multiQueueRepository
            val exploreSummary = repo.getQueueSummary(QueueKey.explore())
            val hasExistingExplore = exploreSummary != null && exploreSummary.trackCount > 0
            val behavior = multiQueueCoordinator.getExploreSearchBehavior()
            if (!hasExistingExplore || behavior == ExploreSearchTapBehavior.REPLACE) {
                playSongs(
                    songsToPlay = listOf(song),
                    startSong = song,
                    queueName = "Explore",
                    queueDescriptor = QueueKey.exploreDescriptor("Explore"),
                )
                return@launch
            }
            when (behavior) {
                ExploreSearchTapBehavior.ASK -> multiQueueCoordinator.promptExploreSearchTap(song)
                ExploreSearchTapBehavior.PLAY_NEXT -> addSongsToSpecificQueue(QueueKey.explore(), listOf(song), playNext = true)
                ExploreSearchTapBehavior.ADD_TO_END -> addSongsToSpecificQueue(QueueKey.explore(), listOf(song), playNext = false)
                ExploreSearchTapBehavior.REPLACE -> Unit
            }
        }
    }

    fun resolveExploreSearchPrompt(
        chosenAction: ExploreSearchTapBehavior?,
        playInNewQueue: Boolean = false,
        rememberChoice: Boolean = false,
    ) {
        val song = multiQueueCoordinator.exploreSearchTapSong.value ?: return
        multiQueueCoordinator.dismissExploreSearchTapPrompt()
        viewModelScope.launch {
            if (rememberChoice && chosenAction != null && !playInNewQueue) {
                multiQueueCoordinator.setExploreSearchBehavior(chosenAction)
            }
            if (playInNewQueue) {
                createCustomQueue(
                    title = song.title,
                    initialSongs = listOf(song),
                    playImmediately = true,
                )
                return@launch
            }
            when (chosenAction ?: ExploreSearchTapBehavior.REPLACE) {
                ExploreSearchTapBehavior.REPLACE -> playSongs(
                    songsToPlay = listOf(song),
                    startSong = song,
                    queueName = "Explore",
                    queueDescriptor = QueueKey.exploreDescriptor("Explore"),
                )
                ExploreSearchTapBehavior.PLAY_NEXT -> addSongsToSpecificQueue(QueueKey.explore(), listOf(song), playNext = true)
                ExploreSearchTapBehavior.ADD_TO_END -> addSongsToSpecificQueue(QueueKey.explore(), listOf(song), playNext = false)
                ExploreSearchTapBehavior.ASK -> Unit
            }
        }
    }

    fun dismissExploreSearchPrompt() = multiQueueCoordinator.dismissExploreSearchTapPrompt()

    fun createCustomQueue(
        title: String,
        initialSongs: List<Song> = emptyList(),
        playImmediately: Boolean = false,
    ) {
        viewModelScope.launch {
            val summary = multiQueueCoordinator.multiQueueRepository.createCustomQueue(
                title = title,
                initialSongs = initialSongs,
                isPinned = true,
                markActive = false,
            )
            multiQueueCoordinator.dismissNewQueueDialog()
            if (playImmediately && initialSongs.isNotEmpty()) {
                resumeQueue(summary.queueId, startIndexOverride = 0, positionMsOverride = 0L)
            } else {
                sendToast("Created queue \"${summary.title}\"")
            }
        }
    }

    fun duplicateQueue(queueId: String) {
        viewModelScope.launch {
            val copy = multiQueueCoordinator.multiQueueRepository.duplicateQueue(queueId)
            if (copy != null) {
                sendToast("Duplicated as \"${copy.title}\"")
            }
        }
    }

    fun togglePinQueue(queueId: String) {
        viewModelScope.launch {
            val repo = multiQueueCoordinator.multiQueueRepository
            val summary = repo.getQueueSummary(queueId) ?: return@launch
            if (summary.isPinned && repo.wouldUnpinEvict(queueId)) {
                multiQueueCoordinator.requestUnpinEvictConfirm(queueId, summary.title)
                return@launch
            }
            repo.togglePin(queueId)
        }
    }

    fun confirmUnpinQueue(queueId: String) {
        multiQueueCoordinator.dismissUnpinEvictConfirm()
        viewModelScope.launch {
            val repo = multiQueueCoordinator.multiQueueRepository
            val summary = repo.getQueueSummary(queueId) ?: return@launch
            if (summary.isPinned) {
                repo.togglePin(queueId)
            }
        }
    }

    fun toggleLockQueue(queueId: String) {
        viewModelScope.launch {
            multiQueueCoordinator.multiQueueRepository.toggleLock(queueId)
        }
    }

    fun renameQueue(queueId: String, newTitle: String) {
        viewModelScope.launch {
            multiQueueCoordinator.multiQueueRepository.renameQueue(queueId, newTitle)
        }
    }

    fun deleteQueue(queueId: String) {
        viewModelScope.launch {
            if (multiQueueCoordinator.peekedQueueId.value == queueId) {
                multiQueueCoordinator.stopPeekingQueue()
            }
            if (queueId == _playerUiState.value.currentQueueId) {
                mediaController?.let { controller ->
                    controller.stop()
                    controller.clearMediaItems()
                    controller.sendCustomCommand(
                        SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_CLEAR_ACTIVE_QUEUE, Bundle.EMPTY),
                        Bundle.EMPTY,
                    )
                }
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentSong = null,
                        isPlaying = false,
                        playWhenReady = false,
                        totalDuration = 0L,
                        currentMediaItemIndex = 0,
                    )
                }
                playbackStateHolder.setCurrentPosition(0L)
                _isSheetVisible.value = false
                _playerUiState.update {
                    it.copy(
                        currentQueueId = "",
                        currentQueueSourceName = "",
                        currentQueueIsPinned = false,
                        currentQueueIsLocked = false,
                        currentQueuePlaybackSpeed = null,
                        currentPlaybackQueue = persistentListOf(),
                    )
                }
            }
            multiQueueCoordinator.multiQueueRepository.deleteQueue(queueId)
        }
    }

    fun setQueueSyncMode(queueId: String, syncMode: QueueSyncMode) {
        viewModelScope.launch {
            multiQueueCoordinator.setSyncMode(queueId, syncMode)
        }
    }

    fun setQueueFinishAction(
        queueId: String,
        finishAction: QueueFinishAction,
        chainTargetQueueId: String? = null,
    ) {
        viewModelScope.launch {
            multiQueueCoordinator.setFinishAction(queueId, finishAction, chainTargetQueueId)
        }
    }

    fun setQueuePlaybackSpeed(
        queueId: String,
        speed: Float?,
        applyGlobally: Boolean = false,
    ) {
        viewModelScope.launch {
            if (applyGlobally) {
                speed?.let { userPreferencesRepository.setPlaybackSpeed(it) }
                multiQueueCoordinator.setPlaybackSpeed(queueId, null)
            } else {
                multiQueueCoordinator.setPlaybackSpeed(queueId, speed)
            }
        }
    }

    fun splitQueueFromTrack(
        sourceQueueId: String,
        splitIndex: Int,
        includeSplitTrack: Boolean = true,
        newTitle: String? = null,
        removeFromSource: Boolean = true,
        bypassLock: Boolean = false,
    ) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.splitQueueAt(
                sourceQueueId = sourceQueueId,
                splitIndex = splitIndex,
                includeSplitTrack = includeSplitTrack,
                newTitle = newTitle,
                removeFromSource = removeFromSource,
                bypassLock = bypassLock,
            )
            when (outcome) {
                is MultiQueueRepository.SplitQueueOutcome.Success -> {
                    multiQueueCoordinator.dismissSplitQueueDialog()
                    if (removeFromSource && sourceQueueId == _playerUiState.value.currentQueueId) {
                        applyDetailToActivePlayerWithoutRestart(outcome.sourceDetail)
                    }
                    sendToast("Created queue \"${outcome.createdSummary.title}\" (${outcome.createdSummary.trackCount})")
                }
                is MultiQueueRepository.SplitQueueOutcome.Locked -> {
                    multiQueueCoordinator.dismissSplitQueueDialog()
                    multiQueueCoordinator.showLockPrompt(
                        queueId = outcome.queueId,
                        queueTitle = outcome.queueTitle,
                        actionLabel = "split queue",
                        action = LockedQueueBlockedAction.MutateQueue(
                            queueId = outcome.queueId,
                            label = "split queue",
                        ) { targetQueueId ->
                            splitQueueFromTrack(
                                sourceQueueId = targetQueueId,
                                splitIndex = splitIndex,
                                includeSplitTrack = includeSplitTrack,
                                newTitle = newTitle,
                                removeFromSource = targetQueueId == outcome.queueId && removeFromSource,
                                bypassLock = true,
                            )
                        }
                    )
                }
                MultiQueueRepository.SplitQueueOutcome.EmptySplit -> {
                    multiQueueCoordinator.dismissSplitQueueDialog()
                    sendToast("No remaining tracks to split")
                }
                MultiQueueRepository.SplitQueueOutcome.NotFound -> {
                    multiQueueCoordinator.dismissSplitQueueDialog()
                }
            }
        }
    }

    fun reorderAnyQueueItem(queueId: String, fromIndex: Int, toIndex: Int) {
        if (queueId == _playerUiState.value.currentQueueId) {
            reorderQueueItem(fromIndex, toIndex)
            return
        }
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.multiQueueRepository.mutateQueueSongs(queueId) { detail ->
                val list = detail.songs.toMutableList()
                if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                    return@mutateQueueSongs MultiQueueRepository.QueueMutationPlan(
                        activeSongs = detail.songs,
                        originalSongs = detail.originalSongs,
                        originalPlaylistIds = detail.originalPlaylistIds,
                        currentIndex = detail.summary.safeCurrentIndex,
                        currentPositionMs = detail.summary.currentPositionMs,
                    )
                }
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
                val updatedCursor = moveQueueIndex(detail.summary.safeCurrentIndex, fromIndex, toIndex)
                MultiQueueRepository.QueueMutationPlan(
                    activeSongs = list,
                    originalSongs = list,
                    originalPlaylistIds = List(list.size) { detail.summary.playlistId },
                    currentIndex = updatedCursor,
                    currentPositionMs = detail.summary.currentPositionMs,
                )
            }
            if (outcome is MultiQueueRepository.MutationOutcome.Locked) {
                multiQueueCoordinator.showLockPrompt(
                    queueId = outcome.queueId,
                    queueTitle = outcome.queueTitle,
                    actionLabel = "reorder tracks",
                    action = LockedQueueBlockedAction.MutateQueue(
                        queueId = outcome.queueId,
                        label = "reorder tracks",
                    ) { targetQueueId ->
                        reorderAnyQueueItem(targetQueueId, fromIndex, toIndex)
                    }
                )
            }
        }
    }

    fun removeSongFromAnyQueue(queueId: String, songId: String, index: Int? = null) {
        if (queueId == _playerUiState.value.currentQueueId) {
            removeSongFromQueue(songId, index ?: -1)
            return
        }
        viewModelScope.launch {
            var removedSongForUndo: Song? = null
            var removedIndexForUndo = -1
            val outcome = multiQueueCoordinator.multiQueueRepository.mutateQueueSongs(queueId) { detail ->
                val targetIndex = index?.takeIf { it in detail.songs.indices && detail.songs[it].id == songId }
                    ?: detail.songs.indexOfFirst { it.id == songId }
                if (targetIndex < 0) {
                    return@mutateQueueSongs MultiQueueRepository.QueueMutationPlan(
                        activeSongs = detail.songs,
                        originalSongs = detail.originalSongs,
                        originalPlaylistIds = detail.originalPlaylistIds,
                        currentIndex = detail.summary.safeCurrentIndex,
                        currentPositionMs = detail.summary.currentPositionMs,
                    )
                }
                val mutable = detail.songs.toMutableList()
                removedSongForUndo = mutable.removeAt(targetIndex)
                removedIndexForUndo = targetIndex
                val oldCursor = detail.summary.safeCurrentIndex
                val newCursor = when {
                    mutable.isEmpty() -> 0
                    targetIndex < oldCursor -> (oldCursor - 1).coerceAtLeast(0)
                    targetIndex == oldCursor -> oldCursor.coerceAtMost(mutable.lastIndex)
                    else -> oldCursor
                }
                MultiQueueRepository.QueueMutationPlan(
                    activeSongs = mutable,
                    originalSongs = mutable,
                    originalPlaylistIds = List(mutable.size) { detail.summary.playlistId },
                    currentIndex = newCursor,
                    currentPositionMs = if (targetIndex == oldCursor) 0L else detail.summary.currentPositionMs,
                )
            }
            when (outcome) {
                is MultiQueueRepository.MutationOutcome.Success -> {
                    val undoSong = removedSongForUndo
                    if (undoSong != null && removedIndexForUndo >= 0) {
                        _playerUiState.update {
                            it.copy(
                                showQueueItemUndoBar = true,
                                lastRemovedQueueSong = undoSong,
                                lastRemovedQueueIndex = removedIndexForUndo,
                                lastRemovedQueueId = queueId,
                            )
                        }
                        nonActiveQueueUndoJob?.cancel()
                        nonActiveQueueUndoJob = viewModelScope.launch {
                            delay(4000L)
                            if (_playerUiState.value.showQueueItemUndoBar &&
                                _playerUiState.value.lastRemovedQueueId == queueId
                            ) {
                                hideQueueItemUndoBar()
                            }
                        }
                    }
                }
                is MultiQueueRepository.MutationOutcome.Locked -> {
                    multiQueueCoordinator.showLockPrompt(
                        queueId = outcome.queueId,
                        queueTitle = outcome.queueTitle,
                        actionLabel = "remove a track",
                        action = LockedQueueBlockedAction.MutateQueue(
                            queueId = outcome.queueId,
                            label = "remove a track",
                        ) { targetQueueId ->
                            removeSongFromAnyQueue(targetQueueId, songId, index)
                        }
                    )
                }
                MultiQueueRepository.MutationOutcome.NotFound -> Unit
            }
        }
    }

    fun sortQueue(queueId: String, sortOption: QueueSortOption) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.updateSort(queueId, sortOption)
            if (outcome is MultiQueueRepository.MutationOutcome.Success) {
                playNextPointerTracker.resetQueue(queueId)
            }
            handleQueueMutationOutcome(queueId, "sort queue", outcome) { targetQueueId ->
                sortQueue(targetQueueId, sortOption)
            }
        }
    }

    fun reverseQueue(queueId: String) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.reverse(queueId)
            if (outcome is MultiQueueRepository.MutationOutcome.Success) {
                playNextPointerTracker.resetQueue(queueId)
            }
            handleQueueMutationOutcome(queueId, "reverse queue", outcome) { targetQueueId ->
                reverseQueue(targetQueueId)
            }
        }
    }

    fun deduplicateQueue(queueId: String) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.deduplicate(queueId)
            if (outcome is MultiQueueRepository.MutationOutcome.Success) {
                playNextPointerTracker.resetQueue(queueId)
            }
            handleQueueMutationOutcome(queueId, "remove duplicates", outcome) { targetQueueId ->
                deduplicateQueue(targetQueueId)
            }
        }
    }

    fun clearPlayedSongs(queueId: String) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.clearPlayed(queueId)
            if (outcome is MultiQueueRepository.MutationOutcome.Success) {
                playNextPointerTracker.resetQueue(queueId)
            }
            handleQueueMutationOutcome(queueId, "clear played tracks", outcome) { targetQueueId ->
                clearPlayedSongs(targetQueueId)
            }
        }
    }

    fun clearAnyQueue(queueId: String) {
        if (queueId == _playerUiState.value.currentQueueId) {
            clearQueueExceptCurrent()
            return
        }
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.multiQueueRepository.mutateQueueSongs(queueId) { detail ->
                val cursor = detail.summary.safeCurrentIndex
                val currentSong = detail.songs.getOrNull(cursor)
                val keptSongs = if (currentSong != null) listOf(currentSong) else emptyList()
                val keptPlaylistIds = if (currentSong != null) listOf(detail.originalPlaylistIds.getOrNull(cursor)) else emptyList()
                MultiQueueRepository.QueueMutationPlan(
                    activeSongs = keptSongs,
                    originalSongs = keptSongs,
                    originalPlaylistIds = keptPlaylistIds,
                    currentIndex = 0,
                    currentPositionMs = detail.summary.currentPositionMs,
                )
            }
            handleQueueMutationOutcome(queueId, "clear queue", outcome) { targetQueueId ->
                clearAnyQueue(targetQueueId)
            }
        }
    }

    private suspend fun handleQueueMutationOutcome(
        queueId: String,
        actionLabel: String,
        outcome: MultiQueueRepository.MutationOutcome,
        retryAction: suspend (targetQueueId: String) -> Unit,
    ) {
        when (outcome) {
            is MultiQueueRepository.MutationOutcome.Success -> {
                if (queueId == _playerUiState.value.currentQueueId) {
                    applyDetailToActivePlayerWithoutRestart(outcome.detail)
                }
                sendToast("Queue updated")
            }
            is MultiQueueRepository.MutationOutcome.Locked -> {
                multiQueueCoordinator.showLockPrompt(
                    queueId = outcome.queueId,
                    queueTitle = outcome.queueTitle,
                    actionLabel = actionLabel,
                    action = LockedQueueBlockedAction.MutateQueue(
                        queueId = outcome.queueId,
                        label = actionLabel,
                        onProceedAfterUnlock = retryAction,
                    )
                )
            }
            MultiQueueRepository.MutationOutcome.NotFound -> Unit
        }
    }

    private suspend fun applyDetailToActivePlayerWithoutRestart(detail: PlaybackQueueDetail) {
        val songs = detail.songs
        queueStateHolder.setOriginalQueueOrder(detail.originalSongs, detail.originalPlaylistIds)
        _playerUiState.update {
            it.copy(
                currentPlaybackQueue = songs.toPlaybackQueue(),
                currentQueueIsLocked = detail.summary.isLocked,
                currentQueueIsPinned = detail.summary.isPinned,
            )
        }
        if (songs.isEmpty()) return
        val controller = mediaController ?: return
        val targetIndex = detail.summary.safeCurrentIndex.coerceIn(0, songs.lastIndex)
        val currentMediaId = controller.currentMediaItem?.mediaId
        val targetSong = songs[targetIndex]
        if (currentMediaId == targetSong.id && songs.size > 1) {
            val playlistIds = detail.originalPlaylistIds.takeIf { it.size == songs.size }
            val currentItem = controller.currentMediaItem ?: buildPlaybackMediaItem(targetSong, detail.summary.playlistId)
            val before = List(targetIndex) { i -> buildPlaybackMediaItem(songs[i], playlistIds?.getOrNull(i) ?: detail.summary.playlistId) }
            val after = List((songs.size - targetIndex - 1).coerceAtLeast(0)) { offset ->
                val idx = targetIndex + 1 + offset
                buildPlaybackMediaItem(songs[idx], playlistIds?.getOrNull(idx) ?: detail.summary.playlistId)
            }
            val currentIdxInPlayer = controller.currentMediaItemIndex
            if (currentIdxInPlayer != C.INDEX_UNSET) {
                val count = controller.mediaItemCount
                if (currentIdxInPlayer + 1 < count) {
                    controller.removeMediaItems(currentIdxInPlayer + 1, count)
                }
                if (currentIdxInPlayer > 0) {
                    controller.removeMediaItems(0, currentIdxInPlayer)
                }
                if (before.isNotEmpty()) controller.addMediaItems(0, before)
                if (after.isNotEmpty()) controller.addMediaItems(before.size + 1, after)
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentMediaItemIndex = targetIndex,
                        isShuffleEnabled = detail.summary.isShuffleEnabled,
                    )
                }
                return
            }
        }
        val wasPlaying = controller.isPlaying || controller.playWhenReady
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val items = songs.mapIndexed { i, s ->
            buildPlaybackMediaItem(s, detail.originalPlaylistIds.getOrNull(i) ?: detail.summary.playlistId)
        }
        controller.setMediaItems(items, targetIndex, if (currentMediaId == targetSong.id) pos else 0L)
        controller.prepare()
        if (wasPlaying) controller.play()
    }

    fun addSongsToSpecificQueue(
        targetQueueId: String,
        songs: List<Song>,
        playNext: Boolean,
        overrideStyle: PlayNextInsertionStyle? = null,
    ) {
        if (songs.isEmpty()) return
        if (targetQueueId == _playerUiState.value.currentQueueId) {
            if (playNext) {
                addSelectedAsNext(songs, onSelectionFinished = {}, overrideStyle = overrideStyle)
            } else {
                addSelectedToQueue(songs) {}
            }
            return
        }
        viewModelScope.launch {
            val effectiveStyle = overrideStyle ?: playNextMode.value.defaultInsertionStyle()
            val decision = if (playNext) {
                val targetDetail = multiQueueCoordinator.multiQueueRepository.getQueueDetail(targetQueueId)
                val targetAnchor = targetDetail?.songs?.getOrNull(targetDetail.summary.safeCurrentIndex)?.id ?: "__empty__"
                val targetRemaining = targetDetail?.let {
                    (it.songs.size - it.summary.safeCurrentIndex - 1).coerceAtLeast(0)
                } ?: 0
                playNextPointerTracker.resolveInsertion(
                    queueId = targetQueueId,
                    anchorTrackId = targetAnchor,
                    remainingUpcomingCount = targetRemaining,
                    addedCount = songs.size,
                    style = effectiveStyle,
                    currentIndex = targetDetail?.summary?.safeCurrentIndex,
                )
            } else {
                PlayNextInsertionDecision(insertOffset = 0, sequentialOrdinal = 1)
            }
            val outcome = multiQueueCoordinator.multiQueueRepository.enqueueSongsToQueue(
                targetQueueId = targetQueueId,
                songsToAdd = songs,
                playNext = playNext,
                insertOffset = decision.insertOffset,
            )
            when (outcome) {
                is MultiQueueRepository.MutationOutcome.Success -> {
                    val label = if (playNext && effectiveStyle == PlayNextInsertionStyle.SEQUENTIAL) {
                        "Queued sequentially in \"${outcome.detail.summary.title}\""
                    } else if (playNext) {
                        "Playing next in \"${outcome.detail.summary.title}\""
                    } else {
                        "Added to \"${outcome.detail.summary.title}\""
                    }
                    sendToast(label)
                }
                is MultiQueueRepository.MutationOutcome.Locked -> {
                    multiQueueCoordinator.showLockPrompt(
                        queueId = outcome.queueId,
                        queueTitle = outcome.queueTitle,
                        actionLabel = "add tracks",
                        action = LockedQueueBlockedAction.MutateQueue(
                            queueId = outcome.queueId,
                            label = "add tracks",
                        ) { resolvedTarget ->
                            addSongsToSpecificQueue(resolvedTarget, songs, playNext, overrideStyle)
                        }
                    )
                }
                MultiQueueRepository.MutationOutcome.NotFound -> Unit
            }
        }
    }

    fun moveOrCopySongToQueue(
        sourceQueueId: String,
        targetQueueId: String,
        songIndices: List<Int>,
        removeFromSource: Boolean,
        playNext: Boolean,
    ) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.multiQueueRepository.moveOrCopySongs(
                sourceQueueId = sourceQueueId,
                targetQueueId = targetQueueId,
                sourceIndices = songIndices,
                removeFromSource = removeFromSource,
                playNext = playNext,
            )
            when (outcome) {
                is MultiQueueRepository.MutationOutcome.Success -> {
                    if (sourceQueueId == _playerUiState.value.currentQueueId && removeFromSource) {
                        multiQueueCoordinator.multiQueueRepository.getQueueDetail(sourceQueueId)?.let {
                            applyDetailToActivePlayerWithoutRestart(it)
                        }
                    } else if (targetQueueId == _playerUiState.value.currentQueueId) {
                        applyDetailToActivePlayerWithoutRestart(outcome.detail)
                    }
                    val verb = if (removeFromSource) "Moved" else "Copied"
                    sendToast("$verb to \"${outcome.detail.summary.title}\"")
                }
                is MultiQueueRepository.MutationOutcome.Locked -> {
                    multiQueueCoordinator.showLockPrompt(
                        queueId = outcome.queueId,
                        queueTitle = outcome.queueTitle,
                        actionLabel = if (removeFromSource) "move track" else "copy track",
                        action = LockedQueueBlockedAction.MutateQueue(
                            queueId = outcome.queueId,
                            label = "move/copy track",
                        ) { resolvedQueueId ->
                            val nextSource = if (outcome.queueId == sourceQueueId) resolvedQueueId else sourceQueueId
                            val nextTarget = if (outcome.queueId == targetQueueId) resolvedQueueId else targetQueueId
                            moveOrCopySongToQueue(nextSource, nextTarget, songIndices, removeFromSource, playNext)
                        }
                    )
                }
                MultiQueueRepository.MutationOutcome.NotFound -> Unit
            }
        }
    }

    fun mergeQueues(sourceQueueId: String, targetQueueId: String) {
        viewModelScope.launch {
            val outcome = multiQueueCoordinator.multiQueueRepository.mergeQueues(sourceQueueId, targetQueueId)
            when (outcome) {
                is MultiQueueRepository.MutationOutcome.Success -> {
                    if (targetQueueId == _playerUiState.value.currentQueueId) {
                        applyDetailToActivePlayerWithoutRestart(outcome.detail)
                    }
                    sendToast("Merged into \"${outcome.detail.summary.title}\"")
                }
                is MultiQueueRepository.MutationOutcome.Locked -> {
                    multiQueueCoordinator.showLockPrompt(
                        queueId = outcome.queueId,
                        queueTitle = outcome.queueTitle,
                        actionLabel = "merge queues",
                        action = LockedQueueBlockedAction.MutateQueue(
                            queueId = outcome.queueId,
                            label = "merge queues",
                        ) { resolvedTarget ->
                            mergeQueues(sourceQueueId, resolvedTarget)
                        }
                    )
                }
                MultiQueueRepository.MutationOutcome.NotFound -> Unit
            }
        }
    }

    fun resolveLockPromptUnlock() {
        val prompt = _playerUiState.value.queueLockPrompt ?: return
        val action = multiQueueCoordinator.takePendingLockedAction() ?: return
        viewModelScope.launch {
            multiQueueCoordinator.multiQueueRepository.setLocked(prompt.queueId, false)
            if (prompt.queueId == _playerUiState.value.currentQueueId) {
                _playerUiState.update { it.copy(currentQueueIsLocked = false) }
            }
            when (action) {
                is LockedQueueBlockedAction.PlayTrackInContext -> {
                    if (action.shuffled) {
                        playSongsShuffled(
                            songsToPlay = action.songs,
                            queueName = action.descriptor.title,
                            playlistId = action.descriptor.playlistId,
                            queueDescriptor = action.descriptor,
                            bypassLock = true,
                        )
                    } else {
                        playSongs(
                            songsToPlay = action.songs,
                            startSong = action.song,
                            queueName = action.descriptor.title,
                            playlistId = action.descriptor.playlistId,
                            queueDescriptor = action.descriptor,
                            bypassLock = true,
                        )
                    }
                }
                is LockedQueueBlockedAction.MutateQueue -> {
                    val targetId = action.queueId.ifBlank { prompt.queueId }
                    action.onProceedAfterUnlock(targetId)
                }
            }
        }
    }

    fun resolveLockPromptPlayInNewQueue() {
        val prompt = _playerUiState.value.queueLockPrompt
        val action = multiQueueCoordinator.takePendingLockedAction() ?: return
        viewModelScope.launch {
            when (action) {
                is LockedQueueBlockedAction.PlayTrackInContext -> {
                    val customDescriptor = QueueContextDescriptor(
                        queueId = QueueKey.custom(),
                        title = "${action.descriptor.title} (New)",
                        sourceType = QueueSourceType.CUSTOM,
                        defaultSyncMode = QueueSyncMode.FROZEN_SNAPSHOT,
                    )
                    if (action.shuffled) {
                        playSongsShuffled(
                            songsToPlay = action.songs,
                            queueName = customDescriptor.title,
                            playlistId = action.descriptor.playlistId,
                            queueDescriptor = customDescriptor,
                            bypassLock = true,
                        )
                    } else {
                        playSongs(
                            songsToPlay = action.songs,
                            startSong = action.song,
                            queueName = customDescriptor.title,
                            playlistId = action.descriptor.playlistId,
                            queueDescriptor = customDescriptor,
                            bypassLock = true,
                        )
                    }
                }
                is LockedQueueBlockedAction.MutateQueue -> {
                    val sourceId = action.queueId.ifBlank { prompt?.queueId ?: _playerUiState.value.currentQueueId }
                    val copy = multiQueueCoordinator.multiQueueRepository.duplicateQueue(sourceId)
                    if (copy != null) {
                        action.onProceedAfterUnlock(copy.queueId)
                        sendToast("Created unlocked copy \"${copy.title}\"")
                        if (sourceId == _playerUiState.value.currentQueueId) {
                            resumeQueue(copy.queueId, forceReloadIfActive = true)
                        } else if (multiQueueCoordinator.peekedQueueId.value == sourceId) {
                            multiQueueCoordinator.startPeekingQueue(copy.queueId)
                        }
                    }
                }
            }
        }
    }

    fun dismissLockPrompt() = multiQueueCoordinator.dismissLockPrompt()

    private suspend fun syncRefreshedDailyMixQueue(newSongs: List<Song>) {
        if (newSongs.isEmpty()) return
        val repo = multiQueueCoordinator.multiQueueRepository
        val dailyKey = QueueKey.mixDaily()
        val existing = repo.getQueueDetail(dailyKey) ?: return
        if (existing.summary.isLocked) return
        val oldIds = existing.songs.map { it.id }
        val newIds = newSongs.map { it.id }
        if (oldIds == newIds) return

        val descriptor = QueueContextDescriptor(
            queueId = dailyKey,
            title = existing.summary.title,
            sourceType = QueueSourceType.MIX,
            contextRef = "daily_mix",
        )
        val savedDetail = repo.saveOrUpdateQueue(
            descriptor = descriptor,
            activeSongs = newSongs,
            originalSongs = newSongs,
            originalPlaylistIds = List(newSongs.size) { null },
            currentIndex = 0,
            currentPositionMs = 0L,
            isShuffleEnabled = false,
            repeatMode = existing.summary.repeatMode,
            markActive = existing.summary.isActive,
            preserveExistingFlags = true,
        )
        if (existing.summary.isActive) {
            if (playbackStateHolder.stablePlayerState.value.isPlaying) {
                resumeQueue(dailyKey, startIndexOverride = 0, positionMsOverride = 0L, forceReloadIfActive = true)
            } else {
                queueStateHolder.setOriginalQueueOrder(newSongs, List(newSongs.size) { null })
                _playerUiState.update { it.copy(currentPlaybackQueue = newSongs.toPlaybackQueue()) }
                val controller = mediaController
                if (controller != null && savedDetail.trackCount > 0) {
                    val items = newSongs.map { buildPlaybackMediaItem(it) }
                    controller.setMediaItems(items, 0, 0L)
                    controller.prepare()
                }
            }
        }
    }


    override fun onCleared() {
        // Captured before super.onCleared() so the owner checks below compare against the
        // exact scope this instance bound the singleton holders to.
        val ownerScope = viewModelScope
        val controllerToRelease = mediaController
        mediaControllerPlaybackListener?.let { listener ->
            controllerToRelease?.removeListener(listener)
            mediaControllerPlaybackListener = null
        }
        playbackStateHolder.clearMediaController(controllerToRelease)
        controllerToRelease?.release()
        mediaController = null
        mediaControllerFuture.cancel(true)
        super.onCleared()
        // The holder moves progress updates to the PlayerViewModel left bound, or stops them when
        // none is; stopping them here would freeze the seek bar of the surviving instance.
        playbackStateHolder.onCleared(ownerScope)
        // The listening session belongs to MusicService, which finalizes it on track end,
        // stop/unload and onDestroy. Finalizing here would split a session that keeps
        // playing in the background after the activity finishes.
        dailyMixStateHolder.onCleared(ownerScope)
        lyricsStateHolder.onCleared(ownerScope)
        themeStateHolder.onCleared(ownerScope)
        searchStateHolder.onCleared(ownerScope)
        libraryStateHolder.onCleared(ownerScope)
        sleepTimerStateHolder.onCleared(ownerScope)
        connectivityStateHolder.onCleared(ownerScope)
        castTransferStateHolder.onCleared(ownerScope)
        queueUndoStateHolder.onCleared()
        playlistDismissUndoStateHolder.onCleared()
    }

    fun setSleepTimer(durationMinutes: Int) {
        sleepTimerStateHolder.setSleepTimer(durationMinutes)
    }

    fun playCounted(count: Int) {
        sleepTimerStateHolder.playCounted(count)
    }

    fun cancelCountedPlay() {
        sleepTimerStateHolder.cancelCountedPlay()
    }

    fun setEndOfTrackTimer(enable: Boolean) {
        val currentSongId = stablePlayerState.value.currentSong?.id
        sleepTimerStateHolder.setEndOfTrackTimer(enable, currentSongId)
    }

    fun cancelSleepTimer(overrideToastMessage: String? = null, suppressDefaultToast: Boolean = false) {
        sleepTimerStateHolder.cancelSleepTimer(overrideToastMessage, suppressDefaultToast)
    }

    fun dismissPlaylistAndShowUndo() {
        val state = _playerUiState.value
        if (state.currentQueueIsLocked) {
            val activeId = state.currentQueueId
            viewModelScope.launch {
                multiQueueCoordinator.guardQueueMutation(
                    queueId = activeId,
                    actionLabel = "dismiss the player"
                ) { targetQueueId ->
                    if (targetQueueId == activeId) {
                        dismissPlaylistAndShowUndo()
                    }
                }
            }
            return
        }
        val activeSummary = activeQueueSummary.value
        val savedDescriptor = if (state.currentQueueId.isNotBlank()) {
            QueueContextDescriptor(
                queueId = state.currentQueueId,
                title = state.currentQueueSourceName.ifBlank { activeSummary?.title ?: "All Songs" },
                sourceType = state.currentQueueSourceType,
                contextRef = activeSummary?.contextRef,
                playlistId = activeSummary?.playlistId,
                defaultSyncMode = activeSummary?.syncMode,
            )
        } else {
            null
        }
        setMiniPlayerDismissing(false)
        playlistDismissUndoStateHolder.dismissPlaylistAndShowUndo(
            scope = viewModelScope,
            currentSong = playbackStateHolder.stablePlayerState.value.currentSong,
            queue = state.currentPlaybackQueue,
            queueName = state.currentQueueSourceName,
            position = playbackStateHolder.currentPosition.value,
            queueDescriptor = savedDescriptor,
            playlistId = activeSummary?.playlistId,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            disconnectRemoteIfNeeded = {
                val hasCastSession = castStateHolder.castSession.value != null
                val shouldDisconnectRemote = hasCastSession ||
                    castStateHolder.isRemotePlaybackActive.value ||
                    castStateHolder.isCastConnecting.value
                if (shouldDisconnectRemote) {
                    if (hasCastSession) {
                        castTransferStateHolder.skipNextTransferBack()
                    }
                    castRouteStateHolder.disconnect()
                }
            },
            clearPlayback = {
                mediaController?.stop()
                mediaController?.clearMediaItems()
            },
            clearStablePlaybackState = {
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentSong = null,
                        isPlaying = false,
                        playWhenReady = false,
                        totalDuration = 0L
                    )
                }
            },
            setCurrentPosition = { playbackStateHolder.setCurrentPosition(it) },
            setSheetVisible = { _isSheetVisible.value = it }
        )
    }

    fun hideDismissUndoBar() {
        playlistDismissUndoStateHolder.hideDismissUndoBar { mutation ->
            _playerUiState.update(mutation)
        }
    }

    fun undoDismissPlaylist() {
        setMiniPlayerDismissing(false)
        playlistDismissUndoStateHolder.undoDismissPlaylist(
            scope = viewModelScope,
            getUiState = { _playerUiState.value },
            updateUiState = { mutation -> _playerUiState.update(mutation) },
            playSongs = { songs, startSong, queueName, playlistId, descriptor ->
                playSongs(
                    songsToPlay = songs,
                    startSong = startSong,
                    queueName = queueName,
                    playlistId = playlistId,
                    queueDescriptor = descriptor,
                )
            },
            seekTo = { position -> mediaController?.seekTo(position) },
            setSheetVisible = { _isSheetVisible.value = it },
            setSheetCollapsed = { _sheetState.value = PlayerSheetState.COLLAPSED },
            emitToast = { message -> _toastEvents.emit(message) }
        )
    }

    fun getSongUrisForGenre(genreId: String): Flow<List<String>> {
        return musicRepository.getMusicByGenre(genreId).map { songs ->
            songs.take(4).mapNotNull { it.albumArtUriString?.takeIf { uri -> uri.isNotBlank() } }
        }
    }

    fun showSortingSheet() {
        libraryTabsStateHolder.showSortingSheet(_isSortingSheetVisible)
    }

    fun hideSortingSheet() {
        libraryTabsStateHolder.hideSortingSheet(_isSortingSheetVisible)
    }

    fun onLibraryTabSelected(tabIndex: Int) {
        libraryTabsStateHolder.onLibraryTabSelected(
            tabIndex = tabIndex,
            libraryTabs = libraryTabsFlow.value,
            loadedTabs = _loadedTabs,
            currentLibraryTabId = _currentLibraryTabId,
            saveLastTabIndex = { index -> userPreferencesRepository.saveLastLibraryTabIndex(index) },
            scope = viewModelScope,
            loadSongs = { loadSongsIfNeeded() },
            loadAlbums = { loadAlbumsIfNeeded() },
            loadArtists = { loadArtistsIfNeeded() },
            loadFolders = { loadFoldersFromRepository() }
        )
    }

    fun saveLibraryTabsOrder(tabs: List<String>) {
        viewModelScope.launch {
            val orderJson = Json.encodeToString(tabs)
            userPreferencesRepository.saveLibraryTabsOrder(orderJson)
        }
    }

    fun resetLibraryTabsOrder() {
        viewModelScope.launch {
            userPreferencesRepository.resetLibraryTabsOrder()
        }
    }

    fun selectSongForInfo(song: Song) {
        _selectedSongForInfo.value = song
        viewModelScope.launch {
            val hydrated = withContext(dispatchers.io) {
                musicRepository.getSong(song.id).first()
            } ?: return@launch
            if (_selectedSongForInfo.value?.id == song.id) {
                _selectedSongForInfo.value = hydrated
            }
        }
    }

    private fun loadLyricsForCurrentSong() {
        val currentSong = playbackStateHolder.stablePlayerState.value.currentSong ?: return
        lyricsStateHolder.loadLyricsForSong(currentSong, lyricsSourcePreference.value)
    }

    fun saveBatchMetadata(
        songs: List<Song>,
        title: String?,
        artist: String?,
        album: String?,
        albumArtist: String?,
        composer: String?,
        genre: String?,
        lyrics: String?,
        trackNumber: Int?,
        discNumber: Int?,
        replayGainTrackGainDb: String?,
        replayGainAlbumGainDb: String?,
        coverArtUpdate: CoverArtUpdate?,
        onSelectionFinished: () -> Unit = multiSelectionStateHolder::clearSelection
    ) {
        viewModelScope.launch {
            val localSongsNeedingPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                songs.mapNotNull { song ->
                    song.id.toLongOrNull()?.takeIf { it > 0 }?.let { song to it }
                }
            } else {
                emptyList()
            }

            if (localSongsNeedingPermission.isNotEmpty()) {
                val uris = localSongsNeedingPermission.mapNotNull { (_, songId) ->
                    android.provider.MediaStore.Audio.Media.getContentUri(
                        android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY,
                        songId
                    )
                }

                if (uris.isNotEmpty()) {
                    val intentSender = com.drliki.MusicLi.utils.MediaStorePermissionHelper
                        .createWriteRequestIntentSender(context, uris)

                    if (intentSender != null) {
                        pendingBatchMetadataEdit = PendingBatchMetadataEdit(
                            songs = songs,
                            title = title,
                            artist = artist,
                            album = album,
                            albumArtist = albumArtist,
                            composer = composer,
                            genre = genre,
                            lyrics = lyrics,
                            trackNumber = trackNumber,
                            discNumber = discNumber,
                            replayGainTrackGainDb = replayGainTrackGainDb,
                            replayGainAlbumGainDb = replayGainAlbumGainDb,
                            coverArtUpdate = coverArtUpdate,
                            onSelectionFinished = onSelectionFinished
                        )
                        _writePermissionRequest.emit(intentSender)
                        return@launch
                    }
                }
            }

            performBatchMetadataEdit(
                songs, title, artist, album, albumArtist, composer, genre, lyrics,
                trackNumber, discNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate,
                onSelectionFinished
            )
        }
    }

    private suspend fun performBatchMetadataEdit(
        songs: List<Song>,
        title: String?,
        artist: String?,
        album: String?,
        albumArtist: String?,
        composer: String?,
        genre: String?,
        lyrics: String?,
        trackNumber: Int?,
        discNumber: Int?,
        replayGainTrackGainDb: String?,
        replayGainAlbumGainDb: String?,
        coverArtUpdate: CoverArtUpdate?,
        onSelectionFinished: () -> Unit
    ) {
        var successCount = 0
        var failureCount = 0
        val previousAlbumArts = mutableSetOf<String?>()

        songs.forEach { song ->
            previousAlbumArts.add(song.albumArtUriString)

            val result = metadataEditStateHolder.saveMetadata(
                song = song,
                newTitle = title ?: song.title,
                newArtist = artist ?: song.displayArtist,
                newAlbum = album ?: song.album,
                newAlbumArtist = albumArtist ?: (song.albumArtist ?: ""),
                newComposer = composer ?: "",
                newGenre = genre ?: (song.genre ?: ""),
                newLyrics = lyrics ?: (song.lyrics ?: ""),
                newTrackNumber = trackNumber ?: song.trackNumber,
                newDiscNumber = discNumber ?: song.discNumber,
                newReplayGainTrackGainDb = replayGainTrackGainDb,
                newReplayGainAlbumGainDb = replayGainAlbumGainDb,
                coverArtUpdate = coverArtUpdate
            )

            if (result.success && result.updatedSong != null) {
                successCount++
                val updatedSong = result.updatedSong
                val refreshedAlbumArtUri = result.updatedAlbumArtUri

                invalidateCoverArtCaches(song.albumArtUriString, refreshedAlbumArtUri)

                _playerUiState.update { state ->
                    val updatedQueue = state.currentPlaybackQueue.replaceSong(updatedSong)
                    if (updatedQueue === state.currentPlaybackQueue) {
                        state
                    } else {
                        state.copy(currentPlaybackQueue = updatedQueue)
                    }
                }

                libraryStateHolder.updateSong(updatedSong)

                if (playbackStateHolder.stablePlayerState.value.currentSong?.id == song.id) {
                    playbackStateHolder.updateStablePlayerState {
                        it.copy(
                            currentSong = updatedSong,
                            lyrics = result.parsedLyrics
                        )
                    }

                    val controller = playbackStateHolder.mediaController
                    if (controller != null) {
                        val currentIndex = controller.currentMediaItemIndex
                        if (currentIndex >= 0 && currentIndex < controller.mediaItemCount) {
                            val currentPosition = controller.currentPosition
                            val newMediaItem = MediaItemBuilder.build(updatedSong)
                            controller.replaceMediaItem(currentIndex, newMediaItem)
                            controller.seekTo(currentIndex, currentPosition)
                        }
                    }
                }

                if (_selectedSongForInfo.value?.id == song.id) {
                    _selectedSongForInfo.value = updatedSong
                }
            } else {
                failureCount++
            }
        }

        if (coverArtUpdate != null) {
            previousAlbumArts.forEach { previousArt ->
                purgeAlbumArtThemes(previousArt, null)
            }

            val currentSongId = playbackStateHolder.stablePlayerState.value.currentSong?.id
            if (currentSongId != null && songs.any { it.id == currentSongId }) {
                val currentSong = playbackStateHolder.stablePlayerState.value.currentSong
                val paletteTargetUri = currentSong?.albumArtUriString
                if (paletteTargetUri != null) {
                    themeStateHolder.getAlbumColorSchemeFlow(paletteTargetUri)
                    themeStateHolder.extractAndGenerateColorScheme(
                        paletteTargetUri.toUri(),
                        paletteTargetUri,
                        isPreload = false
                    )
                } else {
                    themeStateHolder.extractAndGenerateColorScheme(null, null, isPreload = false)
                }
            }
        }

        onSelectionFinished()

        val message = when {
            failureCount == 0 -> context.getString(R.string.batch_edit_success, successCount)
            successCount == 0 -> context.getString(R.string.batch_edit_failed)
            else -> context.getString(R.string.batch_edit_partial_success, successCount, songs.size)
        }
        _toastEvents.emit(message)
    }

    fun editSongMetadata(
        song: Song,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newAlbumArtist: String,
        newComposer: String,
        newGenre: String,
        newLyrics: String,
        newTrackNumber: Int,
        newDiscNumber: Int?,
        newReplayGainTrackGainDb: String? = null,
        newReplayGainAlbumGainDb: String? = null,
        coverArtUpdate: CoverArtUpdate?,
        customMetadataChanges: CustomMetadataChanges = CustomMetadataChanges(),
    ) {
        viewModelScope.launch {
            Timber.tag("PlayerViewModel").e("METADATA_EDIT_VM: Starting editSongMetadata via Holder")

            val songId = resolveNumericSongId(song)
            if (songId != null && songId > 0 && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val intentSender = com.drliki.MusicLi.utils.MediaStorePermissionHelper
                    .createWriteRequestForSong(context, songId)
                if (intentSender != null) {
                    pendingMetadataEdit = PendingMetadataEdit(
                        song = song,
                        title = newTitle,
                        artist = newArtist,
                        album = newAlbum,
                        albumArtist = newAlbumArtist,
                        composer = newComposer,
                        genre = newGenre,
                        lyrics = newLyrics,
                        trackNumber = newTrackNumber,
                        discNumber = newDiscNumber,
                        replayGainTrackGainDb = newReplayGainTrackGainDb,
                        replayGainAlbumGainDb = newReplayGainAlbumGainDb,
                        coverArtUpdate = coverArtUpdate,
                        customMetadataChanges = customMetadataChanges
                    )
                    _writePermissionRequest.emit(intentSender)
                    return@launch
                }
            }

            performMetadataEdit(song, newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics,
                newTrackNumber, newDiscNumber, newReplayGainTrackGainDb, newReplayGainAlbumGainDb, coverArtUpdate,
                customMetadataChanges)
        }
    }

    private fun resolveNumericSongId(song: Song): Long? {
        song.id.toLongOrNull()?.let { return it }
        val uriCandidates = buildList {
            if (song.contentUriString.isNotBlank()) add(song.contentUriString)
            if (song.id.startsWith("external:")) add(song.id.removePrefix("external:"))
        }
        for (rawUri in uriCandidates) {
            val parsedUri = runCatching { android.net.Uri.parse(rawUri) }.getOrNull() ?: continue
            if (parsedUri.scheme != "content") continue
            parsedUri.lastPathSegment?.toLongOrNull()?.let { return it }
        }
        return null
    }

    /** Called from the UI after the user approves or denies the MediaStore write permission. */
    fun onWritePermissionResult(granted: Boolean) {
        try {
            dispatchWritePermissionResult(granted)
        } finally {
            // Lets a restore prompt that waited for this request ask next.
            answeredWriteRequests.update { it + 1 }
        }
    }

    private fun dispatchWritePermissionResult(granted: Boolean) {
        val batchMetadata = pendingBatchMetadataEdit
        if (batchMetadata != null) {
            pendingBatchMetadataEdit = null
            if (!granted) {
                viewModelScope.launch {
                    _toastEvents.emit(context.getString(R.string.player_permission_denied_edit_files))
                }
                return
            }
            viewModelScope.launch {
                performBatchMetadataEdit(
                    batchMetadata.songs,
                    batchMetadata.title,
                    batchMetadata.artist,
                    batchMetadata.album,
                    batchMetadata.albumArtist,
                    batchMetadata.composer,
                    batchMetadata.genre,
                    batchMetadata.lyrics,
                    batchMetadata.trackNumber,
                    batchMetadata.discNumber,
                    batchMetadata.replayGainTrackGainDb,
                    batchMetadata.replayGainAlbumGainDb,
                    batchMetadata.coverArtUpdate,
                    batchMetadata.onSelectionFinished
                )
            }
            return
        }

        val batchGenre = pendingBatchGenreEdit
        if (batchGenre != null) {
            pendingBatchGenreEdit = null
            if (!granted) {
                viewModelScope.launch {
                    _toastEvents.emit(context.getString(R.string.player_permission_denied_edit_files))
                }
                return
            }
            viewModelScope.launch { performBatchEditGenre(batchGenre.first, batchGenre.second) }
            return
        }

        val pendingLyrics = pendingLyricsSave
        if (pendingLyrics != null) {
            pendingLyricsSave = null
            if (!granted) {
                viewModelScope.launch {
                    _toastEvents.emit(context.getString(R.string.player_permission_denied_save_lyrics))
                }
                return
            }
            performLyricsSave(pendingLyrics.song, pendingLyrics.lyrics, pendingLyrics.preferSynced)
            return
        }

        val pendingLyricsMetadata = pendingLyricsMetadataWrite
        if (pendingLyricsMetadata != null) {
            pendingLyricsMetadataWrite = null
            if (!granted) {
                viewModelScope.launch {
                    _toastEvents.emit(context.getString(R.string.player_permission_denied_edit_this_file))
                }
                return
            }
            lyricsStateHolder.retryPersistLyricsMetadata(pendingLyricsMetadata.song, pendingLyricsMetadata.rawLyrics)
            return
        }

        val pending = pendingMetadataEdit
        if (pending == null) {
            if (pendingInterruptedSaveRestore) onInterruptedSaveRestorePermissionResult(granted)
            return
        }
        pendingMetadataEdit = null
        if (!granted) {
            viewModelScope.launch {
                _toastEvents.emit(context.getString(R.string.player_permission_denied_edit_this_file))
            }
            return
        }
        viewModelScope.launch {
            performMetadataEdit(
                pending.song, pending.title, pending.artist, pending.album,
                pending.albumArtist, pending.composer, pending.genre, pending.lyrics,
                pending.trackNumber, pending.discNumber,
                pending.replayGainTrackGainDb, pending.replayGainAlbumGainDb, pending.coverArtUpdate,
                pending.customMetadataChanges
            )
        }
    }

    /**
     * Asks the user for write access to songs that an interrupted save left cut off, when the
     * app can no longer write to them (its write access for the edit ended with the process),
     * and restores them once it is granted. Each song is asked about once per ViewModel.
     */
    private suspend fun offerToRestoreInterruptedSaves() {
        metadataEditStateHolder.songsAwaitingWriteAccess.collectLatest { uris ->
            if (uris.all { it.toString() in askedInterruptedSaveRestoreUris }) return@collectLatest
            // A request emitted while the player sheet is not collecting would be dropped.
            _writePermissionRequest.subscriptionCount.first { it > 0 }
            // Only one write request can be in flight; wait for an edit's or lyrics save's own
            // request to be answered instead of dropping the restore until the next change.
            while (true) {
                val answered = answeredWriteRequests.value
                if (!otherWriteRequestPending()) break
                answeredWriteRequests.first { it != answered }
            }
            val intentSender = com.drliki.MusicLi.utils.MediaStorePermissionHelper
                .createWriteRequestIntentSender(context, uris) ?: return@collectLatest
            uris.mapTo(askedInterruptedSaveRestoreUris) { it.toString() }
            pendingInterruptedSaveRestore = true
            _toastEvents.emit(context.getString(R.string.metadata_restore_permission_prompt))
            _writePermissionRequest.emit(intentSender)
        }
    }

    private fun otherWriteRequestPending(): Boolean =
        pendingMetadataEdit != null || pendingBatchMetadataEdit != null ||
            pendingBatchGenreEdit != null || pendingLyricsSave != null ||
            pendingLyricsMetadataWrite != null

    private fun onInterruptedSaveRestorePermissionResult(granted: Boolean) {
        pendingInterruptedSaveRestore = false
        viewModelScope.launch {
            val message = if (!granted) {
                R.string.metadata_restore_permission_denied
            } else if (metadataEditStateHolder.resumeInterruptedWriteBacks().stillPending == 0) {
                R.string.metadata_restore_done
            } else {
                R.string.metadata_restore_incomplete
            }
            _toastEvents.emit(context.getString(message))
        }
    }

    fun saveLyricsToFile(song: Song, lyrics: Lyrics, preferSynced: Boolean) {
        val lrcContent = LyricsUtils.toLrcString(lyrics, preferSynced)
        if (lrcContent.isEmpty()) {
            viewModelScope.launch { _toastEvents.emit(context.getString(R.string.no_lyrics_to_save)) }
            return
        }

        val songFile = java.io.File(song.path)
        val lrcFile = java.io.File(songFile.parentFile, "${songFile.nameWithoutExtension}.lrc")

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && lrcFile.exists() && !lrcFile.canWrite()) {
            val uri = com.drliki.MusicLi.utils.MediaStorePermissionHelper.getMediaStoreUri(context, lrcFile.absolutePath)
            if (uri != null) {
                val intentSender = com.drliki.MusicLi.utils.MediaStorePermissionHelper.createWriteRequestIntentSender(context, listOf(uri))
                if (intentSender != null) {
                    pendingLyricsSave = PendingLyricsSave(song, lyrics, preferSynced)
                    viewModelScope.launch { _writePermissionRequest.emit(intentSender) }
                    return
                }
            }
        }

        performLyricsSave(song, lyrics, preferSynced)
    }

    private fun performLyricsSave(song: Song, lyrics: Lyrics, preferSynced: Boolean) {
        viewModelScope.launch(dispatchers.io) {
            try {
                val songFile = java.io.File(song.path)
                val lrcFile = java.io.File(songFile.parentFile, "${songFile.nameWithoutExtension}.lrc")
                val lrcContent = LyricsUtils.toLrcString(lyrics, preferSynced)

                lrcFile.writeText(lrcContent, Charsets.UTF_8)
                _toastEvents.emit(context.getString(R.string.lyrics_saved_successfully))
                
                if (playbackStateHolder.stablePlayerState.value.currentSong?.id == song.id) {
                    loadLyricsForCurrentSong()
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to save lyrics to file")
                _toastEvents.emit(context.getString(R.string.lyrics_save_failed))
            }
        }
    }

    private suspend fun performMetadataEdit(
        song: Song,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newAlbumArtist: String,
        newComposer: String,
        newGenre: String,
        newLyrics: String,
        newTrackNumber: Int,
        newDiscNumber: Int?,
        newReplayGainTrackGainDb: String?,
        newReplayGainAlbumGainDb: String?,
        coverArtUpdate: CoverArtUpdate?,
        customMetadataChanges: CustomMetadataChanges = CustomMetadataChanges(),
    ) {
        val previousAlbumArt = song.albumArtUriString

        val result = metadataEditStateHolder.saveMetadata(
            song = song,
            newTitle = newTitle,
            newArtist = newArtist,
            newAlbum = newAlbum,
            newAlbumArtist = newAlbumArtist,
            newComposer = newComposer,
            newGenre = newGenre,
            newLyrics = newLyrics,
            newTrackNumber = newTrackNumber,
            newDiscNumber = newDiscNumber,
            newReplayGainTrackGainDb = newReplayGainTrackGainDb,
            newReplayGainAlbumGainDb = newReplayGainAlbumGainDb,
            coverArtUpdate = coverArtUpdate,
            customMetadataChanges = customMetadataChanges
        )

        Timber.tag("PlayerViewModel").e("METADATA_EDIT_VM: Result success=${result.success}")

        if (result.success && result.updatedSong != null) {
            val updatedSong = result.updatedSong
            val refreshedAlbumArtUri = result.updatedAlbumArtUri

            invalidateCoverArtCaches(previousAlbumArt, refreshedAlbumArtUri)

            _playerUiState.update { state ->
                val updatedQueue = state.currentPlaybackQueue.replaceSong(updatedSong)
                if (updatedQueue === state.currentPlaybackQueue) {
                    state
                } else {
                    state.copy(currentPlaybackQueue = updatedQueue)
                }
            }

            libraryStateHolder.updateSong(updatedSong)

            if (playbackStateHolder.stablePlayerState.value.currentSong?.id == song.id) {
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentSong = updatedSong,
                        lyrics = result.parsedLyrics
                    )
                }

                val controller = playbackStateHolder.mediaController
                if (controller != null) {
                    val currentIndex = controller.currentMediaItemIndex
                    if (currentIndex >= 0 && currentIndex < controller.mediaItemCount) {
                        val currentPosition = controller.currentPosition
                        val newMediaItem = MediaItemBuilder.build(updatedSong)
                        controller.replaceMediaItem(currentIndex, newMediaItem)
                        controller.seekTo(currentIndex, currentPosition)
                    }
                }
            }

            if (_selectedSongForInfo.value?.id == song.id) {
                _selectedSongForInfo.value = updatedSong
            }

            if (coverArtUpdate != null) {
                purgeAlbumArtThemes(previousAlbumArt, updatedSong.albumArtUriString)
                val paletteTargetUri = updatedSong.albumArtUriString
                if (paletteTargetUri != null) {
                    themeStateHolder.getAlbumColorSchemeFlow(paletteTargetUri)
                    val currentUri = playbackStateHolder.stablePlayerState.value.currentSong?.albumArtUriString
                    themeStateHolder.extractAndGenerateColorScheme(paletteTargetUri.toUri(), currentUri, isPreload = false)
                } else {
                    val currentUri = playbackStateHolder.stablePlayerState.value.currentSong?.albumArtUriString
                    themeStateHolder.extractAndGenerateColorScheme(null, currentUri, isPreload = false)
                }
            }

            _toastEvents.emit(context.getString(R.string.metadata_updated_successfully))
        } else {
            val errorMessage = result.getUserFriendlyErrorMessage()
            Timber.tag("PlayerViewModel").e("METADATA_EDIT_VM: Failed - ${result.error}: $errorMessage")
            _toastEvents.emit(errorMessage)
        }
    }

    private fun invalidateCoverArtCaches(vararg uriStrings: String?) {
        imageCacheManager.invalidateCoverArtCaches(*uriStrings)
    }

    private suspend fun purgeAlbumArtThemes(vararg uriStrings: String?) {
        val uris = uriStrings.mapNotNull { it?.takeIf(String::isNotBlank) }.distinct()
        if (uris.isEmpty()) return

        withContext(dispatchers.io) {
            albumArtThemeDao.deleteThemesByUris(uris)
        }
    }

    suspend fun forceRegenerateAlbumPaletteForSong(song: Song): Boolean {
        val albumArtUri = song.albumArtUriString?.takeIf { it.isNotBlank() } ?: return false
        return runCatching {
            themeStateHolder.forceRegenerateColorScheme(
                uriString = albumArtUri,
                regenerateAllStyles = true
            )
            true
        }.getOrDefault(false)
    }



    private fun updateSongInStates(
        updatedSong: Song,
        newLyrics: Lyrics? = null,
        isLoadingLyrics: Boolean? = null
    ) {
        val currentQueue = _playerUiState.value.currentPlaybackQueue
        val updatedQueue = currentQueue.replaceSong(updatedSong)

        if (updatedQueue !== currentQueue) {
            _playerUiState.update { it.copy(currentPlaybackQueue = updatedQueue) }
        }

        playbackStateHolder.updateStablePlayerState { state ->
            val finalLyrics = newLyrics ?: state.lyrics
            state.copy(
                currentSong = updatedSong,
                lyrics = if (state.currentSong?.id == updatedSong.id) finalLyrics else state.lyrics,
                isLoadingLyrics = isLoadingLyrics ?: state.isLoadingLyrics
            )
        }
    }

    /**
     * Fetches the lyrics for the current song from the remote service.
     */
    /**
     * Fetches the lyrics for the current song from the remote service.
     */
    fun fetchLyricsForCurrentSong(forcePickResults: Boolean = false) {
        val currentSong = stablePlayerState.value.currentSong ?: return
        lyricsStateHolder.fetchLyricsForSong(currentSong, forcePickResults, lyricsSourcePreference.value) { resId ->
            context.getString(resId)
        }
    }

    /**
     * Manual search lyrics using query provided by user (title and artist)
     */
    fun searchLyricsManually(title: String, artist: String? = null) {
        lyricsStateHolder.searchLyricsManually(title, artist)
    }

    fun acceptLyricsSearchResultForCurrentSong(result: LyricsSearchResult) {
        val currentSong = stablePlayerState.value.currentSong ?: return
        lyricsTranslator.clearCacheForSong(currentSong.id)
        lyricsStateHolder.acceptLyricsSearchResult(result, currentSong)
    }

    private val _isTranslatingLyrics = MutableStateFlow(false)
    val isTranslatingLyrics: StateFlow<Boolean> = _isTranslatingLyrics.asStateFlow()

    fun translateLyricsForCurrentSong() {
        val currentState = playbackStateHolder.stablePlayerState.value
        val currentSong = currentState.currentSong ?: return
        val currentLyrics = currentState.lyrics ?: return
        if (_isTranslatingLyrics.value) return

        viewModelScope.launch {
            _isTranslatingLyrics.value = true
            try {
                val targetLang = userPreferencesRepository.lyricsTranslationTargetLangFlow.first()
                val result = lyricsTranslator.translateLyrics(
                    songId = currentSong.id,
                    lyrics = currentLyrics,
                    targetLanguageSetting = targetLang
                )
                result.onSuccess { translated ->
                    if (playbackStateHolder.stablePlayerState.value.currentSong?.id == currentSong.id) {
                        playbackStateHolder.updateStablePlayerState { state ->
                            state.copy(lyrics = translated)
                        }
                    }
                    context.dataStore.edit { prefs ->
                        prefs[booleanPreferencesKey("show_lyrics_translation")] = true
                    }
                }.onFailure { error ->
                    Timber.w(error, "Failed to translate lyrics for song=%s", currentSong.id)
                    sendToast("Could not translate lyrics right now")
                }
            } finally {
                _isTranslatingLyrics.value = false
            }
        }
    }

    fun resetLyricsForCurrentSong() {
        val songId = stablePlayerState.value.currentSong?.id?.takeIf { it.isNotBlank() } ?: return
        lyricsTranslator.clearCacheForSong(songId)
        lyricsStateHolder.resetLyrics(songId)
        playbackStateHolder.updateStablePlayerState { state ->
            state.copy(
                lyrics = null,
                currentSong = state.currentSong?.copy(lyrics = null)
            )
        }
    }

    fun resetAllLyrics() {
        lyricsTranslator.clearAll()
        lyricsStateHolder.resetAllLyrics()
        playbackStateHolder.updateStablePlayerState { state ->
            state.copy(
                lyrics = null,
                currentSong = state.currentSong?.copy(lyrics = null)
            )
        }
    }

    /**
     * Processes the lyrics imported from a file, saves them, and updates the UI.
     * @param songId The ID of the song the lyrics are being imported for.
     * @param lyricsContent The lyrics content as a String.
     */
    fun importLyricsFromFile(songId: Long, validatedImport: ValidatedLyricsImport) {
        importLyricsFromFile(songId.toString(), validatedImport)
    }

    fun importLyricsFromFile(songId: String, validatedImport: ValidatedLyricsImport) {
        val currentSong = stablePlayerState.value.currentSong
        lyricsTranslator.clearCacheForSong(songId)
        lyricsStateHolder.importLyricsFromFile(songId, validatedImport, currentSong)
    }



    /**
     * Resets the lyrics search state to Idle.
     */
    fun resetLyricsSearchState() {
        lyricsStateHolder.resetSearchState()
    }

    private fun onBlockedDirectoriesChanged() {
        viewModelScope.launch {
            musicRepository.invalidateCachesDependentOnAllowedDirectories()
            resetAndLoadInitialData("Blocked directories changed")
        }
    }

    fun playSong(song: Song) {
        viewModelScope.launch {
            val controller = mediaController ?: return@launch
            val mediaItem = buildResolvedPlaybackMediaItem(song)

            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()

            _isSheetVisible.value = true
            _sheetState.value = PlayerSheetState.EXPANDED
        }
    }

    fun prepareBenchmarkPlayerFromLibrary() {
        viewModelScope.launch {
            repeat(90) { attempt ->
                val controllerReady = mediaController != null
                val songs = withContext(dispatchers.io) {
                    musicRepository.getAllSongsOnce()
                }
                Timber.tag("PixelPlayerBenchmark").i(
                    "prepare player attempt=$attempt controllerReady=$controllerReady songs=${songs.size}"
                )
                if (controllerReady && songs.isNotEmpty()) {
                    playSongs(songs, songs.first(), "Benchmark Player")
                    delay(700L)
                    collapsePlayerSheet()
                    Timber.tag("PixelPlayerBenchmark").i("Benchmark player prepared with ${songs.first().title}")
                    return@launch
                }
                delay(500L)
            }
            Timber.tag("PixelPlayerBenchmark").w("Unable to prepare benchmark player from library")
        }
    }

    private var pendingBatchGenreEdit: Pair<List<Song>, String>? = null

    fun batchEditGenre(songs: List<Song>, newGenre: String) {
        if (songs.isEmpty()) return

        viewModelScope.launch {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                val uris = songs.mapNotNull { song ->
                    song.id.toLongOrNull()?.takeIf { it > 0 }?.let { id ->
                        com.drliki.MusicLi.utils.MediaStorePermissionHelper.getMediaStoreUri(context, id)
                    }
                }
                if (uris.isNotEmpty()) {
                    val intentSender = com.drliki.MusicLi.utils.MediaStorePermissionHelper
                        .createWriteRequestIntentSender(context, uris)
                    if (intentSender != null) {
                        pendingBatchGenreEdit = songs to newGenre
                        _writePermissionRequest.emit(intentSender)
                        return@launch
                    }
                }
            }

            performBatchEditGenre(songs, newGenre)
        }
    }

    private suspend fun performBatchEditGenre(songs: List<Song>, newGenre: String) {
            Timber.tag("PlayerViewModel").d("Starting batch genre update for ${songs.size} songs to '$newGenre'")
            _toastEvents.emit(context.getString(R.string.player_updating_n_songs, songs.size))

            var successCount = 0
            var failCount = 0

            songs.forEach { song ->
                val sourceSong = if (song.lyrics != null) {
                    song
                } else {
                    withContext(dispatchers.io) {
                        musicRepository.getSong(song.id).first()
                    } ?: song
                }

                val result = metadataEditStateHolder.saveMetadata(
                    song = sourceSong,
                    newTitle = sourceSong.title,
                    newArtist = sourceSong.artist,
                    newAlbum = sourceSong.album,
                    newAlbumArtist = sourceSong.albumArtist ?: "",
                    newComposer = "",
                    newGenre = newGenre,
                    newLyrics = sourceSong.lyrics ?: "",
                    newTrackNumber = sourceSong.trackNumber,
                    newDiscNumber =  sourceSong.discNumber,
                    coverArtUpdate = null
                )

                if (result.success && result.updatedSong != null) {
                    successCount++
                    val updatedSong = result.updatedSong

                    libraryStateHolder.updateSong(updatedSong)

                    if (playbackStateHolder.stablePlayerState.value.currentSong?.id == song.id) {
                        playbackStateHolder.updateStablePlayerState { it.copy(currentSong = updatedSong) }
                        val controller = playbackStateHolder.mediaController
                        if (controller != null) {
                            val idx = controller.currentMediaItemIndex
                            if (idx != C.INDEX_UNSET) {
                                controller.replaceMediaItem(idx, MediaItemBuilder.build(updatedSong))
                            }
                        }
                    }
                } else {
                    failCount++
                }
            }

            if (failCount == 0) {
                _toastEvents.emit(context.getString(R.string.player_batch_genre_updated_all, successCount))
            } else {
                _toastEvents.emit(
                    context.getString(R.string.player_batch_genre_updated_partial, successCount, failCount),
                )
            }
    }

    val customGenres: StateFlow<Set<String>> = userPreferencesRepository.customGenresFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    val customGenreIcons: StateFlow<Map<String, Int>> = userPreferencesRepository.customGenreIconsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    val isGenreGridView: StateFlow<Boolean> = userPreferencesRepository.isGenreGridViewFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val genreCardStyle: StateFlow<GenreCardStyle> = userPreferencesRepository.genreCardStyleFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = GenreCardStyle.default
        )

    val isYearsListView: StateFlow<Boolean> = userPreferencesRepository.isYearsListViewFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val isYearsDecadeGrouped: StateFlow<Boolean> = userPreferencesRepository.isYearsDecadeGroupedFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    fun setGenreCardStyle(style: GenreCardStyle) {
        viewModelScope.launch {
            userPreferencesRepository.setGenreCardStyle(style)
        }
    }

    fun setYearsListView(isListView: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setYearsListView(isListView)
        }
    }

    fun setYearsDecadeGrouped(grouped: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setYearsDecadeGrouped(grouped)
        }
    }

    fun toggleGenreViewMode() {
        viewModelScope.launch {
            userPreferencesRepository.setGenreGridView(!isGenreGridView.value)
        }
    }

    fun setGenreGridView(isGrid: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setGenreGridView(isGrid)
        }
    }

    fun addCustomGenre(genre: String, iconResId: Int? = null) {
        viewModelScope.launch {
            userPreferencesRepository.addCustomGenre(genre, iconResId)
        }
    }
}

internal fun Song.withRepositoryHydration(repositorySong: Song): Song {
    if (id != repositorySong.id) return this

    val hydratedArtworkUri = when {
        repositorySong.albumArtUriString.isNullOrBlank() -> albumArtUriString
        albumArtUriString.isNullOrBlank() -> repositorySong.albumArtUriString
        areEquivalentArtworkUrisForSong(id, albumArtUriString, repositorySong.albumArtUriString) ->
            albumArtUriString
        else -> repositorySong.albumArtUriString
    }

    return repositorySong.copy(
        contentUriString = repositorySong.contentUriString.ifBlank { contentUriString },
        albumArtUriString = hydratedArtworkUri,
        duration = repositorySong.duration.takeIf { it > 0L } ?: duration,
        lyrics = repositorySong.lyrics ?: lyrics
    )
}

internal fun areEquivalentArtworkUrisForSong(
    songId: String,
    firstUri: String?,
    secondUri: String?
): Boolean {
    if (firstUri == secondUri) return true
    if (firstUri.isNullOrBlank() || secondUri.isNullOrBlank()) return false

    val targetSongId = songId.toLongOrNull() ?: return false

    fun resolveUriSongId(uri: String): Long? {
        return LocalArtworkUri.parseSongId(uri)
            ?: SharedArtworkContentProvider.parseSongId(uri)
    }

    val firstSongId = resolveUriSongId(firstUri)
    val secondSongId = resolveUriSongId(secondUri)
    return firstSongId == targetSongId && secondSongId == targetSongId
}

internal fun Song.improvesLyricsLookupComparedTo(previousSong: Song): Boolean {
    return (previousSong.lyrics.isNullOrBlank() && !lyrics.isNullOrBlank()) ||
        (previousSong.path.isBlank() && path.isNotBlank()) ||
        (previousSong.contentUriString.isBlank() && contentUriString.isNotBlank())
}

internal fun parsePersistedLyrics(rawLyrics: String?): Lyrics? {
    val normalizedLyrics = rawLyrics?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val parsedLyrics = LyricsUtils.parseLyrics(normalizedLyrics)
    return parsedLyrics.takeIf {
        !it.synced.isNullOrEmpty() || !it.plain.isNullOrEmpty()
    }
}
