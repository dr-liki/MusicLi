package com.drliki.MusicLi.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playback_queues",
    indices = [
        Index(value = ["is_active"]),
        Index(value = ["is_pinned", "last_played_at_ms"]),
        Index(value = ["last_played_at_ms"]),
    ]
)
data class PlaybackQueueEntity(
    @PrimaryKey
    @ColumnInfo(name = "queue_id")
    val queueId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "source_type")
    val sourceType: String,
    @ColumnInfo(name = "context_ref")
    val contextRef: String? = null,
    @ColumnInfo(name = "playlist_id")
    val playlistId: String? = null,
    @ColumnInfo(name = "track_count")
    val trackCount: Int = 0,
    @ColumnInfo(name = "current_index")
    val currentIndex: Int = 0,
    @ColumnInfo(name = "current_media_id")
    val currentMediaId: String? = null,
    @ColumnInfo(name = "current_title")
    val currentTitle: String? = null,
    @ColumnInfo(name = "current_artist")
    val currentArtist: String? = null,
    @ColumnInfo(name = "current_artwork_uri")
    val currentArtworkUri: String? = null,
    @ColumnInfo(name = "current_duration_ms")
    val currentDurationMs: Long = 0L,
    @ColumnInfo(name = "current_position_ms")
    val currentPositionMs: Long = 0L,
    @ColumnInfo(name = "total_duration_ms")
    val totalDurationMs: Long = 0L,
    @ColumnInfo(name = "remaining_duration_ms")
    val remainingDurationMs: Long = 0L,
    @ColumnInfo(name = "is_shuffle_enabled")
    val isShuffleEnabled: Boolean = false,
    @ColumnInfo(name = "repeat_mode")
    val repeatMode: Int = 0,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean = false,
    @ColumnInfo(name = "is_locked")
    val isLocked: Boolean = false,
    @ColumnInfo(name = "sync_mode")
    val syncMode: String = "live_sync",
    @ColumnInfo(name = "finish_action")
    val finishAction: String = "stop",
    @ColumnInfo(name = "chain_target_queue_id")
    val chainTargetQueueId: String? = null,
    @ColumnInfo(name = "playback_speed")
    val playbackSpeed: Float? = null,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean = false,
    @ColumnInfo(name = "has_streaming_items")
    val hasStreamingItems: Boolean = false,
    @ColumnInfo(name = "artwork_uris_json")
    val artworkUrisJson: String = "[]",
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long = 0L,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long = 0L,
)
