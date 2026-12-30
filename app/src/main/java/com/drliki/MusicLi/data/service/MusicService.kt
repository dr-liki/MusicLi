package com.drliki.MusicLi.data.service

import android.app.BackgroundServiceStartNotAllowedException
import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.media3.common.C
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Rating
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.drliki.MusicLi.PixelPlayerApplication
import com.drliki.MusicLi.MainActivity
import com.drliki.MusicLi.MainActivityIntentContract
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.diagnostics.AdvancedPerformanceDiagnostics
import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.data.model.PlayerInfo
import com.drliki.MusicLi.data.navidrome.NavidromeSongUri
import com.drliki.MusicLi.data.model.PlaybackQueueItemSnapshot
import com.drliki.MusicLi.data.model.PlaybackQueueSnapshot
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.DEFAULT_PLAY_PAUSE_FADE_DURATION_MS
import com.drliki.MusicLi.data.preferences.PreviousButtonBehavior
import com.drliki.MusicLi.data.preferences.ThemePreferencesRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.LyricsRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import com.drliki.MusicLi.data.service.origin.OriginOsMusicCard
import com.drliki.MusicLi.data.service.player.AudioDecoderPolicy
import com.drliki.MusicLi.data.service.player.DualPlayerEngine
import com.drliki.MusicLi.data.service.player.FadingPlayer
import com.drliki.MusicLi.data.service.player.MappingPlayer
import com.drliki.MusicLi.data.service.player.PreviousButtonPlayer
import com.drliki.MusicLi.data.service.player.TransitionController
import com.drliki.MusicLi.data.service.player.selectCanonicalCloudPlaybackUri
import com.drliki.MusicLi.ui.glancewidget.ControlWidget4x2
import com.drliki.MusicLi.ui.glancewidget.PixelPlayerGlanceWidget
import com.drliki.MusicLi.ui.glancewidget.PlayerActions
import com.drliki.MusicLi.ui.glancewidget.PlayerInfoStateDefinition
import com.drliki.MusicLi.utils.AlbumArtUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import com.drliki.MusicLi.data.equalizer.EqualizerManager
import com.drliki.MusicLi.data.equalizer.ExternalAudioEffectSession
import com.drliki.MusicLi.data.model.WidgetThemeColors
import com.drliki.MusicLi.data.preferences.AlbumArtColorAccuracy
import com.drliki.MusicLi.data.preferences.AlbumArtPaletteStyle
import com.drliki.MusicLi.presentation.viewmodel.ColorSchemeProcessor
import androidx.compose.ui.graphics.toArgb
import com.drliki.MusicLi.ui.glancewidget.BarWidget4x1
import com.drliki.MusicLi.ui.glancewidget.GridWidget2x2
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import com.drliki.MusicLi.data.preferences.ThemePreference
import com.drliki.MusicLi.presentation.viewmodel.ColorSchemePair
import com.drliki.MusicLi.utils.ArtworkTransportSanitizer
import com.drliki.MusicLi.utils.MediaItemBuilder
import com.drliki.MusicLi.data.navidrome.NavidromeRepository
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository
import com.drliki.MusicLi.di.AppScope
import com.drliki.MusicLi.presentation.viewmodel.ListeningStatsTracker
import kotlin.math.abs
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision

import javax.inject.Inject
import androidx.core.net.toUri

/**
 * Task removal must never tear down active playback when the user has opted into
 * background playback; in every other case the service should shut down cleanly
 * instead of lingering half-alive until the system reclaims it.
 */
internal fun shouldContinuePlaybackAfterTaskRemoved(
    hasForegroundPlaybackIntent: Boolean,
    keepPlayingInBackground: Boolean
): Boolean {
    return hasForegroundPlaybackIntent && keepPlayingInBackground
}

/**
 * A start only needs the temporary foreground placeholder when Android demands one:
 * an explicit startForegroundService() fallback (forced extra or a marked pending
 * start), or a media-button start that onCreate has not already promoted while
 * playback is not foreground yet. Plain startService() widget actions never do, so
 * they neither flash the placeholder nor stop the service afterwards.
 */
internal fun requiresTemporaryForegroundForStart(
    forcedForegroundStart: Boolean,
    pendingTemporaryForegroundStart: Boolean,
    isMediaButtonIntent: Boolean,
    startedTemporaryForegroundInOnCreate: Boolean,
    serviceAlreadyForeground: Boolean
): Boolean {
    return forcedForegroundStart ||
        pendingTemporaryForegroundStart ||
        (isMediaButtonIntent &&
            !startedTemporaryForegroundInOnCreate &&
            !serviceAlreadyForeground)
}

suspend fun loadArtworkBytesViaCoil(context: Context, uri: Uri): ByteArray? {
    val appContext = context.applicationContext
    val request = ImageRequest.Builder(appContext)
        .data(uri)
        .size(
            ArtworkTransportSanitizer.WIDGET_CONFIG.maxDimensionPx,
            ArtworkTransportSanitizer.WIDGET_CONFIG.maxDimensionPx,
        )
        .precision(Precision.INEXACT)
        .allowHardware(false)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
        .build()

    return runCatching {
        val drawable = appContext.imageLoader.execute(request).drawable ?: return@runCatching null
        val fallbackSizePx = ArtworkTransportSanitizer.WIDGET_CONFIG.maxDimensionPx
        val bitmap = drawable.toBitmap(
            width = drawable.intrinsicWidth.takeIf { it > 0 } ?: fallbackSizePx,
            height = drawable.intrinsicHeight.takeIf { it > 0 } ?: fallbackSizePx,
            config = Bitmap.Config.ARGB_8888,
        )
        val encodedBytes = ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
            output.toByteArray()
        }
        ArtworkTransportSanitizer.sanitizeEncodedBytes(
            data = encodedBytes,
            config = ArtworkTransportSanitizer.WIDGET_CONFIG,
        )
    }.getOrElse { error ->
        Timber.tag("MusicService_PixelPlayer").w(error, "Artwork read failed via Coil for uri=%s", uri)
        null
    }
}


