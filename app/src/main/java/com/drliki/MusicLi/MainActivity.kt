package com.drliki.MusicLi

import com.drliki.MusicLi.presentation.navigation.navigateSafely
import kotlinx.coroutines.flow.first

import android.Manifest
import android.animation.ValueAnimator
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.drliki.MusicLi.utils.traceSection
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.ui.draw.blur
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.CallSuper
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.drliki.MusicLi.presentation.viewmodel.PlayerSheetState

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.drliki.MusicLi.data.preferences.AppIconStyle
import com.drliki.MusicLi.data.preferences.AppThemeMode
import com.drliki.MusicLi.data.preferences.NavBarStyle
import com.drliki.MusicLi.data.preferences.PlayNextMode
import com.drliki.MusicLi.data.preferences.ScrollingTextConfig
import com.drliki.MusicLi.data.preferences.ScrollingTextScope
import com.drliki.MusicLi.data.preferences.ScrollingTextSpeed
import com.drliki.MusicLi.data.preferences.sanitizeNavBarCornerRadius
import com.drliki.MusicLi.data.preferences.ThemePreferencesRepository
import com.drliki.MusicLi.data.preferences.ThemePreset
import com.drliki.MusicLi.data.preferences.InterfaceAppearance
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.service.MusicService
import com.drliki.MusicLi.data.worker.SyncManager
import com.drliki.MusicLi.data.worker.SyncProgress
import com.drliki.MusicLi.presentation.components.AllFilesAccessDialog
import com.drliki.MusicLi.presentation.components.CrashReportDialog
import com.drliki.MusicLi.presentation.components.DismissUndoBar
import com.drliki.MusicLi.presentation.components.MiniPlayerBottomSpacer
import com.drliki.MusicLi.presentation.components.MiniPlayerHeight
import com.drliki.MusicLi.presentation.components.PlayerInternalNavigationBar
import com.drliki.MusicLi.presentation.components.PlayerNavigationRail
import com.drliki.MusicLi.presentation.components.SmartMixHost
import com.drliki.MusicLi.presentation.components.UnifiedPlayerSheetV2
import com.drliki.MusicLi.presentation.components.calculatePlayerSheetCollapsedTargetY
import com.drliki.MusicLi.presentation.components.resolveNavBarOccupiedHeight
import com.drliki.MusicLi.presentation.components.resolveNavBarSurfaceHeight
import com.drliki.MusicLi.presentation.components.sanitizeNavigationBarBottomInset
import com.drliki.MusicLi.presentation.navigation.AppNavigation
import com.drliki.MusicLi.presentation.navigation.Screen
import com.drliki.MusicLi.presentation.pip.LocalEnterPictureInPicture
import com.drliki.MusicLi.presentation.pip.LocalIsInPictureInPictureMode
import com.drliki.MusicLi.presentation.pip.PipParamsHelper
import com.drliki.MusicLi.presentation.pip.PipPlayerOverlay
import com.drliki.MusicLi.presentation.screens.SetupScreen
import com.drliki.MusicLi.presentation.video.SyncedVideoViewModel
import com.drliki.MusicLi.presentation.viewmodel.MainViewModel
import com.drliki.MusicLi.presentation.viewmodel.PlayerViewModel
import com.drliki.MusicLi.presentation.splash.PixelPlayerSplash
import com.drliki.MusicLi.ui.theme.PixelPlayerTheme
import com.drliki.MusicLi.ui.theme.resolveAppWideNowPlayingColorSchemePair
import com.drliki.MusicLi.ui.theme.LocalShowScrollbar
import com.drliki.MusicLi.utils.AppIconManager
import com.drliki.MusicLi.utils.AppLocaleManager
import com.drliki.MusicLi.utils.CrashHandler
import com.drliki.MusicLi.utils.LogUtils
import com.drliki.MusicLi.utils.PhoneOrientationPolicy
import com.drliki.MusicLi.utils.shouldKeepScreenAwake
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import com.drliki.MusicLi.presentation.utils.AppHapticsConfig
import com.drliki.MusicLi.presentation.utils.LocalAppHapticsConfig
import com.drliki.MusicLi.presentation.utils.NoOpHapticFeedback
import com.drliki.MusicLi.utils.CrashLogData
import javax.annotation.concurrent.Immutable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map


@Immutable
data class BottomNavItem(
    /** Shown as the tab label and content description, so it follows the app language. */
    @StringRes val labelResId: Int,
    @DrawableRes val iconResId: Int,
    @DrawableRes val selectedIconResId: Int? = null,
    val screen: Screen
)

/** Top-level destinations shared by the bottom navigation bar and the navigation rail. */
internal val MainNavItems: ImmutableList<BottomNavItem> = persistentListOf(
    BottomNavItem(R.string.tab_home, R.drawable.rounded_home_24, R.drawable.home_24_rounded_filled, Screen.Home),
    BottomNavItem(R.string.tab_library, R.drawable.rounded_library_music_24, R.drawable.round_library_music_24, Screen.Library),
    BottomNavItem(R.string.tab_explore, R.drawable.rounded_explore_24, R.drawable.round_explore_24, Screen.Explore)
)

private data class DismissUndoBarSlice(
    val isVisible: Boolean = false,
    val durationMillis: Long = 4000L
)

private const val SYSTEM_SPLASH_HANDOFF_MS = 0L

