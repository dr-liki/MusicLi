package com.drliki.MusicLi.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StatsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(entity: PlaybackEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(entities: List<PlaybackEventEntity>)

    @Query("SELECT * FROM playback_events ORDER BY start_timestamp ASC")
    suspend fun getAllEvents(): List<PlaybackEventEntity>

    @Query(
        "SELECT * FROM playback_events " +
            "WHERE end_timestamp >= :startMs AND start_timestamp <= :endMs " +
            "ORDER BY start_timestamp ASC"
    )
    suspend fun getEventsInWindow(startMs: Long, endMs: Long): List<PlaybackEventEntity>

    @Query("SELECT DISTINCT song_id FROM playback_events")
    suspend fun getDistinctSongIds(): List<String>

    @Query("SELECT * FROM playback_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentEvents(limit: Int): List<PlaybackEventEntity>

    @Query("DELETE FROM playback_events WHERE end_timestamp < :cutoffMs")
    suspend fun deleteEventsBefore(cutoffMs: Long)

    @Query("DELETE FROM playback_events")
    suspend fun deleteAllEvents()

    @Transaction
    suspend fun replaceAllEvents(entities: List<PlaybackEventEntity>) {
        deleteAllEvents()
        if (entities.isNotEmpty()) {
            insertEvents(entities)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshots(entities: List<StreamedSongSnapshotEntity>)

    @Query("SELECT * FROM streamed_song_snapshots")
    suspend fun getAllSnapshots(): List<StreamedSongSnapshotEntity>

    @Query("SELECT * FROM streamed_song_snapshots")
    fun observeAllSnapshots(): Flow<List<StreamedSongSnapshotEntity>>

    @Query("DELETE FROM streamed_song_snapshots")
    suspend fun deleteAllSnapshots()

    @Query("DELETE FROM streamed_song_snapshots WHERE song_id IN (:songIds)")
    suspend fun deleteSnapshotsByIds(songIds: List<String>)

    @Query(
        "DELETE FROM streamed_song_snapshots WHERE song_id NOT IN (" +
            "SELECT song_id FROM streamed_song_snapshots ORDER BY updated_at_ms DESC LIMIT :limit" +
            ")"
    )
    suspend fun trimSnapshotsToNewest(limit: Int)
}
