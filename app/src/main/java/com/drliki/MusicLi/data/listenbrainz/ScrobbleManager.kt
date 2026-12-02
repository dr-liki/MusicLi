package com.drliki.MusicLi.data.listenbrainz

import android.os.SystemClock
import com.drliki.MusicLi.data.database.ListenBrainzDao
import com.drliki.MusicLi.data.database.ListenBrainzPendingListenEntity
import com.drliki.MusicLi.data.database.ListenBrainzSource
import com.drliki.MusicLi.data.database.MusicDao
import com.drliki.MusicLi.data.database.PixelPlayerDatabase
import com.drliki.MusicLi.data.database.toSong
import com.drliki.MusicLi.data.preferences.ListenBrainzPreferencesRepository
import com.drliki.MusicLi.data.stats.PlaybackStatsRepository
import com.drliki.MusicLi.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges finalized listening sessions to the ListenBrainz submission queue.
 *
 * Fed by [com.drliki.MusicLi.presentation.viewmodel.ListeningStatsTracker]: the listen
 * threshold is evaluated synchronously (cheap math, safe inside the tracker's synchronized
 * finalize), everything else — song resolution, toggle check, queue insert — runs on [scope].
 *
 * The ListenBrainz threshold is deliberately independent of the tracker's own stats floor, and
 * of the Subsonic scrobble in MusicService (which fires on raw track-end with no threshold).
 */
