package com.drliki.MusicLi.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.mediarouter.media.MediaRouter
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AudioOutputViewModel @Inject constructor(
    private val audioOutputStateHolder: AudioOutputStateHolder,
    private val castStateHolder: CastStateHolder,
    private val castRouteStateHolder: CastRouteStateHolder,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val outputs: StateFlow<List<AudioOutputDevice>> = audioOutputStateHolder.outputs
    val hasBluetoothPermission: StateFlow<Boolean> = audioOutputStateHolder.hasBluetoothPermission
    val isBluetoothEnabled: StateFlow<Boolean> = audioOutputStateHolder.isBluetoothEnabled
    val pairedBluetoothDevices: StateFlow<List<PairedBluetoothAudioDevice>> =
        audioOutputStateHolder.pairedBluetoothDevices
    val deviceVolume: StateFlow<Float> = audioOutputStateHolder.deviceVolume

    val chromecastEnabled: StateFlow<Boolean> = userPreferencesRepository.chromecastEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val castRoutes: StateFlow<List<MediaRouter.RouteInfo>> = castStateHolder.castRoutes
    val selectedCastRoute: StateFlow<MediaRouter.RouteInfo?> = castStateHolder.selectedRoute
    val isRemotePlaybackActive: StateFlow<Boolean> = castStateHolder.isRemotePlaybackActive
    val isCastConnecting: StateFlow<Boolean> = castStateHolder.isCastConnecting
    val isRefreshingCastRoutes: StateFlow<Boolean> = castStateHolder.isRefreshingRoutes
    val castVolume: StateFlow<Int> = castStateHolder.routeVolume

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    fun setPickerActive(active: Boolean) {
        if (active) {
            audioOutputStateHolder.start()
            if (chromecastEnabled.value) {
                castRouteStateHolder.refreshCastRoutes(viewModelScope)
            }
        } else {
            audioOutputStateHolder.stop()
            if (!isRemotePlaybackActive.value && !isCastConnecting.value) {
                castStateHolder.stopDiscovery()
            }
        }
    }

    fun refreshOutputs() {
        audioOutputStateHolder.refresh()
    }

    fun selectOutput(deviceId: Int) {
        if (castStateHolder.isRemotePlaybackActive.value || castStateHolder.castSession.value != null) {
            castRouteStateHolder.disconnect()
        }
        audioOutputStateHolder.select(deviceId)
    }

    fun refreshCastRoutes() {
        if (chromecastEnabled.value) {
            castRouteStateHolder.refreshCastRoutes(viewModelScope)
        }
    }

    fun selectCastRoute(route: MediaRouter.RouteInfo) {
        if (!chromecastEnabled.value) return
        castRouteStateHolder.selectRoute(route) { message ->
            viewModelScope.launch { _toastMessages.emit(message) }
        }
    }

    fun disconnectCast() {
        castRouteStateHolder.disconnect(resetConnecting = true)
    }

    fun setCastVolume(volume: Int) {
        castRouteStateHolder.setRouteVolume(volume)
    }

    fun setDeviceVolume(percent: Float) {
        audioOutputStateHolder.setDeviceVolume(percent)
    }
}
