package com.drliki.MusicLi.presentation.video

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.video.ANDROID_VR_USER_AGENT
import com.drliki.MusicLi.data.video.ChunkedRangeDataSource
import com.drliki.MusicLi.data.video.ClientGateTracker
import com.drliki.MusicLi.data.video.FlowVideoExtractor
import com.drliki.MusicLi.data.video.SyncedVideoRepository
import com.drliki.MusicLi.data.video.SyncedVideoStreamBundle
import com.drliki.MusicLi.data.video.VideoCodecUtils
import com.drliki.MusicLi.data.video.VideoDecoderRecoveryPolicy
import com.drliki.MusicLi.data.video.VideoResizeMode
import com.drliki.MusicLi.data.video.VideoRuntimeContext
import com.drliki.MusicLi.data.video.VideoSearchCandidate
import com.drliki.MusicLi.data.video.YOUTUBE_ORIGIN
import com.drliki.MusicLi.data.video.YouTubeRateLimitedException
import com.drliki.MusicLi.data.video.YouTubeVideoStream
import com.drliki.MusicLi.data.video.extractYoutubeVideoId
import com.drliki.MusicLi.data.video.innertube.FlowInnerTubeApi
import com.drliki.MusicLi.data.video.sabr.integration.SabrMediaSourceFactory
import com.drliki.MusicLi.data.video.sabr.integration.SabrOrchestrator
import com.drliki.MusicLi.data.video.selectBestUhdAutoVideoStream
import com.drliki.MusicLi.di.YouTubeOkHttpClient
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import javax.inject.Inject
import kotlin.math.abs

private const val TAG = "SyncedVideoViewModel"
private const val MAX_LINK_REFRESHES_PER_SONG = 2

sealed interface SyncedVideoUiState {
    data object Loading : SyncedVideoUiState
    data class Ready(
        val bundle: SyncedVideoStreamBundle,
        val activeStream: YouTubeVideoStream,
        val selectedHeight: Int? = null,
        val isRefreshing: Boolean = false,
        val isStreamEnded: Boolean = false,
    ) : SyncedVideoUiState {
        val stream: YouTubeVideoStream get() = activeStream
        val isAuto: Boolean get() = selectedHeight == null || selectedHeight <= 0
        val currentQualityLabel: String
            get() = if (isAuto) "Auto" else activeStream.displayQuality
    }
    data class Error(val message: String, val noMatchingVideo: Boolean = false) : SyncedVideoUiState
}

internal const val VIDEO_ERROR_OFFLINE = "Switch on mobile data or join a Wi-Fi network"
internal const val VIDEO_ERROR_RATE_LIMITED =
    "YouTube is limiting this connection - switch on/off mobile data or join a different Wi-Fi network"
internal const val VIDEO_STREAM_ENDED_MESSAGE = "Chosen video stream ended"

internal fun classifyVideoFetchError(
    isOnline: Boolean,
    error: Throwable?,
    fallbackMessage: String = "Unable to resolve video stream",
): SyncedVideoUiState.Error {
    if (!isOnline) {
        return SyncedVideoUiState.Error(message = VIDEO_ERROR_OFFLINE)
    }
    var current: Throwable? = error
    while (current != null) {
        if (current is YouTubeRateLimitedException ||
            current is SocketTimeoutException ||
            current is IOException
        ) {
            val msg = current.message.orEmpty()
            if (current is YouTubeRateLimitedException ||
                current is SocketTimeoutException ||
                msg.contains("429") ||
                msg.contains("403") ||
                msg.contains("rate", ignoreCase = true) ||
                msg.contains("bot", ignoreCase = true) ||
                msg.contains("extraction failed", ignoreCase = true) ||
                msg.contains("No response", ignoreCase = true) ||
                msg.contains("timed out", ignoreCase = true)
            ) {
                return SyncedVideoUiState.Error(message = VIDEO_ERROR_RATE_LIMITED)
            }
        }
        current = current.cause
    }
    val message = error?.message?.takeIf { it.isNotBlank() } ?: fallbackMessage
    return SyncedVideoUiState.Error(
        message = message,
        noMatchingVideo = message.startsWith("No video found"),
    )
}

sealed interface VideoPickerUiState {
    data object Hidden : VideoPickerUiState
    data object Loading : VideoPickerUiState
    data class Results(val candidates: List<VideoSearchCandidate>, val savedVideoId: String?) : VideoPickerUiState
    data class Error(val message: String) : VideoPickerUiState
}

