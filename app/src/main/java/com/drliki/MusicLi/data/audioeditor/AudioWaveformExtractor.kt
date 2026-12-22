package com.drliki.MusicLi.data.audioeditor

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Decodes local audio tracks via Android `MediaExtractor` + `MediaCodec` into a working
 * stereo 16-bit PCM WAV file and computes companded waveform peaks (adapted from Cera).
 */
object AudioWaveformExtractor {
    private const val TIMEOUT_US = 10_000L
    private const val TARGET_BARS = 180

    fun decodeToWavAndWaveform(
        context: Context,
        sourceUri: Uri,
        sourcePath: String?,
        outWavFile: File,
        cancelled: () -> Boolean = { false },
        onProgress: (Int) -> Unit = {},
    ): AudioWaveformData {
        val extractor = MediaExtractor()
        try {
            if (!sourcePath.isNullOrBlank() && File(sourcePath).canRead()) {
                extractor.setDataSource(sourcePath)
            } else {
                extractor.setDataSource(context, sourceUri, null)
            }
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    inputFormat = f
                    break
                }
            }
            if (audioTrack < 0 || inputFormat == null) {
                throw IOException("No audio track found in file")
            }
            extractor.selectTrack(audioTrack)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: throw IOException("Missing audio MIME type")
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else 1L

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            } else 44_100
            var channels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            val codec = MediaCodec.createDecoderByType(mime)
            val rawPeaks = ArrayList<Float>(1024)
            var windowPeak = 0f
            var windowFrames = 0
            var peakWindowTarget = max(1, sampleRate / 50) // ~20 ms buckets

            try {
                codec.configure(inputFormat, null, null, 0)
                codec.start()

                var writer: StereoWavWriter? = null
                val info = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var floatScratch = FloatArray(0)

                try {
                    while (!sawOutputEos) {
                        if (cancelled()) throw InterruptedException("Cancelled")

                        if (!sawInputEos) {
                            val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                            if (inIdx >= 0) {
                                val buf = codec.getInputBuffer(inIdx)!!
                                val read = extractor.readSampleData(buf, 0)
                                if (read < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    val pts = extractor.sampleTime.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inIdx, 0, read, pts, 0)
                                    onProgress((pts * 100L / durationUs).toInt().coerceIn(0, 98))
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val outFmt = codec.outputFormat
                                if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                                    peakWindowTarget = max(1, sampleRate / 50)
                                }
                                if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                                }
                            }
                            outIdx >= 0 -> {
                                if (info.size > 0) {
                                    val outBuf = codec.getOutputBuffer(outIdx)!!
                                    outBuf.position(info.offset)
                                    outBuf.limit(info.offset + info.size)
                                    outBuf.order(ByteOrder.LITTLE_ENDIAN)
                                    val activeWriter = writer ?: StereoWavWriter(outWavFile, sampleRate, channels).also {
                                        writer = it
                                    }
                                    val sampleCount = info.size / 2
                                    val frameCount = sampleCount / channels
                                    if (floatScratch.size < sampleCount) floatScratch = FloatArray(sampleCount)
                                    for (i in 0 until sampleCount) {
                                        val s = outBuf.short / 32768f
                                        floatScratch[i] = s
                                    }
                                    activeWriter.writeFrames(floatScratch, frameCount)
                                    for (f in 0 until frameCount) {
                                        val base = f * channels
                                        var frameMax = 0f
                                        for (c in 0 until channels) frameMax = max(frameMax, abs(floatScratch[base + c]))
                                        windowPeak = max(windowPeak, frameMax)
                                        windowFrames++
                                        if (windowFrames >= peakWindowTarget) {
                                            rawPeaks.add(sqrt(windowPeak.coerceIn(0f, 1f)))
                                            windowPeak = 0f
                                            windowFrames = 0
                                        }
                                    }
                                }
                                codec.releaseOutputBuffer(outIdx, false)
                                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    sawOutputEos = true
                                }
                            }
                        }
                    }
                    if (windowFrames > 0) rawPeaks.add(sqrt(windowPeak.coerceIn(0f, 1f)))
                } finally {
                    writer?.close()
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            val wavInfo = StereoWavIo.readHeader(outWavFile)
                ?: throw IOException("Decoded audio file was empty")
            val downsampled = downsamplePeaks(rawPeaks, TARGET_BARS)
            onProgress(100)
            return AudioWaveformData(
                peaks = downsampled,
                durationMs = wavInfo.durationMs,
                sampleRate = wavInfo.sampleRate,
                channels = wavInfo.channels,
            )
        } finally {
            runCatching { extractor.release() }
        }
    }

    internal fun downsamplePeaks(raw: List<Float>, targetCount: Int): FloatArray {
        if (raw.isEmpty() || targetCount <= 0) return FloatArray(0)
        val out = FloatArray(targetCount)
        val maxPeak = raw.maxOrNull()?.takeIf { it > 1e-4f } ?: 1f
        for (i in 0 until targetCount) {
            val start = (i.toLong() * raw.size / targetCount).toInt()
            val end = max(start + 1, ((i + 1).toLong() * raw.size / targetCount).toInt()).coerceAtMost(raw.size)
            var bucketMax = 0f
            for (j in start until end) bucketMax = max(bucketMax, raw[j])
            out[i] = (bucketMax / maxPeak).coerceIn(0.04f, 1f)
        }
        return out
    }
}
