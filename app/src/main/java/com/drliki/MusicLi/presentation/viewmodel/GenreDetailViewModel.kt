package com.drliki.MusicLi.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.data.model.Genre
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import com.drliki.MusicLi.utils.GenreParser
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.drliki.MusicLi.di.DispatcherProvider
import javax.inject.Inject

enum class SortOption {
    ARTIST,
    ALBUM,
    TITLE,
    DATE_ADDED,
    DATE_MODIFIED,
    YEAR,
    DURATION;

    fun defaultAscending(): Boolean = when (this) {
        DATE_ADDED, DATE_MODIFIED, YEAR -> false
        ARTIST, ALBUM, TITLE, DURATION -> true
    }
}

/** Matches the name MusicRepository gives its Unknown bucket. */
private const val UNKNOWN_GENRE_NAME = "Unknown"

data class AlbumData(
    val name: String,
    val artUri: String?,
    val songs: List<Song>
)

sealed class SectionData {
    abstract val id: String

    data class ArtistSection(
        override val id: String,
        val artistName: String,
        val albums: List<AlbumData>
    ) : SectionData()

    data class AlbumSection(
        override val id: String,
        val album: AlbumData
    ) : SectionData()

    data class FlatList(
        val songs: List<Song>
    ) : SectionData() {
        override val id = "flat_list"
    }
}

/**
 * Represents a visual element in the flattened list to improve LazyColumn performance.
 */
sealed class GenreDetailListItem {
    abstract val key: String

    data class ArtistHeader(
        override val key: String,
        val artistName: String,
        val artistImageUrl: String? = null
    ) : GenreDetailListItem()

    data class AlbumHeader(
        override val key: String,
        val album: AlbumData,
        val useArtistStyle: Boolean
    ) : GenreDetailListItem()

    data class SongItem(
        override val key: String,
        val song: Song,
        val isFirstInAlbum: Boolean,
        val isLastInAlbum: Boolean,
        val isLastAlbumInSection: Boolean,
        val useArtistStyle: Boolean,
        val showAlbumArt: Boolean = false,
        val metadataBadge: String? = null
    ) : GenreDetailListItem()

    data class Spacer(
        override val key: String,
        val heightDp: Int,
        val useSurfaceBackground: Boolean = false
    ) : GenreDetailListItem()

    data class Divider(
        override val key: String
    ) : GenreDetailListItem()
}

