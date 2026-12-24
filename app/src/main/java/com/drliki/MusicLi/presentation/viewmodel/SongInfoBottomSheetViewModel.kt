package com.drliki.MusicLi.presentation.viewmodel

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.database.MusicDao
import com.drliki.MusicLi.data.database.toArtist
import com.drliki.MusicLi.data.explore.ExploreDownloadItem
import com.drliki.MusicLi.data.explore.ExploreDownloadStatus
import com.drliki.MusicLi.data.explore.ExploreRepository
import com.drliki.MusicLi.data.explore.ExploreSong
import com.drliki.MusicLi.data.explore.ExploreTrackDownloader
import com.drliki.MusicLi.data.explore.isExploreStream
import com.drliki.MusicLi.data.explore.saavnId
import com.drliki.MusicLi.data.media.AudioMetadataReader
import com.drliki.MusicLi.data.model.Artist
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.musicbrainz.MusicBrainzMatch
import com.drliki.MusicLi.data.musicbrainz.MusicBrainzRepository
import com.drliki.MusicLi.data.offline.CloudOfflineRepository
import com.drliki.MusicLi.data.offline.OfflineDownload
import com.drliki.MusicLi.data.preferences.MixPreferences
import com.drliki.MusicLi.utils.AudioMeta
import com.drliki.MusicLi.utils.AudioMetaUtils
import com.drliki.MusicLi.utils.splitStreamingArtistNames
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

