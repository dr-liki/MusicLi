package com.drliki.MusicLi.data.service.player

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.drliki.MusicLi.data.provider.SharedArtworkContentProvider
import com.drliki.MusicLi.data.service.origin.OriginOsMusicCard
import com.drliki.MusicLi.utils.MediaItemBuilder
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Rewrites app-internal artwork URIs on outgoing media items to shareable content URIs, so
 * external session consumers (system media surfaces, notification listeners, etc.) can load
 * the artwork instead of receiving an unreadable custom scheme.
 */
@OptIn(UnstableApi::class)
class MappingPlayer(
    val innerPlayer: Player,
    private val context: Context,
    private val isOriginOsEnabled: () -> Boolean = { false },
    private val originOsLoopModeProvider: () -> Int = { OriginOsMusicCard.LOOP_MODE_LIST },
    private val isFavoriteSongProvider: (String) -> Boolean = { false },
) : ForwardingPlayer(innerPlayer) {

    private val registeredListeners = CopyOnWriteArrayList<Player.Listener>()

    override fun addListener(listener: Player.Listener) {
        registeredListeners.addIfAbsent(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        registeredListeners.remove(listener)
        super.removeListener(listener)
    }

    /**
     * Pushes refreshed OriginOS metadata (loop mode / favorite rating) to attached session
     * listeners without mutating or rebuffering the underlying ExoPlayer queue.
     */
    fun notifyOriginOsMetadataChanged() {
        val updatedMetadata = mediaMetadata
        val events = Player.Events(
            FlagSet.Builder()
                .add(Player.EVENT_MEDIA_METADATA_CHANGED)
                .build()
        )
        registeredListeners.forEach { listener ->
            listener.onMediaMetadataChanged(updatedMetadata)
            listener.onEvents(this, events)
        }
    }

    private fun mapMetadata(
        metadata: MediaMetadata,
        songId: String?,
        publishesToSession: Boolean,
    ): MediaMetadata {
        val originOs = isOriginOsEnabled()
        val artworkUri = metadata.artworkUri
        val exposedArtworkUri = artworkUri?.let {
            MediaItemBuilder.externalControllerArtworkUri(
                context = context,
                rawArtworkUri = it.toString(),
            )
        }
        if (publishesToSession && exposedArtworkUri != null) {
            publish(exposedArtworkUri)
        }
        val hasRawArtworkBytes = metadata.artworkData != null
        val artworkChanged = exposedArtworkUri != null &&
            (exposedArtworkUri != artworkUri || hasRawArtworkBytes)
        if (!artworkChanged && !originOs) return metadata

        // Clear any embedded artworkData bytes once a shareable artworkUri is published so
        // oversized raw ID3/MP4/Vorbis pictures are never pushed over Binder/Bluetooth AVRCP.
        val builder = metadata.buildUpon()
        if (artworkChanged) {
            builder
                .setArtworkUri(exposedArtworkUri)
                .setArtworkData(null, null)
        }
        if (originOs) {
            val mergedExtras = Bundle(metadata.extras ?: Bundle.EMPTY).apply {
                putLong(OriginOsMusicCard.KEY_SUPPORT_EVENT, OriginOsMusicCard.SUPPORTED_EVENTS)
                putLong(OriginOsMusicCard.KEY_LOOP_MODE, originOsLoopModeProvider().toLong())
            }
            builder
                .setExtras(mergedExtras)
                .setUserRating(HeartRating(songId != null && isFavoriteSongProvider(songId)))
        }
        return builder.build()
    }

    private fun mapMediaItem(mediaItem: MediaItem?, publishesToSession: Boolean = false): MediaItem? {
        if (mediaItem == null) return null
        val metadata = mediaItem.mediaMetadata
        val mappedMetadata = mapMetadata(
            metadata = metadata,
            songId = mediaItem.mediaId,
            publishesToSession = publishesToSession,
        )
        if (mappedMetadata === metadata) return mediaItem
        return mediaItem.buildUpon()
            .setMediaMetadata(mappedMetadata)
            .build()
    }

    /** The current item's artwork reaches System UI through the platform session metadata. */
    private fun publish(exposedArtworkUri: Uri) {
        SharedArtworkContentProvider.publishSessionArtwork(context.packageName, exposedArtworkUri.toString())
    }

    override fun getCurrentMediaItem(): MediaItem? {
        return mapMediaItem(super.getCurrentMediaItem(), publishesToSession = true)
    }

    override fun getMediaItemAt(index: Int): MediaItem {
        return mapMediaItem(super.getMediaItemAt(index))!!
    }

    override fun getMediaMetadata(): MediaMetadata {
        return mapMetadata(
            metadata = super.getMediaMetadata(),
            songId = innerPlayer.currentMediaItem?.mediaId,
            publishesToSession = true,
        )
    }

    override fun getCurrentTimeline(): Timeline {
        val timeline = super.getCurrentTimeline()
        if (timeline.isEmpty) return timeline
        return object : Timeline() {
            override fun getWindowCount(): Int = timeline.windowCount
            override fun getWindow(windowIndex: Int, window: Window, defaultPositionProjectionUs: Long): Window {
                val w = timeline.getWindow(windowIndex, window, defaultPositionProjectionUs)
                w.mediaItem = mapMediaItem(w.mediaItem) ?: MediaItem.EMPTY
                return w
            }
            override fun getPeriodCount(): Int = timeline.periodCount
            override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period {
                return timeline.getPeriod(periodIndex, period, setIds)
            }
            override fun getIndexOfPeriod(periodUid: Any): Int = timeline.getIndexOfPeriod(periodUid)
            override fun getUidOfPeriod(periodIndex: Int): Any = timeline.getUidOfPeriod(periodIndex)
        }
    }
}
