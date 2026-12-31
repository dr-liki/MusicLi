package com.drliki.MusicLi.data.network.deezer

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit interface for Deezer API.
 * Used primarily for fetching artist artwork.
 */
interface DeezerApiService {

    /**
     * Search for an artist by name.
     * @param query Artist name to search for
     * @param limit Maximum number of results to return
     * @return Search response containing list of matching artists
     */
    @GET("search/artist")
    suspend fun searchArtist(
        @Query("q") query: String,
        @Query("limit") limit: Int = 1
    ): DeezerSearchResponse

    /**
     * Search for tracks by free-text query.
     */
    @GET("search")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("limit") limit: Int = 12
    ): DeezerTrackSearchResponse

    /**
     * Search playlists by query (used as metadata fallback when direct track search is geo-blocked).
     */
    @GET("search/playlist")
    suspend fun searchPlaylists(
        @Query("q") query: String,
        @Query("limit") limit: Int = 3
    ): DeezerPlaylistSearchResponse

    /**
     * Fetch tracks inside a public playlist.
     */
    @GET("playlist/{id}/tracks")
    suspend fun getPlaylistTracks(
        @Path("id") playlistId: Long,
        @Query("limit") limit: Int = 50
    ): DeezerTrackSearchResponse
}
