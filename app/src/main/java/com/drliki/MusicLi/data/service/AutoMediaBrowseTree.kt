package com.drliki.MusicLi.data.service

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.database.EngagementDao
import com.drliki.MusicLi.data.model.Album
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.Genre
import com.drliki.MusicLi.data.model.MusicFolder
import com.drliki.MusicLi.data.model.Playlist
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.model.StorageFilter
import com.drliki.MusicLi.data.preferences.PlaylistPreferencesRepository
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import com.drliki.MusicLi.data.repository.MusicRepository
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.utils.MediaItemBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides a browsable and searchable Media3 library tree for Android Auto and external media browsers.
 */
@Singleton
class AutoMediaBrowseTree @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val engagementDao: EngagementDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val multiQueueRepository: MultiQueueRepository,
) {
    data class ContextualMediaId(
        val containerId: String,
        val songId: String,
    )

    companion object {
        const val ROOT_ID = "auto_root"
        const val SAVED_QUEUES_ID = "auto_saved_queues"
        const val MIXES_ID = "auto_mixes"
        const val RECENTS_ID = "auto_recents"
        const val LIKED_ID = "auto_liked"
        const val ALBUMS_ID = "auto_albums"
        const val ARTISTS_ID = "auto_artists"
        const val PLAYLISTS_ID = "auto_playlists"
        const val GENRES_ID = "auto_genres"
        const val FOLDERS_ID = "auto_folders"
        const val ALL_SONGS_ID = "auto_all_songs"

        const val DAILY_MIX_ID = "auto_daily_mix"
        const val YOUR_MIX_ID = "auto_your_mix"
        const val RECENTLY_ADDED_ID = "auto_recently_added"
        const val SHUFFLE_ALL_ID = "auto_shuffle_all"

        const val ALBUM_PREFIX = "auto_album:"
        const val ARTIST_PREFIX = "auto_artist:"
        const val PLAYLIST_PREFIX = "auto_playlist:"
        const val GENRE_PREFIX = "auto_genre:"
        const val FOLDER_PREFIX = "auto_folder:"
        const val SAVED_QUEUE_PREFIX = "auto_queue:"
        const val SHUFFLE_PREFIX = "auto_shuffle:"
        const val CONTEXT_PREFIX = "auto_ctx|"

        internal const val CONTENT_STYLE_SUPPORTED_KEY =
            "android.media.browse.CONTENT_STYLE_SUPPORTED"
        internal const val CONTENT_STYLE_BROWSABLE_HINT_KEY =
            "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        internal const val CONTENT_STYLE_PLAYABLE_HINT_KEY =
            "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
        internal const val CONTENT_STYLE_LIST_VALUE = 1
        internal const val CONTENT_STYLE_GRID_VALUE = 2

        private const val RECENTLY_PLAYED_LIMIT = 100
        private const val RECENTLY_ADDED_LIMIT = 100

        internal fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
            if (items.isEmpty() || page < 0 || pageSize <= 0) return items
            val fromIndex = (page.toLong() * pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
            val toIndex = (fromIndex.toLong() + pageSize.toLong()).coerceAtMost(items.size.toLong()).toInt()
            return items.subList(fromIndex, toIndex)
        }

        internal fun isContainerId(mediaId: String): Boolean {
            return mediaId == ROOT_ID ||
                mediaId == SAVED_QUEUES_ID ||
                mediaId == MIXES_ID ||
                mediaId == RECENTS_ID ||
                mediaId == LIKED_ID ||
                mediaId == ALBUMS_ID ||
                mediaId == ARTISTS_ID ||
                mediaId == PLAYLISTS_ID ||
                mediaId == GENRES_ID ||
                mediaId == FOLDERS_ID ||
                mediaId == ALL_SONGS_ID ||
                mediaId == DAILY_MIX_ID ||
                mediaId == YOUR_MIX_ID ||
                mediaId == RECENTLY_ADDED_ID ||
                mediaId == SHUFFLE_ALL_ID ||
                mediaId.startsWith(ALBUM_PREFIX) ||
                mediaId.startsWith(ARTIST_PREFIX) ||
                mediaId.startsWith(PLAYLIST_PREFIX) ||
                mediaId.startsWith(GENRE_PREFIX) ||
                mediaId.startsWith(FOLDER_PREFIX) ||
                mediaId.startsWith(SHUFFLE_PREFIX)
        }

        internal fun buildContextualMediaId(containerId: String, songId: String): String {
            val encodedContainer = URLEncoder.encode(containerId, StandardCharsets.UTF_8.name())
            return "$CONTEXT_PREFIX$encodedContainer|$songId"
        }

        internal fun parseContextualMediaId(mediaId: String): ContextualMediaId? {
            if (!mediaId.startsWith(CONTEXT_PREFIX)) return null
            val remainder = mediaId.removePrefix(CONTEXT_PREFIX)
            val separatorIndex = remainder.indexOf('|')
            if (separatorIndex <= 0 || separatorIndex >= remainder.lastIndex) return null
            val encodedContainer = remainder.substring(0, separatorIndex)
            val songId = remainder.substring(separatorIndex + 1)
            val decodedContainer = runCatching {
                URLDecoder.decode(encodedContainer, StandardCharsets.UTF_8.name())
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
            if (songId.isBlank()) return null
            return ContextualMediaId(containerId = decodedContainer, songId = songId)
        }

        internal fun isLocalSong(song: Song): Boolean {
            return song.id.toLongOrNull() != null &&
                !song.contentUriString.startsWith("http", ignoreCase = true)
        }
    }

    @OptIn(UnstableApi::class)
    fun getLibraryRootParams(
        incomingParams: MediaLibraryService.LibraryParams? = null
    ): MediaLibraryService.LibraryParams {
        val extras = Bundle(incomingParams?.extras ?: Bundle.EMPTY).apply {
            putBoolean(CONTENT_STYLE_SUPPORTED_KEY, true)
            putInt(CONTENT_STYLE_BROWSABLE_HINT_KEY, CONTENT_STYLE_LIST_VALUE)
            putInt(CONTENT_STYLE_PLAYABLE_HINT_KEY, CONTENT_STYLE_LIST_VALUE)
        }
        return MediaLibraryService.LibraryParams.Builder()
            .setOffline(incomingParams?.isOffline ?: false)
            .setRecent(incomingParams?.isRecent ?: false)
            .setSuggested(incomingParams?.isSuggested ?: false)
            .setExtras(extras)
            .build()
    }

    fun getLibraryRootItem(): MediaItem {
        val rootTitle = runCatching { context.getString(R.string.app_name) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "MusicLi"
        return buildFolderItem(
            mediaId = ROOT_ID,
            title = rootTitle,
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        )
    }

    suspend fun getChildren(
        parentId: String,
        page: Int,
        pageSize: Int
    ): LibraryResult<ImmutableList<MediaItem>> {
        val offlineOnly = isOfflineOnly()
        val storageFilter = if (offlineOnly) StorageFilter.OFFLINE else StorageFilter.ALL
        val items: List<MediaItem> = when {
            parentId == ROOT_ID -> paginate(rootCategories(), page, pageSize)
            parentId == SAVED_QUEUES_ID -> {
                val queues = multiQueueRepository.getAllQueuesOnce()
                    .filter { it.trackCount > 0 }
                    .filter { summary -> !offlineOnly || !summary.hasStreamingItems }
                paginate(queues, page, pageSize).map(::buildSavedQueueItem)
            }
            parentId == MIXES_ID -> paginate(mixCategories(), page, pageSize)
            parentId == RECENTS_ID -> paginateSongsWithShuffleHeader(
                songs = loadRecentlyPlayedSongs(offlineOnly),
                containerId = RECENTS_ID,
                page = page,
                pageSize = pageSize,
            )
            parentId == LIKED_ID -> paginateSongsWithShuffleHeader(
                songs = musicRepository.getFavoriteSongsOnce(storageFilter).filterIfOffline(offlineOnly),
                containerId = LIKED_ID,
                page = page,
                pageSize = pageSize,
            )
            parentId == DAILY_MIX_ID -> paginateSongsWithShuffleHeader(
                songs = loadMixSongs(userPreferencesRepository.dailyMixSongIdsFlow.first(), offlineOnly),
                containerId = DAILY_MIX_ID,
                page = page,
                pageSize = pageSize,
            )
            parentId == YOUR_MIX_ID -> paginateSongsWithShuffleHeader(
                songs = loadMixSongs(userPreferencesRepository.yourMixSongIdsFlow.first(), offlineOnly),
                containerId = YOUR_MIX_ID,
                page = page,
                pageSize = pageSize,
            )
            parentId == RECENTLY_ADDED_ID -> paginateSongsWithShuffleHeader(
                songs = loadRecentlyAddedSongs(offlineOnly),
                containerId = RECENTLY_ADDED_ID,
                page = page,
                pageSize = pageSize,
            )
            parentId == ALBUMS_ID -> {
                val albums = musicRepository.getAlbums(storageFilter).first()
                paginate(albums, page, pageSize).map(::buildAlbumItem)
            }
            parentId == ARTISTS_ID -> {
                val artists = musicRepository.getArtists(storageFilter).first()
                paginate(artists, page, pageSize).map(::buildArtistItem)
            }
            parentId == PLAYLISTS_ID -> {
                val playlists = loadAccessiblePlaylists(offlineOnly)
                paginate(playlists, page, pageSize).map(::buildPlaylistItem)
            }
            parentId == GENRES_ID -> {
                val genres = musicRepository.getGenres().first()
                paginate(genres, page, pageSize).map(::buildGenreItem)
            }
            parentId == FOLDERS_ID -> {
                val folders = collectLeafFolders(musicRepository.getMusicFolders(storageFilter).first())
                paginate(folders, page, pageSize).map(::buildMusicFolderItem)
            }
            parentId == ALL_SONGS_ID -> paginateSongsWithShuffleHeader(
                songs = musicRepository.getAllSongsOnce().filterIfOffline(offlineOnly),
                containerId = ALL_SONGS_ID,
                page = page,
                pageSize = pageSize,
            )
            parentId.startsWith(ALBUM_PREFIX) -> {
                val albumId = parentId.removePrefix(ALBUM_PREFIX).toLongOrNull()
                    ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                val songs = musicRepository.getSongsForAlbum(albumId).first().filterIfOffline(offlineOnly)
                paginateSongsWithShuffleHeader(
                    songs = songs,
                    containerId = parentId,
                    page = page,
                    pageSize = pageSize,
                )
            }
            parentId.startsWith(ARTIST_PREFIX) -> {
                val artistId = parentId.removePrefix(ARTIST_PREFIX).toLongOrNull()
                    ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                val songs = musicRepository.getSongsForArtist(artistId).first().filterIfOffline(offlineOnly)
                paginateSongsWithShuffleHeader(
                    songs = songs,
                    containerId = parentId,
                    page = page,
                    pageSize = pageSize,
                )
            }
            parentId.startsWith(PLAYLIST_PREFIX) -> {
                val playlistId = parentId.removePrefix(PLAYLIST_PREFIX)
                val playlist = playlistPreferencesRepository.userPlaylistsFlow.first()
                    .firstOrNull { it.id == playlistId }
                    ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                val songs = loadOrderedPlaylistSongs(playlist, offlineOnly)
                paginateSongsWithShuffleHeader(
                    songs = songs,
                    containerId = parentId,
                    playlistId = playlist.id,
                    page = page,
                    pageSize = pageSize,
                )
            }
            parentId.startsWith(GENRE_PREFIX) -> {
                val genreName = parentId.removePrefix(GENRE_PREFIX)
                val songs = musicRepository.getMusicByGenre(genreName).first().filterIfOffline(offlineOnly)
                paginateSongsWithShuffleHeader(
                    songs = songs,
                    containerId = parentId,
                    page = page,
                    pageSize = pageSize,
                )
            }
            parentId.startsWith(FOLDER_PREFIX) -> {
                val folderPath = parentId.removePrefix(FOLDER_PREFIX)
                val folder = collectLeafFolders(musicRepository.getMusicFolders(storageFilter).first())
                    .firstOrNull { it.path == folderPath }
                    ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                paginateSongsWithShuffleHeader(
                    songs = folder.songs.filterIfOffline(offlineOnly),
                    containerId = parentId,
                    page = page,
                    pageSize = pageSize,
                )
            }
            else -> return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }
        return LibraryResult.ofItemList(ImmutableList.copyOf(items), null)
    }

    suspend fun getOriginOsFavoriteSongs(limit: Int = 500): List<MediaItem> {
        val offlineOnly = isOfflineOnly()
        val storageFilter = if (offlineOnly) StorageFilter.OFFLINE else StorageFilter.ALL
        return musicRepository.getFavoriteSongsOnce(storageFilter)
            .filterIfOffline(offlineOnly)
            .take(limit)
            .map { song ->
                buildPlayableSongItem(
                    song = song,
                    mediaIdOverride = buildContextualMediaId(LIKED_ID, song.id),
                )
            }
    }

    suspend fun getOriginOsLocalSongs(limit: Int = 500): List<MediaItem> {
        return musicRepository.getAllSongsOnce()
            .filter(::isLocalSong)
            .take(limit)
            .map { song ->
                buildPlayableSongItem(
                    song = song,
                    mediaIdOverride = buildContextualMediaId(ALL_SONGS_ID, song.id),
                )
            }
    }

    suspend fun getItem(mediaId: String): LibraryResult<MediaItem> {
        rootCategories().firstOrNull { it.mediaId == mediaId }?.let {
            return LibraryResult.ofItem(it, null)
        }
        mixCategories().firstOrNull { it.mediaId == mediaId }?.let {
            return LibraryResult.ofItem(it, null)
        }
        if (mediaId == ROOT_ID) {
            return LibraryResult.ofItem(getLibraryRootItem(), null)
        }
        if (mediaId.startsWith(SAVED_QUEUE_PREFIX)) {
            val queueId = mediaId.removePrefix(SAVED_QUEUE_PREFIX)
            val summary = multiQueueRepository.getQueueSummary(queueId)
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            return LibraryResult.ofItem(buildSavedQueueItem(summary), null)
        }
        if (mediaId.startsWith(SHUFFLE_PREFIX)) {
            return LibraryResult.ofItem(
                buildPlayableContainerItem(
                    mediaId = mediaId,
                    title = "Shuffle",
                    subtitle = "Play in random order",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                ),
                null
            )
        }
        if (mediaId.startsWith(ALBUM_PREFIX)) {
            val albumId = mediaId.removePrefix(ALBUM_PREFIX).toLongOrNull()
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            val album = musicRepository.getAllAlbumsOnce().firstOrNull { it.id == albumId }
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            return LibraryResult.ofItem(buildAlbumItem(album), null)
        }
        if (mediaId.startsWith(ARTIST_PREFIX)) {
            val artistId = mediaId.removePrefix(ARTIST_PREFIX).toLongOrNull()
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            val artist = musicRepository.getAllArtistsOnce().firstOrNull { it.id == artistId }
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            return LibraryResult.ofItem(buildArtistItem(artist), null)
        }
        if (mediaId.startsWith(PLAYLIST_PREFIX)) {
            val playlistId = mediaId.removePrefix(PLAYLIST_PREFIX)
            val playlist = playlistPreferencesRepository.userPlaylistsFlow.first()
                .firstOrNull { it.id == playlistId }
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            return LibraryResult.ofItem(buildPlaylistItem(playlist), null)
        }
        if (mediaId.startsWith(GENRE_PREFIX)) {
            val genreName = mediaId.removePrefix(GENRE_PREFIX)
            val genre = musicRepository.getGenres().first().firstOrNull { it.name == genreName || it.id == genreName }
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            return LibraryResult.ofItem(buildGenreItem(genre), null)
        }
        if (mediaId.startsWith(FOLDER_PREFIX)) {
            val folderPath = mediaId.removePrefix(FOLDER_PREFIX)
            val folder = collectLeafFolders(musicRepository.getMusicFolders().first())
                .firstOrNull { it.path == folderPath }
                ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            return LibraryResult.ofItem(buildMusicFolderItem(folder), null)
        }
        val actualSongId = parseContextualMediaId(mediaId)?.songId ?: mediaId
        val song = musicRepository.getSongsByIdsOnce(listOf(actualSongId)).firstOrNull()
            ?: return LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        return LibraryResult.ofItem(buildPlayableSongItem(song), null)
    }

    suspend fun searchCount(query: String): Int {
        val clean = query.trim()
        if (clean.isEmpty()) return 0
        return collectSearchResults(clean).size
    }

    suspend fun getSearchResult(
        query: String,
        page: Int,
        pageSize: Int
    ): LibraryResult<ImmutableList<MediaItem>> {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return LibraryResult.ofItemList(ImmutableList.of(), null)
        }
        val items = paginate(collectSearchResults(clean), page, pageSize)
        return LibraryResult.ofItemList(ImmutableList.copyOf(items), null)
    }

    suspend fun expandContainerSongs(containerMediaId: String): List<Pair<Song, String?>>? {
        if (containerMediaId.startsWith(SHUFFLE_PREFIX)) {
            val targetContainerId = containerMediaId.removePrefix(SHUFFLE_PREFIX)
            return expandContainerSongs(targetContainerId)?.shuffled()
        }
        val offlineOnly = isOfflineOnly()
        val storageFilter = if (offlineOnly) StorageFilter.OFFLINE else StorageFilter.ALL
        return when {
            containerMediaId == RECENTS_ID -> loadRecentlyPlayedSongs(offlineOnly).map { it to null }
            containerMediaId == LIKED_ID ->
                musicRepository.getFavoriteSongsOnce(storageFilter).filterIfOffline(offlineOnly).map { it to null }
            containerMediaId == ALL_SONGS_ID ->
                musicRepository.getAllSongsOnce().filterIfOffline(offlineOnly).map { it to null }
            containerMediaId == DAILY_MIX_ID ->
                loadMixSongs(userPreferencesRepository.dailyMixSongIdsFlow.first(), offlineOnly).map { it to null }
            containerMediaId == YOUR_MIX_ID ->
                loadMixSongs(userPreferencesRepository.yourMixSongIdsFlow.first(), offlineOnly).map { it to null }
            containerMediaId == RECENTLY_ADDED_ID ->
                loadRecentlyAddedSongs(offlineOnly).map { it to null }
            containerMediaId == SHUFFLE_ALL_ID ->
                musicRepository.getAllSongsOnce().filterIfOffline(offlineOnly).shuffled().map { it to null }
            containerMediaId.startsWith(ALBUM_PREFIX) -> {
                val albumId = containerMediaId.removePrefix(ALBUM_PREFIX).toLongOrNull() ?: return null
                musicRepository.getSongsForAlbum(albumId).first().filterIfOffline(offlineOnly).map { it to null }
            }
            containerMediaId.startsWith(ARTIST_PREFIX) -> {
                val artistId = containerMediaId.removePrefix(ARTIST_PREFIX).toLongOrNull() ?: return null
                musicRepository.getSongsForArtist(artistId).first().filterIfOffline(offlineOnly).map { it to null }
            }
            containerMediaId.startsWith(PLAYLIST_PREFIX) -> {
                val playlistId = containerMediaId.removePrefix(PLAYLIST_PREFIX)
                val playlist = playlistPreferencesRepository.userPlaylistsFlow.first()
                    .firstOrNull { it.id == playlistId } ?: return null
                loadOrderedPlaylistSongs(playlist, offlineOnly).map { it to playlist.id }
            }
            containerMediaId.startsWith(GENRE_PREFIX) -> {
                val genreName = containerMediaId.removePrefix(GENRE_PREFIX)
                musicRepository.getMusicByGenre(genreName).first().filterIfOffline(offlineOnly).map { it to null }
            }
            containerMediaId.startsWith(FOLDER_PREFIX) -> {
                val folderPath = containerMediaId.removePrefix(FOLDER_PREFIX)
                val folder = collectLeafFolders(musicRepository.getMusicFolders(storageFilter).first())
                    .firstOrNull { it.path == folderPath } ?: return null
                folder.songs.filterIfOffline(offlineOnly).map { it to null }
            }
            else -> null
        }
    }

    internal suspend fun isOfflineOnly(): Boolean =
        runCatching { userPreferencesRepository.androidAutoOfflineOnlyFlow.first() }.getOrDefault(false)

    private suspend fun collectSearchResults(query: String): List<MediaItem> {
        val offlineOnly = isOfflineOnly()
        val results = mutableListOf<MediaItem>()

        val playlists = musicRepository.searchPlaylists(query)
        val filteredPlaylists = if (offlineOnly) {
            playlists.filter { playlist -> playlist.songIds.any { it.toLongOrNull() != null } }
        } else {
            playlists
        }
        filteredPlaylists.take(5).forEach { results.add(buildPlaylistItem(it)) }

        val artists = musicRepository.searchArtists(query).first()
        artists.take(5).forEach { results.add(buildArtistItem(it)) }

        val albums = musicRepository.searchAlbums(query, minTracks = 1).first()
        albums.take(5).forEach { results.add(buildAlbumItem(it)) }

        val songs = musicRepository.searchSongs(query).first().filterIfOffline(offlineOnly)
        songs.forEach { results.add(buildPlayableSongItem(it)) }
        return results
    }

    private suspend fun loadRecentlyPlayedSongs(offlineOnly: Boolean): List<Song> {
        val recentIds = engagementDao.getRecentlyPlayedSongs(RECENTLY_PLAYED_LIMIT).map { it.songId }
        if (recentIds.isEmpty()) return emptyList()
        val byId = musicRepository.getSongsByIdsOnce(recentIds)
            .filterIfOffline(offlineOnly)
            .associateBy { it.id }
        return recentIds.mapNotNull { byId[it] }
    }

    private suspend fun loadRecentlyAddedSongs(offlineOnly: Boolean): List<Song> {
        return musicRepository.getAllSongsOnce()
            .filterIfOffline(offlineOnly)
            .sortedByDescending { it.dateAdded }
            .take(RECENTLY_ADDED_LIMIT)
    }

    private suspend fun loadMixSongs(songIds: List<String>, offlineOnly: Boolean): List<Song> {
        if (songIds.isEmpty()) return emptyList()
        val byId = musicRepository.getSongsByIdsOnce(songIds)
            .filterIfOffline(offlineOnly)
            .associateBy { it.id }
        return songIds.mapNotNull { byId[it] }
    }

    private suspend fun loadAccessiblePlaylists(offlineOnly: Boolean): List<Playlist> {
        val playlists = playlistPreferencesRepository.userPlaylistsFlow.first()
        if (!offlineOnly) return playlists
        return playlists.filter { playlist ->
            playlist.songIds.any { id -> id.toLongOrNull() != null }
        }
    }

    private suspend fun loadOrderedPlaylistSongs(playlist: Playlist, offlineOnly: Boolean): List<Song> {
        if (playlist.songIds.isEmpty()) return emptyList()
        val byId = musicRepository.getSongsByIdsOnce(playlist.songIds)
            .filterIfOffline(offlineOnly)
            .associateBy { it.id }
        return playlist.songIds.mapNotNull { byId[it] }
    }

    private fun List<Song>.filterIfOffline(offlineOnly: Boolean): List<Song> =
        if (offlineOnly) filter(::isLocalSong) else this

    private fun collectLeafFolders(folders: List<MusicFolder>): List<MusicFolder> {
        val out = mutableListOf<MusicFolder>()
        fun visit(folder: MusicFolder) {
            if (folder.songs.isNotEmpty()) out.add(folder)
            folder.subFolders.forEach(::visit)
        }
        folders.forEach(::visit)
        return out
    }

    private fun paginateSongsWithShuffleHeader(
        songs: List<Song>,
        containerId: String,
        playlistId: String? = null,
        page: Int,
        pageSize: Int,
    ): List<MediaItem> {
        if (songs.isEmpty()) return emptyList()
        val includeShuffleHeader = songs.size > 1
        val totalCount = songs.size + if (includeShuffleHeader) 1 else 0
        val fromIndex: Int
        val toIndex: Int
        if (page < 0 || pageSize <= 0) {
            fromIndex = 0
            toIndex = totalCount
        } else {
            fromIndex = (page.toLong() * pageSize.toLong()).coerceAtMost(totalCount.toLong()).toInt()
            toIndex = (fromIndex.toLong() + pageSize.toLong()).coerceAtMost(totalCount.toLong()).toInt()
        }
        if (fromIndex >= toIndex) return emptyList()

        val result = ArrayList<MediaItem>(toIndex - fromIndex)
        for (pos in fromIndex until toIndex) {
            if (includeShuffleHeader && pos == 0) {
                result.add(
                    buildPlayableContainerItem(
                        mediaId = "$SHUFFLE_PREFIX$containerId",
                        title = "Shuffle",
                        subtitle = "${songs.size} songs",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                    )
                )
            } else {
                val songIndex = if (includeShuffleHeader) pos - 1 else pos
                val song = songs[songIndex]
                val item = buildPlayableSongItem(
                    song = song,
                    mediaIdOverride = buildContextualMediaId(containerId, song.id),
                )
                result.add(
                    if (playlistId != null) MediaItemBuilder.withPlaylistId(item, playlistId) else item
                )
            }
        }
        return result
    }

    private fun rootCategories(): List<MediaItem> = listOf(
        buildFolderItem(
            mediaId = SAVED_QUEUES_ID,
            title = "Saved Queues",
            subtitle = "Resume queues from their last track & position",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = MIXES_ID,
            title = "For You & Mixes",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            browsableStyleHint = CONTENT_STYLE_GRID_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = RECENTS_ID,
            title = "Recently Played",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = LIKED_ID,
            title = "Liked Songs",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = ALBUMS_ID,
            title = "Albums",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
            browsableStyleHint = CONTENT_STYLE_GRID_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = ARTISTS_ID,
            title = "Artists",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
            browsableStyleHint = CONTENT_STYLE_GRID_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = PLAYLISTS_ID,
            title = "Playlists",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            browsableStyleHint = CONTENT_STYLE_GRID_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = GENRES_ID,
            title = "Genres",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_GENRES,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = FOLDERS_ID,
            title = "Folders",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = ALL_SONGS_ID,
            title = "All Songs",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
    )

    private fun mixCategories(): List<MediaItem> = listOf(
        buildFolderItem(
            mediaId = DAILY_MIX_ID,
            title = "Daily Mix",
            subtitle = "Curated daily rotation",
            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = YOUR_MIX_ID,
            title = "Your Mix",
            subtitle = "Personalized favorites",
            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildFolderItem(
            mediaId = RECENTLY_ADDED_ID,
            title = "Recently Added",
            subtitle = "Newest library tracks",
            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
            browsableStyleHint = CONTENT_STYLE_LIST_VALUE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        ),
        buildPlayableContainerItem(
            mediaId = SHUFFLE_ALL_ID,
            title = "Shuffle All",
            subtitle = "Play your library shuffled",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        ),
    )

    private fun buildFolderItem(
        mediaId: String,
        title: String,
        subtitle: String? = null,
        artworkUri: Uri? = null,
        mediaType: Int,
        browsableStyleHint: Int? = null,
        playableStyleHint: Int? = null,
    ): MediaItem {
        val extras = Bundle().apply {
            putBoolean(CONTENT_STYLE_SUPPORTED_KEY, true)
            browsableStyleHint?.let { putInt(CONTENT_STYLE_BROWSABLE_HINT_KEY, it) }
            playableStyleHint?.let { putInt(CONTENT_STYLE_PLAYABLE_HINT_KEY, it) }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .apply {
                if (!subtitle.isNullOrBlank()) setSubtitle(subtitle)
                if (artworkUri != null) setArtworkUri(artworkUri)
            }
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildPlayableContainerItem(
        mediaId: String,
        title: String,
        subtitle: String? = null,
        mediaType: Int,
        artworkUri: Uri? = null,
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .apply {
                if (!subtitle.isNullOrBlank()) setSubtitle(subtitle)
                if (artworkUri != null) setArtworkUri(artworkUri)
            }
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun buildSavedQueueItem(summary: PlaybackQueueSummary): MediaItem {
        val trackLabel = "Track ${summary.safeCurrentIndex + 1}/${summary.trackCount}"
        val subtitle = listOfNotNull(
            summary.currentTitle?.takeIf { it.isNotBlank() },
            trackLabel,
        ).joinToString(" • ")
        val artUri = MediaItemBuilder.externalControllerArtworkUri(
            context,
            summary.currentArtworkUri ?: summary.artworkUris.firstOrNull(),
        )
        return buildPlayableContainerItem(
            mediaId = "$SAVED_QUEUE_PREFIX${summary.queueId}",
            title = summary.title,
            subtitle = subtitle,
            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
            artworkUri = artUri,
        )
    }

    private fun buildAlbumItem(album: Album): MediaItem {
        return buildFolderItem(
            mediaId = "$ALBUM_PREFIX${album.id}",
            title = album.title,
            subtitle = album.artist,
            artworkUri = MediaItemBuilder.externalControllerArtworkUri(context, album.albumArtUriString),
            mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        )
    }

    private fun buildArtistItem(artist: Artist): MediaItem {
        val art = artist.customImageUri ?: artist.imageUrl
        return buildFolderItem(
            mediaId = "$ARTIST_PREFIX${artist.id}",
            title = artist.name,
            subtitle = "${artist.songCount} songs",
            artworkUri = MediaItemBuilder.externalControllerArtworkUri(context, art),
            mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        )
    }

    private fun buildPlaylistItem(playlist: Playlist): MediaItem {
        return buildFolderItem(
            mediaId = "$PLAYLIST_PREFIX${playlist.id}",
            title = playlist.name,
            subtitle = "${playlist.songIds.size} songs",
            artworkUri = MediaItemBuilder.externalControllerArtworkUri(context, playlist.coverImageUri),
            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        )
    }

    private fun buildGenreItem(genre: Genre): MediaItem {
        val subtitle = if (genre.songCount > 0) "${genre.songCount} songs" else null
        return buildFolderItem(
            mediaId = "$GENRE_PREFIX${genre.name}",
            title = genre.name,
            subtitle = subtitle,
            mediaType = MediaMetadata.MEDIA_TYPE_GENRE,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        )
    }

    private fun buildMusicFolderItem(folder: MusicFolder): MediaItem {
        return buildFolderItem(
            mediaId = "$FOLDER_PREFIX${folder.path}",
            title = folder.name,
            subtitle = "${folder.songs.size} songs",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
            playableStyleHint = CONTENT_STYLE_LIST_VALUE,
        )
    }

    @OptIn(UnstableApi::class)
    private fun buildPlayableSongItem(
        song: Song,
        mediaIdOverride: String? = null,
    ): MediaItem {
        val base = MediaItemBuilder.buildForExternalController(context, song)
        val metadata = base.mediaMetadata.buildUpon()
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return base.buildUpon()
            .apply {
                if (mediaIdOverride != null) setMediaId(mediaIdOverride)
            }
            .setMediaMetadata(metadata)
            .build()
    }
}
