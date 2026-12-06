package com.drliki.MusicLi.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.drliki.MusicLi.MainActivity
import com.drliki.MusicLi.MainActivityIntentContract
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages dynamic app shortcuts for the launcher and persists the last playlist
 * to DataStore so Quick Settings tiles can access it even when the app is closed.
 */
@Singleton
class AppShortcutManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    companion object {
        private const val SHORTCUT_ID_LAST_PLAYLIST = "last_playlist"
        private const val SHORTCUT_ID_LAST_QUEUE = "last_queue"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun updateActiveQueueShortcut(queueId: String, queueTitle: String) {
        if (queueId.isBlank() || queueTitle.isBlank()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val intent = Intent(context, MainActivity::class.java).apply {
            action = MainActivityIntentContract.ACTION_RESUME_QUEUE
            putExtra(MainActivityIntentContract.EXTRA_QUEUE_ID, queueId)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID_LAST_QUEUE)
            .setShortLabel("Resume $queueTitle".take(24))
            .setLongLabel("Resume queue: $queueTitle")
            .setIcon(IconCompat.createWithResource(context, R.drawable.shortcut_playlist_purple))
            .setIntent(intent)
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }

    fun pushPinnedQueueShortcuts(pinnedQueues: List<Pair<String, String>>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        pinnedQueues.take(2).forEachIndexed { idx, (queueId, queueTitle) ->
            if (queueId.isBlank() || queueTitle.isBlank()) return@forEachIndexed
            val intent = Intent(context, MainActivity::class.java).apply {
                action = MainActivityIntentContract.ACTION_RESUME_QUEUE
                putExtra(MainActivityIntentContract.EXTRA_QUEUE_ID, queueId)
            }
            val shortcut = ShortcutInfoCompat.Builder(context, "pinned_queue_$idx")
                .setShortLabel(queueTitle.take(24))
                .setLongLabel("Play queue: $queueTitle")
                .setIcon(IconCompat.createWithResource(context, R.drawable.shortcut_playlist_purple))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }
    }

    /**
     * Updates the dynamic shortcut for the last played playlist and persists
     * the playlist ID/name to DataStore for Quick Settings tile access.
     * @param playlistId The ID of the playlist
     * @param playlistName The display name of the playlist
     */
    fun updateLastPlaylistShortcut(playlistId: String, playlistName: String) {
        scope.launch {
            userPreferencesRepository.setLastPlaylist(playlistId, playlistName)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            action = MainActivityIntentContract.ACTION_OPEN_PLAYLIST
            putExtra(MainActivityIntentContract.EXTRA_PLAYLIST_ID, playlistId)
        }

        val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID_LAST_PLAYLIST)
            .setShortLabel(playlistName)
            .setLongLabel(playlistName)
            .setIcon(IconCompat.createWithResource(context, R.drawable.shortcut_playlist_purple))
            .setIntent(intent)
            .build()

        ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID_LAST_PLAYLIST))
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }

    /**
     * Removes the last playlist shortcut if it exists.
     */
    fun removeLastPlaylistShortcut() {
        scope.launch {
            userPreferencesRepository.clearLastPlaylist()
        }
        ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID_LAST_PLAYLIST))
    }
}
