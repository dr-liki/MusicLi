package com.drliki.MusicLi.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

@Dao
interface StreamedFavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(favorite: StreamedFavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(favorites: List<StreamedFavoriteEntity>)

    @Query("DELETE FROM streamed_favorites WHERE song_id = :songId")
    suspend fun deleteBySongId(songId: String)

    @Query("SELECT * FROM streamed_favorites WHERE song_id = :songId")
    suspend fun getBySongId(songId: String): StreamedFavoriteEntity?

    @Query("SELECT * FROM streamed_favorites ORDER BY timestamp DESC")
    fun getAllFlow(): Flow<List<StreamedFavoriteEntity>>

    @Query("SELECT * FROM streamed_favorites ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<StreamedFavoriteEntity>

    @Query("SELECT song_id FROM streamed_favorites ORDER BY song_id")
    fun getSongIdsRaw(): Flow<List<String>>

    fun getSongIdsFlow(): Flow<List<String>> = getSongIdsRaw().distinctUntilChanged()

    @Query("SELECT song_id FROM streamed_favorites ORDER BY song_id")
    suspend fun getSongIdsOnce(): List<String>

    @Query("SELECT COUNT(*) FROM streamed_favorites")
    fun getCountFlow(): Flow<Int>

    @Query("DELETE FROM streamed_favorites")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(favorites: List<StreamedFavoriteEntity>) {
        clearAll()
        if (favorites.isNotEmpty()) insertAll(favorites)
    }
}
