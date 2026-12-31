package com.drliki.MusicLi.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.data.backup.BackupManager
import com.drliki.MusicLi.data.backup.format.BackupEncryptedException
import com.drliki.MusicLi.data.backup.format.BackupWrongPassphraseException
import com.drliki.MusicLi.data.backup.model.BackupSection
import com.drliki.MusicLi.data.backup.model.BackupOperationType
import com.drliki.MusicLi.data.backup.model.BackupTransferProgressUpdate
import com.drliki.MusicLi.data.backup.model.BackupHistoryEntry
import com.drliki.MusicLi.data.backup.model.RestorePlan
import com.drliki.MusicLi.data.backup.model.RestoreResult
import com.drliki.MusicLi.data.backup.model.ValidationError
import com.drliki.MusicLi.data.model.AudioOutputMode
import com.drliki.MusicLi.data.model.ExploreSearchTapBehavior
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.preferences.AppIconStyle
import com.drliki.MusicLi.data.preferences.AppLanguage
import com.drliki.MusicLi.data.preferences.AppThemeMode
import com.drliki.MusicLi.data.preferences.CarouselStyle
import com.drliki.MusicLi.data.preferences.DiscoverGradientColorMode
import com.drliki.MusicLi.data.preferences.DiscoverGradientStrength
import com.drliki.MusicLi.data.preferences.GenreCardStyle
import com.drliki.MusicLi.data.preferences.HomePlayQueueDisplayMode
import com.drliki.MusicLi.data.preferences.NowPlayingLayout
import com.drliki.MusicLi.data.preferences.PipAutoEnterMode
import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import com.drliki.MusicLi.data.preferences.PlayNextMode
import com.drliki.MusicLi.data.preferences.ScrollingTextScope
import com.drliki.MusicLi.data.preferences.ScrollingTextSpeed
import com.drliki.MusicLi.data.preferences.LibraryNavigationMode
import com.drliki.MusicLi.data.preferences.PreviousButtonBehavior
import com.drliki.MusicLi.data.preferences.SongTapAction
import com.drliki.MusicLi.data.preferences.SwipeToQueueAction
import com.drliki.MusicLi.data.preferences.DEFAULT_PLAY_PAUSE_FADE_DURATION_MS
import com.drliki.MusicLi.data.preferences.DEFAULT_LYRICS_DUET_LAYOUT_ENABLED
import com.drliki.MusicLi.data.preferences.DEFAULT_LYRICS_FONT_SIZE_SP
import com.drliki.MusicLi.data.preferences.DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS
import com.drliki.MusicLi.data.preferences.LyricsWordHighlightStyle
import com.drliki.MusicLi.data.preferences.ThemePreference
import com.drliki.MusicLi.data.preferences.ThemePreset
import com.drliki.MusicLi.data.preferences.InterfaceAppearance
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.utils.FolderArtworkSettingsCoordinator
import com.drliki.MusicLi.data.preferences.AlbumArtQuality
import com.drliki.MusicLi.data.preferences.AlbumArtColorAccuracy
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.data.preferences.CollagePattern
import com.drliki.MusicLi.data.preferences.FullPlayerLoadingTweaks
import com.drliki.MusicLi.data.preferences.ThemePreferencesRepository
import com.drliki.MusicLi.data.repository.LyricsRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import com.drliki.MusicLi.data.model.LyricsSourcePreference
import com.drliki.MusicLi.data.worker.SyncManager
import com.drliki.MusicLi.data.worker.SyncProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import com.drliki.MusicLi.di.AppScope
import javax.inject.Inject

import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.NavBarStyle
import com.drliki.MusicLi.data.preferences.LaunchTab
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.service.player.HiFiCapabilityChecker
import com.drliki.MusicLi.utils.AppLocaleManager
import java.io.File
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

