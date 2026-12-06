package com.drliki.MusicLi.presentation.viewmodel

import android.content.Context
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.service.player.CastPlayer
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Cast/Chromecast session, routes, and remote playback state.
 * Zero background route discovery runs until the output picker opens or a Cast session is active.
 */
@Singleton
class CastStateHolder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val tag = "CastStateHolder"

    val sessionManager: SessionManager? by lazy {
        try {
            CastContext.getSharedInstance(context).sessionManager
        } catch (e: Exception) {
            Timber.tag(tag).e(e, "Failed to get CastContext sharedInstance")
            null
        }
    }

    private val _castSession = MutableStateFlow<CastSession?>(null)
    val castSession: StateFlow<CastSession?> = _castSession.asStateFlow()

    private var _castPlayer: CastPlayer? = null
    val castPlayer: CastPlayer? get() = _castPlayer

    private val _isRemotePlaybackActive = MutableStateFlow(false)
    val isRemotePlaybackActive: StateFlow<Boolean> = _isRemotePlaybackActive.asStateFlow()

    private val _isCastConnecting = MutableStateFlow(false)
    val isCastConnecting: StateFlow<Boolean> = _isCastConnecting.asStateFlow()

    private val _remotePosition = MutableStateFlow(0L)
    val remotePosition: StateFlow<Long> = _remotePosition.asStateFlow()

    private var _pendingCastRouteId: String? = null
    val pendingCastRouteId: String? get() = _pendingCastRouteId

    var lastRemoteMediaStatus: MediaStatus? = null
        private set
    var lastRemoteQueue: List<Song> = emptyList()
        private set
    var lastRemoteSongId: String? = null
        private set
    var lastRemoteStreamPosition: Long = 0L
        private set
    var lastRemoteRepeatMode: Int = androidx.media3.common.Player.REPEAT_MODE_OFF
        private set
    var lastRemoteItemId: Int? = null
        private set

    var pendingRemoteSongId: String? = null
        private set
    var pendingRemoteSongMarkedAt: Long = 0L
        private set

    private val _isRemotelySeeking = MutableStateFlow(false)
    val isRemotelySeeking: StateFlow<Boolean> = _isRemotelySeeking.asStateFlow()

    private val castControlCategory = CastMediaControlIntent.categoryForCast(
        CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
    )

    fun MediaRouter.RouteInfo.isCastRoute(): Boolean {
        return supportsControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK) ||
            supportsControlCategory(castControlCategory)
    }

    fun buildCastRouteSelector(): MediaRouteSelector {
        return MediaRouteSelector.Builder()
            .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
            .addControlCategory(castControlCategory)
            .build()
    }

    fun setCastSession(session: CastSession?) {
        _castSession.value = session
    }

    fun setCastPlayer(player: CastPlayer?) {
        if (_castPlayer === player) return
        _castPlayer?.release()
        _castPlayer = player
    }

    fun setRemotePlaybackActive(active: Boolean) {
        _isRemotePlaybackActive.value = active
    }

    fun setCastConnecting(connecting: Boolean) {
        _isCastConnecting.value = connecting
    }

    fun setRemotePosition(position: Long) {
        _remotePosition.value = position
    }

    fun setPendingCastRouteId(routeId: String?) {
        _pendingCastRouteId = routeId
    }

    fun setRemotelySeeking(seeking: Boolean) {
        _isRemotelySeeking.value = seeking
    }

    fun updateLastRemoteState(
        mediaStatus: MediaStatus? = null,
        queue: List<Song>? = null,
        songId: String? = null,
        streamPosition: Long? = null,
        repeatMode: Int? = null,
        itemId: Int? = null
    ) {
        mediaStatus?.let { lastRemoteMediaStatus = it }
        queue?.let { lastRemoteQueue = it }
        songId?.let { lastRemoteSongId = it }
        streamPosition?.let { lastRemoteStreamPosition = it }
        repeatMode?.let { lastRemoteRepeatMode = it }
        itemId?.let { lastRemoteItemId = it }
    }

    fun setPendingRemoteSong(songId: String?, markedAt: Long = System.currentTimeMillis()) {
        pendingRemoteSongId = songId
        pendingRemoteSongMarkedAt = markedAt
    }

    fun clearRemoteState() {
        _castSession.value = null
        _castPlayer?.release()
        _castPlayer = null
        _isRemotePlaybackActive.value = false
        _isCastConnecting.value = false
        _pendingCastRouteId = null
        lastRemoteMediaStatus = null
        lastRemoteQueue = emptyList()
        lastRemoteSongId = null
        lastRemoteStreamPosition = 0L
        lastRemoteItemId = null
        pendingRemoteSongId = null
    }

    private var routerInstance: MediaRouter? = null
    private fun getOrCreateRouter(): MediaRouter? {
        return routerInstance ?: runCatching {
            MediaRouter.getInstance(context).also { routerInstance = it }
        }.getOrNull()
    }

    private val mediaRouterCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }

        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }

        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }

        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            updateRoutes()
            syncSelectedRouteFromRouter(router)
        }

        override fun onRouteVolumeChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            if (route.id == _selectedRoute.value?.id) {
                _routeVolume.value = route.volume
            }
        }
    }

    private val _castRoutes = MutableStateFlow<List<MediaRouter.RouteInfo>>(emptyList())
    val castRoutes: StateFlow<List<MediaRouter.RouteInfo>> = _castRoutes.asStateFlow()

    private val _selectedRoute = MutableStateFlow<MediaRouter.RouteInfo?>(null)
    val selectedRoute: StateFlow<MediaRouter.RouteInfo?> = _selectedRoute.asStateFlow()

    private val _routeVolume = MutableStateFlow(0)
    val routeVolume: StateFlow<Int> = _routeVolume.asStateFlow()

    private val _isRefreshingRoutes = MutableStateFlow(false)
    val isRefreshingRoutes: StateFlow<Boolean> = _isRefreshingRoutes.asStateFlow()

    private var refreshRoutesJob: Job? = null

    fun refreshRoutes(scope: CoroutineScope) {
        val router = getOrCreateRouter() ?: return
        refreshRoutesJob?.cancel()
        refreshRoutesJob = scope.launch {
            _isRefreshingRoutes.value = true
            runCatching { router.removeCallback(mediaRouterCallback) }
            val selector = buildCastRouteSelector()
            runCatching {
                router.addCallback(
                    selector,
                    mediaRouterCallback,
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
                )
            }
            updateRoutes()
            syncSelectedRouteFromRouter(router)

            delay(1800)

            runCatching { router.removeCallback(mediaRouterCallback) }
            runCatching {
                router.addCallback(selector, mediaRouterCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
            }
            updateRoutes()
            syncSelectedRouteFromRouter(router)
            _isRefreshingRoutes.value = false
        }
    }

    fun startDiscovery() {
        val router = getOrCreateRouter() ?: return
        val selector = buildCastRouteSelector()
        runCatching {
            router.removeCallback(mediaRouterCallback)
            router.addCallback(selector, mediaRouterCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        }
        updateRoutes()
        syncSelectedRouteFromRouter(router)
    }

    fun stopDiscovery() {
        refreshRoutesJob?.cancel()
        refreshRoutesJob = null
        _isRefreshingRoutes.value = false
        routerInstance?.let { router ->
            runCatching { router.removeCallback(mediaRouterCallback) }
        }
    }

    private fun updateRoutes() {
        val router = routerInstance ?: return
        _castRoutes.value = router.routes.filter { it.isCastRoute() }.distinctBy { it.id }
    }

    private fun syncSelectedRouteFromRouter(router: MediaRouter) {
        val selected = router.selectedRoute
        _selectedRoute.value = selected
        _routeVolume.value = selected.volume
    }

    fun selectRoute(route: MediaRouter.RouteInfo) {
        getOrCreateRouter()?.selectRoute(route)
    }

    fun setRouteVolume(volume: Int) {
        _routeVolume.value = volume
        _selectedRoute.value?.requestSetVolume(volume)
    }

    fun disconnect() {
        val router = getOrCreateRouter() ?: return
        router.selectRoute(router.defaultRoute)
        syncSelectedRouteFromRouter(router)
        updateRoutes()
    }

    fun onCleared() {
        stopDiscovery()
    }
}