@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val playerViewModel: PlayerViewModel by viewModels()
    private val mainViewModel: MainViewModel by viewModels()
    private val syncedVideoViewModel: SyncedVideoViewModel by viewModels()
    private var isUIVisiblyReady = false
    private var isInPictureInPictureModeState by mutableStateOf(false)
    private var latestPipParams: PictureInPictureParams? = null
    private var latestCanAutoEnterPip: Boolean = false
    private var pipActionReceiver: BroadcastReceiver? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository
    @Inject
    lateinit var themePreferencesRepository: ThemePreferencesRepository
    @Inject
    lateinit var syncManager: SyncManager
    @Inject
    lateinit var exploreAutoPlayCoordinator: com.drliki.MusicLi.data.explore.ExploreAutoPlayCoordinator
    private val _pendingPlaylistNavigation = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    private val _pendingShuffleAll = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val _pendingUpdatesNavigation = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val _pendingQueueSwitcherNavigation = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)

    /** Flips when the system splash view is removed; PixelPlayerSplash starts animating then. */
    private val systemSplashGone = mutableStateOf(false)

    private val requestAllFilesAccessLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { _ ->
    }

    @CallSuper
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        LogUtils.d(this, "onCreate")
        val splashScreen = installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                userPreferencesRepository.highRefreshRateEnabledFlow
                    .distinctUntilChanged()
                    .collect { enabled ->
                        applyPreferredRefreshRate(enabled)
                    }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    combine(
                        userPreferencesRepository.keepScreenAwakeWhilePlayingFlow,
                        playerViewModel.stablePlayerState
                            .map { state -> state.isPlaying }
                            .distinctUntilChanged(),
                        ::shouldKeepScreenAwake,
                    ).distinctUntilChanged().collect { keepAwake ->
                        if (keepAwake) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                } finally {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        splashScreen.setKeepOnScreenCondition { false }

        val isBenchmarkMode = intent.getBooleanExtra("is_benchmark", false)

        // The animated splash plays on fresh launches only (not on recreation), and never
        // when the user has turned animations off or a benchmark is timing startup.
        val playAnimatedSplash = savedInstanceState == null &&
            !isBenchmarkMode &&
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        if (playAnimatedSplash) {
            // PixelPlayerSplash's first frame matches the OS splash, so a 0ms handoff removes the
            // system splash window immediately without blocking or cross-fading two icons.
            splashScreen.setOnExitAnimationListener { provider ->
                if (SYSTEM_SPLASH_HANDOFF_MS <= 0L) {
                    provider.remove()
                    systemSplashGone.value = true
                } else {
                    provider.view.animate()
                        .alpha(0f)
                        .setDuration(SYSTEM_SPLASH_HANDOFF_MS)
                        .withEndAction {
                            provider.remove()
                            systemSplashGone.value = true
                        }
                        .start()
                }
            }
        }
        val shouldBenchmarkRebuildDatabase =
            isBenchmarkMode && intent.getBooleanExtra("benchmark_rebuild_database", false)
        Timber.tag("PixelPlayerBenchmark").i(
            "onCreate benchmark=$isBenchmarkMode rebuildDatabase=$shouldBenchmarkRebuildDatabase"
        )
        if (shouldBenchmarkRebuildDatabase) {
            lifecycleScope.launch {
                userPreferencesRepository.setInitialSetupDone(true)
                Timber.tag("PixelPlayerBenchmark").i("Enqueueing benchmark database rebuild")
                syncManager.rebuildDatabase()
                delay(1_500L)
                playerViewModel.prepareBenchmarkPlayerFromLibrary()
            }
        }

        val initialIconStyle = AppIconManager.getActiveIconStyle(this)
        val pipSupported = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        isInPictureInPictureModeState = isInPictureInPictureMode
        if (pipSupported && pipActionReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    when (intent?.action) {
                        PipParamsHelper.ACTION_PIP_PREVIOUS -> playerViewModel.previousSong()
                        PipParamsHelper.ACTION_PIP_PLAY_PAUSE -> playerViewModel.playPause()
                        PipParamsHelper.ACTION_PIP_NEXT -> playerViewModel.nextSong()
                        PipParamsHelper.ACTION_PIP_REWIND -> {
                            val target = (playerViewModel.currentPlaybackPosition.value - 10_000L).coerceAtLeast(0L)
                            playerViewModel.seekTo(target)
                        }
                        PipParamsHelper.ACTION_PIP_FORWARD -> {
                            val dur = playerViewModel.stablePlayerState.value.totalDuration
                            val raw = playerViewModel.currentPlaybackPosition.value + 10_000L
                            val target = if (dur > 0L) raw.coerceAtMost(dur) else raw
                            playerViewModel.seekTo(target)
                        }
                        PipParamsHelper.ACTION_PIP_REPLAY -> {
                            playerViewModel.seekTo(0L)
                            if (!playerViewModel.stablePlayerState.value.isPlaying) {
                                playerViewModel.playPause()
                            }
                        }
                        PipParamsHelper.ACTION_PIP_RETRY -> {
                            syncedVideoViewModel.refreshCurrentVideoLink(
                                currentPositionMs = playerViewModel.currentPlaybackPosition.value
                            )
                        }
                    }
                }
            }
            pipActionReceiver = receiver
            val filter = IntentFilter().apply {
                addAction(PipParamsHelper.ACTION_PIP_PREVIOUS)
                addAction(PipParamsHelper.ACTION_PIP_PLAY_PAUSE)
                addAction(PipParamsHelper.ACTION_PIP_NEXT)
                addAction(PipParamsHelper.ACTION_PIP_REWIND)
                addAction(PipParamsHelper.ACTION_PIP_FORWARD)
                addAction(PipParamsHelper.ACTION_PIP_REPLAY)
                addAction(PipParamsHelper.ACTION_PIP_RETRY)
            }
            ContextCompat.registerReceiver(
                this,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        setContent {
            val systemDarkTheme = isSystemInDarkTheme()
            val appThemeMode by themePreferencesRepository.appThemeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.FOLLOW_SYSTEM)
            val themePreset by themePreferencesRepository.themePresetFlow.collectAsStateWithLifecycle(initialValue = ThemePreset.DEFAULT)
            val interfaceAppearance by themePreferencesRepository.interfaceAppearanceFlow.collectAsStateWithLifecycle(initialValue = InterfaceAppearance())
            val appIconStyle by themePreferencesRepository.appIconStyleFlow.collectAsStateWithLifecycle(initialValue = initialIconStyle)
            val scrollingTextScope by userPreferencesRepository.scrollingTextScopeFlow.collectAsStateWithLifecycle(initialValue = ScrollingTextScope.default)
            val scrollingTextSpeed by userPreferencesRepository.scrollingTextSpeedFlow.collectAsStateWithLifecycle(initialValue = ScrollingTextSpeed.default)
            val playNextMode by userPreferencesRepository.playNextModeFlow.collectAsStateWithLifecycle(initialValue = PlayNextMode.default)
            val lifecycleOwner = LocalLifecycleOwner.current
            var systemAnimatorsEnabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        systemAnimatorsEnabled = ValueAnimator.areAnimatorsEnabled()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(appIconStyle) {
                AppIconManager.applyIconStyle(this@MainActivity, appIconStyle)
            }
            val useDarkTheme = when (appThemeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                else -> systemDarkTheme
            }
            val globalNowPlayingThemeEnabled by themePreferencesRepository
                .globalNowPlayingThemeEnabledFlow
                .collectAsStateWithLifecycle(initialValue = false)
            val activePlayerColorSchemePair by playerViewModel
                .activePlayerColorSchemePair
                .collectAsStateWithLifecycle()
            val themedAlbumArtUri by playerViewModel
                .currentThemedAlbumArtUri
                .collectAsStateWithLifecycle()
            val stablePlayerState by playerViewModel
                .stablePlayerState
                .collectAsStateWithLifecycle()
            val pipAutoEnterMode by playerViewModel.pipAutoEnterMode.collectAsStateWithLifecycle()
            val pipShowLyrics by playerViewModel.pipShowLyrics.collectAsStateWithLifecycle()
            val pipUseSeekButtons by userPreferencesRepository.pipUseSeekButtonsFlow.collectAsStateWithLifecycle(initialValue = false)
            val syncedVideoUiState by syncedVideoViewModel.uiState.collectAsStateWithLifecycle()
            val syncedVideoEnabled by playerViewModel.syncedVideoEnabled.collectAsStateWithLifecycle()
            val isSyncedVideoActive by syncedVideoViewModel.isVideoActive.collectAsStateWithLifecycle()
            val isVideoFullscreen by syncedVideoViewModel.isFullscreen.collectAsStateWithLifecycle()
            val videoAspectRatio by syncedVideoViewModel.videoAspectRatio.collectAsStateWithLifecycle()
            val currentPlaybackPositionState = playerViewModel.currentPlaybackPosition.collectAsStateWithLifecycle()
            val effectivePlaybackSpeed by playerViewModel.effectivePlaybackSpeed.collectAsStateWithLifecycle()
            val isRemotePlaybackActive by playerViewModel.isRemotePlaybackActive.collectAsStateWithLifecycle()
            val lyricsSyncOffset by playerViewModel.currentSongLyricsSyncOffset.collectAsStateWithLifecycle()

            LaunchedEffect(isInPictureInPictureModeState) {
                syncedVideoViewModel.onPipModeChanged(isInPictureInPictureModeState)
            }

            val hasCurrentSong = stablePlayerState.currentSong != null
            val isVideoPipMode = syncedVideoEnabled && (isSyncedVideoActive || isVideoFullscreen)
            val pipStopState = when (val vs = syncedVideoUiState) {
                is com.drliki.MusicLi.presentation.video.SyncedVideoUiState.Error ->
                    if (isVideoPipMode) PipParamsHelper.PipStopState.FAILED else PipParamsHelper.PipStopState.NONE
                is com.drliki.MusicLi.presentation.video.SyncedVideoUiState.Ready ->
                    if (isVideoPipMode && vs.isStreamEnded) PipParamsHelper.PipStopState.ENDED else PipParamsHelper.PipStopState.NONE
                else -> PipParamsHelper.PipStopState.NONE
            }
            val autoEnterPip = PipParamsHelper.shouldAutoEnterPip(
                mode = pipAutoEnterMode,
                hasCurrentSong = hasCurrentSong,
                isPlaying = stablePlayerState.isPlaying,
                isSyncedVideoActive = syncedVideoEnabled && isSyncedVideoActive,
                isVideoFullscreen = isVideoFullscreen,
            )
            val canManualEnterPip = pipSupported && hasCurrentSong

            LaunchedEffect(
                pipSupported,
                hasCurrentSong,
                stablePlayerState.isPlaying,
                isVideoPipMode,
                videoAspectRatio,
                autoEnterPip,
                pipStopState,
                pipUseSeekButtons,
            ) {
                latestCanAutoEnterPip = pipSupported && autoEnterPip
                if (!pipSupported) {
                    latestPipParams = null
                    return@LaunchedEffect
                }
                val params = PipParamsHelper.buildPipParams(
                    context = this@MainActivity,
                    isPlaying = stablePlayerState.isPlaying,
                    isVideoMode = isVideoPipMode,
                    videoAspectRatio = videoAspectRatio,
                    autoEnterEnabled = autoEnterPip,
                    stopState = pipStopState,
                    useSeekButtons = pipUseSeekButtons,
                )
                latestPipParams = params
                if (hasCurrentSong) {
                    runCatching { setPictureInPictureParams(params) }
                }
            }
            val currentSongId = stablePlayerState.currentSong?.id
            val currentSongScheme = activePlayerColorSchemePair.takeIf {
                val artworkUri = stablePlayerState.currentSong?.albumArtUriString
                !artworkUri.isNullOrBlank() && artworkUri == themedAlbumArtUri
            }
            var lastValidNowPlayingSongId by remember { mutableStateOf<String?>(null) }
            var lastValidNowPlayingScheme by remember {
                mutableStateOf<com.drliki.MusicLi.presentation.viewmodel.ColorSchemePair?>(null)
            }
            LaunchedEffect(currentSongId, currentSongScheme) {
                when {
                    currentSongId == null -> {
                        lastValidNowPlayingSongId = null
                        lastValidNowPlayingScheme = null
                    }
                    currentSongScheme != null -> {
                        lastValidNowPlayingSongId = currentSongId
                        lastValidNowPlayingScheme = currentSongScheme
                    }
                }
            }
            val appWideNowPlayingScheme = resolveAppWideNowPlayingColorSchemePair(
                enabled = globalNowPlayingThemeEnabled,
                currentSongId = currentSongId,
                isPlaying = stablePlayerState.isPlaying,
                currentSongScheme = currentSongScheme,
                lastValidSongId = lastValidNowPlayingSongId,
                lastValidScheme = lastValidNowPlayingScheme
            )
            val isSetupComplete by mainViewModel.isSetupComplete.collectAsStateWithLifecycle()
            
            var showCrashReportDialog by remember { mutableStateOf(false) }
            var crashLogData by remember { mutableStateOf<CrashLogData?>(null) }
            
            val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                listOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
            } else {
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            @OptIn(ExperimentalPermissionsApi::class)
            val permissionState = rememberMultiplePermissionsState(permissions = permissions)
            val permissionsValid = permissionState.allPermissionsGranted
            val showSetupScreen = remember(isSetupComplete, permissionsValid, isBenchmarkMode) {
                when {
                    isBenchmarkMode -> false
                    isSetupComplete == null -> null
                    else -> !isSetupComplete!! || !permissionsValid
                }
            }

            LaunchedEffect(showSetupScreen) {
                if (showSetupScreen == false) {
                     LogUtils.i(this, "Setup complete/skipped and permissions valid. Starting sync.")
                     mainViewModel.startSync()
                }
            }

            LaunchedEffect(Unit) {
                if (!isBenchmarkMode && CrashHandler.hasCrashLog()) {
                    crashLogData = CrashHandler.getCrashLog()
                    showCrashReportDialog = true
                }
            }

            PixelPlayerTheme(
                darkTheme = useDarkTheme,
                colorSchemePairOverride = appWideNowPlayingScheme,
                themePreset = themePreset,
                interfaceAppearance = interfaceAppearance,
                appIconStyle = appIconStyle,
                scrollingTextConfig = ScrollingTextConfig(
                    scope = scrollingTextScope,
                    speed = scrollingTextSpeed,
                    systemAnimatorsEnabled = systemAnimatorsEnabled
                ),
                playNextMode = playNextMode
            ) {
                var contentVisible by remember { mutableStateOf(false) }
                val contentAlpha by animateFloatAsState(
                    targetValue = if (contentVisible) 1f else 0f,
                    animationSpec = tween(600, easing = LinearOutSlowInEasing),
                    label = "AppContentAlpha"
                )

                LaunchedEffect(Unit) {
                    delay(100)
                    contentVisible = true
                }

                var showAnimatedSplash by remember { mutableStateOf(playAnimatedSplash) }

                CompositionLocalProvider(
                    LocalIsInPictureInPictureMode provides isInPictureInPictureModeState,
                    LocalEnterPictureInPicture provides (if (canManualEnterPip) ::enterPipFromApp else null),
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha },
                        color = MaterialTheme.colorScheme.background
                    ) {
                        if (showSetupScreen == null) {
                            SetupGateLoadingScreen()
                        } else {
                            AnimatedContent(
                                targetState = showSetupScreen,
                                transitionSpec = {
                                    if (targetState) {
                                        fadeIn(animationSpec = tween(400)) togetherWith fadeOut(animationSpec = tween(400))
                                    } else {
                                        scaleIn(initialScale = 0.95f, animationSpec = tween(450)) + fadeIn(animationSpec = tween(450)) togetherWith
                                                slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(450)) + fadeOut(animationSpec = tween(450))
                                    }
                                },
                                label = "SetupTransition"
                            ) { shouldShowSetup ->
                                if (shouldShowSetup) {
                                    SetupScreen(onSetupComplete = {
                                    })
                                } else {
                                    MainAppContent(playerViewModel, mainViewModel)
                                }
                            }
                        }

                        if (showCrashReportDialog && crashLogData != null) {
                            CrashReportDialog(
                                crashLog = crashLogData!!,
                                onDismiss = {
                                    CrashHandler.clearCrashLog()
                                    crashLogData = null
                                    showCrashReportDialog = false
                                }
                            )
                        }
                    }

                    if (isInPictureInPictureModeState && stablePlayerState.currentSong != null) {
                        PipPlayerOverlay(
                            song = stablePlayerState.currentSong!!,
                            syncedVideoViewModel = syncedVideoViewModel,
                            isVideoMode = isVideoPipMode,
                            showLyrics = pipShowLyrics,
                            lyrics = stablePlayerState.lyrics,
                            lyricsSyncOffsetMs = lyricsSyncOffset,
                            currentPositionProvider = { currentPlaybackPositionState.value },
                            isPlayingProvider = { stablePlayerState.isPlaying },
                            effectivePlaybackSpeed = effectivePlaybackSpeed,
                            isRemotePlaybackActive = isRemotePlaybackActive,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (showAnimatedSplash) {
                        PixelPlayerSplash(
                            systemSplashGone = systemSplashGone.value,
                            onFinished = { showAnimatedSplash = false }
                        )
                    }
                }
                }
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        when {
            intent.action == MainActivityIntentContract.ACTION_SHUFFLE_ALL -> {
                Timber.tag("TileDebug").d("handleIntent: ACTION_SHUFFLE_ALL received")
                playerViewModel.triggerShuffleAllFromTile()
                intent.action = null
            }
            
            intent.action == MainActivityIntentContract.ACTION_OPEN_PLAYLIST -> {
                intent.getStringExtra(MainActivityIntentContract.EXTRA_PLAYLIST_ID)?.let { playlistId ->
                    _pendingPlaylistNavigation.value = playlistId
                }
                intent.action = null
            }

            intent.action == MainActivityIntentContract.ACTION_RESUME_QUEUE -> {
                intent.getStringExtra(MainActivityIntentContract.EXTRA_QUEUE_ID)?.let { queueId ->
                    playerViewModel.resumeQueue(queueId)
                    playerViewModel.showPlayer()
                }
                intent.action = null
            }

            intent.action == MainActivityIntentContract.ACTION_OPEN_QUEUE_SWITCHER -> {
                val preferScreen = intent.getBooleanExtra("EXTRA_PREFER_QUEUES_SCREEN", true)
                _pendingQueueSwitcherNavigation.value = preferScreen
                intent.action = null
            }

            intent.action == MainActivityIntentContract.ACTION_OPEN_UPDATES -> {
                _pendingUpdatesNavigation.value = true
                intent.action = null
            }

            intent.getBooleanExtra("ACTION_SHOW_PLAYER", false) -> {
                playerViewModel.showPlayer()
            }

            intent.action == android.content.Intent.ACTION_VIEW && intent.data != null -> {
                intent.data?.let { uri ->
                    val deepLink = com.drliki.MusicLi.data.explore.ExploreDeepLinkParser.parse(uri.toString())
                    if (deepLink != null) {
                        playerViewModel.requestExploreDeepLink(deepLink)
                    } else {
                        persistUriPermissionIfNeeded(intent, uri)
                        playerViewModel.playExternalUri(uri)
                    }
                }
                clearExternalIntentPayload(intent)
            }

            intent.action == android.content.Intent.ACTION_SEND && intent.type?.startsWith("audio/") == true -> {
                resolveStreamUri(intent)?.let { uri ->
                    persistUriPermissionIfNeeded(intent, uri)
                    playerViewModel.playExternalUri(uri)
                }
                clearExternalIntentPayload(intent)
            }
            
            intent.action == "${BuildConfig.APPLICATION_ID}.ACTION_PLAY_SONG" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                     intent.getParcelableExtra("song", com.drliki.MusicLi.data.model.Song::class.java)?.let { song ->
                         playerViewModel.playSong(song)
                     }
                } else {
                     @Suppress("DEPRECATION")
                     intent.getParcelableExtra<com.drliki.MusicLi.data.model.Song>("song")?.let { song ->
                         playerViewModel.playSong(song)
                     }
                }
                intent.action = null
            }
        }
    }
    
    private fun resolveStreamUri(intent: Intent): android.net.Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)?.let { return it }
        } else {
            @Suppress("DEPRECATION")
            val legacyUri = intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)
            if (legacyUri != null) return legacyUri
        }

        intent.clipData?.let { clipData ->
            if (clipData.itemCount > 0) {
                return clipData.getItemAt(0).uri
            }
        }

        return intent.data
    }

    private fun persistUriPermissionIfNeeded(intent: Intent, uri: android.net.Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            val hasPersistablePermission = intent.flags and android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0
            if (hasPersistablePermission) {
                val takeFlags = intent.flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                if (takeFlags != 0) {
                    try {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (securityException: SecurityException) {
                        Timber.tag("MainActivity").w(securityException, "Unable to persist URI permission for $uri")
                    } catch (illegalArgumentException: IllegalArgumentException) {
                        Timber.tag("MainActivity").w(illegalArgumentException, "Persistable URI permission not granted for $uri")
                    }
                }
            }
        }
    }

    private fun clearExternalIntentPayload(intent: Intent) {
        intent.data = null
        intent.clipData = null
        intent.removeExtra(android.content.Intent.EXTRA_STREAM)
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun SetupGateLoadingScreen() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularWavyProgressIndicator()
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.setup_gate_preparing),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Composable
    private fun MainAppContent(
        playerViewModel: PlayerViewModel,
        mainViewModel: MainViewModel
    ) = traceSection("MainActivity.MainAppContent") {
        val navController = rememberNavController()
        val isSyncing by mainViewModel.isSyncing.collectAsStateWithLifecycle()
        val hasCompletedInitialSync by mainViewModel.hasCompletedInitialSync.collectAsStateWithLifecycle()
        val syncProgress by mainViewModel.syncProgress.collectAsStateWithLifecycle()

        val context = LocalContext.current
        LaunchedEffect(Unit) {
            mainViewModel.syncFailed.collect {
                Toast.makeText(
                    context,
                    context.getString(R.string.sync_failed_toast),
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val isMediaControllerReady by playerViewModel.isMediaControllerReady.collectAsStateWithLifecycle()
        
        val pendingPlaylistNav by _pendingPlaylistNavigation.collectAsStateWithLifecycle()
        var processedPlaylistId by remember { mutableStateOf<String?>(null) }
        
        LaunchedEffect(pendingPlaylistNav, isMediaControllerReady) {
            val playlistId = pendingPlaylistNav
            if (playlistId != null && playlistId != processedPlaylistId && isMediaControllerReady) {
                processedPlaylistId = playlistId
                var success = false
                var attempts = 0
                while (!success && attempts < 50) {
                    try {
                        success = navController.navigateSafely(Screen.PlaylistDetail.createRoute(playlistId))
                        if (success) {
                            _pendingPlaylistNavigation.value = null
                        } else {
                            delay(100)
                            attempts++
                        }
                    } catch (e: IllegalArgumentException) {
                        delay(100)
                        attempts++
                    }
                }
            } else if (playlistId == null) {
                processedPlaylistId = null
            }
        }

        val pendingUpdatesNav by _pendingUpdatesNavigation.collectAsStateWithLifecycle()
        LaunchedEffect(pendingUpdatesNav) {
            if (!pendingUpdatesNav) return@LaunchedEffect
            // The NavHost may not be attached yet when the activity is cold-started from the notification.
            repeat(50) {
                if (navController.navigateSafely(Screen.Updates.createRoute())) {
                    _pendingUpdatesNavigation.value = false
                    return@LaunchedEffect
                }
                delay(100)
            }
            _pendingUpdatesNavigation.value = false
        }

        val pendingExploreDeepLink by playerViewModel.exploreDeepLinkRequests.collectAsStateWithLifecycle()
        LaunchedEffect(pendingExploreDeepLink) {
            val link = pendingExploreDeepLink ?: return@LaunchedEffect
            val enabled = userPreferencesRepository.exploreEnabledFlow.first()
            if (!enabled) {
                android.widget.Toast.makeText(
                    this@MainActivity,
                    getString(R.string.explore_deep_link_disabled),
                    android.widget.Toast.LENGTH_LONG,
                ).show()
                playerViewModel.consumeExploreDeepLink()
                return@LaunchedEffect
            }
            playerViewModel.collapsePlayerSheet()
            repeat(30) {
                if (navController.navigateSafely(Screen.Explore.route) { launchSingleTop = true }) {
                    return@LaunchedEffect
                }
                delay(80)
            }
        }

        val autoPlayCurrentSong by remember {
            playerViewModel.stablePlayerState.map { it.currentSong }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = null)
        val autoPlayRepeatMode by remember {
            playerViewModel.stablePlayerState.map { it.repeatMode }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = androidx.media3.common.Player.REPEAT_MODE_OFF)
        val autoPlayQueueState by remember {
            playerViewModel.playerUiState
                .map { Triple(it.currentQueueId, it.currentQueueSourceType, it.currentPlaybackQueue) }
                .distinctUntilChanged()
        }.collectAsStateWithLifecycle(
            initialValue = Triple(
                "",
                com.drliki.MusicLi.data.model.QueueSourceType.LIBRARY,
                kotlinx.collections.immutable.persistentListOf<com.drliki.MusicLi.data.model.Song>(),
            )
        )
        LaunchedEffect(
            autoPlayCurrentSong?.id,
            autoPlayQueueState.first,
            autoPlayQueueState.second,
            autoPlayQueueState.third.size,
            autoPlayRepeatMode,
        ) {
            val extraSongs = exploreAutoPlayCoordinator.fetchNextBatchIfNeeded(
                queueId = autoPlayQueueState.first,
                queueSourceType = autoPlayQueueState.second,
                repeatMode = autoPlayRepeatMode,
                queue = autoPlayQueueState.third,
                currentSong = autoPlayCurrentSong,
            )
            if (extraSongs.isNotEmpty()) {
                extraSongs.forEach { playerViewModel.addSongToQueue(it) }
                playerViewModel.sendToast(getString(R.string.explore_auto_play_added, extraSongs.size))
            }
        }

        val queuesNavigationMode by playerViewModel.queuesNavigationMode.collectAsStateWithLifecycle()
        val pendingQueueSwitcherMode by _pendingQueueSwitcherNavigation.collectAsStateWithLifecycle()
        LaunchedEffect(playerViewModel, navController) {
            playerViewModel.openQueuesScreenEvents.collect {
                navController.navigateSafely(Screen.Queues.route) {
                    launchSingleTop = true
                }
            }
        }
        LaunchedEffect(pendingQueueSwitcherMode, isMediaControllerReady) {
            val preferScreen = pendingQueueSwitcherMode ?: return@LaunchedEffect
            if (!isMediaControllerReady) return@LaunchedEffect
            if (preferScreen && queuesNavigationMode == com.drliki.MusicLi.data.model.QueuesNavigationMode.DEDICATED_SCREEN) {
                playerViewModel.collapsePlayerSheet()
                repeat(20) {
                    if (navController.navigateSafely(Screen.Queues.route) { launchSingleTop = true }) {
                        _pendingQueueSwitcherNavigation.value = null
                        return@LaunchedEffect
                    }
                    delay(80)
                }
            }
            playerViewModel.openQueueSwitcher()
            _pendingQueueSwitcherNavigation.value = null
        }

        var canShowLoadingIndicator by remember { mutableStateOf(false) }
        var loadingShownTimestamp by remember { mutableStateOf(0L) }
        val minimumDisplayDuration = 1500L

        val shouldPotentiallyShowLoading = isSyncing && !hasCompletedInitialSync

        LaunchedEffect(shouldPotentiallyShowLoading) {
            if (shouldPotentiallyShowLoading) {
                delay(300L)
                if (mainViewModel.isSyncing.value && !mainViewModel.hasCompletedInitialSync.value) {
                    canShowLoadingIndicator = true
                    loadingShownTimestamp = System.currentTimeMillis()
                }
            } else {
                if (canShowLoadingIndicator && loadingShownTimestamp > 0) {
                    val elapsed = System.currentTimeMillis() - loadingShownTimestamp
                    val remaining = minimumDisplayDuration - elapsed
                    if (remaining > 0) {
                        delay(remaining)
                    }
                }
                canShowLoadingIndicator = false
                loadingShownTimestamp = 0L
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            MainUI(playerViewModel, navController)

            if (canShowLoadingIndicator) {
                LoadingOverlay(syncProgress)
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Composable
    private fun MainUI(
        playerViewModel: PlayerViewModel,
        navController: NavHostController
    ) = traceSection("MainActivity.MainUI") {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        var isSearchBarActive by rememberSaveable { mutableStateOf(false) }
        val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
        val useNavigationRail =
            windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

        val routesWithHiddenNavigationBar = remember {
            setOf(
                Screen.Search.route,
                Screen.Settings.route,
                Screen.Accounts.route,
                Screen.PlaylistDetail.route,
                Screen.DailyMixScreen.route,
                Screen.RecentlyPlayed.route,
                Screen.GenreDetail.route,
                Screen.AlbumDetail.route,
                Screen.ArtistDetail.route,
                Screen.DJSpace.route,
                Screen.NavBarCrRad.route,
                Screen.About.route,
                Screen.Licenses.route,
                Screen.Stats.route,
                Screen.Recap.route,
                Screen.EditTransition.route,
                Screen.Experimental.route,
                Screen.LyricsSettings.route,
                Screen.BulkLyricsEmbed.route,
                Screen.ArtistSettings.route,
                Screen.Equalizer.route,
                Screen.SettingsCategory.route,
                Screen.DelimiterConfig.route,
                Screen.PaletteStyle.route,
                Screen.RecentlyPlayed.route,
                Screen.DeviceCapabilities.route,
                Screen.EasterEgg.route,
                Screen.WordDelimiterConfig.route,
                Screen.ExcludedDirectories.route,
                Screen.AudioBookmarks.route,
                Screen.AudioBookmarkFolder.route,
                Screen.StorageSense.route,
                Screen.Updates.route
            )
        }
        val shouldHideNavigationBar by remember(currentRoute, isSearchBarActive) {
            derivedStateOf {
                if (currentRoute == Screen.Search.route && isSearchBarActive) {
                    true
                } else {
                    currentRoute?.let { route ->
                        routesWithHiddenNavigationBar.any { hiddenRoute ->
                            if (hiddenRoute.contains("{")) {
                                route.startsWith(hiddenRoute.substringBefore("{"))
                            } else {
                                route == hiddenRoute
                            }
                        }
                    } ?: false
                }
            }
        }

        val navBarStyle by playerViewModel.navBarStyle.collectAsStateWithLifecycle()
        val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
        val navBarCornerRadiusRaw by playerViewModel.navBarCornerRadius.collectAsStateWithLifecycle()
        val navBarCornerRadius = sanitizeNavBarCornerRadius(navBarCornerRadiusRaw)
        val useSmoothCorners by playerViewModel.useSmoothCorners.collectAsStateWithLifecycle()
        val isMiniPlayerDismissing by playerViewModel.isMiniPlayerDismissing.collectAsStateWithLifecycle()
        val hapticsEnabled by playerViewModel.hapticsEnabled.collectAsStateWithLifecycle()
        val rootView = LocalView.current
        val platformHapticFeedback = LocalHapticFeedback.current
        val appHapticsConfig = remember(hapticsEnabled) {
            AppHapticsConfig(enabled = hapticsEnabled)
        }
        val scopedHapticFeedback = remember(platformHapticFeedback, appHapticsConfig.enabled) {
            if (appHapticsConfig.enabled) platformHapticFeedback else NoOpHapticFeedback
        }

        val systemNavBarInset = sanitizeNavigationBarBottomInset(
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        )

        LaunchedEffect(hapticsEnabled, rootView) {
            rootView.isHapticFeedbackEnabled = hapticsEnabled
            rootView.rootView?.isHapticFeedbackEnabled = hapticsEnabled
        }

        val horizontalPadding = if (navBarStyle == NavBarStyle.DEFAULT) {
            if (systemNavBarInset > 30.dp) 14.dp else systemNavBarInset
        } else {
            0.dp
        }
        val animatedBottomBarPadding by animateDpAsState(
            targetValue = if (navBarStyle == NavBarStyle.FULL_WIDTH) 0.dp else systemNavBarInset,
            animationSpec = tween(400),
            label = "BottomBarPadding"
        )
        val bottomBarPadding = animatedBottomBarPadding
        val navBarHeight = resolveNavBarSurfaceHeight(navBarStyle, systemNavBarInset, navBarCompactMode)
        val navBarOccupiedHeight by remember(systemNavBarInset, navBarCompactMode, useNavigationRail) {
            derivedStateOf {
                resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode, useNavigationRail)
            }
        }
        val navBarVisibilityProgressState = animateFloatAsState(
            targetValue = if (shouldHideNavigationBar) 0f else 1f,
            animationSpec = tween(
                durationMillis = 220,
                easing = LinearOutSlowInEasing
            ),
            label = "NavBarVisibilityProgress"
        )
        val navBarVisibilityProgress by navBarVisibilityProgressState
        val visibleNavBarOccupiedHeight by remember(navBarOccupiedHeight, navBarVisibilityProgress) {
            derivedStateOf { navBarOccupiedHeight * navBarVisibilityProgress }
        }
        val miniPlayerBottomMargin by remember(systemNavBarInset, visibleNavBarOccupiedHeight, useNavigationRail) {
            derivedStateOf {
                if (useNavigationRail) {
                    systemNavBarInset
                } else if (visibleNavBarOccupiedHeight > systemNavBarInset) {
                    visibleNavBarOccupiedHeight
                } else {
                    systemNavBarInset
                }
            }
        }
        val shouldRenderNavigationBar by remember(shouldHideNavigationBar, navBarVisibilityProgress) {
            derivedStateOf {
                !shouldHideNavigationBar || navBarVisibilityProgress > 0.01f
            }
        }
        val isNavBarEffectivelyHidden by remember(shouldHideNavigationBar, navBarVisibilityProgress, useNavigationRail) {
            derivedStateOf {
                useNavigationRail || (shouldHideNavigationBar && navBarVisibilityProgress <= 0.01f)
            }
        }

        LaunchedEffect(userPreferencesRepository) {
            userPreferencesRepository.clearDeprecatedPlayerSheetPreference()
        }

        val showScrollbar by userPreferencesRepository.showScrollbarFlow.collectAsStateWithLifecycle(initialValue = true)
        val exploreEnabled by userPreferencesRepository.exploreEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
        val visibleNavItems = remember(exploreEnabled) {
            if (exploreEnabled) {
                MainNavItems
            } else {
                MainNavItems.filterNot { it.screen == Screen.Explore }.toImmutableList()
            }
        }

        CompositionLocalProvider(
            LocalAppHapticsConfig provides appHapticsConfig,
            LocalHapticFeedback provides scopedHapticFeedback,
            LocalShowScrollbar provides showScrollbar
        ) {
            val queuesNavigationMode by playerViewModel.queuesNavigationMode.collectAsStateWithLifecycle()
            val railVisible = useNavigationRail && !shouldHideNavigationBar
            val animatedRailContentCornerRadius by animateDpAsState(
                targetValue = if (railVisible) navBarCornerRadius.dp else 0.dp,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "ScaffoldCornerRadiusForRail"
            )
            val animatedRailOffset by animateDpAsState(
                targetValue = if (railVisible) 80.dp else 0.dp,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "MiniPlayerRailOffset"
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val containerHeight = this.maxHeight
                val containerWidth = this.maxWidth
                val screenHeightPx = remember(containerHeight, density) {
                    with(density) { containerHeight.toPx() }
                }

                val showPlayerContentInitially by remember {
                    playerViewModel.stablePlayerState
                        .map { it.currentSong?.id != null }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(initialValue = false)
                // The recap story is full screen; its own Play button closes it so the
                // player shows up again.
                val routesWithHiddenMiniPlayer = remember {
                    setOf(Screen.NavBarCrRad.route, Screen.Recap.route)
                }
                val shouldHideMiniPlayer by remember(currentRoute) {
                    derivedStateOf { currentRoute in routesWithHiddenMiniPlayer }
                }

                val miniPlayerH = with(density) { MiniPlayerHeight.toPx() }
                val totalSheetHeightWhenContentCollapsedPx = if (showPlayerContentInitially && !shouldHideMiniPlayer) miniPlayerH else 0f

                val bottomMargin = miniPlayerBottomMargin

                val spacerPx = with(density) { MiniPlayerBottomSpacer.toPx() }
                val bottomMarginPx = with(density) { bottomMargin.toPx() }
                val sheetCollapsedTargetY = calculatePlayerSheetCollapsedTargetY(
                    containerHeightPx = screenHeightPx,
                    collapsedContentHeightPx = totalSheetHeightWhenContentCollapsedPx,
                    bottomMarginPx = bottomMarginPx,
                    bottomSpacerPx = spacerPx
                )

                val appOverlayBlurEnabled by remember {
                    userPreferencesRepository.appOverlayBlurEnabledFlow
                }.collectAsStateWithLifecycle(initialValue = false)
                val overlayBlurRadiusDp by remember {
                    derivedStateOf {
                        val fraction = playerViewModel.playerContentExpansionFraction.value
                        if (appOverlayBlurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fraction > 0.05f) {
                            (fraction * 14f).toInt().dp
                        } else {
                            0.dp
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (overlayBlurRadiusDp > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(overlayBlurRadiusDp)
                            } else {
                                Modifier
                            }
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    if (useNavigationRail) {
                        AnimatedVisibility(
                            visible = !shouldHideNavigationBar,
                            enter = expandHorizontally(
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                            ) + fadeIn(animationSpec = tween(180)),
                            exit = shrinkHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                            ) + fadeOut(animationSpec = tween(140))
                        ) {
                            val onSearchIconDoubleTap = remember(playerViewModel) {
                                { playerViewModel.onSearchNavIconDoubleTapped() }
                            }
                            val onQueuesClick = remember(queuesNavigationMode, navController, playerViewModel) {
                                {
                                    playerViewModel.openSavedQueuesOrSwitcher()
                                    Unit
                                }
                            }
                            PlayerNavigationRail(
                                navController = navController,
                                navItems = visibleNavItems,
                                currentRoute = currentRoute,
                                onSearchIconDoubleTap = onSearchIconDoubleTap,
                                onQueuesClick = onQueuesClick,
                            )
                        }
                    }

                    Scaffold(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (useNavigationRail) {
                                    Modifier.clip(
                                        RoundedCornerShape(
                                            topStart = animatedRailContentCornerRadius,
                                            bottomStart = animatedRailContentCornerRadius
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                bottomBar = {
                    // Reserves the bar's height for innerPadding; the bar itself is drawn above
                    // the player sheet further down.
                    if (!useNavigationRail && shouldRenderNavigationBar) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(navBarOccupiedHeight)
                        )
                    }
                }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        AppNavigation(
                            playerViewModel = playerViewModel,
                            navController = navController,
                            paddingValues = innerPadding,
                            userPreferencesRepository = userPreferencesRepository,
                            onSearchBarActiveChange = { isSearchBarActive = it },
                        )

                        val dismissUndoBarSlice by remember {
                            playerViewModel.playerUiState
                                .map { state ->
                                    DismissUndoBarSlice(
                                        isVisible = state.showDismissUndoBar,
                                        durationMillis = state.undoBarVisibleDuration
                                    )
                                }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = DismissUndoBarSlice())
                        val onUndoDismissPlaylist = remember(playerViewModel) {
                            { playerViewModel.undoDismissPlaylist() }
                        }
                        val onCloseDismissUndoBar = remember(playerViewModel) {
                            { playerViewModel.hideDismissUndoBar() }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = dismissUndoBarSlice.isVisible,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = innerPadding.calculateBottomPadding() + MiniPlayerBottomSpacer)
                                .padding(horizontal = horizontalPadding)
                        ) {
                            DismissUndoBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(MiniPlayerHeight)
                                    .padding(horizontal = 14.dp),
                                onUndo = onUndoDismissPlaylist,
                                onClose = onCloseDismissUndoBar,
                                durationMillis = dismissUndoBarSlice.durationMillis
                            )
                        }

                        SmartMixHost(
                            playerViewModel = playerViewModel,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = innerPadding.calculateBottomPadding() + MiniPlayerHeight)
                                .padding(horizontal = horizontalPadding)
                        )

                        com.drliki.MusicLi.presentation.components.queue.MultiQueueOverlaysHost(
                            playerViewModel = playerViewModel
                        )
                    }
                }
                }

                // Overlay the dim scrim and player sheet above both the navigation rail and main
                // scaffold so expanding Now Playing covers the full window smoothly without
                // unmounting the rail or shifting layout width mid-transition.
                val isExpandedOrExpanding by remember {
                    derivedStateOf {
                        playerViewModel.playerContentExpansionFraction.value > 0.01f
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = isExpandedOrExpanding,
                    enter = fadeIn(animationSpec = tween(durationMillis = 350)),
                    exit = fadeOut(animationSpec = tween(durationMillis = 350)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerLowest.copy(
                                    alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.35f else 0.6f
                                )
                            )
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    playerViewModel.collapsePlayerSheet()
                                }
                            }
                    )
                }

                val miniPlayerWidth = 460.dp
                val miniPlayerPaddingStart: Dp
                val miniPlayerPaddingEnd: Dp
                if (useNavigationRail) {
                    val contentWidth = (containerWidth - animatedRailOffset).coerceAtLeast(0.dp)
                    val centeredPadding = maxOf(12.dp, (contentWidth - miniPlayerWidth) / 2)
                    miniPlayerPaddingStart = animatedRailOffset + centeredPadding
                    miniPlayerPaddingEnd = centeredPadding
                } else {
                    miniPlayerPaddingStart = horizontalPadding
                    miniPlayerPaddingEnd = horizontalPadding
                }

                UnifiedPlayerSheetV2(
                    playerViewModel = playerViewModel,
                    sheetCollapsedTargetY = sheetCollapsedTargetY,
                    collapsedStateHorizontalPadding = miniPlayerPaddingStart,
                    collapsedStateHorizontalPaddingStart = miniPlayerPaddingStart,
                    collapsedStateHorizontalPaddingEnd = miniPlayerPaddingEnd,
                    hideMiniPlayer = shouldHideMiniPlayer,
                    containerHeight = containerHeight,
                    containerWidth = containerWidth,
                    navController = navController,
                    isNavBarHidden = isNavBarEffectivelyHidden
                )

                // Phones draw the bottom bar here, above the player sheet. The sheet's container
                // spans the strip below the mini player, so in the Scaffold's bottomBar slot the
                // navigation items sat under it and never received taps (#272).
                if (!useNavigationRail && shouldRenderNavigationBar) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        val currentSongId by remember {
                            playerViewModel.stablePlayerState
                                .map { it.currentSong?.id }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = null)
                        val showPlayerContentArea = currentSongId != null
                        val navBarElevation = 3.dp

                        val animatedNavBarCornerRadius = animateDpAsState(
                            targetValue = navBarCornerRadius.dp,
                            animationSpec = tween(400),
                            label = "NavBarCornerRadius"
                        )

                        val animatedDefaultTopCornerRadius = animateDpAsState(
                            targetValue = if (showPlayerContentArea && !isMiniPlayerDismissing) 10.dp else navBarCornerRadius.dp,
                            animationSpec = tween(400),
                            label = "NavBarDefaultTopCornerRadius"
                        )

                        var componentHeightPx by remember { mutableStateOf(0) }
                        val shadowOverflowPx = remember(navBarElevation, density) {
                            with(density) { (navBarElevation * 8).toPx() }
                        }
                        val bottomBarPaddingPx = remember(bottomBarPadding, density) {
                            with(density) { bottomBarPadding.toPx() }
                        }
                        val navBarElevationPx = remember(navBarElevation, density) {
                            with(density) { navBarElevation.toPx() }
                        }
                        val navBarShapeCache = remember { NavBarShapeCache() }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(navBarOccupiedHeight)
                                .clipToBounds()
                        ) {
                            val onSearchIconDoubleTap = remember(playerViewModel) {
                                { playerViewModel.onSearchNavIconDoubleTapped() }
                            }

                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(bottom = bottomBarPadding)
                                    .onSizeChanged { componentHeightPx = it.height }
                                    .graphicsLayer {
                                        val expansionHide = if (showPlayerContentArea) {
                                            playerViewModel.playerContentExpansionFraction.value.coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                        val routeHide = (1f - navBarVisibilityProgressState.value).coerceIn(0f, 1f)
                                        val hideFraction = maxOf(expansionHide, routeHide)
                                        translationY = (componentHeightPx + shadowOverflowPx + bottomBarPaddingPx) * hideFraction
                                        alpha = 1f
                                    }
                                    .height(navBarHeight)
                                    .padding(horizontal = horizontalPadding)
                                    .graphicsLayer {
                                        val fraction = playerViewModel.playerContentExpansionFraction.value
                                        val topDp = when {
                                            navBarStyle == NavBarStyle.DEFAULT -> animatedDefaultTopCornerRadius.value
                                            navBarStyle == NavBarStyle.FULL_WIDTH -> lerp(navBarCornerRadius.dp, 26.dp, fraction)
                                            showPlayerContentArea -> if (fraction < 0.2f) {
                                                lerp(navBarCornerRadius.dp, 26.dp, (fraction / 0.2f).coerceIn(0f, 1f))
                                            } else {
                                                26.dp
                                            }
                                            else -> navBarCornerRadius.dp
                                        }
                                        val bottomDp = when (navBarStyle) {
                                            NavBarStyle.FULL_WIDTH -> 0.dp
                                            else -> animatedNavBarCornerRadius.value
                                        }
                                        shape = navBarShapeCache.get(this, topDp.toPx(), bottomDp.toPx(), useSmoothCorners)
                                        clip = true
                                        shadowElevation = navBarElevationPx
                                    },
                                color = NavigationBarDefaults.containerColor
                            ) {
                                PlayerInternalNavigationBar(
                                    navController = navController,
                                    navItems = visibleNavItems,
                                    currentRoute = currentRoute,
                                    navBarStyle = navBarStyle,
                                    compactMode = navBarCompactMode,
                                    bottomBarPadding = bottomBarPadding,
                                    onSearchIconDoubleTap = onSearchIconDoubleTap,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun LoadingOverlay(syncProgress: SyncProgress) {
        val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
            targetValue = syncProgress.progress,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                stiffness = androidx.compose.animation.core.Spring.StiffnessLow
            ),
            label = "SyncProgressAnimation"
        )
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.9f))
                .clickable(enabled = false, onClick = {}),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                CircularWavyProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.sync_preparing_library),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                
                if (syncProgress.hasProgress) {
                    Spacer(modifier = Modifier.height(16.dp))
                    androidx.compose.material3.LinearWavyProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.sync_scanned_count,
                            syncProgress.currentCount,
                            syncProgress.totalCount
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }


    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onStart() {
        super.onStart()
        LogUtils.d(this, "onStart")
        playerViewModel.onMainActivityStart()

        if (intent.getBooleanExtra("is_benchmark", false)) {
        }

        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        mediaControllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        mediaControllerFuture?.addListener({
        }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        super.onStop()
        LogUtils.d(this, "onStop")
        if (!isInPictureInPictureMode) {
            syncedVideoViewModel.setHostVisibility(false)
        }
        mediaControllerFuture?.let {
            MediaController.releaseFuture(it)
        }
    }

    override fun onDestroy() {
        pipActionReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        pipActionReceiver = null
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && latestCanAutoEnterPip) {
            enterPipFromApp()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPictureInPictureModeState = isInPictureInPictureMode
    }

    private fun enterPipFromApp() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        if (isInPictureInPictureMode || isFinishing || isDestroyed) return
        val params = latestPipParams ?: PipParamsHelper.buildPipParams(
            context = this,
            isPlaying = playerViewModel.stablePlayerState.value.isPlaying,
            isVideoMode = false,
            videoAspectRatio = 1f,
            autoEnterEnabled = false,
        )
        runCatching { enterPictureInPictureMode(params) }
            .onFailure { e -> Timber.tag("MainActivity").w(e, "Failed to enter PiP mode") }
    }

    override fun onResume() {
        super.onResume()
    }

    // configChanges keeps this activity alive across fold/unfold, so re-check the phone lock here.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        PhoneOrientationPolicy.apply(this)
    }

    private fun applyPreferredRefreshRate(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return@runCatching

            val params = window.attributes
            if (!enabled) {
                if (params.preferredDisplayModeId != 0) {
                    params.preferredDisplayModeId = 0
                    window.attributes = params
                }
                return@runCatching
            }

            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: currentMode

            if (bestMode.refreshRate > 61f && params.preferredDisplayModeId != bestMode.modeId) {
                params.preferredDisplayModeId = bestMode.modeId
                window.attributes = params
            }
        }
    }

}

/**
 * Returns a cached Shape instance for a quantized (top, bottom) radius pair.
 * Because the instance identity is stable while the radii don't move past a
 * sub-pixel threshold, the graphics layer reuses its cached Outline between
 * frames and only re-clips when the radius actually changes.
 */
private class NavBarShapeCache {
    private var lastTopPx: Float = Float.NaN
    private var lastBottomPx: Float = Float.NaN
    private var lastSmooth: Boolean = true
    private var cached: androidx.compose.ui.graphics.Shape = RectangleShape

    fun get(
        density: androidx.compose.ui.unit.Density,
        topPx: Float,
        bottomPx: Float,
        smooth: Boolean
    ): androidx.compose.ui.graphics.Shape {
        if (smooth == lastSmooth &&
            !lastTopPx.isNaN() &&
            kotlin.math.abs(topPx - lastTopPx) < 0.5f &&
            kotlin.math.abs(bottomPx - lastBottomPx) < 0.5f
        ) {
            return cached
        }
        lastTopPx = topPx
        lastBottomPx = bottomPx
        lastSmooth = smooth
        cached = with(density) {
            DynamicSmoothCornerShape(
                useSmoothCorners = smooth,
                topRadius = topPx.toDp(),
                bottomRadius = bottomPx.toDp()
            )
        }
        return cached
    }
}

/**
 * Fixed-radius corner shape. Swaps AbsoluteSmoothCornerShape for a plain
 * RoundedCornerShape when smooth corners are disabled in settings. The radius
 * values are identical in both branches, so the animated radius behavior is
 * unchanged regardless of which delegate is active. The resulting Outline is
 * cached per (size, layoutDirection) so repeated draws are cheap.
 */
private class DynamicSmoothCornerShape(
    private val useSmoothCorners: Boolean,
    private val topRadius: androidx.compose.ui.unit.Dp,
    private val bottomRadius: androidx.compose.ui.unit.Dp
) : androidx.compose.ui.graphics.Shape {

    private var cachedSize: androidx.compose.ui.geometry.Size =
        androidx.compose.ui.geometry.Size.Unspecified
    private var cachedLayoutDirection: androidx.compose.ui.unit.LayoutDirection? = null
    private var cachedOutline: androidx.compose.ui.graphics.Outline? = null

    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        cachedOutline?.let {
            if (cachedSize == size && cachedLayoutDirection == layoutDirection) return it
        }

        val delegate: androidx.compose.ui.graphics.Shape = if (useSmoothCorners) {
            AbsoluteSmoothCornerShape(
                cornerRadiusTL = topRadius,
                smoothnessAsPercentTL = 60,
                cornerRadiusTR = topRadius,
                smoothnessAsPercentTR = 60,
                cornerRadiusBL = bottomRadius,
                smoothnessAsPercentBL = 60,
                cornerRadiusBR = bottomRadius,
                smoothnessAsPercentBR = 60
            )
        } else {
            RoundedCornerShape(
                topStart = topRadius,
                topEnd = topRadius,
                bottomEnd = bottomRadius,
                bottomStart = bottomRadius
            )
        }

        return delegate.createOutline(size, layoutDirection, density).also {
            cachedSize = size
            cachedLayoutDirection = layoutDirection
            cachedOutline = it
        }
    }
}
