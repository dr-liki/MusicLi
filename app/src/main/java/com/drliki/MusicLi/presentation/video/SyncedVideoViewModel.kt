package com.drliki.MusicLi.presentation.video

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.drliki.MusicLi.data.preferences.SyncedVideoRankingMode
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.video.ANDROID_VR_USER_AGENT
import com.drliki.MusicLi.data.video.ChunkedRangeDataSource
import com.drliki.MusicLi.data.video.SyncedVideoRepository
import com.drliki.MusicLi.data.video.SyncedVideoStreamBundle
import com.drliki.MusicLi.data.video.VideoSearchCandidate
import com.drliki.MusicLi.data.video.YOUTUBE_ORIGIN
import com.drliki.MusicLi.data.video.YouTubeRateLimitedException
import com.drliki.MusicLi.data.video.YouTubeVideoStream
import com.drliki.MusicLi.data.video.extractYoutubeVideoId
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

    private var currentKey: String? = null
    private var loadJob: Job? = null
    private var videoSearchJob: Job? = null
    private var linkRefreshesLeft = 0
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
                chunkSize = 2 * 1024 * 1024L,
                refresher = { failedUri -> refreshStreamUrlSync(failedUri) },
            )
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 2_000, 4_000)
            .build()

        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(chunkedFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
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
            if (_playerInitialized) {
                player.stop()
                player.clearMediaItems()
            }
        }
        currentKey = key
        isFreeRunAfterEnd = false
        linkRefreshesLeft = MAX_LINK_REFRESHES_PER_SONG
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

    private fun prepareMediaItem(stream: YouTubeVideoStream, startPositionMs: Long = 0L) {
        if (!isHostVisible) return
        if (_playerInitialized || _isVideoActive.value) {
            if (stream.requestHeaders.isNotEmpty()) {
                activeRequestHeaders = stream.requestHeaders
            }
            val mediaItem = MediaItem.Builder().setUri(stream.url).build()
            if (startPositionMs > 0L) {
                player.setMediaItem(mediaItem, startPositionMs)
            } else {
                player.setMediaItem(mediaItem)
            }
            player.prepare()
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
        if (targetStream.requestHeaders.isNotEmpty()) {
            activeRequestHeaders = targetStream.requestHeaders
        }
        _uiState.value = current.copy(
            activeStream = targetStream,
            selectedHeight = effectiveHeight,
        )
        if (_playerInitialized && isHostVisible) {
            val currentPos = player.currentPosition
            val isPlaying = player.playWhenReady
            val mediaItem = MediaItem.Builder().setUri(targetStream.url).build()
            player.stop()
            player.clearMediaItems()
            player.setMediaItem(mediaItem, currentPos.coerceAtLeast(0L))
            player.prepare()
            if (isPlaying) player.play()
        }
    }

    fun refreshCurrentVideoLink(
        currentPositionMs: Long? = null,
        fromErrorRecovery: Boolean = false,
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
        }
        loadJob?.cancel()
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
                    if (activeStream.requestHeaders.isNotEmpty()) {
                        activeRequestHeaders = activeStream.requestHeaders
                    }
                    val mediaItem = MediaItem.Builder().setUri(activeStream.url).build()
                    player.setMediaItem(mediaItem, targetPos.coerceAtLeast(0L))
                    player.prepare()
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

    fun onVideoPlaybackError(error: Throwable? = null) {
        val ready = _uiState.value as? SyncedVideoUiState.Ready ?: return
        if (shouldFallbackToAutoStreamOnError(ready)) {
            // Fall back to Auto for this song only without overwriting the saved default preference
            selectQuality(null, persistPreference = false)
            return
        }
        if (linkRefreshesLeft > 0) {
            linkRefreshesLeft--
            refreshCurrentVideoLink(fromErrorRecovery = true)
        } else {
            _uiState.value = if (!hasInternetConnection(appContext)) {
                SyncedVideoUiState.Error(VIDEO_ERROR_OFFLINE)
            } else {
                mapFetchError(error, "Video stream unavailable")
            }
        }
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
        if (_playerInitialized) {
            player.release()
        }
    }
}
