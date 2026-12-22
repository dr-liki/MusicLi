package com.drliki.MusicLi.data.audioeditor

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Stereo / multi-channel 16-bit PCM WAV reader & writer adapted from Cera (`GPL-3.0`),
 * preserving original channel count and sample rate so music tracks never collapse to mono.
 */
data class WavFormatInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int = 16,
    val dataOffset: Long = 44L,
    val dataBytes: Long = 0L,
) {
    val bytesPerFrame: Int get() = channels * (bitsPerSample / 8)
    val totalFrames: Long get() = if (bytesPerFrame > 0) dataBytes / bytesPerFrame else 0L
    val durationMs: Long get() = if (sampleRate > 0) totalFrames * 1_000L / sampleRate else 0L
}

object StereoWavIo {
    private const val CUT_FADE_MS = 6

    fun readHeader(file: File): WavFormatInfo? {
        if (!file.exists() || file.length() < 44L) return null
        return RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(12)
            raf.readFully(header)
            if (String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(header, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) return@use null

            var sampleRate = 0
            var channels = 0
            var bits = 0
            var dataOffset = -1L
            var dataBytes = 0L
            val chunkHead = ByteArray(8)

            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHead)
                val id = String(chunkHead, 0, 4, Charsets.US_ASCII)
                val size = readUInt32LE(chunkHead, 4)
                val bodyStart = raf.filePointer
                when (id) {
                    "fmt " -> {
                        if (size >= 16) {
                            val fmt = ByteArray(16)
                            raf.readFully(fmt)
                            channels = readUInt16LE(fmt, 2)
                            sampleRate = readUInt32LE(fmt, 4).toInt()
                            bits = readUInt16LE(fmt, 14)
                        }
                    }
                    "data" -> {
                        dataOffset = bodyStart
                        dataBytes = min(size, raf.length() - bodyStart)
                    }
                }
                val next = bodyStart + size + (size and 1L)
                if (next <= bodyStart || next > raf.length()) break
                raf.seek(next)
            }
            if (sampleRate <= 0 || channels <= 0 || bits != 16 || dataOffset < 0L) return@use null
            WavFormatInfo(sampleRate, channels, bits, dataOffset, dataBytes)
        }
    }

    fun buildWavHeader(dataBytes: Long, sampleRate: Int, channels: Int, bitsPerSample: Int = 16): ByteArray {
        val h = ByteArray(44)
        val byteRate = sampleRate.toLong() * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        writeAscii(h, 0, "RIFF")
        writeUInt32LE(h, 4, (36L + dataBytes).coerceAtMost(0xFFFF_FFFFL))
        writeAscii(h, 8, "WAVE")
        writeAscii(h, 12, "fmt ")
        writeUInt32LE(h, 16, 16L)
        writeUInt16LE(h, 20, 1) // PCM
        writeUInt16LE(h, 22, channels)
        writeUInt32LE(h, 24, sampleRate.toLong())
        writeUInt32LE(h, 28, byteRate)
        writeUInt16LE(h, 32, blockAlign)
        writeUInt16LE(h, 34, bitsPerSample)
        writeAscii(h, 36, "data")
        writeUInt32LE(h, 40, dataBytes.coerceAtMost(0xFFFF_FFFFL))
        return h
    }

    /**
     * Slices [inFile] into [outFile] keeping original channel count & sample rate.
     * - [AudioEditorMode.TRIM]: keeps `[startMs, endMs)`.
     * - [AudioEditorMode.CUT_OUT]: keeps `[0, startMs)` + `[endMs, total)` with 6 ms anti-click fades.
     */
    fun sliceToStereoWav(
        inFile: File,
        outFile: File,
        startMs: Long,
        endMs: Long,
        mode: AudioEditorMode,
        cancelled: () -> Boolean = { false },
    ): WavFormatInfo {
        val fmt = readHeader(inFile) ?: throw IOException("Unreadable WAV: ${inFile.name}")
        val totalFrames = fmt.totalFrames
        val startFrame = (startMs.coerceAtLeast(0L) * fmt.sampleRate / 1_000L).coerceIn(0L, totalFrames)
        val endFrame = (endMs.coerceAtLeast(0L) * fmt.sampleRate / 1_000L).coerceIn(startFrame, totalFrames)
        val fadeFrames = max(1L, (fmt.sampleRate.toLong() * CUT_FADE_MS / 1_000L))

        val ranges: List<LongRange> = when (mode) {
            AudioEditorMode.TRIM -> listOf(startFrame until endFrame)
            AudioEditorMode.CUT_OUT -> listOfNotNull(
                if (startFrame > 0L) 0L until startFrame else null,
                if (endFrame < totalFrames) endFrame until totalFrames else null,
            )
        }
        val outputFrames = ranges.sumOf { (it.last - it.first + 1L).coerceAtLeast(0L) }
        if (outputFrames <= 0L) {
            throw IOException("Selection produces an empty audio clip")
        }

        StereoWavReader(inFile, fmt).use { reader ->
            StereoWavWriter(outFile, fmt.sampleRate, fmt.channels).use { writer ->
                val chunkFrames = 8_192
                val buf = FloatArray(chunkFrames * fmt.channels)
                ranges.forEachIndexed { idx, range ->
                    val segLen = (range.last - range.first + 1L).coerceAtLeast(0L)
                    if (segLen <= 0L) return@forEachIndexed
                    val applyFadeIn = idx > 0 || (mode == AudioEditorMode.TRIM && range.first > 0L)
                    val applyFadeOut = idx < ranges.lastIndex || (mode == AudioEditorMode.TRIM && range.last + 1L < totalFrames)
                    val actualFade = min(fadeFrames, segLen / 2L).coerceAtLeast(1L)

                    reader.seekFrame(range.first)
                    var copied = 0L
                    while (copied < segLen) {
                        if (cancelled()) throw InterruptedException("Cancelled")
                        val toRead = min(chunkFrames.toLong(), segLen - copied).toInt()
                        val readFrames = reader.readFrames(buf, toRead)
                        if (readFrames <= 0) break
                        if (applyFadeIn || applyFadeOut) {
                            for (f in 0 until readFrames) {
                                val pos = copied + f
                                var g = 1f
                                if (applyFadeIn && pos < actualFade) {
                                    g = min(g, pos.toFloat() / actualFade.toFloat())
                                }
                                if (applyFadeOut && pos >= segLen - actualFade) {
                                    g = min(g, (segLen - 1L - pos).toFloat() / actualFade.toFloat())
                                }
                                if (g < 1f) {
                                    val base = f * fmt.channels
                                    for (c in 0 until fmt.channels) {
                                        buf[base + c] *= g
                                    }
                                }
                            }
                        }
                        writer.writeFrames(buf, readFrames)
                        copied += readFrames
                    }
                }
            }
        }
        return readHeader(outFile) ?: throw IOException("Failed to verify sliced WAV")
    }

    /** Loads all interleaved samples from [file] into separate per-channel FloatArrays. */
    fun readAllChannels(file: File): Pair<WavFormatInfo, Array<FloatArray>> {
        val fmt = readHeader(file) ?: throw IOException("Unreadable WAV: ${file.name}")
        val frames = fmt.totalFrames.toInt()
        val channels = Array(fmt.channels) { FloatArray(frames) }
        StereoWavReader(file, fmt).use { reader ->
            val chunkFrames = 8_192
            val interleaved = FloatArray(chunkFrames * fmt.channels)
            var outFrame = 0
            while (outFrame < frames) {
                val read = reader.readFrames(interleaved, min(chunkFrames, frames - outFrame))
                if (read <= 0) break
                for (f in 0 until read) {
                    val base = f * fmt.channels
                    for (c in 0 until fmt.channels) {
                        channels[c][outFrame + f] = interleaved[base + c]
                    }
                }
                outFrame += read
            }
        }
        return fmt to channels
    }

    fun writeAllChannels(file: File, sampleRate: Int, channelData: Array<FloatArray>) {
        val chCount = channelData.size
        val frames = channelData.firstOrNull()?.size ?: 0
        StereoWavWriter(file, sampleRate, chCount).use { writer ->
            val chunkFrames = 8_192
            val interleaved = FloatArray(chunkFrames * chCount)
            var pos = 0
            while (pos < frames) {
                val n = min(chunkFrames, frames - pos)
                for (f in 0 until n) {
                    val base = f * chCount
                    for (c in 0 until chCount) {
                        interleaved[base + c] = channelData[c][pos + f]
                    }
                }
                writer.writeFrames(interleaved, n)
                pos += n
            }
        }
    }

    private fun writeAscii(buf: ByteArray, offset: Int, text: String) {
        for (i in text.indices) buf[offset + i] = text[i].code.toByte()
    }

    private fun writeUInt16LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeUInt32LE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = (value and 0xFFL).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }

    private fun readUInt16LE(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)

    private fun readUInt32LE(buf: ByteArray, offset: Int): Long =
        (buf[offset].toLong() and 0xFFL) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 8) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 3].toLong() and 0xFFL) shl 24)
}

