package com.drliki.MusicLi.data.video.potoken

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager

class VisitorIdentityStore(
    private val context: Context,
) {
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun restore(nowMs: Long = System.currentTimeMillis()): String? {
        val stored = prefs.getString(KEY_VISITOR, null)
        return stored.takeIf { VisitorIdentityAge.isReusable(stored, prefs.getLong(KEY_SAVED_AT, 0L), nowMs) }
    }

    fun save(
        visitorData: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (visitorData.isNullOrBlank()) {
            prefs.edit()
                .remove(KEY_VISITOR)
                .remove(KEY_SAVED_AT)
                .apply()
            return
        }
        if (prefs.getString(KEY_VISITOR, null) == visitorData) return
        prefs.edit()
            .putString(KEY_VISITOR, visitorData)
            .putLong(KEY_SAVED_AT, nowMs)
            .putLong(KEY_NETWORK, activeNetworkHandle() ?: NO_NETWORK)
            .apply()
    }

    fun visitorAgeMs(nowMs: Long = System.currentTimeMillis()): Long? =
        prefs.getLong(KEY_SAVED_AT, 0L).takeIf { it > 0L }?.let { nowMs - it }

    fun mintedOnOtherNetwork(): Boolean {
        val minted = prefs.getLong(KEY_NETWORK, NO_NETWORK)
        return minted == NO_NETWORK || minted != activeNetworkHandle()
    }

    private fun activeNetworkHandle(): Long? = runCatching {
        context.getSystemService(ConnectivityManager::class.java)?.activeNetwork?.networkHandle
    }.getOrNull()

    @Synchronized
    fun tryTakeReroll(nowMs: Long = System.currentTimeMillis()): Long? {
        val history = RerollBudget.parse(prefs.getString(KEY_REROLLS, null))
        val taken = RerollBudget.take(history, nowMs) ?: return null
        prefs.edit().putString(KEY_REROLLS, RerollBudget.format(taken)).apply()
        return nowMs
    }

    @Synchronized
    fun refundReroll(takenAtMs: Long) {
        val history = RerollBudget.parse(prefs.getString(KEY_REROLLS, null))
        prefs.edit().putString(KEY_REROLLS, RerollBudget.format(history - takenAtMs)).apply()
    }

    private companion object {
        const val PREFS_NAME = "youtube_identity"
        const val KEY_VISITOR = "visitor_data"
        const val KEY_SAVED_AT = "visitor_data_saved_at"
        const val KEY_REROLLS = "visitor_rerolls"
        const val KEY_NETWORK = "visitor_data_network"
        const val NO_NETWORK = -1L
    }
}

internal object VisitorIdentityAge {
    const val MAX_AGE_MS = 7L * 24L * 60L * 60L * 1_000L

    fun isReusable(visitorData: String?, savedAtMs: Long, nowMs: Long): Boolean =
        !visitorData.isNullOrBlank() && savedAtMs > 0L && nowMs - savedAtMs in 0 until MAX_AGE_MS
}

internal object RerollBudget {
    const val LIMIT = 2
    const val WINDOW_MS = 6L * 60L * 60L * 1_000L

    fun take(history: List<Long>, nowMs: Long): List<Long>? {
        val recent = history.filter { nowMs - it in 0 until WINDOW_MS }
        if (recent.size >= LIMIT) return null
        return recent + nowMs
    }

    fun parse(stored: String?): List<Long> =
        stored?.split(',')?.mapNotNull { it.trim().toLongOrNull() }.orEmpty()

    fun format(history: List<Long>): String = history.joinToString(",")
}
