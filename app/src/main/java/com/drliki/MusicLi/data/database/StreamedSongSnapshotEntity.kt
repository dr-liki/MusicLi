package com.drliki.MusicLi.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "streamed_song_snapshots",
    indices = [
        Index("updated_at_ms"),
    ]
)
data class StreamedSongSnapshotEntity(
    @PrimaryKey
    @ColumnInfo(name = "song_id")
    val songId: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "artist")
    val artist: String,

    @ColumnInfo(name = "album")
    val album: String,

    @ColumnInfo(name = "album_artist")
    val albumArtist: String? = null,

    @ColumnInfo(name = "genre")
    val genre: String? = null,

    @ColumnInfo(name = "album_art_uri")
    val albumArtUriString: String? = null,

    @ColumnInfo(name = "content_uri")
    val contentUriString: String = "",

    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,

    @ColumnInfo(name = "year")
    val year: Int = 0,

    @ColumnInfo(name = "mime_type")
    val mimeType: String? = null,

    @ColumnInfo(name = "bitrate")
    val bitrate: Int? = null,

    @ColumnInfo(name = "sample_rate")
    val sampleRate: Int? = null,

    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L,
)