class StereoWavReader(val file: File, val fmt: WavFormatInfo) : Closeable {
    private val raf = RandomAccessFile(file, "r")
    private var raw = ByteArray(0)
    private var currentFrame = 0L

    init {
        if (fmt.bitsPerSample != 16 || fmt.channels <= 0) {
            raf.close()
            throw IOException("Only 16-bit PCM WAV is supported")
        }
        raf.seek(fmt.dataOffset)
    }

    fun seekFrame(frame: Long) {
        currentFrame = frame.coerceIn(0L, fmt.totalFrames)
        raf.seek(fmt.dataOffset + currentFrame * fmt.bytesPerFrame)
    }

    fun readFrames(outInterleaved: FloatArray, maxFrames: Int): Int {
        val framesToRead = min(maxFrames.toLong(), fmt.totalFrames - currentFrame).toInt()
        if (framesToRead <= 0) return 0
        val sampleCount = framesToRead * fmt.channels
        val byteCount = sampleCount * 2
        if (raw.size < byteCount) raw = ByteArray(byteCount)
        raf.readFully(raw, 0, byteCount)
        for (i in 0 until sampleCount) {
            val lo = raw[2 * i].toInt() and 0xFF
            val hi = raw[2 * i + 1].toInt()
            outInterleaved[i] = ((hi shl 8) or lo).toShort() / 32768f
        }
        currentFrame += framesToRead
        return framesToRead
    }

    override fun close() = raf.close()
}

class StereoWavWriter(val file: File, val sampleRate: Int, val channels: Int) : Closeable {
    private val out = file.outputStream().buffered(256 * 1024)
    private var raw = ByteArray(0)
    var framesWritten = 0L
        private set
    var peak = 0f
        private set

    init {
        out.write(ByteArray(44))
    }

    fun writeFrames(interleaved: FloatArray, frameCount: Int) {
        if (frameCount <= 0) return
        val sampleCount = frameCount * channels
        val byteCount = sampleCount * 2
        if (raw.size < byteCount) raw = ByteArray(byteCount)
        for (i in 0 until sampleCount) {
            val x = interleaved[i]
            val a = abs(x)
            if (a > peak) peak = a
            val v = (x * 32767f).toInt().coerceIn(-32768, 32767)
            raw[2 * i] = (v and 0xFF).toByte()
            raw[2 * i + 1] = ((v shr 8) and 0xFF).toByte()
        }
        out.write(raw, 0, byteCount)
        framesWritten += frameCount
    }

    override fun close() {
        out.close()
        val dataBytes = framesWritten * channels * 2L
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(StereoWavIo.buildWavHeader(dataBytes, sampleRate, channels, 16))
        }
    }
}
