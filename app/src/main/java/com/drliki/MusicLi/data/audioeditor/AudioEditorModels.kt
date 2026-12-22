package com.drliki.MusicLi.data.audioeditor

import java.util.Locale

enum class AudioEditorMode(val label: String) {
    TRIM("Trim"),
    CUT_OUT("Cut out"),
}

enum class AudioExportFormat(
    val title: String,
    val subtitle: String,
    val extension: String,
    val mimeType: String,
    val bitRateBps: Int,
) {
    M4A_128(
        title = "M4A",
        subtitle = "128 kbps",
        extension = "m4a",
        mimeType = "audio/mp4",
        bitRateBps = 128_000,
    ),
    M4A_320(
        title = "M4A",
        subtitle = "320 kbps",
        extension = "m4a",
        mimeType = "audio/mp4",
        bitRateBps = 320_000,
    ),
    FLAC_LOSSLESS(
        title = "FLAC",
        subtitle = "lossless",
        extension = "flac",
        mimeType = "audio/flac",
        bitRateBps = 0,
    );

    companion object {
        fun defaultForMimeOrPath(mimeType: String?, pathOrName: String?): AudioExportFormat {
            val m = mimeType.orEmpty().lowercase(Locale.ROOT)
            val p = pathOrName.orEmpty().lowercase(Locale.ROOT)
            return if ("flac" in m || p.endsWith(".flac")) FLAC_LOSSLESS else M4A_320
        }
    }
}

enum class AudioEffectKind(val label: String, val description: String) {
    NORMALIZE("Normalize", "Bring peak level to -1 dB"),
    AMPLIFY("Amplify", "Boost or lower gain with soft limiting"),
    COMPRESSOR("Compressor", "Even out loud and quiet sections"),
    HIGH_PASS("High-pass", "Cut rumble and hum below 90 Hz"),
    VOICE_EQ("Voice EQ", "Reduce mud, lift presence & air"),
    DEESS("De-esser", "Soften harsh sibilant highs"),
    LEVEL("Level", "Smoothly balance overall loudness"),
    DEREVERB("Dereverb", "Reduce room echo tail"),
    NOISE("Noise reduce", "Spectral reduction using selected noise"),
    FADE("Fade in/out", "Smooth S-curve start & end fades"),
}

data class NoiseProfileData(
    val sampleRate: Int,
    val fftSize: Int,
    val magnitudes: FloatArray,
) {
    fun amountAtFrequency(freqHz: Double): Float {
        if (magnitudes.isEmpty()) return 0f
        val pos = freqHz / (sampleRate / 2.0) * (magnitudes.size - 1)
        val i = pos.toInt().coerceIn(0, magnitudes.size - 1)
        val j = (i + 1).coerceAtMost(magnitudes.size - 1)
        val t = (pos - i).toFloat().coerceIn(0f, 1f)
        return magnitudes[i] * (1f - t) + magnitudes[j] * t
    }
}

data class AudioEffectsConfig(
    val normalize: Boolean = false,
    val amplifyDb: Float = 0f,
    val compressor: Boolean = false,
    val highPass: Boolean = false,
    val voiceEq: Boolean = false,
    val deEss: Boolean = false,
    val level: Boolean = false,
    val dereverb: Boolean = false,
    val noiseReductionDb: Float = 0f,
    val fadeSeconds: Float = 0f,
) {
    val activeCount: Int
        get() = listOf(
            normalize,
            kotlin.math.abs(amplifyDb) >= 0.25f,
            compressor,
            highPass,
            voiceEq,
            deEss,
            level,
            dereverb,
            noiseReductionDb >= 1f,
            fadeSeconds >= 0.1f,
        ).count { it }
}

data class AudioMetadataDraft(
    val fileBaseName: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: String,
    val trackNumber: String,
    val discNumber: String,
    val lyrics: String,
)

data class AudioWaveformData(
    val peaks: FloatArray,
    val durationMs: Long,
    val sampleRate: Int,
    val channels: Int,
)

data class PreparedEditResult(
    val filePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val format: AudioExportFormat,
    val actualExtension: String,
    val actualMimeType: String,
)

fun buildDefaultEditBaseName(originalFileNameOrTitle: String): String {
    val stripped = originalFileNameOrTitle
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringBeforeLast('.')
        .trim()
        .ifBlank { "audio" }
    val sanitized = stripped.replace(Regex("""[\\/:*?"<>|]+"""), "_").trim()
    return if (sanitized.endsWith("_edit", ignoreCase = true) ||
        sanitized.endsWith(" edit", ignoreCase = true)
    ) {
        sanitized
    } else {
        "${sanitized}_edit"
    }
}

fun buildDefaultEditTitle(originalTitle: String): String {
    val base = originalTitle.trim().ifBlank { "Audio" }
    return if (base.endsWith("(edit)", ignoreCase = true)) {
        base
    } else {
        "$base (edit)"
    }
}

fun formatEditorTimestamp(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1_000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hundredths = (clamped % 1_000L) / 10L
    return String.format(Locale.US, "%d:%02d.%02d", minutes, seconds, hundredths)
}

fun formatCompactDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) + 500L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / 1_048_576.0
    return if (mb < 0.1) {
        String.format(Locale.US, "%.0f KB", (bytes.coerceAtLeast(0L) / 1024.0).coerceAtLeast(1.0))
    } else {
        String.format(Locale.US, "%.2f MB", mb)
    }
}
