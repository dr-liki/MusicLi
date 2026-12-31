package com.drliki.MusicLi.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.data.explore.ExploreAlbum
import com.drliki.MusicLi.data.explore.ExploreArtist
import com.drliki.MusicLi.data.explore.ExploreConnectionDiagnostics
import com.drliki.MusicLi.data.explore.ExploreConnectionTestResult
import com.drliki.MusicLi.data.explore.ExploreDownloadItem
import com.drliki.MusicLi.data.explore.ExploreDownloadStatus
import com.drliki.MusicLi.data.explore.ExploreHomeFeed
import com.drliki.MusicLi.data.explore.ExplorePlaylist
import com.drliki.MusicLi.data.explore.ExploreRecommendationEngine
import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.ExploreSearchResults
import com.drliki.MusicLi.data.explore.ExploreSearchSection
import com.drliki.MusicLi.data.explore.ExploreSearchSuggestion
import com.drliki.MusicLi.data.explore.ExploreSong
import com.drliki.MusicLi.data.explore.ExploreTrackDownloader
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

enum class ExploreFilterTab(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
    ARTISTS("Artists"),
}

sealed interface ExploreDetailState {
    data object Hidden : ExploreDetailState
    data class Loading(val title: String) : ExploreDetailState
    data class AlbumDetail(val album: ExploreAlbum) : ExploreDetailState
    data class PlaylistDetail(val playlist: ExplorePlaylist) : ExploreDetailState
    data class ArtistDetail(val artist: ExploreArtist) : ExploreDetailState
    data class Error(val title: String, val message: String) : ExploreDetailState
}

enum class ExploreSeeAllKind {
    SONGS,
    ALBUMS,
    PLAYLISTS,
    ARTISTS,
    MOOD,
}

data class ExploreSeeAllState(
    val title: String = "",
    val subtitle: String = "",
    val kind: ExploreSeeAllKind = ExploreSeeAllKind.ALBUMS,
    val paginationQuery: String = "",
    val songs: List<ExploreSong> = emptyList(),
    val albums: List<ExploreAlbum> = emptyList(),
    val playlists: List<ExplorePlaylist> = emptyList(),
    val artists: List<ExploreArtist> = emptyList(),
    val isLoadingMore: Boolean = false,
    val isInitialLoading: Boolean = false,
    val hasMore: Boolean = true,
    val nextPage: Int = 1,
    val isRanked: Boolean = false,
    val accentColorHex: String? = null,
)

data class ExploreUiState(
    val query: String = "",
    val selectedLanguages: List<String> = emptyList(),
    val selectedFilter: ExploreFilterTab = ExploreFilterTab.ALL,
    val isLoadingFeed: Boolean = true,
    val isRefreshingFeed: Boolean = false,
    val feed: ExploreHomeFeed = ExploreHomeFeed(),
    val feedError: String? = null,
    val isSearching: Boolean = false,
    val isSearchLoadingMoreSections: Boolean = false,
    val searchPendingSections: Set<ExploreSearchSection> = emptySet(),
    val searchResults: ExploreSearchResults = ExploreSearchResults(),
    val searchSuggestions: List<ExploreSearchSuggestion> = emptyList(),
    val searchError: String? = null,
    val recentSearches: List<String> = emptyList(),
) {
    val selectedLanguage: String
        get() = if (selectedLanguages.isEmpty()) "All" else selectedLanguages.joinToString(",") {
            it.replaceFirstChar(Char::uppercase)
        }
}

data class ExploreDownloadsUiState(
    val active: List<ExploreDownloadItem> = emptyList(),
    val failed: List<ExploreDownloadItem> = emptyList(),
    val completed: List<ExploreDownloadItem> = emptyList(),
    val totalBytes: Long = 0L,
) {
    val totalCount: Int get() = active.size + failed.size + completed.size
}

data class ExploreOptionsState(
    val streamQualityKbps: Int = 320,
    val downloadQualityKbps: Int = 320,
    val downloadSafUri: String? = null,
    val downloadSubfolders: Boolean = true,
    val downloadLyrics: Boolean = true,
    val downloadLanguageAsGenre: Boolean = true,
    val autoPlaySimilar: Boolean = true,
    val apiBaseUrl: String = UserPreferencesRepository.DEFAULT_EXPLORE_API_BASE_URL,
    val allowMirrorFallback: Boolean = true,
    val defaultAllLanguages: List<String> = com.drliki.MusicLi.data.explore.DEFAULT_EXPLORE_ALL_LANGUAGES,
)