data class SettingsUiState(
    val isLoadingDirectories: Boolean = false,
    val appLanguageTag: String = AppLanguage.SYSTEM.tag,
    val appThemeMode: String = AppThemeMode.FOLLOW_SYSTEM,
    val appIconStyle: AppIconStyle = AppIconStyle.default,
    val globalNowPlayingThemeEnabled: Boolean = false,
    val themePreset: String = ThemePreset.DEFAULT,
    val interfaceAppearance: InterfaceAppearance = InterfaceAppearance(),
    val playerThemePreference: String = ThemePreference.ALBUM_ART,
    val albumArtPaletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
    val albumArtColorAccuracy: Int = AlbumArtColorAccuracy.DEFAULT,
    val mockGenresEnabled: Boolean = false,
    val navBarCornerRadius: Int = 32,
    val navBarStyle: String = NavBarStyle.DEFAULT,
    val navBarCompactMode: Boolean = false,
    val carouselStyle: String = CarouselStyle.NO_PEEK,
    val libraryNavigationMode: String = LibraryNavigationMode.TAB_ROW,
    val launchTab: String = LaunchTab.HOME,
    val keepPlayingInBackground: Boolean = true,
    val keepScreenAwakeWhilePlaying: Boolean = false,
    val resumeOnHeadsetReconnect: Boolean = false,
    val bluetoothAutoPlay: Boolean = false,
    val bluetoothAutoPlaySource: String = com.drliki.MusicLi.data.preferences.BluetoothAutoPlaySource.LAST_QUEUE,
    val bluetoothAutoPlayPlaylists: List<BluetoothAutoPlayPlaylistOption> = emptyList(),
    val qsTilePlaySource: String = com.drliki.MusicLi.data.preferences.BluetoothAutoPlaySource.LAST_QUEUE,
    val showQueueHistory: Boolean = true,
    val isCrossfadeEnabled: Boolean = false,
    val smartCrossfadeEnabled: Boolean = false,
    val audioOutputMode: AudioOutputMode = AudioOutputMode.SYSTEM_DEFAULT,
    val pcmFloatOutputSupported: Boolean = true,
    val bitPerfectUsbOutputSupported: Boolean = false,
    val crossfadeDuration: Int = 2000,
    val playPauseFadeDurationMs: Int = DEFAULT_PLAY_PAUSE_FADE_DURATION_MS,
    val persistentShuffleEnabled: Boolean = false,
    val folderBackGestureNavigation: Boolean = true,
    val lyricsSourcePreference: LyricsSourcePreference = LyricsSourcePreference.EMBEDDED_FIRST,
    val autoScanLrcFiles: Boolean = false,
    val externalLyricsEnabled: Boolean = true,
    val externalArtistImagesEnabled: Boolean = true,
    val blockedDirectories: Set<String> = emptySet(),
    val appRebrandDialogShown: Boolean = false,
    val fullPlayerLoadingTweaks: FullPlayerLoadingTweaks = FullPlayerLoadingTweaks(),
    val showPlayerFileInfo: Boolean = true,
    val showScrollbar: Boolean = true,
    val albumArtQuality: AlbumArtQuality = AlbumArtQuality.MEDIUM,
    val albumArtCacheLimitMb: Int = 200,
    val tapBackgroundClosesPlayer: Boolean = false,
    val miniPlayerSwipeToSkip: Boolean = false,
    val autoplayOnSkip: Boolean = true,
    val previousButtonBehavior: PreviousButtonBehavior = PreviousButtonBehavior.DEFAULT,
    val swipeToQueueAction: SwipeToQueueAction = SwipeToQueueAction.DEFAULT,
    val songTapAction: SongTapAction = SongTapAction.DEFAULT,
    val hapticsEnabled: Boolean = true,
    val immersiveLyricsEnabled: Boolean = false,
    val immersiveLyricsTimeout: Long = 4000L,
    val useAnimatedLyrics: Boolean = false,
    val animatedLyricsBlurEnabled: Boolean = true,
    val animatedLyricsBlurStrength: Float = 2.0f,
    val lyricsFontSizeSp: Float = DEFAULT_LYRICS_FONT_SIZE_SP,
    val lyricsWordHighlightStyle: LyricsWordHighlightStyle = LyricsWordHighlightStyle.DEFAULT,
    val lyricsDuetLayoutEnabled: Boolean = DEFAULT_LYRICS_DUET_LAYOUT_ENABLED,
    val showLyricsBackgroundVocals: Boolean = DEFAULT_SHOW_LYRICS_BACKGROUND_VOCALS,
    val backupInfoDismissed: Boolean = false,
    val isDataTransferInProgress: Boolean = false,
    val restorePlan: RestorePlan? = null,
    val backupHistory: ImmutableList<BackupHistoryEntry> = persistentListOf(),
    val backupValidationErrors: List<ValidationError> = emptyList(),
    val isInspectingBackup: Boolean = false,
    // Encrypted backup password prompt state
    val pendingEncryptedBackupUri: String? = null,
    val wrongBackupPassword: Boolean = false,
    val collagePattern: CollagePattern = CollagePattern.default,
    val collageAutoRotate: Boolean = false,
    val discoverItemCount: Int = 10,
    val discoverRefreshIntervalMinutes: Int = 5,
    val discoverAutoScroll: Boolean = true,
    val discoverShowAlbumName: Boolean = true,
    val discoverShowArtistName: Boolean = true,
    val discoverShowYear: Boolean = true,
    val discoverShowPlayButton: Boolean = true,
    val discoverShowNextButton: Boolean = true,
    val discoverShowQueueButton: Boolean = true,
    val discoverShowGradient: Boolean = true,
    val discoverShowBottomGradient: Boolean = true,
    val discoverShowTopGradient: Boolean = false,
    val discoverGradientStrength: DiscoverGradientStrength = DiscoverGradientStrength.default,
    val discoverGradientColorMode: DiscoverGradientColorMode = DiscoverGradientColorMode.default,
    val scrollingTextScope: ScrollingTextScope = ScrollingTextScope.default,
    val scrollingTextSpeed: ScrollingTextSpeed = ScrollingTextSpeed.default,
    val playNextMode: PlayNextMode = PlayNextMode.default,
    val minSongDuration: Int = 10000,
    val minTracksPerAlbum: Int = 1,
    val groupLocalAlbumsByTitle: Boolean = false,
    val minTracksPerArtist: Int = 1,
    val replayGainEnabled: Boolean = false,
    val replayGainUseAlbumGain: Boolean = false,
    val syncedVideoEnabled: Boolean = true,
    val preferredVideoQuality: Int = 720,
    val syncedVideoRankingMode: SyncedVideoRankingMode = SyncedVideoRankingMode.default,
    val hideStillArtVideos: Boolean = true,
    val videoCap30Fps: Boolean = false,
    val videoAllowSoftwareAv1: Boolean = false,
    val videoPreferredClient: com.drliki.MusicLi.data.video.PreferredYouTubeClient =
        com.drliki.MusicLi.data.video.PreferredYouTubeClient.AUTOMATIC,
    val videoSponsorBlockEnabled: Boolean = true,
    val videoEndBehavior: com.drliki.MusicLi.data.video.VideoEndBehavior =
        com.drliki.MusicLi.data.video.VideoEndBehavior.ASK,
    val onlineTagSearchEnabled: Boolean = true,
    val onlineTagLanguageAsGenre: Boolean = false,
    val pipAutoEnterMode: PipAutoEnterMode = PipAutoEnterMode.default,
    val pipShowLyrics: Boolean = true,
    val pipUseSeekButtons: Boolean = false,
    val showHomePlayQueue: Boolean = true,
    val homePlayQueueDisplayMode: HomePlayQueueDisplayMode = HomePlayQueueDisplayMode.default,
    val showHomeResumeQueues: Boolean = true,
    val multiQueueLruCap: Int = 25,
    val exploreSearchTapBehavior: ExploreSearchTapBehavior = ExploreSearchTapBehavior.ASK,
    val folderPlaylistLiveSyncDefault: Boolean = true,
    val defaultQueueFinishAction: QueueFinishAction = QueueFinishAction.STOP,
    val perQueuePlaybackSpeedEnabled: Boolean = true,
    val queuesNavigationMode: com.drliki.MusicLi.data.model.QueuesNavigationMode =
        com.drliki.MusicLi.data.model.QueuesNavigationMode.DEFAULT,
    val resumeQueueTileAction: com.drliki.MusicLi.data.model.ResumeQueueTileAction =
        com.drliki.MusicLi.data.model.ResumeQueueTileAction.DEFAULT,
    val exploreEnabled: Boolean = true,
    val exploreApiBaseUrl: String = UserPreferencesRepository.DEFAULT_EXPLORE_API_BASE_URL,
    val exploreStreamQuality: Int = 320,
    val exploreDownloadQuality: Int = 320,
    val exploreDownloadSubfolders: Boolean = true,
    val exploreDownloadLyrics: Boolean = true,
    val exploreDownloadLanguageAsGenre: Boolean = true,
    val exploreDownloadSafUri: String? = null,
    val chromecastEnabled: Boolean = true,
    val androidAutoEnabled: Boolean = true,
    val androidAutoOfflineOnly: Boolean = false,
    val lyricsTranslationTargetLang: String = "auto",
    val lyricsSearchStrategy: com.drliki.MusicLi.data.network.lyrics.providers.LyricsSearchStrategy =
        com.drliki.MusicLi.data.network.lyrics.providers.LyricsSearchStrategy.AUTO_FASTEST,
    val lyricsPreferSynced: Boolean = true,
    val enabledLyricsProviders: Set<com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId> =
        com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId.DEFAULT_ENABLED,
    val lyricsProviderOrder: List<com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId> =
        com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId.DEFAULT_ORDER,
    val lyricsRomanizationStyle: com.drliki.MusicLi.utils.romanize.RomanizationStyle =
        com.drliki.MusicLi.utils.romanize.RomanizationStyle.SING_ALONG,
    val lyricsRomanizedFirst: Boolean = false,
    val nowPlayingMiniLyricsEnabled: Boolean = true,
    val playerBackgroundBlurEnabled: Boolean = false,
    val playerBackgroundBlurRadius: Float = 28f,
    val nowPlayingLayout: NowPlayingLayout = NowPlayingLayout.default,
    val fullscreenPlayerEnabled: Boolean = false,
    val lyricsSheetBackdropBlurEnabled: Boolean = true,
    val appOverlayBlurEnabled: Boolean = false,
    val highRefreshRateEnabled: Boolean = false
)

data class FailedSongInfo(
    val id: String,
    val title: String,
    val artist: String
)

data class LyricsRefreshProgress(
    val totalSongs: Int = 0,
    val currentCount: Int = 0,
    val savedCount: Int = 0,
    val notFoundCount: Int = 0,
    val skippedCount: Int = 0,
    val isComplete: Boolean = false,
    val failedSongs: List<FailedSongInfo> = emptyList()
) {
    val hasProgress: Boolean get() = totalSongs > 0
    val progress: Float get() = if (totalSongs > 0) currentCount.toFloat() / totalSongs else 0f
    val hasFailedSongs: Boolean get() = failedSongs.isNotEmpty()
}

private sealed interface SettingsUiUpdate {
    data class Group1(
        val appRebrandDialogShown: Boolean,
        val appThemeMode: String,
        val playerThemePreference: String,
        val albumArtPaletteStyle: AlbumArtPaletteStyle,
        val albumArtColorAccuracy: Int,
        val mockGenresEnabled: Boolean,
        val navBarCornerRadius: Int,
        val navBarStyle: String,
        val navBarCompactMode: Boolean,
        val libraryNavigationMode: String,
        val carouselStyle: String,
        val launchTab: String,
        val showPlayerFileInfo: Boolean,
        val globalNowPlayingThemeEnabled: Boolean
    ) : SettingsUiUpdate
    
    data class Group2(
        val keepPlayingInBackground: Boolean,
        val resumeOnHeadsetReconnect: Boolean,
        val showQueueHistory: Boolean,
        val isCrossfadeEnabled: Boolean,
        val audioOutputMode: AudioOutputMode,
        val crossfadeDuration: Int,
        val persistentShuffleEnabled: Boolean,
        val folderBackGestureNavigation: Boolean,
        val lyricsSourcePreference: LyricsSourcePreference,
        val autoScanLrcFiles: Boolean,
        val blockedDirectories: Set<String>,
        val hapticsEnabled: Boolean,
        val immersiveLyricsEnabled: Boolean,
        val immersiveLyricsTimeout: Long,
        val animatedLyricsBlurEnabled: Boolean,
        val animatedLyricsBlurStrength: Float
    ) : SettingsUiUpdate
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val colorSchemeProcessor: ColorSchemeProcessor,
    private val syncManager: SyncManager,
    private val lyricsRepository: LyricsRepository,
    private val musicRepository: MusicRepository,
    private val playlistPreferencesRepository: com.drliki.MusicLi.data.preferences.PlaylistPreferencesRepository,
    private val backupManager: BackupManager,
    private val multiQueueRepository: com.drliki.MusicLi.data.repository.MultiQueueRepository,
    private val folderArtworkSettingsCoordinator: FolderArtworkSettingsCoordinator,
    @ApplicationContext private val context: Context,
    @AppScope private val appScope: CoroutineScope
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private val pcmFloatOutputSupported = HiFiCapabilityChecker.isSupported()
    private val bitPerfectUsbOutputSupported =
        AudioOutputMode.isBitPerfectUsbAvailable(pcmFloatSupported = pcmFloatOutputSupported)

