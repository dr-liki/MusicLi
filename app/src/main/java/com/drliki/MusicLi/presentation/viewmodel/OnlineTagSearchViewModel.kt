package com.drliki.MusicLi.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.data.media.CoverArtUpdate
import com.drliki.MusicLi.data.metadata.OnlineTagCandidate
import com.drliki.MusicLi.data.metadata.OnlineTagMatcher
import com.drliki.MusicLi.data.metadata.OnlineTagProvider
import com.drliki.MusicLi.data.metadata.OnlineTagSearchRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class OnlineTagSearchViewModel @Inject constructor(
    private val repository: OnlineTagSearchRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    data class UiState(
        val isLoading: Boolean = false,
        val isFetchingCover: Boolean = false,
        val query: String = "",
        val selectedProvider: OnlineTagProvider? = null,
        val allCandidates: List<OnlineTagCandidate> = emptyList(),
        val providerErrors: Map<OnlineTagProvider, String> = emptyMap(),
        val errorMessage: String? = null,
        val hasSearched: Boolean = false,
    ) {
        val visibleCandidates: List<OnlineTagCandidate>
            get() = if (selectedProvider == null) {
                allCandidates
            } else {
                allCandidates.filter { it.provider == selectedProvider }
            }

        val countsByProvider: Map<OnlineTagProvider, Int>
            get() = allCandidates.groupingBy { it.provider }.eachCount()
    }

    val onlineTagSearchEnabled: StateFlow<Boolean> = userPreferencesRepository.onlineTagSearchEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val languageAsGenreEnabled: StateFlow<Boolean> = userPreferencesRepository.onlineTagLanguageAsGenreFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var coverFetchJob: Job? = null

    fun setLanguageAsGenre(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setOnlineTagLanguageAsGenre(enabled)
        }
    }

    fun selectProvider(provider: OnlineTagProvider?) {
        _uiState.update { it.copy(selectedProvider = provider) }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun reset() {
        searchJob?.cancel()
        coverFetchJob?.cancel()
        _uiState.value = UiState()
    }

    fun search(
        query: String,
        expectedTitle: String,
        expectedArtist: String,
        expectedAlbum: String?,
        expectedDurationMs: Long?,
    ) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                query = cleanQuery,
                isLoading = true,
                errorMessage = null,
                hasSearched = true,
            )
        }
        searchJob = viewModelScope.launch {
            val result = repository.search(
                query = cleanQuery,
                expectedTitle = expectedTitle,
                expectedArtist = expectedArtist,
                expectedAlbum = expectedAlbum,
                expectedDurationMs = expectedDurationMs,
                selectedProvider = null,
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    allCandidates = result.candidates,
                    providerErrors = result.providerErrors,
                    errorMessage = if (result.candidates.isEmpty() && result.providerErrors.isNotEmpty()) {
                        result.providerErrors.values.first()
                    } else {
                        null
                    },
                )
            }
        }
    }

    fun resolveEffectiveGenre(candidate: OnlineTagCandidate): String =
        OnlineTagMatcher.resolveEffectiveGenre(
            candidate = candidate,
            allCandidates = _uiState.value.allCandidates,
            languageAsGenre = languageAsGenreEnabled.value,
        )

    fun fetchCoverArt(
        candidate: OnlineTagCandidate,
        onComplete: (CoverArtUpdate?) -> Unit,
    ) {
        if (candidate.artworkUrl.isNullOrBlank() && candidate.artworkFallbackUrl.isNullOrBlank() && candidate.previewThumbUrl.isNullOrBlank()) {
            onComplete(null)
            return
        }
        coverFetchJob?.cancel()
        _uiState.update { it.copy(isFetchingCover = true) }
        coverFetchJob = viewModelScope.launch {
            val update = runCatching { repository.fetchCoverArt(candidate) }.getOrNull()
            _uiState.update { it.copy(isFetchingCover = false) }
            onComplete(update)
        }
    }

    fun fetchCoverArtByUrls(
        urls: List<String>,
        onComplete: (CoverArtUpdate?) -> Unit,
    ) {
        if (urls.all { it.isBlank() }) {
            onComplete(null)
            return
        }
        coverFetchJob?.cancel()
        _uiState.update { it.copy(isFetchingCover = true) }
        coverFetchJob = viewModelScope.launch {
            val update = runCatching { repository.fetchArtworkFromUrls(urls) }.getOrNull()
            _uiState.update { it.copy(isFetchingCover = false) }
            onComplete(update)
        }
    }
}