data class GenreDetailUiState(
    val genre: Genre? = null,
    val songs: List<Song> = emptyList(),
    val sortedSongs: List<Song> = emptyList(),
    val displaySections: List<SectionData> = emptyList(),
    val flattenedItems: List<GenreDetailListItem> = emptyList(),
    val sortOption: SortOption = SortOption.ARTIST,
    val isAscending: Boolean = true,
    val isLoadingGenreName: Boolean = false,
    val isLoadingSongs: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class GenreDetailViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val savedStateHandle: SavedStateHandle,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(GenreDetailUiState())
    val uiState: StateFlow<GenreDetailUiState> = _uiState.asStateFlow()

    private var artistMap: Map<String, String?> = emptyMap()

    init {
        savedStateHandle.get<String>("genreId")?.let { genreId ->
            val decodedGenreId = java.net.URLDecoder.decode(genreId, "UTF-8")
            loadGenreDetails(decodedGenreId)
        } ?: run {
            _uiState.update { it.copy(error = "Genre ID not found", isLoadingGenreName = false, isLoadingSongs = false) }
        }
    }

    private data class ProcessingResult(
        val genre: Genre,
        val songs: List<Song>,
        val sortedSongs: List<Song>,
        val sections: List<SectionData>,
        val flattened: List<GenreDetailListItem>
    )

    private fun loadGenreDetails(genreId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingGenreName = true, isLoadingSongs = true, error = null) }

            try {
                val persistedSortKey = userPreferencesRepository.genreDetailSortOptionFlow.first()
                val persistedSort = SortOption.entries.firstOrNull { it.name == persistedSortKey } ?: SortOption.ARTIST
                val persistedAscending = userPreferencesRepository.genreDetailSortAscendingFlow.first()

                val initialGenre = withContext(dispatchers.default) {
                    findGenre(musicRepository.getGenres().first(), genreId)
                }

                if (initialGenre != null) {
                    _uiState.update {
                        it.copy(
                            genre = initialGenre,
                            sortOption = persistedSort,
                            isAscending = persistedAscending,
                            isLoadingGenreName = false
                        )
                    }
                }

                val result = withContext(dispatchers.default) {
                    val genre = initialGenre ?: findGenre(musicRepository.getGenres().first(), genreId)
                        ?: fallbackGenre(genreId)

                    val songs = musicRepository.getMusicByGenre(genre.name).first()
                    val artists = musicRepository.getArtists().first()
                    artistMap = artists.associate { it.name.trim().lowercase() to it.imageUrl }

                    val sections = buildDisplaySections(songs, persistedSort, persistedAscending)
                    val flattened = flattenSections(sections, artistMap)
                    val sorted = sortSongsForPlayback(songs, persistedSort, persistedAscending)

                    ProcessingResult(genre, songs, sorted, sections, flattened)
                }

                _uiState.update {
                    it.copy(
                        genre = result.genre,
                        songs = result.songs,
                        sortedSongs = result.sortedSongs,
                        displaySections = result.sections,
                        flattenedItems = result.flattened,
                        sortOption = persistedSort,
                        isAscending = persistedAscending,
                        isLoadingGenreName = false,
                        isLoadingSongs = false
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        error = "Failed to load genre details: ${e.message}",
                        isLoadingGenreName = false,
                        isLoadingSongs = false
                    )
                }
            }
        }
    }

    /**
     * Resolves the navigation argument to a library genre. Genre tiles pass an id, while song info
     * and stats pass a genre name or a song's whole genre value, such as "Alternative; Indie Rock",
     * which opens its first genre. A placeholder such as "<unknown>" holds no genre, so it opens
     * the Unknown bucket its songs are counted in.
     */
    private fun findGenre(genres: List<Genre>, genreId: String): Genre? {
        val requestedName = GenreParser.split(genreId).firstOrNull()
            ?: return genres.find { it.id == UNKNOWN_GENRE_ID }
        val requestedKey = GenreParser.key(requestedName)
        return genres.find { it.id.equals(genreId, ignoreCase = true) }
            ?: genres.find { it.id == requestedKey }
    }

    private fun fallbackGenre(genreId: String): Genre {
        val requestedName = GenreParser.split(genreId).firstOrNull()
        val name = when {
            // getMusicByGenre lists the untagged songs for the Unknown id.
            requestedName == null -> UNKNOWN_GENRE_NAME
            // A bare id such as "hip_hop" reads better with its spaces back.
            requestedName.none(Char::isWhitespace) && '_' in requestedName ->
                requestedName.replace("_", " ").replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            else -> requestedName
        }
        return Genre(
            id = if (requestedName == null) UNKNOWN_GENRE_ID else GenreParser.key(requestedName),
            name = name,
            lightColorHex = "#9E9E9E", onLightColorHex = "#000000",
            darkColorHex = "#616161", onDarkColorHex = "#FFFFFF"
        )
    }

    /**
     * Updates the sort option, persists it, and re-groups the songs.
     */
    fun updateSortOption(newSort: SortOption) {
        val currentState = _uiState.value
        if (currentState.sortOption == newSort) return
        applySortAndDirection(newSort = newSort, newAscending = newSort.defaultAscending())
    }

    /**
     * Toggles between ascending and descending order for the active sort option and persists it.
     */
    fun toggleSortDirection() {
        val currentState = _uiState.value
        applySortAndDirection(newSort = currentState.sortOption, newAscending = !currentState.isAscending)
    }

    private fun applySortAndDirection(newSort: SortOption, newAscending: Boolean) {
        val currentState = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    sortOption = newSort,
                    isAscending = newAscending,
                    isLoadingSongs = true
                )
            }
            withContext(dispatchers.io) {
                userPreferencesRepository.setGenreDetailSortOption(newSort.name)
                userPreferencesRepository.setGenreDetailSortAscending(newAscending)
            }
            val (updatedSections, updatedFlattened, updatedSorted) = withContext(dispatchers.default) {
                val sections = buildDisplaySections(currentState.songs, newSort, newAscending)
                val flattened = flattenSections(sections, artistMap, newSort)
                val sorted = sortSongsForPlayback(currentState.songs, newSort, newAscending)
                Triple(sections, flattened, sorted)
            }
            _uiState.update {
                it.copy(
                    sortOption = newSort,
                    isAscending = newAscending,
                    displaySections = updatedSections,
                    flattenedItems = updatedFlattened,
                    sortedSongs = updatedSorted,
                    isLoadingSongs = false
                )
            }
        }
    }

    private fun flattenSections(
        sections: List<SectionData>,
        artistMap: Map<String, String?> = emptyMap(),
        sortOption: SortOption = SortOption.ARTIST,
    ): List<GenreDetailListItem> {
        val items = mutableListOf<GenreDetailListItem>()
        sections.forEach { section ->
            when (section) {
                is SectionData.ArtistSection -> {
                    items.add(GenreDetailListItem.ArtistHeader(
                        key = "header_${section.id}", 
                        artistName = section.artistName,
                        artistImageUrl = artistMap[section.artistName.trim().lowercase()]
                    ))
                    section.albums.forEachIndexed { albumIndex, album ->
                        if (albumIndex > 0) {
                            items.add(GenreDetailListItem.Divider("divider_${section.id}_$albumIndex"))
                        }
                        
                        items.add(GenreDetailListItem.AlbumHeader("${section.id}_album_header_${album.name}", album, true))
                        items.add(GenreDetailListItem.Spacer("${section.id}_album_spacer_${album.name}", 10, true))
                        
                        album.songs.forEachIndexed { songIndex, song ->
                            items.add(GenreDetailListItem.SongItem(
                                key = "${section.id}_${album.name}_${song.id}",
                                song = song,
                                isFirstInAlbum = songIndex == 0,
                                isLastInAlbum = songIndex == album.songs.lastIndex,
                                isLastAlbumInSection = albumIndex == section.albums.lastIndex,
                                useArtistStyle = true
                            ))
                        }
                    }
                }
                is SectionData.AlbumSection -> {
                    val album = section.album
                    items.add(GenreDetailListItem.AlbumHeader("${section.id}_album_header_${album.name}", album, false))
                    items.add(GenreDetailListItem.Spacer("${section.id}_album_spacer_${album.name}", 10, true))
                    
                    album.songs.forEachIndexed { songIndex, song ->
                        items.add(GenreDetailListItem.SongItem(
                            key = "${section.id}_${song.id}",
                            song = song,
                            isFirstInAlbum = songIndex == 0,
                            isLastInAlbum = songIndex == album.songs.lastIndex,
                            isLastAlbumInSection = true,
                            useArtistStyle = false
                        ))
                    }
                }
                is SectionData.FlatList -> {
                    section.songs.forEachIndexed { songIndex, song ->
                        items.add(GenreDetailListItem.SongItem(
                            key = "flat_${song.id}",
                            song = song,
                            isFirstInAlbum = songIndex == 0,
                            isLastInAlbum = songIndex == section.songs.lastIndex,
                            isLastAlbumInSection = true,
                            useArtistStyle = false,
                            showAlbumArt = true,
                            metadataBadge = formatSortMetadataBadge(song, sortOption),
                        ))
                    }
                }
            }
            items.add(GenreDetailListItem.Spacer("section_spacer_${section.id}", 16))
        }
        return items
    }

    private fun sortSongsForPlayback(
        songs: List<Song>,
        sort: SortOption,
        isAscending: Boolean
    ): List<Song> {
        val trackTieBreaker = compareBy<Song> { it.discNumber ?: 1 }
            .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
            .thenBy { it.title.lowercase(Locale.ROOT) }
        return when (sort) {
            SortOption.ARTIST -> {
                val base = compareBy<Song> { it.artist.lowercase(Locale.ROOT) }
                val primary = if (isAscending) base else base.reversed()
                songs.sortedWith(primary.thenBy { it.album.lowercase(Locale.ROOT) }.then(trackTieBreaker))
            }
            SortOption.ALBUM -> {
                val base = compareBy<Song> { it.album.lowercase(Locale.ROOT) }
                val primary = if (isAscending) base else base.reversed()
                songs.sortedWith(primary.then(trackTieBreaker))
            }
            SortOption.TITLE -> {
                val base = compareBy<Song> { it.title.lowercase(Locale.ROOT) }
                    .thenBy { it.artist.lowercase(Locale.ROOT) }
                val primary = if (isAscending) base else base.reversed()
                songs.sortedWith(primary)
            }
            SortOption.DATE_ADDED -> sortFlatSongs(songs, sort, isAscending)
            SortOption.DATE_MODIFIED -> sortFlatSongs(songs, sort, isAscending)
            SortOption.YEAR -> sortFlatSongs(songs, sort, isAscending)
            SortOption.DURATION -> sortFlatSongs(songs, sort, isAscending)
        }
    }

    private fun buildDisplaySections(
        songs: List<Song>,
        sort: SortOption,
        isAscending: Boolean
    ): List<SectionData> {
        val albumSongComparator = compareBy<Song> { it.discNumber ?: 1 }
            .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
            .thenBy { it.title.lowercase(Locale.ROOT) }
        return when (sort) {
            SortOption.ARTIST -> {
                val grouped = songs.groupBy { it.artist }
                val orderedArtists = if (isAscending) {
                    grouped.entries.sortedBy { it.key.lowercase(Locale.ROOT) }
                } else {
                    grouped.entries.sortedByDescending { it.key.lowercase(Locale.ROOT) }
                }
                orderedArtists.map { (artist, artistSongs) ->
                    val albums = artistSongs.groupBy { it.album }
                        .entries
                        .sortedBy { it.key.lowercase(Locale.ROOT) }
                        .map { (albumName, albumSongs) ->
                            val sortedAlbumSongs = albumSongs.sortedWith(albumSongComparator)
                            AlbumData(albumName, sortedAlbumSongs.firstOrNull()?.albumArtUriString, sortedAlbumSongs)
                        }
                    SectionData.ArtistSection("artist_$artist", artist, albums)
                }
            }
            SortOption.ALBUM -> {
                val grouped = songs.groupBy { it.album }
                val orderedAlbums = if (isAscending) {
                    grouped.entries.sortedBy { it.key.lowercase(Locale.ROOT) }
                } else {
                    grouped.entries.sortedByDescending { it.key.lowercase(Locale.ROOT) }
                }
                orderedAlbums.map { (album, albumSongs) ->
                    val sortedAlbumSongs = albumSongs.sortedWith(albumSongComparator)
                    SectionData.AlbumSection(
                        "album_$album",
                        AlbumData(album, sortedAlbumSongs.firstOrNull()?.albumArtUriString, sortedAlbumSongs)
                    )
                }
            }
            SortOption.TITLE,
            SortOption.DATE_ADDED,
            SortOption.DATE_MODIFIED,
            SortOption.YEAR,
            SortOption.DURATION -> listOf(SectionData.FlatList(sortFlatSongs(songs, sort, isAscending)))
        }
    }
}

