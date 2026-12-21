package com.drliki.MusicLi.data.video.cipher

import android.net.Uri

internal object NParameter {
    private val N_PARAM_REGEX = Regex("""(?:^|[?&])n=([^&]+)""")

    fun extract(url: String): String? = try {
        Uri.parse(url).getQueryParameter("n")
    } catch (_: Exception) {
        N_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    fun isTransformed(rawN: String, candidateUrl: String): Boolean {
        if (candidateUrl.isBlank()) return false
        val candidateN = extract(candidateUrl) ?: return candidateUrl != rawN
        return candidateN != rawN
    }

    suspend fun localTransformOrNull(rawUrl: String, rawN: String): String? =
        CipherDeobfuscator
            .transformNParamInUrl(rawUrl)
            .takeIf { isTransformed(rawN, it) }
}
