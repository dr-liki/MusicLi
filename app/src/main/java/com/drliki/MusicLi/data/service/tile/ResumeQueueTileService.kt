package com.drliki.MusicLi.data.service.tile

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.drliki.MusicLi.MainActivity
import com.drliki.MusicLi.MainActivityIntentContract
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Quick Settings tile to resume the user's most recently active queue at its saved position.
 */
@AndroidEntryPoint
class ResumeQueueTileService : TileService() {

    @Inject
    lateinit var multiQueueRepository: MultiQueueRepository

    private var tileScope: CoroutineScope? = null

    private companion object {
        const val REQUEST_CODE_RESUME_QUEUE = 1003
    }

    override fun onStartListening() {
        super.onStartListening()
        tileScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        tileScope = scope
        scope.launch {
            val summary = resolveResumableQueue()
            updateTile(summary)
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        tileScope?.cancel()
        tileScope = null
    }

    override fun onClick() {
        super.onClick()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch {
            val summary = kotlinx.coroutines.withContext(Dispatchers.IO) {
                resolveResumableQueue()
            }
            val intent = Intent(this@ResumeQueueTileService, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (summary != null) {
                    action = MainActivityIntentContract.ACTION_RESUME_QUEUE
                    putExtra(MainActivityIntentContract.EXTRA_QUEUE_ID, summary.queueId)
                } else {
                    putExtra("ACTION_SHOW_PLAYER", true)
                }
            }
            startActivityAndCollapseCompat(
                intent = intent,
                requestCode = REQUEST_CODE_RESUME_QUEUE,
            )
            scope.cancel()
        }
    }

    private suspend fun resolveResumableQueue(): PlaybackQueueSummary? {
        return multiQueueRepository.getAllQueuesOnce().firstOrNull { it.trackCount > 0 }
    }

    private fun updateTile(summary: PlaybackQueueSummary?) {
        val tile = qsTile ?: return
        tile.label = summary?.title?.takeIf { it.isNotBlank() } ?: getString(R.string.tile_resume_queue)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (summary != null) {
                "Track ${summary.safeCurrentIndex + 1}/${summary.trackCount}"
            } else {
                "No saved queue"
            }
        }
        tile.icon = Icon.createWithResource(this, R.drawable.rounded_queue_music_24)
        tile.state = if (summary != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
