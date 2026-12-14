package com.drliki.MusicLi.data.repository

import com.drliki.MusicLi.data.model.Lyrics
import com.drliki.MusicLi.data.model.LyricsSourcePreference
import com.drliki.MusicLi.data.model.Song

interface LyricsRepository {
    /**
     * Returns already-persisted lyrics without performing any network request.
     */
    suspend fun getStoredLyrics(song: Song): Pair<Lyrics, String>?

    /**
     * Get lyrics for a song with source preference support.
     * 
     * @param song The song to get lyrics for
     * @param sourcePreference The preferred order of sources to try (API, Embedded, Local)
     * @param forceRefresh If true, bypasses in-memory cache
     * @return Lyrics object or null if not found
     */
    suspend fun getLyrics(
        song: Song,
        sourcePreference: LyricsSourcePreference = LyricsSourcePreference.EMBEDDED_FIRST,
        forceRefresh: Boolean = false
    ): Lyrics?
    
    /**
     * Fetch lyrics from remote API and save to database.
     */
    suspend fun fetchFromRemote(song: Song): Result<Pair<Lyrics, String>>
    
    /**
     * Search for lyrics on remote API and return multiple results.
     */
    suspend fun searchRemote(song: Song): Result<Pair<String, List<LyricsSearchResult>>>
  
    /**
     * Search for lyrics on remote API using query title and artist, and return multiple results.
     */
    suspend fun searchRemoteByQuery(title: String, artist: String? = null): Result<Pair<String, List<LyricsSearchResult>>>
    
    suspend fun updateLyrics(songId: String, lyricsContent: String)

    /**
     * Update lyrics for a song in the database.
     */
    suspend fun updateLyrics(songId: Long, lyricsContent: String) = updateLyrics(songId.toString(), lyricsContent)

    /**
     * Persist a manually picked remote search result including provider attribution metadata.
     */
    suspend fun saveRemoteLyricsSelection(songId: String, result: LyricsSearchResult) =
        updateLyrics(songId, result.rawLyrics)
    
    /**
     * Reset lyrics for a song (remove from database and cache).
     */
    suspend fun resetLyrics(songId: String)

    suspend fun resetLyrics(songId: Long) = resetLyrics(songId.toString())
    
    /**
     * Reset all lyrics (clear database and cache).
     */
    suspend fun resetAllLyrics()
    
    /**
     * Clear in-memory cache only.
     */
    fun clearCache()

    /**
     * Clears both in-memory and disk JSON caches after backup restore.
     */
    suspend fun clearCacheAfterRestore() {}

    /**
     * Scans local .lrc files for the provided songs and updates the database if found.
     * 
     * @param songs List of songs to scan for
     * @param onProgress Callback for progress updates (current, total)
     * @return Number of songs updated
     */
    suspend fun scanAndAssignLocalLrcFiles(
        songs: List<Song>,
        onProgress: suspend (current: Int, total: Int) -> Unit
    ): Int
}
