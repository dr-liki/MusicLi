package com.drliki.MusicLi.presentation.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class YearDetailUiState(
    val year: Int = 0,
    val songs: List<Song> = emptyList(),
    val albumSections: List<ArtistAlbumSection> = emptyList(),
    val artworkUris: List<String> = emptyList(),
    val albumsCollapsedByDefault: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class YearDetailViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    val themeStateHolder: ThemeStateHolder,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(YearDetailUiState())
    val uiState: StateFlow<YearDetailUiState> = _uiState.asStateFlow()

    private val _yearColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val yearColorScheme: StateFlow<ColorSchemePair?> = _yearColorScheme.asStateFlow()

    private val _albumExpansionOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val albumExpansionOverrides: StateFlow<Map<String, Boolean>> = _albumExpansionOverrides.asStateFlow()

    private var currentLoadJob: Job? = null

    init {
        savedStateHandle.getStateFlow<Int?>("year", null)
            .onEach { yearArg ->
                if (yearArg != null) {
                    loadYearData(yearArg)
                } else {
                    _uiState.update {
                        it.copy(
                            error = context.getString(R.string.year_detail_error_invalid),
                            isLoading = false
                        )
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    private fun loadYearData(year: Int) {
        currentLoadJob?.cancel()
        currentLoadJob = viewModelScope.launch {
            _uiState.update { it.copy(year = year, isLoading = true, error = null) }
            val albumsCollapsedByDefault = userPreferencesRepository.artistAlbumsCollapsedByDefaultFlow.first()

            combine(
                musicRepository.getSongsForYear(year),
                userPreferencesRepository.groupLocalAlbumsByTitleFlow
            ) { songs, groupLocalAlbumsByTitle ->
                songs to groupLocalAlbumsByTitle
            }
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            error = e.localizedMessage ?: context.getString(R.string.year_detail_error_invalid),
                            isLoading = false
                        )
                    }
                }
                .collect { (songs, groupLocalAlbumsByTitle) ->
                    val albumSections = buildAlbumSections(songs, groupLocalAlbumsByTitle)
                    val orderedSongs = albumSections.flatMap { it.songs }
                    val artworkUris = albumSections
                        .mapNotNull { it.albumArtUriString?.takeIf(String::isNotBlank) }
                        .distinct()
                        .take(9)

                    val primaryArt = artworkUris.firstOrNull()
                    if (!primaryArt.isNullOrBlank()) {
                        _yearColorScheme.value = runCatching {
                            themeStateHolder.getOrGenerateColorScheme(primaryArt)
                        }.getOrNull()
                    } else {
                        _yearColorScheme.value = null
                    }

                    _uiState.update {
                        it.copy(
                            year = year,
                            songs = orderedSongs,
                            albumSections = albumSections,
                            artworkUris = artworkUris,
                            albumsCollapsedByDefault = albumsCollapsedByDefault,
                            isLoading = false,
                            error = null
                        )
                    }
                    pruneAlbumExpansionOverrides(albumSections)
                }
        }
    }

    fun setAlbumSectionExpanded(sectionKey: String, expanded: Boolean) {
        _albumExpansionOverrides.update { it + (sectionKey to expanded) }
    }

    fun setAllAlbumSectionsExpanded(expanded: Boolean) {
        _albumExpansionOverrides.value = _uiState.value.albumSections
            .filter { it.songs.isNotEmpty() }
            .associate { it.collapseKey() to expanded }
    }

    fun removeSongFromAlbumSection(songId: String) {
        val updatedState = _uiState.updateAndGet { currentState ->
            val updatedSections = currentState.albumSections.map { section ->
                section.copy(songs = section.songs.filterNot { it.id == songId })
            }.filter { it.songs.isNotEmpty() }
            currentState.copy(
                albumSections = updatedSections,
                songs = currentState.songs.filterNot { it.id == songId }
            )
        }
        pruneAlbumExpansionOverrides(updatedState.albumSections)
    }

    private fun pruneAlbumExpansionOverrides(sections: List<ArtistAlbumSection>) {
        val validKeys = sections.mapTo(HashSet()) { it.collapseKey() }
        _albumExpansionOverrides.update { overrides -> overrides.filterKeys { it in validKeys } }
    }
}
