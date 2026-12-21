package com.drliki.MusicLi.data.video

object VideoCodecUtils {
    private val CODECS_PARAMETER_REGEX = Regex("""codecs\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    fun codecKeyFromMimeType(mimeType: String?): String {
        val m = mimeType.orEmpty().lowercase()
        val codecs = codecStringFromMimeType(m)
        return when {
            "av01" in codecs -> "av1"
            "vp09" in codecs || "vp9" in codecs -> "vp9"
            "vp08" in codecs || "vp8" in codecs -> "vp8"
            "hev1" in codecs || "hvc1" in codecs -> "hevc"
            "avc1" in codecs -> "h264"
            "webm" in m -> "vp9"
            else -> "h264"
        }
    }

    fun codecStringFromMimeType(mimeType: String): String {
        val m = mimeType.lowercase()
        return CODECS_PARAMETER_REGEX
            .find(m)
            ?.groupValues
            ?.getOrNull(1)
            ?.substringBefore(",")
            ?.trim()
            .orEmpty()
    }

    fun playbackCodecRank(codecKey: String): Int = when (codecKey) {
        "h264" -> 0
        "vp9" -> 1
        "vp8" -> 2
        "hevc" -> 3
        "av1" -> 4
        else -> 5
    }

    fun codecPriorityList(preference: String?): List<String> {
        if (preference.isNullOrBlank()) return emptyList()
        return preference
            .split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && it != "auto" }
            .distinct()
    }

    fun codecRankWithPreference(codecKey: String, preferred: String?): Int {
        val priority = codecPriorityList(preferred)
        val index = priority.indexOf(codecKey)
        return if (index >= 0) index - priority.size else playbackCodecRank(codecKey)
    }

    private val DEFAULT_VIDEO_MIME_TYPES = arrayOf(
        "video/avc",
        "video/x-vnd.on2.vp9",
        "video/x-vnd.on2.vp8",
        "video/hevc",
        "video/av01",
    )

    fun preferredVideoMimeTypes(preferredCodecKey: String? = null): Array<String> {
        val mimeByKey = mapOf(
            "h264" to "video/avc",
            "vp9" to "video/x-vnd.on2.vp9",
            "vp8" to "video/x-vnd.on2.vp8",
            "hevc" to "video/hevc",
            "av1" to "video/av01",
        )
        val preferred = codecPriorityList(preferredCodecKey).mapNotNull { mimeByKey[it] }
        if (preferred.isEmpty()) return DEFAULT_VIDEO_MIME_TYPES
        return (preferred + DEFAULT_VIDEO_MIME_TYPES.filterNot { it in preferred }).toTypedArray()
    }
}
