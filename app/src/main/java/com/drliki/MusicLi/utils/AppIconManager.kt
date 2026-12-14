package com.drliki.MusicLi.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.drliki.MusicLi.data.preferences.AppIconStyle
import timber.log.Timber

/**
 * Coordinates the enabled launcher `<activity-alias>` for [AppIconStyle] without killing the live
 * app process immediately (`DONT_KILL_APP`), keeping `.MainActivity` permanently enabled for
 * widgets, shortcuts, tiles, and media notifications.
 */
object AppIconManager {

    private const val ALIAS_CLASS_PREFIX = "com.drliki.MusicLi"

    internal data class AliasTransition(
        val toEnable: String,
        val toDisable: String
    )

    internal fun transitionFor(
        @Suppress("UNUSED_PARAMETER") packageName: String,
        targetStyle: AppIconStyle
    ): AliasTransition {
        val otherStyle = if (targetStyle == AppIconStyle.EDITORIAL) {
            AppIconStyle.CLASSIC
        } else {
            AppIconStyle.EDITORIAL
        }
        // AGP resolves relative `<activity-alias android:name=".MainActivity*">` against the code
        // namespace (`com.drliki.MusicLi`) even when `applicationId` is overridden (e.g. `.debug`
        // or `-PvivoOrigin=true` -> `com.tencent.qqmusic`).
        return AliasTransition(
            toEnable = ALIAS_CLASS_PREFIX + targetStyle.aliasName,
            toDisable = ALIAS_CLASS_PREFIX + otherStyle.aliasName
        )
    }

    internal fun shouldApplyStates(
        enableState: Int,
        disableState: Int
    ): Boolean =
        enableState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            disableState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    fun getActiveIconStyle(context: Context): AppIconStyle {
        val pm = context.packageManager
        val pkg = context.packageName
        val classicState = pm.getComponentEnabledSetting(
            ComponentName(pkg, ALIAS_CLASS_PREFIX + AppIconStyle.CLASSIC.aliasName)
        )
        return if (classicState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            AppIconStyle.CLASSIC
        } else {
            AppIconStyle.EDITORIAL
        }
    }

    fun applyIconStyle(context: Context, targetStyle: AppIconStyle): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val transition = transitionFor(pkg, targetStyle)
        val enableComponent = ComponentName(pkg, transition.toEnable)
        val disableComponent = ComponentName(pkg, transition.toDisable)

        val currentEnableState = pm.getComponentEnabledSetting(enableComponent)
        val currentDisableState = pm.getComponentEnabledSetting(disableComponent)
        if (!shouldApplyStates(currentEnableState, currentDisableState)) {
            return false
        }

        // Enable the target alias before disabling the current alias so the launcher always sees
        // at least one enabled LAUNCHER component during the swap.
        if (currentEnableState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            pm.setComponentEnabledSetting(
                enableComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        if (currentDisableState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
            pm.setComponentEnabledSetting(
                disableComponent,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        Timber.d("Applied launcher icon style: %s", targetStyle.storageKey)
        return true
    }
}
