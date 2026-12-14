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

    private const val REQUEST_CODE_PREVIOUS = 7101
    private const val REQUEST_CODE_PLAY_PAUSE = 7102
    private const val REQUEST_CODE_NEXT = 7103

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
    ): List<RemoteAction> {
        fun action(
            requestCode: Int,
            intentAction: String,
            iconRes: Int,
            labelRes: Int,
        ): RemoteAction {
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(intentAction).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val label = context.getString(labelRes)
            return RemoteAction(
                Icon.createWithResource(context, iconRes),
                label,
                label,
                pendingIntent,
            )
        }

        return listOf(
            action(
                requestCode = REQUEST_CODE_PREVIOUS,
                intentAction = ACTION_PIP_PREVIOUS,
                iconRes = R.drawable.rounded_skip_previous_24,
                labelRes = R.string.pip_action_previous,
            ),
            action(
                requestCode = REQUEST_CODE_PLAY_PAUSE,
                intentAction = ACTION_PIP_PLAY_PAUSE,
                iconRes = if (isPlaying) R.drawable.rounded_pause_24 else R.drawable.rounded_play_arrow_24,
                labelRes = if (isPlaying) R.string.pip_action_pause else R.string.pip_action_play,
            ),
            action(
                requestCode = REQUEST_CODE_NEXT,
                intentAction = ACTION_PIP_NEXT,
                iconRes = R.drawable.rounded_skip_next_24,
                labelRes = R.string.pip_action_next,
            ),
        )
    }

    fun buildPipParams(
        context: Context,
        isPlaying: Boolean,
        isVideoMode: Boolean,
        videoAspectRatio: Float,
        autoEnterEnabled: Boolean,
        sourceRectHint: Rect? = null,
    ): PictureInPictureParams {
        val aspect = if (isVideoMode) {
            clampedAspectRatio(videoAspectRatio)
        } else {
            Rational(1, 1)
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(aspect)
            .setActions(buildRemoteActions(context, isPlaying))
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