internal fun sortFlatSongs(
    songs: List<Song>,
    sort: SortOption,
    isAscending: Boolean,
): List<Song> {
    val tieBreaker = compareBy<Song> { it.title.lowercase(Locale.ROOT) }
        .thenBy { it.artist.lowercase(Locale.ROOT) }
    return when (sort) {
        SortOption.DATE_ADDED -> {
            val cmp = compareBy<Song> { it.dateAdded }
            songs.sortedWith((if (isAscending) cmp else cmp.reversed()).then(tieBreaker))
        }
        SortOption.DATE_MODIFIED -> {
            val cmp = compareBy<Song> { it.dateModified }
            songs.sortedWith((if (isAscending) cmp else cmp.reversed()).then(tieBreaker))
        }
        SortOption.YEAR -> {
            // Keep songs with unknown year (<= 0) at the end regardless of direction.
            val known = songs.filter { it.year > 0 }
            val unknown = songs.filter { it.year <= 0 }.sortedWith(tieBreaker)
            val cmp = compareBy<Song> { it.year }
            known.sortedWith((if (isAscending) cmp else cmp.reversed()).then(tieBreaker)) + unknown
        }
        SortOption.DURATION -> {
            val cmp = compareBy<Song> { it.duration }
            songs.sortedWith((if (isAscending) cmp else cmp.reversed()).then(tieBreaker))
        }
        else -> songs.sortedWith(if (isAscending) tieBreaker else tieBreaker.reversed())
    }
}

internal fun formatSortMetadataBadge(song: Song, sortOption: SortOption): String? = when (sortOption) {
    SortOption.YEAR -> song.year.takeIf { it > 0 }?.toString()
    SortOption.DURATION -> formatShortDurationBadge(song.duration)
    SortOption.DATE_ADDED -> formatEpochDateBadge(song.dateAdded)
    SortOption.DATE_MODIFIED -> formatEpochDateBadge(song.dateModified)
    SortOption.ARTIST, SortOption.ALBUM, SortOption.TITLE -> null
}

private fun formatShortDurationBadge(durationMs: Long): String? {
    if (durationMs <= 0L) return null
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

private fun formatEpochDateBadge(rawTimestamp: Long): String? {
    if (rawTimestamp <= 0L) return null
    val epochMs = if (rawTimestamp > 100_000_000_000L) rawTimestamp else rawTimestamp * 1000L
    val formatter = java.text.SimpleDateFormat("MMM d, yy", Locale.getDefault())
    return runCatching { formatter.format(java.util.Date(epochMs)) }.getOrNull()
}

