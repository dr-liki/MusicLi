package com.drliki.MusicLi.data.repository

import com.drliki.MusicLi.data.database.PlaybackQueueDao
import com.drliki.MusicLi.data.database.PlaybackQueueEntity
import com.drliki.MusicLi.data.database.PlaybackQueueItemEntity
import com.drliki.MusicLi.data.model.PlaybackQueueDetail
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.QueueOrderKind
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.QueueSyncMode
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.utils.MultiQueueOperations
import com.drliki.MusicLi.utils.PlaybackSpeedUtils
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates persistent multi-queue storage, cursor updates, Strict Cursor Lock enforcement,
 * Live Sync reconciliation, cross-queue operations, and LRU cleanup.
 */
@Singleton
class MultiQueueRepository @Inject constructor(
    private val playbackQueueDao: PlaybackQueueDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val json: Json,
) {
    private val writeMutex = Mutex()

    data class QueueMutationPlan(
        val activeSongs: List<Song>,
        val originalSongs: List<Song>,
        val originalPlaylistIds: List<String?>,
        val currentIndex: Int,
        val currentPositionMs: Long,
        val isShuffleEnabled: Boolean? = null,
        val repeatMode: Int? = null,
    )

    sealed interface MutationOutcome {
        data class Success(val detail: PlaybackQueueDetail) : MutationOutcome
        data class Locked(val queueId: String, val queueTitle: String) : MutationOutcome
        data object NotFound : MutationOutcome
    }

    sealed interface SplitQueueOutcome {
        data class Success(
            val createdSummary: PlaybackQueueSummary,
            val sourceDetail: PlaybackQueueDetail,
        ) : SplitQueueOutcome
        data class Locked(val queueId: String, val queueTitle: String) : SplitQueueOutcome
        data object NotFound : SplitQueueOutcome
        data object EmptySplit : SplitQueueOutcome
    }

    val allQueuesFlow: Flow<List<PlaybackQueueSummary>> =
        playbackQueueDao.observeAllQueues().map { entities ->
            entities.map { it.toSummary() }
        }

    val activeQueueSummaryFlow: Flow<PlaybackQueueSummary?> =
        playbackQueueDao.observeActiveQueue().map { it?.toSummary() }

    fun observeQueueSummary(queueId: String): Flow<PlaybackQueueSummary?> =
        playbackQueueDao.observeQueueById(queueId).map { it?.toSummary() }

    fun observeQueueDetail(queueId: String): Flow<PlaybackQueueDetail?> =
        combine(
            playbackQueueDao.observeQueueById(queueId),
            playbackQueueDao.observeQueueItems(queueId, QueueOrderKind.ACTIVE),
            playbackQueueDao.observeQueueItems(queueId, QueueOrderKind.ORIGINAL),
        ) { entity, activeItems, originalItems ->
            entity?.let { buildDetail(it, activeItems, originalItems) }
        }

    suspend fun getAllQueuesOnce(): List<PlaybackQueueSummary> = withContext(Dispatchers.IO) {
        playbackQueueDao.getAllQueuesOnce().map { it.toSummary() }
    }

    suspend fun getQueueSummary(queueId: String): PlaybackQueueSummary? = withContext(Dispatchers.IO) {
        playbackQueueDao.getQueueById(queueId)?.toSummary()
    }

    suspend fun getActiveQueueDetail(): PlaybackQueueDetail? = withContext(Dispatchers.IO) {
        val active = playbackQueueDao.getActiveQueueOnce() ?: return@withContext null
        loadDetailLocked(active)
    }

    suspend fun getQueueDetail(queueId: String): PlaybackQueueDetail? = withContext(Dispatchers.IO) {
        val entity = playbackQueueDao.getQueueById(queueId) ?: return@withContext null
        loadDetailLocked(entity)
    }

    /**
     * Migrates the single legacy DataStore [com.drliki.MusicLi.data.model.PlaybackQueueSnapshot]
     * into Room on first launch after upgrading to database v9.
     */
    suspend fun migrateLegacySnapshotIfNeeded() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val alreadyMigrated = userPreferencesRepository.multiQueueLegacyMigratedFlow.first()
            if (alreadyMigrated) return@withLock

            val existingQueues = playbackQueueDao.getAllQueuesOnce()
            if (existingQueues.isEmpty()) {
                val legacy = userPreferencesRepository.getPlaybackQueueSnapshotOnce()
                if (legacy != null && legacy.items.isNotEmpty()) {
                    val songs = legacy.items.map { snap ->
                        Song(
                            id = snap.mediaId,
                            title = snap.title?.takeIf { it.isNotBlank() } ?: "Unknown Title",
                            artist = snap.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist",
                            artistId = -1L,
                            album = snap.albumTitle.orEmpty(),
                            albumId = -1L,
                            path = "",
                            contentUriString = snap.uri,
                            albumArtUriString = snap.artworkUri,
                            duration = snap.durationMs ?: 0L,
                            mimeType = null,
                            bitrate = null,
                            sampleRate = null,
                        )
                    }
                    val playlistIds = legacy.items.map { it.playlistId }
                    val descriptor = QueueContextDescriptor(
                        queueId = QueueKey.library(),
                        title = "All Songs",
                        sourceType = QueueSourceType.LIBRARY,
                    )
                    saveOrUpdateQueueLocked(
                        descriptor = descriptor,
                        activeSongs = songs,
                        originalSongs = songs,
                        originalPlaylistIds = playlistIds,
                        currentIndex = legacy.currentIndex,
                        currentPositionMs = legacy.currentPositionMs,
                        isShuffleEnabled = legacy.shuffleEnabled,
                        repeatMode = legacy.repeatMode,
                        markActive = true,
                        preserveExistingFlags = true,
                    )
                    userPreferencesRepository.setPlaybackQueueSnapshot(null)
                }
            }
            userPreferencesRepository.setMultiQueueLegacyMigrated(true)
        }
    }

    suspend fun saveOrUpdateQueue(
        descriptor: QueueContextDescriptor,
        activeSongs: List<Song>,
        originalSongs: List<Song> = activeSongs,
        originalPlaylistIds: List<String?> = List(originalSongs.size) { descriptor.playlistId },
        currentIndex: Int = 0,
        currentPositionMs: Long = 0L,
        isShuffleEnabled: Boolean = false,
        repeatMode: Int = 0,
        markActive: Boolean = true,
        preserveExistingFlags: Boolean = true,
    ): PlaybackQueueSummary = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            saveOrUpdateQueueLocked(
                descriptor = descriptor,
                activeSongs = activeSongs,
                originalSongs = originalSongs,
                originalPlaylistIds = originalPlaylistIds,
                currentIndex = currentIndex,
                currentPositionMs = currentPositionMs,
                isShuffleEnabled = isShuffleEnabled,
                repeatMode = repeatMode,
                markActive = markActive,
                preserveExistingFlags = preserveExistingFlags,
            )
        }
    }

    suspend fun activateQueue(queueId: String): PlaybackQueueDetail? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(queueId) ?: return@withLock null
            val now = System.currentTimeMillis()
            playbackQueueDao.setOnlyActiveQueue(queueId)
            val updated = entity.copy(
                isActive = true,
                lastPlayedAtMs = now,
                updatedAtMs = now,
            )
            playbackQueueDao.upsertQueue(updated)
            loadDetailLocked(updated)
        }
    }

    suspend fun updateCursor(
        queueId: String,
        currentIndex: Int,
        currentMediaId: String?,
        currentPositionMs: Long,
        remainingDurationMs: Long,
        isShuffleEnabled: Boolean,
        repeatMode: Int,
        currentSong: Song? = null,
    ) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val existing = playbackQueueDao.getQueueById(queueId) ?: return@withLock
            val now = System.currentTimeMillis()
            val safeIndex = if (existing.trackCount <= 0) 0 else currentIndex.coerceIn(0, existing.trackCount - 1)
            playbackQueueDao.updateCursorAndPlaybackFlags(
                queueId = queueId,
                currentIndex = safeIndex,
                currentMediaId = currentMediaId ?: existing.currentMediaId,
                currentTitle = currentSong?.title ?: existing.currentTitle,
                currentArtist = currentSong?.displayArtist ?: existing.currentArtist,
                currentArtworkUri = currentSong?.albumArtUriString ?: existing.currentArtworkUri,
                currentDurationMs = currentSong?.duration?.coerceAtLeast(0L) ?: existing.currentDurationMs,
                currentPositionMs = currentPositionMs.coerceAtLeast(0L),
                remainingDurationMs = remainingDurationMs.coerceAtLeast(0L),
                isShuffleEnabled = isShuffleEnabled,
                repeatMode = repeatMode,
                lastPlayedAtMs = now,
                updatedAtMs = now,
            )
        }
    }

    suspend fun createCustomQueue(
        title: String,
        initialSongs: List<Song> = emptyList(),
        isPinned: Boolean = true,
        markActive: Boolean = false,
    ): PlaybackQueueSummary = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val descriptor = QueueContextDescriptor(
                queueId = QueueKey.custom(),
                title = title.trim().ifBlank { "Custom Queue" },
                sourceType = QueueSourceType.CUSTOM,
                defaultSyncMode = QueueSyncMode.FROZEN_SNAPSHOT,
            )
            val summary = saveOrUpdateQueueLocked(
                descriptor = descriptor,
                activeSongs = initialSongs,
                originalSongs = initialSongs,
                originalPlaylistIds = List(initialSongs.size) { null },
                currentIndex = 0,
                currentPositionMs = 0L,
                isShuffleEnabled = false,
                repeatMode = 0,
                markActive = markActive,
                preserveExistingFlags = false,
            )
            if (isPinned) {
                playbackQueueDao.updatePinned(summary.queueId, true, System.currentTimeMillis())
                summary.copy(isPinned = true)
            } else {
                summary
            }
        }
    }

    suspend fun duplicateQueue(
        sourceQueueId: String,
        newTitle: String? = null,
    ): PlaybackQueueSummary? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(sourceQueueId) ?: return@withLock null
            val detail = loadDetailLocked(entity)
            val copyTitle = newTitle?.trim()?.takeIf { it.isNotBlank() } ?: "${entity.title} (Copy)"
            val descriptor = QueueContextDescriptor(
                queueId = QueueKey.custom(),
                title = copyTitle,
                sourceType = QueueSourceType.CUSTOM,
                defaultSyncMode = QueueSyncMode.FROZEN_SNAPSHOT,
            )
            saveOrUpdateQueueLocked(
                descriptor = descriptor,
                activeSongs = detail.songs,
                originalSongs = detail.originalSongs,
                originalPlaylistIds = detail.originalPlaylistIds,
                currentIndex = detail.summary.safeCurrentIndex,
                currentPositionMs = detail.summary.currentPositionMs,
                isShuffleEnabled = detail.summary.isShuffleEnabled,
                repeatMode = detail.summary.repeatMode,
                markActive = false,
                preserveExistingFlags = false,
                playbackSpeedOverride = detail.summary.playbackSpeed,
                overridePlaybackSpeed = detail.summary.playbackSpeed != null,
            )
        }
    }

    suspend fun wouldUnpinEvict(queueId: String): Boolean = withContext(Dispatchers.IO) {
        val entity = playbackQueueDao.getQueueById(queueId) ?: return@withContext false
        if (!entity.isPinned || entity.isLocked || entity.isActive) return@withContext false
        val cap = userPreferencesRepository.multiQueueLruCapFlow.first()
        if (cap <= 0) return@withContext false
        val unpinnedInactiveCount = playbackQueueDao.getUnpinnedInactiveQueueIdsNewestFirst().size
        val activeEntity = playbackQueueDao.getActiveQueueOnce()
        val maxInactiveUnpinned = if (activeEntity != null && !activeEntity.isPinned && !activeEntity.isLocked) {
            (cap - 1).coerceAtLeast(0)
        } else {
            cap
        }
        unpinnedInactiveCount + 1 > maxInactiveUnpinned
    }

    suspend fun togglePin(queueId: String): Boolean? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(queueId) ?: return@withLock null
            val next = !entity.isPinned
            playbackQueueDao.updatePinned(queueId, next, System.currentTimeMillis())
            if (!next) {
                enforceLruLimitLocked()
            }
            next
        }
    }

    suspend fun toggleLock(queueId: String): Boolean? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(queueId) ?: return@withLock null
            val next = !entity.isLocked
            playbackQueueDao.updateLocked(queueId, next, System.currentTimeMillis())
            next
        }
    }

    suspend fun setLocked(queueId: String, locked: Boolean) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            playbackQueueDao.updateLocked(queueId, locked, System.currentTimeMillis())
        }
    }

    suspend fun renameQueue(queueId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return@withContext
        writeMutex.withLock {
            playbackQueueDao.updateTitle(queueId, clean, System.currentTimeMillis())
        }
    }

    suspend fun setSyncMode(queueId: String, syncMode: QueueSyncMode) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            playbackQueueDao.updateSyncMode(queueId, syncMode.storageKey, System.currentTimeMillis())
        }
    }

    suspend fun setPlaybackSpeed(queueId: String, playbackSpeed: Float?) = withContext(Dispatchers.IO) {
        val normalized = playbackSpeed?.takeIf { it.isFinite() && it > 0f }?.let(PlaybackSpeedUtils::normalize)
        writeMutex.withLock {
            playbackQueueDao.updatePlaybackSpeed(queueId, normalized, System.currentTimeMillis())
        }
    }

    suspend fun splitQueueAt(
        sourceQueueId: String,
        splitIndex: Int,
        includeSplitTrack: Boolean = true,
        newTitle: String? = null,
        removeFromSource: Boolean = true,
        bypassLock: Boolean = false,
    ): SplitQueueOutcome = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(sourceQueueId) ?: return@withLock SplitQueueOutcome.NotFound
            if (removeFromSource && entity.isLocked && !bypassLock) {
                return@withLock SplitQueueOutcome.Locked(entity.queueId, entity.title)
            }
            val detail = loadDetailLocked(entity)
            val split = MultiQueueOperations.splitAt(
                songs = detail.songs,
                currentIndex = detail.summary.safeCurrentIndex,
                splitIndex = splitIndex,
                includeSplitTrack = includeSplitTrack,
            )
            if (split.splitSongs.isEmpty()) {
                return@withLock SplitQueueOutcome.EmptySplit
            }

            val updatedSourceDetail = if (removeFromSource) {
                val origIndexStart = split.splitSongs.firstOrNull()?.id?.let { id ->
                    detail.originalSongs.indexOfFirst { it.id == id }
                }?.takeIf { it >= 0 }
                val keptOriginalSongs = if (entity.isShuffleEnabled && detail.originalSongs.isNotEmpty()) {
                    val splitIdCounts = split.splitSongs.groupingBy { it.id }.eachCount().toMutableMap()
                    detail.originalSongs.filter { song ->
                        val remainingToDrop = splitIdCounts[song.id] ?: 0
                        if (remainingToDrop > 0) {
                            splitIdCounts[song.id] = remainingToDrop - 1
                            false
                        } else {
                            true
                        }
                    }
                } else if (origIndexStart != null && !entity.isShuffleEnabled) {
                    split.keptSongs
                } else {
                    split.keptSongs
                }
                val updatedSummary = saveOrUpdateQueueLocked(
                    descriptor = QueueContextDescriptor(
                        queueId = entity.queueId,
                        title = entity.title,
                        sourceType = QueueSourceType.fromStorageKey(entity.sourceType),
                        contextRef = entity.contextRef,
                        playlistId = entity.playlistId,
                        defaultSyncMode = QueueSyncMode.fromStorageKey(entity.syncMode),
                    ),
                    activeSongs = split.keptSongs,
                    originalSongs = keptOriginalSongs,
                    originalPlaylistIds = List(keptOriginalSongs.size) { entity.playlistId },
                    currentIndex = split.keptCurrentIndex,
                    currentPositionMs = if (split.keptCurrentIndex == detail.summary.safeCurrentIndex) {
                        detail.summary.currentPositionMs
                    } else {
                        0L
                    },
                    isShuffleEnabled = entity.isShuffleEnabled,
                    repeatMode = entity.repeatMode,
                    markActive = entity.isActive,
                    preserveExistingFlags = true,
                )
                PlaybackQueueDetail(
                    summary = updatedSummary,
                    songs = split.keptSongs,
                    originalSongs = keptOriginalSongs,
                    originalPlaylistIds = List(keptOriginalSongs.size) { entity.playlistId },
                )
            } else {
                detail
            }

            val createdTitle = newTitle?.trim()?.takeIf { it.isNotBlank() } ?: "${entity.title} (Split)"
            val createdDescriptor = QueueContextDescriptor(
                queueId = QueueKey.custom(),
                title = createdTitle,
                sourceType = QueueSourceType.CUSTOM,
                defaultSyncMode = QueueSyncMode.FROZEN_SNAPSHOT,
            )
            val createdSummary = saveOrUpdateQueueLocked(
                descriptor = createdDescriptor,
                activeSongs = split.splitSongs,
                originalSongs = split.splitSongs,
                originalPlaylistIds = List(split.splitSongs.size) { null },
                currentIndex = 0,
                currentPositionMs = 0L,
                isShuffleEnabled = false,
                repeatMode = entity.repeatMode,
                markActive = false,
                preserveExistingFlags = false,
                playbackSpeedOverride = entity.playbackSpeed,
                overridePlaybackSpeed = entity.playbackSpeed != null,
            )
            playbackQueueDao.updatePinned(createdSummary.queueId, true, System.currentTimeMillis())
            SplitQueueOutcome.Success(
                createdSummary = createdSummary.copy(isPinned = true),
                sourceDetail = updatedSourceDetail,
            )
        }
    }

    suspend fun setFinishAction(
        queueId: String,
        finishAction: QueueFinishAction,
        chainTargetQueueId: String? = null,
    ) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            playbackQueueDao.updateFinishAction(
                queueId = queueId,
                finishAction = finishAction.storageKey,
                chainTargetQueueId = chainTargetQueueId,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    suspend fun deleteQueue(queueId: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            playbackQueueDao.deleteQueue(queueId)
        }
    }

    suspend fun mutateQueueSongs(
        queueId: String,
        bypassLock: Boolean = false,
        transform: (PlaybackQueueDetail) -> QueueMutationPlan,
    ): MutationOutcome = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(queueId) ?: return@withLock MutationOutcome.NotFound
            if (entity.isLocked && !bypassLock) {
                return@withLock MutationOutcome.Locked(entity.queueId, entity.title)
            }
            val currentDetail = loadDetailLocked(entity)
            val plan = transform(currentDetail)
            val updatedSummary = saveOrUpdateQueueLocked(
                descriptor = QueueContextDescriptor(
                    queueId = entity.queueId,
                    title = entity.title,
                    sourceType = QueueSourceType.fromStorageKey(entity.sourceType),
                    contextRef = entity.contextRef,
                    playlistId = entity.playlistId,
                    defaultSyncMode = QueueSyncMode.fromStorageKey(entity.syncMode),
                ),
                activeSongs = plan.activeSongs,
                originalSongs = plan.originalSongs,
                originalPlaylistIds = plan.originalPlaylistIds,
                currentIndex = plan.currentIndex,
                currentPositionMs = plan.currentPositionMs,
                isShuffleEnabled = plan.isShuffleEnabled ?: entity.isShuffleEnabled,
                repeatMode = plan.repeatMode ?: entity.repeatMode,
                markActive = entity.isActive,
                preserveExistingFlags = true,
            )
            MutationOutcome.Success(
                PlaybackQueueDetail(
                    summary = updatedSummary,
                    songs = plan.activeSongs,
                    originalSongs = plan.originalSongs,
                    originalPlaylistIds = plan.originalPlaylistIds,
                )
            )
        }
    }

    suspend fun sortQueue(
        queueId: String,
        sortOption: QueueSortOption,
        bypassLock: Boolean = false,
    ): MutationOutcome = mutateQueueSongs(queueId, bypassLock) { detail ->
        val result = MultiQueueOperations.sortSongs(
            songs = detail.songs,
            currentIndex = detail.summary.safeCurrentIndex,
            sortOption = sortOption,
        )
        QueueMutationPlan(
            activeSongs = result.songs,
            originalSongs = result.songs,
            originalPlaylistIds = List(result.songs.size) { detail.summary.playlistId },
            currentIndex = result.currentIndex,
            currentPositionMs = detail.summary.currentPositionMs,
            isShuffleEnabled = false,
        )
    }

    suspend fun reverseQueue(
        queueId: String,
        bypassLock: Boolean = false,
    ): MutationOutcome = mutateQueueSongs(queueId, bypassLock) { detail ->
        val result = MultiQueueOperations.reverseSongs(
            songs = detail.songs,
            currentIndex = detail.summary.safeCurrentIndex,
        )
        QueueMutationPlan(
            activeSongs = result.songs,
            originalSongs = result.songs,
            originalPlaylistIds = List(result.songs.size) { detail.summary.playlistId },
            currentIndex = result.currentIndex,
            currentPositionMs = detail.summary.currentPositionMs,
        )
    }

    suspend fun deduplicateQueue(
        queueId: String,
        bypassLock: Boolean = false,
    ): MutationOutcome = mutateQueueSongs(queueId, bypassLock) { detail ->
        val result = MultiQueueOperations.deduplicateSongs(
            songs = detail.songs,
            currentIndex = detail.summary.safeCurrentIndex,
        )
        QueueMutationPlan(
            activeSongs = result.songs,
            originalSongs = result.songs,
            originalPlaylistIds = List(result.songs.size) { detail.summary.playlistId },
            currentIndex = result.currentIndex,
            currentPositionMs = detail.summary.currentPositionMs,
        )
    }

    suspend fun clearPlayedSongs(
        queueId: String,
        bypassLock: Boolean = false,
    ): MutationOutcome = mutateQueueSongs(queueId, bypassLock) { detail ->
        val result = MultiQueueOperations.clearPlayedSongs(
            songs = detail.songs,
            currentIndex = detail.summary.safeCurrentIndex,
        )
        QueueMutationPlan(
            activeSongs = result.songs,
            originalSongs = result.songs,
            originalPlaylistIds = List(result.songs.size) { detail.summary.playlistId },
            currentIndex = result.currentIndex,
            currentPositionMs = detail.summary.currentPositionMs,
        )
    }

    suspend fun mergeQueues(
        sourceQueueId: String,
        targetQueueId: String,
        bypassTargetLock: Boolean = false,
    ): MutationOutcome {
        if (sourceQueueId == targetQueueId) return MutationOutcome.NotFound
        val source = getQueueDetail(sourceQueueId) ?: return MutationOutcome.NotFound
        return mutateQueueSongs(targetQueueId, bypassLock = bypassTargetLock) { target ->
            val combinedActive = target.songs + source.songs
            val combinedOrig = target.originalSongs + source.originalSongs
            val combinedPlaylistIds = target.originalPlaylistIds + source.originalPlaylistIds
            QueueMutationPlan(
                activeSongs = combinedActive,
                originalSongs = combinedOrig,
                originalPlaylistIds = combinedPlaylistIds,
                currentIndex = target.summary.safeCurrentIndex,
                currentPositionMs = target.summary.currentPositionMs,
            )
        }
    }

    suspend fun enqueueSongsToQueue(
        targetQueueId: String,
        songsToAdd: List<Song>,
        playNext: Boolean,
        bypassTargetLock: Boolean = false,
        insertOffset: Int = 0,
    ): MutationOutcome {
        if (songsToAdd.isEmpty()) return MutationOutcome.NotFound
        return mutateQueueSongs(targetQueueId, bypassLock = bypassTargetLock) { target ->
            val active = target.songs.toMutableList()
            val insertIndex = if (playNext && active.isNotEmpty()) {
                (target.summary.safeCurrentIndex + 1 + insertOffset.coerceAtLeast(0)).coerceIn(0, active.size)
            } else {
                active.size
            }
            active.addAll(insertIndex, songsToAdd)

            val orig = target.originalSongs.toMutableList()
            orig.addAll(songsToAdd)
            val origIds = target.originalPlaylistIds.toMutableList()
            repeat(songsToAdd.size) { origIds.add(target.summary.playlistId) }

            QueueMutationPlan(
                activeSongs = active,
                originalSongs = orig,
                originalPlaylistIds = origIds,
                currentIndex = target.summary.safeCurrentIndex,
                currentPositionMs = target.summary.currentPositionMs,
            )
        }
    }

    suspend fun moveOrCopySongs(
        sourceQueueId: String,
        targetQueueId: String,
        sourceIndices: List<Int>,
        removeFromSource: Boolean,
        playNext: Boolean,
        bypassSourceLock: Boolean = false,
        bypassTargetLock: Boolean = false,
        insertOffset: Int = 0,
    ): MutationOutcome {
        val sourceDetail = getQueueDetail(sourceQueueId) ?: return MutationOutcome.NotFound
        val targetEntity = getQueueSummary(targetQueueId) ?: return MutationOutcome.NotFound
        if (removeFromSource && sourceDetail.summary.isLocked && !bypassSourceLock) {
            return MutationOutcome.Locked(sourceDetail.summary.queueId, sourceDetail.summary.title)
        }
        if (targetEntity.isLocked && !bypassTargetLock) {
            return MutationOutcome.Locked(targetEntity.queueId, targetEntity.title)
        }

        val validIndices = sourceIndices.distinct().filter { it in sourceDetail.songs.indices }.sorted()
        if (validIndices.isEmpty()) return MutationOutcome.NotFound
        val selectedSongs = validIndices.map { sourceDetail.songs[it] }

        val targetResult = enqueueSongsToQueue(
            targetQueueId = targetQueueId,
            songsToAdd = selectedSongs,
            playNext = playNext,
            bypassTargetLock = bypassTargetLock,
            insertOffset = insertOffset,
        )
        if (targetResult !is MutationOutcome.Success) return targetResult

        if (removeFromSource && sourceQueueId != targetQueueId) {
            val removeSet = validIndices.toHashSet()
            mutateQueueSongs(sourceQueueId, bypassLock = bypassSourceLock) { src ->
                val remaining = src.songs.filterIndexed { idx, _ -> idx !in removeSet }
                val oldCursor = src.summary.safeCurrentIndex
                val removedBeforeCursor = validIndices.count { it < oldCursor }
                val newCursor = if (remaining.isEmpty()) 0 else (oldCursor - removedBeforeCursor).coerceIn(0, remaining.lastIndex)
                val currentWasRemoved = oldCursor in removeSet
                QueueMutationPlan(
                    activeSongs = remaining,
                    originalSongs = remaining,
                    originalPlaylistIds = List(remaining.size) { src.summary.playlistId },
                    currentIndex = newCursor,
                    currentPositionMs = if (currentWasRemoved) 0L else src.summary.currentPositionMs,
                )
            }
        }
        return targetResult
    }

    /**
     * Applies Live Sync to Folder/Playlist queues when [QueueSyncMode.LIVE_SYNC] is active.
     */
    suspend fun reconcileLiveSyncIfEnabled(
        queueId: String,
        latestContextSongs: List<Song>,
    ): PlaybackQueueDetail? = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entity = playbackQueueDao.getQueueById(queueId) ?: return@withLock null
            val detail = loadDetailLocked(entity)
            if (entity.isLocked || QueueSyncMode.fromStorageKey(entity.syncMode) != QueueSyncMode.LIVE_SYNC) {
                return@withLock detail
            }
            val reconciled = MultiQueueOperations.reconcileLiveSync(
                savedSongs = detail.songs,
                latestContextSongs = latestContextSongs,
                currentIndex = detail.summary.safeCurrentIndex,
                currentMediaId = detail.summary.currentMediaId,
            )
            val oldIds = detail.songs.map { it.id }
            val newIds = reconciled.songs.map { it.id }
            val reconciledOriginal = if (entity.isShuffleEnabled) {
                MultiQueueOperations.reconcileLiveSync(
                    savedSongs = detail.originalSongs,
                    latestContextSongs = latestContextSongs,
                    currentIndex = 0,
                    currentMediaId = detail.summary.currentMediaId,
                ).songs
            } else {
                reconciled.songs
            }
            if (oldIds == newIds &&
                reconciled.currentIndex == detail.summary.safeCurrentIndex &&
                detail.originalSongs.map { it.id } == reconciledOriginal.map { it.id }
            ) {
                return@withLock detail
            }
            val currentSameTrack = reconciled.songs.getOrNull(reconciled.currentIndex)?.id == detail.summary.currentMediaId
            val updatedSummary = saveOrUpdateQueueLocked(
                descriptor = QueueContextDescriptor(
                    queueId = entity.queueId,
                    title = entity.title,
                    sourceType = QueueSourceType.fromStorageKey(entity.sourceType),
                    contextRef = entity.contextRef,
                    playlistId = entity.playlistId,
                    defaultSyncMode = QueueSyncMode.LIVE_SYNC,
                ),
                activeSongs = reconciled.songs,
                originalSongs = reconciledOriginal,
                originalPlaylistIds = List(reconciledOriginal.size) { entity.playlistId },
                currentIndex = reconciled.currentIndex,
                currentPositionMs = if (currentSameTrack) entity.currentPositionMs else 0L,
                isShuffleEnabled = entity.isShuffleEnabled,
                repeatMode = entity.repeatMode,
                markActive = entity.isActive,
                preserveExistingFlags = true,
            )
            PlaybackQueueDetail(
                summary = updatedSummary,
                songs = reconciled.songs,
                originalSongs = reconciledOriginal,
                originalPlaylistIds = List(reconciledOriginal.size) { entity.playlistId },
            )
        }
    }

    suspend fun resolveNextChainQueue(finishedQueueId: String): PlaybackQueueSummary? = withContext(Dispatchers.IO) {
        val finished = playbackQueueDao.getQueueById(finishedQueueId) ?: return@withContext null
        val targetId = finished.chainTargetQueueId?.takeIf { it != finishedQueueId }
        val all = playbackQueueDao.getAllQueuesOnce()
        if (targetId != null) {
            all.firstOrNull { it.queueId == targetId && it.trackCount > 0 }?.let { return@withContext it.toSummary() }
        }
        // Fallback: prefer pinned queues first, then most recently played non-empty queue.
        all.firstOrNull { it.queueId != finishedQueueId && it.trackCount > 0 && it.isPinned }?.toSummary()
            ?: all.firstOrNull { it.queueId != finishedQueueId && it.trackCount > 0 }?.toSummary()
    }

    suspend fun enforceLruCap(capOverride: Int? = null) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            enforceLruLimitLocked(capOverride)
        }
    }

    suspend fun exportAllForBackup(): List<PlaybackQueueDetail> = withContext(Dispatchers.IO) {
        val entities = playbackQueueDao.getAllQueuesOnce()
        val allItems = playbackQueueDao.getAllQueueItemsOnce()
        val itemsByQueue = allItems.groupBy { it.queueId }
        entities.map { entity ->
            val items = itemsByQueue[entity.queueId].orEmpty()
            val activeItems = items.filter { it.orderKind == QueueOrderKind.ACTIVE }.sortedBy { it.sortOrder }
            val originalItems = items.filter { it.orderKind == QueueOrderKind.ORIGINAL }.sortedBy { it.sortOrder }
            buildDetail(entity, activeItems, originalItems)
        }
    }

    suspend fun replaceAllFromBackup(details: List<PlaybackQueueDetail>) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val entities = ArrayList<PlaybackQueueEntity>(details.size)
            val allItems = ArrayList<PlaybackQueueItemEntity>()
            var hasActive = false
            details.forEach { detail ->
                val summary = detail.summary
                val isActive = summary.isActive && !hasActive
                if (isActive) hasActive = true
                val entity = buildEntity(
                    descriptor = QueueContextDescriptor(
                        queueId = summary.queueId,
                        title = summary.title,
                        sourceType = summary.sourceType,
                        contextRef = summary.contextRef,
                        playlistId = summary.playlistId,
                        defaultSyncMode = summary.syncMode,
                    ),
                    activeSongs = detail.songs,
                    currentIndex = summary.currentIndex,
                    currentPositionMs = summary.currentPositionMs,
                    isShuffleEnabled = summary.isShuffleEnabled,
                    repeatMode = summary.repeatMode,
                    isPinned = summary.isPinned,
                    isLocked = summary.isLocked,
                    syncMode = summary.syncMode,
                    finishAction = summary.finishAction,
                    chainTargetQueueId = summary.chainTargetQueueId,
                    playbackSpeed = summary.playbackSpeed,
                    isActive = isActive,
                    createdAtMs = summary.createdAtMs,
                    lastPlayedAtMs = summary.lastPlayedAtMs,
                    updatedAtMs = summary.updatedAtMs,
                )
                entities.add(entity)
                allItems.addAll(buildItemEntities(entity.queueId, QueueOrderKind.ACTIVE, detail.songs, List(detail.songs.size) { summary.playlistId }))
                if (detail.originalSongs.isNotEmpty() && detail.originalSongs.map { it.id } != detail.songs.map { it.id }) {
                    allItems.addAll(buildItemEntities(entity.queueId, QueueOrderKind.ORIGINAL, detail.originalSongs, detail.originalPlaylistIds))
                }
            }
            playbackQueueDao.replaceAllQueuesAndItems(entities, allItems)
        }
    }

    private suspend fun saveOrUpdateQueueLocked(
        descriptor: QueueContextDescriptor,
        activeSongs: List<Song>,
        originalSongs: List<Song>,
        originalPlaylistIds: List<String?>,
        currentIndex: Int,
        currentPositionMs: Long,
        isShuffleEnabled: Boolean,
        repeatMode: Int,
        markActive: Boolean,
        preserveExistingFlags: Boolean,
        playbackSpeedOverride: Float? = null,
        overridePlaybackSpeed: Boolean = false,
    ): PlaybackQueueSummary {
        val existing = playbackQueueDao.getQueueById(descriptor.queueId)
        val now = System.currentTimeMillis()
        val isFolderOrPlaylist =
            descriptor.sourceType == QueueSourceType.FOLDER || descriptor.sourceType == QueueSourceType.PLAYLIST
        val defaultSync = if (isFolderOrPlaylist && userPreferencesRepository.folderPlaylistLiveSyncDefaultFlow.first()) {
            QueueSyncMode.LIVE_SYNC
        } else {
            QueueSyncMode.FROZEN_SNAPSHOT
        }
        val defaultFinish = userPreferencesRepository.defaultQueueFinishActionFlow.first()

        val effectiveTitle = if (preserveExistingFlags && existing != null && descriptor.sourceType == QueueSourceType.CUSTOM) {
            existing.title
        } else {
            descriptor.title
        }
        val effectivePinned = if (preserveExistingFlags) existing?.isPinned ?: false else false
        val effectiveLocked = if (preserveExistingFlags) existing?.isLocked ?: false else false
        val effectiveSyncMode = if (preserveExistingFlags && existing != null) {
            QueueSyncMode.fromStorageKey(existing.syncMode)
        } else {
            descriptor.defaultSyncMode ?: defaultSync
        }
        val effectiveFinishAction = if (preserveExistingFlags && existing != null) {
            QueueFinishAction.fromStorageKey(existing.finishAction)
        } else {
            defaultFinish
        }
        val effectiveChainTarget = if (preserveExistingFlags) existing?.chainTargetQueueId else null
        val effectivePlaybackSpeed = when {
            overridePlaybackSpeed -> playbackSpeedOverride
            preserveExistingFlags -> existing?.playbackSpeed
            else -> playbackSpeedOverride
        }

        val entity = buildEntity(
            descriptor = descriptor.copy(title = effectiveTitle),
            activeSongs = activeSongs,
            currentIndex = currentIndex,
            currentPositionMs = currentPositionMs,
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            isPinned = effectivePinned,
            isLocked = effectiveLocked,
            syncMode = effectiveSyncMode,
            finishAction = effectiveFinishAction,
            chainTargetQueueId = effectiveChainTarget,
            playbackSpeed = effectivePlaybackSpeed,
            isActive = markActive,
            createdAtMs = existing?.createdAtMs?.takeIf { it > 0L } ?: now,
            lastPlayedAtMs = if (markActive) now else existing?.lastPlayedAtMs ?: now,
            updatedAtMs = now,
        )

        val activeItemEntities = buildItemEntities(
            queueId = entity.queueId,
            orderKind = QueueOrderKind.ACTIVE,
            songs = activeSongs,
            playlistIds = List(activeSongs.size) { descriptor.playlistId },
        )
        val originalItemEntities = if (
            originalSongs.isNotEmpty() &&
            originalSongs.map { it.id } != activeSongs.map { it.id }
        ) {
            buildItemEntities(
                queueId = entity.queueId,
                orderKind = QueueOrderKind.ORIGINAL,
                songs = originalSongs,
                playlistIds = originalPlaylistIds,
            )
        } else {
            null
        }

        playbackQueueDao.saveQueueWithItems(
            queue = entity,
            activeItems = activeItemEntities,
            originalItems = originalItemEntities,
            markActiveExclusive = markActive,
        )
        enforceLruLimitLocked()
        return entity.toSummary()
    }

    private suspend fun enforceLruLimitLocked(capOverride: Int? = null) {
        val cap = capOverride ?: userPreferencesRepository.multiQueueLruCapFlow.first()
        if (cap <= 0) return // <= 0 means Unlimited
        val unpinnedInactiveIds = playbackQueueDao.getUnpinnedInactiveQueueIdsNewestFirst()
        // Reserve one slot when an unpinned queue is currently active so total unpinned <= cap.
        val activeEntity = playbackQueueDao.getActiveQueueOnce()
        val maxInactiveUnpinned = if (activeEntity != null && !activeEntity.isPinned && !activeEntity.isLocked) {
            (cap - 1).coerceAtLeast(0)
        } else {
            cap
        }
        if (unpinnedInactiveIds.size > maxInactiveUnpinned) {
            val toDelete = unpinnedInactiveIds.drop(maxInactiveUnpinned)
            if (toDelete.isNotEmpty()) {
                playbackQueueDao.deleteQueues(toDelete)
            }
        }
    }

    private suspend fun loadDetailLocked(entity: PlaybackQueueEntity): PlaybackQueueDetail {
        val activeItems = playbackQueueDao.getQueueItemsOnce(entity.queueId, QueueOrderKind.ACTIVE)
        val originalItems = playbackQueueDao.getQueueItemsOnce(entity.queueId, QueueOrderKind.ORIGINAL)
        return buildDetail(entity, activeItems, originalItems)
    }

    private fun buildDetail(
        entity: PlaybackQueueEntity,
        activeItems: List<PlaybackQueueItemEntity>,
        originalItems: List<PlaybackQueueItemEntity>,
    ): PlaybackQueueDetail {
        val activeSongs = activeItems.map { it.toSong() }
        val originalSongs = if (originalItems.isNotEmpty()) originalItems.map { it.toSong() } else activeSongs
        val originalPlaylistIds = if (originalItems.isNotEmpty()) {
            originalItems.map { it.playlistId }
        } else {
            activeItems.map { it.playlistId }
        }
        return PlaybackQueueDetail(
            summary = entity.toSummary(),
            songs = activeSongs,
            originalSongs = originalSongs,
            originalPlaylistIds = originalPlaylistIds,
        )
    }

    private fun buildEntity(
        descriptor: QueueContextDescriptor,
        activeSongs: List<Song>,
        currentIndex: Int,
        currentPositionMs: Long,
        isShuffleEnabled: Boolean,
        repeatMode: Int,
        isPinned: Boolean,
        isLocked: Boolean,
        syncMode: QueueSyncMode,
        finishAction: QueueFinishAction,
        chainTargetQueueId: String?,
        playbackSpeed: Float? = null,
        isActive: Boolean,
        createdAtMs: Long,
        lastPlayedAtMs: Long,
        updatedAtMs: Long,
    ): PlaybackQueueEntity {
        val safeIndex = if (activeSongs.isEmpty()) 0 else currentIndex.coerceIn(0, activeSongs.lastIndex)
        val currentSong = activeSongs.getOrNull(safeIndex)
        val totalDuration = activeSongs.sumOf { it.duration.coerceAtLeast(0L) }
        val remainingDuration = MultiQueueOperations.computeRemainingDurationMs(
            songs = activeSongs,
            currentIndex = safeIndex,
            currentPositionMs = currentPositionMs,
        )
        val artworkHints = MultiQueueOperations.extractDistinctArtworkHints(activeSongs, 4)
        return PlaybackQueueEntity(
            queueId = descriptor.queueId,
            title = descriptor.title,
            sourceType = descriptor.sourceType.storageKey,
            contextRef = descriptor.contextRef,
            playlistId = descriptor.playlistId,
            trackCount = activeSongs.size,
            currentIndex = safeIndex,
            currentMediaId = currentSong?.id,
            currentTitle = currentSong?.title,
            currentArtist = currentSong?.displayArtist,
            currentArtworkUri = currentSong?.albumArtUriString,
            currentDurationMs = currentSong?.duration?.coerceAtLeast(0L) ?: 0L,
            currentPositionMs = currentPositionMs.coerceAtLeast(0L),
            totalDurationMs = totalDuration,
            remainingDurationMs = remainingDuration,
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            isPinned = isPinned,
            isLocked = isLocked,
            syncMode = syncMode.storageKey,
            finishAction = finishAction.storageKey,
            chainTargetQueueId = chainTargetQueueId,
            playbackSpeed = playbackSpeed,
            isActive = isActive,
            hasStreamingItems = MultiQueueOperations.hasStreamingTracks(activeSongs),
            artworkUrisJson = json.encodeToString(artworkHints),
            lastPlayedAtMs = lastPlayedAtMs,
            updatedAtMs = updatedAtMs,
            createdAtMs = createdAtMs,
        )
    }

    private fun buildItemEntities(
        queueId: String,
        orderKind: String,
        songs: List<Song>,
        playlistIds: List<String?>,
    ): List<PlaybackQueueItemEntity> =
        songs.mapIndexed { idx, song ->
            PlaybackQueueItemEntity(
                queueId = queueId,
                orderKind = orderKind,
                sortOrder = idx,
                mediaId = song.id,
                uri = song.contentUriString,
                title = song.title,
                artist = song.artist,
                artistId = song.artistId,
                albumTitle = song.album,
                albumId = song.albumId,
                albumArtist = song.albumArtist,
                path = song.path,
                artworkUri = song.albumArtUriString,
                durationMs = song.duration.coerceAtLeast(0L),
                genre = song.genre,
                trackNumber = song.trackNumber,
                discNumber = song.discNumber,
                year = song.year,
                dateAdded = song.dateAdded,
                mimeType = song.mimeType,
                bitrate = song.bitrate,
                sampleRate = song.sampleRate,
                playlistId = playlistIds.getOrNull(idx),
                navidromeId = song.navidromeId,
                jellyfinId = song.jellyfinId,
            )
        }

    private fun PlaybackQueueEntity.toSummary(): PlaybackQueueSummary {
        val decodedArtworks = runCatching {
            json.decodeFromString<List<String>>(artworkUrisJson)
        }.getOrDefault(emptyList())
        return PlaybackQueueSummary(
            queueId = queueId,
            title = title,
            sourceType = QueueSourceType.fromStorageKey(sourceType),
            contextRef = contextRef,
            playlistId = playlistId,
            trackCount = trackCount,
            currentIndex = currentIndex,
            currentMediaId = currentMediaId,
            currentTitle = currentTitle,
            currentArtist = currentArtist,
            currentArtworkUri = currentArtworkUri,
            currentDurationMs = currentDurationMs,
            currentPositionMs = currentPositionMs,
            totalDurationMs = totalDurationMs,
            remainingDurationMs = remainingDurationMs,
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            isPinned = isPinned,
            isLocked = isLocked,
            syncMode = QueueSyncMode.fromStorageKey(syncMode),
            finishAction = QueueFinishAction.fromStorageKey(finishAction),
            chainTargetQueueId = chainTargetQueueId,
            playbackSpeed = playbackSpeed,
            isActive = isActive,
            hasStreamingItems = hasStreamingItems,
            artworkUris = decodedArtworks.toImmutableList(),
            lastPlayedAtMs = lastPlayedAtMs,
            updatedAtMs = updatedAtMs,
            createdAtMs = createdAtMs,
        )
    }

    private fun PlaybackQueueItemEntity.toSong(): Song = Song(
        id = mediaId,
        title = title,
        artist = artist,
        artistId = artistId,
        album = albumTitle,
        albumId = albumId,
        albumArtist = albumArtist,
        path = path,
        contentUriString = uri,
        albumArtUriString = artworkUri,
        duration = durationMs,
        genre = genre,
        trackNumber = trackNumber,
        discNumber = discNumber,
        year = year,
        dateAdded = dateAdded,
        mimeType = mimeType,
        bitrate = bitrate,
        sampleRate = sampleRate,
        navidromeId = navidromeId,
        jellyfinId = jellyfinId,
    )
}