data class ExploreConnectionTestUiState(
    val isTesting: Boolean = false,
    val result: ExploreConnectionTestResult? = null,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val exploreRepository: ExploreRepository,
    private val recommendationEngine: ExploreRecommendationEngine,
    private val downloader: ExploreTrackDownloader,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private val _detailState = MutableStateFlow<ExploreDetailState>(ExploreDetailState.Hidden)
    val detailState: StateFlow<ExploreDetailState> = _detailState.asStateFlow()

    val connectionDiagnostics: StateFlow<ExploreConnectionDiagnostics> = exploreRepository.connectionDiagnostics

    private val _connectionTestState = MutableStateFlow(ExploreConnectionTestUiState())
    val connectionTestState: StateFlow<ExploreConnectionTestUiState> = _connectionTestState.asStateFlow()

    val downloads: StateFlow<List<ExploreDownloadItem>> = downloader.downloads
    val downloadedSongIds: StateFlow<Set<String>> = downloader.downloadedSongIds
    val preferredQualityKbps: StateFlow<Int> = userPreferencesRepository.exploreDownloadQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 320)

    val optionsState: StateFlow<ExploreOptionsState> = combine(
        combine(
            userPreferencesRepository.exploreStreamQualityFlow,
            userPreferencesRepository.exploreDownloadQualityFlow,
            userPreferencesRepository.exploreDownloadSafUriFlow,
            userPreferencesRepository.exploreAutoPlaySimilarFlow,
            userPreferencesRepository.exploreDefaultAllLanguagesFlow,
        ) { streamQ, dlQ, safUri, autoPlaySimilar, defaultAllLangs ->
            listOf<Any?>(streamQ, dlQ, safUri, autoPlaySimilar, defaultAllLangs)
        },
        combine(
            userPreferencesRepository.exploreDownloadSubfoldersFlow,
            userPreferencesRepository.exploreDownloadLyricsFlow,
            userPreferencesRepository.exploreDownloadLanguageAsGenreFlow,
            userPreferencesRepository.exploreApiBaseUrlFlow,
            userPreferencesRepository.exploreAllowMirrorFallbackFlow,
        ) { subfolders, lyrics, langAsGenre, apiUrl, allowFallback ->
            ExploreOptionsState(
                downloadSubfolders = subfolders,
                downloadLyrics = lyrics,
                downloadLanguageAsGenre = langAsGenre,
                apiBaseUrl = apiUrl,
                allowMirrorFallback = allowFallback,
            )
        },
    ) { first, second ->
        @Suppress("UNCHECKED_CAST")
        val defaultLangs = (first[4] as? List<String>)
            ?.takeIf { it.isNotEmpty() }
            ?: com.drliki.MusicLi.data.explore.DEFAULT_EXPLORE_ALL_LANGUAGES
        second.copy(
            streamQualityKbps = first[0] as Int,
            downloadQualityKbps = first[1] as Int,
            downloadSafUri = first[2] as String?,
            autoPlaySimilar = first[3] as Boolean,
            defaultAllLanguages = defaultLangs,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExploreOptionsState())

    fun setStreamQualityKbps(kbps: Int) {
        viewModelScope.launch { userPreferencesRepository.setExploreStreamQuality(kbps) }
    }

    fun setDownloadQualityKbps(kbps: Int) {
        viewModelScope.launch { userPreferencesRepository.setExploreDownloadQuality(kbps) }
    }

    fun setDownloadSafUri(uriString: String?) {
        viewModelScope.launch { userPreferencesRepository.setExploreDownloadSafUri(uriString) }
    }

    fun setDownloadSubfolders(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setExploreDownloadSubfolders(enabled) }
    }

    fun setDownloadLyrics(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setExploreDownloadLyrics(enabled) }
    }

    fun setDownloadLanguageAsGenre(enabled: Boolean) {
        viewModelScope.launch { userPreferencesRepository.setExploreDownloadLanguageAsGenre(enabled) }
    }

    fun setAllowMirrorFallback(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreAllowMirrorFallback(enabled)
            exploreRepository.clearFeedCache()
        }
    }

    fun setApiBaseUrl(url: String?) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreApiBaseUrl(url)
            exploreRepository.clearFeedCache()
            _connectionTestState.value = ExploreConnectionTestUiState()
        }
    }

    fun runConnectionTest() {
        viewModelScope.launch {
            _connectionTestState.value = ExploreConnectionTestUiState(isTesting = true)
            val result = exploreRepository.testApiConnection()
            _connectionTestState.value = ExploreConnectionTestUiState(isTesting = false, result = result)
        }
    }

    val downloadsUiState: StateFlow<ExploreDownloadsUiState> = combine(downloader.downloads) { array ->
        val list = array[0]
        ExploreDownloadsUiState(
            active = list.filter {
                it.status == ExploreDownloadStatus.QUEUED || it.status == ExploreDownloadStatus.DOWNLOADING
            },
            failed = list.filter { it.status == ExploreDownloadStatus.FAILED },
            completed = list.filter { it.status == ExploreDownloadStatus.COMPLETED },
            totalBytes = list.filter { it.status == ExploreDownloadStatus.COMPLETED }.sumOf { it.bytesWritten },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExploreDownloadsUiState())

    private var searchJob: Job? = null
    private var suggestionsJob: Job? = null
    private var feedJob: Job? = null
    private var detailJob: Job? = null
    private var seeAllJob: Job? = null
    private var lastDetailRetryAction: (() -> Unit)? = null

    companion object {
        internal const val SEARCH_DEBOUNCE_MS = 250L
        internal const val SUGGESTIONS_DEBOUNCE_MS = 120L
        internal const val MIN_AUTO_SEARCH_LENGTH = 2
    }

    private val _seeAllState = MutableStateFlow<ExploreSeeAllState?>(null)
    val seeAllState: StateFlow<ExploreSeeAllState?> = _seeAllState.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    private val emptyArtistIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val probedArtistIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val multiArtistPattern = Regex("[,;/&]|\\b(?:feat\\.?|ft\\.?|featuring|with|vs\\.?)\\b", RegexOption.IGNORE_CASE)

    private fun isLikelyMultiArtistName(name: String): Boolean = multiArtistPattern.containsMatchIn(name)

    private fun filterKnownEmptyMultiArtists(artists: List<ExploreArtist>): List<ExploreArtist> =
        artists.filterNot { it.id in emptyArtistIds }

    private fun probeMultiArtistsInBackground(artists: List<ExploreArtist>) {
        val candidates = artists.filter {
            it.id.isNotBlank() &&
                isLikelyMultiArtistName(it.name) &&
                it.id !in probedArtistIds
        }
        if (candidates.isEmpty()) return
        candidates.forEach { probedArtistIds.add(it.id) }
        viewModelScope.launch {
            val sem = Semaphore(3)
            val emptyFound = coroutineScope {
                candidates.map { artist ->
                    async {
                        sem.withPermit {
                            val detail = exploreRepository.getArtistDetail(artist.id).getOrNull() ?: return@withPermit false
                            if (detail.topSongs.isEmpty() && detail.topAlbums.isEmpty() && detail.singles.isEmpty()) {
                                emptyArtistIds.add(artist.id)
                                true
                            } else {
                                false
                            }
                        }
                    }
                }.awaitAll().any { it }
            }
            if (emptyFound) {
                _uiState.update { state ->
                    state.copy(
                        feed = state.feed.copy(topArtists = filterKnownEmptyMultiArtists(state.feed.topArtists)),
                        searchResults = state.searchResults.copy(artists = filterKnownEmptyMultiArtists(state.searchResults.artists)),
                    )
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            val savedLangs = userPreferencesRepository.exploreSelectedLanguagesFlow.first()
            _uiState.update { it.copy(selectedLanguages = savedLangs) }
            loadFeed(languages = savedLangs)
        }
        viewModelScope.launch {
            userPreferencesRepository.exploreDefaultAllLanguagesFlow
                .drop(1)
                .collect {
                    if (_uiState.value.selectedLanguages.isEmpty()) {
                        loadFeed(languages = emptyList(), forceRefresh = true)
                    }
                }
        }
        viewModelScope.launch {
            userPreferencesRepository.exploreRecentSearchesFlow.collect { history ->
                _uiState.update { it.copy(recentSearches = history) }
            }
        }
    }

    fun setDefaultAllLanguages(languages: List<String>) {
        val clean = languages.map { it.trim().lowercase() }.filter { it.isNotBlank() && it != "all" }.distinct()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            userPreferencesRepository.setExploreDefaultAllLanguages(clean)
            exploreRepository.clearAllCaches()
            if (_uiState.value.selectedLanguages.isEmpty()) {
                loadFeed(languages = emptyList(), forceRefresh = true)
            }
        }
    }

    /** Multi-select chip toggle: "All" resets; toggling last active language resets back to "All". */
    fun toggleLanguage(language: String) {
        val normalized = language.trim().lowercase()
        val updated = if (normalized == "all" || normalized.isBlank()) {
            emptyList()
        } else {
            val current = _uiState.value.selectedLanguages.toMutableList()
            if (normalized in current) current.remove(normalized) else current.add(normalized)
            current
        }
        if (updated == _uiState.value.selectedLanguages) return
        _uiState.update { it.copy(selectedLanguages = updated) }
        viewModelScope.launch {
            userPreferencesRepository.setExploreSelectedLanguages(updated)
        }
        val activeQuery = _uiState.value.query.trim()
        if (activeQuery.isNotBlank()) {
            searchJob?.cancel()
            suggestionsJob?.cancel()
            _uiState.update { it.copy(searchSuggestions = emptyList()) }
            searchJob = viewModelScope.launch {
                executeSearch(activeQuery, isLiveTyping = false, forceRefresh = false)
            }
        } else {
            loadFeed(languages = updated)
        }
    }

    fun selectLanguage(language: String) = toggleLanguage(language)

    fun selectFilterTab(filter: ExploreFilterTab) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun loadFeed(
        languages: List<String> = _uiState.value.selectedLanguages,
        forceRefresh: Boolean = false,
    ) {
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            val hasExistingContent = _uiState.value.feed.hasAnyContent
            _uiState.update {
                if (forceRefresh && hasExistingContent) {
                    it.copy(isRefreshingFeed = true, feedError = null)
                } else {
                    it.copy(isLoadingFeed = true, isRefreshingFeed = false, feedError = null)
                }
            }
            exploreRepository.getHomeFeed(languages, forceRefresh)
                .onSuccess { feed ->
                    val filteredFeed = feed.copy(topArtists = filterKnownEmptyMultiArtists(feed.topArtists))
                    _uiState.update {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshingFeed = false,
                            feed = filteredFeed,
                            feedError = null,
                        )
                    }
                    probeMultiArtistsInBackground(filteredFeed.topArtists)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _uiState.update {
                        it.copy(
                            isLoadingFeed = false,
                            isRefreshingFeed = false,
                            feedError = err.message ?: "Unable to load Explore feed",
                        )
                    }
                }
        }
    }

    /**
     * Refreshes the active Explore content: re-runs the current search if a query is active,
     * otherwise fetches a fresh page of feed content bypassing the in-memory feed cache.
     */
    fun refreshExplore() {
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.isNotBlank()) {
            searchJob?.cancel()
            suggestionsJob?.cancel()
            _uiState.update { it.copy(searchSuggestions = emptyList()) }
            searchJob = viewModelScope.launch {
                _uiState.update { it.copy(isRefreshingFeed = true) }
                try {
                    executeSearch(currentQuery, isLiveTyping = false, forceRefresh = true)
                } finally {
                    _uiState.update { it.copy(isRefreshingFeed = false) }
                }
            }
        } else {
            loadFeed(languages = _uiState.value.selectedLanguages, forceRefresh = true)
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        searchJob?.cancel()
        suggestionsJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    isSearchLoadingMoreSections = false,
                    searchPendingSections = emptySet(),
                    searchResults = ExploreSearchResults(),
                    searchSuggestions = emptyList(),
                    searchError = null,
                )
            }
            return
        }
        if (trimmed.length < MIN_AUTO_SEARCH_LENGTH) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    isSearchLoadingMoreSections = false,
                    searchPendingSections = emptySet(),
                    searchSuggestions = emptyList(),
                    searchError = null,
                )
            }
            return
        }
        val activeLanguages = _uiState.value.selectedLanguages
        suggestionsJob = viewModelScope.launch {
            delay(SUGGESTIONS_DEBOUNCE_MS)
            val fetched = exploreRepository.fetchSuggestions(trimmed, languages = activeLanguages)
            currentCoroutineContext().ensureActive()
            if (_uiState.value.query.trim() == trimmed) {
                _uiState.update { it.copy(searchSuggestions = fetched) }
            }
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            executeSearch(trimmed, isLiveTyping = true, forceRefresh = false)
        }
    }

    fun submitSearch(query: String = _uiState.value.query) {
        val trimmed = query.trim()
        searchJob?.cancel()
        suggestionsJob?.cancel()
        if (trimmed.isBlank()) return
        val updatedHistory = (listOf(trimmed) + _uiState.value.recentSearches.filterNot {
            it.equals(trimmed, ignoreCase = true)
        }).take(10)
        _uiState.update {
            it.copy(
                query = trimmed,
                recentSearches = updatedHistory,
                searchSuggestions = emptyList(),
            )
        }
        viewModelScope.launch {
            userPreferencesRepository.saveExploreRecentSearches(updatedHistory)
        }
        searchJob = viewModelScope.launch {
            executeSearch(trimmed, isLiveTyping = false, forceRefresh = false)
        }
    }

    fun retrySearch() {
        val trimmed = _uiState.value.query.trim()
        if (trimmed.isBlank()) return
        searchJob?.cancel()
        suggestionsJob?.cancel()
        _uiState.update { it.copy(searchSuggestions = emptyList()) }
        searchJob = viewModelScope.launch {
            executeSearch(trimmed, isLiveTyping = false, forceRefresh = true)
        }
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
        viewModelScope.launch {
            userPreferencesRepository.saveExploreRecentSearches(emptyList())
        }
    }

    fun removeRecentSearch(query: String) {
        val updated = _uiState.value.recentSearches.filterNot {
            it.equals(query, ignoreCase = true)
        }
        _uiState.update { it.copy(recentSearches = updated) }
        viewModelScope.launch {
            userPreferencesRepository.saveExploreRecentSearches(updated)
        }
    }

    fun browseCategory(query: String, filter: ExploreFilterTab) {
        val trimmed = query.trim()
        searchJob?.cancel()
        suggestionsJob?.cancel()
        if (trimmed.isBlank()) return
        _uiState.update {
            it.copy(
                query = trimmed,
                selectedFilter = filter,
                searchSuggestions = emptyList(),
            )
        }
        searchJob = viewModelScope.launch {
            executeSearch(trimmed, isLiveTyping = false, forceRefresh = false)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        suggestionsJob?.cancel()
        _uiState.update {
            it.copy(
                query = "",
                isSearching = false,
                isSearchLoadingMoreSections = false,
                searchPendingSections = emptySet(),
                searchResults = ExploreSearchResults(),
                searchSuggestions = emptyList(),
                searchError = null,
            )
        }
    }

    private suspend fun executeSearch(
        query: String,
        isLiveTyping: Boolean,
        forceRefresh: Boolean,
    ) {
        val allSections = ExploreSearchSection.entries.toSet()
        _uiState.update {
            it.copy(
                isSearching = true,
                isSearchLoadingMoreSections = false,
                searchPendingSections = allSections,
                searchError = null,
            )
        }
        try {
            exploreRepository.searchAllProgressive(
                query = query,
                languages = _uiState.value.selectedLanguages,
                page = 0,
                isLiveTyping = isLiveTyping,
                forceRefresh = forceRefresh,
            ).collect { update ->
                currentCoroutineContext().ensureActive()
                val filteredResults = update.results.copy(
                    artists = filterKnownEmptyMultiArtists(update.results.artists),
                )
                if (!update.isComplete) {
                    val hasVisibleContent = filteredResults.songs.isNotEmpty() ||
                        filteredResults.albums.isNotEmpty() ||
                        filteredResults.artists.isNotEmpty() ||
                        filteredResults.playlists.isNotEmpty()
                    _uiState.update {
                        if (hasVisibleContent) {
                            it.copy(
                                isSearching = false,
                                isSearchLoadingMoreSections = true,
                                searchPendingSections = update.pendingSections,
                                searchResults = filteredResults,
                                searchError = null,
                            )
                        } else {
                            it.copy(
                                isSearching = true,
                                isSearchLoadingMoreSections = false,
                                searchPendingSections = update.pendingSections,
                                searchError = null,
                            )
                        }
                    }
                } else {
                    val hasVisibleContent = filteredResults.songs.isNotEmpty() ||
                        filteredResults.albums.isNotEmpty() ||
                        filteredResults.artists.isNotEmpty() ||
                        filteredResults.playlists.isNotEmpty()
                    if (!hasVisibleContent && update.firstError != null) {
                        if (update.firstError is CancellationException) throw update.firstError
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                isSearchLoadingMoreSections = false,
                                searchPendingSections = emptySet(),
                                searchResults = ExploreSearchResults(),
                                searchError = update.firstError.message ?: "Search failed",
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                isSearchLoadingMoreSections = false,
                                searchPendingSections = emptySet(),
                                searchResults = filteredResults,
                                searchError = null,
                            )
                        }
                        probeMultiArtistsInBackground(filteredResults.artists)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    isSearchLoadingMoreSections = false,
                    searchPendingSections = emptySet(),
                    searchError = err.message ?: "Search failed",
                )
            }
        }
    }

    fun openSeeAll(state: ExploreSeeAllState) {
        seeAllJob?.cancel()
        _seeAllState.value = state
        if (state.kind == ExploreSeeAllKind.MOOD && state.songs.isEmpty() && state.playlists.isEmpty()) {
            seeAllJob = viewModelScope.launch {
                _seeAllState.update { it?.copy(isInitialLoading = true) }
                exploreRepository.searchAll(state.paginationQuery, _uiState.value.selectedLanguages, page = 0)
                    .onSuccess { res ->
                        _seeAllState.update {
                            it?.copy(
                                isInitialLoading = false,
                                songs = res.songs,
                                albums = res.albums,
                                playlists = res.playlists,
                                artists = filterKnownEmptyMultiArtists(res.artists),
                                hasMore = res.songs.isNotEmpty() || res.playlists.isNotEmpty(),
                                nextPage = 1,
                            )
                        }
                    }
                    .onFailure { err ->
                        if (err is CancellationException) throw err
                        _seeAllState.update { it?.copy(isInitialLoading = false, hasMore = false) }
                    }
            }
        }
    }

    fun loadMoreSeeAll() {
        val current = _seeAllState.value ?: return
        if (current.isLoadingMore || !current.hasMore || current.paginationQuery.isBlank()) return
        seeAllJob?.cancel()
        _seeAllState.update { it?.copy(isLoadingMore = true) }
        val page = current.nextPage
        val langs = _uiState.value.selectedLanguages
        seeAllJob = viewModelScope.launch {
            when (current.kind) {
                ExploreSeeAllKind.SONGS -> {
                    val more = exploreRepository.loadMoreShelfSongs(current.paginationQuery, langs, page).getOrDefault(emptyList())
                    _seeAllState.update { state ->
                        if (state == null) null else {
                            val merged = (state.songs + more).distinctBy { it.id }
                            state.copy(songs = merged, isLoadingMore = false, hasMore = more.isNotEmpty() && merged.size > state.songs.size, nextPage = page + 1)
                        }
                    }
                }
                ExploreSeeAllKind.ALBUMS -> {
                    val more = exploreRepository.loadMoreShelfAlbums(current.paginationQuery, langs, page).getOrDefault(emptyList())
                    _seeAllState.update { state ->
                        if (state == null) null else {
                            val merged = (state.albums + more).distinctBy { it.id }
                            state.copy(albums = merged, isLoadingMore = false, hasMore = more.isNotEmpty() && merged.size > state.albums.size, nextPage = page + 1)
                        }
                    }
                }
                ExploreSeeAllKind.PLAYLISTS -> {
                    val more = exploreRepository.loadMoreShelfPlaylists(current.paginationQuery, langs, page).getOrDefault(emptyList())
                    _seeAllState.update { state ->
                        if (state == null) null else {
                            val merged = (state.playlists + more).distinctBy { it.id }
                            state.copy(playlists = merged, isLoadingMore = false, hasMore = more.isNotEmpty() && merged.size > state.playlists.size, nextPage = page + 1)
                        }
                    }
                }
                ExploreSeeAllKind.ARTISTS -> {
                    val more = filterKnownEmptyMultiArtists(
                        exploreRepository.loadMoreShelfArtists(current.paginationQuery, langs, page).getOrDefault(emptyList())
                    )
                    _seeAllState.update { state ->
                        if (state == null) null else {
                            val merged = (state.artists + more).distinctBy { it.id }
                            state.copy(artists = merged, isLoadingMore = false, hasMore = more.isNotEmpty() && merged.size > state.artists.size, nextPage = page + 1)
                        }
                    }
                }
                ExploreSeeAllKind.MOOD -> {
                    val more = exploreRepository.searchAll(current.paginationQuery, langs, page).getOrNull()
                    _seeAllState.update { state ->
                        if (state == null) null else {
                            val newSongs = more?.songs.orEmpty()
                            val newPl = more?.playlists.orEmpty()
                            val mergedSongs = (state.songs + newSongs).distinctBy { it.id }
                            val mergedPl = (state.playlists + newPl).distinctBy { it.id }
                            val grew = mergedSongs.size > state.songs.size || mergedPl.size > state.playlists.size
                            state.copy(songs = mergedSongs, playlists = mergedPl, isLoadingMore = false, hasMore = grew, nextPage = page + 1)
                        }
                    }
                }
            }
        }
    }

    fun dismissSeeAll() {
        seeAllJob?.cancel()
        _seeAllState.value = null
    }

    fun retryDetail() {
        lastDetailRetryAction?.invoke()
    }

    fun openAlbum(album: ExploreAlbum) {
        lastDetailRetryAction = { openAlbum(album) }
        detailJob?.cancel()
        _detailState.value = ExploreDetailState.Loading(album.title)
        detailJob = viewModelScope.launch {
            exploreRepository.getAlbumDetail(album.id)
                .onSuccess { detail -> _detailState.value = ExploreDetailState.AlbumDetail(detail) }
                .onFailure { err ->
                    _detailState.value = ExploreDetailState.Error(album.title, err.message ?: "Failed to load album")
                }
        }
    }

    fun openPlaylist(playlist: ExplorePlaylist) {
        lastDetailRetryAction = { openPlaylist(playlist) }
        detailJob?.cancel()
        _detailState.value = ExploreDetailState.Loading(playlist.title)
        detailJob = viewModelScope.launch {
            exploreRepository.getPlaylistDetail(playlist.id)
                .onSuccess { detail -> _detailState.value = ExploreDetailState.PlaylistDetail(detail) }
                .onFailure { err ->
                    _detailState.value = ExploreDetailState.Error(playlist.title, err.message ?: "Failed to load playlist")
                }
        }
    }

    fun openArtist(artist: ExploreArtist) {
        lastDetailRetryAction = { openArtist(artist) }
        detailJob?.cancel()
        _detailState.value = ExploreDetailState.Loading(artist.name)
        detailJob = viewModelScope.launch {
            exploreRepository.getArtistDetail(artist.id)
                .onSuccess { detail ->
                    if (detail.topSongs.isEmpty() && detail.topAlbums.isEmpty() && detail.singles.isEmpty() && isLikelyMultiArtistName(detail.name)) {
                        emptyArtistIds.add(artist.id)
                        _uiState.update { state ->
                            state.copy(
                                feed = state.feed.copy(topArtists = filterKnownEmptyMultiArtists(state.feed.topArtists)),
                                searchResults = state.searchResults.copy(artists = filterKnownEmptyMultiArtists(state.searchResults.artists)),
                            )
                        }
                    }
                    _detailState.value = ExploreDetailState.ArtistDetail(detail)
                }
                .onFailure { err ->
                    _detailState.value = ExploreDetailState.Error(artist.name, err.message ?: "Failed to load artist")
                }
        }
    }

    /**
     * Opens the JioSaavn artist detail sheet for a streaming track by resolving the artist ID
     * from its Saavn track metadata or falling back to artist search by name.
     */
    fun openArtistFromStream(saavnSongId: String?, artistName: String) {
        val label = artistName.trim().ifBlank { "Artist" }
        detailJob?.cancel()
        _detailState.value = ExploreDetailState.Loading(label)
        detailJob = viewModelScope.launch {
            exploreRepository.resolveArtistDetailForStream(saavnSongId, artistName)
                .onSuccess { detail -> _detailState.value = ExploreDetailState.ArtistDetail(detail) }
                .onFailure { err ->
                    _detailState.value = ExploreDetailState.Error(label, err.message ?: "Failed to load artist")
                }
        }
    }

    /**
     * Opens the JioSaavn album detail sheet for a streaming track by resolving its album ID from
     * Saavn track metadata or falling back to album search by album and artist name.
     */
    fun openAlbumFromStream(saavnSongId: String?, albumName: String, artistName: String = "") {
        val label = albumName.trim().ifBlank { "Album" }
        detailJob?.cancel()
        _detailState.value = ExploreDetailState.Loading(label)
        detailJob = viewModelScope.launch {
            exploreRepository.resolveAlbumDetailForStream(saavnSongId, albumName, artistName)
                .onSuccess { detail -> _detailState.value = ExploreDetailState.AlbumDetail(detail) }
                .onFailure { err ->
                    _detailState.value = ExploreDetailState.Error(label, err.message ?: "Failed to load album")
                }
        }
    }

    fun dismissDetail() {
        detailJob?.cancel()
        _detailState.value = ExploreDetailState.Hidden
    }

    fun downloadSong(song: ExploreSong, subfolder: String? = null) {
        downloader.enqueueSongDownload(song, subfolder)
    }

    fun downloadSongBySaavnId(saavnId: String) {
        viewModelScope.launch {
            exploreRepository.resolveSong(saavnId, includeLyrics = true)
                .onSuccess { song -> downloader.enqueueSongDownload(song) }
                .onFailure { err ->
                    _uiMessages.tryEmit(err.message?.takeIf { it.isNotBlank() } ?: "Failed to resolve track for download")
                }
        }
    }

    fun downloadCollection(collectionName: String, songs: List<ExploreSong>) {
        downloader.enqueueBatchDownload(collectionName, songs)
    }

    fun cancelDownload(downloadId: String) = downloader.cancelDownload(downloadId)
    fun retryDownload(downloadId: String) = downloader.retryDownload(downloadId)
    fun removeDownload(downloadId: String) = downloader.removeDownloadEntry(downloadId)
    fun clearCompletedDownloads() = downloader.clearCompleted()

    fun retryAllFailedDownloads() {
        downloadsUiState.value.failed.forEach { downloader.retryDownload(it.downloadId) }
    }

    fun cancelAllActiveDownloads() {
        downloadsUiState.value.active.forEach { downloader.cancelDownload(it.downloadId) }
    }

    suspend fun fetchLyricsPreview(songId: String): String? =
        exploreRepository.resolveSong(songId, includeLyrics = true).getOrNull()?.lyricsText

    suspend fun resolvePlayableSong(song: ExploreSong): ExploreSong {
        if (song.streamUrlsByQuality.isNotEmpty()) return song
        return exploreRepository.resolveSong(song.id, includeLyrics = true).getOrElse { song }
    }

    suspend fun resolvePlayableQueue(songs: List<ExploreSong>): List<ExploreSong> {
        val sem = Semaphore(6)
        return coroutineScope {
            songs.map { song ->
                async {
                    if (song.streamUrlsByQuality.isNotEmpty()) {
                        song
                    } else {
                        sem.withPermit {
                            exploreRepository.resolveSong(song.id, includeLyrics = true).getOrNull()
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    suspend fun currentPreferredBitrateKbps(): Int = userPreferencesRepository.exploreStreamQualityFlow.first()

    fun setAutoPlaySimilar(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setExploreAutoPlaySimilar(enabled)
        }
    }

    fun openDeepLink(
        deepLink: com.drliki.MusicLi.data.explore.ExploreDeepLink,
        onPlaySong: (ExploreSong) -> Unit,
        onError: (String) -> Unit,
    ) {
        val label = when (deepLink.type) {
            com.drliki.MusicLi.data.explore.ExploreDeepLinkType.SONG -> "Song"
            com.drliki.MusicLi.data.explore.ExploreDeepLinkType.ALBUM -> "Album"
            com.drliki.MusicLi.data.explore.ExploreDeepLinkType.ARTIST -> "Artist"
            com.drliki.MusicLi.data.explore.ExploreDeepLinkType.PLAYLIST -> "Playlist"
        }
        detailJob?.cancel()
        if (deepLink.type != com.drliki.MusicLi.data.explore.ExploreDeepLinkType.SONG) {
            _detailState.value = ExploreDetailState.Loading(label)
        }
        detailJob = viewModelScope.launch {
            exploreRepository.resolveDeepLink(deepLink)
                .onSuccess { target ->
                    when (target) {
                        is com.drliki.MusicLi.data.explore.ExploreDeepLinkTarget.Song -> {
                            _detailState.value = ExploreDetailState.Hidden
                            onPlaySong(target.song)
                        }
                        is com.drliki.MusicLi.data.explore.ExploreDeepLinkTarget.Album -> {
                            _detailState.value = ExploreDetailState.AlbumDetail(target.album)
                        }
                        is com.drliki.MusicLi.data.explore.ExploreDeepLinkTarget.Playlist -> {
                            _detailState.value = ExploreDetailState.PlaylistDetail(target.playlist)
                        }
                        is com.drliki.MusicLi.data.explore.ExploreDeepLinkTarget.Artist -> {
                            _detailState.value = ExploreDetailState.ArtistDetail(target.artist)
                        }
                    }
                }
                .onFailure { err ->
                    val msg = err.message?.takeIf { it.isNotBlank() } ?: "Could not open JioSaavn link"
                    if (deepLink.type != com.drliki.MusicLi.data.explore.ExploreDeepLinkType.SONG) {
                        _detailState.value = ExploreDetailState.Error(label, msg)
                    }
                    onError(msg)
                }
        }
    }

    fun startRadio(
        seed: ExploreSong,
        activeQueueIds: Set<String> = emptySet(),
        recentHistoryIds: Set<String> = emptySet(),
        onReady: (List<ExploreSong>) -> Unit,
    ) {
        viewModelScope.launch {
            val similar = recommendationEngine.getSimilarSongs(
                seed = seed,
                activeQueueIds = activeQueueIds,
                recentHistoryIds = recentHistoryIds,
                limit = 20,
            )
            onReady(listOf(seed) + similar)
        }
    }
}
