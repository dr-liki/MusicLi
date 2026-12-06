package com.drliki.MusicLi.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "playback_queue_items",
    primaryKeys = ["queue_id", "order_kind", "sort_order"],
    foreignKeys = [
        ForeignKey(
            entity = PlaybackQueueEntity::class,
            parentColumns = ["queue_id"],
            childColumns = ["queue_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["queue_id", "order_kind", "sort_order"]),
        Index(value = ["media_id"]),
    ]
)
data class PlaybackQueueItemEntity(
    @ColumnInfo(name = "queue_id")
    val queueId: String,
    @ColumnInfo(name = "order_kind")
    val orderKind: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
    @ColumnInfo(name = "media_id")
    val mediaId: String,
    @ColumnInfo(name = "uri")
    val uri: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "artist_id")
    val artistId: Long = -1L,
    @ColumnInfo(name = "album_title")
    val albumTitle: String = "",
    @ColumnInfo(name = "album_id")
    val albumId: Long = -1L,
    @ColumnInfo(name = "album_artist")
    val albumArtist: String? = null,
    @ColumnInfo(name = "path")
    val path: String = "",
    @ColumnInfo(name = "artwork_uri")
    val artworkUri: String? = null,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "genre")
    val genre: String? = null,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int = 0,
    @ColumnInfo(name = "disc_number")
    val discNumber: Int? = null,
    @ColumnInfo(name = "year")
    val year: Int = 0,
    @ColumnInfo(name = "date_added")
    val dateAdded: Long = 0L,
    @ColumnInfo(name = "mime_type")
    val mimeType: String? = null,
    @ColumnInfo(name = "bitrate")
    val bitrate: Int? = null,
    @ColumnInfo(name = "sample_rate")
    val sampleRate: Int? = null,
    @ColumnInfo(name = "playlist_id")
    val playlistId: String? = null,
    @ColumnInfo(name = "navidrome_id")
    val navidromeId: String? = null,
    @ColumnInfo(name = "jellyfin_id")
    val jellyfinId: String? = null,
)