@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MusicService : MediaLibraryService() {

    @Inject
    lateinit var engine: DualPlayerEngine
    @Inject
    lateinit var controller: TransitionController
    @Inject
    lateinit var musicRepository: MusicRepository
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository
    @Inject
    lateinit var playlistPreferencesRepository: com.drliki.MusicLi.data.preferences.PlaylistPreferencesRepository
    @Inject
    lateinit var themePreferencesRepository: ThemePreferencesRepository
    @Inject
    lateinit var equalizerManager: EqualizerManager
    @Inject
    lateinit var externalAudioEffectSession: ExternalAudioEffectSession
    @Inject
    lateinit var colorSchemeProcessor: ColorSchemeProcessor
    @Inject
    lateinit var replayGainManager: com.drliki.MusicLi.data.media.ReplayGainManager
    @Inject
    lateinit var navidromeRepository: NavidromeRepository
    @Inject
    lateinit var exploreRepository: ExploreRepository
    @Inject
    lateinit var listeningStatsTracker: ListeningStatsTracker
    @Inject
    lateinit var sleepTimerSession: SleepTimerSession
    @Inject
    lateinit var autoMediaBrowseTree: AutoMediaBrowseTree
    @Inject
    lateinit var multiQueueRepository: com.drliki.MusicLi.data.repository.MultiQueueRepository
    @Inject
    lateinit var queueStateHolder: com.drliki.MusicLi.presentation.viewmodel.QueueStateHolder
    @Inject
    lateinit var dailyMixManager: com.drliki.MusicLi.data.DailyMixManager
    @Inject
    lateinit var lyricsRepository: LyricsRepository
    @Inject
    lateinit var appShortcutManager: com.drliki.MusicLi.utils.AppShortcutManager
    @Inject
    @AppScope
    lateinit var appScope: CoroutineScope

    private var userPlaybackSpeed = 1f
    @Volatile
    private var activeQueuePlaybackSpeed: Float? = null
    @Volatile
    private var perQueuePlaybackSpeedEnabled = true

    // ReplayGain volume-normalization state + logic, extracted to a standalone
    // component. Lazily built so the Hilt-injected engine/replayGainManager and the
    // service scope are ready before first use (first playback event).
    private val replayGainProcessor by lazy {
        ReplayGainProcessor(
            engine = engine,
            replayGainManager = replayGainManager,
            scope = serviceScope,
            currentSessionMediaItem = { mediaSession?.player?.currentMediaItem },
        )
    }

    private var favoriteSongIds = emptySet<String>()
    private var mediaSession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var keepPlayingInBackground = true
    @Volatile
    private var isAndroidAutoEnabled = true
    @Volatile
    private var isCastSyncStarted = false
    private val castSyncCoordinator by lazy {
        CastSyncCoordinator(
            context = applicationContext,
            listeningStatsTracker = listeningStatsTracker,
            requestWidgetUpdate = { force -> requestWidgetFullUpdate(force) }
        )
    }
    private val controllerLastBrowsedParent = mutableMapOf<String, String>()
    private var originOsLyricsMediaId: String? = null
    private var originOsLyricsJob: Job? = null
    private val isSessionPlayingFlow = MutableStateFlow(false)
    private var isManualShuffleEnabled = false
    private var persistentShuffleEnabled = false
    private var previousButtonBehavior = PreviousButtonBehavior.DEFAULT
    private var playPauseFadeDurationMs = DEFAULT_PLAY_PAUSE_FADE_DURATION_MS
    private var previousMainThreadExceptionHandler: Thread.UncaughtExceptionHandler? = null
    private val sleepTimerController by lazy {
        SleepTimerController(
            engine = engine,
            session = sleepTimerSession,
            scope = serviceScope,
            alarmScheduler = AlarmManagerSleepTimerScheduler(this),
            sessionPlayer = { mediaSession?.player ?: engine.masterPlayer },
        )
    }
    private var playbackSnapshotPersistJob: Job? = null
    private var playbackSnapshotUnloadWriteJob: Job? = null
    private val playbackSnapshotItemCache =
        PlaybackSnapshotItemCache<PlaybackQueueItemSnapshot>()
    private var isRestoringPlaybackSnapshot = false
    private var isPlaybackUnloadInProgress = false
    @Volatile
    private var activeQueueId: String? = null
    @Volatile
    private var activeQueueTitle: String = ""
    @Volatile
    private var activeQueueSourceType: String = ""
    @Volatile
    private var isHandlingQueueFinishAction = false
    @Volatile
    private var lastPersistedOrderQueueId: String? = null
    @Volatile
    private var lastPersistedOrderHash: Long = 0L
    private var lastPersistedOrderSize: Int = -1
    private var periodicSnapshotJob: Job? = null
    @Volatile
    private var pendingAsyncPlaybackActionCount: Int = 0
    private val audioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private var headsetReconnectCallback: AudioDeviceCallback? = null
    private var shouldResumeAfterHeadsetReconnect = false
    private var lastNoisyPauseRealtimeMs = 0L
    private var resumeOnHeadsetReconnectEnabled = false
    private var temporaryForegroundStartedInOnCreate = false
    private var temporaryForegroundNotificationVisible = false

    companion object {
        private const val TAG = "MusicService_PixelPlayer"
        const val NOTIFICATION_ID = 101
        val ACTION_SLEEP_TIMER_EXPIRED =
            "${com.drliki.MusicLi.BuildConfig.APPLICATION_ID}.ACTION_SLEEP_TIMER_EXPIRED"
        const val ACTION_BLUETOOTH_AUTOPLAY = "com.drliki.MusicLi.ACTION_BLUETOOTH_AUTOPLAY"
        const val ACTION_QS_TILE_PLAY = "com.drliki.MusicLi.ACTION_QS_TILE_PLAY"
        private const val BLUETOOTH_AUTOPLAY_ROUTE_TIMEOUT_MS = 10_000L
        private const val BLUETOOTH_AUTOPLAY_ROUTE_POLL_MS = 500L
        private const val BLUETOOTH_AUTOPLAY_SETTLE_MS = 1_000L
        private const val BLUETOOTH_AUTOPLAY_SHUFFLE_ALL_LIMIT = 500
        val ACTION_TILE_RESUME_QUEUE =
            "${com.drliki.MusicLi.BuildConfig.APPLICATION_ID}.ACTION_TILE_RESUME_QUEUE"
        val ACTION_TILE_TOGGLE_PLAY_PAUSE =
            "${com.drliki.MusicLi.BuildConfig.APPLICATION_ID}.ACTION_TILE_TOGGLE_PLAY_PAUSE"
        val ACTION_CLEAR_ACTIVE_QUEUE_SESSION =
            "${com.drliki.MusicLi.BuildConfig.APPLICATION_ID}.ACTION_CLEAR_ACTIVE_QUEUE_SESSION"
        val EXTRA_FORCE_FOREGROUND_ON_START =
            "${com.drliki.MusicLi.BuildConfig.APPLICATION_ID}.extra.FORCE_FOREGROUND_ON_START"
        private const val PLAYBACK_SNAPSHOT_DEBOUNCE_MS = 400L
        private const val PLAYBACK_SNAPSHOT_PERIODIC_MS = 15_000L
        private const val UNLOAD_SNAPSHOT_FLUSH_TIMEOUT_MS = 1_500L
        private const val FORCED_WIDGET_STATE_DEBOUNCE_MS = 250L
        private const val MEDIA_SESSION_BUTTON_DEBOUNCE_MS = 250L
        private const val DEFERRED_SERVICE_STARTUP_WORK_DELAY_MS = 1_000L
        private const val PAUSED_RESTORE_PREPARE_QUEUE_LIMIT = 50
        private val pendingTemporaryForegroundStarts = AtomicInteger(0)

        private val APP_PACKAGE_PREFIX = com.drliki.MusicLi.BuildConfig.APPLICATION_ID
        private const val DEFAULT_STREAM_BUFFER_SIZE = 8 * 1024
        private const val WIDGET_ART_FAILURE_RETRY_MS = 30_000L
        private const val WIDGET_QUEUE_PREVIEW_LIMIT = 4
        private const val HEADSET_RECONNECT_RESUME_WINDOW_MS = 15_000L

        fun markPendingTemporaryForegroundStart() {
            pendingTemporaryForegroundStarts.incrementAndGet()
        }

        fun unmarkPendingTemporaryForegroundStart() {
            while (true) {
                val currentCount = pendingTemporaryForegroundStarts.get()
                if (currentCount <= 0) return
                if (pendingTemporaryForegroundStarts.compareAndSet(currentCount, currentCount - 1)) {
                    return
                }
            }
        }

        private fun consumePendingTemporaryForegroundStart(): Boolean {
            while (true) {
                val currentCount = pendingTemporaryForegroundStarts.get()
                if (currentCount <= 0) return false
                if (pendingTemporaryForegroundStarts.compareAndSet(currentCount, currentCount - 1)) {
                    return true
                }
            }
        }
    }

    private val playerSwapListener: (Player) -> Unit = { newPlayer ->
        publishMediaSessionPlayer(newPlayer, "Swapped MediaSession player to new instance.")
        replayGainProcessor.prepareForTransition(newPlayer)
        applyPlaybackSpeed(newPlayer)
    }

    private val transitionDisplayPlayerListener: (Player) -> Unit = { displayPlayer ->
        publishMediaSessionPlayer(
            displayPlayer,
            "Published incoming crossfade player to MediaSession."
        )
        replayGainProcessor.prepareForTransition(displayPlayer)
        applyPlaybackSpeed(displayPlayer)
    }

    private val transitionFinishedListener: () -> Unit = {
        replayGainProcessor.onTransitionFinished()
    }

    private fun Player.unwrapPreviousButtonPlayer(): Player {
        return (this as? PreviousButtonPlayer)?.innerPlayer ?: this
    }

    private fun Player.unwrapMappingPlayer(): Player {
        return (this as? MappingPlayer)?.innerPlayer ?: this
    }

    private fun Player.unwrapFadingPlayer(): Player {
        return (this as? FadingPlayer)?.innerPlayer ?: this
    }

    /** Wraps an engine player for the session; [unwrapSessionPlayer] is its inverse. */
    private fun wrapSessionPlayer(player: Player): Player {
        val fadingPlayer = FadingPlayer(
            innerPlayer = player,
            scope = appScope,
            fadeDurationMsProvider = { playPauseFadeDurationMs },
            // The session presents only one of the engine's players during a crossfade;
            // a pause/stop must cancel the transition so the other one stops too.
            onPauseOrStopRequested = { engine.cancelTransitionOnPauseOrStop() }
        )
        val mappingPlayer = MappingPlayer(
            innerPlayer = fadingPlayer,
            context = this,
            isOriginOsEnabled = { OriginOsMusicCard.isSupportedDevice() },
            originOsLoopModeProvider = {
                OriginOsMusicCard.loopModeOf(
                    shuffleEnabled = isManualShuffleEnabled,
                    repeatMode = fadingPlayer.repeatMode,
                )
            },
            isFavoriteSongProvider = { songId -> favoriteSongIds.contains(songId) },
        )
        return PreviousButtonPlayer(
            innerPlayer = mappingPlayer,
            behaviorProvider = { previousButtonBehavior }
        )
    }

    private fun Player.unwrapSessionPlayer(): Player =
        unwrapPreviousButtonPlayer().unwrapMappingPlayer().unwrapFadingPlayer()

    private fun notifyOriginOsPlaybackMetadata() {
        if (!OriginOsMusicCard.isSupportedDevice()) return
        (mediaSession?.player?.unwrapPreviousButtonPlayer() as? MappingPlayer)
            ?.notifyOriginOsMetadataChanged()
    }

    private fun notifyOriginOsListChanged(parentId: String) {
        if (!OriginOsMusicCard.isSupportedDevice()) return
        runCatching {
            mediaSession?.notifyChildrenChanged(parentId, Int.MAX_VALUE, null)
        }
    }

    private fun publishOriginOsLyricsForCurrentItem(mediaItem: MediaItem?) {
        if (!OriginOsMusicCard.isSupportedDevice()) return
        val mediaId = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
        if (mediaId == originOsLyricsMediaId && originOsLyricsJob?.isActive == true) return
        originOsLyricsMediaId = mediaId
        originOsLyricsJob?.cancel()
        if (mediaId == null) return

        originOsLyricsJob = serviceScope.launch {
            val lrc = MutableStateFlow<String?>(null)
            launch {
                val fetchedLrc = fetchOriginOsLrc(mediaId) ?: return@launch
                lrc.compareAndSet(null, fetchedLrc)
            }
            launch {
                OriginOsMusicCard.playerLyrics.collectLatest { playerLyrics ->
                    if (playerLyrics?.songId != mediaId) return@collectLatest
                    delay(OriginOsMusicCard.PLAYER_LYRICS_SETTLE_MS)
                    OriginOsMusicCard.lrcOf(playerLyrics.lines)?.let { lrc.value = it }
                }
            }
            lrc.collectLatest { formattedLrc ->
                if (formattedLrc.isNullOrBlank()) return@collectLatest
                val extras = OriginOsMusicCard.lyricsExtras(mediaId, formattedLrc)
                runCatching { mediaSession?.setSessionExtras(extras) }
                while (isActive) {
                    delay(OriginOsMusicCard.LYRICS_RESEND_INTERVAL_MS)
                    isSessionPlayingFlow.first { it }
                    runCatching { mediaSession?.setSessionExtras(extras) }
                }
            }
        }
    }

    private suspend fun fetchOriginOsLrc(songId: String): String? {
        val song = runCatching { musicRepository.getSong(songId).first() }.getOrNull() ?: return null
        val preference = runCatching { userPreferencesRepository.lyricsSourcePreferenceFlow.first() }
            .getOrDefault(com.drliki.MusicLi.data.model.LyricsSourcePreference.EMBEDDED_FIRST)
        val lyrics = runCatching {
            lyricsRepository.getLyrics(song = song, sourcePreference = preference)
        }.getOrNull() ?: return null
        return lyrics.synced?.let(OriginOsMusicCard::lrcOf)
    }

    private fun publishMediaSessionPlayer(player: Player, logMessage: String) {
        val session = mediaSession ?: return
        val oldPlayer = session.player
        val unwrappedOld = oldPlayer.unwrapSessionPlayer()
        if (unwrappedOld !== player) {
            oldPlayer.removeListener(playerListener)
            unwrappedOld.removeListener(playerListener)
            val wrappedPlayer = wrapSessionPlayer(player)
            session.player = wrappedPlayer
            wrappedPlayer.addListener(playerListener)
        }

        Timber.tag("MusicService").d(logMessage)
        isSessionPlayingFlow.value = player.isPlaying
        syncLocalListeningStatsFromPlayer(player)
        requestWidgetFullUpdate(force = true)
        refreshMediaSessionUi(session)
        notifyOriginOsPlaybackMetadata()
        notifyOriginOsListChanged(OriginOsMusicCard.LIST_CURRENT)
        publishOriginOsLyricsForCurrentItem(player.currentMediaItem)
    }

    private fun syncLocalListeningStatsFromPlayer(
        player: Player = engine.masterPlayer,
        forceNewSession: Boolean = false
    ) {
        val mediaItem = player.currentMediaItem
        val songId = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
        if (songId == null) {
            if (isCastSyncStarted && castSyncCoordinator.resolveRemoteSnapshot() != null) {
                return
            }
            if (
                player.mediaItemCount == 0 ||
                player.playbackState == Player.STATE_IDLE ||
                player.playbackState == Player.STATE_ENDED
            ) {
                listeningStatsTracker.onPlaybackStopped()
            }
            return
        }

        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val durationMs = player.duration
        val fallbackDurationMs = mediaItem.mediaMetadata.extras
            ?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L)
            ?: 0L
        val streamedSnapshot = if (songId.toLongOrNull() == null) {
            buildStreamedSongSnapshot(
                songId = songId,
                mediaItem = mediaItem,
                durationMs = durationMs,
                fallbackDurationMs = fallbackDurationMs,
            )
        } else {
            null
        }

        if (forceNewSession) {
            listeningStatsTracker.onTrackChanged(
                songId = songId,
                positionMs = positionMs,
                durationMs = durationMs,
                fallbackDurationMs = fallbackDurationMs,
                isPlaying = player.isPlaying,
                streamedMetadata = streamedSnapshot,
            )
        } else {
            listeningStatsTracker.ensureSession(
                songId = songId,
                positionMs = positionMs,
                durationMs = durationMs,
                fallbackDurationMs = fallbackDurationMs,
                isPlaying = player.isPlaying,
                streamedMetadata = streamedSnapshot,
            )
        }
    }

    private fun buildStreamedSongSnapshot(
        songId: String,
        mediaItem: MediaItem,
        durationMs: Long,
        fallbackDurationMs: Long,
    ): PlaybackStatsRepository.PlayedSongSnapshot? {
        val meta = mediaItem.mediaMetadata
        val extras = meta.extras
        val title = meta.title?.toString()?.trim().orEmpty()
        if (title.isBlank()) return null
        val resolvedDuration = when {
            durationMs > 0L && durationMs != C.TIME_UNSET -> durationMs
            fallbackDurationMs > 0L && fallbackDurationMs != C.TIME_UNSET -> fallbackDurationMs
            else -> 0L
        }
        return PlaybackStatsRepository.PlayedSongSnapshot(
            songId = songId,
            title = title,
            artist = meta.artist?.toString()?.trim().orEmpty(),
            album = extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM)?.trim()
                ?: meta.albumTitle?.toString()?.trim().orEmpty(),
            albumArtist = meta.albumArtist?.toString()?.trim(),
            genre = extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_GENRE)?.trim(),
            albumArtUriString = extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
                ?: meta.artworkUri?.toString(),
            contentUriString = extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
                ?: mediaItem.localConfiguration?.uri?.toString().orEmpty(),
            durationMs = resolvedDuration,
            year = extras?.getInt(MediaItemBuilder.EXTERNAL_EXTRA_YEAR) ?: 0,
            mimeType = extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_MIME_TYPE),
            bitrate = extras?.getInt(MediaItemBuilder.EXTERNAL_EXTRA_BITRATE)?.takeIf { it > 0 },
            sampleRate = extras?.getInt(MediaItemBuilder.EXTERNAL_EXTRA_SAMPLE_RATE)?.takeIf { it > 0 },
        )
    }

    override fun onCreate() {
        val existingHandler = Thread.currentThread().uncaughtExceptionHandler
        previousMainThreadExceptionHandler = existingHandler
        Thread.currentThread().setUncaughtExceptionHandler { thread, throwable ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                throwable is ForegroundServiceStartNotAllowedException
            ) {
                Timber.tag(TAG).w(throwable, "Suppressed ForegroundServiceStartNotAllowedException from Media3 internal path")
            } else {
                existingHandler?.uncaughtException(thread, throwable)
            }
        }

        // Marked foreground-service starts (media buttons, and the widget's
        // startForegroundService() fallback) are promoted here, before super.onCreate(),
        // so Hilt injection and MediaSession setup cannot use up Android's FGS deadline.
        // Plain binds and plain startService() starts are never marked, so opening the
        // app does not flash the temporary placeholder notification.
        temporaryForegroundStartedInOnCreate = consumePendingTemporaryForegroundStart()
        if (temporaryForegroundStartedInOnCreate) {
            startTemporaryForegroundForCommand()
        }

        super.onCreate()
        listeningStatsTracker.initialize(appScope)
        
        engine.initialize()
        replayGainProcessor.captureUserVolume(engine.masterPlayer.volume)
        syncLocalListeningStatsFromPlayer(engine.masterPlayer)

        engine.setOnPlayerAboutToBeReleasedListener { oldPlayer ->
            oldPlayer.removeListener(playerListener)
        }
        engine.addPlayerSwapListener(playerSwapListener)
        engine.addTransitionDisplayPlayerListener(transitionDisplayPlayerListener)
        engine.addTransitionFinishedListener(transitionFinishedListener)

        controller.initialize()
        sleepTimerController.attach()
        registerHeadsetReconnectMonitor()

        serviceScope.launch { equalizerManager.restoreFromPreferences() }

        serviceScope.launch {
            engine.activeAudioSessionId.collect { sessionId ->
                externalAudioEffectSession.open(sessionId)
            }
        }

        serviceScope.launch {
            userPreferencesRepository.keepPlayingInBackgroundFlow.collect { enabled ->
                keepPlayingInBackground = enabled
            }
        }

        serviceScope.launch {
            userPreferencesRepository.chromecastEnabledFlow.collect { enabled ->
                if (enabled) {
                    if (!isCastSyncStarted) {
                        castSyncCoordinator.start()
                        isCastSyncStarted = true
                    }
                } else if (isCastSyncStarted) {
                    castSyncCoordinator.stop()
                    isCastSyncStarted = false
                    requestWidgetFullUpdate(force = true)
                }
            }
        }

        serviceScope.launch {
            userPreferencesRepository.androidAutoEnabledFlow.collect { enabled ->
                isAndroidAutoEnabled = enabled
                mediaSession?.let { session ->
                    session.connectedControllers
                        .filter { isAndroidAutoController(it) }
                        .forEach { autoController ->
                            session.notifyChildrenChanged(
                                autoController,
                                AutoMediaBrowseTree.ROOT_ID,
                                0,
                                null
                            )
                        }
                }
            }
        }

        serviceScope.launch {
            userPreferencesRepository.audioOutputModeFlow.collect { mode ->
                engine.setAudioOutputMode(mode)
            }
        }

        serviceScope.launch {
            userPreferencesRepository.resumeOnHeadsetReconnectFlow.collect { enabled ->
                resumeOnHeadsetReconnectEnabled = enabled
                if (!enabled) {
                    clearHeadsetReconnectResume()
                }
            }
        }

        serviceScope.launch {
            userPreferencesRepository.persistentShuffleEnabledFlow.collect { enabled ->
                persistentShuffleEnabled = enabled
            }
        }

        serviceScope.launch {
            userPreferencesRepository.previousButtonBehaviorFlow.collect { behavior ->
                previousButtonBehavior = behavior
            }
        }

        serviceScope.launch {
            userPreferencesRepository.playPauseFadeDurationMsFlow.collect { durationMs ->
                playPauseFadeDurationMs = durationMs
            }
        }

        serviceScope.launch {
            userPreferencesRepository.replayGainEnabledFlow.collect { enabled ->
                replayGainProcessor.setEnabled(enabled)
                replayGainProcessor.apply(mediaSession?.player?.currentMediaItem)
            }
        }
        serviceScope.launch {
            userPreferencesRepository.replayGainUseAlbumGainFlow.collect { useAlbum ->
                replayGainProcessor.setUseAlbumGain(useAlbum)
                replayGainProcessor.apply(mediaSession?.player?.currentMediaItem)
            }
        }

        serviceScope.launch {
            userPreferencesRepository.playbackSpeedFlow.collect { speed ->
                userPlaybackSpeed = speed
                applyPlaybackSpeed(mediaSession?.player ?: engine.masterPlayer)
                requestWidgetFullUpdate(force = false)
            }
        }

        serviceScope.launch {
            userPreferencesRepository.perQueuePlaybackSpeedEnabledFlow.collect { enabled ->
                perQueuePlaybackSpeedEnabled = enabled
                applyPlaybackSpeed(mediaSession?.player ?: engine.masterPlayer)
                requestWidgetFullUpdate(force = false)
            }
        }

        serviceScope.launch {
            val persistent = userPreferencesRepository.persistentShuffleEnabledFlow.first()
            if (persistent) {
                isManualShuffleEnabled = userPreferencesRepository.isShuffleOnFlow.first()
                mediaSession?.let { refreshMediaSessionUi(it) }
            }
        }

        val callback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val controllerPackage = controller.packageName
                val hintKeys = controller.connectionHints.keySet().joinToString(",")
                Timber.tag(TAG).d(
                    "onConnect from package=%s uid=%s trusted=%s version=%s hints=[%s]",
                    controllerPackage,
                    controller.uid,
                    controller.isTrusted,
                    controller.controllerVersion,
                    hintKeys
                )
                if (isAndroidAutoController(controller) && !isAndroidAutoEnabled) {
                    Timber.tag(TAG).i(
                        "Rejecting Android Auto connection from %s (Android Auto disabled in settings)",
                        controllerPackage
                    )
                    return MediaSession.ConnectionResult.reject()
                }
                val defaultResult = super.onConnect(session, controller)
                val sessionCommandsBuilder = SessionCommands.Builder()
                    .addSessionCommands(defaultResult.availableSessionCommands.commands)
                if (isPrivilegedController(controller)) {
                    val customCommands = buildList {
                        add(MusicNotificationProvider.CUSTOM_COMMAND_CLOSE_PLAYER)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_LIKE)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_SET_FAVORITE_STATE)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_TOGGLE_SHUFFLE)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_ON)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_OFF)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_CYCLE_REPEAT_MODE)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_COUNTED_PLAY)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_COUNTED_PLAY)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_DURATION)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_END_OF_TRACK)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_SLEEP_TIMER)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_RESUME_QUEUE_BY_ID)
                        add(MusicNotificationProvider.CUSTOM_COMMAND_CLEAR_ACTIVE_QUEUE)
                        if (OriginOsMusicCard.isSupportedDevice()) {
                            add(OriginOsMusicCard.ACTION_PLAY_MODE)
                        }
                    }.map { SessionCommand(it, Bundle.EMPTY) }
                    customCommands.forEach { sessionCommandsBuilder.add(it) }
                }
                val currentItem = session.player.currentMediaItem
                if (currentItem != null && controller.packageName != packageName) {
                    val targetPkg = controller.packageName
                    serviceScope.launch(Dispatchers.IO) {
                        grantArtworkUriPermissions(targetPkg, listOf(currentItem))
                    }
                }

                // Only expose the full timeline to our own in-app MediaController and trusted
                // Android Auto controllers (so Auto's queue drawer displays tracks). Other external/legacy
                // controllers (including Bluetooth AVRCP via MediaSessionLegacyStub) otherwise
                // trigger unbounded MediaSessionCompat.setQueue ParceledListSlice IPC storms on
                // every crossfade swap and large-queue attachment.
                val exposeTimeline = controller.packageName == packageName ||
                    isAndroidAutoController(controller)
                val availablePlayerCommands = if (exposeTimeline) {
                    defaultResult.availablePlayerCommands
                } else {
                    defaultResult.availablePlayerCommands.buildUpon()
                        .remove(Player.COMMAND_GET_TIMELINE)
                        .build()
                }

                return MediaSession.ConnectionResult.accept(
                    sessionCommandsBuilder.build(),
                    availablePlayerCommands
                )
            }

            override fun onDisconnected(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ) {
                clearLastBrowsedParent(controller)
                super.onDisconnected(session, controller)
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                Timber.tag("MusicService")
                    .d("onCustomCommand received: ${customCommand.customAction}")
                if (!isPrivilegedController(controller)) {
                    Timber.tag(TAG).w(
                        "Rejected custom command %s from untrusted package=%s",
                        customCommand.customAction,
                        controller.packageName
                    )
                    return Futures.immediateFuture(
                        SessionResult(SessionError.ERROR_PERMISSION_DENIED)
                    )
                }
                when (customCommand.customAction) {
                    MusicNotificationProvider.CUSTOM_COMMAND_CLOSE_PLAYER -> {
                        closeNotificationPlayer()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_COUNTED_PLAY -> {
                        val count = args.getInt("count", 1)
                        sleepTimerController.startCountedPlay(count)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_COUNTED_PLAY -> {
                        sleepTimerController.stopCountedPlay()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_DURATION -> {
                        val minutes = args.getInt(
                            MusicNotificationProvider.EXTRA_SLEEP_TIMER_MINUTES,
                            0
                        )
                        sleepTimerController.setDurationTimer(minutes)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_END_OF_TRACK -> {
                        val enabled = args.getBoolean(
                            MusicNotificationProvider.EXTRA_END_OF_TRACK_ENABLED,
                            true
                        )
                        sleepTimerController.setEndOfTrackTimer(enabled)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_SLEEP_TIMER -> {
                        sleepTimerController.cancelTimer()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_TOGGLE_SHUFFLE -> {
                        val enabled = !isManualShuffleEnabled
                        updateManualShuffleState(session, enabled = enabled, broadcast = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_ON -> {
                        Timber.tag("MusicService")
                            .d("Executing SHUFFLE_ON. Current shuffleMode: ${session.player.shuffleModeEnabled}")
                        updateManualShuffleState(session, enabled = true, broadcast = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_OFF -> {
                        Timber.tag("MusicService")
                            .d("Executing SHUFFLE_OFF. Current shuffleMode: ${session.player.shuffleModeEnabled}")
                        updateManualShuffleState(session, enabled = false, broadcast = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE -> {
                        val enabled = args.getBoolean(
                            MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED,
                            false
                        )
                        updateManualShuffleState(session, enabled = enabled, broadcast = false)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CYCLE_REPEAT_MODE -> {
                        val currentMode = session.player.repeatMode
                        val newMode = when (currentMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        }
                        session.player.repeatMode = newMode
                        refreshMediaSessionUi(session)
                        requestWidgetFullUpdate(force = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_LIKE -> {
                        val songId = session.player.currentMediaItem?.mediaId
                            ?: return@onCustomCommand Futures.immediateFuture(
                                SessionResult(SessionError.ERROR_UNKNOWN)
                            )
                        val targetFavoriteState = !favoriteSongIds.contains(songId)
                        return setCurrentSongFavoriteState(
                            session = session,
                            targetFavoriteState = targetFavoriteState
                        )
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_FAVORITE_STATE -> {
                        val enabled = args.getBoolean(
                            MusicNotificationProvider.EXTRA_FAVORITE_ENABLED,
                            false
                        )
                        return setCurrentSongFavoriteState(
                            session = session,
                            targetFavoriteState = enabled
                        )
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_RESUME_QUEUE_BY_ID -> {
                        val queueId = args.getString(MusicNotificationProvider.EXTRA_QUEUE_ID)
                        if (!queueId.isNullOrBlank()) {
                            serviceScope.launch {
                                playSavedQueueInService(queueId)
                            }
                        }
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CLEAR_ACTIVE_QUEUE -> {
                        activeQueueId = null
                        activeQueueTitle = ""
                        activeQueueSourceType = ""
                        activeQueuePlaybackSpeed = null
                        applyPlaybackSpeed(session.player)
                        requestWidgetFullUpdate(force = true)
                    }
                    OriginOsMusicCard.ACTION_PLAY_MODE -> {
                        if (!OriginOsMusicCard.isSupportedDevice()) {
                            return@onCustomCommand Futures.immediateFuture(
                                SessionResult(SessionError.ERROR_NOT_SUPPORTED)
                            )
                        }
                        val loopMode = args.getInt(OriginOsMusicCard.KEY_LOOP_MODE, -1)
                        val (shuffleEnabled, repeatMode) = OriginOsMusicCard.playModesOf(loopMode)
                            ?: return@onCustomCommand Futures.immediateFuture(
                                SessionResult(SessionError.ERROR_BAD_VALUE)
                            )
                        session.player.repeatMode = repeatMode
                        updateManualShuffleState(session, enabled = shuffleEnabled, broadcast = true)
                        notifyOriginOsPlaybackMetadata()
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onSetRating(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaId: String,
                rating: Rating
            ): ListenableFuture<SessionResult> {
                if (!isPrivilegedController(controller)) {
                    return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
                }
                if (rating is HeartRating) {
                    return setCurrentSongFavoriteState(session, targetFavoriteState = rating.isHeart)
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onSetRating(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                rating: Rating
            ): ListenableFuture<SessionResult> {
                if (!isPrivilegedController(controller)) {
                    return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
                }
                if (rating is HeartRating) {
                    return setCurrentSongFavoriteState(session, targetFavoriteState = rating.isHeart)
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                return serviceScope.future {
                    if (isAndroidAutoController(controller) && !isAndroidAutoEnabled) {
                        return@future mutableListOf()
                    }
                    val sanitizedItems = mediaItems
                        .filterNot { it.mediaId == OriginOsMusicCard.EMPTY_LIST_MEDIA_ID }
                        .map { item ->
                            val queueTarget = OriginOsMusicCard.parseQueueBrowseMediaId(item.mediaId)
                            if (queueTarget != null) {
                                item.buildUpon().setMediaId(queueTarget.second).build()
                            } else {
                                item
                            }
                        }
                    if (sanitizedItems.isEmpty()) {
                        return@future mutableListOf()
                    }
                    val expandedItems = expandContainerMediaItems(sanitizedItems, controller)
                    resolveMediaItemsByIds(
                        requestedItems = expandedItems,
                        exposeInternalArtwork = controller.packageName == packageName,
                        refreshStreamAtIndex = if (controller.packageName != packageName) 0 else null
                    ).also { resolvedItems ->
                        grantArtworkUriPermissions(
                            controller.packageName,
                            resolvedItems.trustedArtworkGrantItems
                        )
                    }.mediaItems
                }
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                return serviceScope.future {
                    if (isAndroidAutoController(controller) && !isAndroidAutoEnabled) {
                        return@future MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                    }
                    if (mediaItems.size == 1 && mediaItems[0].mediaId == OriginOsMusicCard.EMPTY_LIST_MEDIA_ID) {
                        throw IllegalArgumentException("Empty OriginOS list placeholder")
                    }
                    val originQueueTarget = if (mediaItems.size == 1) {
                        OriginOsMusicCard.parseQueueBrowseMediaId(mediaItems[0].mediaId)
                    } else {
                        null
                    }
                    if (originQueueTarget != null) {
                        val (preferredIndex, targetSongId) = originQueueTarget
                        val queueItems = withContext(Dispatchers.Main.immediate) {
                            val activePlayer = mediaSession.player.unwrapSessionPlayer()
                            val count = activePlayer.mediaItemCount
                            (0 until count).map { idx -> activePlayer.getMediaItemAt(idx) }
                        }
                        if (queueItems.isNotEmpty()) {
                            val targetIndex = if (
                                preferredIndex in queueItems.indices &&
                                queueItems[preferredIndex].mediaId == targetSongId
                            ) {
                                preferredIndex
                            } else {
                                queueItems.indexOfFirst { it.mediaId == targetSongId }
                            }
                            if (targetIndex >= 0) {
                                val exposedItems = if (controller.packageName == packageName) {
                                    queueItems
                                } else {
                                    queueItems.map { item ->
                                        val rawArt = item.mediaMetadata.artworkUri?.toString()
                                        val mappedArt = MediaItemBuilder.externalControllerArtworkUri(
                                            this@MusicService,
                                            rawArt
                                        )
                                        if (mappedArt != null) {
                                            item.buildUpon()
                                                .setMediaMetadata(
                                                    item.mediaMetadata.buildUpon()
                                                        .setArtworkUri(mappedArt)
                                                        .setArtworkData(null, null)
                                                        .build()
                                                )
                                                .build()
                                        } else {
                                            item
                                        }
                                    }
                                }
                                grantArtworkUriPermissions(controller.packageName, exposedItems)
                                return@future MediaSession.MediaItemsWithStartPosition(
                                    exposedItems,
                                    targetIndex,
                                    0L
                                )
                            }
                        }
                        val fallbackResolved = resolveMediaItemsByIds(
                            requestedItems = listOf(MediaItem.Builder().setMediaId(targetSongId).build()),
                            exposeInternalArtwork = controller.packageName == packageName,
                            refreshStreamAtIndex = if (controller.packageName != packageName) 0 else null
                        )
                        grantArtworkUriPermissions(
                            controller.packageName,
                            fallbackResolved.trustedArtworkGrantItems
                        )
                        return@future MediaSession.MediaItemsWithStartPosition(
                            fallbackResolved.mediaItems,
                            0,
                            startPositionMs
                        )
                    }
                    if (mediaItems.size == 1 && mediaItems[0].mediaId.startsWith(AutoMediaBrowseTree.SAVED_QUEUE_PREFIX)) {
                        val queueId = mediaItems[0].mediaId.removePrefix(AutoMediaBrowseTree.SAVED_QUEUE_PREFIX)
                        persistPlaybackSnapshot(playWhenReadyOverride = false)
                        val detail = multiQueueRepository.activateQueue(queueId)
                        if (detail != null && detail.songs.isNotEmpty()) {
                            val resolvedIndex = detail.summary.safeCurrentIndex.coerceIn(0, detail.songs.lastIndex)
                            val exposeInternalArtwork = controller.packageName == packageName
                            val songById = detail.songs.associateBy { it.id }.toMutableMap()
                            val activeSong = detail.songs[resolvedIndex]
                            if (activeSong.id.startsWith("saavn_")) {
                                refreshSaavnSongIfNeeded(activeSong.id, activeSong)?.let { refreshed ->
                                    songById[activeSong.id] = refreshed
                                }
                            }
                            val builtItems = detail.songs.mapIndexed { idx, song ->
                                val pid = detail.originalPlaylistIds.getOrNull(idx) ?: detail.summary.playlistId
                                val targetSong = songById[song.id] ?: song
                                val base = MediaItemBuilder.withPlaylistId(MediaItemBuilder.build(targetSong), pid)
                                base
                            }
                            val resolvedItems = resolveMediaItemsWithTrustedArtworkGrants(builtItems) { mediaId ->
                                songById[mediaId]?.let { s ->
                                    if (exposeInternalArtwork) {
                                        MediaItemBuilder.build(s)
                                    } else {
                                        MediaItemBuilder.buildForExternalController(this@MusicService, s)
                                    }
                                }
                            }
                            grantArtworkUriPermissions(
                                controller.packageName,
                                resolvedItems.trustedArtworkGrantItems
                            )
                            val finalItems = resolvedItems.mediaItems.mapIndexed { idx, built ->
                                val pid = detail.originalPlaylistIds.getOrNull(idx) ?: detail.summary.playlistId
                                MediaItemBuilder.withPlaylistId(built, pid)
                            }
                            withContext(Dispatchers.Main.immediate) {
                                queueStateHolder.setOriginalQueueOrder(
                                    detail.originalSongs.ifEmpty { detail.songs },
                                    detail.originalPlaylistIds.ifEmpty { List(detail.songs.size) { detail.summary.playlistId } }
                                )
                                activeQueueId = detail.summary.queueId
                                activeQueueTitle = detail.summary.title
                                engine.masterPlayer.repeatMode = detail.summary.repeatMode
                                    .coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
                                engine.masterPlayer.shuffleModeEnabled = false
                                isManualShuffleEnabled = detail.summary.isShuffleEnabled
                            }
                            mediaSession?.let { refreshMediaSessionUi(it) }
                            val safeStartIndex = resolvedIndex.coerceIn(0, (finalItems.size - 1).coerceAtLeast(0))
                            return@future MediaSession.MediaItemsWithStartPosition(
                                finalItems,
                                safeStartIndex,
                                detail.summary.currentPositionMs.coerceAtLeast(0L)
                            )
                        }
                    }

                    val (expandedItems, targetStartIndex) = expandItemsForSetMediaItems(
                        requestedItems = mediaItems,
                        requestedStartIndex = startIndex,
                        controller = controller
                    )
                    val safeCandidateStartIndex = targetStartIndex.coerceIn(
                        0,
                        (expandedItems.size - 1).coerceAtLeast(0)
                    )
                    val resolvedItems = resolveMediaItemsByIds(
                        requestedItems = expandedItems,
                        exposeInternalArtwork = controller.packageName == packageName,
                        refreshStreamAtIndex = if (controller.packageName != packageName) safeCandidateStartIndex else null
                    )
                    grantArtworkUriPermissions(
                        controller.packageName,
                        resolvedItems.trustedArtworkGrantItems
                    )
                    val safeStartIndex = safeCandidateStartIndex.coerceIn(
                        0,
                        (resolvedItems.mediaItems.size - 1).coerceAtLeast(0)
                    )
                    MediaSession.MediaItemsWithStartPosition(
                        resolvedItems.mediaItems,
                        safeStartIndex,
                        startPositionMs
                    )
                }
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                return serviceScope.future {
                    if (isAndroidAutoController(controller) && !isAndroidAutoEnabled) {
                        return@future MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                    }
                    resolvePlaybackResumption(controller)
                }
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                if (isAndroidAutoController(browser) && !isAndroidAutoEnabled) {
                    return Futures.immediateFuture(
                        LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
                    )
                }
                return Futures.immediateFuture(
                    try {
                        LibraryResult.ofItem(
                            autoMediaBrowseTree.getLibraryRootItem(),
                            autoMediaBrowseTree.getLibraryRootParams(params),
                        )
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetLibraryRoot failed")
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                )
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> {
                return serviceScope.future {
                    if (isAndroidAutoController(browser) && !isAndroidAutoEnabled) {
                        return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
                    }
                    try {
                        if (OriginOsMusicCard.isSupportedDevice() && OriginOsMusicCard.isList(parentId)) {
                            if (page > 0) {
                                return@future LibraryResult.ofItemList(
                                    com.google.common.collect.ImmutableList.of(),
                                    params
                                )
                            }
                            val rawItems = when (parentId) {
                                OriginOsMusicCard.LIST_CURRENT -> withContext(Dispatchers.Main.immediate) {
                                    val activePlayer = (mediaSession?.player ?: engine.masterPlayer).unwrapSessionPlayer()
                                    val count = activePlayer.mediaItemCount.coerceAtMost(500)
                                    (0 until count).map { idx ->
                                        val item = activePlayer.getMediaItemAt(idx)
                                        val meta = item.mediaMetadata
                                        val artUri = MediaItemBuilder.externalControllerArtworkUri(
                                            this@MusicService,
                                            meta.artworkUri?.toString()
                                        )
                                        val rebuiltMeta = meta.buildUpon()
                                            .apply {
                                                if (artUri != null) {
                                                    setArtworkUri(artUri)
                                                    setArtworkData(null, null)
                                                }
                                            }
                                            .build()
                                        item.buildUpon()
                                            .setMediaId(OriginOsMusicCard.queueBrowseMediaId(idx, item.mediaId))
                                            .setMediaMetadata(rebuiltMeta)
                                            .build()
                                    }
                                }
                                OriginOsMusicCard.LIST_FAVORITE -> autoMediaBrowseTree.getOriginOsFavoriteSongs()
                                else -> autoMediaBrowseTree.getOriginOsLocalSongs()
                            }
                            val pageItems = when (parentId) {
                                OriginOsMusicCard.LIST_CURRENT -> OriginOsMusicCard.singlePageMedia3(
                                    items = rawItems,
                                    emptyTitle = "Nothing playing",
                                    emptySubtitle = "Play something in MusicLi",
                                )
                                OriginOsMusicCard.LIST_FAVORITE -> OriginOsMusicCard.singlePageMedia3(
                                    items = rawItems,
                                    emptyTitle = "No liked songs",
                                    emptySubtitle = "Tap the heart icon on any song",
                                )
                                else -> OriginOsMusicCard.singlePageMedia3(
                                    items = rawItems,
                                    emptyTitle = "No local songs",
                                    emptySubtitle = "Songs on this device appear here",
                                )
                            }
                            if (browser.packageName != packageName) {
                                grantArtworkUriPermissions(browser.packageName, pageItems)
                            }
                            return@future LibraryResult.ofItemList(pageItems, params)
                        }
                        rememberLastBrowsedParent(browser, parentId)
                        val result = autoMediaBrowseTree.getChildren(parentId, page, pageSize)
                        if (browser.packageName != packageName) {
                            result.value?.let { items -> grantArtworkUriPermissions(browser.packageName, items) }
                        }
                        result
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetChildren failed for parentId=$parentId")
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                return serviceScope.future {
                    if (isAndroidAutoController(browser) && !isAndroidAutoEnabled) {
                        return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
                    }
                    try {
                        val result = autoMediaBrowseTree.getItem(mediaId)
                        if (browser.packageName != packageName) {
                            result.value?.let { item -> grantArtworkUriPermissions(browser.packageName, listOf(item)) }
                        }
                        result
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetItem failed for mediaId=$mediaId")
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> {
                return serviceScope.future {
                    if (isAndroidAutoController(browser) && !isAndroidAutoEnabled) {
                        return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
                    }
                    try {
                        val count = autoMediaBrowseTree.searchCount(query)
                        session.notifySearchResultChanged(browser, query, count, params)
                        LibraryResult.ofVoid()
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onSearch failed for query=$query")
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> {
                return serviceScope.future {
                    if (isAndroidAutoController(browser) && !isAndroidAutoEnabled) {
                        return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
                    }
                    try {
                        val result = autoMediaBrowseTree.getSearchResult(query, page, pageSize)
                        if (browser.packageName != packageName) {
                            result.value?.let { items -> grantArtworkUriPermissions(browser.packageName, items) }
                        }
                        result
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetSearchResult failed for query=$query")
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }
        }

        val initialSessionPlayer = wrapSessionPlayer(engine.masterPlayer).also {
            it.addListener(playerListener)
        }
        mediaSession = MediaLibrarySession.Builder(this, initialSessionPlayer, callback)
            .setSessionActivity(getOpenAppPendingIntent())
            .setBitmapLoader(CoilBitmapLoader(this, serviceScope))
            .build()

        val localOnlyProvider = LocalOnlyMediaNotificationProvider(this).also {
            it.setSmallIcon(R.drawable.monochrome_player)
        }
        setMediaNotificationProvider(localOnlyProvider)
        if (temporaryForegroundStartedInOnCreate) {
            serviceScope.launch {
                delay(2_000L)
                if (mediaSession?.player?.hasForegroundPlaybackIntent() != true) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    clearTemporaryForegroundNotification()
                }
            }
        }
        serviceScope.launch {
            multiQueueRepository.activeQueueSummaryFlow.collect { summary ->
                if (summary != null) {
                    activeQueueId = summary.queueId
                    activeQueueTitle = summary.title
                    activeQueueSourceType = summary.sourceType.storageKey
                    val nextQueueSpeed = if (perQueuePlaybackSpeedEnabled) summary.playbackSpeed else null
                    if (activeQueuePlaybackSpeed != nextQueueSpeed) {
                        activeQueuePlaybackSpeed = nextQueueSpeed
                        applyPlaybackSpeed(mediaSession?.player ?: engine.masterPlayer)
                    }
                    requestWidgetFullUpdate(force = false)
                } else if (engine.expectedActiveQueueId == null) {
                    activeQueueId = null
                    activeQueueTitle = ""
                }
            }
        }
        periodicSnapshotJob?.cancel()
        periodicSnapshotJob = serviceScope.launch {
            while (isActive) {
                delay(PLAYBACK_SNAPSHOT_PERIODIC_MS)
                val player = mediaSession?.player ?: engine.masterPlayer
                if (player.isPlaying && !isPlaybackUnloadInProgress && !isRestoringPlaybackSnapshot && !engine.isAttachingQueueSegments) {
                    persistPlaybackSnapshot()
                }
            }
        }
        serviceScope.launch {
            restorePlaybackQueueSnapshotIfNeeded()
            mediaSession?.let { refreshMediaSessionUi(it) }
            requestWidgetFullUpdate(force = true)
            val restoredPlayer = mediaSession?.player ?: engine.masterPlayer
            isSessionPlayingFlow.value = restoredPlayer.isPlaying
            notifyOriginOsPlaybackMetadata()
            notifyOriginOsListChanged(OriginOsMusicCard.LIST_CURRENT)
            publishOriginOsLyricsForCurrentItem(restoredPlayer.currentMediaItem)
        }

        serviceScope.launch {
            musicRepository.getFavoriteSongIdsFlow().collect { ids ->
                Timber.tag("MusicService")
                    .d("favoriteSongIdsFlow(Room) collected. New ids size: ${ids.size}")
                val oldIds = favoriteSongIds
                favoriteSongIds = ids
                notifyOriginOsListChanged(OriginOsMusicCard.LIST_FAVORITE)
                val currentSongId = mediaSession?.player?.currentMediaItem?.mediaId
                if (currentSongId != null) {
                    val wasFavorite = oldIds.contains(currentSongId)
                    val isFavorite = ids.contains(currentSongId)
                    if (wasFavorite != isFavorite) {
                        Timber.tag("MusicService")
                            .d("Favorite status changed for current song. Updating notification.")
                        mediaSession?.let { refreshMediaSessionUi(it) }
                        notifyOriginOsPlaybackMetadata()
                        requestWidgetFullUpdate(force = true)
                    }
                }
            }
        }
    }

    private fun startTemporaryForegroundForCommand() {
        val notification = NotificationCompat.Builder(
            this,
            PixelPlayerApplication.NOTIFICATION_CHANNEL_ID
        )
            .setSmallIcon(R.drawable.monochrome_player)
            .setContentTitle(getString(R.string.app_name))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(getOpenAppPendingIntent())
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .build()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
            temporaryForegroundNotificationVisible = true
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to promote service to foreground for external command")
        }
    }

    /**
     * Media3's notification provider posts under its own id, so promoting the real
     * media notification does not replace the temporary placeholder — without an
     * explicit cancel the placeholder stays behind forever once the session
     * notification takes over the foreground.
     */
    private fun clearTemporaryForegroundNotification() {
        if (!temporaryForegroundNotificationVisible) return
        temporaryForegroundNotificationVisible = false
        runCatching {
            NotificationManagerCompat.from(this).cancel(NOTIFICATION_ID)
        }.onFailure { e ->
            Timber.tag(TAG).w(e, "Failed to cancel temporary foreground notification")
        }
    }

    private fun isServiceAlreadyForeground(): Boolean {
        val player = mediaSession?.player ?: return false
        return player.hasForegroundPlaybackIntent()
    }

    private fun Player.hasForegroundPlaybackIntent(): Boolean {
        return playWhenReady &&
            mediaItemCount > 0 &&
            playbackState != Player.STATE_IDLE &&
            playbackState != Player.STATE_ENDED
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startedTemporaryForegroundInOnCreate = temporaryForegroundStartedInOnCreate
        temporaryForegroundStartedInOnCreate = false
        val pendingTemporaryForegroundStart = consumePendingTemporaryForegroundStart()
        val forcedForegroundStart =
            intent?.getBooleanExtra(EXTRA_FORCE_FOREGROUND_ON_START, false) == true
        val isMediaButtonIntent = intent?.action == Intent.ACTION_MEDIA_BUTTON
        val isBluetoothAutoPlayStart =
            intent?.action == ACTION_BLUETOOTH_AUTOPLAY || intent?.action == ACTION_QS_TILE_PLAY
        val needsTemporaryForeground = !(intent?.action == ACTION_QS_TILE_PLAY && isServiceAlreadyForeground()) &&
            requiresTemporaryForegroundForStart(
            forcedForegroundStart = forcedForegroundStart,
            pendingTemporaryForegroundStart = pendingTemporaryForegroundStart,
            isMediaButtonIntent = isMediaButtonIntent,
            startedTemporaryForegroundInOnCreate = startedTemporaryForegroundInOnCreate,
            serviceAlreadyForeground = isServiceAlreadyForeground()
        )
        if (needsTemporaryForeground && !startedTemporaryForegroundInOnCreate) {
            startTemporaryForegroundForCommand()
        }

        intent?.action?.let { action ->
            Timber.tag(TAG).d("onStartCommand widget action: %s", action)
            val player = mediaSession?.player ?: engine.masterPlayer
            when (action) {
                PlayerActions.PLAY_PAUSE -> {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.playWhenReady = !player.playWhenReady
                    requestWidgetFullUpdate(force = true)
                }
                PlayerActions.NEXT -> {
                    player.seekToNext()
                    requestWidgetFullUpdate(force = true)
                }
                PlayerActions.PREVIOUS -> {
                    player.seekToPrevious()
                    requestWidgetFullUpdate(force = true)
                }
                PlayerActions.FAVORITE -> {
                    val songId = player.currentMediaItem?.mediaId
                    if (!songId.isNullOrBlank()) {
                        serviceScope.launch {
                            val updatedFavorite = musicRepository.toggleFavoriteStatus(songId)
                            favoriteSongIds = if (updatedFavorite) {
                                favoriteSongIds + songId
                            } else {
                                favoriteSongIds - songId
                            }
                            mediaSession?.let { refreshMediaSessionUi(it) }
                            requestWidgetFullUpdate(force = true)
                        }
                    }
                }
                PlayerActions.PLAY_FROM_QUEUE -> {
                    val songId = intent.getLongExtra("song_id", -1L)
                    if (songId != -1L) {
                        val timeline = player.currentTimeline
                        if (!timeline.isEmpty) {
                            val window = Timeline.Window()
                            for (i in 0 until timeline.windowCount) {
                                timeline.getWindow(i, window)
                                if (window.mediaItem.mediaId.toLongOrNull() == songId) {
                                    player.seekTo(i, C.TIME_UNSET)
                                    player.prepare()
                                    player.play()
                                    break
                                }
                            }
                        }
                    }
                }
                PlayerActions.SHUFFLE -> {
                    val newState = !isManualShuffleEnabled
                    mediaSession?.let { session ->
                        updateManualShuffleState(session, enabled = newState, broadcast = true)
                    } ?: run {
                        isManualShuffleEnabled = newState
                        requestWidgetFullUpdate(force = true)
                    }
                }
                PlayerActions.REPEAT -> {
                    val newMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                        Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                        else -> Player.REPEAT_MODE_OFF
                    }
                    player.repeatMode = newMode
                    requestWidgetFullUpdate(force = true)
                }
                ACTION_BLUETOOTH_AUTOPLAY -> handleBluetoothAutoPlay()
                ACTION_QS_TILE_PLAY -> handleQsTilePlay()
                ACTION_SLEEP_TIMER_EXPIRED -> {
                    Timber.tag(TAG).d("Sleep timer backstop alarm received.")
                    sleepTimerController.onDurationExpired()
                }
                PlayerActions.SWITCH_QUEUE -> {
                    val targetQueueId = intent.getStringExtra(PlayerActions.EXTRA_QUEUE_ID)
                    if (!targetQueueId.isNullOrBlank()) {
                        pendingAsyncPlaybackActionCount++
                        serviceScope.launch {
                            try {
                                handleTileOrWidgetResumeQueue(
                                    queueId = targetQueueId,
                                    toggleIfActive = false,
                                    allowTempForegroundCleanup = needsTemporaryForeground || startedTemporaryForegroundInOnCreate,
                                    startId = startId,
                                )
                            } finally {
                                pendingAsyncPlaybackActionCount = (pendingAsyncPlaybackActionCount - 1).coerceAtLeast(0)
                            }
                        }
                    }
                }
                ACTION_TILE_RESUME_QUEUE -> {
                    val targetQueueId = intent.getStringExtra(MainActivityIntentContract.EXTRA_QUEUE_ID)
                    pendingAsyncPlaybackActionCount++
                    serviceScope.launch {
                        try {
                            handleTileOrWidgetResumeQueue(
                                queueId = targetQueueId,
                                toggleIfActive = false,
                                allowTempForegroundCleanup = needsTemporaryForeground || startedTemporaryForegroundInOnCreate,
                                startId = startId,
                            )
                        } finally {
                            pendingAsyncPlaybackActionCount = (pendingAsyncPlaybackActionCount - 1).coerceAtLeast(0)
                        }
                    }
                }
                ACTION_TILE_TOGGLE_PLAY_PAUSE -> {
                    if (player.mediaItemCount > 0) {
                        if (player.playbackState == Player.STATE_IDLE) {
                            player.prepare()
                        }
                        player.playWhenReady = !player.playWhenReady
                        requestWidgetFullUpdate(force = true)
                    } else {
                        pendingAsyncPlaybackActionCount++
                        serviceScope.launch {
                            try {
                                handleTileOrWidgetResumeQueue(
                                    queueId = null,
                                    toggleIfActive = true,
                                    allowTempForegroundCleanup = needsTemporaryForeground || startedTemporaryForegroundInOnCreate,
                                    startId = startId,
                                )
                            } finally {
                                pendingAsyncPlaybackActionCount = (pendingAsyncPlaybackActionCount - 1).coerceAtLeast(0)
                            }
                        }
                    }
                }
                ACTION_CLEAR_ACTIVE_QUEUE_SESSION -> {
                    activeQueueId = null
                    activeQueueTitle = ""
                    activeQueueSourceType = ""
                    activeQueuePlaybackSpeed = null
                    applyPlaybackSpeed(player)
                    requestWidgetFullUpdate(force = true)
                }
            }
        }
        val startCommandResult = try {
            super.onStartCommand(intent, flags, startId)
        } catch (e: IllegalStateException) {
            // Media3 promotes to foreground before stopping itself on a stale self-start
            // intent (e.g. after the queue empties); Android may refuse that from background.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                e !is ForegroundServiceStartNotAllowedException
            ) throw e
            Timber.tag(TAG).w(e, "Media3 start command could not go foreground; stopping")
            clearTemporaryForegroundNotification()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isBluetoothAutoPlayStart && (needsTemporaryForeground || startedTemporaryForegroundInOnCreate)) {
            if (mediaSession?.player?.hasForegroundPlaybackIntent() != true && pendingAsyncPlaybackActionCount == 0) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                clearTemporaryForegroundNotification()
                if (needsTemporaryForeground) {
                    stopSelfResult(startId)
                }
            }
        }
        return startCommandResult
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val session = mediaSession
        val continuePlayback = shouldContinuePlaybackAfterTaskRemoved(
            hasForegroundPlaybackIntent = session?.player?.hasForegroundPlaybackIntent() == true,
            keepPlayingInBackground = keepPlayingInBackground
        )
        if (continuePlayback && session != null) {
            // Media3's default onTaskRemoved pauses all players and stops the service
            // whenever it is not in foreground state, and OEMs freeze cached processes
            // that have no foreground service — either way playback dies with the task.
            if (!isPlaybackOngoing()) {
                Timber.tag(TAG).w(
                    "Task removed while playing without foreground state; re-promoting."
                )
                onUpdateNotification(session, startInForegroundRequired = true)
            }
            return
        }
        stopPlaybackAndUnload(reason = "task_removed")
    }

    override fun onDestroy() {
        PlaybackActivityTracker.setPlaybackActive(false)
        com.drliki.MusicLi.data.provider.SharedArtworkContentProvider.clearPublishedSessionArtwork()
        listeningStatsTracker.finalizeCurrentSession(forceSynchronousPersistence = true)
        reportNavidromePlayback("stopped")
        stopNavidromePlaybackReporting()
        flushPendingPlaybackSnapshotOnDestroy()
        playbackSnapshotPersistJob?.cancel()
        originOsLyricsJob?.cancel()
        mediaSessionButtonRefreshJob?.cancel()
        followUpMediaSessionUiRefreshJob?.cancel()
        debouncedWidgetUpdateJob?.cancel()
        unregisterHeadsetReconnectMonitor()
        replayGainProcessor.cancel()

        if (isCastSyncStarted) {
            castSyncCoordinator.stop()
            isCastSyncStarted = false
        }
        sleepTimerController.release()
        engine.removePlayerSwapListener(playerSwapListener)
        engine.removeTransitionDisplayPlayerListener(transitionDisplayPlayerListener)
        engine.removeTransitionFinishedListener(transitionFinishedListener)
        engine.setOnPlayerAboutToBeReleasedListener {}
        mediaSession?.player?.removeListener(playerListener)
        engine.masterPlayer.removeListener(playerListener)

        mediaSession?.run {
            release()
            mediaSession = null
        }
        externalAudioEffectSession.close()
        engine.release()
        controller.release()
        serviceScope.cancel()
        Thread.currentThread().setUncaughtExceptionHandler(previousMainThreadExceptionHandler)
        previousMainThreadExceptionHandler = null
        super.onDestroy()
    }

    private fun getNavidromeId(mediaItem: MediaItem?): String? {
        if (mediaItem == null) return null
        return mediaItem.mediaMetadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_NAVIDROME_ID)
            ?: mediaItem.mediaId.let { if (it.startsWith("navidrome_")) it.substringAfter("navidrome_") else null }
            ?: mediaItem.mediaMetadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)?.let {
                NavidromeSongUri.parseId(it)
            }
    }

    private fun isNavidromeMediaItem(mediaItem: MediaItem?): Boolean {
        return getNavidromeId(mediaItem) != null
    }

    /** Returns true when the device has an active, validated internet connection. */
    private fun hasInternetConnection(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    }

    /** Rate-limited timestamp for the offline-skip Toast (ms). Avoids repeated toasts per song. */
    private var lastOfflineToastMs = 0L

    private fun showOfflineSkipToast(mediaItem: MediaItem?) {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastOfflineToastMs <= 5_000L) return
        lastOfflineToastMs = nowMs
        val trackTitle = mediaItem?.mediaMetadata?.title?.toString()
            ?.takeIf(String::isNotBlank) ?: getString(R.string.unknown_song_title)
        Toast.makeText(
            this@MusicService,
            getString(R.string.player_offline_skipping_stream, trackTitle),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * When offline on a mixed local/streaming queue, shows a rate-limited Toast and jumps to
     * the next local/offline-playable item in [player] (or pauses cleanly if none exist).
     * Returns true if a skip/pause was handled.
     */
    private fun handleOfflineRemoteItem(player: Player, remoteItem: MediaItem?): Boolean {
        if (remoteItem == null || !isRemoteMediaItem(remoteItem)) return false
        showOfflineSkipToast(remoteItem)
        val count = player.mediaItemCount
        val items = (0 until count).map { player.getMediaItemAt(it) }
        val nextOfflineIdx = findNextPlayableOfflineIndex(
            mediaItems = items,
            currentIndex = player.currentMediaItemIndex,
            wrapAround = player.repeatMode == Player.REPEAT_MODE_ALL,
        )
        if (nextOfflineIdx != C.INDEX_UNSET && nextOfflineIdx != player.currentMediaItemIndex) {
            player.seekTo(nextOfflineIdx, 0L)
            player.prepare()
        } else {
            player.pause()
        }
        return true
    }

    private fun reportNavidromePlayback(state: String, mediaItem: MediaItem? = engine.masterPlayer.currentMediaItem) {
        val player = engine.masterPlayer
        val targetItem = mediaItem ?: return
        val navidromeId = getNavidromeId(targetItem) ?: return

        val positionMs = if (targetItem === player.currentMediaItem) {
            player.currentPosition
        } else {
            targetItem.mediaMetadata.extras?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION) ?: 0L
        }
        val playbackRate = player.playbackParameters.speed

        appScope.launch(Dispatchers.IO) {
            navidromeRepository.reportPlayback(
                navidromeId = navidromeId,
                positionMs = positionMs,
                state = state,
                playbackRate = playbackRate
            )
        }
    }

    private var navidromePlaybackReportJob: Job? = null

    private fun startNavidromePlaybackReporting() {
        navidromePlaybackReportJob?.cancel()
        navidromePlaybackReportJob = serviceScope.launch {
            while (true) {
                delay(30_000)
                val player = engine.masterPlayer
                if (player.isPlaying && isNavidromeMediaItem(player.currentMediaItem)) {
                    reportNavidromePlayback("playing")
                }
            }
        }
    }

    private fun stopNavidromePlaybackReporting() {
        navidromePlaybackReportJob?.cancel()
        navidromePlaybackReportJob = null
    }

    private var consecutivePlaybackErrors = 0
    private val maxConsecutivePlaybackErrors = 5

    private val playerListener = object : Player.Listener {
        override fun onVolumeChanged(volume: Float) {
            replayGainProcessor.onPlayerVolumeChanged(volume)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            isSessionPlayingFlow.value = isPlaying
            val player = mediaSession?.player ?: engine.masterPlayer
            Timber.tag(TAG).d("onIsPlayingChanged: $isPlaying. Duration: ${player.duration}, Seekable: ${player.isCurrentMediaItemSeekable}")
            PlaybackActivityTracker.setPlaybackActive(isPlaying)
            syncLocalListeningStatsFromPlayer(player)

            if (isPlaying) {
                reportNavidromePlayback("playing")
                startNavidromePlaybackReporting()
            } else {
                val state = if (player.playbackState == Player.STATE_ENDED) "stopped" else "paused"
                reportNavidromePlayback(state)
                stopNavidromePlaybackReporting()
            }

            if (isPlaying) {
                replayGainProcessor.reapplyLastAppliedVolume(player)
            }
            requestWidgetFullUpdate(force = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    android.service.quicksettings.TileService.requestListeningState(
                        this@MusicService,
                        android.content.ComponentName(
                            this@MusicService,
                            com.drliki.MusicLi.data.service.tile.ResumeQueueTileService::class.java
                        )
                    )
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            when {
                playWhenReady -> clearHeadsetReconnectResume()
                !resumeOnHeadsetReconnectEnabled -> clearHeadsetReconnectResume()
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> {
                    shouldResumeAfterHeadsetReconnect = true
                    lastNoisyPauseRealtimeMs = SystemClock.elapsedRealtime()
                    Timber.tag(TAG).d("Marked playback for headset reconnect resume")
                }
                else -> clearHeadsetReconnectResume()
            }
            requestWidgetFullUpdate(force = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    android.service.quicksettings.TileService.requestListeningState(
                        this@MusicService,
                        android.content.ComponentName(
                            this@MusicService,
                            com.drliki.MusicLi.data.service.tile.ResumeQueueTileService::class.java
                        )
                    )
                }
            }
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            val canSeek = availableCommands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            val player = engine.masterPlayer
            Timber.tag(TAG).w("onAvailableCommandsChanged. Can Seek Command? $canSeek. IsSeekable? ${player.isCurrentMediaItemSeekable}. Duration: ${player.duration}")
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            Timber.tag(TAG).d("Playback state changed: $playbackState")
            if (playbackState == Player.STATE_READY) {
                consecutivePlaybackErrors = 0
            }
            if (playbackState == Player.STATE_ENDED) {
                listeningStatsTracker.finalizeCurrentSession()
                val mediaItem = (mediaSession?.player ?: engine.masterPlayer).currentMediaItem
                getNavidromeId(mediaItem)?.let { navidromeId ->
                    appScope.launch(Dispatchers.IO) {
                        navidromeRepository.scrobble(navidromeId, submission = true)
                    }
                }

                sleepTimerController.onPlaybackEnded()
                reportNavidromePlayback("stopped")
                stopNavidromePlaybackReporting()
                maybeTriggerQueueFinishAction()
            } else {
                syncLocalListeningStatsFromPlayer(mediaSession?.player ?: engine.masterPlayer)
            }
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist(immediate = playbackState == Player.STATE_IDLE)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // Source timeline updates (for example, a newly prepared next item) do not change
            // the queue metadata persisted here. Rebuilding hundreds of items for those updates
            // puts the same work back on the next/previous transition hot path.
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                playbackSnapshotItemCache.invalidate()
                notifyOriginOsListChanged(OriginOsMusicCard.LIST_CURRENT)
            }
            requestWidgetFullUpdate(force = true)
            schedulePlaybackSnapshotPersist(immediate = timeline.isEmpty)
            val player = engine.masterPlayer
            val nextIndex = player.nextMediaItemIndex
            if (nextIndex != androidx.media3.common.C.INDEX_UNSET) {
                runCatching { replayGainProcessor.prefetch(player.getMediaItemAt(nextIndex)) }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                val state = if (engine.masterPlayer.isPlaying) "playing" else "paused"
                reportNavidromePlayback(state)
                schedulePlaybackSnapshotPersist(immediate = true)
            }

            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                val finishedItem = oldPosition.mediaItem
                if (isNavidromeMediaItem(finishedItem)) {
                    val prevId = getNavidromeId(finishedItem)
                    reportNavidromePlayback("stopped", finishedItem)
                    if (prevId != null) {
                        appScope.launch(Dispatchers.IO) {
                            navidromeRepository.scrobble(prevId, submission = true)
                        }
                    }
                }
            }

            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
                reason == Player.DISCONTINUITY_REASON_SEEK
            ) {
                val currentItem = mediaSession?.player?.currentMediaItem
                val oldMediaId = oldPosition.mediaItem?.mediaId
                val newMediaId = newPosition.mediaItem?.mediaId
                if (oldMediaId != null && oldMediaId == newMediaId) {
                    replayGainProcessor.reapplyLastAppliedVolume(engine.masterPlayer)
                } else {
                    replayGainProcessor.apply(currentItem)
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            unsupportedFormatWarnedMediaId = null
            AdvancedPerformanceDiagnostics.recordEventIfEnabled(
                type = AdvancedPerformanceDiagnostics.EventTypes.PLAYBACK,
                name = "media_item_transition",
            ) {
                mapOf("reason" to reason.toString())
            }
            mediaItem?.let(::grantArtworkUriPermissionsToConnectedControllers)
            syncLocalListeningStatsFromPlayer(mediaSession?.player ?: engine.masterPlayer, forceNewSession = true)
            if (isNavidromeMediaItem(mediaItem)) {
                reportNavidromePlayback("starting")
                if (engine.masterPlayer.isPlaying) {
                    startNavidromePlaybackReporting()
                }
            } else {
                stopNavidromePlaybackReporting()
            }

            // Skip streaming items when offline (mixed local+streaming queue).
            if (mediaItem != null && isRemoteMediaItem(mediaItem) && !hasInternetConnection()) {
                handleOfflineRemoteItem(engine.masterPlayer, mediaItem)
                return
            }

            sleepTimerController.onMediaItemTransition(mediaItem, reason)
            replayGainProcessor.apply(mediaSession?.player?.currentMediaItem)
            val player = engine.masterPlayer
            val nextIndex = player.nextMediaItemIndex
            if (nextIndex != androidx.media3.common.C.INDEX_UNSET) {
                runCatching { replayGainProcessor.prefetch(player.getMediaItemAt(nextIndex)) }
            }
            requestWidgetFullUpdate(force = false)
            mediaSession?.let { refreshMediaSessionUi(it) }
            notifyOriginOsPlaybackMetadata()
            publishOriginOsLyricsForCurrentItem(mediaItem)
            schedulePlaybackSnapshotPersist()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            requestWidgetFullUpdate(force = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            val activePlayer = mediaSession?.player ?: engine.masterPlayer
            replayGainProcessor.onMediaMetadataChanged(activePlayer.currentMediaItem)
        }

        override fun onTracksChanged(tracks: Tracks) {
            warnIfNoDecodableAudioTrack(tracks)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            Timber.tag("MusicService")
                .d("playerListener.onShuffleModeEnabledChanged: $shuffleModeEnabled")
            requestWidgetFullUpdate(force = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            notifyOriginOsPlaybackMetadata()
            schedulePlaybackSnapshotPersist()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    android.service.quicksettings.TileService.requestListeningState(
                        this@MusicService,
                        android.content.ComponentName(
                            this@MusicService,
                            com.drliki.MusicLi.data.service.tile.ResumeQueueTileService::class.java
                        )
                    )
                }
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            sleepTimerController.onRepeatModeChanged(repeatMode)
            requestWidgetFullUpdate(force = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            notifyOriginOsPlaybackMetadata()
            schedulePlaybackSnapshotPersist()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    android.service.quicksettings.TileService.requestListeningState(
                        this@MusicService,
                        android.content.ComponentName(
                            this@MusicService,
                            com.drliki.MusicLi.data.service.tile.ResumeQueueTileService::class.java
                        )
                    )
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val player = mediaSession?.player ?: engine.masterPlayer
            Timber.tag(TAG).e(error, "Player error on item %s", player.currentMediaItem?.mediaId)
            AdvancedPerformanceDiagnostics.recordEventIfEnabled(
                type = AdvancedPerformanceDiagnostics.EventTypes.PLAYBACK,
                name = "player_error"
            ) {
                mapOf(
                    "code" to error.errorCodeName,
                    "message" to (error.message ?: error.javaClass.simpleName)
                )
            }
            // Skip directly to next local item when a streaming track errors out while offline.
            val isNetworkError = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            if (isNetworkError && isRemoteMediaItem(player.currentMediaItem) && !hasInternetConnection()) {
                if (handleOfflineRemoteItem(player, player.currentMediaItem)) {
                    return
                }
            }
            if (player.hasNextMediaItem() && consecutivePlaybackErrors < maxConsecutivePlaybackErrors) {
                consecutivePlaybackErrors++
                player.seekToNextMediaItem()
                player.prepare()
            } else {
                consecutivePlaybackErrors = 0
            }
        }
    }

    /** MediaId already reported by [warnIfNoDecodableAudioTrack], to avoid repeat toasts. */
    private var unsupportedFormatWarnedMediaId: String? = null

    /**
     * Tells the user when no renderer (platform or FFmpeg) can decode the current item's audio.
     * The engine's [com.drliki.MusicLi.data.service.player.UnsupportedAudioListener]
     * pauses the player so ExoPlayer does not advance a silent clock.
     */
    private fun warnIfNoDecodableAudioTrack(tracks: Tracks) {
        if (!AudioDecoderPolicy.hasUnsupportedAudio(tracks)) return
        val mediaItem = (mediaSession?.player ?: engine.masterPlayer).currentMediaItem ?: return
        // onTracksChanged fires repeatedly for the same item; warn once per track.
        if (unsupportedFormatWarnedMediaId == mediaItem.mediaId) return
        unsupportedFormatWarnedMediaId = mediaItem.mediaId

        val format = tracks.groups
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .firstNotNullOfOrNull { group ->
                (0 until group.length).firstNotNullOfOrNull { group.getTrackFormat(it).sampleMimeType }
            }
        val trackTitle = mediaItem.mediaMetadata.title?.toString()?.takeIf(String::isNotBlank)
            ?: getString(R.string.unknown_song_title)
        Timber.tag(TAG).e(
            "No renderer can decode the audio track of '%s' (format=%s); playback paused",
            trackTitle, format
        )
        Toast.makeText(
            this,
            getString(
                R.string.player_unsupported_format,
                trackTitle,
                format ?: getString(R.string.player_unsupported_format_unknown)
            ),
            Toast.LENGTH_LONG
        ).show()
    }

    /** Applies the effective queue or global playback speed to [player], preserving pitch (time-stretch). */
    private fun effectivePlaybackSpeed(): Float {
        val queueOverride = if (perQueuePlaybackSpeedEnabled) activeQueuePlaybackSpeed else null
        return queueOverride ?: userPlaybackSpeed
    }

    private fun applyPlaybackSpeed(player: Player) {
        val targetSpeed = effectivePlaybackSpeed()
        if (abs(player.playbackParameters.speed - targetSpeed) > 0.001f) {
            player.setPlaybackSpeed(targetSpeed)
        }
    }

    private suspend fun handleTileOrWidgetResumeQueue(
        queueId: String?,
        toggleIfActive: Boolean,
        allowTempForegroundCleanup: Boolean,
        startId: Int,
    ) {
        val player = mediaSession?.player ?: engine.masterPlayer
        val resolvedId = queueId?.takeIf { it.isNotBlank() }
            ?: withContext(Dispatchers.IO) {
                multiQueueRepository.getAllQueuesOnce().firstOrNull { it.trackCount > 0 }?.queueId
            }
        if (resolvedId != null && resolvedId == activeQueueId && player.mediaItemCount > 0) {
            withContext(Dispatchers.Main.immediate) {
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.playWhenReady = if (toggleIfActive) !player.playWhenReady else true
                requestWidgetFullUpdate(force = true)
            }
        } else if (resolvedId != null) {
            playSavedQueueInService(resolvedId)
        }
        if (allowTempForegroundCleanup && mediaSession?.player?.hasForegroundPlaybackIntent() != true) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            clearTemporaryForegroundNotification()
            stopSelfResult(startId)
        }
    }

    private fun registerHeadsetReconnectMonitor() {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (!addedDevices.any(::isReconnectableHeadsetOutput)) return
                maybeResumeAfterHeadsetReconnect()
            }
        }

        audioManager.registerAudioDeviceCallback(callback, null)
        headsetReconnectCallback = callback
    }

    private fun unregisterHeadsetReconnectMonitor() {
        headsetReconnectCallback?.let { callback ->
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
        headsetReconnectCallback = null
        clearHeadsetReconnectResume()
    }

    private var bluetoothAutoPlayJob: Job? = null

    /**
     * Starts playback after a Bluetooth audio device connected. Waits until Android has
     * actually routed audio to the device (the ACL broadcast arrives earlier), restores the
     * saved queue when the service was cold-started, then plays unless something already is.
     */
    private fun handleBluetoothAutoPlay() = launchAutoPlayJob {
        runBluetoothAutoPlay()
        true
    }

    private fun handleQsTilePlay() = launchAutoPlayJob { runQsTilePlay() }

    /** [block] returns false when the foreground state should be left to Media3 as is. */
    private fun launchAutoPlayJob(block: suspend () -> Boolean) {
        // Media3 only manages the notification of sessions the service knows about, and it
        // normally learns about them when a controller (the app UI) connects. With the app
        // closed nobody connects, so register the session ourselves or no media card shows.
        mediaSession?.let { session -> runCatching { addSession(session) } }
        bluetoothAutoPlayJob?.cancel()
        bluetoothAutoPlayJob = serviceScope.launch {
            val self = coroutineContext[Job]
            var finishForeground = true
            try {
                finishForeground = block()
            } finally {
                // Android 15+ ignores audio focus requests from apps that are neither on screen
                // nor running a foreground service, so the service stays foreground until
                // playback has started (or we gave up).
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main.immediate) {
                    if (finishForeground && bluetoothAutoPlayJob === self) finishBluetoothAutoPlayForeground()
                }
            }
        }
    }

    private suspend fun finishBluetoothAutoPlayForeground() {
        val player = mediaSession?.player ?: engine.masterPlayer
        if (player.hasForegroundPlaybackIntent()) {
            delay(2_000L)
            clearTemporaryForegroundNotification()
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            clearTemporaryForegroundNotification()
            stopSelf()
        }
    }

    private suspend fun runBluetoothAutoPlay() {
        run {
            val deadline = SystemClock.elapsedRealtime() + BLUETOOTH_AUTOPLAY_ROUTE_TIMEOUT_MS
            while (!hasBluetoothAudioOutput() && SystemClock.elapsedRealtime() < deadline) {
                delay(BLUETOOTH_AUTOPLAY_ROUTE_POLL_MS)
            }
            if (!hasBluetoothAudioOutput()) {
                Timber.tag(TAG).d("Bluetooth autoplay: no Bluetooth audio route, skipping")
                return
            }
            if (!userPreferencesRepository.bluetoothAutoPlayFlow.first()) return
            delay(BLUETOOTH_AUTOPLAY_SETTLE_MS)
            if (withContext(Dispatchers.Main.immediate) { engine.masterPlayer.isPlaying }) return
            val source = userPreferencesRepository.bluetoothAutoPlaySourceFlow.first()
            loadSourceOrResumeOrShuffle(source)
            withContext(Dispatchers.Main.immediate) {
                val player = mediaSession?.player ?: engine.masterPlayer
                if (player.isPlaying || player.mediaItemCount == 0) return@withContext
                Timber.tag(TAG).d("Bluetooth autoplay: starting playback")
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    /** Quick Settings tile: pauses if playing, otherwise plays the configured source. */
    private suspend fun runQsTilePlay(): Boolean {
        val pausedByToggle = withContext(Dispatchers.Main.immediate) {
            val player = engine.masterPlayer
            if (player.isPlaying) {
                player.pause()
                true
            } else {
                false
            }
        }
        if (pausedByToggle) return false

        val source = userPreferencesRepository.qsTilePlaySourceFlow.first()
        loadSourceOrResumeOrShuffle(source)
        withContext(Dispatchers.Main.immediate) {
            val player = mediaSession?.player ?: engine.masterPlayer
            if (player.mediaItemCount == 0) return@withContext
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
        return true
    }

    /**
     * Loads the configured source; for "last queue" resumes the saved queue, and when there is
     * nothing to resume (fresh install, queue closed) falls back to shuffling the library so
     * the action never silently does nothing.
     */
    private suspend fun loadSourceOrResumeOrShuffle(source: String) {
        if (loadBluetoothAutoPlaySource(source)) return
        restorePlaybackQueueSnapshotIfNeeded()
        val hasQueue = withContext(Dispatchers.Main.immediate) { engine.masterPlayer.mediaItemCount > 0 }
        if (!hasQueue) {
            loadBluetoothAutoPlaySource(com.drliki.MusicLi.data.preferences.BluetoothAutoPlaySource.SHUFFLE_ALL)
        }
    }

    /** Loads the user's chosen Bluetooth auto play source into the player. False = use last queue. */
    private suspend fun loadBluetoothAutoPlaySource(source: String): Boolean {
        val playlistId = com.drliki.MusicLi.data.preferences.BluetoothAutoPlaySource.playlistIdOrNull(source)
        val songs = when {
            source == com.drliki.MusicLi.data.preferences.BluetoothAutoPlaySource.SHUFFLE_ALL ->
                musicRepository.getAllSongsOnce().shuffled().take(BLUETOOTH_AUTOPLAY_SHUFFLE_ALL_LIMIT)
            playlistId != null -> {
                val playlist = playlistPreferencesRepository.getPlaylistsOnce()
                    .firstOrNull { it.id == playlistId } ?: return false
                val songsById = musicRepository.getSongsByIdsOnce(playlist.songIds).associateBy { it.id }
                playlist.songIds.mapNotNull { songsById[it] }
            }
            else -> return false
        }
        if (songs.isEmpty()) return false

        val items = songs.map { song ->
            val item = MediaItemBuilder.build(song)
            if (playlistId != null) MediaItemBuilder.withPlaylistId(item, playlistId) else item
        }.toMutableList()
        runCatching { engine.resolveMediaItem(items[0]) }.getOrNull()?.let { items[0] = it }

        return withContext(Dispatchers.Main.immediate) {
            val player = engine.masterPlayer
            if (player.isPlaying) return@withContext true
            player.setMediaItems(items, 0, 0L)
            player.prepare()
            true
        }
    }

    private fun hasBluetoothAudioOutput(): Boolean {
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
            when (device.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_HEARING_AID -> true
                else -> false
            }
        }
    }

    private fun maybeResumeAfterHeadsetReconnect() {
        if (!resumeOnHeadsetReconnectEnabled || !shouldResumeAfterHeadsetReconnect) return

        val elapsedSinceNoisyPause = SystemClock.elapsedRealtime() - lastNoisyPauseRealtimeMs
        if (elapsedSinceNoisyPause > HEADSET_RECONNECT_RESUME_WINDOW_MS) {
            clearHeadsetReconnectResume()
            return
        }

        if (!hasReconnectableHeadsetOutput()) {
            return
        }

        val player = engine.masterPlayer
        if (
            player.currentMediaItem == null ||
            player.playWhenReady ||
            player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED
        ) {
            clearHeadsetReconnectResume()
            return
        }

        Timber.tag(TAG).d("Resuming playback after headset reconnect")
        clearHeadsetReconnectResume()
        player.play()
    }

    private fun hasReconnectableHeadsetOutput(): Boolean {
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any(::isReconnectableHeadsetOutput)
    }

    private fun isReconnectableHeadsetOutput(device: AudioDeviceInfo): Boolean {
        return when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> true
            else -> false
        }
    }

    private fun clearHeadsetReconnectResume() {
        shouldResumeAfterHeadsetReconnect = false
        lastNoisyPauseRealtimeMs = 0L
    }

    private fun schedulePlaybackSnapshotPersist(immediate: Boolean = false) {
        if (isPlaybackUnloadInProgress) {
            return
        }
        playbackSnapshotPersistJob?.cancel()
        playbackSnapshotPersistJob = serviceScope.launch {
            if (!immediate) {
                delay(PLAYBACK_SNAPSHOT_DEBOUNCE_MS)
            }
            persistPlaybackSnapshot()
        }
    }

    private suspend fun persistPlaybackSnapshot(playWhenReadyOverride: Boolean? = null) {
        if (isRestoringPlaybackSnapshot) return
        val snapshot = capturePlaybackSnapshot(playWhenReadyOverride)
        runCatching {
            persistSnapshotToMultiQueue(snapshot)
        }.onFailure { e ->
            Timber.tag(TAG).w(e, "Failed to persist multi-queue snapshot")
        }
    }

    private suspend fun persistSnapshotToMultiQueue(snapshot: PlaybackQueueSnapshot?) {
        if (snapshot == null || snapshot.items.isEmpty()) return
        if (engine.isAttachingQueueSegments) return
        val targetQueueId = engine.expectedActiveQueueId?.takeIf { it.isNotBlank() } ?: activeQueueId ?: return
        val existing = multiQueueRepository.getQueueSummary(targetQueueId)
        if (existing == null && isPlaybackUnloadInProgress) return
        val currentSnapItem = snapshot.items.getOrNull(snapshot.currentIndex)
        val orderHash = computeMediaOrderHash(snapshot.items)
        val isSameOrder = existing != null &&
            existing.trackCount == snapshot.items.size &&
            lastPersistedOrderSize == snapshot.items.size &&
            lastPersistedOrderQueueId == targetQueueId &&
            lastPersistedOrderHash == orderHash
        val existingDetail = if (!isSameOrder && existing != null) {
            multiQueueRepository.getQueueDetail(targetQueueId)
        } else {
            null
        }
        val existingSongById = existingDetail?.songs?.associateBy { it.id }.orEmpty()
        val currentSong = currentSnapItem?.let { snap ->
            existingSongById[snap.mediaId] ?: snapshotItemToSong(snap)
        }
        val remainingDuration = snapshot.items
            .drop(snapshot.currentIndex.coerceAtLeast(0))
            .mapIndexed { offset, item ->
                val dur = (item.durationMs ?: 0L).coerceAtLeast(0L)
                if (offset == 0) (dur - snapshot.currentPositionMs.coerceAtLeast(0L)).coerceAtLeast(0L) else dur
            }
            .sum()

        val dbOrderMatches = isSameOrder || (
            existingDetail != null &&
                existingDetail.songs.size == snapshot.items.size &&
                existingDetail.songs.indices.all { idx -> existingDetail.songs[idx].id == snapshot.items[idx].mediaId }
            )
        if (existing != null && dbOrderMatches) {
            lastPersistedOrderQueueId = targetQueueId
            lastPersistedOrderHash = orderHash
            lastPersistedOrderSize = snapshot.items.size
            multiQueueRepository.updateCursor(
                queueId = targetQueueId,
                currentIndex = snapshot.currentIndex,
                currentMediaId = snapshot.currentMediaId,
                currentPositionMs = snapshot.currentPositionMs,
                remainingDurationMs = remainingDuration,
                isShuffleEnabled = snapshot.shuffleEnabled,
                repeatMode = snapshot.repeatMode,
                currentSong = currentSong,
            )
            return
        }

        // Preserve existing full Song metadata when items match known entries in the queue.
        val songs = snapshot.items.map { snap -> existingSongById[snap.mediaId] ?: snapshotItemToSong(snap) }
        val playlistIds = snapshot.items.map { it.playlistId }
        val originalSongs = if (snapshot.shuffleEnabled && queueStateHolder.hasOriginalQueue()) {
            queueStateHolder.originalQueueOrder
        } else {
            songs
        }
        val originalPlaylistIds = if (snapshot.shuffleEnabled && queueStateHolder.hasOriginalQueue()) {
            queueStateHolder.originalQueuePlaylistIds ?: playlistIds
        } else {
            playlistIds
        }
        val descriptor = if (existing != null) {
            com.drliki.MusicLi.data.model.QueueContextDescriptor(
                queueId = existing.queueId,
                title = existing.title,
                sourceType = existing.sourceType,
                contextRef = existing.contextRef,
                playlistId = existing.playlistId,
                defaultSyncMode = existing.syncMode,
            )
        } else {
            com.drliki.MusicLi.data.model.QueueContextDescriptor(
                queueId = targetQueueId,
                title = activeQueueTitle.ifBlank { "All Songs" },
                sourceType = com.drliki.MusicLi.data.model.QueueSourceType.LIBRARY,
            )
        }
        multiQueueRepository.saveOrUpdateQueue(
            descriptor = descriptor,
            activeSongs = songs,
            originalSongs = originalSongs,
            originalPlaylistIds = originalPlaylistIds,
            currentIndex = snapshot.currentIndex,
            currentPositionMs = snapshot.currentPositionMs,
            isShuffleEnabled = snapshot.shuffleEnabled,
            repeatMode = snapshot.repeatMode,
            markActive = true,
            preserveExistingFlags = true,
        )
        lastPersistedOrderQueueId = targetQueueId
        lastPersistedOrderHash = orderHash
        lastPersistedOrderSize = snapshot.items.size
        activeQueueId = targetQueueId
        activeQueueTitle = descriptor.title
    }

    private fun computeMediaOrderHash(items: List<PlaybackQueueItemSnapshot>): Long {
        var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis
        items.forEach { item ->
            val id = item.mediaId
            for (i in id.indices) {
                hash = (hash xor id[i].code.toLong()) * 0x100000001b3L
            }
            hash = (hash xor 0xFFL) * 0x100000001b3L
        }
        return hash
    }

    private fun snapshotItemToSong(snap: PlaybackQueueItemSnapshot): Song = Song(
        id = snap.mediaId,
        title = snap.title?.takeIf { it.isNotBlank() } ?: getString(R.string.unknown_song_title),
        artist = snap.artist?.takeIf { it.isNotBlank() } ?: getString(R.string.unknown_artist),
        artistId = -1L,
        album = snap.albumTitle.orEmpty(),
        albumId = -1L,
        path = "",
        contentUriString = snap.uri,
        albumArtUriString = snap.artworkUri,
        duration = snap.durationMs ?: 0L,
        mimeType = null,
        bitrate = null,
        sampleRate = null,
        navidromeId = snap.mediaId.removePrefix("navidrome_").takeIf { snap.mediaId.startsWith("navidrome_") },
        jellyfinId = snap.mediaId.removePrefix("jellyfin_").takeIf { snap.mediaId.startsWith("jellyfin_") },
    )

    private suspend fun capturePlaybackSnapshot(playWhenReadyOverride: Boolean? = null): PlaybackQueueSnapshot? =
        withContext(Dispatchers.Main.immediate) {
            capturePlaybackSnapshotFromPlayer(playWhenReadyOverride)
        }

    private fun capturePlaybackSnapshotFromPlayer(
        playWhenReadyOverride: Boolean? = null
    ): PlaybackQueueSnapshot? {
        val player = engine.masterPlayer
        // A crossfade prepares the incoming player with only a window of the queue. If we
        // persist while that player is master, its timeline is not the queue; persisting it
        // would shrink the restored queue to the window. Use the engine's full queue instead.
        val isWindowed = engine.isUsingWindowedQueue()
        val fullQueue = if (isWindowed) engine.getFullQueue() else null
        val mediaItemCount = fullQueue?.size ?: player.mediaItemCount
        if (mediaItemCount <= 0) {
            return null
        }

        val snapshotItems = playbackSnapshotItemCache.getOrBuild {
            buildPlaybackSnapshotItems(mediaItemCount) { index ->
                fullQueue?.get(index) ?: player.getMediaItemAt(index)
            }
        }

        if (snapshotItems.isEmpty()) {
            return null
        }

        val currentMediaId = player.currentMediaItem?.mediaId
        val indexFromMediaId = currentMediaId
            ?.let { id -> snapshotItems.indexOfFirst { it.mediaId == id } }
            ?.takeIf { it >= 0 }

        // player.currentMediaItemIndex is window-relative while a crossfade window is in
        // place, so only trust it when the timeline really is the whole queue.
        val playerIndex = if (isWindowed) engine.getCurrentAbsoluteIndex() else player.currentMediaItemIndex
        val safeCurrentIndex = when {
            indexFromMediaId != null -> indexFromMediaId
            playerIndex in snapshotItems.indices -> playerIndex
            else -> 0
        }

        val safeRepeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF,
            Player.REPEAT_MODE_ONE,
            Player.REPEAT_MODE_ALL -> player.repeatMode
            else -> Player.REPEAT_MODE_OFF
        }

        return PlaybackQueueSnapshot(
            items = snapshotItems,
            currentMediaId = currentMediaId,
            currentIndex = safeCurrentIndex,
            currentPositionMs = player.currentPosition.coerceAtLeast(0L),
            playWhenReady = playWhenReadyOverride ?: player.playWhenReady,
            repeatMode = safeRepeatMode,
            shuffleEnabled = isManualShuffleEnabled,
        )
    }

    private fun buildPlaybackSnapshotItems(
        mediaItemCount: Int,
        mediaItemAt: (Int) -> MediaItem,
    ): List<PlaybackQueueItemSnapshot> {
        val snapshotItems = ArrayList<PlaybackQueueItemSnapshot>(mediaItemCount)
        for (index in 0 until mediaItemCount) {
            val mediaItem = mediaItemAt(index)
            val metadata = mediaItem.mediaMetadata
            val playerUri = mediaItem.localConfiguration?.uri?.toString()
            val originalContentUri = metadata.extras
                ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
            // Persist the provider URI for cloud items. Proxy ports die with the process and an
            // app-private offline file can be removed while this item remains in the queue.
            val uri = selectCanonicalCloudPlaybackUri(playerUri, originalContentUri)
            if (mediaItem.mediaId.isBlank() || uri.isNullOrBlank()) continue

            snapshotItems += PlaybackQueueItemSnapshot(
                mediaId = mediaItem.mediaId,
                uri = uri,
                title = metadata.title?.toString(),
                artist = metadata.artist?.toString(),
                albumTitle = metadata.albumTitle?.toString(),
                artworkUri = resolveStoredArtworkUriString(metadata),
                durationMs = metadata.extras
                    ?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION)
                    ?.takeIf { it > 0L },
                playlistId = MediaItemBuilder.playlistIdOf(mediaItem),
            )
        }
        return snapshotItems
    }

    private suspend fun restorePlaybackQueueSnapshotIfNeeded() {
        val alreadyHasQueue = withContext(Dispatchers.Main.immediate) {
            engine.masterPlayer.mediaItemCount > 0
        }
        if (alreadyHasQueue) return

        multiQueueRepository.migrateLegacySnapshotIfNeeded()
        val detail = runCatching {
            multiQueueRepository.getActiveQueueDetail()
                ?: multiQueueRepository.getAllQueuesOnce()
                    .firstOrNull { it.trackCount > 0 }
                    ?.queueId
                    ?.let { multiQueueRepository.getQueueDetail(it) }
        }.getOrNull() ?: return

        if (detail.songs.isEmpty()) {
            return
        }

        val shouldRestorePlaying = false

        val restoredItems = detail.songs.mapIndexed { idx, song ->
            val playlistId = detail.originalPlaylistIds.getOrNull(idx) ?: detail.summary.playlistId
            MediaItemBuilder.withPlaylistId(MediaItemBuilder.build(song), playlistId)
        }
        if (restoredItems.isEmpty()) {
            return
        }

        val resolvedIndex = detail.summary.safeCurrentIndex.coerceIn(0, restoredItems.lastIndex)
        val preparedItems = restoredItems.toMutableList()
        preparedItems.getOrNull(resolvedIndex)?.let { currentItem ->
            val resolvedCurrentItem = if (currentItem.mediaId.startsWith("saavn_")) {
                refreshSaavnSongIfNeeded(currentItem.mediaId, detail.songs.getOrNull(resolvedIndex))?.let { refreshed ->
                    MediaItemBuilder.withPlaylistId(
                        MediaItemBuilder.build(refreshed),
                        MediaItemBuilder.playlistIdOf(currentItem)
                    )
                }
            } else {
                runCatching { engine.resolveMediaItem(currentItem) }.getOrNull()
            }
            if (resolvedCurrentItem != null && resolvedCurrentItem != currentItem) {
                preparedItems[resolvedIndex] = resolvedCurrentItem
            }
        }

        queueStateHolder.setOriginalQueueOrder(
            detail.originalSongs.ifEmpty { detail.songs },
            detail.originalPlaylistIds.ifEmpty { List(detail.songs.size) { detail.summary.playlistId } }
        )
        activeQueueId = detail.summary.queueId
        activeQueueTitle = detail.summary.title
        activeQueueSourceType = detail.summary.sourceType.storageKey
        activeQueuePlaybackSpeed = if (perQueuePlaybackSpeedEnabled) detail.summary.playbackSpeed else null

        withContext(Dispatchers.Main.immediate) {
            val player = engine.masterPlayer
            if (player.mediaItemCount > 0) {
                return@withContext
            }

            val safeRepeatMode = when (detail.summary.repeatMode) {
                Player.REPEAT_MODE_OFF,
                Player.REPEAT_MODE_ONE,
                Player.REPEAT_MODE_ALL -> detail.summary.repeatMode
                else -> Player.REPEAT_MODE_OFF
            }

            isRestoringPlaybackSnapshot = true
            try {
                player.setMediaItems(
                    preparedItems,
                    resolvedIndex,
                    detail.summary.currentPositionMs.coerceAtLeast(0L)
                )
                if (shouldRestorePlaying || preparedItems.size <= PAUSED_RESTORE_PREPARE_QUEUE_LIMIT) {
                    player.prepare()
                }
                player.repeatMode = safeRepeatMode
                player.shuffleModeEnabled = false
                isManualShuffleEnabled = detail.summary.isShuffleEnabled
                applyPlaybackSpeed(player)
                player.playWhenReady = shouldRestorePlaying
            } finally {
                isRestoringPlaybackSnapshot = false
            }
        }

        Timber.tag(TAG).i(
            "Restored active queue '%s': items=%d index=%d pos=%dms",
            detail.summary.queueId,
            restoredItems.size,
            resolvedIndex,
            detail.summary.currentPositionMs
        )
        schedulePlaybackSnapshotPersist(immediate = true)
    }

    private fun maybeTriggerQueueFinishAction() {
        if (isHandlingQueueFinishAction || isRestoringPlaybackSnapshot || isPlaybackUnloadInProgress) return
        val finishedQueueId = activeQueueId ?: return
        val player = engine.masterPlayer
        if (player.repeatMode != Player.REPEAT_MODE_OFF) return
        val atLastItem = player.mediaItemCount > 0 && player.currentMediaItemIndex >= player.mediaItemCount - 1
        if (!atLastItem) return

        isHandlingQueueFinishAction = true
        serviceScope.launch {
            try {
                val summary = multiQueueRepository.getQueueSummary(finishedQueueId) ?: return@launch
                when (summary.finishAction) {
                    com.drliki.MusicLi.data.model.QueueFinishAction.STOP -> Unit
                    com.drliki.MusicLi.data.model.QueueFinishAction.CHAIN_NEXT_QUEUE -> {
                        val nextQueue = multiQueueRepository.resolveNextChainQueue(finishedQueueId)
                        if (nextQueue != null) {
                            playSavedQueueInService(nextQueue.queueId)
                        }
                    }
                    com.drliki.MusicLi.data.model.QueueFinishAction.CONTINUE_SMART_MIX -> {
                        val dailyId = com.drliki.MusicLi.data.model.QueueKey.mixDaily()
                        val mixQueue = multiQueueRepository.getQueueSummary(dailyId)
                        if (mixQueue != null && mixQueue.queueId != finishedQueueId && mixQueue.trackCount > 0) {
                            playSavedQueueInService(mixQueue.queueId)
                        } else if (dailyId != finishedQueueId) {
                            val allSongs = withContext(Dispatchers.IO) { musicRepository.getAllSongsOnce() }
                            if (allSongs.isNotEmpty()) {
                                val generatedMix = withContext(Dispatchers.Default) {
                                    dailyMixManager.generateDailyMix(allSongs, favoriteSongIds)
                                }
                                if (generatedMix.isNotEmpty()) {
                                    val descriptor = com.drliki.MusicLi.data.model.QueueContextDescriptor(
                                        queueId = dailyId,
                                        title = "Daily Mix",
                                        sourceType = com.drliki.MusicLi.data.model.QueueSourceType.MIX,
                                        contextRef = "daily_mix",
                                    )
                                    multiQueueRepository.saveOrUpdateQueue(descriptor, generatedMix, markActive = true)
                                    playSavedQueueInService(dailyId)
                                }
                            }
                        }
                    }
                    com.drliki.MusicLi.data.model.QueueFinishAction.CONTINUE_ALL_SONGS -> {
                        val libQueue = multiQueueRepository.getQueueSummary(com.drliki.MusicLi.data.model.QueueKey.library())
                        if (libQueue != null && libQueue.queueId != finishedQueueId && libQueue.trackCount > 0) {
                            playSavedQueueInService(libQueue.queueId)
                        } else {
                            val allSongs = withContext(Dispatchers.IO) { musicRepository.getAllSongsOnce() }
                            if (allSongs.isNotEmpty()) {
                                val descriptor = com.drliki.MusicLi.data.model.QueueContextDescriptor(
                                    queueId = com.drliki.MusicLi.data.model.QueueKey.library(),
                                    title = "All Songs",
                                    sourceType = com.drliki.MusicLi.data.model.QueueSourceType.LIBRARY,
                                )
                                multiQueueRepository.saveOrUpdateQueue(descriptor, allSongs, markActive = true)
                                playSavedQueueInService(descriptor.queueId)
                            }
                        }
                    }
                }
            } finally {
                isHandlingQueueFinishAction = false
            }
        }
    }

    private suspend fun playSavedQueueInService(queueId: String) {
        persistPlaybackSnapshot(playWhenReadyOverride = false)
        val detail = multiQueueRepository.activateQueue(queueId) ?: return
        if (detail.songs.isEmpty()) return

        val resolvedIndex = detail.summary.safeCurrentIndex.coerceIn(0, detail.songs.lastIndex)
        val refreshTargets = setOf(resolvedIndex, resolvedIndex + 1)
        val items = detail.songs.mapIndexed { idx, song ->
            val playlistId = detail.originalPlaylistIds.getOrNull(idx) ?: detail.summary.playlistId
            val targetSong = if (idx in refreshTargets && song.id.startsWith("saavn_")) {
                refreshSaavnSongIfNeeded(song.id, song) ?: song
            } else {
                song
            }
            MediaItemBuilder.withPlaylistId(MediaItemBuilder.build(targetSong), playlistId)
        }.toMutableList()

        items.getOrNull(resolvedIndex)?.let { currentItem ->
            val resolved = runCatching { engine.resolveMediaItem(currentItem) }.getOrNull()
            if (resolved != null) items[resolvedIndex] = resolved
        }

        queueStateHolder.setOriginalQueueOrder(
            detail.originalSongs.ifEmpty { detail.songs },
            detail.originalPlaylistIds.ifEmpty { List(detail.songs.size) { detail.summary.playlistId } }
        )
        activeQueueId = detail.summary.queueId
        activeQueueTitle = detail.summary.title
        activeQueueSourceType = detail.summary.sourceType.storageKey
        activeQueuePlaybackSpeed = if (perQueuePlaybackSpeedEnabled) detail.summary.playbackSpeed else null

        withContext(Dispatchers.Main.immediate) {
            engine.cancelNext()
            val player = engine.masterPlayer
            isRestoringPlaybackSnapshot = true
            try {
                player.setMediaItems(items, resolvedIndex, detail.summary.currentPositionMs.coerceAtLeast(0L))
                player.repeatMode = detail.summary.repeatMode.coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
                player.shuffleModeEnabled = false
                isManualShuffleEnabled = detail.summary.isShuffleEnabled
                applyPlaybackSpeed(player)
                player.prepare()
                player.play()
            } finally {
                isRestoringPlaybackSnapshot = false
            }
        }
        appShortcutManager.updateActiveQueueShortcut(detail.summary.queueId, detail.summary.title)
        mediaSession?.let { session ->
            val args = Bundle().apply {
                putBoolean(MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED, detail.summary.isShuffleEnabled)
            }
            session.broadcastCustomCommand(
                SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE, Bundle.EMPTY),
                args
            )
            refreshMediaSessionUi(session)
        }
        requestWidgetFullUpdate(force = true)
    }

    private fun buildMediaItemFromSnapshot(snapshotItem: PlaybackQueueItemSnapshot): MediaItem? {
        if (snapshotItem.mediaId.isBlank() || snapshotItem.uri.isBlank()) {
            return null
        }

        val metadataBuilder = MediaMetadata.Builder()
        snapshotItem.title?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setTitle(it) }
        snapshotItem.artist?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setArtist(it) }
        snapshotItem.albumTitle?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setAlbumTitle(it) }
        val restoredArtworkUri = MediaItemBuilder.externalControllerArtworkUri(
            context = this,
            rawArtworkUri = snapshotItem.artworkUri
        )
        restoredArtworkUri?.let { metadataBuilder.setArtworkUri(it) }

        val extras = Bundle().apply {
            putBoolean(
                MediaItemBuilder.EXTERNAL_EXTRA_FLAG,
                snapshotItem.mediaId.startsWith("external:")
            )
            putString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI, snapshotItem.uri)
            snapshotItem.albumTitle?.takeIf { it.isNotBlank() }?.let {
                putString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM, it)
            }
            (restoredArtworkUri?.toString() ?: snapshotItem.artworkUri)
                ?.takeIf { it.isNotBlank() }
                ?.let {
                    putString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART, it)
                }
            snapshotItem.durationMs?.takeIf { it > 0L }?.let {
                putLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, it)
            }
            snapshotItem.playlistId?.takeIf { it.isNotBlank() }?.let {
                putString(MediaItemBuilder.EXTRA_PLAYLIST_ID, it)
            }
        }
        metadataBuilder.setExtras(extras)

        return MediaItem.Builder()
            .setMediaId(snapshotItem.mediaId)
            .setUri(MediaItemBuilder.playbackUri(snapshotItem.uri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private fun getOpenAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            setPackage(packageName)
            action = "${com.drliki.MusicLi.BuildConfig.APPLICATION_ID}.action.OPEN_PLAYER"
            addCategory(Intent.CATEGORY_DEFAULT)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("ACTION_SHOW_PLAYER", true)
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private var debouncedWidgetUpdateJob: Job? = null
    private var followUpMediaSessionUiRefreshJob: Job? = null
    private var mediaSessionButtonRefreshJob: Job? = null
    private var lastAppliedMediaButtonSignature: String? = null
    private val widgetStateDebounceMs = 300L

    private fun requestWidgetFullUpdate(force: Boolean = false) {
        debouncedWidgetUpdateJob?.cancel()
        debouncedWidgetUpdateJob = serviceScope.launch {
            val debounceMs = if (force) {
                FORCED_WIDGET_STATE_DEBOUNCE_MS
            } else {
                widgetStateDebounceMs
            }
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            processWidgetUpdateInternal()
        }
    }

    private var lastWidgetPlayerInfo: PlayerInfo? = null

    private fun shouldUpdateWidget(old: PlayerInfo, new: PlayerInfo): Boolean {
        if (old.songTitle != new.songTitle) return true
        if (old.artistName != new.artistName) return true
        if (old.isPlaying != new.isPlaying) return true
        if (old.albumArtUri != new.albumArtUri) return true
        if ((old.albumArtBitmapData == null) != (new.albumArtBitmapData == null)) return true
        if (old.isFavorite != new.isFavorite) return true
        if (old.queue != new.queue) return true
        if (old.themeColors != new.themeColors) return true
        if (old.isShuffleEnabled != new.isShuffleEnabled) return true
        if (old.repeatMode != new.repeatMode) return true
        if (old.totalDurationMs != new.totalDurationMs) return true
        if (old.queueSourceName != new.queueSourceName) return true
        if (old.activeQueueId != new.activeQueueId) return true
        if (old.queueSourceType != new.queueSourceType) return true
        if (abs(old.playbackSpeed - new.playbackSpeed) > 0.001f) return true
        if (old.savedQueues != new.savedQueues) return true

        val drift = kotlin.math.abs(old.currentPositionMs - new.currentPositionMs)
        return drift > 3000L
    }

    private suspend fun processWidgetUpdateInternal() {
        val playerInfo = buildPlayerInfo()
        val oldInfo = lastWidgetPlayerInfo

        val shouldUpdateWidgets = oldInfo == null || shouldUpdateWidget(oldInfo, playerInfo)
        if (shouldUpdateWidgets) {
            lastWidgetPlayerInfo = playerInfo
            updateGlanceWidgets(playerInfo)
        }
    }

    private suspend fun buildPlayerInfo(): PlayerInfo {
        val player = engine.masterPlayer
        var currentItem: MediaItem? = null
        var isPlaying = false
        var repeatMode = Player.REPEAT_MODE_OFF
        var currentPosition = 0L
        var totalDuration = 0L
        var snapshotTimeline: Timeline = Timeline.EMPTY
        var snapshotNextWindowIndex = C.INDEX_UNSET
        var snapshotShuffleModeEnabled = false
        withContext(Dispatchers.Main) {
            currentItem = player.currentMediaItem
            isPlaying = player.isPlaying
            repeatMode = player.repeatMode
            currentPosition = player.currentPosition
            totalDuration = player.duration.coerceAtLeast(0)
            snapshotTimeline = player.currentTimeline
            snapshotNextWindowIndex = player.nextMediaItemIndex
            snapshotShuffleModeEnabled = player.shuffleModeEnabled
        }

        var shuffleEnabled = isManualShuffleEnabled

        var title = currentItem?.mediaMetadata?.title?.toString().orEmpty()
        var artist = currentItem?.mediaMetadata?.artist?.toString().orEmpty()
        var mediaId = currentItem?.mediaId
        var artworkUri = resolveWidgetArtworkUriCandidates(currentItem?.mediaMetadata).firstOrNull()
        var artworkData = currentItem?.mediaMetadata?.artworkData

        val remoteSnapshot = if (!isPlaying && isCastSyncStarted) {
            castSyncCoordinator.resolveRemoteSnapshot()
        } else {
            null
        }
        if (remoteSnapshot != null) {
            title = remoteSnapshot.title.ifBlank { title }
            artist = remoteSnapshot.artist.ifBlank { artist }
            isPlaying = remoteSnapshot.isPlaying
            repeatMode = remoteSnapshot.repeatMode
            shuffleEnabled = remoteSnapshot.isShuffleEnabled
            currentPosition = remoteSnapshot.currentPositionMs
            totalDuration = remoteSnapshot.totalDurationMs.takeIf { it > 0L } ?: totalDuration
            mediaId = remoteSnapshot.songId ?: mediaId
            remoteSnapshot.artworkUri?.let {
                artworkUri = it
                artworkData = null
            }
        }

        val artworkCandidates = resolveWidgetArtworkUriCandidates(
            metadata = currentItem?.mediaMetadata,
            preferredArtworkUri = artworkUri,
        )
        val (artBytes, artUriString) = getAlbumArtForWidget(
            mediaId = mediaId,
            embeddedArt = artworkData,
            artUris = artworkCandidates,
        )

        val (playerTheme, paletteStyle, colorAccuracyLevel) = withContext(Dispatchers.IO) {
            Triple(
                themePreferencesRepository.playerThemePreferenceFlow.first(),
                AlbumArtPaletteStyle.fromStorageKey(themePreferencesRepository.albumArtPaletteStyleFlow.first().storageKey),
                AlbumArtColorAccuracy.clamp(themePreferencesRepository.albumArtColorAccuracyFlow.first())
            )
        }

        val schemePair: ColorSchemePair? = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && playerTheme == ThemePreference.DYNAMIC ->
                ColorSchemePair(
                    light = dynamicLightColorScheme(applicationContext),
                    dark = dynamicDarkColorScheme(applicationContext)
                )
            artUriString != null ->
                if (
                    artUriString == cachedSchemeArtUri &&
                    paletteStyle == cachedSchemePaletteStyle &&
                    colorAccuracyLevel == cachedSchemeColorAccuracy
                ) {
                    cachedColorSchemePair
                } else {
                    colorSchemeProcessor.getOrGenerateColorScheme(
                        albumArtUri = artUriString,
                        paletteStyle = paletteStyle,
                        colorAccuracyLevel = colorAccuracyLevel
                    ).also {
                        cachedSchemeArtUri = artUriString
                        cachedSchemePaletteStyle = paletteStyle
                        cachedSchemeColorAccuracy = colorAccuracyLevel
                        cachedColorSchemePair = it
                    }
                }
            else -> null
        }

        val widgetColors = schemePair?.let {
            WidgetThemeColors(
                lightSurfaceContainer = it.light.surfaceContainer.toArgb(),
                lightSurfaceContainerLowest = it.light.surfaceContainerLowest.toArgb(),
                lightSurfaceContainerLow = it.light.surfaceContainerLow.toArgb(),
                lightSurfaceContainerHigh = it.light.surfaceContainerHigh.toArgb(),
                lightSurfaceContainerHighest = it.light.surfaceContainerHighest.toArgb(),
                lightTitle = it.light.onSurface.toArgb(),
                lightArtist = it.light.onSurfaceVariant.toArgb(),
                lightPlayPauseBackground = it.light.primary.toArgb(),
                lightPlayPauseIcon = it.light.onPrimary.toArgb(),
                lightPrevNextBackground = it.light.onPrimary.toArgb(),
                lightPrevNextIcon = it.light.primary.toArgb(),
                
                darkSurfaceContainer = it.dark.surfaceContainer.toArgb(),
                darkSurfaceContainerLowest = it.dark.surfaceContainerLowest.toArgb(),
                darkSurfaceContainerLow = it.dark.surfaceContainerLow.toArgb(),
                darkSurfaceContainerHigh = it.dark.surfaceContainerHigh.toArgb(),
                darkSurfaceContainerHighest = it.dark.surfaceContainerHighest.toArgb(),
                darkTitle = it.dark.onSurface.toArgb(),
                darkArtist = it.dark.onSurfaceVariant.toArgb(),
                darkPlayPauseBackground = it.dark.primary.toArgb(),
                darkPlayPauseIcon = it.dark.onPrimary.toArgb(),
                darkPrevNextBackground = it.dark.onPrimary.toArgb(),
                darkPrevNextIcon = it.dark.primary.toArgb()
            )
        }
        val isFavorite = isSongFavorite(mediaId)
        val queueItems = mutableListOf<com.drliki.MusicLi.data.model.QueueItem>()
        // Follow the player's actual navigation order so shuffle and repeat-all previews match.
        if (!snapshotTimeline.isEmpty) {
            val window = Timeline.Window()
            val previewIndices = widgetQueuePreviewIndices(
                firstIndex = snapshotNextWindowIndex,
                limit = 4,
                nextIndex = { currentIndex ->
                    if (currentIndex !in 0 until snapshotTimeline.windowCount) {
                        C.INDEX_UNSET
                    } else {
                        snapshotTimeline.getNextWindowIndex(
                            currentIndex,
                            repeatMode,
                            snapshotShuffleModeEnabled,
                        )
                    }
                },
            )

            for (index in previewIndices) {
                if (index !in 0 until snapshotTimeline.windowCount) continue
                snapshotTimeline.getWindow(index, window)
                val mediaItem = window.mediaItem
                val metadataTitle = mediaItem.mediaMetadata.title?.toString()?.trim().orEmpty()
                val metadataArtist = mediaItem.mediaMetadata.artist?.toString()?.trim().orEmpty()
                val initialQueueArtworkUri = resolveWidgetArtworkUriCandidates(mediaItem.mediaMetadata)
                    .firstOrNull()
                val isProviderArtwork = initialQueueArtworkUri?.scheme?.lowercase() == "content" &&
                    initialQueueArtworkUri.authority == "$packageName.provider"
                val needsRepositoryFallback = metadataTitle.isBlank() ||
                    metadataArtist.isBlank() ||
                    initialQueueArtworkUri == null ||
                    isProviderArtwork
                val repositorySong = if (needsRepositoryFallback) {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            musicRepository.getSong(mediaItem.mediaId).first()
                        }
                    }.getOrNull()
                } else {
                    null
                }
                val queueArtworkUri = when {
                    initialQueueArtworkUri == null -> repositoryArtworkUri(repositorySong)
                    isProviderArtwork -> repositoryArtworkUri(repositorySong) ?: initialQueueArtworkUri
                    else -> initialQueueArtworkUri
                }

                mediaItem.toWidgetQueueItem(
                    fallbackTitle = repositorySong?.title
                        .orEmpty()
                        .ifBlank { getString(R.string.unknown_song_title) },
                    fallbackArtist = repositorySong?.displayArtist.orEmpty(),
                    fallbackArtworkUri = queueArtworkUri?.toString(),
                )?.let(queueItems::add)
            }
        }

        val widgetQueues = runCatching {
            withContext(Dispatchers.IO) {
                multiQueueRepository.getAllQueuesOnce()
                    .asSequence()
                    .filter { it.trackCount > 0 }
                    .take(4)
                    .map { summary ->
                        com.drliki.MusicLi.data.model.WidgetQueueSummary(
                            queueId = summary.queueId,
                            title = summary.title,
                            sourceType = summary.sourceType.storageKey,
                            trackCount = summary.trackCount,
                            currentIndex = summary.safeCurrentIndex,
                            isPinned = summary.isPinned,
                            isActive = summary.queueId == activeQueueId || summary.isActive,
                        )
                    }
                    .toList()
            }
        }.getOrDefault(emptyList())

        return PlayerInfo(
            songTitle = title,
            artistName = artist,
            isPlaying = isPlaying,
            albumArtUri = artUriString,
            albumArtBitmapData = artBytes,
            currentPositionMs = currentPosition,
            totalDurationMs = totalDuration,
            isFavorite = isFavorite,
            queue = queueItems,
            themeColors = widgetColors,
            isShuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            queueSourceName = activeQueueTitle,
            activeQueueId = activeQueueId.orEmpty(),
            queueSourceType = activeQueueSourceType,
            playbackSpeed = effectivePlaybackSpeed(),
            savedQueues = widgetQueues,
        )
    }

    private var cachedSchemeArtUri: String? = null
    private var cachedSchemePaletteStyle: AlbumArtPaletteStyle? = null
    private var cachedSchemeColorAccuracy: Int = AlbumArtColorAccuracy.DEFAULT
    private var cachedColorSchemePair: ColorSchemePair? = null
    private var cachedWidgetArtSourceKey: String? = null
    private var cachedWidgetArtResolvedUri: String? = null
    private var cachedWidgetArtBytes: ByteArray? = null
    private var cachedWidgetArtLoadFailureKey: String? = null
    private var cachedWidgetArtLoadFailureAtMs: Long = 0L

    private suspend fun getAlbumArtForWidget(
        mediaId: String?,
        embeddedArt: ByteArray?,
        artUris: List<Uri>,
    ): Pair<ByteArray?, String?> = withContext(Dispatchers.IO) {
        val sanitizedFromEmbedded = embeddedArt?.takeIf { it.isNotEmpty() }?.let { bytes ->
            runCatching {
                ArtworkTransportSanitizer.sanitizeEncodedBytes(
                    data = bytes,
                    config = ArtworkTransportSanitizer.WIDGET_CONFIG,
                )
            }.getOrNull()
        }
        val candidateUriStrings = LinkedHashSet<String>().apply {
            artUris.forEach { candidate ->
                candidate.toString()
                    .takeIf { it.isNotBlank() }
                    ?.let(::add)
            }
        }.toList()
        val preferredUriString = candidateUriStrings.firstOrNull()
        val sourceKey = buildWidgetArtworkSourceKey(
            mediaId = mediaId,
            candidateUriStrings = candidateUriStrings,
        )

        if (sanitizedFromEmbedded != null) {
            cachedWidgetArtSourceKey = sourceKey
            cachedWidgetArtResolvedUri = preferredUriString
            cachedWidgetArtBytes = sanitizedFromEmbedded
            cachedWidgetArtLoadFailureKey = null
            cachedWidgetArtLoadFailureAtMs = 0L
            return@withContext sanitizedFromEmbedded to preferredUriString
        }

        if (sourceKey != null && sourceKey == cachedWidgetArtSourceKey && cachedWidgetArtBytes != null) {
            return@withContext cachedWidgetArtBytes to (cachedWidgetArtResolvedUri ?: preferredUriString)
        }
        if (sourceKey != null && sourceKey == cachedWidgetArtLoadFailureKey) {
            val failureAgeMs = SystemClock.elapsedRealtime() - cachedWidgetArtLoadFailureAtMs
            if (failureAgeMs < WIDGET_ART_FAILURE_RETRY_MS) {
                return@withContext null to preferredUriString
            }
        }

        val repositoryArtUriString = if (mediaId.isNullOrBlank()) {
            null
        } else {
            resolveRepositoryArtworkUri(mediaId)?.toString()
        }
        val resolvedUriStrings = LinkedHashSet<String>().apply {
            addAll(candidateUriStrings)
            repositoryArtUriString
                ?.takeIf { it.isNotBlank() }
                ?.let(::add)
        }

        for (candidateUriString in resolvedUriStrings) {
            val candidateUri = parseArtworkUriString(candidateUriString) ?: continue
            val loadedBytes = loadArtworkBytesForWidget(candidateUri)
            if (loadedBytes != null) {
                cachedWidgetArtSourceKey = sourceKey
                cachedWidgetArtResolvedUri = candidateUriString
                cachedWidgetArtBytes = loadedBytes
                cachedWidgetArtLoadFailureKey = null
                cachedWidgetArtLoadFailureAtMs = 0L
                return@withContext loadedBytes to candidateUriString
            }
        }

        cachedWidgetArtLoadFailureKey = sourceKey
        cachedWidgetArtLoadFailureAtMs = SystemClock.elapsedRealtime()
        return@withContext null to (repositoryArtUriString ?: preferredUriString)
    }

    private fun resolveStoredArtworkUriString(metadata: MediaMetadata?): String? {
        metadata ?: return null
        return metadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
            ?.takeIf { it.isNotBlank() }
            ?: metadata.artworkUri
                ?.toString()
                ?.takeIf { it.isNotBlank() }
    }

    private fun resolveWidgetArtworkUriCandidates(
        metadata: MediaMetadata?,
        preferredArtworkUri: Uri? = null,
    ): List<Uri> {
        val candidates = LinkedHashSet<String>()
        preferredArtworkUri
            ?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let(candidates::add)
        resolveStoredArtworkUriString(metadata)?.let(candidates::add)
        metadata?.artworkUri
            ?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let(candidates::add)
        return candidates.mapNotNull(::parseArtworkUriString)
    }

    private fun parseArtworkUriString(rawArtworkUri: String?): Uri? {
        if (rawArtworkUri.isNullOrBlank()) {
            return null
        }

        return MediaItemBuilder.artworkUri(rawArtworkUri)
            ?: if (rawArtworkUri.startsWith("/")) {
                Uri.fromFile(java.io.File(rawArtworkUri))
            } else {
                runCatching { rawArtworkUri.toUri() }.getOrNull()
            }
    }

    private fun buildWidgetArtworkSourceKey(
        mediaId: String?,
        candidateUriStrings: List<String>,
    ): String? {
        val normalizedMediaId = mediaId?.takeIf { it.isNotBlank() }
        if (normalizedMediaId == null && candidateUriStrings.isEmpty()) {
            return null
        }
        return buildString {
            normalizedMediaId?.let {
                append("mediaId=")
                append(it)
            }
            if (candidateUriStrings.isNotEmpty()) {
                if (isNotEmpty()) append('|')
                append(candidateUriStrings.joinToString(separator = ","))
            }
        }
    }

    private fun resolveArtworkUri(metadata: MediaMetadata?): Uri? {
        metadata ?: return null
        metadata.artworkUri?.let { return it }
        val extrasUri = metadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return parseArtworkUriString(extrasUri)
    }

    private suspend fun resolveRepositoryArtworkUri(mediaId: String?): Uri? {
        val songId = mediaId?.takeIf { it.isNotBlank() } ?: return null
        val song = withContext(Dispatchers.IO) {
            musicRepository.getSong(songId).first()
        }
        return repositoryArtworkUri(song)
    }

    private fun repositoryArtworkUri(song: Song?): Uri? {
        song ?: return null
        return MediaItemBuilder.artworkUri(song.albumArtUriString)
            ?: song.albumArtUriString
                ?.takeIf { it.isNotBlank() }
                ?.let { raw ->
                    if (raw.startsWith("/")) Uri.fromFile(java.io.File(raw))
                    else runCatching { Uri.parse(raw) }.getOrNull()
                }
    }

    public suspend fun loadArtworkBytesForWidget(uri: Uri): ByteArray? {
        val uriString = uri.toString()
        val scheme = uri.scheme?.lowercase()
        val isLocalArtworkUri = com.drliki.MusicLi.utils.LocalArtworkUri.isLocalArtworkUri(uriString)
        return when {
            isLocalArtworkUri || scheme == "content" || scheme == "file" || scheme == "android.resource" -> {
                runCatching {
                    AlbumArtUtils.openArtworkInputStream(applicationContext, uri)?.use { input ->
                        readBytesCapped(input, ArtworkTransportSanitizer.WIDGET_CONFIG.sourceBytesLimit)
                            ?.let { bytes ->
                                ArtworkTransportSanitizer.sanitizeEncodedBytes(
                                    data = bytes,
                                    config = ArtworkTransportSanitizer.WIDGET_CONFIG,
                                )
                            }
                    }
                }.getOrElse { error ->
                    Timber.tag(TAG).w(error, "Widget artwork read failed for local uri=%s", uri)
                    null
                }
            }
            scheme == "http" || scheme == "https" -> {
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(uriString).openConnection() as? HttpURLConnection)
                        ?: return null
                    connection.connectTimeout = 4_000
                    connection.readTimeout = 6_000
                    connection.instanceFollowRedirects = true
                    connection.doInput = true
                    connection.inputStream.use { input ->
                        readBytesCapped(input, ArtworkTransportSanitizer.WIDGET_CONFIG.sourceBytesLimit)
                            ?.let { bytes ->
                                ArtworkTransportSanitizer.sanitizeEncodedBytes(
                                    data = bytes,
                                    config = ArtworkTransportSanitizer.WIDGET_CONFIG,
                                )
                            }
                    }
                } catch (error: Exception) {
                    Timber.tag(TAG).w(error, "Widget artwork read failed for remote uri=%s", uri)
                    null
                } finally {
                    connection?.disconnect()
                }
            }
            else -> loadArtworkBytesViaCoil(applicationContext, uri)
        }
    }

    private fun readBytesCapped(input: java.io.InputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream(DEFAULT_STREAM_BUFFER_SIZE * 4)
        val buffer = ByteArray(DEFAULT_STREAM_BUFFER_SIZE)
        var totalRead = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            totalRead += read
            if (totalRead > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray().takeIf { it.isNotEmpty() }
    }

    private suspend fun updateGlanceWidgets(playerInfo: PlayerInfo) = withContext(Dispatchers.IO) {
        try {
            val glanceManager = GlanceAppWidgetManager(applicationContext)
            val widgetPlayerInfo = playerInfo.toWidgetTransportState()

            val glanceIds = glanceManager.getGlanceIds(PixelPlayerGlanceWidget::class.java)
            glanceIds.forEach { id ->
                updateAppWidgetState(applicationContext, PlayerInfoStateDefinition, id) { widgetPlayerInfo }
                PixelPlayerGlanceWidget().update(applicationContext, id)
            }

            val barGlanceIds = glanceManager.getGlanceIds(BarWidget4x1::class.java)
            barGlanceIds.forEach { id ->
                updateAppWidgetState(applicationContext, PlayerInfoStateDefinition, id) { widgetPlayerInfo }
                BarWidget4x1().update(applicationContext, id)
            }

            val controlGlanceIds = glanceManager.getGlanceIds(ControlWidget4x2::class.java)
            controlGlanceIds.forEach { id ->
                updateAppWidgetState(applicationContext, PlayerInfoStateDefinition, id) { widgetPlayerInfo }
                ControlWidget4x2().update(applicationContext, id)
            }

            val gridGlanceIds = glanceManager.getGlanceIds(GridWidget2x2::class.java)
            gridGlanceIds.forEach { id ->
                updateAppWidgetState(applicationContext, PlayerInfoStateDefinition, id) { widgetPlayerInfo }
                GridWidget2x2().update(applicationContext, id)
            }
            
            if (glanceIds.isNotEmpty() || barGlanceIds.isNotEmpty() || controlGlanceIds.isNotEmpty() || gridGlanceIds.isNotEmpty()) {
                Timber.tag(TAG)
                    .d("Widgets updated: ${playerInfo.songTitle} (Original: ${glanceIds.size}, Bar: ${barGlanceIds.size}, Control: ${controlGlanceIds.size})")
            } else {
                Timber.tag(TAG).w("No widgets found to update")
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error updating the widget")
        }
    }

    private fun PlayerInfo.toWidgetTransportState(): PlayerInfo {
        return copy(
            lyrics = null,
            isLoadingLyrics = false,
            queue = queue.take(WIDGET_QUEUE_PREVIEW_LIMIT),
        )
    }

    fun isSongFavorite(songId: String?): Boolean {
        return songId != null && favoriteSongIds.contains(songId)
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val hasPlaybackIntent = session.player.hasForegroundPlaybackIntent()

        val shouldStartInForeground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startInForegroundRequired || hasPlaybackIntent
        } else {
            startInForegroundRequired
        }

        try {
            super.onUpdateNotification(session, shouldStartInForeground)
            if (session.player.mediaItemCount > 0) {
                clearTemporaryForegroundNotification()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "onUpdateNotification suppressed: ${e.message}")
        }
    }

    override fun startForegroundService(serviceIntent: Intent?): ComponentName? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return try {
                super.startForegroundService(serviceIntent)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Timber.tag(TAG).w(
                    e,
                    "startForegroundService not allowed; ignoring redundant self-start request"
                )
                serviceIntent?.component ?: ComponentName(this, javaClass)
            } catch (e: BackgroundServiceStartNotAllowedException) {
                Timber.tag(TAG).w(
                    e,
                    "startForegroundService blocked (app in background); ignoring self-start request"
                )
                serviceIntent?.component ?: ComponentName(this, javaClass)
            }
        }
        return super.startForegroundService(serviceIntent)
    }

    private fun refreshMediaSessionUi(session: MediaSession, force: Boolean = false) {
        val pendingSignature = buildMediaButtonPreferencesSignature(session)
        if (!force && pendingSignature == lastAppliedMediaButtonSignature) {
            return
        }

        mediaSessionButtonRefreshJob?.cancel()
        mediaSessionButtonRefreshJob = serviceScope.launch {
            if (!force) {
                delay(MEDIA_SESSION_BUTTON_DEBOUNCE_MS)
            }
            if (mediaSession !== session) {
                return@launch
            }

            val latestSignature = buildMediaButtonPreferencesSignature(session)
            if (latestSignature == lastAppliedMediaButtonSignature) {
                return@launch
            }

            val buttons = buildMediaButtonPreferences(session)
            session.setMediaButtonPreferences(buttons)
            lastAppliedMediaButtonSignature = latestSignature
        }
    }

    private fun closeNotificationPlayer() {
        stopPlaybackAndUnload(
            reason = "notification_close_button",
            preservePlaybackSnapshot = false
        )
    }

    private fun stopPlaybackAndUnload(
        reason: String,
        preservePlaybackSnapshot: Boolean = true,
    ) {
        Timber.tag(TAG).d(
            "Stopping playback and unloading service. reason=%s",
            reason
        )
        isPlaybackUnloadInProgress = true
        originOsLyricsJob?.cancel()
        originOsLyricsMediaId = null
        followUpMediaSessionUiRefreshJob?.cancel()
        mediaSessionButtonRefreshJob?.cancel()
        debouncedWidgetUpdateJob?.cancel()
        playbackSnapshotPersistJob?.cancel()

        val sessionToRelease = mediaSession
        val player = sessionToRelease?.player ?: engine.masterPlayer

        clearHeadsetReconnectResume()
        sleepTimerController.cancelTimer()
        sleepTimerController.stopCountedPlay(restoreRepeatMode = false)

        if (preservePlaybackSnapshot) {
            persistPlaybackSnapshotOnUnload()
        } else {
            // Keep the multi-queue entry resumable even when the user closes the notification.
            persistPlaybackSnapshotOnUnload()
        }

        listeningStatsTracker.finalizeCurrentSession(forceSynchronousPersistence = true)

        // Closing during a crossfade must silence both engine players, not just the
        // one the session presents; the pause below would do it through the session
        // wrapper, but not when the raw master player is the fallback above.
        engine.cancelTransitionOnPauseOrStop()
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()

        requestWidgetFullUpdate(force = true)
        stopForeground(STOP_FOREGROUND_REMOVE)
        clearTemporaryForegroundNotification()

        stopSelf()
    }

    private fun persistPlaybackSnapshotOnUnload() {
        val snapshot = capturePlaybackSnapshotFromPlayer(playWhenReadyOverride = false)
        writePlaybackSnapshotOnUnload(snapshot)
    }

    private fun clearPlaybackSnapshotOnUnload() {
        writePlaybackSnapshotOnUnload(null)
    }

    private fun writePlaybackSnapshotOnUnload(snapshot: PlaybackQueueSnapshot?) {
        playbackSnapshotUnloadWriteJob?.cancel()
        if (snapshot == null || snapshot.items.isEmpty()) return
        val writeJob = appScope.launch {
            withContext(kotlinx.coroutines.NonCancellable) {
                runCatching {
                    persistSnapshotToMultiQueue(snapshot)
                }.onFailure { e ->
                    Timber.tag(TAG).w(e, "Failed to persist multi-queue snapshot during unload")
                }
            }
        }
        playbackSnapshotUnloadWriteJob = writeJob
        runCatching {
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeoutOrNull(UNLOAD_SNAPSHOT_FLUSH_TIMEOUT_MS) {
                    writeJob.join()
                }
            }
        }
    }

    /**
     * A debounced snapshot persist that is still pending at [onDestroy] would be
     * silently cancelled, leaving a stale "playing" snapshot behind — reopening the
     * app would then fake-resume playback that the system already tore down. Flush
     * it now, forced to a paused state, so the next restore comes back paused at
     * the correct position.
     */
    private fun flushPendingPlaybackSnapshotOnDestroy() {
        periodicSnapshotJob?.cancel()
        if (isPlaybackUnloadInProgress || isRestoringPlaybackSnapshot) return
        playbackSnapshotPersistJob?.cancel()
        val snapshot = capturePlaybackSnapshotFromPlayer(playWhenReadyOverride = false)
            ?: return
        writePlaybackSnapshotOnUnload(snapshot)
    }

    private fun refreshMediaSessionUiWithFollowUp(
        session: MediaSession,
        delayMs: Long = 250L
    ) {
        refreshMediaSessionUi(session, force = true)
        followUpMediaSessionUiRefreshJob?.cancel()
        followUpMediaSessionUiRefreshJob = serviceScope.launch {
            delay(delayMs)
            if (mediaSession === session) {
                refreshMediaSessionUi(session)
            }
        }
    }

    private fun updateManualShuffleState(
        session: MediaSession,
        enabled: Boolean,
        broadcast: Boolean
    ) {
        val changed = isManualShuffleEnabled != enabled
        isManualShuffleEnabled = enabled
        session.player.shuffleModeEnabled = enabled
        
        if (persistentShuffleEnabled) {
            serviceScope.launch {
                userPreferencesRepository.setShuffleOn(enabled)
            }
        }

        if (broadcast && changed) {
            val args = Bundle().apply {
                putBoolean(MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED, enabled)
            }
            session.broadcastCustomCommand(
                SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE, Bundle.EMPTY),
                args
            )
        }
        refreshMediaSessionUi(session)
        notifyOriginOsPlaybackMetadata()
        requestWidgetFullUpdate(force = true)
    }

    private fun setCurrentSongFavoriteState(
        session: MediaSession,
        targetFavoriteState: Boolean
    ): ListenableFuture<SessionResult> {
        val songId = session.player.currentMediaItem?.mediaId
            ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_UNKNOWN))

        val isCurrentlyFavorite = favoriteSongIds.contains(songId)
        if (isCurrentlyFavorite == targetFavoriteState) {
            refreshMediaSessionUi(session)
            requestWidgetFullUpdate(force = true)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        favoriteSongIds = if (targetFavoriteState) {
            favoriteSongIds + songId
        } else {
            favoriteSongIds - songId
        }

        refreshMediaSessionUi(session)
        notifyOriginOsPlaybackMetadata()
        requestWidgetFullUpdate(force = true)

        serviceScope.launch {
            Timber.tag("MusicService")
                .d("Applying favorite=$targetFavoriteState for songId: $songId")
            musicRepository.setFavoriteStatus(songId, targetFavoriteState)
            refreshMediaSessionUi(session)
            notifyOriginOsPlaybackMetadata()
            notifyOriginOsListChanged(OriginOsMusicCard.LIST_FAVORITE)
            requestWidgetFullUpdate(force = true)
        }

        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    private suspend fun expandItemsForSetMediaItems(
        requestedItems: List<MediaItem>,
        requestedStartIndex: Int,
        controller: MediaSession.ControllerInfo? = null,
    ): Pair<List<MediaItem>, Int> {
        if (requestedItems.size == 1) {
            val requestedId = requestedItems[0].mediaId
            val contextual = AutoMediaBrowseTree.parseContextualMediaId(requestedId)
            if (contextual != null) {
                val containerSongs = autoMediaBrowseTree.expandContainerSongs(contextual.containerId)
                if (!containerSongs.isNullOrEmpty()) {
                    val items = containerSongs.map { (song, playlistId) ->
                        val base = MediaItem.Builder().setMediaId(song.id).build()
                        if (playlistId != null) MediaItemBuilder.withPlaylistId(base, playlistId) else base
                    }
                    val targetIndex = containerSongs.indexOfFirst { (song, _) ->
                        song.id == contextual.songId
                    }.coerceAtLeast(0)
                    return items to targetIndex
                }
                return listOf(requestedItems[0].buildUpon().setMediaId(contextual.songId).build()) to 0
            }
            if (!AutoMediaBrowseTree.isContainerId(requestedId) &&
                controller != null &&
                controller.packageName != packageName
            ) {
                val lastParent = getLastBrowsedParent(controller)
                val containerSongs = lastParent?.let { autoMediaBrowseTree.expandContainerSongs(it) }
                if (!containerSongs.isNullOrEmpty()) {
                    val targetIndex = containerSongs.indexOfFirst { (song, _) -> song.id == requestedId }
                    if (targetIndex >= 0) {
                        val items = containerSongs.map { (song, playlistId) ->
                            val base = MediaItem.Builder().setMediaId(song.id).build()
                            if (playlistId != null) MediaItemBuilder.withPlaylistId(base, playlistId) else base
                        }
                        return items to targetIndex
                    }
                }
            }
        }
        return expandContainerMediaItems(requestedItems, controller) to requestedStartIndex
    }

    /**
     * @param exposeInternalArtwork the request comes from this app's own controller. Its items
     *   also keep their playlist tag: the rebuilt items come from the library and would
     *   otherwise drop it, turning off the playlist's transitions. Only the app itself is
     *   trusted to set it.
     */
    private suspend fun expandContainerMediaItems(
        requestedItems: List<MediaItem>,
        controller: MediaSession.ControllerInfo? = null,
    ): List<MediaItem> {
        val needsExpansion = requestedItems.any { item ->
            AutoMediaBrowseTree.isContainerId(item.mediaId) ||
                AutoMediaBrowseTree.parseContextualMediaId(item.mediaId) != null
        }
        if (!needsExpansion) {
            return requestedItems
        }
        val expanded = mutableListOf<MediaItem>()
        requestedItems.forEach { item ->
            val contextual = AutoMediaBrowseTree.parseContextualMediaId(item.mediaId)
            if (contextual != null) {
                expanded.add(item.buildUpon().setMediaId(contextual.songId).build())
                return@forEach
            }
            val containerSongs = autoMediaBrowseTree.expandContainerSongs(item.mediaId)
            if (containerSongs != null) {
                containerSongs.forEach { (song, playlistId) ->
                    val base = MediaItem.Builder().setMediaId(song.id).build()
                    expanded.add(
                        if (playlistId != null) MediaItemBuilder.withPlaylistId(base, playlistId) else base
                    )
                }
            } else {
                expanded.add(item)
            }
        }
        return expanded
    }

    private suspend fun resolveMediaItemsByIds(
        requestedItems: List<MediaItem>,
        exposeInternalArtwork: Boolean = false,
        refreshStreamAtIndex: Int? = null,
    ): TrustedMediaItemsResolution {
        val songIds = requestedItems.map { it.mediaId }
        val songs = musicRepository.getSongsByIds(songIds).first()
        val songMap = songs.associateBy { it.id }.toMutableMap()

        // Refresh missing or active streaming tracks so expired JioSaavn URLs stay playable in Auto.
        songIds.forEachIndexed { index, mediaId ->
            if (!mediaId.startsWith("saavn_")) return@forEachIndexed
            val existing = songMap[mediaId]
            val shouldRefresh = existing == null ||
                existing.contentUriString.isBlank() ||
                index == refreshStreamAtIndex
            if (shouldRefresh) {
                val refreshed = refreshSaavnSongIfNeeded(mediaId, existing)
                if (refreshed != null) {
                    songMap[mediaId] = refreshed
                }
            }
        }

        val resolution = resolveMediaItemsWithTrustedArtworkGrants(requestedItems) { mediaId ->
            songMap[mediaId]?.let { song ->
                if (exposeInternalArtwork) {
                    MediaItemBuilder.build(song)
                } else {
                    MediaItemBuilder.buildForExternalController(this, song)
                }
            }
        }
        if (!exposeInternalArtwork) return resolution
        // One resolved item per requested item, in order.
        return resolution.copy(
            mediaItems = resolution.mediaItems.mapIndexed { index, item ->
                MediaItemBuilder.withPlaylistId(
                    item,
                    requestedItems.getOrNull(index)?.let(MediaItemBuilder::playlistIdOf)
                )
            }.toMutableList()
        )
    }

    private suspend fun refreshSaavnSongIfNeeded(mediaId: String, existing: Song?): Song? {
        val rawId = existing?.saavnId ?: mediaId.removePrefix("saavn_").takeIf { it.isNotBlank() } ?: return existing
        val kbps = runCatching { userPreferencesRepository.exploreStreamQualityFlow.first() }.getOrDefault(320)
        val resolved = runCatching {
            exploreRepository.resolveSong(rawId, includeLyrics = false).getOrNull()
        }.getOrNull() ?: return existing
        val refreshed = resolved.toPlayerSong(kbps)
        return if (refreshed.contentUriString.isBlank()) existing else refreshed
    }

    private suspend fun resolvePlaybackResumption(
        controller: MediaSession.ControllerInfo,
    ): MediaSession.MediaItemsWithStartPosition {
        val offlineOnly = isAndroidAutoController(controller) && runCatching {
            userPreferencesRepository.androidAutoOfflineOnlyFlow.first()
        }.getOrDefault(false)
        val exposeInternal = controller.packageName == packageName

        val activeQueue = withContext(Dispatchers.Main.immediate) {
            val player = engine.masterPlayer
            if (player.mediaItemCount == 0) {
                null
            } else {
                val items = (0 until player.mediaItemCount).map { idx -> player.getMediaItemAt(idx) }
                Triple(items, player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0L))
            }
        }
        if (activeQueue != null) {
            val (items, currentIndex, positionMs) = activeQueue
            val currentId = items.getOrNull(currentIndex)?.mediaId
            val filtered = if (offlineOnly) {
                items.filter { item ->
                    item.mediaId.toLongOrNull() != null &&
                        !(item.localConfiguration?.uri?.scheme?.startsWith("http", ignoreCase = true) == true)
                }
            } else {
                items
            }
            if (filtered.isNotEmpty()) {
                val nextIndex = currentId?.let { id -> filtered.indexOfFirst { it.mediaId == id } }
                    ?.takeIf { it >= 0 }
                    ?: currentIndex.coerceIn(0, filtered.lastIndex)
                val finalItems = if (exposeInternal) {
                    filtered
                } else {
                    resolveMediaItemsByIds(
                        requestedItems = filtered,
                        exposeInternalArtwork = false,
                        refreshStreamAtIndex = nextIndex,
                    ).also { grantArtworkUriPermissions(controller.packageName, it.trustedArtworkGrantItems) }.mediaItems
                }
                return MediaSession.MediaItemsWithStartPosition(
                    finalItems,
                    nextIndex.coerceIn(0, (finalItems.size - 1).coerceAtLeast(0)),
                    positionMs,
                )
            }
        }

        multiQueueRepository.migrateLegacySnapshotIfNeeded()
        val savedDetail = runCatching { multiQueueRepository.getActiveQueueDetail() }.getOrNull()
        if (savedDetail != null && savedDetail.songs.isNotEmpty()) {
            val filteredSongs = if (offlineOnly) {
                savedDetail.songs.filter { song ->
                    song.id.toLongOrNull() != null &&
                        !song.contentUriString.startsWith("http", ignoreCase = true)
                }
            } else {
                savedDetail.songs
            }
            if (filteredSongs.isNotEmpty()) {
                val targetId = savedDetail.summary.currentMediaId
                val resolvedIndex = targetId?.let { id ->
                    filteredSongs.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                } ?: savedDetail.summary.safeCurrentIndex.coerceIn(0, filteredSongs.lastIndex)

                val restoredItems = filteredSongs.mapIndexed { idx, song ->
                    val targetSong = if (!offlineOnly && idx == resolvedIndex && song.id.startsWith("saavn_")) {
                        refreshSaavnSongIfNeeded(song.id, song) ?: song
                    } else {
                        song
                    }
                    if (exposeInternal) MediaItemBuilder.build(targetSong)
                    else MediaItemBuilder.buildForExternalController(this, targetSong)
                }.toMutableList()
                restoredItems.getOrNull(resolvedIndex)?.let { currentItem ->
                    val resolved = runCatching { engine.resolveMediaItem(currentItem) }.getOrNull()
                    if (resolved != null) restoredItems[resolvedIndex] = resolved
                }
                if (!exposeInternal) {
                    grantArtworkUriPermissions(controller.packageName, restoredItems)
                }
                return MediaSession.MediaItemsWithStartPosition(
                    restoredItems,
                    resolvedIndex,
                    savedDetail.summary.currentPositionMs.coerceAtLeast(0L),
                )
            }
        }

        val snapshot = runCatching { userPreferencesRepository.getPlaybackQueueSnapshotOnce() }.getOrNull()
        if (snapshot != null && snapshot.items.isNotEmpty()) {
            val filteredSnapshotItems = if (offlineOnly) {
                snapshot.items.filter { item ->
                    item.mediaId.toLongOrNull() != null &&
                        !item.uri.startsWith("http", ignoreCase = true)
                }
            } else {
                snapshot.items
            }
            val restoredItems = filteredSnapshotItems.mapNotNull(::buildMediaItemFromSnapshot).toMutableList()
            if (restoredItems.isNotEmpty()) {
                val resolvedIndex = when {
                    !snapshot.currentMediaId.isNullOrBlank() ->
                        restoredItems.indexOfFirst { it.mediaId == snapshot.currentMediaId }
                            .takeIf { it >= 0 } ?: snapshot.currentIndex.coerceIn(0, restoredItems.lastIndex)
                    snapshot.currentIndex in restoredItems.indices -> snapshot.currentIndex
                    else -> 0
                }
                restoredItems.getOrNull(resolvedIndex)?.let { currentItem ->
                    val refreshedCurrent = if (!offlineOnly && currentItem.mediaId.startsWith("saavn_")) {
                        refreshSaavnSongIfNeeded(currentItem.mediaId, null)?.let { song ->
                            if (exposeInternal) MediaItemBuilder.build(song)
                            else MediaItemBuilder.buildForExternalController(this, song)
                        }
                    } else {
                        runCatching { engine.resolveMediaItem(currentItem) }.getOrNull()
                    }
                    if (refreshedCurrent != null && refreshedCurrent != currentItem) {
                        restoredItems[resolvedIndex] = refreshedCurrent
                    }
                }
                if (!exposeInternal) {
                    grantArtworkUriPermissions(controller.packageName, restoredItems)
                }
                return MediaSession.MediaItemsWithStartPosition(
                    restoredItems,
                    resolvedIndex,
                    snapshot.currentPositionMs.coerceAtLeast(0L),
                )
            }
        }

        val fallbackSongs = autoMediaBrowseTree.expandContainerSongs(AutoMediaBrowseTree.ALL_SONGS_ID)
            ?.take(50)
            ?.map { (song, _) -> MediaItem.Builder().setMediaId(song.id).build() }
            .orEmpty()
        if (fallbackSongs.isEmpty()) {
            return MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
        }
        val resolvedFallback = resolveMediaItemsByIds(
            requestedItems = fallbackSongs,
            exposeInternalArtwork = exposeInternal,
            refreshStreamAtIndex = if (!exposeInternal) 0 else null,
        )
        if (!exposeInternal) {
            grantArtworkUriPermissions(controller.packageName, resolvedFallback.trustedArtworkGrantItems)
        }
        return MediaSession.MediaItemsWithStartPosition(resolvedFallback.mediaItems, 0, 0L)
    }

    /**
     * Custom session commands mutate app state, so they are limited to our own controllers
     * (in-app UI, media notification) and controllers the system marks as trusted
     * (System UI and trusted notification listeners).
     */
    private fun isPrivilegedController(controller: MediaSession.ControllerInfo): Boolean {
        return controller.packageName == packageName ||
            controller.isTrusted ||
            (OriginOsMusicCard.isSupportedDevice() && controller.packageName == OriginOsMusicCard.PACKAGE)
    }

    private fun isAndroidAutoController(controller: MediaSession.ControllerInfo): Boolean {
        val pkg = controller.packageName
        return pkg == "com.google.android.projection.gearhead" ||
            pkg.startsWith("com.google.android.car") ||
            pkg == "com.android.car.media" ||
            controller.connectionHints.containsKey("com.google.android.projection.gearhead.CONNECTION_HINT")
    }

    private fun controllerKey(controller: MediaSession.ControllerInfo): String {
        return "${controller.packageName}:${controller.uid}"
    }

    private fun rememberLastBrowsedParent(controller: MediaSession.ControllerInfo, parentId: String) {
        synchronized(controllerLastBrowsedParent) {
            controllerLastBrowsedParent[controllerKey(controller)] = parentId
        }
    }

    private fun getLastBrowsedParent(controller: MediaSession.ControllerInfo): String? {
        return synchronized(controllerLastBrowsedParent) {
            controllerLastBrowsedParent[controllerKey(controller)]
        }
    }

    private fun clearLastBrowsedParent(controller: MediaSession.ControllerInfo) {
        synchronized(controllerLastBrowsedParent) {
            controllerLastBrowsedParent.remove(controllerKey(controller))
        }
    }

    /**
     * Controllers connected before the current item changed need a fresh, narrowly scoped read
     * grant for each new artwork URI. The provider enforces these grants when opening a file.
     */
    private fun grantArtworkUriPermissionsToConnectedControllers(mediaItem: MediaItem) {
        val session = mediaSession ?: return
        val externalPackages = session.connectedControllers
            .asSequence()
            .map { it.packageName }
            .distinct()
            .filter { it.isNotBlank() && it != packageName }
            .toList()
        if (externalPackages.isEmpty()) return
        serviceScope.launch(Dispatchers.IO) {
            externalPackages.forEach { grantArtworkUriPermissions(it, listOf(mediaItem)) }
        }
    }

    private fun grantArtworkUriPermissions(
        targetPackage: String,
        mediaItems: List<MediaItem>
    ) {
        if (targetPackage.isBlank()) return

        val providerAuthority = "$packageName.provider"
        val artworkAuthority = "$packageName.artwork"
        mediaItems.forEach { mediaItem ->
            val storedArtworkUri = resolveStoredArtworkUriString(mediaItem.mediaMetadata)
            val artworkUri = MediaItemBuilder.externalControllerArtworkUri(
                context = this,
                rawArtworkUri = storedArtworkUri
            ) ?: resolveArtworkUri(mediaItem.mediaMetadata) ?: return@forEach
            val authority = artworkUri.authority
            if (artworkUri.scheme?.lowercase() != "content" ||
                (authority != providerAuthority && authority != artworkAuthority)
            ) {
                return@forEach
            }

            runCatching {
                grantUriPermission(targetPackage, artworkUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.onFailure { error ->
                Timber.tag(TAG).w(
                    error,
                    "Failed to grant artwork URI permission to package=%s uri=%s",
                    targetPackage,
                    artworkUri
                )
            }
        }
    }

    private fun buildMediaButtonPreferencesSignature(session: MediaSession): String {
        val player = session.player
        return buildString {
            append(player.currentMediaItem?.mediaId.orEmpty())
            append('|')
            append(isSongFavorite(player.currentMediaItem?.mediaId))
            append('|')
            append(isManualShuffleEnabled)
            append('|')
            append(player.repeatMode)
        }
    }

    private fun buildMediaButtonPreferences(session: MediaSession): List<CommandButton> {
        val player = session.player
        val songId = player.currentMediaItem?.mediaId
        val isFavorite = isSongFavorite(songId)
        val likeButton = CommandButton.Builder(
            if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName("Like")
            .setSessionCommand(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_LIKE, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val shuffleOn = isManualShuffleEnabled
        val shuffleCommandAction = if (shuffleOn) {
            MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_OFF
        } else {
            MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_ON
        }
        val shuffleButton = CommandButton.Builder(
            if (shuffleOn) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName("Shuffle")
            .setSessionCommand(SessionCommand(shuffleCommandAction, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val repeatButton = CommandButton.Builder(
            when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                else -> CommandButton.ICON_REPEAT_OFF
            }
        )
            .setDisplayName("Repeat")
            .setSessionCommand(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_CYCLE_REPEAT_MODE, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val closeButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.rounded_close_24)
            .setDisplayName(getString(R.string.close_notification_player))
            .setSessionCommand(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_CLOSE_PLAYER, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        return listOf(likeButton, closeButton, shuffleButton, repeatButton)
    }

    /**
     * Bridges a suspend block into a [ListenableFuture] for Media3 callback methods.
     */
    private fun <T> CoroutineScope.future(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        launch(Dispatchers.IO) {
            try {
                future.set(block())
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }
}

/**
 * Returns `true` when [mediaItem] points to a remote streaming source (`http`, `https`,
 * `navidrome*`, `jellyfin*`) that requires internet connectivity.
 */
internal fun isRemoteMediaItem(mediaItem: MediaItem?): Boolean {
    val uri = mediaItem?.localConfiguration?.uri ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    return scheme == "http" || scheme == "https" || scheme.startsWith("navidrome") || scheme.startsWith("jellyfin")
}

/**
 * Scans forward from [currentIndex] to find the next index in [mediaItems] that is NOT remote,
 * wrapping around when [wrapAround] is true. Returns [C.INDEX_UNSET] if none exist.
 */
internal fun findNextPlayableOfflineIndex(
    mediaItems: List<MediaItem>,
    currentIndex: Int,
    wrapAround: Boolean,
): Int {
    if (mediaItems.isEmpty()) return C.INDEX_UNSET
    val start = (currentIndex + 1).coerceAtLeast(0)
    for (idx in start until mediaItems.size) {
        if (!isRemoteMediaItem(mediaItems[idx])) return idx
    }
    if (wrapAround) {
        val end = currentIndex.coerceIn(0, mediaItems.size)
        for (idx in 0 until end) {
            if (!isRemoteMediaItem(mediaItems[idx])) return idx
        }
    }
    return C.INDEX_UNSET
}