@HiltViewModel
class SyncedVideoViewModel @Inject constructor(
    private val videoRepository: SyncedVideoRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    @YouTubeOkHttpClient private val okHttpClient: OkHttpClient,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<SyncedVideoUiState>(SyncedVideoUiState.Loading)
    val uiState: StateFlow<SyncedVideoUiState> = _uiState.asStateFlow()

    private val _isVideoActive = MutableStateFlow(false)
    val isVideoActive: StateFlow<Boolean> = _isVideoActive.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _isPortraitBackground = MutableStateFlow(false)
    val isPortraitBackground: StateFlow<Boolean> = _isPortraitBackground.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow(16f / 9f)
    val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

    private val _videoPickerState = MutableStateFlow<VideoPickerUiState>(VideoPickerUiState.Hidden)
    val videoPickerState: StateFlow<VideoPickerUiState> = _videoPickerState.asStateFlow()

    private val _currentSearchQuery = MutableStateFlow("")
    val currentSearchQuery: StateFlow<String> = _currentSearchQuery.asStateFlow()

    val rankingMode: StateFlow<SyncedVideoRankingMode> = userPreferencesRepository.syncedVideoRankingModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SyncedVideoRankingMode.default)

    val hideStillArtVideos: StateFlow<Boolean> = userPreferencesRepository.hideStillArtVideosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    val resizeMode: StateFlow<VideoResizeMode> = userPreferencesRepository.preferredVideoResizeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), VideoResizeMode.FIT)

    private var currentKey: String? = null
    private var loadJob: Job? = null
    private var videoSearchJob: Job? = null
    private var linkRefreshesLeft = 0
    private val videoSpeedHold = VideoSpeedHold()
    private val decoderRecoveryPolicy = VideoDecoderRecoveryPolicy()
    private val failedStreamUrls = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    @Volatile
    private var activeSabrOrchestrator: SabrOrchestrator? = null
    private var droppedFramesWindowCount = 0
    private var droppedFramesWindowStartMs = 0L

    init {
        VideoRuntimeContext.ensureInitialized(appContext)
        FlowInnerTubeApi.initialize(appContext, okHttpClient)
    }
    @Volatile
    private var isHostVisible = true
    @Volatile
    private var activeRequestHeaders: Map<String, String> = mapOf(
        "User-Agent" to ANDROID_VR_USER_AGENT,
        "Origin" to YOUTUBE_ORIGIN,
        "Referer" to "$YOUTUBE_ORIGIN/",
    )

    private var currentTitle: String? = null
    private var currentArtist: String? = null
    private var currentGenre: String? = null
    private var currentDurationMs: Long? = null

    private data class VideoPickerRequest(
        val title: String,
        val artist: String,
        val genre: String?,
        val durationMs: Long?,
    )
    private var videoPickerRequest: VideoPickerRequest? = null

    private var _playerInitialized = false
    private var pendingInitialPositionMs: Long? = null
    @Volatile
    var isFreeRunAfterEnd: Boolean = false
        private set

    @OptIn(UnstableApi::class)
    val player: ExoPlayer by lazy {
        _playerInitialized = true
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
        val defaultDataSourceFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val headerAwareUpstreamFactory = DataSource.Factory {
            val delegate = defaultDataSourceFactory.createDataSource()
            object : DataSource by delegate {
                override fun open(dataSpec: DataSpec): Long {
                    val mergedHeaders = activeRequestHeaders + dataSpec.httpRequestHeaders
                    val headeredSpec = if (mergedHeaders == dataSpec.httpRequestHeaders) {
                        dataSpec
                    } else {
                        dataSpec.buildUpon().setHttpRequestHeaders(mergedHeaders).build()
                    }
                    return delegate.open(headeredSpec)
                }

                override fun addTransferListener(transferListener: TransferListener) {
                    delegate.addTransferListener(transferListener)
                }
            }
        }
        val chunkedFactory = DataSource.Factory {
            ChunkedRangeDataSource(
                upstream = headerAwareUpstreamFactory.createDataSource(),
                chunkSize = 6 * 1024 * 1024L,
                refresher = { failedUri -> refreshStreamUrlSync(failedUri) },
            )
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 2_000, 4_000)
            .setBackBuffer(10_000, true)
            .build()

        val trackSelector = DefaultTrackSelector(appContext).apply {
            setParameters(
                buildUponParameters()
                    .setViewportSizeToPhysicalDisplaySize(appContext, true)
                    .setAllowVideoMixedMimeTypeAdaptiveness(false)
                    .setPreferredVideoMimeTypes(*VideoCodecUtils.preferredVideoMimeTypes())
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build(),
            )
        }

        val bandwidthMeter = DefaultBandwidthMeter.Builder(appContext)
            .setInitialBitrateEstimate(5_000_000L)
            .build()

        ExoPlayer.Builder(appContext, VideoRenderersFactory(appContext, videoSpeedHold))
            .setMediaSourceFactory(DefaultMediaSourceFactory(chunkedFactory))
            .setTrackSelector(trackSelector)
            .setBandwidthMeter(bandwidthMeter)
            .setLoadControl(loadControl)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .experimentalSetDynamicSchedulingEnabled(true)
            .build()
            .apply {
                volume = 0f
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                addAnalyticsListener(object : AnalyticsListener {
                    override fun onRenderedFirstFrame(
                        eventTime: AnalyticsListener.EventTime,
                        output: Any,
                        renderTimeMs: Long,
                    ) {
                        decoderRecoveryPolicy.onFirstFrameRendered()
                    }

                    override fun onVideoInputFormatChanged(
                        eventTime: AnalyticsListener.EventTime,
                        format: androidx.media3.common.Format,
                        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                    ) {
                        droppedFramesWindowCount = 0
                        droppedFramesWindowStartMs = SystemClock.elapsedRealtime()
                    }

                    override fun onDroppedVideoFrames(
                        eventTime: AnalyticsListener.EventTime,
                        droppedFrames: Int,
                        elapsedMs: Long,
                    ) {
                        val nowMs = SystemClock.elapsedRealtime()
                        if (nowMs - droppedFramesWindowStartMs > 4_000L) {
                            droppedFramesWindowStartMs = nowMs
                            droppedFramesWindowCount = droppedFrames
                        } else {
                            droppedFramesWindowCount += droppedFrames
                        }
                        if (droppedFramesWindowCount >= 30) {
                            droppedFramesWindowCount = 0
                            droppedFramesWindowStartMs = nowMs
                            viewModelScope.launch(Dispatchers.Main) {
                                handleExcessiveFrameDrops()
                            }
                        }
                    }
                })
                addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            val w = videoSize.width * videoSize.pixelWidthHeightRatio
                            val h = videoSize.height.toFloat()
                            val rotated = videoSize.unappliedRotationDegrees % 180 != 0
                            val ratio = if (rotated) h / w else w / h
                            if (ratio > 0f && ratio.isFinite()) {
                                _videoAspectRatio.value = ratio
                            }
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            isFreeRunAfterEnd = false
                            val current = _uiState.value as? SyncedVideoUiState.Ready ?: return
                            if (!current.isStreamEnded) {
                                _uiState.value = current.copy(isStreamEnded = true)
                            }
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        Log.w(TAG, "Video ExoPlayer error: ${error.message}")
                        onVideoPlaybackError(error)
                    }
                })
            }
    }

    private fun refreshStreamUrlSync(failedUri: Uri): ChunkedRangeDataSource.Replacement? {
        val ready = _uiState.value as? SyncedVideoUiState.Ready ?: return null
        val videoId = ready.bundle.videoId
        val title = currentTitle ?: return null
        val artist = currentArtist ?: return null
        return runCatching {
            runBlocking(Dispatchers.IO) {
                val freshBundle = videoRepository.resolveVideo(
                    trackTitle = title,
                    trackArtist = artist,
                    genre = currentGenre,
                    expectedDurationMs = currentDurationMs,
                    selectedVideoId = videoId,
                    forceRefresh = true,
                ).getOrNull() ?: return@runBlocking null

                val targetStream = if (ready.selectedHeight != null && ready.selectedHeight > 0) {
                    freshBundle.availableStreams.firstOrNull { it.height == ready.selectedHeight }
                        ?: freshBundle.defaultStream
                } else {
                    freshBundle.defaultStream
                }
                if (targetStream.requestHeaders.isNotEmpty()) {
                    activeRequestHeaders = targetStream.requestHeaders
                }
                val resolvedHeight = if (ready.selectedHeight != null && ready.selectedHeight > 0 && targetStream.height == ready.selectedHeight) {
                    ready.selectedHeight
                } else {
                    null
                }
                viewModelScope.launch {
                    val current = _uiState.value as? SyncedVideoUiState.Ready
                    if (current != null && current.bundle.videoId == freshBundle.videoId) {
                        _uiState.value = current.copy(
                            bundle = freshBundle,
                            activeStream = targetStream,
                            selectedHeight = resolvedHeight,
                            isRefreshing = false,
                            isStreamEnded = false,
                        )
                    }
                }
                ChunkedRangeDataSource.Replacement(
                    uri = Uri.parse(targetStream.url),
                    requestHeaders = targetStream.requestHeaders,
                )
            }
        }.getOrNull()
    }

    fun setHostVisibility(visible: Boolean) {
        if (isHostVisible == visible) return
        isHostVisible = visible
        if (!visible) {
            loadJob?.cancel()
            loadJob = null
            releaseSabrOrchestrator()
            if (_playerInitialized) {
                player.pause()
                player.stop()
                player.clearMediaItems()
            }
            return
        }
        val title = currentTitle ?: return
        val artist = currentArtist ?: return
        if (_isVideoActive.value) {
            currentKey = null
            loadVideo(title, artist, currentGenre, currentDurationMs, pendingInitialPositionMs)
        }
    }

    fun setVideoActive(active: Boolean) {
        _isVideoActive.value = active
        if (!active) {
            _isFullscreen.value = false
            _isPortraitBackground.value = false
            loadJob?.cancel()
            loadJob = null
            currentKey = null
            releaseSabrOrchestrator()
            if (_playerInitialized) {
                player.pause()
                player.stop()
                player.clearMediaItems()
            }
        }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _isFullscreen.value = fullscreen
    }

    fun setPortraitBackground(enabled: Boolean) {
        _isPortraitBackground.value = enabled
    }

    fun setVideoResizeMode(mode: VideoResizeMode) {
        viewModelScope.launch {
            userPreferencesRepository.setPreferredVideoResizeMode(mode)
        }
    }

    fun cycleVideoResizeMode(): VideoResizeMode {
        val next = resizeMode.value.next()
        setVideoResizeMode(next)
        return next
    }

    fun updateBasePlaybackSpeed(speed: Float) {
        videoSpeedHold.baseSpeed = speed.coerceIn(0.25f, 3.0f)
    }

    fun updateSabrPlayhead(positionMs: Long) {
        activeSabrOrchestrator?.updatePlayhead(positionMs.coerceAtLeast(0L))
    }

    fun resyncSurfaceOutput() {
        if (!_playerInitialized) return
        if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
            val pos = (player.currentPosition - 1L).coerceAtLeast(0L)
            if (!player.isPlaying) {
                player.seekTo(pos)
            }
        }
    }

    private fun releaseSabrOrchestrator() {
        activeSabrOrchestrator?.release()
        activeSabrOrchestrator = null
    }

    fun toggleVideo() {
        setVideoActive(!_isVideoActive.value)
    }

    fun loadVideo(
        title: String,
        artist: String,
        genre: String? = null,
        durationMs: Long? = null,
        initialPositionMs: Long? = null,
    ) {
        currentTitle = title
        currentArtist = artist
        currentGenre = genre
        currentDurationMs = durationMs
        pendingInitialPositionMs = initialPositionMs

        if (!isHostVisible) return

        val selectedVideoId = videoRepository.savedVideoOverride(title, artist)
        val key = "$title|$artist|$genre|$durationMs|$selectedVideoId"
        if (currentKey == key && (_uiState.value is SyncedVideoUiState.Ready || loadJob?.isActive == true)) return

        loadJob?.cancel()
        if (currentKey != null && currentKey != key) {
            _isPortraitBackground.value = false
            _videoAspectRatio.value = 16f / 9f
            releaseSabrOrchestrator()
            if (_playerInitialized) {
                player.stop()
                player.clearMediaItems()
            }
        }
        currentKey = key
        isFreeRunAfterEnd = false
        linkRefreshesLeft = MAX_LINK_REFRESHES_PER_SONG
        decoderRecoveryPolicy.reset()
        failedStreamUrls.clear()
        resolveStream(title, artist, genre, durationMs, selectedVideoId)
    }

    private fun resolveStream(
        title: String,
        artist: String,
        genre: String?,
        durationMs: Long?,
        selectedVideoId: String?,
        ignoreAutoCache: Boolean = false,
    ) {
        loadJob = viewModelScope.launch {
            _uiState.value = SyncedVideoUiState.Loading
            if (!hasInternetConnection(appContext)) {
                _uiState.value = SyncedVideoUiState.Error(message = VIDEO_ERROR_OFFLINE)
                return@launch
            }
            val mode = userPreferencesRepository.syncedVideoRankingModeFlow.first()
            val hideStillArt = userPreferencesRepository.hideStillArtVideosFlow.first()
            videoRepository.resolveVideo(
                trackTitle = title,
                trackArtist = artist,
                genre = genre,
                expectedDurationMs = durationMs,
                selectedVideoId = selectedVideoId,
                rankingMode = mode,
                hideStillArtVideos = hideStillArt,
                ignoreAutoCache = ignoreAutoCache,
            )
                .onSuccess { bundle ->
                    val preferredHeight = userPreferencesRepository.preferredVideoQualityFlow.first()
                    val autoStream = defaultAutoStreamFor(bundle, mode)
                    val (activeStream, selectedHeight) = if (preferredHeight != null && preferredHeight > 0) {
                        val matching = bundle.availableStreams.firstOrNull { (it.height ?: 0) == preferredHeight }
                        if (matching != null) matching to preferredHeight
                        else autoStream to null
                    } else {
                        autoStream to null
                    }

                    _uiState.value = SyncedVideoUiState.Ready(
                        bundle = bundle,
                        activeStream = activeStream,
                        selectedHeight = selectedHeight,
                    )
                    val initialPos = pendingInitialPositionMs ?: 0L
                    pendingInitialPositionMs = null
                    prepareMediaItem(activeStream, initialPos)
                }
                .onFailure { error ->
                    _uiState.value = mapFetchError(error)
                }
        }
    }

    private fun defaultAutoStreamFor(
        bundle: SyncedVideoStreamBundle,
        mode: SyncedVideoRankingMode,
    ): YouTubeVideoStream = if (mode == SyncedVideoRankingMode.UHD_4K_8K) {
        selectBestUhdAutoVideoStream(bundle.availableStreams)
    } else {
        bundle.defaultStream
    }

    internal fun mapFetchError(
        error: Throwable?,
        fallbackMessage: String = "Unable to resolve video stream",
    ): SyncedVideoUiState.Error = classifyVideoFetchError(
        isOnline = hasInternetConnection(appContext),
        error = error,
        fallbackMessage = fallbackMessage,
    )

    private fun hasInternetConnection(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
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

    @OptIn(UnstableApi::class)
    private fun prepareMediaItem(stream: YouTubeVideoStream, startPositionMs: Long = 0L) {
        if (!isHostVisible) return
        if (_playerInitialized || _isVideoActive.value) {
            releaseSabrOrchestrator()
            droppedFramesWindowCount = 0
            droppedFramesWindowStartMs = SystemClock.elapsedRealtime()
            if (stream.requestHeaders.isNotEmpty()) {
                activeRequestHeaders = stream.requestHeaders
            }
            val safeStart = startPositionMs.coerceAtLeast(0L)
            val sabrInfo = stream.sabrInfo
            if (sabrInfo != null) {
                val result = SabrMediaSourceFactory.create(
                    info = sabrInfo,
                    videoId = stream.videoId,
                    durationMs = stream.durationMs ?: currentDurationMs ?: 0L,
                    startPositionMs = safeStart,
                    videoOnlyMode = true,
                    onResolveReload = { reloadToken, reloadHeight, reloadCodec, sessionCpn, reloadClient ->
                        FlowVideoExtractor.resolveSabrReload(
                            videoId = stream.videoId,
                            targetHeight = reloadHeight,
                            preferredCodec = reloadCodec,
                            reloadToken = reloadToken,
                            cpn = sessionCpn,
                            client = reloadClient,
                        )
                    },
                )
                result.orchestrator.onError = { code, message, recoverable ->
                    if (!recoverable) {
                        viewModelScope.launch(Dispatchers.Main) {
                            Log.w(TAG, "SABR error ($code): $message")
                            onVideoPlaybackError(IOException("SABR error $code: $message"))
                        }
                    }
                }
                activeSabrOrchestrator = result.orchestrator
                player.setMediaSource(result.mediaSource, safeStart)
                result.orchestrator.start()
                player.prepare()
            } else {
                val mediaItem = MediaItem.Builder().setUri(stream.url).build()
                if (safeStart > 0L) {
                    player.setMediaItem(mediaItem, safeStart)
                } else {
                    player.setMediaItem(mediaItem)
                }
                player.prepare()
            }
        }
    }

    fun selectQuality(height: Int?, persistPreference: Boolean = true) {
        if (persistPreference) {
            viewModelScope.launch {
                userPreferencesRepository.setPreferredVideoQuality(height)
            }
        }
        val current = _uiState.value as? SyncedVideoUiState.Ready ?: return
        val mode = rankingMode.value
        val autoStream = defaultAutoStreamFor(current.bundle, mode)
        val targetStream = if (height == null || height <= 0) {
            autoStream
        } else {
            current.bundle.availableStreams.firstOrNull { (it.height ?: 0) == height }
                ?: autoStream
        }
        val effectiveHeight = if (height != null && height > 0 && (targetStream.height ?: 0) == height) {
            height
        } else {
            null
        }
        switchToStream(current, targetStream, effectiveHeight)
    }

    private fun switchToStream(
        current: SyncedVideoUiState.Ready,
        targetStream: YouTubeVideoStream,
        selectedHeight: Int?,
    ) {
        _uiState.value = current.copy(
            activeStream = targetStream,
            selectedHeight = selectedHeight,
        )
        if (_playerInitialized && isHostVisible) {
            val currentPos = player.currentPosition.coerceAtLeast(0L)
            val isPlaying = player.playWhenReady
            releaseSabrOrchestrator()
            player.stop()
            player.clearMediaItems()
            prepareMediaItem(targetStream, currentPos)
            if (isPlaying) player.play()
        }
    }

    fun refreshCurrentVideoLink(
        currentPositionMs: Long? = null,
        fromErrorRecovery: Boolean = false,
        forceSabr: Boolean = false,
    ) {
        val title = currentTitle ?: return
        val artist = currentArtist ?: return
        val genre = currentGenre
        val durationMs = currentDurationMs
        val ready = _uiState.value as? SyncedVideoUiState.Ready
        val targetPos = currentPositionMs ?: if (_playerInitialized) player.currentPosition else 0L
        val wasPlaying = if (_playerInitialized) player.playWhenReady else false

        if (ready != null) {
            videoRepository.invalidate(ready.bundle.videoId)
            _uiState.value = ready.copy(isRefreshing = true)
        } else {
            _uiState.value = SyncedVideoUiState.Loading
        }

        currentKey = null
        if (!fromErrorRecovery) {
            linkRefreshesLeft = MAX_LINK_REFRESHES_PER_SONG
            decoderRecoveryPolicy.reset()
            failedStreamUrls.clear()
        }
        loadJob?.cancel()
        releaseSabrOrchestrator()
        if (_playerInitialized) {
            player.stop()
            player.clearMediaItems()
        }
        runCatching { okHttpClient.connectionPool.evictAll() }

        if (!isHostVisible) return

        loadJob = viewModelScope.launch {
            if (!hasInternetConnection(appContext)) {
                _uiState.value = SyncedVideoUiState.Error(message = VIDEO_ERROR_OFFLINE)
                return@launch
            }
            val selectedVideoId = videoRepository.savedVideoOverride(title, artist)
            val mode = userPreferencesRepository.syncedVideoRankingModeFlow.first()
            val hideStillArt = userPreferencesRepository.hideStillArtVideosFlow.first()
            videoRepository.resolveVideo(
                trackTitle = title,
                trackArtist = artist,
                genre = genre,
                expectedDurationMs = durationMs,
                selectedVideoId = selectedVideoId,
                forceRefresh = true,
                rankingMode = mode,
                hideStillArtVideos = hideStillArt,
                forceSabr = forceSabr,
            ).onSuccess { bundle ->
                val preferredHeight = userPreferencesRepository.preferredVideoQualityFlow.first()
                val autoStream = defaultAutoStreamFor(bundle, mode)
                val (activeStream, selectedHeight) = if (preferredHeight != null && preferredHeight > 0) {
                    val matching = bundle.availableStreams.firstOrNull { (it.height ?: 0) == preferredHeight }
                    if (matching != null) matching to preferredHeight
                    else autoStream to null
                } else {
                    autoStream to null
                }

                isFreeRunAfterEnd = false
                _uiState.value = SyncedVideoUiState.Ready(
                    bundle = bundle,
                    activeStream = activeStream,
                    selectedHeight = selectedHeight,
                    isRefreshing = false,
                    isStreamEnded = false,
                )

                if (isHostVisible && (_playerInitialized || _isVideoActive.value)) {
                    prepareMediaItem(activeStream, targetPos.coerceAtLeast(0L))
                    if (wasPlaying) {
                        player.play()
                    }
                }
            }.onFailure { error ->
                _uiState.value = mapFetchError(error, "Unable to refresh video stream")
            }
        }
    }

    fun restartEndedStream(currentAudioPositionMs: Long) {
        val current = _uiState.value as? SyncedVideoUiState.Ready ?: return
        val durationMs = if (_playerInitialized) {
            player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                ?: current.activeStream.durationMs
                ?: 0L
        } else {
            current.activeStream.durationMs ?: 0L
        }
        val targetPos = (currentAudioPositionMs + current.bundle.introOffsetMs).coerceAtLeast(0L)
        val startAtZero = durationMs <= 0L || targetPos >= (durationMs - 1500L)
        isFreeRunAfterEnd = startAtZero
        _uiState.value = current.copy(isStreamEnded = false)
        if (_playerInitialized) {
            player.seekTo(if (startAtZero) 0L else targetPos)
            player.playbackParameters = PlaybackParameters(1.0f)
            player.play()
        }
    }

    fun resumeFromBackwardSeek(targetVideoPosMs: Long) {
        val current = _uiState.value as? SyncedVideoUiState.Ready ?: return
        isFreeRunAfterEnd = false
        if (current.isStreamEnded) {
            _uiState.value = current.copy(isStreamEnded = false)
        }
        if (_playerInitialized) {
            player.seekTo(targetVideoPosMs.coerceAtLeast(0L))
            player.playbackParameters = PlaybackParameters(1.0f)
            player.play()
        }
    }

    fun clearFreeRunAfterEnd() {
        isFreeRunAfterEnd = false
    }

    private fun handleExcessiveFrameDrops() {
        val ready = _uiState.value as? SyncedVideoUiState.Ready ?: return
        val currentHeight = ready.activeStream.height ?: 720
        val currentFps = ready.activeStream.fps ?: 30
        val isH264 = ready.activeStream.codec.orEmpty().lowercase().startsWith("avc")
        if (currentHeight <= 480 && currentFps <= 30 && isH264) return

        val fallback = findSaferFallbackStream(ready, preferLowerQuality = currentFps > 30 || isH264)
            ?: return
        Log.w(TAG, "Auto-downgrading due to dropped frames: ${ready.activeStream.displayQuality} -> ${fallback.displayQuality}")
        failedStreamUrls.add(ready.activeStream.url)
        switchToStream(ready, fallback, fallback.height)
    }

    private fun findSaferFallbackStream(
        ready: SyncedVideoUiState.Ready,
        preferLowerQuality: Boolean = false,
    ): YouTubeVideoStream? {
        val currentHeight = ready.activeStream.height ?: 720
        val candidates = ready.bundle.availableStreams
            .filter { it.url != ready.activeStream.url && it.url !in failedStreamUrls }
        if (candidates.isEmpty()) return null

        val h264SameOrLower = candidates
            .filter { it.codec.orEmpty().lowercase().startsWith("avc") && (it.height ?: 0) <= currentHeight && (it.fps ?: 30) <= 30 }
            .maxByOrNull { it.height ?: 0 }
        if (!preferLowerQuality && h264SameOrLower != null) return h264SameOrLower

        val smoothLower = candidates
            .filter { (it.height ?: 0) < currentHeight && (it.fps ?: 30) <= 30 }
            .maxWithOrNull(compareBy<YouTubeVideoStream> { it.height ?: 0 }.thenBy { if (it.codec.orEmpty().startsWith("avc")) 1 else 0 })
        return smoothLower ?: h264SameOrLower ?: candidates.minByOrNull { it.height ?: Int.MAX_VALUE }
    }

    fun onVideoPlaybackError(error: Throwable? = null) {
        val ready = _uiState.value as? SyncedVideoUiState.Ready ?: return
        val playbackError = error as? PlaybackException
        val httpCode = extractHttpStatusCode(error)
        if (httpCode == 403 || httpCode == 410) {
            ClientGateTracker.reportDenied(ready.activeStream.url, ready.bundle.clientName)
        }

        if (playbackError != null) {
            val code = playbackError.errorCode
            if ((code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) &&
                decoderRecoveryPolicy.onDecoderError(code, formatHandled = true) ==
                VideoDecoderRecoveryPolicy.Decision.REPREPARE &&
                _playerInitialized
            ) {
                val pos = (player.currentPosition - 1L).coerceAtLeast(0L)
                val wasPlaying = player.playWhenReady
                player.seekTo(pos)
                player.prepare()
                if (wasPlaying) player.play()
                return
            }

            val isDecoderOrFormatError = code == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
            if (isDecoderOrFormatError) {
                failedStreamUrls.add(ready.activeStream.url)
                findSaferFallbackStream(ready)?.let { safer ->
                    switchToStream(ready, safer, selectedHeight = null)
                    return
                }
            }
        }

        if (shouldFallbackToAutoStreamOnError(ready) && ready.bundle.defaultStream.url !in failedStreamUrls) {
            failedStreamUrls.add(ready.activeStream.url)
            selectQuality(null, persistPreference = false)
            return
        }
        if (linkRefreshesLeft > 0) {
            linkRefreshesLeft--
            val escalateToSabr = (httpCode == 403 || httpCode == 410) && !ready.activeStream.isSabr
            refreshCurrentVideoLink(fromErrorRecovery = true, forceSabr = escalateToSabr)
        } else {
            _uiState.value = if (!hasInternetConnection(appContext)) {
                SyncedVideoUiState.Error(VIDEO_ERROR_OFFLINE)
            } else {
                mapFetchError(error, "Video stream unavailable")
            }
        }
    }

    private fun extractHttpStatusCode(error: Throwable?): Int {
        var current = error
        while (current != null) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                return current.responseCode
            }
            current = current.cause
        }
        return 0
    }

    internal companion object {
        internal fun shouldFallbackToAutoStreamOnError(ready: SyncedVideoUiState.Ready): Boolean =
            ready.selectedHeight != null && ready.bundle.defaultStream.url != ready.activeStream.url
    }

    fun setRankingMode(mode: SyncedVideoRankingMode) {
        viewModelScope.launch {
            userPreferencesRepository.setSyncedVideoRankingMode(mode)
            reapplyRankingIfOpenOrAuto()
        }
    }

    fun setHideStillArtVideos(hide: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setHideStillArtVideos(hide)
            reapplyRankingIfOpenOrAuto()
        }
    }

    private suspend fun reapplyRankingIfOpenOrAuto() {
        val pickerReq = videoPickerRequest
        if (pickerReq != null && _videoPickerState.value != VideoPickerUiState.Hidden) {
            openVideoPicker(pickerReq.title, pickerReq.artist, pickerReq.genre, pickerReq.durationMs)
        }
        val title = currentTitle ?: return
        val artist = currentArtist ?: return
        val saved = videoRepository.getSavedVideoEntity(title, artist)
        if (saved?.isManualOverride != true && _isVideoActive.value && isHostVisible) {
            currentKey = null
            resolveStream(
                title = title,
                artist = artist,
                genre = currentGenre,
                durationMs = currentDurationMs,
                selectedVideoId = null,
                ignoreAutoCache = true,
            )
        }
    }

    fun openVideoPicker(title: String, artist: String, genre: String? = null, durationMs: Long? = null) {
        videoSearchJob?.cancel()
        val request = VideoPickerRequest(title, artist, genre, durationMs)
        videoPickerRequest = request
        val defaultQuery = videoRepository.fallbackVideoSearchQuery(title, artist, genre, rankingMode.value)
        _currentSearchQuery.value = defaultQuery
        _videoPickerState.value = VideoPickerUiState.Loading

        videoSearchJob = viewModelScope.launch {
            val mode = userPreferencesRepository.syncedVideoRankingModeFlow.first()
            val hideStillArt = userPreferencesRepository.hideStillArtVideosFlow.first()
            val candidates = runCatching {
                videoRepository.searchVideoCandidates(
                    trackTitle = title,
                    trackArtist = artist,
                    genre = genre,
                    expectedDurationMs = durationMs,
                    rankingMode = mode,
                    hideStillArtVideos = hideStillArt,
                )
            }.getOrElse { error ->
                if (videoPickerRequest == request) {
                    _videoPickerState.value = VideoPickerUiState.Error(error.message ?: "Could not search videos")
                }
                return@launch
            }
            if (videoPickerRequest != request) return@launch
            val (pinnedList, savedId) = pinSavedCandidateFirst(title, artist, candidates)
            _videoPickerState.value = VideoPickerUiState.Results(
                candidates = pinnedList,
                savedVideoId = savedId,
            )
        }
    }

    fun searchCustomQuery(query: String) {
        videoSearchJob?.cancel()
        val request = videoPickerRequest ?: return
        _currentSearchQuery.value = query
        _videoPickerState.value = VideoPickerUiState.Loading

        videoSearchJob = viewModelScope.launch {
            val mode = userPreferencesRepository.syncedVideoRankingModeFlow.first()
            val hideStillArt = userPreferencesRepository.hideStillArtVideosFlow.first()
            val candidates = runCatching {
                videoRepository.searchByCustomQuery(
                    query = query,
                    expectedDurationMs = request.durationMs,
                    wantedTitle = request.title,
                    wantedArtist = request.artist,
                    rankingMode = mode,
                    hideStillArtVideos = hideStillArt,
                )
            }.getOrElse { error ->
                if (videoPickerRequest == request) {
                    _videoPickerState.value = VideoPickerUiState.Error(error.message ?: "Search failed")
                }
                return@launch
            }
            if (videoPickerRequest != request) return@launch
            val (pinnedList, savedId) = pinSavedCandidateFirst(request.title, request.artist, candidates)
            _videoPickerState.value = VideoPickerUiState.Results(
                candidates = pinnedList,
                savedVideoId = savedId,
            )
        }
    }

    private suspend fun pinSavedCandidateFirst(
        title: String,
        artist: String,
        candidates: List<VideoSearchCandidate>,
    ): Pair<List<VideoSearchCandidate>, String?> {
        val savedEntity = videoRepository.getSavedVideoEntity(title, artist)
        val savedId = savedEntity?.videoId ?: videoRepository.savedVideoOverride(title, artist)
        if (savedId.isNullOrBlank()) return candidates to null

        val existing = candidates.firstOrNull { it.videoId == savedId }
        val ordered = if (existing != null) {
            listOf(existing) + candidates.filterNot { it.videoId == savedId }
        } else {
            val pinned = VideoSearchCandidate(
                videoId = savedId,
                title = savedEntity?.videoTitle?.takeIf { it.isNotBlank() } ?: "Saved video ($savedId)",
                channel = savedEntity?.videoChannel?.takeIf { it.isNotBlank() } ?: artist,
                durationSeconds = savedEntity?.durationSeconds,
                matchScore = Int.MAX_VALUE,
                thumbnailUrl = "https://i.ytimg.com/vi/$savedId/hqdefault.jpg",
            )
            listOf(pinned) + candidates
        }
        return ordered to savedId
    }

    fun dismissVideoPicker() {
        videoSearchJob?.cancel()
        videoSearchJob = null
        _videoPickerState.value = VideoPickerUiState.Hidden
        videoPickerRequest = null
    }

    fun selectVideo(candidate: VideoSearchCandidate) {
        val request = videoPickerRequest ?: return
        dismissVideoPicker()
        viewModelScope.launch {
            videoRepository.saveVideoOverrideAndWait(
                title = request.title,
                artist = request.artist,
                videoId = candidate.videoId,
                videoTitle = candidate.title,
                videoChannel = candidate.channel,
                durationSeconds = candidate.durationSeconds,
            )
            currentKey = null
            loadVideo(request.title, request.artist, request.genre, request.durationMs, pendingInitialPositionMs)
        }
    }

    fun selectVideoUrl(input: String): Boolean {
        val videoId = extractYoutubeVideoId(input) ?: return false
        val request = videoPickerRequest ?: return false
        dismissVideoPicker()
        viewModelScope.launch {
            videoRepository.saveVideoOverrideAndWait(request.title, request.artist, videoId)
            currentKey = null
            loadVideo(request.title, request.artist, request.genre, request.durationMs, pendingInitialPositionMs)
        }
        return true
    }

    fun clearVideoOverride() {
        val request = videoPickerRequest ?: return
        dismissVideoPicker()
        viewModelScope.launch {
            videoRepository.clearVideoOverrideAndWait(request.title, request.artist)
            currentKey = null
            loadVideo(request.title, request.artist, request.genre, request.durationMs, pendingInitialPositionMs)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCleared() {
        super.onCleared()
        releaseSabrOrchestrator()
        if (_playerInitialized) {
            player.release()
        }
    }
}