@Singleton
class ScrobbleManager @Inject constructor(
    private val musicDao: MusicDao,
    private val database: PixelPlayerDatabase,
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val listenBrainzDao: ListenBrainzDao,
    private val listenBrainzRepository: ListenBrainzRepository,
    private val listenBrainzPreferences: ListenBrainzPreferencesRepository,
    @AppScope private val scope: CoroutineScope
) {
    internal data class AdmittedTrack(
        val title: String,
        val artistName: String,
        val albumName: String,
        val durationMs: Long,
        val recordingMbid: String?,
        val source: String
    )
    private var lastPlayingNowSongId: String? = null
    private var lastPlayingNowRealtimeMs: Long = 0L

    init {
        // Flush listens left queued by a previous process (e.g. killed while offline).
        scope.launch {
            runCatching {
                if (listenBrainzRepository.isAuthorized() && listenBrainzDao.count() > 0) {
                    listenBrainzRepository.scheduleFlush()
                }
            }.onFailure { Timber.e(it, "Failed to schedule startup scrobble flush") }
        }
    }

    fun onSessionFinalized(
        songId: String,
        startedAtEpochMs: Long,
        listenedMs: Long,
        trackDurationMs: Long
    ) {
        if (!listenBrainzRepository.hasToken()) return
        if (!meetsListenThreshold(listenedMs, trackDurationMs)) return
        scope.launch {
            runCatching { enqueueListen(songId, startedAtEpochMs) }
                .onFailure { Timber.e(it, "Failed to enqueue ListenBrainz listen for song=%s", songId) }
        }
    }

    fun onPlayingNow(songId: String) {
        if (!listenBrainzRepository.isAuthorized()) return
        val now = SystemClock.elapsedRealtime()
        synchronized(this) {
            if (songId == lastPlayingNowSongId && now - lastPlayingNowRealtimeMs < PLAYING_NOW_DEBOUNCE_MS) {
                return
            }
            lastPlayingNowSongId = songId
            lastPlayingNowRealtimeMs = now
        }
        scope.launch {
            runCatching {
                val track = resolveAdmittedSong(songId) ?: return@launch
                listenBrainzRepository.submitPlayingNow(
                    trackName = track.title,
                    artistName = track.artistName,
                    releaseName = track.albumName.takeIf { it.isNotBlank() },
                    durationMs = track.durationMs.takeIf { it > 0 },
                    recordingMbid = track.recordingMbid
                )
            }.onFailure { Timber.d(it, "ListenBrainz playing-now failed for song=%s", songId) }
        }
    }

    private suspend fun enqueueListen(songId: String, startedAtEpochMs: Long) {
        val track = resolveAdmittedSong(songId) ?: return
        val inserted = listenBrainzRepository.enqueueListen(
            ListenBrainzPendingListenEntity(
                listenedAtMs = startedAtEpochMs,
                trackName = track.title,
                artistName = track.artistName,
                releaseName = track.albumName.takeIf { it.isNotBlank() },
                durationMs = track.durationMs.takeIf { it > 0 },
                recordingMbid = track.recordingMbid,
                source = track.source,
                createdAtMs = System.currentTimeMillis()
            )
        )
        // While the token is known-invalid, listens keep queueing but flushing waits for reconnect.
        if (inserted && listenBrainzRepository.isAuthorized()) {
            listenBrainzRepository.scheduleFlush()
        }
    }

    /**
     * Resolves local, Navidrome, Jellyfin, or streamed track metadata, or returns null when it no
     * longer exists, lacks the metadata ListenBrainz requires, or its playback source toggle is off.
     */
    internal suspend fun resolveAdmittedSong(songId: String): AdmittedTrack? {
        val numericId = songId.toLongOrNull()
        val track = if (numericId != null) {
            val entity = musicDao.getSongByIdOnce(numericId) ?: return null
            AdmittedTrack(
                title = entity.title,
                artistName = entity.artistName,
                albumName = entity.albumName,
                durationMs = entity.duration,
                recordingMbid = entity.mbRecordingId,
                source = ListenBrainzSource.fromSourceType(entity.sourceType)
            )
        } else {
            resolveNonNumericTrack(songId) ?: return null
        }

        if (track.title.isBlank() || track.artistName.isBlank()) return null
        if (!listenBrainzPreferences.isSourceEnabled(track.source)) return null
        return track
    }

    private suspend fun resolveNonNumericTrack(songId: String): AdmittedTrack? {
        val (song, source) = when {
            songId.startsWith(PREFIX_NAVIDROME) -> {
                val rawId = songId.removePrefix(PREFIX_NAVIDROME)
                val entity = runCatching {
                    database.navidromeDao().getSongsByIds(listOf(rawId)).first().firstOrNull()
                }.getOrNull()
                entity?.toSong() to ListenBrainzSource.NAVIDROME
            }

            songId.startsWith(PREFIX_JELLYFIN) -> {
                val rawId = songId.removePrefix(PREFIX_JELLYFIN)
                val entity = runCatching {
                    database.jellyfinDao().getSongsByIds(listOf(rawId)).first().firstOrNull()
                }.getOrNull()
                entity?.toSong() to ListenBrainzSource.JELLYFIN
            }

            else -> {
                val snapshot = playbackStatsRepository.readStreamedSongsByIdsSync(listOf(songId))[songId]
                snapshot to ListenBrainzSource.STREAM
            }
        }
        val resolved = song ?: playbackStatsRepository.readStreamedSongsByIdsSync(listOf(songId))[songId]
            ?: return null
        return AdmittedTrack(
            title = resolved.title,
            artistName = resolved.artist,
            albumName = resolved.album,
            durationMs = resolved.duration,
            recordingMbid = null,
            source = source
        )
    }

    companion object {
        private const val PREFIX_NAVIDROME = "navidrome_"
        private const val PREFIX_JELLYFIN = "jellyfin_"
        private const val PLAYING_NOW_DEBOUNCE_MS = 30_000L
        private val FOUR_MINUTES_MS = TimeUnit.MINUTES.toMillis(4)

        /**
         * ListenBrainz listen rule: 4 minutes or half the track, whichever is lower;
         * plain 4-minute rule when the duration is unknown.
         */
        fun meetsListenThreshold(listenedMs: Long, trackDurationMs: Long): Boolean {
            val required = if (trackDurationMs > 0) {
                minOf(FOUR_MINUTES_MS, trackDurationMs / 2)
            } else {
                FOUR_MINUTES_MS
            }
            return listenedMs >= required
        }
    }
}
