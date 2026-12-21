package com.drliki.MusicLi.data.video

import java.net.URLDecoder

enum class StreamDenialKind {
    URL_EXPIRED,
    ATTESTATION_GATED,
    TOKEN_REJECTED,
    UNKNOWN,
}

object StreamDenialClassifier {
    private const val EXPIRY_GRACE_SECONDS = 30L

    fun classify(
        url: String?,
        nowSeconds: Long = System.currentTimeMillis() / 1000,
    ): StreamDenialKind {
        val expire = queryParam(url, "expire")?.toLongOrNull() ?: return StreamDenialKind.UNKNOWN
        if (expire - nowSeconds <= EXPIRY_GRACE_SECONDS) return StreamDenialKind.URL_EXPIRED
        return if (queryParam(url, "pot").isNullOrEmpty()) {
            StreamDenialKind.ATTESTATION_GATED
        } else {
            StreamDenialKind.TOKEN_REJECTED
        }
    }

    fun clientOf(url: String?): String? = queryParam(url, "c")?.takeIf { it.isNotBlank() }?.uppercase()

    fun queryParam(url: String?, name: String): String? {
        if (url.isNullOrEmpty()) return null
        val queryStart = url.indexOf('?')
        if (queryStart < 0 || queryStart == url.length - 1) return null
        val query = url.substring(queryStart + 1).substringBefore('#')
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val separator = pair.indexOf('=')
            val key = if (separator < 0) pair else pair.substring(0, separator)
            if (key != name) continue
            val raw = if (separator < 0) "" else pair.substring(separator + 1)
            return decode(raw)
        }
        return null
    }

    private fun decode(raw: String): String = try {
        URLDecoder.decode(raw, Charsets.UTF_8.name())
    } catch (_: IllegalArgumentException) {
        raw
    }
}
