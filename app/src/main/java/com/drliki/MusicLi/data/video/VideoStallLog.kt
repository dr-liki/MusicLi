package com.drliki.MusicLi.data.video

import android.os.SystemClock
import android.util.Log
import java.util.Locale

internal data class VideoStallSnapshot(
    val positionMs: Long,
    val bufferedAheadMs: Long,
    val height: Int,
    val codec: String,
    val client: String,
    val bitsPerSecond: Long,
    val network: String,
)

/**
 * Logs one concise diagnostic line whenever an already-playing video unexpectedly pauses to buffer
 * (ignoring initial loads, seeks, and link reloads), adapted from Flow's `VideoStallLog`.
 */
internal class VideoStallLog(
    private val snapshot: () -> VideoStallSnapshot,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val emit: (String) -> Unit = { line -> Log.w(TAG, line) },
) {
    private class Stall(val atMs: Long, val snapshot: VideoStallSnapshot)

    private var videoId: String? = null
    private var hasPlayed = false
    private var lastSeekAtMs: Long? = null
    private var stall: Stall? = null
    private var lineCount = 0

    fun start(videoId: String?, alreadyPlaying: Boolean = false) {
        this.videoId = videoId
        hasPlayed = alreadyPlaying
        lastSeekAtMs = null
        stall = null
    }

    fun onSeek() {
        lastSeekAtMs = now()
        stall = null
    }

    fun onPlaying() {
        val active = stall
        val currentNow = now()
        if (active != null) {
            val waitedMs = (currentNow - active.atMs).coerceAtLeast(0L)
            if (waitedMs >= MIN_REPORT_STALL_MS && lineCount < MAX_LINES_PER_SESSION) {
                val s = active.snapshot
                val kbps = s.bitsPerSecond / 1000L
                val line = String.format(
                    Locale.US,
                    "stall video=%s wait=%dms pos=%dms buf=%dms res=%dp codec=%s client=%s bw=%dkbps net=%s",
                    videoId.orEmpty(),
                    waitedMs,
                    s.positionMs,
                    s.bufferedAheadMs,
                    s.height,
                    s.codec,
                    s.client,
                    kbps,
                    s.network,
                )
                lineCount++
                emit(line)
            }
            stall = null
        }
        hasPlayed = true
    }

    fun onBuffering() {
        if (!hasPlayed || stall != null) return
        val recentSeek = lastSeekAtMs?.let { now() - it < SEEK_SUPPRESSION_MS } == true
        if (recentSeek) return
        stall = Stall(now(), snapshot())
    }

    fun resetSession() {
        videoId = null
        hasPlayed = false
        lastSeekAtMs = null
        stall = null
        lineCount = 0
    }

    companion object {
        private const val TAG = "VideoStallLog"
        private const val SEEK_SUPPRESSION_MS = 1_500L
        private const val MIN_REPORT_STALL_MS = 250L
        private const val MAX_LINES_PER_SESSION = 30
    }
}
