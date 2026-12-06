package com.drliki.MusicLi.data.service.tile

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.drliki.MusicLi.MainActivity
import com.drliki.MusicLi.MainActivityIntentContract
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.model.PlaybackQueueSummary
import com.drliki.MusicLi.data.model.QueueSourceType
import com.drliki.MusicLi.data.model.ResumeQueueTileAction
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import com.drliki.MusicLi.data.repository.MultiQueueRepository
import com.drliki.MusicLi.data.service.MusicService
import com.drliki.MusicLi.data.service.PlaybackActivityTracker
import com.drliki.MusicLi.presentation.components.queue.formatCompactDuration
import com.drliki.MusicLi.ui.glancewidget.queueSourceDrawableRes
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Quick Settings tile to toggle playback, inspect up to 6 Pinned/Recent queues inside an
 * in-shade dialog picker, or open the full Saved Queues manager.
 */
@RequiresApi(Build.VERSION_CODES.N)
@AndroidEntryPoint
class ResumeQueueTileService : TileService() {

    @Inject
    lateinit var multiQueueRepository: MultiQueueRepository

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listenJob: Job? = null

    private companion object {
        const val REQUEST_CODE_RESUME_QUEUE = 1003
        const val REQUEST_CODE_OPEN_SWITCHER = 1004
        const val MAX_TILE_PICKER_QUEUES = 6
    }

