package com.drliki.MusicLi.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.drliki.MusicLi.data.model.Song
import com.google.gson.annotations.SerializedName

/**
 * Persistent favorite record for streamed tracks (e.g. JioSaavn / Explore) whose IDs are
 * non-numeric and therefore cannot live in the `Long`-keyed `favorites` table joined to `songs`.
 * Stores display metadata directly so liked tracks survive the 5,000-entry stats snapshot cap.
 */
@Entity(
    tableName = "streamed_favorites",
    indices = [Index(value = ["timestamp"], unique = false)]
)
data class StreamedFavoriteEntity(
    @PrimaryKey
    @ColumnInfo(name = "song_id")
    @SerializedName(value = "songId", alternate = ["song_id"])
    val songId: String,
    @ColumnInfo(name = "provider")
    val provider: String = PROVIDER_JIOSAAVN,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album_name")
    val albumName: String,
    @ColumnInfo(name = "album_art_uri")
    val albumArtUri: String? = null,
    @ColumnInfo(name = "content_uri")
    val contentUri: String = "",
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "year")
    val year: Int = 0,
    @ColumnInfo(name = "genre")
    val genre: String? = null,
    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis(),
) {
    fun toSong(): Song = Song(
        id = songId,
        title = title,
        artist = artist,
        artistId = -1L,
        album = albumName,
        albumId = -1L,
        path = "",
        contentUriString = contentUri,
        albumArtUriString = albumArtUri,
        duration = durationMs,
        genre = genre,
        year = year,
        dateAdded = timestamp / 1000L,
        mimeType = null,
        bitrate = null,
        sampleRate = null,
        isFavorite = true,
    )

    companion object {
        const val PROVIDER_JIOSAAVN = "JIOSAAVN"
    }
}

fun Song.toStreamedFavoriteEntity(
    provider: String = StreamedFavoriteEntity.PROVIDER_JIOSAAVN,
    timestamp: Long = System.currentTimeMillis(),
): StreamedFavoriteEntity = StreamedFavoriteEntity(
    songId = id,
    provider = provider,
    title = title,
    artist = artist,
    albumName = album,
    albumArtUri = albumArtUriString,
    contentUri = contentUriString,
    durationMs = duration,
    year = year,
    genre = genre,
    timestamp = timestamp,
)
