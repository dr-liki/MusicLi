package com.drliki.MusicLi.data.repository



import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.repository.ArtistImageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.net.toUri
import com.drliki.MusicLi.data.database.FavoritesDao
import com.drliki.MusicLi.data.database.GenreSongCountRow
import com.drliki.MusicLi.data.database.MusicDao
import com.drliki.MusicLi.data.database.PixelPlayerDatabase
import com.drliki.MusicLi.data.database.SearchHistoryDao
import com.drliki.MusicLi.data.database.SearchHistoryEntity
import com.drliki.MusicLi.data.database.toAlbum
import com.drliki.MusicLi.data.database.toArtist
import com.drliki.MusicLi.data.database.toSearchHistoryItem
import com.drliki.MusicLi.data.database.toSong
import com.drliki.MusicLi.data.model.Album
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.Genre
import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.LyricsSourcePreference
import com.drliki.MusicLi.data.model.MusicFolder
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.SearchFilterType
import com.drliki.MusicLi.data.model.SearchHistoryItem
import com.drliki.MusicLi.data.model.SearchResultItem
import com.drliki.MusicLi.data.model.SortOption
import com.drliki.MusicLi.data.model.FolderSource
import com.drliki.MusicLi.data.model.StorageFilter
import com.drliki.MusicLi.data.model.YearGroup
import com.drliki.MusicLi.data.preferences.PlaylistPreferencesRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository
import com.drliki.MusicLi.ui.theme.GenreThemeUtils
import com.drliki.MusicLi.utils.DirectoryFilterUtils
import com.drliki.MusicLi.utils.GenreParser
import com.drliki.MusicLi.utils.LogUtils
import com.drliki.MusicLi.utils.StorageType
import com.drliki.MusicLi.utils.StorageUtils
import com.drliki.MusicLi.utils.lyricsContainPhrase
import com.drliki.MusicLi.utils.normalizeLyricSearchQuery
import com.drliki.MusicLi.utils.toHexString
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.paging.filter
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.SAAVN_SONG_ID_PREFIX
import com.drliki.MusicLi.data.jellyfin.JellyfinRepository
import timber.log.Timber

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MusicRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val searchHistoryDao: SearchHistoryDao,
    private val musicDao: MusicDao,
    private val database: PixelPlayerDatabase,
    private val lyricsRepository: LyricsRepository,
    private val songRepository: SongRepository,
    private val favoritesDao: FavoritesDao,
    private val artistImageRepository: ArtistImageRepository,
    private val folderTreeBuilder: FolderTreeBuilder,
    private val jellyfinRepository: JellyfinRepository? = null,
    private val playbackStatsRepository: PlaybackStatsRepository? = null,
    private val exploreRepository: ExploreRepository? = null,
    private val streamedFavoriteDao: com.drliki.MusicLi.data.database.StreamedFavoriteDao? = null,
) : MusicRepository {

    companion object {
        /** Maximum number of search results to load at once to avoid memory issues with large libraries. */
        private const val SEARCH_RESULTS_LIMIT = 100
        private const val LYRIC_SEARCH_BATCH_SIZE = 32
        private const val UNKNOWN_GENRE_NAME = "Unknown"
        private const val UNKNOWN_GENRE_ID = "unknown"
        /** Songs per by-id query, under SQLite's 999 bound-variable limit. */
        private const val SONGS_BY_ID_BATCH_SIZE = 900
    }

    private val directoryScanMutex = Mutex()
    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val defaultLibraryPagingConfig = PagingConfig(
        pageSize = 50,
        enablePlaceholders = true,
        maxSize = 250
    )
    @Volatile private var prefetchJob: Job? = null
    @Volatile private var currentSongArtistPrefetchJob: Job? = null
    @Volatile private var currentSongArtistPrefetchSongId: Long? = null

    private suspend fun Artist.withFolderArtwork(): Artist {
        if (!customImageUri.isNullOrBlank()) return this
        val folderImage = artistImageRepository.getFolderArtistImageUrl(id, name) ?: return this
        return copy(imageUrl = folderImage)
    }

    private fun Flow<List<Artist>>.withFolderArtwork(): Flow<List<Artist>> =
        combine(this, artistImageRepository.folderArtworkRevision) { artists, _ ->
            artists.map { it.withFolderArtwork() }
        }

    private fun normalizePath(path: String): String =
        runCatching { File(path).canonicalPath }.getOrElse { File(path).absolutePath }

    /** Cached directory filter — recomputed when allowed/blocked dirs preferences change or when the set of song folders changes. */
    data class CachedDirFilter(val allowedParentDirs: List<String> = emptyList(), val applyFilter: Boolean = false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val cachedDirFilter: StateFlow<CachedDirFilter> = combine(
        userPreferencesRepository.allowedDirectoriesFlow,
        userPreferencesRepository.blockedDirectoriesFlow
    ) { allowed, blocked -> allowed to blocked }
        .flatMapLatest { (allowed, blocked) ->
            if (blocked.isEmpty()) {
                // No blocked dirs => no directory filter is applied. Avoid observing the
                // songs table at all in this (common) case.
                flowOf(CachedDirFilter(emptyList(), false))
            } else {
                // Recompute whenever the set of song folders changes (e.g. after a sync),
                // so the filter never freezes at a stale/empty snapshot. Previously this
                // was computed once, eagerly at construction — before the first sync — which
                // on some devices left allowedParentDirs empty while applyFilter stayed true,
                // making queue-building queries (getSongIdsSorted) return nothing and collapse
                // the playback queue to just the tapped song.
                musicDao.getDistinctParentDirectoriesFlow()
                    .distinctUntilChanged()
                    .map { parentDirs ->
                        val (dirs, apply) = DirectoryFilterUtils.computeAllowedParentDirs(
                            allowedDirs = allowed,
                            blockedDirs = blocked,
                            getAllParentDirs = { parentDirs },
                            normalizePath = ::normalizePath
                        )
                        CachedDirFilter(dirs, apply)
                    }
            }
        }
        .stateIn(repositoryScope, SharingStarted.Eagerly, CachedDirFilter())

    private fun List<Artist>.missingImageCandidates(): List<Pair<Long, String>> =
        asSequence()
            .filter { it.effectiveImageUrl.isNullOrBlank() && it.name.isNotBlank() }
            .map { it.id to it.name }
            .distinctBy { (_, name) -> name.trim().lowercase() }
            .toList()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getAudioFiles(): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    musicDao.getAllSongs(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    )
                )
            }.flatMapLatest { it }
        }.map { entities ->
            entities.map { it.toSong() }
        }.distinctUntilChanged().conflate().flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun isLibraryEmpty(): Flow<Boolean> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    musicDao.hasAnySong(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    )
                )
            }.flatMapLatest { it }
        }.map { hasAny -> !hasAny }
            .distinctUntilChanged().conflate().flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedSongs(sortOption: SortOption, storageFilter: com.drliki.MusicLi.data.model.StorageFilter): Flow<PagingData<Song>> {
        return songRepository.getPaginatedSongs(sortOption, storageFilter)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedAlbums(
        sortOption: SortOption,
        storageFilter: StorageFilter,
        minTracks: Int
    ): Flow<PagingData<Album>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    Pager(
                        config = defaultLibraryPagingConfig,
                        pagingSourceFactory = {
                            musicDao.getAlbumsPaginated(
                                allowedParentDirs = allowedParentDirs,
                                applyDirectoryFilter = applyDirectoryFilter,
                                filterMode = storageFilter.toFilterMode(),
                                sortOrder = sortOption.storageKey,
                                minTracks = minTracks
                            )
                        }
                    ).flow
                )
            }.flatMapLatest { it }
        }.map { pagingData ->
            pagingData.map { entity -> entity.toAlbum() }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedArtists(
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): Flow<PagingData<Artist>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.groupByAlbumArtistFlow,
            userPreferencesRepository.minTracksPerArtistFlow,
            artistImageRepository.folderArtworkRevision
        ) { allowedDirs, blockedDirs, groupByAlbumArtist, minTracks, _ ->
            ArtistListConfig(allowedDirs, blockedDirs, groupByAlbumArtist, minTracks)
        }.flatMapLatest { (allowedDirs, blockedDirs, groupByAlbumArtist, minTracks) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    Pager(
                        config = defaultLibraryPagingConfig,
                        pagingSourceFactory = {
                            if (groupByAlbumArtist) {
                                musicDao.getArtistsPaginatedByAlbumArtist(
                                    allowedParentDirs = allowedParentDirs,
                                    applyDirectoryFilter = applyDirectoryFilter,
                                    filterMode = storageFilter.toFilterMode(),
                                    sortOrder = sortOption.storageKey,
                                    minTracks = minTracks
                                )
                            } else {
                                musicDao.getArtistsPaginated(
                                    allowedParentDirs = allowedParentDirs,
                                    applyDirectoryFilter = applyDirectoryFilter,
                                    filterMode = storageFilter.toFilterMode(),
                                    sortOrder = sortOption.storageKey,
                                    minTracks = minTracks
                                )
                            }
                        }
                    ).flow
                )
            }.flatMapLatest { it }
        }.map { pagingData ->
            pagingData.map { entity -> entity.toArtist().withFolderArtwork() }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getPaginatedFavoriteSongs(sortOption: SortOption, storageFilter: StorageFilter): Flow<PagingData<Song>> {
        return songRepository.getPaginatedFavoriteSongs(sortOption, storageFilter)
    }

    override suspend fun getFavoriteSongsOnce(storageFilter: StorageFilter): List<Song> {
        return songRepository.getFavoriteSongsOnce(storageFilter)
    }

    override suspend fun getFavoriteSongsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Song> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getFavoriteSongsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            limit = limit,
            offset = offset
        ).map { it.toSong() }
    }

    override fun getFavoriteSongCountFlow(storageFilter: StorageFilter): Flow<Int> {
        return songRepository.getFavoriteSongCountFlow(storageFilter)
    }

    override fun getSongCountFlow(): Flow<Int> {
        return musicDao.getSongCount().distinctUntilChanged()
    }

    override fun getCloudSongCountFlow(): Flow<Int> {
        return musicDao.getCloudSongCount().distinctUntilChanged()
    }

    override suspend fun getRandomSongs(limit: Int): List<Song> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getRandomSongs(limit, filter.allowedParentDirs, filter.applyFilter).map { it.toSong() }
    }

    override suspend fun getSongsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Song> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getSongsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            limit = limit,
            offset = offset,
            secondarySortOrder = sortOption.resolveSecondarySongSort(
                userPreferencesRepository.songsSecondarySortOptionFlow.first()
            )?.storageKey
        ).map { it.toSong() }
    }

    override suspend fun getAlbumsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter,
        minTracks: Int
    ): List<Album> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getAlbumsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            minTracks = minTracks,
            limit = limit,
            offset = offset
        ).map { it.toAlbum() }
    }

    private data class ArtistListConfig(
        val allowedDirs: Set<String>,
        val blockedDirs: Set<String>,
        val groupByAlbumArtist: Boolean,
        val minTracks: Int
    )

    override suspend fun getArtistsPage(
        limit: Int,
        offset: Int,
        sortOption: SortOption,
        storageFilter: StorageFilter
    ): List<Artist> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        val minTracks = userPreferencesRepository.minTracksPerArtistFlow.first()
        val pageQuery = if (userPreferencesRepository.groupByAlbumArtistFlow.first()) {
            musicDao::getArtistsPageByAlbumArtist
        } else {
            musicDao::getArtistsPage
        }
        pageQuery(
            filter.allowedParentDirs,
            filter.applyFilter,
            storageFilter.toFilterMode(),
            sortOption.storageKey,
            limit,
            offset,
            minTracks
        ).map { it.toArtist().withFolderArtwork() }
    }

    override suspend fun getFirstPlayableSong(): Song? = withContext(Dispatchers.IO) {
        val allowedDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
        val blockedDirs = userPreferencesRepository.blockedDirectoriesFlow.first()
        val (allowedParentDirs, applyDirectoryFilter) =
            computeAllowedDirs(allowedDirs, blockedDirs)
        musicDao.getFirstPlayableSong(
            allowedParentDirs = allowedParentDirs,
            applyDirectoryFilter = applyDirectoryFilter
        )?.toSong()
    }

    /**
     * Compute allowed parent directories by subtracting blocked dirs from all known dirs.
     * Returns Pair(allowedDirs, applyFilter) for use with Room DAO filtered queries.
     */
    private suspend fun computeAllowedDirs(
        allowedDirs: Set<String>,
        blockedDirs: Set<String>
    ): Pair<List<String>, Boolean> {
        return DirectoryFilterUtils.computeAllowedParentDirs(
            allowedDirs = allowedDirs,
            blockedDirs = blockedDirs,
            getAllParentDirs = { musicDao.getDistinctParentDirectories() },
            normalizePath = ::normalizePath
        )
    }

    private fun StorageFilter.toFilterMode(): Int = when (this) {
        StorageFilter.ALL -> 0
        StorageFilter.OFFLINE -> 1
        StorageFilter.ONLINE -> 2
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getAlbums(storageFilter: StorageFilter, minTracks: Int): Flow<List<Album>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParentDirs, applyFilter) = computeAllowedDirs(allowedDirs, blockedDirs)
            musicDao.getAlbums(allowedParentDirs, applyFilter, storageFilter.toFilterMode(), minTracks)
                .map { entities -> entities.map { it.toAlbum() } }
                .distinctUntilChanged()
        }.conflate().flowOn(Dispatchers.IO)
    }

    override fun getAlbumById(id: Long): Flow<Album?> {
        return musicDao.getAlbumById(id).map { it?.toAlbum() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getArtists(storageFilter: StorageFilter): Flow<List<Artist>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParentDirs, applyFilter) = computeAllowedDirs(allowedDirs, blockedDirs)
            musicDao.getArtistsWithSongCountsFiltered(
                allowedParentDirs = allowedParentDirs,
                applyDirectoryFilter = applyFilter,
                filterMode = storageFilter.toFilterMode()
            )
                .distinctUntilChanged()
                .map { entities -> entities.map { it.toArtist() } }
                .withFolderArtwork()
                .map { artists ->
                    val missingImages = artists.missingImageCandidates()
                    if (missingImages.isNotEmpty()) {
                        prefetchJob?.cancel()
                        prefetchJob = repositoryScope.launch {
                            artistImageRepository.prefetchArtistImages(missingImages)
                        }
                    }
                    artists
                }
        }.conflate().flowOn(Dispatchers.IO)
    }

    override fun getSongsForAlbum(albumId: Long): Flow<List<Song>> {
        // MusicDao.getSongsByAlbumId already orders by disc, then track; re-sorting by track
        // alone would interleave the discs of a multi-disc album.
        return musicDao.getSongsByAlbumId(albumId).map { entities ->
            entities.map { it.toSong() }
        }.flowOn(Dispatchers.IO)
    }

    override fun getArtistById(artistId: Long): Flow<Artist?> {
        return combine(
            musicDao.getArtistById(artistId),
            artistImageRepository.folderArtworkRevision
        ) { entity, _ -> entity?.toArtist()?.withFolderArtwork() }.flowOn(Dispatchers.IO)
    }

    override suspend fun getArtistIdByName(name: String): Long? = withContext(Dispatchers.IO) {
        musicDao.getArtistIdByName(name)
    }

    override fun getArtistsForSong(songId: Long): Flow<List<Artist>> {
        return musicDao.getArtistsForSong(songId)
            .map { entities -> entities.map { it.toArtist() } }
            .withFolderArtwork()
            .distinctUntilChanged()
            .onEach { artists ->
                val missingImages = artists.missingImageCandidates()
                if (missingImages.isNotEmpty()) {
                    val isNewSong = currentSongArtistPrefetchSongId != songId
                    if (isNewSong) {
                        currentSongArtistPrefetchJob?.cancel()
                        currentSongArtistPrefetchSongId = songId
                    } else if (currentSongArtistPrefetchJob?.isActive == true) {
                        return@onEach
                    }

                    currentSongArtistPrefetchJob = repositoryScope.launch {
                        artistImageRepository.prefetchArtistImages(missingImages)
                    }
                }
            }
            .flowOn(Dispatchers.IO)
    }

    override fun getSongsForArtist(artistId: Long): Flow<List<Song>> {
        // "Group by Album Artist" only collapses the Artists tab; an artist's songs are the
        // union of their track-artist and album-artist songs in both modes (issues #292/#299).
        return musicDao.getSongsForArtist(artistId)
            .map { entities ->
                entities.map { it.toSong() }
            }.flowOn(Dispatchers.IO)
    }

    override suspend fun getAllUniqueAudioDirectories(): Set<String> = withContext(Dispatchers.IO) {
        LogUtils.d(this, "getAllUniqueAudioDirectories")
        directoryScanMutex.withLock {
            val directories = mutableSetOf<String>()
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DATA} LIKE '%.m4a' OR ${MediaStore.Audio.Media.DATA} LIKE '%.flac')"
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection, selection, null, null
            )?.use { c ->
                val dataColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                while (c.moveToNext()) {
                    File(c.getString(dataColumn)).parent?.let { directories.add(it) }
                }
            }
            LogUtils.i(this, "Found ${directories.size} unique audio directories")
            return@withLock directories
        }
    }

    override fun getAllUniqueAlbumArtUris(): Flow<List<Uri>> {
        return musicDao.getAllUniqueAlbumArtUrisFromSongs().map { uriStrings ->
            uriStrings.mapNotNull { it.toUri() }
        }.flowOn(Dispatchers.IO)
    }

    override fun searchSongs(query: String): Flow<List<Song>> {
        if (query.isBlank()) return flowOf(emptyList())
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    musicDao.searchSongsLimited(
                        query = query,
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter,
                        limit = SEARCH_RESULTS_LIMIT
                    )
                )
            }.flatMapLatest { it }
        }.map { entities ->
            entities.map { it.toSong() }
        }.flowOn(Dispatchers.IO)
    }

    private fun searchSongsByLyrics(query: String): Flow<List<SearchResultItem>> {
        val phrase = normalizeLyricSearchQuery(query)
        if (phrase.isEmpty()) return flowOf(emptyList())

        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            database.invalidationTracker.createFlow("songs", "lyrics", emitInitialState = true)
        ) { allowedDirs, blockedDirs, _ ->
            allowedDirs to blockedDirs
        }.mapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParents, applyFilter) = computeAllowedDirs(allowedDirs, blockedDirs)
            val matchingIds = ArrayList<Long>(SEARCH_RESULTS_LIMIT)
            var afterId = Long.MIN_VALUE
            while (matchingIds.size < SEARCH_RESULTS_LIMIT) {
                val rows = musicDao.getSongLyricSearchBatch(
                    afterId, allowedParents, applyFilter, LYRIC_SEARCH_BATCH_SIZE
                )
                if (rows.isEmpty()) break
                for (row in rows) {
                    currentCoroutineContext().ensureActive()
                    if (lyricsContainPhrase(row.content, phrase)) {
                        matchingIds.add(row.id)
                        if (matchingIds.size == SEARCH_RESULTS_LIMIT) break
                    }
                }
                if (rows.size < LYRIC_SEARCH_BATCH_SIZE) break
                afterId = rows.last().id
            }
            if (matchingIds.isEmpty()) {
                emptyList()
            } else {
                musicDao.getSongsByIdsListSimple(matchingIds)
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                    .map { SearchResultItem.SongItem(it.toSong()) }
            }
        }.flowOn(Dispatchers.IO)
    }

    override fun searchAlbums(query: String, minTracks: Int): Flow<List<Album>> {
        if (query.isBlank()) return flowOf(emptyList())
        return musicDao.searchAlbums(query, emptyList(), false, minTracks).map { entities ->
            entities.map { it.toAlbum() }
        }.flowOn(Dispatchers.IO)
    }

    override fun searchArtists(query: String): Flow<List<Artist>> {
        if (query.isBlank()) return flowOf(emptyList())
        return musicDao.searchArtists(query, emptyList(), false).map { entities ->
            entities.map { it.toArtist() }
        }.withFolderArtwork().flowOn(Dispatchers.IO)
    }

    override suspend fun searchPlaylists(query: String): List<Playlist> {
        if (query.isBlank()) return emptyList()
        return playlistPreferencesRepository.userPlaylistsFlow.first()
            .filter { playlist ->
                playlist.name.contains(query, ignoreCase = true)
            }
    }

    override fun searchAll(query: String, filterType: SearchFilterType): Flow<List<SearchResultItem>> {
        if (query.isBlank()) return flowOf(emptyList())

        fun songs() = searchSongs(query).map { results -> results.map { SearchResultItem.SongItem(it) } }
        fun albums() =
            userPreferencesRepository.minTracksPerAlbumFlow.flatMapLatest { minTracks ->
                searchAlbums(query, minTracks).map { results -> results.map { SearchResultItem.AlbumItem(it) } }
            }
        fun artists() = searchArtists(query).map { results -> results.map { SearchResultItem.ArtistItem(it) } }
        fun playlists() = flow {
            emit(searchPlaylists(query).map { SearchResultItem.PlaylistItem(it) })
        }
        fun years() = searchYears(query).map { results -> results.map { SearchResultItem.YearItem(it) } }

        return when (filterType) {
            SearchFilterType.ALL -> combine(songs(), albums(), artists(), playlists(), years()) { songs, albums, artists, playlists, years ->
                buildList {
                    addAll(songs)
                    addAll(albums)
                    addAll(artists)
                    addAll(playlists)
                    addAll(years)
                }
            }
            SearchFilterType.SONGS -> songs()
            SearchFilterType.ALBUMS -> albums()
            SearchFilterType.ARTISTS -> artists()
            SearchFilterType.PLAYLISTS -> playlists()
            SearchFilterType.YEARS -> years()
            SearchFilterType.LYRICS -> searchSongsByLyrics(query)
        }.flowOn(Dispatchers.Default)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getYearsFlow(storageFilter: StorageFilter): Flow<List<YearGroup>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParentDirs, applyFilter) = computeAllowedDirs(allowedDirs, blockedDirs)
            musicDao.getYearSongRows(
                allowedParentDirs = allowedParentDirs,
                applyDirectoryFilter = applyFilter,
                filterMode = storageFilter.toFilterMode()
            )
                .map(::aggregateYearGroups)
                .distinctUntilChanged()
        }.conflate().flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getSongsForYear(year: Int, storageFilter: StorageFilter): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParentDirs, applyFilter) = computeAllowedDirs(allowedDirs, blockedDirs)
            musicDao.getSongsForYear(
                year = year,
                allowedParentDirs = allowedParentDirs,
                applyDirectoryFilter = applyFilter,
                filterMode = storageFilter.toFilterMode()
            )
                .map { entities -> entities.map { it.toSong() } }
                .distinctUntilChanged()
        }.conflate().flowOn(Dispatchers.IO)
    }

    override fun searchYears(query: String): Flow<List<YearGroup>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return flowOf(emptyList())
        return getYearsFlow(StorageFilter.ALL).map { years ->
            years.filter { matchesYearSearchQuery(it, trimmed) }
        }.flowOn(Dispatchers.Default)
    }

    private fun matchesYearSearchQuery(group: YearGroup, trimmedQuery: String): Boolean {
        if (group.isUnknownYear) {
            return "unknown year".contains(trimmedQuery, ignoreCase = true) ||
                "undated".contains(trimmedQuery, ignoreCase = true)
        }
        val yearStr = group.year.toString()
        val decadeStr = "${group.decade}s"
        val shortDecadeStr = "${(group.decade % 100).toString().padStart(2, '0')}s"
        return yearStr.contains(trimmedQuery, ignoreCase = true) ||
            decadeStr.contains(trimmedQuery, ignoreCase = true) ||
            shortDecadeStr.equals(trimmedQuery, ignoreCase = true)
    }

    override suspend fun addSearchHistoryItem(query: String) {
        withContext(Dispatchers.IO) {
            searchHistoryDao.deleteByQuery(query)
            searchHistoryDao.insert(SearchHistoryEntity(query = query, timestamp = System.currentTimeMillis()))
        }
    }

    override suspend fun getRecentSearchHistory(limit: Int): List<SearchHistoryItem> {
        return withContext(Dispatchers.IO) {
            searchHistoryDao.getRecentSearches(limit).map { it.toSearchHistoryItem() }
        }
    }

    override suspend fun deleteSearchHistoryItemByQuery(query: String) {
        withContext(Dispatchers.IO) {
            searchHistoryDao.deleteByQuery(query)
        }
    }

    override suspend fun clearSearchHistory() {
        withContext(Dispatchers.IO) {
            searchHistoryDao.clearAll()
        }
    }

    override fun getMusicByGenre(genreId: String): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.mockGenresEnabledFlow,
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { mockEnabled, allowedDirs, blockedDirs ->
            Triple(mockEnabled, allowedDirs, blockedDirs)
        }.flatMapLatest { (mockEnabled, allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                val genreName = if (mockEnabled) "Mock" else genreId
                emit(
                    if (genreName.equals(UNKNOWN_GENRE_ID, ignoreCase = true)) {
                        musicDao.getUnknownGenreSongCandidates(
                            noGenreCharacters = GenreParser.noGenreCharacters,
                            allowedParentDirs = allowedParentDirs,
                            applyDirectoryFilter = applyDirectoryFilter
                        ).map { candidates ->
                            candidates.filter { GenreParser.split(it.genre).isEmpty() }
                        }
                    } else {
                        // A song stored as "Alternative; Indie Rock" belongs to both genres, so
                        // the LIKE query only narrows the rows and the split genres decide.
                        musicDao.getSongsWithGenreLike(
                            pattern = GenreParser.likePattern(genreName),
                            allowedParentDirs = allowedParentDirs,
                            applyDirectoryFilter = applyDirectoryFilter
                        ).map { candidates ->
                            candidates.filter { GenreParser.matches(it.genre, genreName) }
                        }
                    }
                )
            }.flatMapLatest { it }
        }.map { entities ->
            entities.map { it.toSong() }
        }.flowOn(Dispatchers.IO)
    }

    override fun getSongsByIds(songIds: List<String>): Flow<List<Song>> {
        if (songIds.isEmpty()) return flowOf(emptyList())
        val longIds = songIds.mapNotNull { it.toLongOrNull() }
        val nonNumericIds = songIds.filter { it.toLongOrNull() == null }.distinct()

        val localFlow = if (longIds.isNotEmpty()) {
            musicDao.getSongsByIds(longIds, emptyList(), false).map { entities ->
                entities.associate { it.id.toString() to it.toSong() }
            }
        } else {
            flowOf(emptyMap())
        }

        if (nonNumericIds.isEmpty()) {
            return localFlow.map { songMap ->
                songIds.mapNotNull { songMap[it] }
            }.flowOn(Dispatchers.IO)
        }

        val navidromeIds = nonNumericIds.filter { it.startsWith("navidrome_") }
            .map { it.removePrefix("navidrome_") }
        val jellyfinIds = nonNumericIds.filter { it.startsWith("jellyfin_") }
            .map { it.removePrefix("jellyfin_") }

        val navidromeFlow = if (navidromeIds.isNotEmpty()) {
            runCatching {
                database.navidromeDao().getSongsByIds(navidromeIds).map { entities ->
                    entities.associate { "navidrome_${it.id}" to it.toSong() }
                }
            }.getOrElse { flowOf(emptyMap()) }
        } else {
            flowOf(emptyMap())
        }

        val jellyfinFlow = if (jellyfinIds.isNotEmpty()) {
            runCatching {
                database.jellyfinDao().getSongsByIds(jellyfinIds).map { entities ->
                    entities.associate { "jellyfin_${it.id}" to it.toSong() }
                }
            }.getOrElse { flowOf(emptyMap()) }
        } else {
            flowOf(emptyMap())
        }

        val snapshotsFlow = playbackStatsRepository?.streamedSnapshotsFlow
            ?.onStart { emit(playbackStatsRepository.readStreamedSongSnapshotsSync()) }
            ?.map { snapshots ->
                nonNumericIds.mapNotNull { id -> snapshots[id]?.toSong()?.let { id to it } }.toMap()
            }
            ?: flowOf(emptyMap())

        return combine(localFlow, navidromeFlow, jellyfinFlow, snapshotsFlow) { localMap, navMap, jfMap, snapMap ->
            songIds.mapNotNull { id ->
                localMap[id] ?: navMap[id] ?: jfMap[id] ?: snapMap[id]
            }
        }.flowOn(Dispatchers.IO)
    }

    override suspend fun getSongByPath(path: String): Song? {
        return withContext(Dispatchers.IO) {
            musicDao.getSongByPath(path)?.toSong()
        }
    }

    override suspend fun invalidateCachesDependentOnAllowedDirectories() {
        Timber.tag("MusicRepo").i("invalidateCachesDependentOnAllowedDirectories called. Reactive flows will update automatically.")
    }

    override suspend fun getAllSongsOnce(): List<Song> = withContext(Dispatchers.IO) {
        val allowedDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
        val blockedDirs = userPreferencesRepository.blockedDirectoriesFlow.first()
        val (allowedParentDirs, applyDirectoryFilter) =
            computeAllowedDirs(allowedDirs, blockedDirs)
        musicDao.getAllSongs(
            allowedParentDirs = allowedParentDirs,
            applyDirectoryFilter = applyDirectoryFilter
        ).first().map { it.toSong() }
    }

    override suspend fun getSongsByIdsOnce(songIds: Collection<String>): List<Song> = withContext(Dispatchers.IO) {
        if (songIds.isEmpty()) return@withContext emptyList()
        val longIds = songIds.mapNotNull { it.toLongOrNull() }
        val nonNumericIds = songIds.filter { it.toLongOrNull() == null }.distinct()

        val localSongs = if (longIds.isNotEmpty()) {
            val allowedDirs = userPreferencesRepository.allowedDirectoriesFlow.first()
            val blockedDirs = userPreferencesRepository.blockedDirectoriesFlow.first()
            val (allowedParentDirs, applyDirectoryFilter) =
                computeAllowedDirs(allowedDirs, blockedDirs)
            // The directory filter runs here rather than in SQL: binding every allowed folder next
            // to each batch of ids can pass SQLite's bound-variable limit on large libraries.
            val allowedParentDirSet = allowedParentDirs.toHashSet()
            longIds.chunked(SONGS_BY_ID_BATCH_SIZE).flatMap { batch ->
                musicDao.getSongsByIds(
                    songIds = batch,
                    allowedParentDirs = emptyList(),
                    applyDirectoryFilter = false
                ).first()
            }.filter { entity ->
                // Same rule as the DAO's filter: cloud songs (negative ids) always pass.
                !applyDirectoryFilter || entity.id < 0 || entity.parentDirectoryPath in allowedParentDirSet
            }.map { it.toSong() }
        } else {
            emptyList()
        }

        if (nonNumericIds.isEmpty()) return@withContext localSongs
        return@withContext localSongs + resolveNonNumericSongsOnce(nonNumericIds)
    }

    private suspend fun resolveNonNumericSongsOnce(nonNumericIds: List<String>): List<Song> {
        val resolved = LinkedHashMap<String, Song>()

        val navidromeIds = nonNumericIds.filter { it.startsWith("navidrome_") }
            .map { it.removePrefix("navidrome_") }
        if (navidromeIds.isNotEmpty()) {
            runCatching {
                database.navidromeDao().getSongsByIds(navidromeIds).first()
            }.getOrNull()?.forEach { entity ->
                val song = entity.toSong()
                resolved[song.id] = song
            }
        }

        val jellyfinIds = nonNumericIds.filter { it.startsWith("jellyfin_") }
            .map { it.removePrefix("jellyfin_") }
        if (jellyfinIds.isNotEmpty()) {
            runCatching {
                database.jellyfinDao().getSongsByIds(jellyfinIds).first()
            }.getOrNull()?.forEach { entity ->
                val song = entity.toSong()
                resolved[song.id] = song
            }
        }

        val unresolvedIds = nonNumericIds.filter { it !in resolved }
        if (unresolvedIds.isNotEmpty()) {
            playbackStatsRepository?.readStreamedSongsByIdsSync(unresolvedIds)?.let { snaps ->
                resolved.putAll(snaps)
            }
        }
        val missingSaavnIds = nonNumericIds.filter { it !in resolved && it.startsWith(SAAVN_SONG_ID_PREFIX) }
        if (missingSaavnIds.isNotEmpty() && exploreRepository != null) {
            val fetchedSongs = mutableListOf<Song>()
            for (fullId in missingSaavnIds) {
                val rawId = fullId.removePrefix(SAAVN_SONG_ID_PREFIX)
                val resolvedSong = runCatching {
                    exploreRepository?.resolveSong(rawId, includeLyrics = false)?.getOrNull()?.toPlayerSong(320)
                }.getOrNull()
                if (resolvedSong != null) {
                    resolved[resolvedSong.id] = resolvedSong
                    fetchedSongs += resolvedSong
                }
            }
            if (fetchedSongs.isNotEmpty()) {
                saveStreamedSongSnapshots(fetchedSongs)
            }
        }
        return resolved.values.toList()
    }

    override suspend fun saveStreamedSongSnapshots(songs: Collection<Song>) {
        val repo = playbackStatsRepository ?: return
        val snapshots = songs.mapNotNull { song ->
            if (song.id.isBlank() || song.id.toLongOrNull() != null || song.title.isBlank()) {
                return@mapNotNull null
            }
            PlaybackStatsRepository.PlayedSongSnapshot(
                songId = song.id,
                title = song.title,
                artist = song.displayArtist,
                album = song.album,
                albumArtist = song.albumArtist,
                genre = song.genre,
                albumArtUriString = song.albumArtUriString,
                contentUriString = song.contentUriString,
                durationMs = song.duration,
                year = song.year,
                mimeType = song.mimeType,
                bitrate = song.bitrate,
                sampleRate = song.sampleRate,
            )
        }
        if (snapshots.isNotEmpty()) {
            val protectedPlaylistIds = runCatching {
                playlistPreferencesRepository.getPlaylistsOnce()
                    .flatMap { it.songIds }
                    .filter { it.toLongOrNull() == null }
                    .toSet()
            }.getOrDefault(emptySet())
            repo.saveStreamedSongSnapshots(snapshots, protectedSongIds = protectedPlaylistIds)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getDistinctAlbumArtSongs(): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    musicDao.getDistinctAlbumArtSongs(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    )
                )
            }.flatMapLatest { it }
        }.map { entities ->
            entities.map { it.toSong() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getHomeMixPreviewSongs(limit: Int): Flow<List<Song>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) =
                    computeAllowedDirs(allowedDirs, blockedDirs)
                emit(
                    musicDao.getHomeMixPreviewSongs(
                        limit = limit,
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter
                    )
                )
            }.flatMapLatest { it }
        }.map { entities ->
            entities.map { it.toSong() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }

    override suspend fun getAllAlbumsOnce(storageFilter: StorageFilter, minTracks: Int): List<Album> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getAlbumsPage(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = SortOption.AlbumTitleAZ.storageKey,
            filterMode = storageFilter.toFilterMode(),
            minTracks = minTracks,
            limit = Int.MAX_VALUE,
            offset = 0
        ).map { it.toAlbum() }
    }

    override suspend fun getAllArtistsOnce(): List<Artist> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getArtistsWithSongCountsFiltered(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            filterMode = StorageFilter.ALL.toFilterMode()
        ).first().map { it.toArtist().withFolderArtwork() }
    }

    override suspend fun setFavoriteStatus(songId: String, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        if (songId.startsWith(SAAVN_SONG_ID_PREFIX)) {
            val sDao = streamedFavoriteDao ?: return@withContext
            if (!isFavorite) {
                sDao.deleteBySongId(songId)
                return@withContext
            }
            if (sDao.getBySongId(songId) != null) return@withContext
            val snapshotSong = playbackStatsRepository
                ?.loadStreamedSongSnapshots()
                ?.get(songId)
                ?.toSong()
                ?: exploreRepository?.resolveSong(songId.removePrefix(SAAVN_SONG_ID_PREFIX))?.getOrNull()
                    ?.toPlayerSong(320)
            if (snapshotSong != null) {
                sDao.upsert(
                    com.drliki.MusicLi.data.database.StreamedFavoriteEntity(
                        songId = snapshotSong.id,
                        provider = com.drliki.MusicLi.data.database.StreamedFavoriteEntity.PROVIDER_JIOSAAVN,
                        title = snapshotSong.title,
                        artist = snapshotSong.artist,
                        albumName = snapshotSong.album,
                        albumArtUri = snapshotSong.albumArtUriString,
                        contentUri = snapshotSong.contentUriString,
                        durationMs = snapshotSong.duration,
                        year = snapshotSong.year,
                        genre = snapshotSong.genre,
                    )
                )
            }
            return@withContext
        }

        val id = songId.toLongOrNull() ?: return@withContext
        val repo = jellyfinRepository
        val jellyfinId = if (id < 0L && repo != null) {
            val contentUri = musicDao.getJellyfinContentUriBySongId(id)
            contentUri?.removePrefix("jellyfin://")
                ?.takeIf { it.isNotBlank() && it != contentUri }
        } else {
            null
        }

        val writeLocalFavorite: suspend () -> Unit = {
            if (isFavorite) {
                favoritesDao.setFavorite(
                    com.drliki.MusicLi.data.database.FavoritesEntity(
                        songId = id,
                        isFavorite = true
                    )
                )
            } else {
                favoritesDao.removeFavorite(id)
            }
        }

        if (jellyfinId != null && repo != null) {
            // Record the account-bound mutation, update Room, and launch the push atomically under
            // localFavoritesMutex; if the Room write fails or is cancelled, clean up immediately so
            // later sync passes are never blocked for this song.
            repo.withLocalFavoriteLock {
                val token = repo.recordLocalFavoriteMutation(jellyfinId, isFavorite)
                var pushLaunched = false
                try {
                    writeLocalFavorite()
                    if (token != null) {
                        repositoryScope.launch {
                            repo.pushFavoriteChange(jellyfinId, isFavorite, token)
                        }
                        pushLaunched = true
                    }
                } finally {
                    if (token != null && !pushLaunched) {
                        repo.clearLocalFavoriteMutation(jellyfinId, isFavorite, token)
                    }
                }
            }
        } else {
            writeLocalFavorite()
        }
    }

    override suspend fun getFavoriteSongIdsOnce(): Set<String> = withContext(Dispatchers.IO) {
        val localIds = favoritesDao.getFavoriteSongIdsOnce().map { it.toString() }
        val streamedIds = streamedFavoriteDao?.getSongIdsOnce().orEmpty()
        (localIds + streamedIds).toSet()
    }

    override fun getFavoriteSongIdsFlow(): Flow<Set<String>> {
        val streamedIdsFlow = streamedFavoriteDao?.getSongIdsFlow() ?: flowOf(emptyList())
        return combine(favoritesDao.getFavoriteSongIds(), streamedIdsFlow) { localIds, streamedIds ->
            buildSet(localIds.size + streamedIds.size) {
                localIds.forEach { add(it.toString()) }
                addAll(streamedIds)
            }
        }.distinctUntilChanged()
    }

    override fun getStreamedFavoritesFlow(): Flow<List<Song>> {
        val sDao = streamedFavoriteDao ?: return flowOf(emptyList())
        return sDao.getAllFlow()
            .map { entities -> entities.map { it.toSong() } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)
    }

    override suspend fun getStreamedFavoritesOnce(): List<Song> = withContext(Dispatchers.IO) {
        streamedFavoriteDao?.getAllOnce().orEmpty().map { it.toSong() }
    }

    override suspend fun setStreamedFavorite(song: Song, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        val sDao = streamedFavoriteDao ?: return@withContext
        if (isFavorite) {
            sDao.upsert(
                com.drliki.MusicLi.data.database.StreamedFavoriteEntity(
                    songId = song.id,
                    provider = com.drliki.MusicLi.data.database.StreamedFavoriteEntity.PROVIDER_JIOSAAVN,
                    title = song.title,
                    artist = song.artist,
                    albumName = song.album,
                    albumArtUri = song.albumArtUriString,
                    contentUri = song.contentUriString,
                    durationMs = song.duration,
                    year = song.year,
                    genre = song.genre,
                )
            )
            runCatching {
                playbackStatsRepository?.saveStreamedSongSnapshots(
                    snapshots = listOf(
                        com.drliki.MusicLi.data.stats.PlaybackStatsRepository.PlayedSongSnapshot(
                            songId = song.id,
                            title = song.title,
                            artist = song.artist,
                            album = song.album,
                            albumArtist = song.albumArtist,
                            genre = song.genre,
                            albumArtUriString = song.albumArtUriString,
                            contentUriString = song.contentUriString,
                            durationMs = song.duration,
                            year = song.year,
                            mimeType = song.mimeType,
                            bitrate = song.bitrate,
                            sampleRate = song.sampleRate,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    ),
                    protectedSongIds = setOf(song.id),
                )
            }
        } else {
            sDao.deleteBySongId(song.id)
        }
    }

    override suspend fun toggleFavoriteStatus(songId: String): Boolean = withContext(Dispatchers.IO) {
        if (songId.startsWith(SAAVN_SONG_ID_PREFIX)) {
            val sDao = streamedFavoriteDao ?: return@withContext false
            val isFav = sDao.getBySongId(songId) != null
            val newFav = !isFav
            setFavoriteStatus(songId, newFav)
            return@withContext newFav
        }
        val id = songId.toLongOrNull() ?: return@withContext false
        val isFav = favoritesDao.isFavorite(id) ?: false
        val newFav = !isFav
        setFavoriteStatus(songId, newFav)
        return@withContext newFav
    }

    override fun getSong(songId: String): Flow<Song?> {
        val longId = songId.toLongOrNull()
        return if (longId != null) {
            musicDao.getSongById(longId).map { it?.toSong() }.flowOn(Dispatchers.IO)
        } else {
            flowOf(null)
        }
    }

    override fun getGenres(): Flow<List<Genre>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow
        ) { allowedDirs, blockedDirs ->
            allowedDirs to blockedDirs
        }.flatMapLatest { (allowedDirs, blockedDirs) ->
            val (allowedParentDirs, applyDirectoryFilter) =
                computeAllowedDirs(allowedDirs, blockedDirs)
            combine(
                musicDao.getGenreSongCounts(
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter
                ),
                musicDao.getGenreArtworkRows(
                    allowedParentDirs = allowedParentDirs,
                    applyDirectoryFilter = applyDirectoryFilter
                )
            ) { countRows, artworkRows ->
                buildGenres(countRows, collectGenreArtworkMap(artworkRows))
            }
        }.conflate().flowOn(Dispatchers.IO)
    }

    /**
     * Turns per-value song counts into one [Genre] per split genre, sorted by name with Unknown
     * last. A song tagged "House; Electronic" counts towards both House and Electronic.
     */
    private fun buildGenres(
        rows: List<GenreSongCountRow>,
        artworkMap: Map<String, List<String>> = emptyMap()
    ): List<Genre> {
        val songCounts = LinkedHashMap<String, Int>()
        // Spellings seen per genre key with their song counts; the most used one names the genre.
        val spellings = HashMap<String, LinkedHashMap<String, Int>>()
        var unknownSongCount = 0
        rows.forEach { row ->
            val names = GenreParser.split(row.genre)
            if (names.isEmpty()) {
                unknownSongCount += row.songCount
                return@forEach
            }
            names.forEach { name ->
                val key = GenreParser.key(name)
                songCounts[key] = (songCounts[key] ?: 0) + row.songCount
                spellings.getOrPut(key) { LinkedHashMap() }.merge(name, row.songCount, Int::plus)
            }
        }

        val knownGenres = songCounts.map { (key, songCount) ->
            val name = spellings.getValue(key).maxBy { it.value }.key
            buildGenre(name).copy(
                songCount = songCount,
                artworkUris = artworkMap[key].orEmpty()
            )
        }.sortedBy { it.name.lowercase(Locale.ROOT) }

        return if (unknownSongCount > 0) {
            knownGenres + buildGenre(UNKNOWN_GENRE_NAME).copy(
                songCount = unknownSongCount,
                artworkUris = artworkMap[UNKNOWN_GENRE_ID].orEmpty()
            )
        } else {
            knownGenres
        }
    }

    private fun buildGenre(genreName: String): Genre {
        val id = if (genreName.equals(UNKNOWN_GENRE_NAME, ignoreCase = true)) {
            UNKNOWN_GENRE_ID
        } else {
            GenreParser.key(genreName)
        }
        val lightThemeColor = GenreThemeUtils.getGenreThemeColor(id, isDark = false)
        val darkThemeColor = GenreThemeUtils.getGenreThemeColor(id, isDark = true)
        return Genre(
            id = id,
            name = genreName,
            lightColorHex = lightThemeColor.container.toHexString(),
            onLightColorHex = lightThemeColor.onContainer.toHexString(),
            darkColorHex = darkThemeColor.container.toHexString(),
            onDarkColorHex = darkThemeColor.onContainer.toHexString()
        )
    }

    override suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference,
        forceRefresh: Boolean
    ): Lyrics? {
        return lyricsRepository.getLyrics(song, sourcePreference, forceRefresh)
    }

    override suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>? {
        return lyricsRepository.getStoredLyrics(song)
    }

    /**
     * Fetches a song's lyrics from the LRCLIB API, persists them in the database
     * and returns them as a parsed Lyrics object.
     *
     * @param song The song to look up lyrics for.
     * @return A Result object containing the Lyrics object if found, or an error.
     */
    override suspend fun getLyricsFromRemote(song: Song): Result<Pair<Lyrics, String>> {
        return lyricsRepository.fetchFromRemote(song)
    }

    override suspend fun searchRemoteLyrics(song: Song): Result<Pair<String, List<LyricsSearchResult>>> {
        return lyricsRepository.searchRemote(song)
    }

    override suspend fun searchRemoteLyricsByQuery(title: String, artist: String?): Result<Pair<String, List<LyricsSearchResult>>> {
        return lyricsRepository.searchRemoteByQuery(title, artist)
    }

    override suspend fun updateLyrics(songId: String, lyrics: String) {
        lyricsRepository.updateLyrics(songId, lyrics)
    }

    override suspend fun saveRemoteLyricsSelection(songId: String, result: LyricsSearchResult) {
        lyricsRepository.saveRemoteLyricsSelection(songId, result)
    }

    override suspend fun resetLyrics(songId: String) {
        lyricsRepository.resetLyrics(songId)
    }

    override suspend fun resetAllLyrics() {
        lyricsRepository.resetAllLyrics()
    }

    override fun getMusicFolders(storageFilter: StorageFilter): Flow<List<MusicFolder>> {
        return combine(
            userPreferencesRepository.allowedDirectoriesFlow,
            userPreferencesRepository.blockedDirectoriesFlow,
            userPreferencesRepository.isFolderFilterActiveFlow,
            userPreferencesRepository.foldersSourceFlow
        ) { allowedDirs, blockedDirs, isFolderFilterActive, folderSource ->
            FolderFlowConfig(
                allowedDirs = allowedDirs,
                blockedDirs = blockedDirs,
                isFolderFilterActive = isFolderFilterActive,
                folderSource = folderSource
            )
        }.flatMapLatest { config ->
            flow {
                val (allowedParentDirs, applyDirectoryFilter) = computeAllowedDirs(
                    allowedDirs = config.allowedDirs,
                    blockedDirs = config.blockedDirs
                )
                emit(
                    musicDao.getFolderSongs(
                        allowedParentDirs = allowedParentDirs,
                        applyDirectoryFilter = applyDirectoryFilter,
                        filterMode = storageFilter.toFilterMode()
                    ).map { folderSongs ->
                        folderTreeBuilder.buildFolderTree(
                            folderSongs = folderSongs,
                            allowedDirs = config.allowedDirs,
                            blockedDirs = config.blockedDirs,
                            isFolderFilterActive = config.isFolderFilterActive,
                            folderSource = config.folderSource,
                            context = context
                        )
                    }
                )
            }.flatMapLatest { it }
        }.conflate().flowOn(Dispatchers.IO)
    }

    private data class FolderFlowConfig(
        val allowedDirs: Set<String>,
        val blockedDirs: Set<String>,
        val isFolderFilterActive: Boolean,
        val folderSource: FolderSource
    )

    override suspend fun deleteById(id: Long) {
        musicDao.deleteById(id)
    }

    override suspend fun getSongIdsSorted(
        sortOption: SortOption,
        storageFilter: com.drliki.MusicLi.data.model.StorageFilter
    ): List<Long> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getSongIdsSorted(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode(),
            secondarySortOrder = sortOption.resolveSecondarySongSort(
                userPreferencesRepository.songsSecondarySortOptionFlow.first()
            )?.storageKey
        )
    }

    override suspend fun getFavoriteSongIdsSorted(
        sortOption: SortOption,
        storageFilter: com.drliki.MusicLi.data.model.StorageFilter
    ): List<Long> = withContext(Dispatchers.IO) {
        val filter = cachedDirFilter.value
        musicDao.getFavoriteSongIdsSorted(
            allowedParentDirs = filter.allowedParentDirs,
            applyDirectoryFilter = filter.applyFilter,
            sortOrder = sortOption.storageKey,
            filterMode = storageFilter.toFilterMode()
        )
    }

    override suspend fun getSongIdByContentUri(contentUri: String): Long? =
        withContext(Dispatchers.IO) {
            musicDao.getSongIdByContentUri(contentUri)
        }

    override suspend fun resolvePlaylistSongsForQueue(playlistId: String): List<Song>? =
        withContext(Dispatchers.IO) {
            val playlist = playlistPreferencesRepository.userPlaylistsFlow.first()
                .firstOrNull { it.id == playlistId }
                ?: return@withContext null
            if (playlist.songIds.isEmpty()) return@withContext emptyList()
            val byId = getSongsByIdsOnce(playlist.songIds).associateBy { it.id }
            playlist.songIds.mapNotNull { id -> byId[id] }
        }

}
