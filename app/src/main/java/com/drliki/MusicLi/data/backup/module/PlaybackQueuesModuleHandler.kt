package com.drliki.MusicLi.data.backup.module

import com.drliki.MusicLi.data.backup.model.BackupSection
import com.drliki.MusicLi.data.model.PlaybackQueueDetail
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.QueueSyncMode
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import com.drliki.MusicLi.di.BackupGson
import com.drliki.MusicLi.utils.MultiQueueOperations
import com.drliki.MusicLi.utils.PlaybackSpeedUtils
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackQueuesModuleHandler @Inject constructor(
    private val multiQueueRepository: MultiQueueRepository,
    private val songResolver: BackupSongResolver,
    @param:BackupGson private val gson: Gson,
) : BackupModuleHandler {

    override val section = BackupSection.PLAYBACK_QUEUES

    private data class BackedUpQueueSong(
        val song: Song,
        val playlistId: String? = null,
        val metadata: BackupSongMetadata? = null,
    )

    private data class BackedUpQueueEntry(
        val queueId: String,
        val title: String,
        val sourceType: String,
        val contextRef: String? = null,
        val playlistId: String? = null,
        val currentIndex: Int = 0,
        val currentPositionMs: Long = 0L,
        val isShuffleEnabled: Boolean = false,
        val repeatMode: Int = 0,
        val isPinned: Boolean = false,
        val isLocked: Boolean = false,
        val syncMode: String = QueueSyncMode.LIVE_SYNC.storageKey,
        val finishAction: String = QueueFinishAction.STOP.storageKey,
        val chainTargetQueueId: String? = null,
        val playbackSpeed: Float? = null,
        val isActive: Boolean = false,
        val lastPlayedAtMs: Long = 0L,
        val updatedAtMs: Long = 0L,
        val createdAtMs: Long = 0L,
        val songs: List<BackedUpQueueSong> = emptyList(),
        val originalSongs: List<BackedUpQueueSong> = emptyList(),
    )

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        val details = multiQueueRepository.exportAllForBackup()
        val allIds = details.flatMap { detail ->
            (detail.songs + detail.originalSongs).map { it.id }
        }.distinct()
        val metadataMap = songResolver.metadataFor(allIds)

        val payload = details.map { detail ->
            val summary = detail.summary
            val backedActive = detail.songs.mapIndexed { idx, song ->
                BackedUpQueueSong(
                    song = song,
                    playlistId = detail.originalPlaylistIds.getOrNull(idx) ?: summary.playlistId,
                    metadata = metadataMap[song.id],
                )
            }
            val backedOriginal = detail.originalSongs.mapIndexed { idx, song ->
                BackedUpQueueSong(
                    song = song,
                    playlistId = detail.originalPlaylistIds.getOrNull(idx) ?: summary.playlistId,
                    metadata = metadataMap[song.id],
                )
            }
            BackedUpQueueEntry(
                queueId = summary.queueId,
                title = summary.title,
                sourceType = summary.sourceType.storageKey,
                contextRef = summary.contextRef,
                playlistId = summary.playlistId,
                currentIndex = summary.currentIndex,
                currentPositionMs = summary.currentPositionMs,
                isShuffleEnabled = summary.isShuffleEnabled,
                repeatMode = summary.repeatMode,
                isPinned = summary.isPinned,
                isLocked = summary.isLocked,
                syncMode = summary.syncMode.storageKey,
                finishAction = summary.finishAction.storageKey,
                chainTargetQueueId = summary.chainTargetQueueId,
                playbackSpeed = summary.playbackSpeed,
                isActive = summary.isActive,
                lastPlayedAtMs = summary.lastPlayedAtMs,
                updatedAtMs = summary.updatedAtMs,
                createdAtMs = summary.createdAtMs,
                songs = backedActive,
                originalSongs = backedOriginal,
            )
        }
        gson.toJson(payload)
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        multiQueueRepository.getAllQueuesOnce().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val array = runCatching { JsonParser.parseString(payload) }
            .getOrNull()
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?: return@withContext

        val entries = array.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let(::parseEntry)
        }
        val library = songResolver.library()

        // First pass: map backed-up song IDs to current library IDs where MediaStore IDs shifted.
        val resolvedIdsToFetch = LinkedHashSet<String>()
        entries.forEach { entry ->
            (entry.songs + entry.originalSongs).forEach { backedSong ->
                val resolvedId = library.resolve(backedSong.song.id, backedSong.metadata)
                if (resolvedId != null) {
                    resolvedIdsToFetch.add(resolvedId)
                }
            }
        }
        val currentSongsById = songResolver.songsFor(resolvedIdsToFetch)

        fun resolveBackedSong(backed: BackedUpQueueSong): Pair<Song, String?> {
            val resolvedId = library.resolve(backed.song.id, backed.metadata)
            val resolved = resolvedId?.let { currentSongsById[it] } ?: backed.song
            return resolved to backed.playlistId
        }

        val details = entries.map { entry ->
            val resolvedActive = entry.songs.map(::resolveBackedSong)
            val resolvedOriginal = entry.originalSongs.ifEmpty { entry.songs }.map(::resolveBackedSong)
            val activeSongs = resolvedActive.map { it.first }
            val origSongs = resolvedOriginal.map { it.first }
            val origPlaylistIds = resolvedOriginal.map { it.second }
            val safeIndex = if (activeSongs.isEmpty()) {
                0
            } else {
                entry.currentIndex.coerceIn(0, activeSongs.lastIndex)
            }
            val currentSong = activeSongs.getOrNull(safeIndex)
            val safePosition = entry.currentPositionMs.coerceAtLeast(0L)
            val totalDurationMs = activeSongs.sumOf { it.duration.coerceAtLeast(0L) }
            val remainingDurationMs = MultiQueueOperations.computeRemainingDurationMs(
                songs = activeSongs,
                currentIndex = safeIndex,
                currentPositionMs = safePosition,
            )

            val summary = PlaybackQueueSummary(
                queueId = entry.queueId,
                title = entry.title.ifBlank { entry.queueId },
                sourceType = QueueSourceType.fromStorageKey(entry.sourceType),
                contextRef = entry.contextRef,
                playlistId = entry.playlistId,
                trackCount = activeSongs.size,
                currentIndex = safeIndex,
                currentMediaId = currentSong?.id,
                currentTitle = currentSong?.title,
                currentArtist = currentSong?.displayArtist,
                currentArtworkUri = currentSong?.albumArtUriString,
                currentDurationMs = currentSong?.duration ?: 0L,
                currentPositionMs = safePosition,
                totalDurationMs = totalDurationMs,
                remainingDurationMs = remainingDurationMs,
                isShuffleEnabled = entry.isShuffleEnabled,
                repeatMode = entry.repeatMode,
                isPinned = entry.isPinned,
                isLocked = entry.isLocked,
                syncMode = QueueSyncMode.fromStorageKey(entry.syncMode),
                finishAction = QueueFinishAction.fromStorageKey(entry.finishAction),
                chainTargetQueueId = entry.chainTargetQueueId,
                playbackSpeed = entry.playbackSpeed,
                isActive = entry.isActive,
                hasStreamingItems = MultiQueueOperations.hasStreamingTracks(activeSongs),
                artworkUris = MultiQueueOperations.extractDistinctArtworkHints(activeSongs).toImmutableList(),
                lastPlayedAtMs = entry.lastPlayedAtMs,
                updatedAtMs = entry.updatedAtMs,
                createdAtMs = entry.createdAtMs,
            )
            PlaybackQueueDetail(
                summary = summary,
                songs = activeSongs,
                originalSongs = origSongs,
                originalPlaylistIds = origPlaylistIds,
            )
        }
        multiQueueRepository.replaceAllFromBackup(details)
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    @Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
    private fun parseEntry(obj: JsonObject): BackedUpQueueEntry? {
        val raw = runCatching { gson.fromJson(obj, BackedUpQueueEntry::class.java) }.getOrNull() ?: return null
        val queueId = raw.queueId?.trim().orEmpty().ifEmpty { return null }
        return BackedUpQueueEntry(
            queueId = queueId,
            title = raw.title ?: queueId,
            sourceType = raw.sourceType ?: QueueSourceType.CUSTOM.storageKey,
            contextRef = raw.contextRef,
            playlistId = raw.playlistId,
            currentIndex = raw.currentIndex.coerceAtLeast(0),
            currentPositionMs = raw.currentPositionMs.coerceAtLeast(0L),
            isShuffleEnabled = raw.isShuffleEnabled,
            repeatMode = raw.repeatMode,
            isPinned = raw.isPinned,
            isLocked = raw.isLocked,
            syncMode = raw.syncMode ?: QueueSyncMode.LIVE_SYNC.storageKey,
            finishAction = raw.finishAction ?: QueueFinishAction.STOP.storageKey,
            chainTargetQueueId = raw.chainTargetQueueId,
            playbackSpeed = raw.playbackSpeed?.takeIf { it.isFinite() && it > 0f }?.let(PlaybackSpeedUtils::normalize),
            isActive = raw.isActive,
            lastPlayedAtMs = raw.lastPlayedAtMs,
            updatedAtMs = raw.updatedAtMs,
            createdAtMs = raw.createdAtMs,
            songs = sanitizeSongs(raw.songs),
            originalSongs = sanitizeSongs(raw.originalSongs),
        )
    }

    @Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
    private fun sanitizeSongs(list: List<BackedUpQueueSong>?): List<BackedUpQueueSong> {
        if (list.isNullOrEmpty()) return emptyList()
        return list.mapNotNull { entry ->
            val song = entry.song ?: return@mapNotNull null
            val songId = song.id?.trim().orEmpty().ifEmpty { return@mapNotNull null }
            val safeSong = song.copy(
                id = songId,
                title = song.title ?: "",
                artist = song.artist ?: "",
                artists = song.artists ?: emptyList(),
                album = song.album ?: "",
                path = song.path ?: "",
                contentUriString = song.contentUriString ?: "",
                duration = song.duration.coerceAtLeast(0L),
            )
            val safeMeta = entry.metadata?.let { meta ->
                meta.copy(
                    title = meta.title ?: "",
                    artist = meta.artist ?: "",
                    album = meta.album ?: "",
                    duration = meta.duration.coerceAtLeast(0L),
                )
            }
            BackedUpQueueSong(
                song = safeSong,
                playlistId = entry.playlistId,
                metadata = safeMeta,
            )
        }
    }
}
