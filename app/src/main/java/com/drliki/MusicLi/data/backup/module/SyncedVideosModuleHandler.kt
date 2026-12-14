package com.drliki.MusicLi.data.backup.module

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.drliki.MusicLi.data.backup.model.BackupSection
import com.drliki.MusicLi.data.database.SyncedVideoDao
import com.drliki.MusicLi.data.database.SyncedVideoEntity
import com.drliki.MusicLi.data.video.SyncedVideoRepository
import com.drliki.MusicLi.di.BackupGson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncedVideosModuleHandler @Inject constructor(
    private val syncedVideoDao: SyncedVideoDao,
    private val syncedVideoRepository: SyncedVideoRepository,
    @BackupGson private val gson: Gson,
) : BackupModuleHandler {

    override val section = BackupSection.SYNCED_VIDEOS

    override suspend fun export(): String = withContext(Dispatchers.IO) {
        gson.toJson(syncedVideoDao.getAll())
    }

    override suspend fun countEntries(): Int = withContext(Dispatchers.IO) {
        syncedVideoDao.getAll().size
    }

    override suspend fun snapshot(): String = export()

    override suspend fun restore(payload: String) = withContext(Dispatchers.IO) {
        val type = TypeToken.getParameterized(List::class.java, SyncedVideoEntity::class.java).type
        val videos: List<SyncedVideoEntity> = gson.fromJson(payload, type) ?: emptyList()
        syncedVideoDao.replaceAll(videos)
        syncedVideoRepository.reloadFromDatabase()
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)
}
