package com.drliki.MusicLi.data.repository

import com.drliki.MusicLi.data.database.PlaybackQueueDao
import com.drliki.MusicLi.data.database.PlaybackQueueEntity
import com.drliki.MusicLi.data.database.PlaybackQueueItemEntity
import com.drliki.MusicLi.data.model.ExploreSearchTapBehavior
import com.drliki.MusicLi.data.model.FolderSource
import com.drliki.MusicLi.data.model.QueueContextDescriptor
import com.drliki.MusicLi.data.model.QueueFinishAction
import com.drliki.MusicLi.data.model.QueueKey
import com.drliki.MusicLi.data.model.QueueOrderKind
import com.drliki.MusicLi.data.model.QueueSortOption
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.QueueSyncMode
import com.drliki.MusicLi.data.model.Song
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.Runs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class MultiQueueRepositoryTest {

    private lateinit var dao: InMemoryPlaybackQueueDao
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: MultiQueueRepository
    private val lruCapFlow = MutableStateFlow(25)
    private val liveSyncDefaultFlow = MutableStateFlow(true)

    private fun song(id: String, title: String = "Title $id", duration: Long = 120_000L) = Song(
        id = id,
        title = title,
        artist = "Artist",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        contentUriString = "content://media/$id",
        albumArtUriString = "art://$id",
        duration = duration,
        genre = "Rock",
        path = "/Music/$id.mp3",
        mimeType = "audio/mpeg",
        bitrate = null,
        sampleRate = null,
    )

    @BeforeEach
    fun setup() {
        dao = InMemoryPlaybackQueueDao()
        prefs = mockk(relaxed = true)
        every { prefs.multiQueueLruCapFlow } returns lruCapFlow
        every { prefs.folderPlaylistLiveSyncDefaultFlow } returns liveSyncDefaultFlow
        every { prefs.defaultQueueFinishActionFlow } returns MutableStateFlow(QueueFinishAction.STOP)
        every { prefs.exploreSearchTapBehaviorFlow } returns MutableStateFlow(ExploreSearchTapBehavior.ASK)
        every { prefs.multiQueueLegacyMigratedFlow } returns MutableStateFlow(true)
        coEvery { prefs.setMultiQueueLegacyMigrated(any()) } just Runs
        repository = MultiQueueRepository(
            playbackQueueDao = dao,
            userPreferencesRepository = prefs,
            json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
        )
    }

    @Test
    fun `Strict Cursor Lock blocks mutations until unlocked or bypassed`() = runTest {
        val desc = QueueContextDescriptor(
            queueId = QueueKey.album(42L),
            title = "Locked Album",
            sourceType = QueueSourceType.ALBUM,
            contextRef = "42",
        )
        repository.saveOrUpdateQueue(
            descriptor = desc,
            activeSongs = listOf(song("2", "Zulu"), song("1", "Alpha")),
            markActive = true,
        )
        repository.toggleLock(desc.queueId)

        val blocked = repository.sortQueue(desc.queueId, QueueSortOption.TITLE_ASC)
        assertTrue(blocked is MultiQueueRepository.MutationOutcome.Locked)

        val bypassed = repository.sortQueue(desc.queueId, QueueSortOption.TITLE_ASC, bypassLock = true)
        assertTrue(bypassed is MultiQueueRepository.MutationOutcome.Success)
        val detail = repository.getQueueDetail(desc.queueId)!!
        assertEquals(listOf("1", "2"), detail.songs.map { it.id })
    }

    @Test
    fun `LRU retention cap prunes oldest unpinned inactive queues while keeping pinned ones`() = runTest {
        lruCapFlow.value = 2
        val pinned = QueueContextDescriptor(QueueKey.album(1L), "Pinned Album", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(pinned, listOf(song("s1")), markActive = false)
        repository.togglePin(pinned.queueId)

        val unpinned1 = QueueContextDescriptor(QueueKey.album(2L), "Unpinned 1", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(unpinned1, listOf(song("s2")), markActive = false)
        Thread.sleep(5)
        val unpinned2 = QueueContextDescriptor(QueueKey.album(3L), "Unpinned 2", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(unpinned2, listOf(song("s3")), markActive = false)
        Thread.sleep(5)
        val unpinned3 = QueueContextDescriptor(QueueKey.album(4L), "Unpinned 3", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(unpinned3, listOf(song("s4")), markActive = true)

        val ids = repository.getAllQueuesOnce().map { it.queueId }.toSet()
        assertTrue(pinned.queueId in ids)
        assertTrue(unpinned3.queueId in ids)
        assertTrue(unpinned2.queueId in ids)
        assertFalse(unpinned1.queueId in ids)
    }

    @Test
    fun `moveOrCopySongs moves track across queues and updates source cursor`() = runTest {
        val src = QueueContextDescriptor(QueueKey.folder(FolderSource.INTERNAL, "/Music/A"), "Folder A", QueueSourceType.FOLDER)
        val dst = QueueContextDescriptor(QueueKey.playlist("pl1"), "Playlist 1", QueueSourceType.PLAYLIST, playlistId = "pl1")

        repository.saveOrUpdateQueue(src, listOf(song("1"), song("2"), song("3")), currentIndex = 2, markActive = true)
        repository.saveOrUpdateQueue(dst, listOf(song("9")), markActive = false)

        val result = repository.moveOrCopySongs(
            sourceQueueId = src.queueId,
            targetQueueId = dst.queueId,
            sourceIndices = listOf(0),
            removeFromSource = true,
            playNext = false,
        )
        assertTrue(result is MultiQueueRepository.MutationOutcome.Success)

        val updatedSrc = repository.getQueueDetail(src.queueId)!!
        val updatedDst = repository.getQueueDetail(dst.queueId)!!
        assertEquals(listOf("2", "3"), updatedSrc.songs.map { it.id })
        // Removing index 0 shifted source cursor from index 2 ("3") down to index 1 ("3").
        assertEquals(1, updatedSrc.summary.safeCurrentIndex)
        assertEquals(listOf("9", "1"), updatedDst.songs.map { it.id })
    }

    @Test
    fun `exportAllForBackup and replaceAllFromBackup round-trip queues accurately`() = runTest {
        val desc = QueueContextDescriptor(
            queueId = QueueKey.playlist("custom"),
            title = "Road Trip",
            sourceType = QueueSourceType.PLAYLIST,
            playlistId = "custom",
            defaultSyncMode = QueueSyncMode.FROZEN_SNAPSHOT,
        )
        repository.saveOrUpdateQueue(
            descriptor = desc,
            activeSongs = listOf(song("a"), song("b")),
            currentIndex = 1,
            currentPositionMs = 45_000L,
            isShuffleEnabled = true,
            repeatMode = 2,
            markActive = true,
        )
        repository.togglePin(desc.queueId)

        val exported = repository.exportAllForBackup()
        dao.deleteAllQueues()
        assertEquals(0, repository.getAllQueuesOnce().size)

        repository.replaceAllFromBackup(exported)
        val restored = repository.getQueueDetail(desc.queueId)
        assertNotNull(restored)
        assertEquals("Road Trip", restored!!.summary.title)
        assertTrue(restored.summary.isPinned)
        assertTrue(restored.summary.isShuffleEnabled)
        assertEquals(2, restored.summary.repeatMode)
        assertEquals(1, restored.summary.safeCurrentIndex)
        assertEquals(45_000L, restored.summary.currentPositionMs)
        assertEquals(listOf("a", "b"), restored.songs.map { it.id })
    }

    @Test
    fun `locked unpinned inactive queues are exempt from LRU pruning`() = runTest {
        lruCapFlow.value = 1
        val lockedOld = QueueContextDescriptor(QueueKey.album(10L), "Locked Old", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(lockedOld, listOf(song("s1")), markActive = false)
        repository.toggleLock(lockedOld.queueId)

        Thread.sleep(5)
        val unpinnedRecent = QueueContextDescriptor(QueueKey.album(11L), "Recent", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(unpinnedRecent, listOf(song("s2")), markActive = true)

        val ids = repository.getAllQueuesOnce().map { it.queueId }.toSet()
        assertTrue(lockedOld.queueId in ids)
        assertTrue(unpinnedRecent.queueId in ids)
    }

    @Test
    fun `per-queue playbackSpeed and folderPlaylistLiveSyncDefault work cleanly`() = runTest {
        liveSyncDefaultFlow.value = false
        val folderDesc = QueueKey.folderDescriptor(FolderSource.INTERNAL, "/Music/Pod", "Pod")
        val saved = repository.saveOrUpdateQueue(folderDesc, listOf(song("1"), song("2")), markActive = true)
        assertEquals(QueueSyncMode.FROZEN_SNAPSHOT, saved.syncMode)

        repository.setPlaybackSpeed(folderDesc.queueId, 1.35f)
        val updated = repository.getQueueSummary(folderDesc.queueId)!!
        assertEquals(1.35f, updated.playbackSpeed)
    }

    @Test
    fun `splitQueueAt moves tail tracks into new pinned custom queue`() = runTest {
        val desc = QueueContextDescriptor(QueueKey.album(77L), "Full Album", QueueSourceType.ALBUM)
        repository.saveOrUpdateQueue(desc, listOf(song("1"), song("2"), song("3"), song("4")), currentIndex = 0, markActive = true)
        repository.setPlaybackSpeed(desc.queueId, 1.25f)

        val outcome = repository.splitQueueAt(
            sourceQueueId = desc.queueId,
            splitIndex = 2,
            includeSplitTrack = true,
            newTitle = "Second Half",
            removeFromSource = true,
        )
        assertTrue(outcome is MultiQueueRepository.SplitQueueOutcome.Success)
        val success = outcome as MultiQueueRepository.SplitQueueOutcome.Success
        assertEquals(listOf("1", "2"), success.sourceDetail.songs.map { it.id })
        assertTrue(success.createdSummary.isPinned)
        assertEquals("Second Half", success.createdSummary.title)
        assertEquals(1.25f, success.createdSummary.playbackSpeed)
        assertEquals(listOf("3", "4"), repository.getQueueDetail(success.createdSummary.queueId)!!.songs.map { it.id })
    }

    private class InMemoryPlaybackQueueDao : PlaybackQueueDao {
        private val queuesFlow = MutableStateFlow<List<PlaybackQueueEntity>>(emptyList())
        private val itemsByQueue = mutableMapOf<String, List<PlaybackQueueItemEntity>>()
        private val itemsVersionFlow = MutableStateFlow(0)

        private fun sortedQueues(list: List<PlaybackQueueEntity>): List<PlaybackQueueEntity> =
            list.sortedWith(
                compareByDescending<PlaybackQueueEntity> { it.isActive }
                    .thenByDescending { it.isPinned }
                    .thenByDescending { it.lastPlayedAtMs }
                    .thenByDescending { it.updatedAtMs }
            )

        override fun observeAllQueues(): Flow<List<PlaybackQueueEntity>> =
            queuesFlow.map { sortedQueues(it) }

        override suspend fun getAllQueuesOnce(): List<PlaybackQueueEntity> =
            sortedQueues(queuesFlow.value)

        override fun observeQueueById(queueId: String): Flow<PlaybackQueueEntity?> =
            queuesFlow.map { list -> list.firstOrNull { it.queueId == queueId } }

        override suspend fun getQueueById(queueId: String): PlaybackQueueEntity? =
            queuesFlow.value.firstOrNull { it.queueId == queueId }

        override fun observeActiveQueue(): Flow<PlaybackQueueEntity?> =
            queuesFlow.map { list -> list.filter { it.isActive }.maxByOrNull { it.lastPlayedAtMs } }

        override suspend fun getActiveQueueOnce(): PlaybackQueueEntity? =
            queuesFlow.value.filter { it.isActive }.maxByOrNull { it.lastPlayedAtMs }

        override suspend fun getQueueItemsOnce(queueId: String, orderKind: String): List<PlaybackQueueItemEntity> =
            itemsByQueue[queueId].orEmpty().filter { it.orderKind == orderKind }.sortedBy { it.sortOrder }

        override fun observeQueueItems(queueId: String, orderKind: String): Flow<List<PlaybackQueueItemEntity>> =
            itemsVersionFlow.map { getQueueItemsOnce(queueId, orderKind) }

        override suspend fun getAllQueueItemsOnce(): List<PlaybackQueueItemEntity> =
            itemsByQueue.values.flatten()

        override suspend fun upsertQueue(queue: PlaybackQueueEntity) {
            queuesFlow.value = queuesFlow.value.filterNot { it.queueId == queue.queueId } + queue
        }

        override suspend fun upsertQueues(queues: List<PlaybackQueueEntity>) {
            val map = queuesFlow.value.associateBy { it.queueId }.toMutableMap()
            queues.forEach { map[it.queueId] = it }
            queuesFlow.value = map.values.toList()
        }

        override suspend fun insertItems(items: List<PlaybackQueueItemEntity>) {
            items.groupBy { it.queueId }.forEach { (qId, group) ->
                itemsByQueue[qId] = itemsByQueue[qId].orEmpty() + group
            }
            itemsVersionFlow.value++
        }

        override suspend fun deleteItemsForQueue(queueId: String) {
            itemsByQueue.remove(queueId)
            itemsVersionFlow.value++
        }

        override suspend fun deleteItemsByKind(queueId: String, orderKind: String) {
            itemsByQueue[queueId] = itemsByQueue[queueId].orEmpty().filterNot { it.orderKind == orderKind }
            itemsVersionFlow.value++
        }

        override suspend fun deleteQueue(queueId: String) {
            queuesFlow.value = queuesFlow.value.filterNot { it.queueId == queueId }
            itemsByQueue.remove(queueId)
            itemsVersionFlow.value++
        }

        override suspend fun deleteQueues(queueIds: List<String>) {
            val drop = queueIds.toSet()
            queuesFlow.value = queuesFlow.value.filterNot { it.queueId in drop }
            drop.forEach { itemsByQueue.remove(it) }
            itemsVersionFlow.value++
        }

        override suspend fun deleteAllQueues() {
            queuesFlow.value = emptyList()
            itemsByQueue.clear()
            itemsVersionFlow.value++
        }

        override suspend fun setOnlyActiveQueue(queueId: String) {
            queuesFlow.value = queuesFlow.value.map { it.copy(isActive = it.queueId == queueId) }
        }

        override suspend fun clearAllActiveFlags() {
            queuesFlow.value = queuesFlow.value.map { it.copy(isActive = false) }
        }

        override suspend fun updateCursorAndPlaybackFlags(
            queueId: String,
            currentIndex: Int,
            currentMediaId: String?,
            currentTitle: String?,
            currentArtist: String?,
            currentArtworkUri: String?,
            currentDurationMs: Long,
            currentPositionMs: Long,
            remainingDurationMs: Long,
            isShuffleEnabled: Boolean,
            repeatMode: Int,
            lastPlayedAtMs: Long,
            updatedAtMs: Long,
        ) {
            queuesFlow.value = queuesFlow.value.map { q ->
                if (q.queueId == queueId) {
                    q.copy(
                        currentIndex = currentIndex,
                        currentMediaId = currentMediaId,
                        currentTitle = currentTitle,
                        currentArtist = currentArtist,
                        currentArtworkUri = currentArtworkUri,
                        currentDurationMs = currentDurationMs,
                        currentPositionMs = currentPositionMs,
                        remainingDurationMs = remainingDurationMs,
                        isShuffleEnabled = isShuffleEnabled,
                        repeatMode = repeatMode,
                        lastPlayedAtMs = lastPlayedAtMs,
                        updatedAtMs = updatedAtMs,
                    )
                } else q
            }
        }

        override suspend fun updatePinned(queueId: String, isPinned: Boolean, updatedAtMs: Long) {
            queuesFlow.value = queuesFlow.value.map {
                if (it.queueId == queueId) it.copy(isPinned = isPinned, updatedAtMs = updatedAtMs) else it
            }
        }

        override suspend fun updateLocked(queueId: String, isLocked: Boolean, updatedAtMs: Long) {
            queuesFlow.value = queuesFlow.value.map {
                if (it.queueId == queueId) it.copy(isLocked = isLocked, updatedAtMs = updatedAtMs) else it
            }
        }

        override suspend fun updateTitle(queueId: String, title: String, updatedAtMs: Long) {
            queuesFlow.value = queuesFlow.value.map {
                if (it.queueId == queueId) it.copy(title = title, updatedAtMs = updatedAtMs) else it
            }
        }

        override suspend fun updateSyncMode(queueId: String, syncMode: String, updatedAtMs: Long) {
            queuesFlow.value = queuesFlow.value.map {
                if (it.queueId == queueId) it.copy(syncMode = syncMode, updatedAtMs = updatedAtMs) else it
            }
        }

        override suspend fun updatePlaybackSpeed(queueId: String, playbackSpeed: Float?, updatedAtMs: Long) {
            queuesFlow.value = queuesFlow.value.map {
                if (it.queueId == queueId) it.copy(playbackSpeed = playbackSpeed, updatedAtMs = updatedAtMs) else it
            }
        }

        override suspend fun updateFinishAction(
            queueId: String,
            finishAction: String,
            chainTargetQueueId: String?,
            updatedAtMs: Long,
        ) {
            queuesFlow.value = queuesFlow.value.map {
                if (it.queueId == queueId) {
                    it.copy(
                        finishAction = finishAction,
                        chainTargetQueueId = chainTargetQueueId,
                        updatedAtMs = updatedAtMs,
                    )
                } else it
            }
        }

        override suspend fun getUnpinnedInactiveQueueIdsNewestFirst(): List<String> =
            queuesFlow.value
                .filter { !it.isPinned && !it.isLocked && !it.isActive }
                .sortedWith(
                    compareByDescending<PlaybackQueueEntity> { it.lastPlayedAtMs }
                        .thenByDescending { it.updatedAtMs }
                )
                .map { it.queueId }
    }
}