    override fun onStartListening() {
        super.onStartListening()
        listenJob?.cancel()
        listenJob = serviceScope.launch {
            val summary = withContext(Dispatchers.IO) { resolvePrimaryQueue() }
            val isPlaying = PlaybackActivityTracker.isPlaybackActive && summary?.isActive == true
            updateTile(summary, isPlaying)
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        listenJob?.cancel()
        listenJob = null
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onClick() {
        super.onClick()
        serviceScope.launch {
            val tileAction = withContext(Dispatchers.IO) {
                userPreferencesRepository.resumeQueueTileActionFlow.first()
            }
            when (tileAction) {
                ResumeQueueTileAction.INSTANT_PLAY_PAUSE -> {
                    val primary = withContext(Dispatchers.IO) { resolvePrimaryQueue() }
                    dispatchTogglePlayPause(primary)
                }
                ResumeQueueTileAction.QUEUE_PICKER -> {
                    if (isLocked) {
                        unlockAndRun {
                            serviceScope.launch { openQueuePickerDialog() }
                        }
                    } else {
                        openQueuePickerDialog()
                    }
                }
            }
        }
    }

    private suspend fun resolvePrimaryQueue(): PlaybackQueueSummary? {
        val queues = multiQueueRepository.getAllQueuesOnce().filter { it.trackCount > 0 }
        return queues.firstOrNull { it.isActive } ?: queues.firstOrNull()
    }

    private suspend fun resolvePickerQueues(): List<PlaybackQueueSummary> {
        return multiQueueRepository.getAllQueuesOnce()
            .filter { it.trackCount > 0 }
            .sortedWith(
                compareByDescending<PlaybackQueueSummary> { it.isActive }
                    .thenByDescending { it.isPinned }
                    .thenByDescending { it.lastPlayedAtMs }
            )
            .take(MAX_TILE_PICKER_QUEUES)
    }

    private fun updateTile(summary: PlaybackQueueSummary?, isPlaying: Boolean) {
        val tile = qsTile ?: return
        tile.label = summary?.title?.takeIf { it.isNotBlank() } ?: getString(R.string.tile_resume_queue)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (summary != null) {
                val trackPos = "${summary.safeCurrentIndex + 1}/${summary.trackCount}"
                val statusOrLeft = if (isPlaying) {
                    getString(R.string.tile_resume_queue_playing)
                } else {
                    formatCompactDuration(summary.remainingDurationMs)
                }
                "$trackPos • $statusOrLeft"
            } else {
                getString(R.string.tile_resume_queue_subtitle_empty)
            }
        }
        val iconRes = queueSourceDrawableRes(summary?.sourceType?.storageKey)
        tile.icon = Icon.createWithResource(this, iconRes)
        tile.state = when {
            summary == null -> Tile.STATE_UNAVAILABLE
            isPlaying -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    private suspend fun openQueuePickerDialog() {
        val queues = withContext(Dispatchers.IO) { resolvePickerQueues() }
        val activeSummary = queues.firstOrNull { it.isActive } ?: queues.firstOrNull()
        val isPlaying = PlaybackActivityTracker.isPlaybackActive && activeSummary?.isActive == true

        var dialog: AlertDialog? = null
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(8))
        }

        val headerPlayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.argb(32, 128, 128, 128))
                cornerRadius = dp(16).toFloat()
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                dialog?.dismiss()
                dispatchTogglePlayPause(activeSummary)
            }
        }
        val playIcon = ImageView(this).apply {
            setImageResource(if (isPlaying) R.drawable.rounded_pause_24 else R.drawable.rounded_play_arrow_24)
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                marginEnd = dp(12)
            }
        }
        val playLabels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        playLabels.addView(
            TextView(this).apply {
                text = if (isPlaying) {
                    getString(R.string.cd_pause)
                } else {
                    getString(R.string.tile_picker_play_pause)
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(null, Typeface.BOLD)
            }
        )
        if (activeSummary != null) {
            playLabels.addView(
                TextView(this).apply {
                    text = activeSummary.title.ifBlank { getString(R.string.queue_title) }
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    alpha = 0.78f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
            )
        }
        headerPlayRow.addView(playIcon)
        headerPlayRow.addView(playLabels)
        root.addView(headerPlayRow)

        if (queues.isEmpty()) {
            root.addView(
                TextView(this).apply {
                    text = getString(R.string.tile_picker_empty)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    alpha = 0.75f
                    setPadding(dp(4), dp(18), dp(4), dp(12))
                }
            )
        } else {
            val scrollView = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
            }
            val listContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }

            queues.forEach { queue ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = GradientDrawable().apply {
                        setColor(
                            if (queue.isActive) {
                                Color.argb(46, 103, 80, 164)
                            } else {
                                Color.argb(18, 128, 128, 128)
                            }
                        )
                        cornerRadius = dp(14).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        dialog?.dismiss()
                        dispatchResumeQueue(queue.queueId)
                    }
                }
                val sourceIconView = ImageView(this).apply {
                    setImageResource(queueSourceDrawableRes(queue.sourceType.storageKey))
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                        marginEnd = dp(12)
                    }
                }
                val textCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val prefix = when {
                    queue.isActive -> "${getString(R.string.queue_badge_active)} • "
                    queue.isPinned -> "${getString(R.string.queue_badge_pinned)} • "
                    else -> ""
                }
                textCol.addView(
                    TextView(this).apply {
                        text = queue.title.ifBlank { getString(R.string.queue_title) }
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setTypeface(null, if (queue.isActive) Typeface.BOLD else Typeface.NORMAL)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                )
                val trackSummary = getString(
                    R.string.home_resume_queue_track_progress,
                    queue.safeCurrentIndex + 1,
                    queue.trackCount
                )
                val remaining = getString(
                    R.string.home_resume_queue_remaining,
                    formatCompactDuration(queue.remainingDurationMs)
                )
                textCol.addView(
                    TextView(this).apply {
                        text = "$prefix${queue.sourceType.displayLabel} • $trackSummary • $remaining"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        alpha = 0.78f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                )
                row.addView(sourceIconView)
                row.addView(textCol)
                listContainer.addView(row)
            }

            scrollView.addView(listContainer)
            root.addView(scrollView)
        }

        val built = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.tile_picker_title)
            .setView(root)
            .setPositiveButton(R.string.tile_picker_all_queues) { dlg, _ ->
                dlg.dismiss()
                val intent = Intent(this@ResumeQueueTileService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    action = MainActivityIntentContract.ACTION_OPEN_QUEUE_SWITCHER
                    putExtra("EXTRA_PREFER_QUEUES_SCREEN", true)
                }
                startActivityAndCollapseCompat(
                    intent = intent,
                    requestCode = REQUEST_CODE_OPEN_SWITCHER,
                )
            }
            .setNegativeButton(R.string.cancel) { dlg, _ -> dlg.dismiss() }
            .create()
        dialog = built
        runCatching { showDialog(built) }.onFailure { err ->
            Timber.tag("ResumeQueueTile").w(err, "Unable to show QS queue picker dialog; opening app switcher")
            val fallbackIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                action = MainActivityIntentContract.ACTION_OPEN_QUEUE_SWITCHER
                putExtra("EXTRA_PREFER_QUEUES_SCREEN", true)
            }
            startActivityAndCollapseCompat(
                intent = fallbackIntent,
                requestCode = REQUEST_CODE_OPEN_SWITCHER,
            )
        }
    }

    private fun dispatchTogglePlayPause(fallbackSummary: PlaybackQueueSummary?) {
        val serviceIntent = Intent(this, MusicService::class.java).apply {
            action = MusicService.ACTION_TILE_TOGGLE_PLAY_PAUSE
        }
        startMusicServiceOrFallback(serviceIntent) {
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (fallbackSummary != null) {
                    action = MainActivityIntentContract.ACTION_RESUME_QUEUE
                    putExtra(MainActivityIntentContract.EXTRA_QUEUE_ID, fallbackSummary.queueId)
                } else {
                    putExtra("ACTION_SHOW_PLAYER", true)
                }
            }
        }
    }

    private fun dispatchResumeQueue(queueId: String) {
        val serviceIntent = Intent(this, MusicService::class.java).apply {
            action = MusicService.ACTION_TILE_RESUME_QUEUE
            putExtra(MainActivityIntentContract.EXTRA_QUEUE_ID, queueId)
        }
        startMusicServiceOrFallback(serviceIntent) {
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                action = MainActivityIntentContract.ACTION_RESUME_QUEUE
                putExtra(MainActivityIntentContract.EXTRA_QUEUE_ID, queueId)
            }
        }
    }

    private fun startMusicServiceOrFallback(
        serviceIntent: Intent,
        fallbackActivityIntent: () -> Intent,
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    startService(serviceIntent)
                    return
                } catch (_: IllegalStateException) {
                    serviceIntent.putExtra(MusicService.EXTRA_FORCE_FOREGROUND_ON_START, true)
                    MusicService.markPendingTemporaryForegroundStart()
                    try {
                        ContextCompat.startForegroundService(this, serviceIntent)
                        return
                    } catch (throwable: Throwable) {
                        MusicService.unmarkPendingTemporaryForegroundStart()
                        throw throwable
                    }
                }
            } else {
                startService(serviceIntent)
                return
            }
        } catch (err: Exception) {
            Timber.tag("ResumeQueueTile").w(err, "Tile service command failed; collapsing to MainActivity")
            startActivityAndCollapseCompat(
                intent = fallbackActivityIntent(),
                requestCode = REQUEST_CODE_RESUME_QUEUE,
            )
        }
    }
}

