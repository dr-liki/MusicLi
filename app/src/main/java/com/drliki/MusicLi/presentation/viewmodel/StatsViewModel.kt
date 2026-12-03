package com.drliki.MusicLi.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX
import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.ArtistImageRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.drliki.MusicLi.data.stats.StatsTimeRange
import com.drliki.MusicLi.di.DispatcherProvider
import com.drliki.MusicLi.presentation.stats.resolveStatsArtistImages
import com.drliki.MusicLi.utils.GenreParser
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Collections
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val musicRepository: MusicRepository,
    private val artistImageRepository: ArtistImageRepository,
    private val dispatchers: DispatcherProvider,
    private val exploreRepository: ExploreRepository? = null,
    private val userPreferencesRepository: UserPreferencesRepository? = null,
) : ViewModel() {

    data class StatsUiState(
        val selectedRange: StatsTimeRange = StatsTimeRange.WEEK,
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val summary: PlaybackStatsSummary? = null,
        val availableRanges: ImmutableList<StatsTimeRange> =
            StatsTimeRange.entries.filter { it != StatsTimeRange.CUSTOM }.toImmutableList(),
        val customRangeStartMs: Long? = null,
        val customRangeEndMs: Long? = null,
        val combineLocalAndStreamed: Boolean = false,
        val dailyGoalMinutes: Int = 30,
        val forgottenFavorites: ImmutableList<Song> = persistentListOf(),
        val risingThisWeek: ImmutableList<Song> = persistentListOf(),
        val statusMessage: String? = null,
    )

    private val _uiState = MutableStateFlow(StatsUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    private val _weeklyOverview = MutableStateFlow<PlaybackStatsSummary?>(null)
    val weeklyOverview: StateFlow<PlaybackStatsSummary?> = _weeklyOverview.asStateFlow()

    private val _homeOverviewState =
        MutableStateFlow<HomeStatsOverviewState>(HomeStatsOverviewState.Loading)
    val homeOverviewState: StateFlow<HomeStatsOverviewState> = _homeOverviewState.asStateFlow()

    /** Only the latest home refresh may publish, so an older result never overwrites a newer one. */
    private var homeOverviewJob: Job? = null
    private var backfillJob: Job? = null
    private val backfillAttemptedSaavnIds = Collections.synchronizedSet(HashSet<String>())

    /** The library songs [loadSongs] read for [songIds], the history's played songs at the time. */
    private class PlayedSongs(val songIds: Set<String>, val songs: List<Song>)

    @Volatile
    private var cachedSongs: PlayedSongs? = null

    // init starts two refreshes at once; without the lock both would read the same songs.
    private val loadSongsMutex = Mutex()

    init {
        observeStatsRefreshFlow()
        observeStatsPreferences()
        refreshRange(
            range = StatsTimeRange.WEEK,
            showLoading = true,
            updateWeeklyOverview = true
        )
        refreshHomeOverview()
    }

    private fun observeStatsPreferences() {
        val prefs = userPreferencesRepository ?: return
        viewModelScope.launch {
            runCatching {
                prefs.statsCombineLocalAndStreamedFlow.collectLatest { combine ->
                    val changed = _uiState.value.combineLocalAndStreamed != combine
                    _uiState.update { it.copy(combineLocalAndStreamed = combine) }
                    if (changed && !_uiState.value.isLoading) {
                        refreshRange(
                            range = _uiState.value.selectedRange,
                            showLoading = false,
                            updateWeeklyOverview = _uiState.value.selectedRange == StatsTimeRange.WEEK,
                        )
                    }
                }
            }.onFailure { if (it is CancellationException) throw it }
        }
        viewModelScope.launch {
            runCatching {
                prefs.statsDailyGoalMinutesFlow.collectLatest { minutes ->
                    _uiState.update { it.copy(dailyGoalMinutes = minutes.coerceIn(5, 360)) }
                }
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    fun onRangeSelected(range: StatsTimeRange) {
        if (range == _uiState.value.selectedRange && range != StatsTimeRange.CUSTOM && !_uiState.value.isLoading) {
            return
        }
        refreshRange(
            range = range,
            showLoading = true,
            updateWeeklyOverview = range == StatsTimeRange.WEEK
        )
    }

    fun selectCustomRange(startMillis: Long, endMillis: Long) {
        val safeStart = minOf(startMillis, endMillis).coerceAtLeast(0L)
        val safeEnd = maxOf(startMillis, endMillis).coerceAtLeast(safeStart + 1L)
        _uiState.update {
            it.copy(
                selectedRange = StatsTimeRange.CUSTOM,
                customRangeStartMs = safeStart,
                customRangeEndMs = safeEnd,
            )
        }
        refreshRange(
            range = StatsTimeRange.CUSTOM,
            showLoading = true,
            updateWeeklyOverview = false,
        )
    }

    fun setCombineLocalAndStreamed(enabled: Boolean) {
        _uiState.update { it.copy(combineLocalAndStreamed = enabled) }
        viewModelScope.launch {
            userPreferencesRepository?.setStatsCombineLocalAndStreamed(enabled)
        }
        refreshRange(
            range = _uiState.value.selectedRange,
            showLoading = false,
            updateWeeklyOverview = _uiState.value.selectedRange == StatsTimeRange.WEEK,
        )
    }

    fun setDailyGoalMinutes(minutes: Int) {
        val safe = minutes.coerceIn(5, 360)
        _uiState.update { it.copy(dailyGoalMinutes = safe) }
        viewModelScope.launch {
            userPreferencesRepository?.setStatsDailyGoalMinutes(safe)
        }
    }

    suspend fun generateExportPayload(isCsv: Boolean): String = withContext(dispatchers.io) {
        if (isCsv) {
            playbackStatsRepository.exportStatsCsv(loadSongs())
        } else {
            playbackStatsRepository.exportStatsJson()
        }
    }

    fun importHistoryPayload(rawPayload: String, isCsv: Boolean) {
        viewModelScope.launch {
            val librarySongs = runCatching {
                withContext(dispatchers.io) { musicRepository.getAllSongsOnce() }
            }.getOrDefault(emptyList())
            val count = runCatching {
                playbackStatsRepository.importStatsHistory(
                    rawPayload = rawPayload,
                    isCsv = isCsv,
                    librarySongs = librarySongs,
                )
            }.getOrDefault(0)
            _uiState.update {
                it.copy(
                    statusMessage = if (count > 0) {
                        "Imported $count listening entries"
                    } else {
                        "No valid listening entries found to import"
                    }
                )
            }
            if (count > 0) {
                cachedSongs = null
                refreshRange(
                    range = _uiState.value.selectedRange,
                    showLoading = false,
                    updateWeeklyOverview = true,
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun refreshWeeklyOverview() {
        viewModelScope.launch {
            runCatching {
                withContext(dispatchers.io) {
                    val songs = loadSongs()
                    playbackStatsRepository.loadSummary(StatsTimeRange.WEEK, songs)
                }
            }.onSuccess { summary ->
                _weeklyOverview.value = summary
            }.onFailure { throwable ->
                Timber.e(throwable, "Failed to load weekly stats overview")
                _weeklyOverview.value = null
            }
        }
    }

    fun refreshHomeOverview() {
        homeOverviewJob?.cancel()
        homeOverviewJob = viewModelScope.launch {
            val summary = try {
                withContext(dispatchers.io) {
                    val songs = loadSongs()
                    firstSummaryWithActivity(HomeOverviewRanges) { range ->
                        playbackStatsRepository.loadSummary(range, songs)
                    }
                }
            } catch (cancellation: CancellationException) {
                // A newer refresh replaced this one; it publishes the result instead.
                throw cancellation
            } catch (throwable: Exception) {
                Timber.e(throwable, "Failed to load home stats overview")
                // Keep showing the last good summary rather than flashing the empty state.
                if (_homeOverviewState.value !is HomeStatsOverviewState.Ready) {
                    _homeOverviewState.value = HomeStatsOverviewState.Empty
                }
                return@launch
            }
            _homeOverviewState.value = summary
                ?.let { HomeStatsOverviewState.Ready(it) }
                ?: HomeStatsOverviewState.Empty
        }
    }

    private fun refreshRange(
        range: StatsTimeRange,
        showLoading: Boolean = true,
        updateWeeklyOverview: Boolean = false
    ) {
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, isRefreshing = false, selectedRange = range) }
            } else {
                _uiState.update { it.copy(isRefreshing = true, selectedRange = range) }
            }
            val combineVersions = _uiState.value.combineLocalAndStreamed
            val customStart = _uiState.value.customRangeStartMs
            val customEnd = _uiState.value.customRangeEndMs
            var resolvedSongsById: Map<String, Song> = emptyMap()
            val summary = runCatching {
                withContext(dispatchers.io) {
                    val songs = loadSongs()
                    resolvedSongsById = songs.associateBy { it.id }
                    if (range != StatsTimeRange.CUSTOM && !combineVersions) {
                        playbackStatsRepository.loadSummary(range, songs)
                    } else {
                        playbackStatsRepository.loadSummaryWithOptions(
                            range = range,
                            songs = songs,
                            customStartMs = customStart,
                            customEndMs = customEnd,
                            combineLocalAndStreamed = combineVersions,
                        )
                    }
                }
            }
            summary.getOrNull()?.let { loaded ->
                if (updateWeeklyOverview) {
                    _weeklyOverview.value = loaded
                }
            }
            val loadedSummary = summary.getOrNull()
            val forgotten = loadedSummary?.discovery?.forgottenFavoriteSongIds
                ?.mapNotNull { resolvedSongsById[it] }
                ?.toImmutableList()
                ?: persistentListOf()
            val rising = loadedSummary?.discovery?.risingThisWeekSongIds
                ?.mapNotNull { resolvedSongsById[it] }
                ?.toImmutableList()
                ?: persistentListOf()
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    summary = loadedSummary,
                    selectedRange = range,
                    forgottenFavorites = forgotten,
                    risingThisWeek = rising,
                )
            }
            summary.exceptionOrNull()?.let { Timber.e(it, "Failed to load stats for range %s", range) }
        }
    }

    private fun observeStatsRefreshFlow() {
        viewModelScope.launch {
            playbackStatsRepository.refreshFlow
                .drop(1)
                .collectLatest {
                    cachedSongs = null
                    val selectedRange = _uiState.value.selectedRange
                    refreshRange(
                        range = selectedRange,
                        showLoading = false,
                        updateWeeklyOverview = selectedRange == StatsTimeRange.WEEK
                    )
                    if (selectedRange != StatsTimeRange.WEEK) {
                        refreshWeeklyOverview()
                    }
                    refreshHomeOverview()
                }
        }
    }

    fun requestStatsRefresh() {
        playbackStatsRepository.requestRefresh()
    }

    fun forceRegenerateStats() {
        cachedSongs = null
        playbackStatsRepository.requestRefresh()
    }

    /**
     * The library songs that have recorded plays. Summaries only ever look up played songs, and
     * reading the whole library instead kept a second copy of it for as long as Home lived.
     * Read again once the history gains a song.
     */
    private suspend fun loadSongs(): List<Song> = loadSongsMutex.withLock {
        val playedSongIds = playbackStatsRepository.loadPlayedSongIds()
        if (playedSongIds.isEmpty()) return@withLock emptyList()
        cachedSongs?.let { cached ->
            val cachedIds = cached.songs.mapTo(HashSet()) { it.id }
            val hasMissingNonNumeric = playedSongIds.any { it.toLongOrNull() == null && it !in cachedIds }
            if (cached.songIds == playedSongIds && cached.songs.isNotEmpty() && !hasMissingNonNumeric) {
                return@withLock cached.songs
            }
        }
        val songs = musicRepository.getSongsByIdsOnce(playedSongIds)
        cachedSongs = PlayedSongs(playedSongIds, songs)
        val resolvedIds = songs.mapTo(HashSet()) { it.id }
        val missingSaavnIds = playedSongIds.filter {
            it.startsWith(SAAVN_SONG_ID_PREFIX) && it !in resolvedIds
        }
        if (missingSaavnIds.isNotEmpty()) {
            scheduleHistoricalSaavnBackfill(missingSaavnIds)
        }
        songs
    }

    private fun scheduleHistoricalSaavnBackfill(missingFullIds: List<String>) {
        val repo = exploreRepository ?: return
        if (backfillJob?.isActive == true) return
        val pendingIds = missingFullIds.filterNot { backfillAttemptedSaavnIds.contains(it) }
        if (pendingIds.isEmpty()) return
        backfillJob = viewModelScope.launch(dispatchers.io) {
            val recencyBySongId = runCatching {
                playbackStatsRepository.loadPlaybackHistory(500)
            }.getOrDefault(emptyList()).let { history ->
                HashMap<String, Long>(history.size).apply {
                    history.forEach { entry ->
                        val prev = this[entry.songId]
                        if (prev == null || entry.timestamp > prev) {
                            this[entry.songId] = entry.timestamp
                        }
                    }
                }
            }
            val prioritizedIds = pendingIds
                .sortedByDescending { recencyBySongId[it] ?: 0L }
                .filterNot { backfillAttemptedSaavnIds.contains(it) }
            if (prioritizedIds.isEmpty()) return@launch
            val kbps = runCatching {
                userPreferencesRepository?.exploreStreamQualityFlow?.first()
            }.getOrNull() ?: 320
            for (batch in prioritizedIds.chunked(25)) {
                val snapshots = ArrayList<PlaybackStatsRepository.PlayedSongSnapshot>(batch.size)
                for (fullId in batch) {
                    val rawSaavnId = fullId.removePrefix(SAAVN_SONG_ID_PREFIX)
                    if (rawSaavnId.isBlank()) {
                        backfillAttemptedSaavnIds.add(fullId)
                        continue
                    }
                    val result = repo.resolveSong(rawSaavnId, includeLyrics = false)
                    val failure = result.exceptionOrNull()
                    if (failure != null) {
                        if (failure is CancellationException) throw failure
                        if (!failure.isTransientNetworkFailure()) {
                            backfillAttemptedSaavnIds.add(fullId)
                        }
                        continue
                    }
                    backfillAttemptedSaavnIds.add(fullId)
                    val resolved = result.getOrNull() ?: continue
                    snapshots += PlaybackStatsRepository.PlayedSongSnapshot(
                        songId = fullId,
                        title = resolved.title,
                        artist = resolved.artist,
                        album = resolved.albumName,
                        albumArtist = resolved.albumArtist.ifBlank { null },
                        genre = resolved.language,
                        albumArtUriString = resolved.artworkUrl ?: resolved.thumbnailUrl,
                        contentUriString = resolved.selectStreamUrl(kbps).orEmpty(),
                        durationMs = resolved.durationSeconds.coerceAtLeast(0) * 1000L,
                        year = resolved.year,
                        mimeType = "audio/mp4",
                        bitrate = kbps * 1000,
                        sampleRate = 44100,
                    )
                }
                if (snapshots.isNotEmpty()) {
                    cachedSongs = null
                    playbackStatsRepository.saveStreamedSongSnapshots(snapshots)
                }
            }
        }
    }

    private fun Throwable.isTransientNetworkFailure(): Boolean =
        generateSequence(this) { it.cause }.any { it is java.io.IOException }

    /** Refreshes stream URLs for Explore songs whose URL may be blank or expired before playback. */
    suspend fun refreshExploreSongsIfNeeded(songs: List<Song>): List<Song> = withContext(dispatchers.io) {
        val repo = exploreRepository ?: return@withContext songs
        val kbps = runCatching {
            userPreferencesRepository?.exploreStreamQualityFlow?.first()
        }.getOrNull() ?: 320
        val updatedSnapshots = mutableListOf<PlaybackStatsRepository.PlayedSongSnapshot>()
        val refreshed = songs.map { song ->
            val rawId = song.saavnId ?: return@map song
            val resolved = repo.resolveSong(rawId, includeLyrics = false).getOrNull() ?: return@map song
            val playerSong = resolved.toPlayerSong(kbps)
            if (playerSong.contentUriString.isBlank()) {
                song
            } else {
                updatedSnapshots += PlaybackStatsRepository.PlayedSongSnapshot(
                    songId = playerSong.id,
                    title = playerSong.title,
                    artist = playerSong.displayArtist,
                    album = playerSong.album,
                    albumArtist = playerSong.albumArtist,
                    genre = playerSong.genre,
                    albumArtUriString = playerSong.albumArtUriString,
                    contentUriString = playerSong.contentUriString,
                    durationMs = playerSong.duration,
                    year = playerSong.year,
                    mimeType = playerSong.mimeType,
                    bitrate = playerSong.bitrate,
                    sampleRate = playerSong.sampleRate,
                )
                playerSong
            }
        }
        if (updatedSnapshots.isNotEmpty()) {
            playbackStatsRepository.saveStreamedSongSnapshots(updatedSnapshots)
        }
        refreshed
    }

    suspend fun findStreamedSaavnIdForArtist(artistName: String): String? = withContext(dispatchers.io) {
        val target = artistName.trim().lowercase()
        loadSongs().firstOrNull { song ->
            song.isExploreStream && (
                song.artists.any { it.name.trim().lowercase() == target } ||
                    song.displayArtist.trim().lowercase() == target
                )
        }?.saavnId
    }

    /** Library songs for [songIds], in the given order; ids no longer in the library are dropped. */
    suspend fun resolveSongs(songIds: List<String>): List<Song> = withContext(dispatchers.io) {
        val byId = musicRepository.getSongsByIdsOnce(songIds).associateBy { it.id }
        songIds.mapNotNull { byId[it] }
    }

    /**
     * Stats group artists by display name, so the id has to be looked up. Falls back to the
     * played songs for names the artists table does not know (e.g. multi-artist display names);
     * every artist in a summary comes from one of them.
     */
    suspend fun resolveArtistId(name: String): Long? = withContext(dispatchers.io) {
        musicRepository.getArtistIdByName(name)
            ?: loadSongs().firstOrNull {
                !it.isExploreStream && it.artistId > 0L && (it.displayArtist == name || it.artist == name)
            }?.artistId
    }

    /**
     * The artist pictures the rest of the app shows: the user's custom image or a local folder
     * portrait, otherwise the Deezer picture when external artist images are enabled.
     * Names with no picture are absent.
     */
    suspend fun resolveArtistImages(names: Collection<String>): Map<String, String> =
        withContext(dispatchers.io) {
            resolveStatsArtistImages(names, musicRepository, artistImageRepository)
        }

    /**
     * Stats group albums by title, which is ambiguous across artists. Prefer an album that owns
     * one of [preferredSongIds] (the tracks actually played in range) before a played namesake.
     */
    suspend fun resolveAlbumId(name: String, preferredSongIds: Collection<String>): Long? =
        withContext(dispatchers.io) {
            val preferred = preferredSongIds.toSet()
            val candidates = loadSongs().filter { it.album == name && it.albumId > 0L }
            (candidates.firstOrNull { it.id in preferred } ?: candidates.firstOrNull())?.albumId
        }

    /** False for the synthetic "unknown" bucket stats create for songs without a genre tag. */
    suspend fun isLibraryGenre(name: String): Boolean = withContext(dispatchers.io) {
        loadSongs().any { GenreParser.matches(it.genre, name) }
    }

    private companion object {
        val HomeOverviewRanges = listOf(
            StatsTimeRange.WEEK,
            StatsTimeRange.MONTH,
            StatsTimeRange.YEAR,
            StatsTimeRange.ALL
        )
    }
}

/**
 * Loads [ranges] in order and returns the first summary with listening activity, or null when
 * none has any. Ranges after the first match are never loaded.
 */
internal suspend fun firstSummaryWithActivity(
    ranges: List<StatsTimeRange>,
    load: suspend (StatsTimeRange) -> PlaybackStatsSummary
): PlaybackStatsSummary? {
    for (range in ranges) {
        val summary = load(range)
        if (summary.hasListeningActivity()) return summary
    }
    return null
}