@HiltViewModel
class SongInfoBottomSheetViewModel @Inject constructor(
    private val musicDao: MusicDao,
    private val cloudOfflineRepository: CloudOfflineRepository,
    private val musicBrainzRepository: MusicBrainzRepository,
    private val exploreTrackDownloader: ExploreTrackDownloader,
    private val exploreRepository: ExploreRepository,
    private val mixPreferences: MixPreferences,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    data class SongLocationInfo(
        @StringRes val labelRes: Int,
        val value: String,
        val isCloud: Boolean,
    )

    enum class ToneTarget {
        Ringtone,
        Notification,
        Alarm,
    }

    sealed interface ToneActionResult {
        data class Success(val message: String) : ToneActionResult
        data class NeedsSystemWritePermission(val message: String) : ToneActionResult
        data class Error(val message: String) : ToneActionResult
    }

    sealed interface MusicBrainzUiState {
        data object Idle : MusicBrainzUiState
        data object Loading : MusicBrainzUiState
        data class Results(val matches: List<MusicBrainzMatch>) : MusicBrainzUiState
        data class Error(val message: String) : MusicBrainzUiState
        data object Applied : MusicBrainzUiState
    }

    private val _audioMeta = MutableStateFlow<AudioMeta?>(null)
    private val _resolvedArtists = MutableStateFlow<ImmutableList<Artist>>(persistentListOf())
    private val _offlineDownload = MutableStateFlow<OfflineDownload?>(null)
    private val _exploreDownload = MutableStateFlow<ExploreDownloadItem?>(null)
    private val _isExploreDownloaded = MutableStateFlow(false)
    private val _resolvedExploreSong = MutableStateFlow<ExploreSong?>(null)
    private val _musicBrainzState = MutableStateFlow<MusicBrainzUiState>(MusicBrainzUiState.Idle)
    val excludedSongIds: StateFlow<Set<String>> = mixPreferences.excludedSongIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleSongMixExclusion(song: Song) {
        viewModelScope.launch {
            mixPreferences.toggleSongExcludedFromMix(song.id)
        }
    }
    private var offlineObservationJob: Job? = null
    private var exploreObservationJob: Job? = null
    private var exploreResolveJob: Job? = null
    val resolvedArtists: StateFlow<ImmutableList<Artist>> = _resolvedArtists.asStateFlow()

    val audioMeta: StateFlow<AudioMeta?> = _audioMeta.asStateFlow()
    val offlineDownload: StateFlow<OfflineDownload?> = _offlineDownload.asStateFlow()
    val exploreDownload: StateFlow<ExploreDownloadItem?> = _exploreDownload.asStateFlow()
    val isExploreDownloaded: StateFlow<Boolean> = _isExploreDownloaded.asStateFlow()
    val resolvedExploreSong: StateFlow<ExploreSong?> = _resolvedExploreSong.asStateFlow()
    val musicBrainzState: StateFlow<MusicBrainzUiState> = _musicBrainzState.asStateFlow()

    fun bindSong(song: Song) {
        offlineObservationJob?.cancel()
        exploreObservationJob?.cancel()
        exploreResolveJob?.cancel()
        _offlineDownload.value = null
        _exploreDownload.value = null
        _isExploreDownloaded.value = false
        _resolvedExploreSong.value = null
        _musicBrainzState.value = MusicBrainzUiState.Idle

        val saavnSongId = song.saavnId
        if (saavnSongId != null) {
            exploreObservationJob = viewModelScope.launch {
                launch {
                    exploreTrackDownloader.downloads.collect { items ->
                        _exploreDownload.value = items.firstOrNull { it.song.id == saavnSongId }
                    }
                }
                launch {
                    exploreTrackDownloader.downloadedSongIds.collect { ids ->
                        _isExploreDownloaded.value = ids.contains(saavnSongId) ||
                            exploreTrackDownloader.isDownloaded(saavnSongId, song.title)
                    }
                }
            }
            exploreResolveJob = viewModelScope.launch {
                exploreRepository.resolveSong(saavnSongId, includeLyrics = false).onSuccess { resolved ->
                    _resolvedExploreSong.value = resolved
                }
            }
            return
        }

        if (!CloudOfflineRepository.isCloudSong(song)) return
        offlineObservationJob = viewModelScope.launch {
            cloudOfflineRepository.observe(song).collect { download ->
                _offlineDownload.value = download
            }
        }
    }

    fun downloadExploreTrack(song: Song, explicitExploreSong: ExploreSong? = null) {
        val saavnSongId = song.saavnId ?: return
        val existing = _exploreDownload.value
        if (existing?.status == ExploreDownloadStatus.FAILED) {
            exploreTrackDownloader.retryDownload(existing.downloadId)
            return
        }
        if (existing?.status == ExploreDownloadStatus.QUEUED ||
            existing?.status == ExploreDownloadStatus.DOWNLOADING ||
            _isExploreDownloaded.value
        ) {
            return
        }
        val target = explicitExploreSong ?: _resolvedExploreSong.value ?: existing?.song ?: run {
            val streamUrls = song.contentUriString.takeIf { it.startsWith("http", ignoreCase = true) }
                ?.let { mapOf(320 to it) }
                ?: emptyMap()
            ExploreSong(
                id = saavnSongId,
                title = song.title,
                artist = song.displayArtist,
                albumArtist = song.albumArtist ?: song.displayArtist,
                albumId = "",
                albumName = song.album,
                year = song.year,
                releaseDate = null,
                durationSeconds = (song.duration / 1000L).toInt().coerceAtLeast(0),
                language = song.genre,
                label = null,
                copyright = null,
                hasLyrics = !song.lyrics.isNullOrBlank(),
                lyricsText = song.lyrics,
                artworkUrl = song.albumArtUriString,
                thumbnailUrl = song.albumArtUriString,
                streamUrlsByQuality = streamUrls,
                saavnUrl = null,
                trackNumber = song.trackNumber,
            )
        }
        exploreTrackDownloader.enqueueSongDownload(target)
    }

    fun toggleOfflineDownload(song: Song) {
        if (!CloudOfflineRepository.isCloudSong(song)) return
        viewModelScope.launch {
            if (_offlineDownload.value != null) {
                cloudOfflineRepository.remove(song)
            } else {
                cloudOfflineRepository.enqueue(song)
            }
        }
    }

    fun retryOfflineDownload(song: Song) {
        viewModelScope.launch { cloudOfflineRepository.enqueue(song) }
    }

    fun searchMusicBrainz(song: Song) {
        if (_musicBrainzState.value is MusicBrainzUiState.Loading) return
        viewModelScope.launch {
            _musicBrainzState.value = MusicBrainzUiState.Loading
            _musicBrainzState.value = runCatching { musicBrainzRepository.search(song) }
                .fold(
                    onSuccess = { MusicBrainzUiState.Results(it) },
                    onFailure = {
                        MusicBrainzUiState.Error(
                            it.localizedMessage
                                ?: appContext.getString(R.string.musicbrainz_search_failed_fallback)
                        )
                    }
                )
        }
    }

    fun applyMusicBrainzMatch(song: Song, match: MusicBrainzMatch) {
        viewModelScope.launch {
            _musicBrainzState.value = MusicBrainzUiState.Loading
            _musicBrainzState.value = runCatching {
                musicBrainzRepository.apply(song, match)
            }.fold(
                onSuccess = { MusicBrainzUiState.Applied },
                onFailure = {
                    MusicBrainzUiState.Error(
                        it.localizedMessage
                            ?: appContext.getString(R.string.musicbrainz_save_failed_fallback)
                    )
                }
            )
        }
    }

    fun dismissMusicBrainz() {
        _musicBrainzState.value = MusicBrainzUiState.Idle
    }

    fun loadArtistsForSong(song: Song) {
        val refs = song.artists
        if (refs.size >= 2) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val ids = refs.map { it.id }.filter { it > 0L }.distinct()
                val entitiesById = if (ids.isNotEmpty()) {
                    musicDao.getArtistsByIds(ids).associateBy { it.id }
                } else {
                    emptyMap()
                }
                val resolved = refs.map { ref ->
                    entitiesById[ref.id]?.toArtist()
                        ?: Artist(id = ref.id, name = ref.name, songCount = 0)
                }
                _resolvedArtists.value = resolved.toImmutableList()
            }
            return
        }

        val rawArtist = refs.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: song.displayArtist
        val splitNames = splitStreamingArtistNames(rawArtist)
        if (splitNames.size > 1) {
            _resolvedArtists.value = splitNames.mapIndexed { index, name ->
                Artist(id = -(index + 1L), name = name, songCount = 0)
            }.toImmutableList()
        } else {
            _resolvedArtists.value = persistentListOf()
        }
    }

    suspend fun readSourceUrl(song: Song, offlineFilePath: String?): String? = withContext(Dispatchers.IO) {
        if (song.isExploreStream) {
            val saavnId = song.saavnId.orEmpty()
            return@withContext _resolvedExploreSong.value?.saavnUrl
                ?: _exploreDownload.value?.song?.saavnUrl
                ?: if (saavnId.isNotBlank()) {
                    exploreRepository.resolveSong(saavnId, includeLyrics = false)
                        .getOrNull()
                        ?.also { _resolvedExploreSong.value = it }
                        ?.saavnUrl
                } else {
                    null
                }
        }
        val isCloudSong = CloudOfflineRepository.isCloudSong(song)
        val path = if (isCloudSong) offlineFilePath else song.path
        path?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf(File::isFile)?.let { file ->
            return@withContext AudioMetadataReader.readSourceUrl(appContext, Uri.fromFile(file))
        }
        if (isCloudSong) return@withContext null
        val uri = song.contentUriString.toUri()
        if (uri.scheme == "content" || uri.scheme == "file") {
            AudioMetadataReader.readSourceUrl(appContext, uri)
        } else {
            null
        }
    }

    fun loadAudioMeta(song: Song) {
        if (song.isExploreStream) {
            val normalizedBitrate = song.bitrate?.let { if (it in 1..999) it * 1000 else it } ?: 320_000
            _audioMeta.value = AudioMeta(
                mimeType = song.mimeType ?: "audio/mp4",
                bitrate = normalizedBitrate,
                sampleRate = song.sampleRate ?: 44100,
            )
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val meta = AudioMetaUtils.getAudioMetadata(
                musicDao = musicDao,
                id = song.id.toLongOrNull() ?: -1L,
                filePath = song.path,
                deepScan = false
            )
            _audioMeta.value = meta
        }
    }

    fun getSongLocationInfo(song: Song): SongLocationInfo {
        if (song.isExploreStream) {
            return SongLocationInfo(
                labelRes = R.string.song_info_label_provider,
                value = "JioSaavn (Streaming)",
                isCloud = true,
            )
        }
        val provider = getCloudProviderLabel(song.contentUriString)
        return if (provider != null) {
            SongLocationInfo(
                labelRes = R.string.song_info_label_provider,
                value = provider,
                isCloud = true,
            )
        } else {
            SongLocationInfo(
                labelRes = R.string.song_info_label_path,
                value = song.path,
                isCloud = false,
            )
        }
    }

    fun hasSystemWritePermission(): Boolean {
        return Settings.System.canWrite(appContext)
    }

    fun createSystemWriteSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = "package:${appContext.packageName}".toUri()
        }
    }

    fun setSongAsTone(song: Song, target: ToneTarget, onComplete: (ToneActionResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                setSongAsToneInternal(song, target)
            }
            onComplete(result)
        }
    }

    fun isSongEditable(song: Song): Boolean {
        if (song.isExploreStream || getCloudProviderLabel(song.contentUriString) != null) return false

        if (song.path.isNotBlank()) {
            val file = File(song.path)
            return file.exists() && file.isFile
        }

        val uri = song.contentUriString
        return uri.startsWith("content://") || uri.startsWith("file://")
    }

    private fun getCloudProviderLabel(contentUriString: String): String? {
        val normalized = contentUriString.lowercase().trim()
        return when {
            normalized.startsWith("navidrome://") || normalized.startsWith("navidrome:") -> "Navidrome"
            normalized.startsWith("jellyfin://") || normalized.startsWith("jellyfin:") -> "Jellyfin"
            else -> null
        }
    }

    private suspend fun setSongAsToneInternal(song: Song, target: ToneTarget): ToneActionResult {
        if (getCloudProviderLabel(song.contentUriString) != null) {
            return ToneActionResult.Error(
                appContext.getString(R.string.song_info_ringtone_local_only)
            )
        }

        val ringtoneUri = runCatching { resolveMediaStoreAudioUri(song) }.getOrNull()
            ?: return ToneActionResult.Error(
                appContext.getString(R.string.song_info_ringtone_missing_file)
            )

        if (!Settings.System.canWrite(appContext)) {
            return ToneActionResult.NeedsSystemWritePermission(
                appContext.getString(R.string.song_info_ringtone_permission_prompt)
            )
        }

        return runCatching {
            markAsToneCandidate(ringtoneUri, target)
            RingtoneManager.setActualDefaultRingtoneUri(
                appContext,
                target.ringtoneManagerType,
                ringtoneUri,
            )
            ToneActionResult.Success(
                appContext.getString(
                    R.string.song_info_tone_success,
                    song.title,
                    appContext.getString(target.successLabelResId),
                )
            )
        }.getOrElse { throwable ->
            ToneActionResult.Error(
                appContext.getString(
                    R.string.song_info_ringtone_failed,
                    throwable.localizedMessage ?: throwable.javaClass.simpleName
                )
            )
        }
    }

    private suspend fun resolveMediaStoreAudioUri(song: Song): Uri? {
        song.id.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { id ->
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            }
            ?.takeIf(::mediaStoreAudioExists)
            ?.let { return it }

        song.contentUriString
            .takeIf { it.startsWith("content://") }
            ?.toUri()
            ?.takeIf { it.authority == MediaStore.AUTHORITY }
            ?.let { return it }

        findMediaStoreAudioUriByPath(song.path)?.let { return it }

        val file = File(song.path)
        if (!file.exists()) return null

        return scanAudioFile(file, song.mimeType)
            ?.takeIf { it.authority == MediaStore.AUTHORITY }
            ?: findMediaStoreAudioUriByPath(song.path)
    }

    private fun findMediaStoreAudioUriByPath(path: String): Uri? {
        if (path.isBlank()) return null
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = "${MediaStore.Audio.Media.DATA} = ?"
        val selectionArgs = arrayOf(path)

        return runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    null
                } else {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                }
            }
        }.getOrNull()
    }

    private suspend fun scanAudioFile(file: File, mimeType: String?): Uri? =
        suspendCancellableCoroutine { continuation ->
            val mimeTypes = mimeType
                ?.takeIf { it.isNotBlank() }
                ?.let { arrayOf(it) }
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(file.absolutePath),
                mimeTypes,
            ) { _, uri ->
                if (continuation.isActive) {
                    continuation.resume(uri)
                }
            }
        }

    private fun mediaStoreAudioExists(uri: Uri): Boolean {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media._ID),
                null,
                null,
                null,
            )?.use { cursor ->
                cursor.moveToFirst()
            } == true
        }.getOrDefault(false)
    }

    private fun markAsToneCandidate(uri: Uri, target: ToneTarget) {
        runCatching {
            val values = ContentValues().apply {
                when (target) {
                    ToneTarget.Ringtone -> put(MediaStore.Audio.Media.IS_RINGTONE, true)
                    ToneTarget.Notification -> put(MediaStore.Audio.Media.IS_NOTIFICATION, true)
                    ToneTarget.Alarm -> put(MediaStore.Audio.Media.IS_ALARM, true)
                }
            }
            appContext.contentResolver.update(uri, values, null, null)
        }
    }

    private val ToneTarget.ringtoneManagerType: Int
        get() = when (this) {
            ToneTarget.Ringtone -> RingtoneManager.TYPE_RINGTONE
            ToneTarget.Notification -> RingtoneManager.TYPE_NOTIFICATION
            ToneTarget.Alarm -> RingtoneManager.TYPE_ALARM
        }

    private val ToneTarget.successLabelResId: Int
        get() = when (this) {
            ToneTarget.Ringtone -> R.string.song_info_tone_ringtone_label
            ToneTarget.Notification -> R.string.song_info_tone_notification_label
            ToneTarget.Alarm -> R.string.song_info_tone_alarm_label
        }
}
