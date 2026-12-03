package com.drliki.MusicLi.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playback_events",
    indices = [
        Index("song_id"),
        Index("end_timestamp"),
        Index("start_timestamp"),
    ]
)
data class PlaybackEventEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "song_id")
    val songId: String,

    @ColumnInfo(name = "timestamp")
    val timestamp: Long,

    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,

    @ColumnInfo(name = "start_timestamp")
    val startTimestamp: Long,

    @ColumnInfo(name = "end_timestamp")
    val endTimestamp: Long,

    @ColumnInfo(name = "track_duration_ms")
    val trackDurationMs: Long = 0L,

    @ColumnInfo(name = "source_type")
    val sourceType: String = SOURCE_LOCAL,
) {
    companion object {
        const val SOURCE_LOCAL = "LOCAL"
        const val SOURCE_EXPLORE = "EXPLORE"
        const val SOURCE_NAVIDROME = "NAVIDROME"
        const val SOURCE_JELLYFIN = "JELLYFIN"

        fun inferSourceType(songId: String): String = when {
            songId.startsWith("saavn_") -> SOURCE_EXPLORE
            songId.startsWith("navidrome_") -> SOURCE_NAVIDROME
            songId.startsWith("jellyfin_") -> SOURCE_JELLYFIN
            else -> SOURCE_LOCAL
        }
    }
}
