package com.drliki.MusicLi.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.drliki.MusicLi.data.model.QueueOrderKind
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackQueueDao {
    @Query(
        """
        SELECT * FROM playback_queues
        ORDER BY is_active DESC, is_pinned DESC, last_played_at_ms DESC, updated_at_ms DESC
        """
    )
    fun observeAllQueues(): Flow<List<PlaybackQueueEntity>>

    @Query(
        """
        SELECT * FROM playback_queues
        ORDER BY is_active DESC, is_pinned DESC, last_played_at_ms DESC, updated_at_ms DESC
        """
    )
    suspend fun getAllQueuesOnce(): List<PlaybackQueueEntity>

    @Query("SELECT * FROM playback_queues WHERE queue_id = :queueId LIMIT 1")
    fun observeQueueById(queueId: String): Flow<PlaybackQueueEntity?>

    @Query("SELECT * FROM playback_queues WHERE queue_id = :queueId LIMIT 1")
    suspend fun getQueueById(queueId: String): PlaybackQueueEntity?

    @Query("SELECT * FROM playback_queues WHERE is_active = 1 ORDER BY last_played_at_ms DESC LIMIT 1")
    fun observeActiveQueue(): Flow<PlaybackQueueEntity?>

    @Query("SELECT * FROM playback_queues WHERE is_active = 1 ORDER BY last_played_at_ms DESC LIMIT 1")
    suspend fun getActiveQueueOnce(): PlaybackQueueEntity?

    @Query(
        """
        SELECT * FROM playback_queue_items
        WHERE queue_id = :queueId AND order_kind = :orderKind
        ORDER BY sort_order ASC
        """
    )
    suspend fun getQueueItemsOnce(
        queueId: String,
        orderKind: String = QueueOrderKind.ACTIVE
    ): List<PlaybackQueueItemEntity>

    @Query(
        """
        SELECT * FROM playback_queue_items
        WHERE queue_id = :queueId AND order_kind = :orderKind
        ORDER BY sort_order ASC
        """
    )
    fun observeQueueItems(
        queueId: String,
        orderKind: String = QueueOrderKind.ACTIVE
    ): Flow<List<PlaybackQueueItemEntity>>

    @Query("SELECT * FROM playback_queue_items ORDER BY queue_id ASC, order_kind ASC, sort_order ASC")
    suspend fun getAllQueueItemsOnce(): List<PlaybackQueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueue(queue: PlaybackQueueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueues(queues: List<PlaybackQueueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<PlaybackQueueItemEntity>)

    @Query("DELETE FROM playback_queue_items WHERE queue_id = :queueId")
    suspend fun deleteItemsForQueue(queueId: String)

    @Query("DELETE FROM playback_queue_items WHERE queue_id = :queueId AND order_kind = :orderKind")
    suspend fun deleteItemsByKind(queueId: String, orderKind: String)

    @Query("DELETE FROM playback_queues WHERE queue_id = :queueId")
    suspend fun deleteQueue(queueId: String)

    @Query("DELETE FROM playback_queues WHERE queue_id IN (:queueIds)")
    suspend fun deleteQueues(queueIds: List<String>)

    @Query("DELETE FROM playback_queues")
    suspend fun deleteAllQueues()

    @Query("UPDATE playback_queues SET is_active = CASE WHEN queue_id = :queueId THEN 1 ELSE 0 END")
    suspend fun setOnlyActiveQueue(queueId: String)

    @Query("UPDATE playback_queues SET is_active = 0")
    suspend fun clearAllActiveFlags()

    @Query(
        """
        UPDATE playback_queues
        SET current_index = :currentIndex,
            current_media_id = :currentMediaId,
            current_title = :currentTitle,
            current_artist = :currentArtist,
            current_artwork_uri = :currentArtworkUri,
            current_duration_ms = :currentDurationMs,
            current_position_ms = :currentPositionMs,
            remaining_duration_ms = :remainingDurationMs,
            is_shuffle_enabled = :isShuffleEnabled,
            repeat_mode = :repeatMode,
            last_played_at_ms = :lastPlayedAtMs,
            updated_at_ms = :updatedAtMs
        WHERE queue_id = :queueId
        """
    )
    suspend fun updateCursorAndPlaybackFlags(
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
    )

    @Query("UPDATE playback_queues SET is_pinned = :isPinned, updated_at_ms = :updatedAtMs WHERE queue_id = :queueId")
    suspend fun updatePinned(queueId: String, isPinned: Boolean, updatedAtMs: Long)

    @Query("UPDATE playback_queues SET is_locked = :isLocked, updated_at_ms = :updatedAtMs WHERE queue_id = :queueId")
    suspend fun updateLocked(queueId: String, isLocked: Boolean, updatedAtMs: Long)

    @Query("UPDATE playback_queues SET title = :title, updated_at_ms = :updatedAtMs WHERE queue_id = :queueId")
    suspend fun updateTitle(queueId: String, title: String, updatedAtMs: Long)

    @Query("UPDATE playback_queues SET sync_mode = :syncMode, updated_at_ms = :updatedAtMs WHERE queue_id = :queueId")
    suspend fun updateSyncMode(queueId: String, syncMode: String, updatedAtMs: Long)

    @Query("UPDATE playback_queues SET playback_speed = :playbackSpeed, updated_at_ms = :updatedAtMs WHERE queue_id = :queueId")
    suspend fun updatePlaybackSpeed(queueId: String, playbackSpeed: Float?, updatedAtMs: Long)

    @Query(
        """
        UPDATE playback_queues
        SET finish_action = :finishAction,
            chain_target_queue_id = :chainTargetQueueId,
            updated_at_ms = :updatedAtMs
        WHERE queue_id = :queueId
        """
    )
    suspend fun updateFinishAction(
        queueId: String,
        finishAction: String,
        chainTargetQueueId: String?,
        updatedAtMs: Long,
    )

    @Query(
        """
        SELECT queue_id FROM playback_queues
        WHERE is_pinned = 0 AND is_locked = 0 AND is_active = 0
        ORDER BY last_played_at_ms DESC, updated_at_ms DESC
        """
    )
    suspend fun getUnpinnedInactiveQueueIdsNewestFirst(): List<String>

    @Transaction
    suspend fun saveQueueWithItems(
        queue: PlaybackQueueEntity,
        activeItems: List<PlaybackQueueItemEntity>,
        originalItems: List<PlaybackQueueItemEntity>?,
        markActiveExclusive: Boolean,
    ) {
        if (markActiveExclusive && queue.isActive) {
            clearAllActiveFlags()
        }
        upsertQueue(queue)
        deleteItemsForQueue(queue.queueId)
        if (activeItems.isNotEmpty()) {
            activeItems.chunked(500).forEach { insertItems(it) }
        }
        if (!originalItems.isNullOrEmpty()) {
            originalItems.chunked(500).forEach { insertItems(it) }
        }
    }

    @Transaction
    suspend fun replaceAllQueuesAndItems(
        queues: List<PlaybackQueueEntity>,
        items: List<PlaybackQueueItemEntity>,
    ) {
        deleteAllQueues()
        if (queues.isNotEmpty()) {
            upsertQueues(queues)
        }
        if (items.isNotEmpty()) {
            items.chunked(500).forEach { insertItems(it) }
        }
    }
}
