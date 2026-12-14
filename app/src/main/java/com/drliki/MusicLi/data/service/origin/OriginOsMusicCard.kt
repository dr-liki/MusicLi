package com.drliki.MusicLi.data.service.origin

import android.os.Build
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.drliki.MusicLi.data.model.SyncedLine
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * OriginOS / iQOO Music Card protocol (`com.vivo.musicwidgetmix`) for the lock screen card
 * and Origin Island lyrics, loop mode, heart favorite, and quick lists.
 */
internal object OriginOsMusicCard {
    const val PACKAGE = "com.vivo.musicwidgetmix"
    const val SERVICE_ACTION = "com.vivo.musicwidgetmix.support.service"

    const val KEY_SUPPORT_EVENT = "vivomusicmix.media.metadata.support_event"
    private const val EVENT_PLAY_CONTROL = 1L
    private const val EVENT_MUSIC_INFO = 1L shl 1
    private const val EVENT_MUSIC_IMAGE = 1L shl 2
    private const val EVENT_LYRICS = 1L shl 3
    private const val EVENT_SEEK_POSITION = 1L shl 4
    private const val EVENT_FAVORITE = 1L shl 6
    private const val EVENT_LOOP_MODE = 1L shl 7
    private const val EVENT_LIST_CURRENT = 1L shl 8
    private const val EVENT_LIST_FAVORITE = 1L shl 9
    private const val EVENT_LIST_LOCAL = 1L shl 10

    const val SUPPORTED_EVENTS = EVENT_PLAY_CONTROL or EVENT_MUSIC_INFO or EVENT_MUSIC_IMAGE or
        EVENT_LYRICS or EVENT_SEEK_POSITION or EVENT_FAVORITE or EVENT_LOOP_MODE or
        EVENT_LIST_CURRENT or EVENT_LIST_FAVORITE or EVENT_LIST_LOCAL

    // Deliberate Vivo vendor typos ("meida", "meidia") required by com.vivo.musicwidgetmix.
    const val EXTRA_KEY_ACTION = "vivomusicmix.meida.extra.key.action"
    const val ACTION_LRC_CHANGE = "vivomusicmix.extra.lrc_change"
    const val EXTRA_KEY_LYRIC = "vivomusicmix.extra.key.lyric"
    const val EXTRA_KEY_MEDIA_ID = "vivomusicmix.extra.key.meidia_id"

    const val LYRICS_RESEND_INTERVAL_MS = 4_000L
    const val PLAYER_LYRICS_SETTLE_MS = 2_000L

    data class PlayerLyrics(
        val songId: String,
        val lines: List<SyncedLine>,
    )

    private val _playerLyrics = MutableStateFlow<PlayerLyrics?>(null)
    val playerLyrics: StateFlow<PlayerLyrics?> = _playerLyrics

    fun publishPlayerLyrics(songId: String, lines: List<SyncedLine>?) {
        _playerLyrics.value = lines?.takeIf { it.isNotEmpty() }?.let { PlayerLyrics(songId, it) }
    }

    const val KEY_LOOP_MODE = "vivomusicmix.media.metadata.LOOP_MODE"
    const val LOOP_MODE_LIST = 1
    const val LOOP_MODE_SINGLE = 2
    const val LOOP_MODE_RANDOM = 3
    const val ACTION_PLAY_MODE = "vivomusicmix.media.action.PLAY_MODE"

    const val LIST_CURRENT = "vivomusicmix_current_list"
    const val LIST_FAVORITE = "vivomusicmix_favorite_list"
    const val LIST_LOCAL = "vivomusicmix_local_list"

    const val KEY_PAGE = "vivomusicmix_key_media_page"
    const val KEY_HAS_MORE = "vivomusicmix_key_has_more"
    const val EMPTY_LIST_MEDIA_ID = "vivomusicmix:empty"
    private const val QUEUE_ITEM_PREFIX = "vivomusicmix_queue:"

