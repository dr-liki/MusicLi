package com.drliki.MusicLi.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.drliki.MusicLi.data.backup.model.BackupSection
import com.drliki.MusicLi.data.database.LyricsDao
import com.drliki.MusicLi.data.database.LyricsEntity
import com.drliki.MusicLi.data.repository.LyricsRepository
import com.drliki.MusicLi.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LyricsModuleHandler @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val lyricsRepository: LyricsRepository,
    @BackupGson private val gson: Gson
) : BackupModuleHandler {

    override val section = BackupSection.LYRICS

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(lyricsDao.getAll())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        lyricsDao.getAll().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, LyricsEntity::class.java).type
        val lyrics: List<LyricsEntity> = gson.fromJson(payload, type) ?: emptyList()
        lyricsDao.replaceAll(lyrics)
        lyricsRepository.clearCacheAfterRestore()
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)
}
