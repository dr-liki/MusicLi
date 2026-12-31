package com.drliki.MusicLi.presentation.pip

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import com.drliki.MusicLi.BuildConfig
import com.drliki.MusicLi.R
import com.drliki.MusicLi.data.preferences.PipAutoEnterMode
import kotlin.math.roundToInt

/**
 * Pure helper utilities for Picture-in-Picture aspect ratio clamping, auto-enter eligibility,
 * and dynamic [RemoteAction] / [PictureInPictureParams] construction.
 */
internal object PipParamsHelper {
    const val MIN_PIP_ASPECT_RATIO = 0.42f
    const val MAX_PIP_ASPECT_RATIO = 2.39f

    val ACTION_PIP_PREVIOUS = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_PREVIOUS"
    val ACTION_PIP_PLAY_PAUSE = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_PLAY_PAUSE"
    val ACTION_PIP_NEXT = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_NEXT"
    val ACTION_PIP_REWIND = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_REWIND"
    val ACTION_PIP_FORWARD = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_FORWARD"
    val ACTION_PIP_REPLAY = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_REPLAY"
    val ACTION_PIP_RETRY = "${BuildConfig.APPLICATION_ID}.ACTION_PIP_RETRY"

    private const val REQUEST_CODE_PREVIOUS = 7101
    private const val REQUEST_CODE_PLAY_PAUSE = 7102
    private const val REQUEST_CODE_NEXT = 7103
    private const val REQUEST_CODE_REWIND = 7104
    private const val REQUEST_CODE_FORWARD = 7105
    private const val REQUEST_CODE_REPLAY = 7106
    private const val REQUEST_CODE_RETRY = 7107

    enum class PipStopState { NONE, ENDED, FAILED }

    enum class PipButtonKind { PREVIOUS, REWIND, PLAY, PAUSE, REPLAY, RETRY, FORWARD, NEXT }

    fun pipButtonSequence(
        isPlaying: Boolean,
        stopState: PipStopState = PipStopState.NONE,
        useSeekButtons: Boolean = false,
        systemRtl: Boolean = false,
    ): List<PipButtonKind> {
        val left = if (useSeekButtons) PipButtonKind.REWIND else PipButtonKind.PREVIOUS
        val right = if (useSeekButtons) PipButtonKind.FORWARD else PipButtonKind.NEXT
        val center = when (stopState) {
            PipStopState.ENDED -> PipButtonKind.REPLAY
            PipStopState.FAILED -> PipButtonKind.RETRY
            PipStopState.NONE -> if (isPlaying) PipButtonKind.PAUSE else PipButtonKind.PLAY
        }
        val ltr = listOf(left, center, right)
        return if (systemRtl) ltr.reversed() else ltr
    }

    fun aspectRatioComponents(widthRatio: Float): Pair<Int, Int> {
        val safeRatio = if (widthRatio.isFinite() && widthRatio > 0f) {
            widthRatio.coerceIn(MIN_PIP_ASPECT_RATIO, MAX_PIP_ASPECT_RATIO)
        } else {
            1f
        }
        val numerator = (safeRatio * 1000f).roundToInt().coerceIn(420, 2390)
        return numerator to 1000
    }

    fun clampedAspectRatio(widthRatio: Float): Rational {
        val (numerator, denominator) = aspectRatioComponents(widthRatio)
        return Rational(numerator, denominator)
    }

    fun shouldAutoEnterPip(
        mode: PipAutoEnterMode,
        hasCurrentSong: Boolean,
        isPlaying: Boolean,
        isSyncedVideoActive: Boolean,
        isVideoFullscreen: Boolean,
    ): Boolean {
        if (!hasCurrentSong) return false
        return when (mode) {
            PipAutoEnterMode.MANUAL_ONLY -> false
            PipAutoEnterMode.VIDEO_ONLY -> isSyncedVideoActive && (isPlaying || isVideoFullscreen)
            PipAutoEnterMode.VIDEO_AND_ART -> isPlaying || (isSyncedVideoActive && isVideoFullscreen)
        }
    }

    fun buildRemoteActions(
        context: Context,
        isPlaying: Boolean,
        stopState: PipStopState = PipStopState.NONE,
        useSeekButtons: Boolean = false,
    ): List<RemoteAction> {
        fun action(
            requestCode: Int,
            intentAction: String,
            iconRes: Int,
            label: String,
        ): RemoteAction {
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(intentAction).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteAction(
                Icon.createWithResource(context, iconRes),
                label,
                label,
                pendingIntent,
            )
        }

        val isRtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        return pipButtonSequence(
            isPlaying = isPlaying,
            stopState = stopState,
            useSeekButtons = useSeekButtons,
            systemRtl = isRtl,
        ).map { kind ->
            when (kind) {
                PipButtonKind.PREVIOUS -> action(
                    REQUEST_CODE_PREVIOUS,
                    ACTION_PIP_PREVIOUS,
                    R.drawable.rounded_skip_previous_24,
                    context.getString(R.string.pip_action_previous),
                )
                PipButtonKind.REWIND -> action(
                    REQUEST_CODE_REWIND,
                    ACTION_PIP_REWIND,
                    android.R.drawable.ic_media_rew,
                    "Rewind 10s",
                )
                PipButtonKind.PLAY -> action(
                    REQUEST_CODE_PLAY_PAUSE,
                    ACTION_PIP_PLAY_PAUSE,
                    R.drawable.rounded_play_arrow_24,
                    context.getString(R.string.pip_action_play),
                )
                PipButtonKind.PAUSE -> action(
                    REQUEST_CODE_PLAY_PAUSE,
                    ACTION_PIP_PLAY_PAUSE,
                    R.drawable.rounded_pause_24,
                    context.getString(R.string.pip_action_pause),
                )
                PipButtonKind.REPLAY -> action(
                    REQUEST_CODE_REPLAY,
                    ACTION_PIP_REPLAY,
                    android.R.drawable.ic_menu_revert,
                    "Replay",
                )
                PipButtonKind.RETRY -> action(
                    REQUEST_CODE_RETRY,
                    ACTION_PIP_RETRY,
                    android.R.drawable.ic_popup_sync,
                    "Retry",
                )
                PipButtonKind.FORWARD -> action(
                    REQUEST_CODE_FORWARD,
                    ACTION_PIP_FORWARD,
                    android.R.drawable.ic_media_ff,
                    "Forward 10s",
                )
                PipButtonKind.NEXT -> action(
                    REQUEST_CODE_NEXT,
                    ACTION_PIP_NEXT,
                    R.drawable.rounded_skip_next_24,
                    context.getString(R.string.pip_action_next),
                )
            }
        }
    }

    fun buildPipParams(
        context: Context,
        isPlaying: Boolean,
        isVideoMode: Boolean,
        videoAspectRatio: Float,
        autoEnterEnabled: Boolean,
        sourceRectHint: Rect? = null,
        stopState: PipStopState = PipStopState.NONE,
        useSeekButtons: Boolean = false,
    ): PictureInPictureParams {
        val aspect = if (isVideoMode) {
            clampedAspectRatio(videoAspectRatio)
        } else {
            Rational(1, 1)
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .setActions(buildRemoteActions(context, isPlaying, stopState, useSeekButtons))
            .apply {
                if (sourceRectHint != null && !sourceRectHint.isEmpty) {
                    setSourceRectHint(sourceRectHint)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(autoEnterEnabled)
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
    }
}