    fun isSupportedDevice(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty(),
    ): Boolean {
        val m = manufacturer.lowercase(Locale.ROOT)
        val b = brand.lowercase(Locale.ROOT)
        return m.contains("vivo") || m.contains("iqoo") || b.contains("vivo") || b.contains("iqoo")
    }

    fun isList(parentId: String): Boolean {
        return parentId == LIST_CURRENT || parentId == LIST_FAVORITE || parentId == LIST_LOCAL
    }

    fun queueBrowseMediaId(index: Int, songId: String): String = "$QUEUE_ITEM_PREFIX$index:$songId"

    fun parseQueueBrowseMediaId(mediaId: String): Pair<Int, String>? {
        if (!mediaId.startsWith(QUEUE_ITEM_PREFIX)) return null
        val payload = mediaId.removePrefix(QUEUE_ITEM_PREFIX)
        val colonIndex = payload.indexOf(':')
        if (colonIndex <= 0) return null
        val index = payload.substring(0, colonIndex).toIntOrNull() ?: return null
        val songId = payload.substring(colonIndex + 1).takeIf { it.isNotBlank() } ?: return null
        return index to songId
    }

    fun lrcOf(lines: List<SyncedLine>): String? {
        val timed = lines.filter { it.time >= 0 }
        if (timed.isEmpty() || timed.all { it.time == 0 }) return null
        return timed.joinToString("\n") { line ->
            val totalCs = line.time / 10
            val minutes = totalCs / 6000
            val seconds = (totalCs / 100) % 60
            val centis = totalCs % 100
            "[%02d:%02d.%02d]%s".format(
                Locale.ROOT,
                minutes,
                seconds,
                centis,
                line.line.replace('\n', ' '),
            )
        }
    }

    fun lyricsExtras(mediaId: String, lrc: String): Bundle = Bundle().apply {
        putString(EXTRA_KEY_ACTION, ACTION_LRC_CHANGE)
        putString(EXTRA_KEY_LYRIC, lrc)
        putString(EXTRA_KEY_MEDIA_ID, mediaId)
    }

    fun loopModeOf(shuffleEnabled: Boolean, repeatMode: Int): Int = when {
        shuffleEnabled -> LOOP_MODE_RANDOM
        repeatMode == Player.REPEAT_MODE_ONE -> LOOP_MODE_SINGLE
        else -> LOOP_MODE_LIST
    }

    fun playModesOf(loopMode: Int): Pair<Boolean, Int>? = when (loopMode) {
        LOOP_MODE_LIST -> false to Player.REPEAT_MODE_ALL
        LOOP_MODE_SINGLE -> false to Player.REPEAT_MODE_ONE
        LOOP_MODE_RANDOM -> true to Player.REPEAT_MODE_ALL
        else -> null
    }

    fun singlePageMedia3(
        items: List<MediaItem>,
        emptyTitle: String,
        emptySubtitle: String,
    ): ImmutableList<MediaItem> {
        val normalized = if (items.isEmpty()) {
            listOf(
                MediaItem.Builder()
                    .setMediaId(EMPTY_LIST_MEDIA_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(emptyTitle)
                            .setSubtitle(emptySubtitle)
                            .setIsBrowsable(false)
                            .setIsPlayable(true)
                            .build()
                    )
                    .build()
            )
        } else {
            items
        }
        val mapped = normalized.mapIndexed { index, item ->
            val meta = item.mediaMetadata
            val isLast = index == normalized.lastIndex
            val mergedExtras = if (meta.extras != null || isLast) {
                (meta.extras?.let(::Bundle) ?: Bundle()).apply {
                    if (isLast) {
                        putBoolean(KEY_HAS_MORE, false)
                        putInt(KEY_PAGE, 1)
                    }
                }
            } else {
                null
            }
            val updatedMeta = meta.buildUpon()
                .setSubtitle(meta.subtitle ?: meta.artist ?: "")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .apply {
                    if (mergedExtras != null) setExtras(mergedExtras)
                }
                .build()
            item.buildUpon()
                .setMediaMetadata(updatedMeta)
                .build()
        }
        return ImmutableList.copyOf(mapped)
    }
}
