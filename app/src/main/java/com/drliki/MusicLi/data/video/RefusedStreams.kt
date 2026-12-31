package com.drliki.MusicLi.data.video

import java.net.URI

internal enum class RefusedStreamAction {
    SWAP_TO_TIZEN,
    REMINT_URL,
    GIVE_UP,
}

/**
 * Classifies a mid-stream HTTP `403`/`410` denial so the player swaps immediately to `TV_TIZEN`
 * when a visitor is walled around ~60s, or re-mints the ladder when the URL simply expired.
 */
internal object RefusedStreams {
    fun classifyAction(
        failedUrl: String,
        httpCode: Int,
        streamExpiresAtEpochMs: Long? = null,
        clientName: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): RefusedStreamAction {
        if (httpCode != 403 && httpCode != 410) return RefusedStreamAction.GIVE_UP
        if (httpCode == 410) return RefusedStreamAction.REMINT_URL

        val expiryMs = streamExpiresAtEpochMs ?: parseExpireEpochMs(failedUrl)
        val isExpired = expiryMs != null && nowMs >= expiryMs - EXPIRY_SKEW_MS
        if (isExpired) return RefusedStreamAction.REMINT_URL

        val kind = StreamDenialClassifier.classify(failedUrl, nowSeconds = nowMs / 1_000L)
        if (kind == StreamDenialKind.URL_EXPIRED) return RefusedStreamAction.REMINT_URL
        val client = StreamDenialClassifier.clientOf(failedUrl).orEmpty()
        val alreadyTizen = clientName?.contains("TIZEN", ignoreCase = true) == true ||
            client.contains("TVHTML5", ignoreCase = true)
        return when {
            alreadyTizen -> RefusedStreamAction.REMINT_URL
            else -> RefusedStreamAction.SWAP_TO_TIZEN
        }
    }

    private fun parseExpireEpochMs(url: String): Long? {
        val rawQuery = runCatching { URI(url).rawQuery }.getOrNull() ?: return null
        val expire = rawQuery.split('&')
            .firstOrNull { it.startsWith("expire=") }
            ?.removePrefix("expire=")
            ?.toLongOrNull()
            ?: return null
        return expire * 1_000L
    }

    private const val EXPIRY_SKEW_MS = 60_000L
}
