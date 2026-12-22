package com.drliki.MusicLi.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.data.canvas.CanvasArtwork
import com.drliki.MusicLi.data.canvas.CanvasCache
import com.drliki.MusicLi.data.canvas.CanvasRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class CanvasArtworkViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val canvasRepository: CanvasRepository,
    userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val animatedArtworkEnabled: StateFlow<Boolean> = userPreferencesRepository.animatedArtworkEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val cellularAllowed: StateFlow<Boolean> = userPreferencesRepository.animatedArtworkCellularAllowedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val fluidArtworkBackgroundEnabled: StateFlow<Boolean> =
        userPreferencesRepository.fluidArtworkBackgroundEnabledFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _currentCanvas = MutableStateFlow<CanvasArtwork?>(null)
    val currentCanvas: StateFlow<CanvasArtwork?> = _currentCanvas.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private var lookupJob: Job? = null
    private var activeLookupKey: String? = null

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheSizeBytes.value = withContext(Dispatchers.IO) {
                CanvasCache.cacheSizeBytes(context)
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                canvasRepository.clearMemoryCache()
                CanvasCache.clearCache(context)
            }
            _currentCanvas.value = null
            activeLookupKey = null
            _cacheSizeBytes.value = 0L
        }
    }

    fun resolveForTrack(
        trackId: String?,
        title: String,
        artist: String,
        album: String?,
        enabled: Boolean,
        allowCellular: Boolean,
    ) {
        if (!enabled || title.isBlank() || artist.isBlank()) {
            lookupJob?.cancel()
            activeLookupKey = null
            _currentCanvas.value = null
            return
        }

        val lookupKey = "${trackId.orEmpty()}|$title|$artist|$allowCellular"
        if (lookupKey == activeLookupKey) return

        lookupJob?.cancel()
        activeLookupKey = lookupKey
        _currentCanvas.value = null

        lookupJob = viewModelScope.launch {
            val found = canvasRepository.canvasFor(
                title = title,
                artist = artist,
                album = album,
                trackId = trackId,
                cellularAllowed = allowCellular,
            )
            if (activeLookupKey == lookupKey) {
                _currentCanvas.value = found
            }
        }
    }
}
