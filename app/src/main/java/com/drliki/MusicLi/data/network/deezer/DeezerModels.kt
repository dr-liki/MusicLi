package com.drliki.MusicLi.data.network.deezer

import com.google.gson.annotations.SerializedName

data class DeezerError(
    @SerializedName("type") val type: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("code") val code: Int = 0,
)

/**
 * Response from Deezer artist search API.
 */
data class DeezerSearchResponse(
    @SerializedName("data") val data: List<DeezerArtist>? = null,
    @SerializedName("total") val total: Int = 0,
    @SerializedName("error") val error: DeezerError? = null,
)

/**
 * Artist data from Deezer API.
 * Contains multiple image sizes for different use cases.
 */
data class DeezerArtist(
    @SerializedName("id") val id: Long,
    @SerializedName("name") val name: String,
    @SerializedName("picture") val picture: String? = null,
    @SerializedName("picture_small") val pictureSmall: String? = null,
    @SerializedName("picture_medium") val pictureMedium: String? = null,
    @SerializedName("picture_big") val pictureBig: String? = null,
    @SerializedName("picture_xl") val pictureXl: String? = null,
    @SerializedName("nb_album") val albumCount: Int = 0,
    @SerializedName("nb_fan") val fanCount: Int = 0
)

/**
 * Response from Deezer track search API (`GET /search`) and playlist tracks (`GET /playlist/{id}/tracks`).
 */
data class DeezerTrackSearchResponse(
    @SerializedName("data") val data: List<DeezerTrack>? = null,
    @SerializedName("total") val total: Int = 0,
    @SerializedName("error") val error: DeezerError? = null,
)

data class DeezerPlaylistSearchResponse(
    @SerializedName("data") val data: List<DeezerPlaylist>? = null,
    @SerializedName("total") val total: Int = 0,
    @SerializedName("error") val error: DeezerError? = null,
)

data class DeezerPlaylist(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String = "",
    @SerializedName("nb_tracks") val trackCount: Int = 0,
)

data class DeezerTrack(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String,
    @SerializedName("duration") val durationSeconds: Int = 0,
    @SerializedName("artist") val artist: DeezerTrackArtist? = null,
    @SerializedName("album") val album: DeezerTrackAlbum? = null,
)

data class DeezerTrackArtist(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("name") val name: String = "",
)

data class DeezerTrackAlbum(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("title") val title: String = "",
    @SerializedName("cover_medium") val coverMedium: String? = null,
    @SerializedName("cover_big") val coverBig: String? = null,
    @SerializedName("cover_xl") val coverXl: String? = null,
)
