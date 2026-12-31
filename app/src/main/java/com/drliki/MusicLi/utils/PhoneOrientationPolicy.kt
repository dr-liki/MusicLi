package com.drliki.MusicLi.utils

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.os.Bundle

/** Smallest screen width at which Android treats a display as a tablet or unfolded foldable. */
private const val LargeScreenSmallestWidthDp = 600

/**
 * Keeps phones in portrait while tablets and unfolded foldables rotate freely. Android 16+ ignores
 * orientation requests on large screens anyway, so the width check only matters for older tablets.
 */
object PhoneOrientationPolicy : Application.ActivityLifecycleCallbacks {

    @Volatile
    private var allowFullscreenLandscape: Boolean = false

    fun isLargeScreen(activity: Activity?): Boolean {
        val cfg = activity?.resources?.configuration ?: return false
        if (cfg.smallestScreenWidthDp < LargeScreenSmallestWidthDp) return false
        val metrics = activity.resources.displayMetrics
        val shortPx = minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1)
        val longPx = maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1)
        // Phones configured with a small display size / high DPI can report sw >= 600dp while
        // still having a tall phone aspect ratio (>= 1.85), so treat them as phones for fullscreen.
        return (longPx.toFloat() / shortPx.toFloat()) < 1.85f
    }

    fun setFullscreenLandscapeOverride(activity: Activity?, enabled: Boolean) {
        if (isLargeScreen(activity)) {
            allowFullscreenLandscape = false
            return
        }
        allowFullscreenLandscape = enabled
        if (!enabled && activity != null) {
            apply(activity)
        }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    fun apply(activity: Activity) {
        if (allowFullscreenLandscape && !isLargeScreen(activity)) return
        val isPhone = !isLargeScreen(activity)
        val orientation = if (isPhone) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != orientation) {
            activity.requestedOrientation = orientation
        }
    }

    // Applied before onCreate so a phone held sideways never lays out in landscape first.
    override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) = apply(activity)

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
