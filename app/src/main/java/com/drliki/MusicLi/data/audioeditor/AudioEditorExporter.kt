package com.drliki.MusicLi.data.audioeditor

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Encodes edited stereo 16-bit PCM WAV into M4A (AAC-LC 128/320 kbps) or lossless FLAC
 * using Android's built-in `MediaCodec` + `MediaMuxer` (with WAV fallback if no FLAC encoder exists).
 */
object AudioEditorExporter {
    private const val TIMEOUT_US = 10_000L

    data class EncodedOutput(
        val file: File,
        val extension: String,
        val mimeType: String,
        val durationMs: Long,
    )

    fun exportWav(
        inWav: File,
        outBaseFile: File,
        format: AudioExportFormat,
        cancelled: () -> Boolean = { false },
        onProgress: (Int) -> Unit = {},
    ): EncodedOutput {
        val fmt = StereoWavIo.readHeader(inWav) ?: throw IOException("Unreadable WAV: ${inWav.name}")
        return when (format) {
            AudioExportFormat.M4A_128, AudioExportFormat.M4A_320 -> {
                val target = File(outBaseFile.parentFile, "${outBaseFile.nameWithoutExtension}.m4a")
                encodeToM4a(inWav, fmt, target, format.bitRateBps, cancelled, onProgress)
                EncodedOutput(target, "m4a", "audio/mp4", fmt.durationMs)
            }
            AudioExportFormat.FLAC_LOSSLESS -> {
                val flacTarget = File(outBaseFile.parentFile, "${outBaseFile.nameWithoutExtension}.flac")
                val encodedFlac = runCatching {
                    encodeToFlacRaw(inWav, fmt, flacTarget, cancelled, onProgress)
                }.isSuccess && flacTarget.exists() && flacTarget.length() > 100L
                if (encodedFlac) {
                    EncodedOutput(flacTarget, "flac", "audio/flac", fmt.durationMs)
                } else {
                    flacTarget.delete()
                    val wavTarget = File(outBaseFile.parentFile, "${outBaseFile.nameWithoutExtension}.wav")
                    inWav.copyTo(wavTarget, overwrite = true)
                    onProgress(100)
                    EncodedOutput(wavTarget, "wav", "audio/wav", fmt.durationMs)
                }
            }
        }
    }

    private fun encodeToM4a(
        inWav: File,
        fmt: WavFormatInfo,
        outFile: File,
        bitRateBps: Int,
        cancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ) {
        if (outFile.exists()) outFile.delete()
        val mediaFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, fmt.sampleRate, fmt.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRateBps)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            StereoWavReader(inWav, fmt).use { reader ->
                val info = MediaCodec.BufferInfo()
                val frameChunk = 1_024
                val floatBuf = FloatArray(frameChunk * fmt.channels)
                var framesFed = 0L
                var sawInputEos = false
                var sawOutputEos = false

                while (!sawOutputEos) {
                    if (cancelled()) throw InterruptedException("Cancelled")

                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!.apply {
                                clear()
                                order(ByteOrder.LITTLE_ENDIAN)
                            }
                            val maxFrames = min(frameChunk, inBuf.remaining() / (fmt.channels * 2))
                            val read = reader.readFrames(floatBuf, maxFrames)
                            if (read <= 0) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0,
                                    framesFed * 1_000_000L / fmt.sampleRate,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                sawInputEos = true
                            } else {
                                val sampleCount = read * fmt.channels
                                for (i in 0 until sampleCount) {
                                    inBuf.putShort((floatBuf[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                                }
                                val ptsUs = framesFed * 1_000_000L / fmt.sampleRate
                                codec.queueInputBuffer(inIdx, 0, sampleCount * 2, ptsUs, 0)
                                framesFed += read
                                onProgress((framesFed * 100L / fmt.totalFrames.coerceAtLeast(1L)).toInt().coerceIn(0, 98))
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)!!
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                                info.size = 0
                            }
                            if (info.size > 0 && muxerStarted) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                muxer.writeSampleData(trackIndex, outBuf, info)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                }
            }
            onProgress(100)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun encodeToFlacRaw(
        inWav: File,
        fmt: WavFormatInfo,
        outFile: File,
        cancelled: () -> Boolean,
        onProgress: (Int) -> Unit,
    ) {
        if (outFile.exists()) outFile.delete()
        val mediaFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_FLAC, fmt.sampleRate, fmt.channels).apply {
            setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL, 5)
            setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_FLAC)
        try {
            codec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            outFile.outputStream().buffered(128 * 1024).use { out ->
                StereoWavReader(inWav, fmt).use { reader ->
                    val info = MediaCodec.BufferInfo()
                    val frameChunk = 4_096
                    val floatBuf = FloatArray(frameChunk * fmt.channels)
                    var framesFed = 0L
                    var sawInputEos = false
                    var sawOutputEos = false
                    val scratch = ByteArray(128 * 1024)

                    while (!sawOutputEos) {
                        if (cancelled()) throw InterruptedException("Cancelled")

                        if (!sawInputEos) {
                            val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)!!.apply {
                                    clear()
                                    order(ByteOrder.LITTLE_ENDIAN)
                                }
                                val maxFrames = min(frameChunk, inBuf.remaining() / (fmt.channels * 2))
                                val read = reader.readFrames(floatBuf, maxFrames)
                                if (read <= 0) {
                                    codec.queueInputBuffer(
                                        inIdx, 0, 0,
                                        framesFed * 1_000_000L / fmt.sampleRate,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    sawInputEos = true
                                } else {
                                    val sampleCount = read * fmt.channels
                                    for (i in 0 until sampleCount) {
                                        inBuf.putShort((floatBuf[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                                    }
                                    codec.queueInputBuffer(
                                        inIdx, 0, sampleCount * 2,
                                        framesFed * 1_000_000L / fmt.sampleRate,
                                        0,
                                    )
                                    framesFed += read
                                    onProgress((framesFed * 100L / fmt.totalFrames.coerceAtLeast(1L)).toInt().coerceIn(0, 98))
                                }
                            }
                        }

                        val outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                        if (outIdx >= 0) {
                            if (info.size > 0) {
                                val outBuf = codec.getOutputBuffer(outIdx)!!
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                var remaining = info.size
                                while (remaining > 0) {
                                    val n = min(remaining, scratch.size)
                                    outBuf.get(scratch, 0, n)
                                    out.write(scratch, 0, n)
                                    remaining -= n
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                }
            }
            onProgress(100)
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }
}