    private val fileExplorerStateHolder = FileExplorerStateHolder(userPreferencesRepository, viewModelScope, context)

    val currentPath = fileExplorerStateHolder.currentPath
    val currentDirectoryChildren = fileExplorerStateHolder.currentDirectoryChildren
    val blockedDirectories = fileExplorerStateHolder.blockedDirectories
    val availableStorages = fileExplorerStateHolder.availableStorages
    val selectedStorageIndex = fileExplorerStateHolder.selectedStorageIndex
    val isLoadingDirectories = fileExplorerStateHolder.isLoading
    val isExplorerPriming = fileExplorerStateHolder.isPrimingExplorer
    val isExplorerReady = fileExplorerStateHolder.isExplorerReady
    val isCurrentDirectoryResolved = fileExplorerStateHolder.isCurrentDirectoryResolved
    val allAudioFolders = fileExplorerStateHolder.allAudioFolders
    val isLoadingAllAudioFolders = fileExplorerStateHolder.isLoadingAllAudioFolders
    private var hasPendingDirectoryRuleChanges = false
    private var latestDirectoryRuleUpdateJob: Job? = null

    val isSyncing: StateFlow<Boolean> = syncManager.isSyncing
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val syncProgress: StateFlow<SyncProgress> = syncManager.syncProgress
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SyncProgress()
        )

    private val _dataTransferEvents = Channel<String>(Channel.BUFFERED)
    val dataTransferEvents: Flow<String> = _dataTransferEvents.receiveAsFlow()

    init {
        viewModelScope.launch {
            backupManager.getBackupHistory().collect { history ->
                _uiState.update { it.copy(backupHistory = history.toImmutableList()) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.bluetoothAutoPlayFlow.collect { enabled ->
                _uiState.update { it.copy(bluetoothAutoPlay = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.bluetoothAutoPlaySourceFlow.collect { source ->
                _uiState.update { it.copy(bluetoothAutoPlaySource = source) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.qsTilePlaySourceFlow.collect { source ->
                _uiState.update { it.copy(qsTilePlaySource = source) }
            }
        }

        viewModelScope.launch {
            playlistPreferencesRepository.userPlaylistsFlow.collect { playlists ->
                _uiState.update { state ->
                    state.copy(
                        bluetoothAutoPlayPlaylists = playlists
                            .filter { !it.isQueueGenerated }
                            .map { BluetoothAutoPlayPlaylistOption(id = it.id, name = it.name) }
                    )
                }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.collagePatternFlow.collect { pattern ->
                _uiState.update { it.copy(collagePattern = pattern) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.collageAutoRotateFlow.collect { autoRotate ->
                _uiState.update { it.copy(collageAutoRotate = autoRotate) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverItemCountFlow.collect { count ->
                _uiState.update { it.copy(discoverItemCount = count) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverRefreshIntervalMinutesFlow.collect { interval ->
                _uiState.update { it.copy(discoverRefreshIntervalMinutes = interval) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverAutoScrollFlow.collect { autoScroll ->
                _uiState.update { it.copy(discoverAutoScroll = autoScroll) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowAlbumNameFlow.collect { show ->
                _uiState.update { it.copy(discoverShowAlbumName = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowArtistNameFlow.collect { show ->
                _uiState.update { it.copy(discoverShowArtistName = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowYearFlow.collect { show ->
                _uiState.update { it.copy(discoverShowYear = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowPlayButtonFlow.collect { show ->
                _uiState.update { it.copy(discoverShowPlayButton = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowNextButtonFlow.collect { show ->
                _uiState.update { it.copy(discoverShowNextButton = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowQueueButtonFlow.collect { show ->
                _uiState.update { it.copy(discoverShowQueueButton = show) }
            }
        }

        viewModelScope.launch {
            themePreferencesRepository.appIconStyleFlow.collect { style ->
                _uiState.update { it.copy(appIconStyle = style) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowGradientFlow.collect { show ->
                _uiState.update { it.copy(discoverShowGradient = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowBottomGradientFlow.collect { show ->
                _uiState.update { it.copy(discoverShowBottomGradient = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverShowTopGradientFlow.collect { show ->
                _uiState.update { it.copy(discoverShowTopGradient = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverGradientStrengthFlow.collect { strength ->
                _uiState.update { it.copy(discoverGradientStrength = strength) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.discoverGradientColorModeFlow.collect { mode ->
                _uiState.update { it.copy(discoverGradientColorMode = mode) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.scrollingTextScopeFlow.collect { scope ->
                _uiState.update { it.copy(scrollingTextScope = scope) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.scrollingTextSpeedFlow.collect { speed ->
                _uiState.update { it.copy(scrollingTextSpeed = speed) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.playNextModeFlow.collect { mode ->
                _uiState.update { it.copy(playNextMode = mode) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.showHomePlayQueueFlow.collect { show ->
                _uiState.update { it.copy(showHomePlayQueue = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.homePlayQueueDisplayModeFlow.collect { mode ->
                _uiState.update { it.copy(homePlayQueueDisplayMode = mode) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.showHomeResumeQueuesFlow.collect { show ->
                _uiState.update { it.copy(showHomeResumeQueues = show) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.multiQueueLruCapFlow.collect { cap ->
                _uiState.update { it.copy(multiQueueLruCap = cap) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreSearchTapBehaviorFlow.collect { behavior ->
                _uiState.update { it.copy(exploreSearchTapBehavior = behavior) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.folderPlaylistLiveSyncDefaultFlow.collect { liveSync ->
                _uiState.update { it.copy(folderPlaylistLiveSyncDefault = liveSync) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.defaultQueueFinishActionFlow.collect { action ->
                _uiState.update { it.copy(defaultQueueFinishAction = action) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.perQueuePlaybackSpeedEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(perQueuePlaybackSpeedEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.queuesNavigationModeFlow.collect { mode ->
                _uiState.update { it.copy(queuesNavigationMode = mode) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.resumeQueueTileActionFlow.collect { action ->
                _uiState.update { it.copy(resumeQueueTileAction = action) }
            }
        }

        viewModelScope.launch {
            themePreferencesRepository.themePresetFlow.collect { preset ->
                _uiState.update { it.copy(themePreset = preset) }
            }
        }
        viewModelScope.launch {
            themePreferencesRepository.interfaceAppearanceFlow.collect { appearance ->
                _uiState.update { it.copy(interfaceAppearance = appearance) }
            }
        }
    }

    private val _dataTransferProgress = MutableStateFlow<BackupTransferProgressUpdate?>(null)
    val dataTransferProgress: StateFlow<BackupTransferProgressUpdate?> = _dataTransferProgress.asStateFlow()

    init {
        _uiState.update {
            it.copy(
                pcmFloatOutputSupported = pcmFloatOutputSupported,
                bitPerfectUsbOutputSupported = bitPerfectUsbOutputSupported,
                appLanguageTag = AppLocaleManager.currentLanguageTag(context)
            )
        }

        viewModelScope.launch {
            combine<Any?, SettingsUiUpdate.Group1>(
                userPreferencesRepository.appRebrandDialogShownFlow,
                themePreferencesRepository.appThemeModeFlow,
                themePreferencesRepository.playerThemePreferenceFlow,
                themePreferencesRepository.albumArtPaletteStyleFlow,
                themePreferencesRepository.albumArtColorAccuracyFlow,
                userPreferencesRepository.mockGenresEnabledFlow,
                userPreferencesRepository.navBarCornerRadiusFlow,
                userPreferencesRepository.navBarStyleFlow,
                userPreferencesRepository.navBarCompactModeFlow,
                userPreferencesRepository.libraryNavigationModeFlow,
                userPreferencesRepository.carouselStyleFlow,
                userPreferencesRepository.launchTabFlow,
                userPreferencesRepository.showPlayerFileInfoFlow,
                themePreferencesRepository.globalNowPlayingThemeEnabledFlow
            ) { values ->
                SettingsUiUpdate.Group1(
                    appRebrandDialogShown = values[0] as Boolean,
                    appThemeMode = values[1] as String,
                    playerThemePreference = values[2] as String,
                    albumArtPaletteStyle = values[3] as AlbumArtPaletteStyle,
                    albumArtColorAccuracy = values[4] as Int,
                    mockGenresEnabled = values[5] as Boolean,
                    navBarCornerRadius = values[6] as Int,
                    navBarStyle = values[7] as String,
                    navBarCompactMode = values[8] as Boolean,
                    libraryNavigationMode = values[9] as String,
                    carouselStyle = values[10] as String,
                    launchTab = values[11] as String,
                    showPlayerFileInfo = values[12] as Boolean,
                    globalNowPlayingThemeEnabled = values[13] as Boolean
                )
            }.collect { update ->
                _uiState.update { state ->
                    state.copy(
                        appRebrandDialogShown = update.appRebrandDialogShown,
                        appThemeMode = update.appThemeMode,
                        playerThemePreference = update.playerThemePreference,
                        albumArtPaletteStyle = update.albumArtPaletteStyle,
                        albumArtColorAccuracy = update.albumArtColorAccuracy,
                        mockGenresEnabled = update.mockGenresEnabled,
                        navBarCornerRadius = update.navBarCornerRadius,
                        navBarStyle = update.navBarStyle,
                        navBarCompactMode = update.navBarCompactMode,
                        libraryNavigationMode = update.libraryNavigationMode,
                        carouselStyle = update.carouselStyle,
                        launchTab = update.launchTab,
                        showPlayerFileInfo = update.showPlayerFileInfo,
                        globalNowPlayingThemeEnabled = update.globalNowPlayingThemeEnabled
                    )
                }
            }
        }
        
        viewModelScope.launch {
            combine<Any?, SettingsUiUpdate.Group2>(
                userPreferencesRepository.keepPlayingInBackgroundFlow,
                userPreferencesRepository.resumeOnHeadsetReconnectFlow,
                userPreferencesRepository.showQueueHistoryFlow,
                userPreferencesRepository.isCrossfadeEnabledFlow,
                userPreferencesRepository.audioOutputModeFlow,
                userPreferencesRepository.crossfadeDurationFlow,
                userPreferencesRepository.persistentShuffleEnabledFlow,
                userPreferencesRepository.folderBackGestureNavigationFlow,
                userPreferencesRepository.lyricsSourcePreferenceFlow,
                userPreferencesRepository.autoScanLrcFilesFlow,
                userPreferencesRepository.blockedDirectoriesFlow,
                userPreferencesRepository.hapticsEnabledFlow,
                userPreferencesRepository.immersiveLyricsEnabledFlow,
                userPreferencesRepository.immersiveLyricsTimeoutFlow,
                userPreferencesRepository.animatedLyricsBlurEnabledFlow,
                userPreferencesRepository.animatedLyricsBlurStrengthFlow
            ) { values ->
                val requestedAudioOutputMode = values[4] as AudioOutputMode
                SettingsUiUpdate.Group2(
                    keepPlayingInBackground = values[0] as Boolean,
                    resumeOnHeadsetReconnect = values[1] as Boolean,
                    showQueueHistory = values[2] as Boolean,
                    isCrossfadeEnabled = values[3] as Boolean,
                    audioOutputMode = supportedOrDefault(requestedAudioOutputMode),
                    crossfadeDuration = values[5] as Int,
                    persistentShuffleEnabled = values[6] as Boolean,
                    folderBackGestureNavigation = values[7] as Boolean,
                    lyricsSourcePreference = values[8] as LyricsSourcePreference,
                    autoScanLrcFiles = values[9] as Boolean,
                    blockedDirectories = @Suppress("UNCHECKED_CAST") (values[10] as Set<String>),
                    hapticsEnabled = values[11] as Boolean,
                    immersiveLyricsEnabled = values[12] as Boolean,
                    immersiveLyricsTimeout = values[13] as Long,
                    animatedLyricsBlurEnabled = values[14] as Boolean,
                    animatedLyricsBlurStrength = values[15] as Float
                )
            }.collect { update ->
                _uiState.update { state ->
                    state.copy(
                        keepPlayingInBackground = update.keepPlayingInBackground,
                        resumeOnHeadsetReconnect = update.resumeOnHeadsetReconnect,
                        showQueueHistory = update.showQueueHistory,
                        isCrossfadeEnabled = update.isCrossfadeEnabled,
                        audioOutputMode = update.audioOutputMode,
                        crossfadeDuration = update.crossfadeDuration,
                        persistentShuffleEnabled = update.persistentShuffleEnabled,
                        folderBackGestureNavigation = update.folderBackGestureNavigation,
                        lyricsSourcePreference = update.lyricsSourcePreference,
                        autoScanLrcFiles = update.autoScanLrcFiles,
                        blockedDirectories = update.blockedDirectories,
                        hapticsEnabled = update.hapticsEnabled,
                        immersiveLyricsEnabled = update.immersiveLyricsEnabled,
                        immersiveLyricsTimeout = update.immersiveLyricsTimeout,
                        animatedLyricsBlurEnabled = update.animatedLyricsBlurEnabled,
                        animatedLyricsBlurStrength = update.animatedLyricsBlurStrength
                    )
                }
            }
        }
        
        viewModelScope.launch {
            userPreferencesRepository.smartCrossfadeEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(smartCrossfadeEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.playPauseFadeDurationMsFlow.collect { durationMs ->
                _uiState.update { it.copy(playPauseFadeDurationMs = durationMs) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.keepScreenAwakeWhilePlayingFlow.collect { enabled ->
                _uiState.update { it.copy(keepScreenAwakeWhilePlaying = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.nowPlayingLayoutFlow.collect { layout ->
                _uiState.update { it.copy(nowPlayingLayout = layout) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.fullscreenPlayerEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(fullscreenPlayerEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.playerBackgroundBlurEnabledFlow,
                userPreferencesRepository.playerBackgroundBlurRadiusFlow,
                userPreferencesRepository.lyricsSheetBackdropBlurEnabledFlow,
                userPreferencesRepository.appOverlayBlurEnabledFlow,
                userPreferencesRepository.highRefreshRateEnabledFlow
            ) { playerBlur, blurRadius, lyricsBackdropBlur, overlayBlur, highRefreshRate ->
                arrayOf<Any>(playerBlur, blurRadius, lyricsBackdropBlur, overlayBlur, highRefreshRate)
            }.collect { vals ->
                _uiState.update {
                    it.copy(
                        playerBackgroundBlurEnabled = vals[0] as Boolean,
                        playerBackgroundBlurRadius = vals[1] as Float,
                        lyricsSheetBackdropBlurEnabled = vals[2] as Boolean,
                        appOverlayBlurEnabled = vals[3] as Boolean,
                        highRefreshRateEnabled = vals[4] as Boolean
                    )
                }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.fullPlayerLoadingTweaksFlow.collect { tweaks ->
                _uiState.update { it.copy(fullPlayerLoadingTweaks = tweaks) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.useAnimatedLyricsFlow.collect { enabled ->
                _uiState.update { it.copy(useAnimatedLyrics = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsFontSizeFlow.collect { fontSizeSp ->
                _uiState.update { it.copy(lyricsFontSizeSp = fontSizeSp) }
            }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.lyricsWordHighlightStyleFlow,
                userPreferencesRepository.lyricsDuetLayoutEnabledFlow,
                userPreferencesRepository.showLyricsBackgroundVocalsFlow
            ) { highlightStyle, duetLayoutEnabled, showBackgroundVocals ->
                Triple(highlightStyle, duetLayoutEnabled, showBackgroundVocals)
            }.collect { (highlightStyle, duetLayoutEnabled, showBackgroundVocals) ->
                _uiState.update {
                    it.copy(
                        lyricsWordHighlightStyle = highlightStyle,
                        lyricsDuetLayoutEnabled = duetLayoutEnabled,
                        showLyricsBackgroundVocals = showBackgroundVocals
                    )
                }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.externalLyricsEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(externalLyricsEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.externalArtistImagesEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(externalArtistImagesEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.backupInfoDismissedFlow.collect { dismissed ->
                _uiState.update { it.copy(backupInfoDismissed = dismissed) }
            }
        }

        viewModelScope.launch {
            fileExplorerStateHolder.isLoading.collect { loading ->
                _uiState.update { it.copy(isLoadingDirectories = loading) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.albumArtQualityFlow.collect { quality ->
                _uiState.update { it.copy(albumArtQuality = quality) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.albumArtCacheLimitMbFlow.collect { limitMb ->
                _uiState.update { it.copy(albumArtCacheLimitMb = limitMb) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.tapBackgroundClosesPlayerFlow.collect { enabled ->
                _uiState.update { it.copy(tapBackgroundClosesPlayer = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.miniPlayerSwipeToSkipFlow.collect { enabled ->
                _uiState.update { it.copy(miniPlayerSwipeToSkip = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.autoplayOnSkipFlow.collect { enabled ->
                _uiState.update { it.copy(autoplayOnSkip = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.previousButtonBehaviorFlow.collect { behavior ->
                _uiState.update { it.copy(previousButtonBehavior = behavior) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.swipeToQueueActionFlow.collect { action ->
                _uiState.update { it.copy(swipeToQueueAction = action) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.songTapActionFlow.collect { action ->
                _uiState.update { it.copy(songTapAction = action) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.minSongDurationFlow.collect { duration ->
                _uiState.update { it.copy(minSongDuration = duration) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.minTracksPerAlbumFlow.collect { minTracks ->
                _uiState.update { it.copy(minTracksPerAlbum = minTracks) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.groupLocalAlbumsByTitleFlow.collect { enabled ->
                _uiState.update { it.copy(groupLocalAlbumsByTitle = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.minTracksPerArtistFlow.collect { minTracks ->
                _uiState.update { it.copy(minTracksPerArtist = minTracks) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.replayGainEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(replayGainEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.replayGainUseAlbumGainFlow.collect { useAlbum ->
                _uiState.update { it.copy(replayGainUseAlbumGain = useAlbum) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.showScrollbarFlow.collect { enabled ->
                _uiState.update { it.copy(showScrollbar = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.syncedVideoEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(syncedVideoEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.preferredVideoQualityFlow.collect { quality ->
                _uiState.update { it.copy(preferredVideoQuality = quality ?: -1) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.syncedVideoRankingModeFlow.collect { mode ->
                _uiState.update { it.copy(syncedVideoRankingMode = mode) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.hideStillArtVideosFlow.collect { hide ->
                _uiState.update { it.copy(hideStillArtVideos = hide) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.videoCap30FpsFlow.collect { enabled ->
                _uiState.update { it.copy(videoCap30Fps = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.videoAllowSoftwareAv1Flow.collect { enabled ->
                _uiState.update { it.copy(videoAllowSoftwareAv1 = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.videoPreferredClientFlow.collect { client ->
                _uiState.update { it.copy(videoPreferredClient = client) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.videoSponsorBlockEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(videoSponsorBlockEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.videoEndBehaviorFlow.collect { behavior ->
                _uiState.update { it.copy(videoEndBehavior = behavior) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.pipUseSeekButtonsFlow.collect { enabled ->
                _uiState.update { it.copy(pipUseSeekButtons = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.onlineTagSearchEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(onlineTagSearchEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.onlineTagLanguageAsGenreFlow.collect { enabled ->
                _uiState.update { it.copy(onlineTagLanguageAsGenre = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.pipAutoEnterModeFlow.collect { mode ->
                _uiState.update { it.copy(pipAutoEnterMode = mode) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.pipShowLyricsFlow.collect { enabled ->
                _uiState.update { it.copy(pipShowLyrics = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreApiBaseUrlFlow.collect { url ->
                _uiState.update { it.copy(exploreApiBaseUrl = url) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreStreamQualityFlow.collect { kbps ->
                _uiState.update { it.copy(exploreStreamQuality = kbps) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsTranslationTargetLangFlow.collect { lang ->
                _uiState.update { it.copy(lyricsTranslationTargetLang = lang) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreDownloadQualityFlow.collect { kbps ->
                _uiState.update { it.copy(exploreDownloadQuality = kbps) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreDownloadSubfoldersFlow.collect { enabled ->
                _uiState.update { it.copy(exploreDownloadSubfolders = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreDownloadLyricsFlow.collect { enabled ->
                _uiState.update { it.copy(exploreDownloadLyrics = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreDownloadSafUriFlow.collect { uri ->
                _uiState.update { it.copy(exploreDownloadSafUri = uri) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(exploreEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.exploreDownloadLanguageAsGenreFlow.collect { enabled ->
                _uiState.update { it.copy(exploreDownloadLanguageAsGenre = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.chromecastEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(chromecastEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.androidAutoEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(androidAutoEnabled = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.androidAutoOfflineOnlyFlow.collect { enabled ->
                _uiState.update { it.copy(androidAutoOfflineOnly = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsSearchStrategyFlow.collect { strategy ->
                _uiState.update { it.copy(lyricsSearchStrategy = strategy) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsPreferSyncedFlow.collect { enabled ->
                _uiState.update { it.copy(lyricsPreferSynced = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.enabledLyricsProvidersFlow.collect { enabled ->
                _uiState.update { it.copy(enabledLyricsProviders = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsProviderOrderFlow.collect { order ->
                _uiState.update { it.copy(lyricsProviderOrder = order) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsRomanizationStyleFlow.collect { style ->
                com.drliki.MusicLi.utils.MultiLangRomanizer.preferredIndicStyle = style
                _uiState.update { it.copy(lyricsRomanizationStyle = style) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.lyricsRomanizedFirstFlow.collect { enabled ->
                _uiState.update { it.copy(lyricsRomanizedFirst = enabled) }
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.nowPlayingMiniLyricsEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(nowPlayingMiniLyricsEnabled = enabled) }
            }
        }
    }

    fun setAppRebrandDialogShown(wasShown: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAppRebrandDialogShown(wasShown)
        }
    }

    // Directory rules are committed as the user leaves the excluded-directories screen,
    // which pops that destination and clears this view model in the same frame. Running the
    // write and the follow-up rescan on the application scope keeps them from being
    // cancelled halfway, which would drop the user's exclusions.
    fun toggleDirectoryAllowed(file: File) {
        hasPendingDirectoryRuleChanges = true
        latestDirectoryRuleUpdateJob = appScope.launch(Dispatchers.Main.immediate) {
            fileExplorerStateHolder.toggleDirectoryAllowed(file)
        }
    }

    fun applyPendingDirectoryRuleChanges() {
        if (!hasPendingDirectoryRuleChanges) return
        hasPendingDirectoryRuleChanges = false
        val pendingUpdate = latestDirectoryRuleUpdateJob
        appScope.launch {
            pendingUpdate?.join()
            syncManager.forceRefresh()
        }
    }

    // A system Back or predictive-back swipe at the explorer root pops the destination
    // without going through Done; committing here keeps that exit path from losing changes.
    override fun onCleared() {
        applyPendingDirectoryRuleChanges()
        super.onCleared()
    }

    fun loadDirectory(file: File) {
        fileExplorerStateHolder.loadDirectory(file)
    }

    fun primeExplorer() {
        fileExplorerStateHolder.primeExplorerRoot()
    }

    fun openExplorer() {
        fileExplorerStateHolder.openExplorerRoot()
    }

    fun navigateUp() {
        fileExplorerStateHolder.navigateUp()
    }

    fun refreshExplorer() {
        fileExplorerStateHolder.refreshCurrentDirectory()
    }

    fun loadAllAudioFolders(forceRefresh: Boolean = false) {
        fileExplorerStateHolder.loadAllAudioFolders(forceRefresh)
    }

    fun selectStorage(index: Int) {
        fileExplorerStateHolder.selectStorage(index)
    }

    fun refreshAvailableStorages() {
        fileExplorerStateHolder.refreshAvailableStorages()
    }

    fun isAtRoot(): Boolean = fileExplorerStateHolder.isAtRoot()

    fun explorerRoot(): File = fileExplorerStateHolder.rootDirectory()

    fun setPlayerThemePreference(preference: String) {
        viewModelScope.launch {
            themePreferencesRepository.setPlayerThemePreference(preference)
        }
    }

    fun setGlobalNowPlayingThemeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferencesRepository.setGlobalNowPlayingThemeEnabled(enabled)
        }
    }

    fun setThemePreset(preset: String) {
        viewModelScope.launch {
            themePreferencesRepository.setThemePreset(preset)
        }
    }

    fun setUseSystemFont(enabled: Boolean) {
        viewModelScope.launch { themePreferencesRepository.setUseSystemFont(enabled) }
    }

    fun setInterfaceScale(scalePercent: Int) {
        viewModelScope.launch { themePreferencesRepository.setInterfaceScale(scalePercent) }
    }

    fun setAlbumArtPaletteStyle(style: AlbumArtPaletteStyle) {
        viewModelScope.launch {
            themePreferencesRepository.setAlbumArtPaletteStyle(style)
        }
    }

    fun setAlbumArtPaletteSettings(
        style: AlbumArtPaletteStyle,
        accuracyLevel: Int
    ) {
        viewModelScope.launch {
            themePreferencesRepository.setAlbumArtPaletteSettings(style, accuracyLevel)
        }
    }

    suspend fun getAlbumArtPalettePreview(
        uriString: String,
        style: AlbumArtPaletteStyle,
        accuracyLevel: Int
    ): ColorSchemePair? {
        return colorSchemeProcessor.getPreviewColorScheme(
            albumArtUri = uriString,
            paletteStyle = style,
            colorAccuracyLevel = accuracyLevel
        )
    }

    fun setCollagePattern(pattern: CollagePattern) {
        viewModelScope.launch {
            userPreferencesRepository.setCollagePattern(pattern)
        }
    }

    fun setCollageAutoRotate(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setCollageAutoRotate(enabled)
        }
    }

    fun setDiscoverItemCount(count: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverItemCount(count)
        }
    }

    fun setDiscoverRefreshIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverRefreshIntervalMinutes(minutes)
        }
    }

    fun setDiscoverAutoScroll(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverAutoScroll(enabled)
        }
    }

    fun setDiscoverShowAlbumName(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowAlbumName(enabled)
        }
    }

    fun setDiscoverShowArtistName(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowArtistName(enabled)
        }
    }

    fun setDiscoverShowYear(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowYear(enabled)
        }
    }

    fun setDiscoverShowPlayButton(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowPlayButton(enabled)
        }
    }

    fun setDiscoverShowNextButton(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowNextButton(enabled)
        }
    }

    fun setDiscoverShowQueueButton(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowQueueButton(enabled)
        }
    }

    fun setAppIconStyle(style: AppIconStyle) {
        viewModelScope.launch {
            themePreferencesRepository.setAppIconStyle(style)
        }
    }

    fun setDiscoverShowGradient(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowGradient(enabled)
        }
    }

    fun setDiscoverShowBottomGradient(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowBottomGradient(enabled)
        }
    }

    fun setDiscoverShowTopGradient(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverShowTopGradient(enabled)
        }
    }

    fun setDiscoverGradientStrength(strength: DiscoverGradientStrength) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverGradientStrength(strength)
        }
    }

    fun setDiscoverGradientColorMode(mode: DiscoverGradientColorMode) {
        viewModelScope.launch {
            userPreferencesRepository.setDiscoverGradientColorMode(mode)
        }
    }

    fun setScrollingTextScope(scope: ScrollingTextScope) {
        viewModelScope.launch {
            userPreferencesRepository.setScrollingTextScope(scope)
        }
    }

    fun setScrollingTextSpeed(speed: ScrollingTextSpeed) {
        viewModelScope.launch {
            userPreferencesRepository.setScrollingTextSpeed(speed)
        }
    }

    fun setPlayNextMode(mode: PlayNextMode) {
        viewModelScope.launch {
            userPreferencesRepository.setPlayNextMode(mode)
        }
    }

    fun setShowHomePlayQueue(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowHomePlayQueue(enabled)
        }
    }

    fun setHomePlayQueueDisplayMode(mode: HomePlayQueueDisplayMode) {
        viewModelScope.launch {
            userPreferencesRepository.setHomePlayQueueDisplayMode(mode)
        }
    }

    fun setShowHomeResumeQueues(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowHomeResumeQueues(enabled)
        }
    }

    fun setMultiQueueLruCap(cap: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setMultiQueueLruCap(cap)
            multiQueueRepository.enforceLruCap(cap)
        }
    }

    fun setExploreSearchTapBehavior(behavior: ExploreSearchTapBehavior) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreSearchTapBehavior(behavior)
        }
    }

    fun setFolderPlaylistLiveSyncDefault(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFolderPlaylistLiveSyncDefault(enabled)
        }
    }

    fun setDefaultQueueFinishAction(action: QueueFinishAction) {
        viewModelScope.launch {
            userPreferencesRepository.setDefaultQueueFinishAction(action)
        }
    }

    fun setPerQueuePlaybackSpeedEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPerQueuePlaybackSpeedEnabled(enabled)
        }
    }

    fun setQueuesNavigationMode(mode: com.drliki.MusicLi.data.model.QueuesNavigationMode) {
        viewModelScope.launch {
            userPreferencesRepository.setQueuesNavigationMode(mode)
        }
    }

    fun setResumeQueueTileAction(action: com.drliki.MusicLi.data.model.ResumeQueueTileAction) {
        viewModelScope.launch {
            userPreferencesRepository.setResumeQueueTileAction(action)
        }
    }

    fun setAppLanguage(languageTag: String) {
        val normalized = AppLanguage.normalize(languageTag)
        AppLocaleManager.applyLanguage(context, normalized)
        _uiState.update { it.copy(appLanguageTag = normalized) }
    }

    fun setAppThemeMode(mode: String) {
        viewModelScope.launch {
            themePreferencesRepository.setAppThemeMode(mode)
        }
    }

    fun setNavBarStyle(style: String) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarStyle(style)
        }
    }

    fun setNavBarCompactMode(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarCompactMode(enabled)
        }
    }

    fun setShowScrollbar(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowScrollbar(enabled)
        }
    }

    fun setLibraryNavigationMode(mode: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLibraryNavigationMode(mode)
        }
    }

    fun setCarouselStyle(style: String) {
        viewModelScope.launch {
            userPreferencesRepository.setCarouselStyle(style)
        }
    }

    fun setShowPlayerFileInfo(show: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowPlayerFileInfo(show)
        }
    }

    fun setLaunchTab(tab: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLaunchTab(tab)
        }
    }

    fun setKeepPlayingInBackground(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setKeepPlayingInBackground(enabled)
        }
    }

    fun setKeepScreenAwakeWhilePlaying(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setKeepScreenAwakeWhilePlaying(enabled)
        }
    }

    fun setQsTilePlaySource(source: String) {
        viewModelScope.launch {
            userPreferencesRepository.setQsTilePlaySource(source)
        }
    }

    fun setBluetoothAutoPlaySource(source: String) {
        viewModelScope.launch {
            userPreferencesRepository.setBluetoothAutoPlaySource(source)
        }
    }

    fun setBluetoothAutoPlay(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setBluetoothAutoPlay(enabled)
        }
    }

    fun setResumeOnHeadsetReconnect(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setResumeOnHeadsetReconnect(enabled)
        }
    }

    fun setAudioOutputMode(mode: AudioOutputMode) {
        viewModelScope.launch {
            userPreferencesRepository.setAudioOutputMode(supportedOrDefault(mode))
        }
    }

    private fun supportedOrDefault(mode: AudioOutputMode): AudioOutputMode = when {
        mode == AudioOutputMode.PCM_FLOAT && !pcmFloatOutputSupported -> AudioOutputMode.SYSTEM_DEFAULT
        mode == AudioOutputMode.BIT_PERFECT_USB && !bitPerfectUsbOutputSupported -> AudioOutputMode.SYSTEM_DEFAULT
        else -> mode
    }

    fun setShowQueueHistory(show: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowQueueHistory(show)
        }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setCrossfadeEnabled(enabled)
        }
    }

    fun setCrossfadeDuration(duration: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setCrossfadeDuration(duration)
        }
    }

    fun setPlayPauseFadeDurationMs(durationMs: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setPlayPauseFadeDurationMs(durationMs)
        }
    }

    fun setSmartCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setSmartCrossfadeEnabled(enabled)
        }
    }

    val playbackSpeed: StateFlow<Float> = userPreferencesRepository.playbackSpeedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.0f)

    fun setPlaybackSpeed(speed: Float) {
        viewModelScope.launch {
            userPreferencesRepository.setPlaybackSpeed(speed)
        }
    }

    fun setPersistentShuffleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPersistentShuffleEnabled(enabled)
        }
    }

    fun setFolderBackGestureNavigation(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFolderBackGestureNavigation(enabled)
        }
    }

    fun setLyricsSourcePreference(preference: LyricsSourcePreference) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsSourcePreference(preference)
        }
    }

    fun setAutoScanLrcFiles(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoScanLrcFiles(enabled)
        }
    }

    fun setExternalLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalLyricsEnabled(enabled)
        }
    }

    fun setExternalArtistImagesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExternalArtistImagesEnabled(enabled)
        }
    }

    fun setDelayAllFullPlayerContent(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayAllFullPlayerContent(enabled)
        }
    }

    fun setDelayAlbumCarousel(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayAlbumCarousel(enabled)
        }
    }

    fun setDelaySongMetadata(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelaySongMetadata(enabled)
        }
    }

    fun setDelayProgressBar(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayProgressBar(enabled)
        }
    }

    fun setDelayControls(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDelayControls(enabled)
        }
    }

    fun setFullPlayerPlaceholders(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerPlaceholders(enabled)
            if (!enabled) {
                userPreferencesRepository.setTransparentPlaceholders(false)
            }
        }
    }

    fun setTransparentPlaceholders(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTransparentPlaceholders(enabled)
        }
    }

    fun setFullPlayerPlaceholdersOnClose(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerPlaceholdersOnClose(enabled)
        }
    }

    fun setFullPlayerSwitchOnDragRelease(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerSwitchOnDragRelease(enabled)
        }
    }

    fun setFullPlayerAppearThreshold(thresholdPercent: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerAppearThreshold(thresholdPercent)
        }
    }

    fun setFullPlayerCloseThreshold(thresholdPercent: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setFullPlayerCloseThreshold(thresholdPercent)
        }
    }

    fun setUseAnimatedLyrics(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUseAnimatedLyrics(enabled)
        }
    }

    fun setAnimatedLyricsBlurEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAnimatedLyricsBlurEnabled(enabled)
        }
    }

    fun setLyricsFontSize(fontSizeSp: Float) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsFontSize(fontSizeSp)
        }
    }

    fun setAnimatedLyricsBlurStrength(strength: Float) {
        viewModelScope.launch {
            userPreferencesRepository.setAnimatedLyricsBlurStrength(strength)
        }
    }

    fun setLyricsWordHighlightStyle(style: LyricsWordHighlightStyle) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsWordHighlightStyle(style)
        }
    }

    fun setLyricsDuetLayoutEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsDuetLayoutEnabled(enabled)
        }
    }

    fun setShowLyricsBackgroundVocals(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setShowLyricsBackgroundVocals(enabled)
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            syncManager.forceRefresh()
        }
    }




    /**
     * Performs a full library rescan - rescans all files from scratch.
     * Use when songs are missing or metadata is incorrect.
     */
    fun fullSyncLibrary() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            syncManager.fullSync()
        }
    }

    fun setMinSongDuration(durationMs: Int) {
        viewModelScope.launch {
            if (durationMs == _uiState.value.minSongDuration) return@launch
            userPreferencesRepository.setMinSongDuration(durationMs)
            syncManager.fullSync(deepScan = false)
        }
    }

    fun setMinTracksPerAlbum(minTracks: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setMinTracksPerAlbum(minTracks)
        }
    }

    fun setGroupLocalAlbumsByTitle(enabled: Boolean) {
        appScope.launch(Dispatchers.Main.immediate) {
            userPreferencesRepository.setGroupLocalAlbumsByTitle(enabled)
            syncManager.forceRefresh()
        }
    }

    fun setMinTracksPerArtist(minTracks: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setMinTracksPerArtist(minTracks)
        }
    }

    fun setReplayGainEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setReplayGainEnabled(enabled)
        }
    }

    fun setReplayGainUseAlbumGain(useAlbumGain: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setReplayGainUseAlbumGain(useAlbumGain)
        }
    }

    fun setSyncedVideoEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setSyncedVideoEnabled(enabled)
        }
    }

    fun setOnlineTagSearchEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setOnlineTagSearchEnabled(enabled)
        }
    }

    fun setOnlineTagLanguageAsGenre(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setOnlineTagLanguageAsGenre(enabled)
        }
    }

    fun setExploreEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreEnabled(enabled)
        }
    }

    fun setExploreDownloadLanguageAsGenre(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreDownloadLanguageAsGenre(enabled)
        }
    }

    fun setChromecastEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setChromecastEnabled(enabled)
        }
    }

    fun setAndroidAutoEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAndroidAutoEnabled(enabled)
        }
    }

    fun setAndroidAutoOfflineOnly(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAndroidAutoOfflineOnly(enabled)
        }
    }

    fun setPreferredVideoQuality(height: Int?) {
        viewModelScope.launch {
            userPreferencesRepository.setPreferredVideoQuality(height)
        }
    }

    fun setExploreApiBaseUrl(url: String?) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreApiBaseUrl(url)
        }
    }

    fun setExploreStreamQuality(kbps: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreStreamQuality(kbps)
        }
    }

    fun setLyricsTranslationTargetLang(langCode: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsTranslationTargetLang(langCode)
        }
    }

    fun setLyricsSearchStrategy(
        strategy: com.drliki.MusicLi.data.network.lyrics.providers.LyricsSearchStrategy
    ) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsSearchStrategy(strategy)
        }
    }

    fun setLyricsPreferSynced(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsPreferSynced(enabled)
        }
    }

    fun toggleLyricsProvider(
        providerId: com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val current = _uiState.value.enabledLyricsProviders.toMutableSet()
            if (enabled) {
                current.add(providerId)
            } else {
                if (current.size <= 1) return@launch
                current.remove(providerId)
            }
            userPreferencesRepository.setEnabledLyricsProviders(current)
        }
    }

    fun moveLyricsProvider(
        providerId: com.drliki.MusicLi.data.network.lyrics.providers.LyricsProviderId,
        delta: Int
    ) {
        viewModelScope.launch {
            val order = _uiState.value.lyricsProviderOrder.toMutableList()
            val index = order.indexOf(providerId)
            if (index < 0) return@launch
            val targetIndex = (index + delta).coerceIn(0, order.lastIndex)
            if (index == targetIndex) return@launch
            val item = order.removeAt(index)
            order.add(targetIndex, item)
            userPreferencesRepository.setLyricsProviderOrder(order)
        }
    }

    fun setLyricsRomanizationStyle(
        style: com.drliki.MusicLi.utils.romanize.RomanizationStyle
    ) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsRomanizationStyle(style)
        }
    }

    fun setLyricsRomanizedFirst(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setLyricsRomanizedFirst(enabled)
        }
    }

    fun setNowPlayingMiniLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setNowPlayingMiniLyricsEnabled(enabled)
        }
    }

    fun setPipAutoEnterMode(mode: PipAutoEnterMode) {
        viewModelScope.launch {
            userPreferencesRepository.setPipAutoEnterMode(mode)
        }
    }

    fun setSyncedVideoRankingMode(mode: SyncedVideoRankingMode) {
        viewModelScope.launch {
            userPreferencesRepository.setSyncedVideoRankingMode(mode)
        }
    }

    fun setHideStillArtVideos(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHideStillArtVideos(enabled)
        }
    }

    fun setPipShowLyrics(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPipShowLyrics(enabled)
        }
    }

    fun setPipUseSeekButtons(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setPipUseSeekButtons(enabled)
        }
    }

    fun setVideoCap30Fps(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoCap30Fps(enabled)
        }
    }

    fun setVideoAllowSoftwareAv1(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoAllowSoftwareAv1(enabled)
        }
    }

    fun setVideoPreferredClient(client: com.drliki.MusicLi.data.video.PreferredYouTubeClient) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoPreferredClient(client)
        }
    }

    fun setVideoSponsorBlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoSponsorBlockEnabled(enabled)
        }
    }

    fun setVideoEndBehavior(behavior: com.drliki.MusicLi.data.video.VideoEndBehavior) {
        viewModelScope.launch {
            userPreferencesRepository.setVideoEndBehavior(behavior)
        }
    }

    fun resetYouTubeSession() {
        viewModelScope.launch {
            com.drliki.MusicLi.data.video.YouTubeSessionResetter.reset()
        }
    }

    fun setExploreDownloadQuality(kbps: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreDownloadQuality(kbps)
        }
    }

    fun setExploreDownloadSubfolders(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreDownloadSubfolders(enabled)
        }
    }

    fun setExploreDownloadLyrics(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreDownloadLyrics(enabled)
        }
    }

    fun setExploreDownloadSafUri(uriString: String?) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreDownloadSafUri(uriString)
        }
    }

    fun setImmersiveLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setImmersiveLyricsEnabled(enabled)
        }
    }

    fun setImmersiveLyricsTimeout(timeout: Long) {
        viewModelScope.launch {
            userPreferencesRepository.setImmersiveLyricsTimeout(timeout)
        }
    }

    fun setPlayerBackgroundBlurEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setPlayerBackgroundBlurEnabled(enabled) }
    }

    fun setPlayerBackgroundBlurRadius(radiusDp: Float) {
        viewModelScope.launch { userPreferencesRepository.setPlayerBackgroundBlurRadius(radiusDp) }
    }

    fun setLyricsSheetBackdropBlurEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setLyricsSheetBackdropBlurEnabled(enabled) }
    }

    fun setAppOverlayBlurEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setAppOverlayBlurEnabled(enabled) }
    }

    fun setHighRefreshRateEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setHighRefreshRateEnabled(enabled) }
    }

    fun setNowPlayingLayout(layout: NowPlayingLayout) {
        viewModelScope.launch { userPreferencesRepository.setNowPlayingLayout(layout) }
    }

    fun setFullscreenPlayerEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setFullscreenPlayerEnabled(enabled) }
    }

    /**
     * Rebuilds local MediaStore-backed songs from scratch while preserving cloud sources.
     * Local imported lyrics, favorites, and user metadata edits are removed for rebuilt songs.
     * Use when local library data is corrupted or as a last resort.
     */
    fun rebuildDatabase() {
        viewModelScope.launch {
            if (isSyncing.value) return@launch
            syncManager.rebuildDatabase()
        }
    }

    fun setNavBarCornerRadius(radius: Int) {
        viewModelScope.launch { userPreferencesRepository.setNavBarCornerRadius(radius) }
    }
    /**
     * Triggers a test crash to verify the crash handler is working correctly.
     * This should only be used for testing in Developer Options.
     */
    fun triggerTestCrash() {
        throw RuntimeException(context.getString(R.string.dev_test_crash_message))
    }

    fun resetSetupFlow() {
        viewModelScope.launch {
            userPreferencesRepository.setInitialSetupDone(false)
        }
    }

    val albumArtQuality: StateFlow<AlbumArtQuality> = userPreferencesRepository.albumArtQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumArtQuality.MEDIUM)

    val useSmoothCorners: StateFlow<Boolean> = userPreferencesRepository.useSmoothCornersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val tapBackgroundClosesPlayer: StateFlow<Boolean> = userPreferencesRepository.tapBackgroundClosesPlayerFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val useFolderAlbumArt: StateFlow<Boolean> = userPreferencesRepository.useFolderAlbumArtFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val genreCardStyle: StateFlow<GenreCardStyle> = userPreferencesRepository.genreCardStyleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GenreCardStyle.default)

    fun setGenreCardStyle(style: GenreCardStyle) {
        viewModelScope.launch {
            userPreferencesRepository.setGenreCardStyle(style)
        }
    }

    fun setAlbumArtQuality(quality: AlbumArtQuality) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumArtQuality(quality)
        }
    }

    fun setAlbumArtCacheLimitMb(limitMb: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumArtCacheLimitMb(limitMb)
            com.drliki.MusicLi.utils.AlbumArtCacheManager.configuredCacheLimitMb = limitMb.toLong()
        }
    }

    /**
     * Folder covers outrank embedded artwork, so flipping this in either direction invalidates
     * every cached cover and every "no art" marker: they were all resolved under the old
     * precedence. The rescan then rebuilds each song's stored artwork URI.
     */
    fun setUseFolderAlbumArt(enabled: Boolean) {
        viewModelScope.launch {
            folderArtworkSettingsCoordinator.setEnabled(enabled)
        }
    }

    fun setUseSmoothCorners(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setUseSmoothCorners(enabled)
        }
    }

    fun setMiniPlayerSwipeToSkip(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setMiniPlayerSwipeToSkip(enabled)
        }
    }

    fun setAutoplayOnSkip(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoplayOnSkip(enabled)
        }
    }

    fun setPreviousButtonBehavior(behavior: PreviousButtonBehavior) {
        viewModelScope.launch {
            userPreferencesRepository.setPreviousButtonBehavior(behavior)
        }
    }

    fun setSwipeToQueueAction(action: SwipeToQueueAction) {
        viewModelScope.launch {
            userPreferencesRepository.setSwipeToQueueAction(action)
        }
    }

    fun setSongTapAction(action: SongTapAction) {
        viewModelScope.launch {
            userPreferencesRepository.setSongTapAction(action)
        }
    }

    fun setTapBackgroundClosesPlayer(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTapBackgroundClosesPlayer(enabled)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHapticsEnabled(enabled)
        }
    }

    fun setBackupInfoDismissed(dismissed: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setBackupInfoDismissed(dismissed)
        }
    }

    fun exportAppData(uri: Uri, sections: Set<BackupSection>, passphrase: String? = null) {
        if (sections.isEmpty() || _uiState.value.isDataTransferInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDataTransferInProgress = true) }
            _dataTransferProgress.value = BackupTransferProgressUpdate(
                operation = BackupOperationType.EXPORT,
                step = 0,
                totalSteps = 1,
                title = context.getString(R.string.backup_progress_preparing_backup),
                detail = context.getString(R.string.backup_progress_starting_backup_task),
            )
            val result = backupManager.export(uri, sections, passphrase) { progress ->
                _dataTransferProgress.value = progress
            }
            result.fold(
                onSuccess = { _dataTransferEvents.send(context.getString(R.string.data_exported_successfully)) },
                onFailure = {
                    _dataTransferEvents.send(
                        context.getString(
                            R.string.export_failed_format,
                            it.localizedMessage ?: context.getString(R.string.error_unknown),
                        ),
                    )
                },
            )
            delay(300)
            _uiState.update { it.copy(isDataTransferInProgress = false) }
            _dataTransferProgress.value = null
        }
    }

    fun inspectBackupFile(uri: Uri, passphrase: String? = null) {
        if (_uiState.value.isInspectingBackup) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingBackup = true,
                    backupValidationErrors = emptyList(),
                    restorePlan = null,
                    wrongBackupPassword = false
                )
            }
            val result = backupManager.inspectBackup(uri, passphrase)
            result.fold(
                onSuccess = { plan ->
                    _uiState.update {
                        it.copy(
                            restorePlan = plan,
                            isInspectingBackup = false,
                            pendingEncryptedBackupUri = null,
                            wrongBackupPassword = false
                        )
                    }
                },
                onFailure = { error ->
                    when (error) {
                        is BackupEncryptedException -> _uiState.update {
                            it.copy(isInspectingBackup = false, pendingEncryptedBackupUri = uri.toString())
                        }
                        is BackupWrongPassphraseException -> _uiState.update {
                            it.copy(
                                isInspectingBackup = false,
                                pendingEncryptedBackupUri = uri.toString(),
                                wrongBackupPassword = true
                            )
                        }
                        else -> {
                            _dataTransferEvents.send(
                                context.getString(
                                    R.string.backup_invalid_format,
                                    error.localizedMessage ?: context.getString(R.string.error_unknown),
                                ),
                            )
                            _uiState.update { it.copy(isInspectingBackup = false) }
                        }
                    }
                }
            )
        }
    }

    /** Called when the user dismisses the encrypted-backup password prompt. */
    fun dismissEncryptedBackupPrompt() {
        _uiState.update {
            it.copy(
                pendingEncryptedBackupUri = null,
                wrongBackupPassword = false
            )
        }
    }

    fun updateRestorePlanSelection(selectedModules: Set<BackupSection>) {
        _uiState.update { state ->
            state.restorePlan?.let { plan ->
                state.copy(restorePlan = plan.copy(selectedModules = selectedModules))
            } ?: state
        }
    }

    fun restoreFromPlan(uri: Uri) {
        val plan = _uiState.value.restorePlan ?: return
        if (plan.selectedModules.isEmpty() || _uiState.value.isDataTransferInProgress) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDataTransferInProgress = true) }
            _dataTransferProgress.value = BackupTransferProgressUpdate(
                operation = BackupOperationType.IMPORT,
                step = 0,
                totalSteps = 1,
                title = context.getString(R.string.backup_progress_preparing_restore),
                detail = context.getString(R.string.backup_progress_starting_task),
            )
            val result = backupManager.restore(uri, plan) { progress ->
                _dataTransferProgress.value = progress
            }
            when (result) {
                is RestoreResult.Success -> {
                    _dataTransferEvents.send(context.getString(R.string.data_restored_successfully))
                    syncManager.sync()
                }
                is RestoreResult.PartialFailure -> {
                    val failedNames = result.failed.entries.joinToString { "${it.key.label}: ${it.value}" }
                    _dataTransferEvents.send(
                        context.getString(R.string.restore_partial_unresolved_format, failedNames),
                    )
                    if (result.succeeded.isNotEmpty() || !result.rolledBack) {
                        syncManager.sync()
                    }
                }
                is RestoreResult.TotalFailure -> {
                    _dataTransferEvents.send(context.getString(R.string.restore_failed_format, result.error))
                }
            }
            delay(300)
            _uiState.update { it.copy(isDataTransferInProgress = false, restorePlan = null) }
            _dataTransferProgress.value = null
        }
    }

    fun clearRestorePlan() {
        _uiState.value.restorePlan?.backupUri?.let { planUri ->
            runCatching { backupManager.discardDecryptedBackup(Uri.parse(planUri)) }
        }
        _uiState.update {
            it.copy(
                restorePlan = null,
                backupValidationErrors = emptyList(),
                pendingEncryptedBackupUri = null,
                wrongBackupPassword = false
            )
        }
    }

    fun removeBackupHistoryEntry(entry: BackupHistoryEntry) {
        viewModelScope.launch {
            backupManager.removeBackupHistoryEntry(entry.uri)
        }
    }

}

/** A user playlist that can be picked as the Bluetooth auto play source. */
data class BluetoothAutoPlayPlaylistOption(val id: String, val name: String)
