package com.drliki.MusicLi.data.audioeditor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.math.abs

class AudioEditorEngineTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `default edit base name and title append edit suffix once`() {
        assertEquals("Param Sundari_edit", buildDefaultEditBaseName("/music/Param Sundari.mp3"))
        assertEquals("Param Sundari_edit", buildDefaultEditBaseName("Param Sundari_edit.m4a"))
        assertEquals("Param Sundari (edit)", buildDefaultEditTitle("Param Sundari"))
        assertEquals("Param Sundari (edit)", buildDefaultEditTitle("Param Sundari (edit)"))
    }

    @Test
    fun `export format defaults to FLAC for flac sources and M4A 320 otherwise`() {
        assertEquals(AudioExportFormat.FLAC_LOSSLESS, AudioExportFormat.defaultForMimeOrPath("audio/flac", "song.flac"))
        assertEquals(AudioExportFormat.FLAC_LOSSLESS, AudioExportFormat.defaultForMimeOrPath(null, "/music/track.FLAC"))
        assertEquals(AudioExportFormat.M4A_320, AudioExportFormat.defaultForMimeOrPath("audio/mpeg", "song.mp3"))
    }

    @Test
    fun `StereoWavIo round-trips stereo channels and trims or cuts out with accurate duration`() {
        val sampleRate = 10_000
        val frames = 10_000 // 1.0 second
        val left = FloatArray(frames) { 0.4f }
        val right = FloatArray(frames) { -0.25f }
        val srcWav = tempDir.resolve("src.wav").toFile()
        StereoWavIo.writeAllChannels(srcWav, sampleRate, arrayOf(left, right))

        val header = StereoWavIo.readHeader(srcWav)!!
        assertEquals(2, header.channels)
        assertEquals(sampleRate, header.sampleRate)
        assertEquals(1_000L, header.durationMs)

        // Trim [200ms, 700ms) -> ~500ms
        val trimmed = tempDir.resolve("trim.wav").toFile()
        val trimInfo = StereoWavIo.sliceToStereoWav(srcWav, trimmed, 200L, 700L, AudioEditorMode.TRIM)
        assertEquals(2, trimInfo.channels)
        assertEquals(500L, trimInfo.durationMs)

        // Cut out [200ms, 700ms) -> ~500ms remaining
        val cutOut = tempDir.resolve("cut.wav").toFile()
        val cutInfo = StereoWavIo.sliceToStereoWav(srcWav, cutOut, 200L, 700L, AudioEditorMode.CUT_OUT)
        assertEquals(2, cutInfo.channels)
        assertEquals(500L, cutInfo.durationMs)

        val (_, ch) = StereoWavIo.readAllChannels(trimmed)
        // Left & right channels remain independent (stereo preserved)
        assertTrue(ch[0][2500] > 0.35f)
        assertTrue(ch[1][2500] < -0.2f)
        // Fade-in starts near 0 at seam
        assertTrue(abs(ch[0][0]) < 0.02f)
    }

    @Test
    fun `AudioEffectsEngine normalizes, amplifies, fades, and keeps stereo independence`() {
        val hz = 8_000
        val frames = 4_000
        val left = FloatArray(frames) { 0.2f }
        val right = FloatArray(frames) { -0.1f }
        val channels = arrayOf(left, right)

        AudioEffectsEngine.applyToChannelsInPlace(
            channels = channels,
            sampleRate = hz,
            config = AudioEffectsConfig(normalize = true, fadeSeconds = 0.1f),
            noiseProfile = null,
        )

        // Fade-in/out zeroes edges; peak hits ~0.891 (-1 dBFS) while preserving L/R polarity.
        assertEquals(0f, channels[0][0], 0.01f)
        assertEquals(0f, channels[1][frames - 1], 0.01f)
        assertTrue(channels[0][frames / 2] > 0.85f)
        assertTrue(channels[1][frames / 2] < -0.4f)
    }

    @Test
    fun `timestamp and size formatters produce expected display strings`() {
        assertEquals("0:45.74", formatEditorTimestamp(45_740L))
        assertEquals("3:20.22", formatEditorTimestamp(200_220L))
        assertEquals("0:29", formatCompactDuration(29_000L))
        assertEquals("1.15 MB", formatFileSizeMb((1.15 * 1_048_576).toLong()))
    }
}
