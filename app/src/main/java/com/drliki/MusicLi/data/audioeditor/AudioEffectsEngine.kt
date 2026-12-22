package com.drliki.MusicLi.data.audioeditor

import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Stereo-safe port of Cera's `Effects.kt` (`GPL-3.0`, https://github.com/ilka-ctrl/cera).
 * All stateful filters and spectral processors run independently per channel so stereo
 * music tracks retain full imaging instead of collapsing to mono.
 */
object AudioEffectsEngine {

    class Biquad private constructor(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double,
    ) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun process(x: Float): Float {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y.toFloat()
        }

        fun processInPlace(buf: FloatArray) {
            for (i in buf.indices) buf[i] = process(buf[i])
        }

        companion object {
            private fun create(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
                Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

            fun highPass(hz: Int, freq: Double, q: Double = 0.7071): Biquad {
                val w = 2 * PI * freq / hz
                val alpha = sin(w) / (2 * q)
                val c = cos(w)
                return create((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            }

            fun lowPass(hz: Int, freq: Double, q: Double = 0.7071): Biquad {
                val w = 2 * PI * freq / hz
                val alpha = sin(w) / (2 * q)
                val c = cos(w)
                return create((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            }

            fun peak(hz: Int, freq: Double, db: Double, q: Double): Biquad {
                val a = 10.0.pow(db / 40.0)
                val w = 2 * PI * freq / hz
                val alpha = sin(w) / (2 * q)
                val c = cos(w)
                return create(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
            }

            fun highShelf(hz: Int, freq: Double, db: Double): Biquad {
                val a = 10.0.pow(db / 40.0)
                val w = 2 * PI * freq / hz
                val c = cos(w)
                val alpha = sin(w) / 2 * sqrt(2.0)
                val r = 2 * sqrt(a) * alpha
                return create(
                    a * ((a + 1) + (a - 1) * c + r),
                    -2 * a * ((a - 1) + (a + 1) * c),
                    a * ((a + 1) + (a - 1) * c - r),
                    (a + 1) - (a - 1) * c + r,
                    2 * ((a - 1) - (a + 1) * c),
                    (a + 1) - (a - 1) * c - r,
                )
            }
        }
    }

    class Fft(val n: Int) {
        private val bit = IntArray(n)
        private val cosT = DoubleArray(n / 2)
        private val sinT = DoubleArray(n / 2)

        init {
            var j = 0
            for (i in 0 until n) {
                bit[i] = j
                var m = n shr 1
                while (m >= 1 && (j and m) != 0) {
                    j = j xor m
                    m = m shr 1
                }
                j = j or m
            }
            for (i in 0 until n / 2) {
                cosT[i] = cos(2 * PI * i / n)
                sinT[i] = -sin(2 * PI * i / n)
            }
        }

        fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean = false) {
            for (i in 0 until n) {
                val j = bit[i]
                if (j > i) {
                    var t = re[i]; re[i] = re[j]; re[j] = t
                    t = im[i]; im[i] = im[j]; im[j] = t
                }
            }
            var len = 2
            while (len <= n) {
                val half = len / 2
                val step = n / len
                var i = 0
                while (i < n) {
                    var k = 0
                    for (j in i until i + half) {
                        val c = cosT[k]
                        val s = if (inverse) -sinT[k] else sinT[k]
                        val l = j + half
                        val tr = re[l] * c - im[l] * s
                        val ti = re[l] * s + im[l] * c
                        re[l] = re[j] - tr
                        im[l] = im[j] - ti
                        re[j] += tr
                        im[j] += ti
                        k += step
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }

    fun fftSize(hz: Int): Int {
        var n = 256
        while (n < hz * 0.04) n *= 2
        return n
    }

    fun hannWindow(n: Int): DoubleArray = DoubleArray(n) { sqrt(0.5 - 0.5 * cos(2 * PI * it / n)) }

    /** Gently limits peaks above 0.90 to avoid harsh digital clipping. */
    fun softLimit(x: Float): Float {
        val a = abs(x)
        if (a <= 0.9f) return x
        val y = 0.9f + 0.1f * tanh((a - 0.9f) / 0.1f)
        return if (x < 0f) -y else y
    }

    /** Captures a noise profile averaged across channels from `[fromMs, toMs)` of [wavFile]. */
    fun captureNoiseProfile(wavFile: File, fromMs: Long, toMs: Long): NoiseProfileData? {
        val fmt = StereoWavIo.readHeader(wavFile) ?: return null
        val n = fftSize(fmt.sampleRate)
        val fft = Fft(n)
        val hann = hannWindow(n)
        val bin = n / 2 + 1
        val sum = DoubleArray(bin)
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        var frames = 0

        val startFrame = (fromMs.coerceAtLeast(0L) * fmt.sampleRate / 1_000L).coerceIn(0L, fmt.totalFrames)
        val endFrame = (toMs.coerceAtLeast(fromMs + 50L) * fmt.sampleRate / 1_000L).coerceIn(startFrame, fmt.totalFrames)
        val count = (endFrame - startFrame).toInt()
        if (count < n) return null

        val interleaved = FloatArray(count * fmt.channels)
        StereoWavReader(wavFile, fmt).use { r ->
            r.seekFrame(startFrame)
            r.readFrames(interleaved, count)
        }
        val step = n / 2
        var p = 0
        while (p + n <= count) {
            for (i in 0 until n) {
                var mono = 0.0
                val base = (p + i) * fmt.channels
                for (c in 0 until fmt.channels) mono += interleaved[base + c]
                re[i] = (mono / fmt.channels) * hann[i]
                im[i] = 0.0
            }
            fft.transform(re, im)
            for (k in 0 until bin) sum[k] += sqrt(re[k] * re[k] + im[k] * im[k])
            frames++
            p += step
        }
        if (frames == 0) return null
        return NoiseProfileData(
            sampleRate = fmt.sampleRate,
            fftSize = n,
            magnitudes = FloatArray(bin) { (sum[it] / frames).toFloat() },
        )
    }

    /** Applies all active effects in [config] to [inWav], writing stereo output to [outWav]. */
    fun applyEffects(
        inWav: File,
        outWav: File,
        config: AudioEffectsConfig,
        noiseProfile: NoiseProfileData?,
        cancelled: () -> Boolean = { false },
        onProgress: (Int) -> Unit = {},
    ) {
        if (config.activeCount == 0) {
            inWav.copyTo(outWav, overwrite = true)
            onProgress(100)
            return
        }
        val (fmt, channels) = StereoWavIo.readAllChannels(inWav)
        val hz = fmt.sampleRate
        if (cancelled()) throw InterruptedException("Cancelled")
        onProgress(10)

        applyToChannelsInPlace(
            channels = channels,
            sampleRate = hz,
            config = config,
            noiseProfile = noiseProfile,
            cancelled = cancelled,
            onProgress = { pct -> onProgress(10 + pct * 80 / 100) },
        )

        StereoWavIo.writeAllChannels(outWav, hz, channels)
        onProgress(100)
    }

    internal fun applyToChannelsInPlace(
        channels: Array<FloatArray>,
        sampleRate: Int,
        config: AudioEffectsConfig,
        noiseProfile: NoiseProfileData?,
        cancelled: () -> Boolean = { false },
        onProgress: (Int) -> Unit = {},
    ) {
        val steps = config.activeCount.coerceAtLeast(1)
        var done = 0
        fun mark() {
            if (cancelled()) throw InterruptedException("Cancelled")
            done++
            onProgress((done * 100 / steps).coerceIn(0, 100))
        }

        if (config.highPass) {
            channels.forEach { applyHighPass(it, sampleRate) }
            mark()
        }
        if (config.voiceEq) {
            channels.forEach { applyVoiceEq(it, sampleRate) }
            mark()
        }
        if (config.deEss) {
            channels.forEach { applyDeEss(it, sampleRate) }
            mark()
        }
        if (config.noiseReductionDb >= 1f && noiseProfile != null) {
            channels.forEach { applyNoiseReduction(it, sampleRate, noiseProfile, config.noiseReductionDb) }
            mark()
        }
        if (config.dereverb) {
            channels.forEach { applyDereverb(it, sampleRate) }
            mark()
        }
        if (config.level) {
            channels.forEach { applyLevel(it, sampleRate) }
            mark()
        }
        if (config.compressor) {
            applyStereoCompressor(channels, sampleRate)
            mark()
        }
        if (abs(config.amplifyDb) >= 0.25f) {
            val g = 10f.pow(config.amplifyDb / 20f)
            channels.forEach { ch ->
                for (i in ch.indices) ch[i] = softLimit(ch[i] * g)
            }
            mark()
        }
        if (config.normalize) {
            applyStereoNormalize(channels)
            mark()
        }
        if (config.fadeSeconds >= 0.1f) {
            applyFade(channels, sampleRate, config.fadeSeconds)
            mark()
        }
    }

    private fun applyHighPass(x: FloatArray, hz: Int) {
        val f1 = Biquad.highPass(hz, 90.0)
        val f2 = Biquad.highPass(hz, 90.0)
        for (i in x.indices) x[i] = f2.process(f1.process(x[i]))
    }

    private fun applyVoiceEq(x: FloatArray, hz: Int) {
        val filters = listOfNotNull(
            Biquad.highPass(hz, 80.0),
            Biquad.peak(hz, 250.0, -3.0, 0.9),
            Biquad.peak(hz, 3_000.0, 4.0, 0.9),
            if (hz >= 22_050) Biquad.highShelf(hz, 7_000.0, 2.0) else null,
        )
        filters.forEach { it.processInPlace(x) }
        for (i in x.indices) x[i] = softLimit(x[i])
    }

    private fun applyDeEss(x: FloatArray, hz: Int) {
        val n = x.size
        val highs = FloatArray(n)
        val lows = FloatArray(n)
        val h1 = Biquad.highPass(hz, 4_500.0)
        val h2 = Biquad.highPass(hz, 4_500.0)
        val l1 = Biquad.lowPass(hz, 4_500.0)
        val l2 = Biquad.lowPass(hz, 4_500.0)
        for (i in 0 until n) {
            highs[i] = h2.process(h1.process(x[i]))
            lows[i] = l2.process(l1.process(x[i]))
        }
        val fastUp = exp(-1.0 / (0.001 * hz))
        val slowDown = exp(-1.0 / (0.060 * hz))
        val gainDown = exp(-1.0 / (0.002 * hz))
        val gainUp = exp(-1.0 / (0.040 * hz))
        val share = 0.10
        val minimum = 0.25
        var envHigh = 1e-9
        var envAll = 1e-9
        var g = 1.0
        for (i in 0 until n) {
            val h2v = (highs[i] * highs[i]).toDouble()
            val a2v = (x[i] * x[i]).toDouble()
            envHigh = (if (h2v > envHigh) fastUp else slowDown).let { c -> c * envHigh + (1 - c) * h2v }
            envAll = (if (a2v > envAll) fastUp else slowDown).let { c -> c * envAll + (1 - c) * a2v }
            val ratio = envHigh / (envAll + 1e-12)
            val target = if (envHigh > 1e-5 && ratio > share) (share / ratio).coerceAtLeast(minimum) else 1.0
            val c = if (target < g) gainDown else gainUp
            g = c * g + (1 - c) * target
            x[i] = softLimit((lows[i] + g * highs[i]).toFloat())
        }
    }

    private fun applyLevel(x: FloatArray, hz: Int) {
        if (x.isEmpty()) return
        val frame = max(1, hz / 20)
        val m = (x.size + frame - 1) / frame
        val db = DoubleArray(m)
        for (k in 0 until m) {
            val start = k * frame
            val end = min(x.size, start + frame)
            var s = 0.0
            for (i in start until end) s += x[i] * x[i]
            db[k] = 10 * log10(s / (end - start) + 1e-12)
        }
        val target = -23.0
        val silence = -50.0
        val radius = 10
        val gainDb = DoubleArray(m)
        var last = 0.0
        for (k in 0 until m) {
            var sum = 0.0
            var cnt = 0
            for (j in max(0, k - radius)..min(m - 1, k + radius)) {
                if (db[j] > silence) { sum += db[j]; cnt++ }
            }
            last = if (cnt >= 4) (target - sum / cnt).coerceIn(-10.0, 15.0) else last
            gainDb[k] = last
        }
        val maxStep = 10.0 / 20.0
        for (k in 1 until m) gainDb[k] = gainDb[k].coerceIn(gainDb[k - 1] - maxStep, gainDb[k - 1] + maxStep)
        for (k in m - 2 downTo 0) gainDb[k] = gainDb[k].coerceIn(gainDb[k + 1] - maxStep, gainDb[k + 1] + maxStep)
        for (i in x.indices) {
            val pos = i.toDouble() / frame - 0.5
            val k0 = pos.toInt().coerceIn(0, m - 1)
            val k1 = (k0 + 1).coerceAtMost(m - 1)
            val f = (pos - k0).coerceIn(0.0, 1.0)
            val gdb = gainDb[k0] * (1 - f) + gainDb[k1] * f
            x[i] = softLimit((x[i] * 10.0.pow(gdb / 20.0)).toFloat())
        }
    }

    private fun applyStereoNormalize(channels: Array<FloatArray>) {
        var peak = 0f
        channels.forEach { ch ->
            for (sample in ch) peak = max(peak, abs(sample))
        }
        val g = if (peak > 1e-4f) 0.891f / peak else 1f
        channels.forEach { ch ->
            for (i in ch.indices) ch[i] = softLimit(ch[i] * g)
        }
    }

    private fun applyStereoCompressor(channels: Array<FloatArray>, hz: Int) {
        val frames = channels.firstOrNull()?.size ?: return
        if (frames == 0) return
        val hist = IntArray(120)
        val chunk = max(1, hz / 20)
        var pos = 0
        while (pos < frames) {
            val end = min(frames, pos + chunk)
            var s = 0.0
            for (i in pos until end) {
                var framePow = 0.0
                for (ch in channels) framePow += ch[i] * ch[i]
                s += framePow / channels.size
            }
            val db = 10 * log10(s / (end - pos) + 1e-12)
            hist[(db + 120).toInt().coerceIn(0, 119)]++
            pos = end
        }
        val total = hist.sum()
        var cum = 0
        var refDb = -20.0
        for (i in hist.indices) {
            cum += hist[i]
            if (cum >= total * 0.9) {
                refDb = i - 120.0
                break
            }
        }
        val threshold = refDb - 12.0
        val ratio = 3.0
        val knee = 6.0
        val slope = 1.0 - 1.0 / ratio
        val attack = exp(-1.0 / (0.005 * hz))
        val release = exp(-1.0 / (0.150 * hz))
        var envelope = 1e-6
        var gain = 1.0
        var peak = 0f
        for (i in 0 until frames) {
            var x2 = 0.0
            for (ch in channels) x2 = max(x2, (ch[i] * ch[i]).toDouble())
            val rising = x2 > envelope
            val c = if (rising) attack else release
            envelope = c * envelope + (1 - c) * x2
            if (rising || i and 7 == 0) {
                val above = 10 * log10(envelope + 1e-12) - threshold
                val reduction = when {
                    above <= -knee / 2 -> 0.0
                    above >= knee / 2 -> above * slope
                    else -> slope * (above + knee / 2).pow(2) / (2 * knee)
                }
                gain = 10.0.pow(-reduction / 20.0)
            }
            for (ch in channels) {
                val y = (ch[i] * gain).toFloat()
                ch[i] = y
                peak = max(peak, abs(y))
            }
        }
        val makeup = if (peak > 1e-4f) 0.891f / peak else 1f
        channels.forEach { ch ->
            for (i in ch.indices) ch[i] = softLimit(ch[i] * makeup)
        }
    }

    private fun applyNoiseReduction(x: FloatArray, hz: Int, profile: NoiseProfileData, reductionDb: Float) {
        val n = fftSize(hz)
        val step = n / 2
        val fft = Fft(n)
        val hann = hannWindow(n)
        val bin = n / 2 + 1
        val noise = DoubleArray(bin) {
            profile.amountAtFrequency(it.toDouble() * hz / n) * (n.toDouble() / profile.fftSize)
        }
        val floor = 10.0.pow(-reductionDb / 20.0)
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        val g = DoubleArray(bin)
        val memory = DoubleArray(bin) { 1.0 }
        val y = DoubleArray(x.size + 2 * n)
        var p = -step
        while (p < x.size) {
            for (i in 0 until n) {
                val t = p + i
                re[i] = if (t in x.indices) x[t] * hann[i] else 0.0
                im[i] = 0.0
            }
            fft.transform(re, im)
            for (k in 0 until bin) {
                val mag = sqrt(re[k] * re[k] + im[k] * im[k]) + 1e-12
                g[k] = max(max(1.0 - 2.0 * noise[k] / mag, floor), memory[k] * 0.55)
            }
            for (k in 0 until bin) {
                memory[k] = (g[max(0, k - 1)] + 2 * g[k] + g[min(bin - 1, k + 1)]) / 4.0
            }
            for (k in 0 until bin) {
                re[k] *= memory[k]
                im[k] *= memory[k]
                if (k in 1 until n / 2) {
                    re[n - k] = re[k]
                    im[n - k] = -im[k]
                }
            }
            fft.transform(re, im, inverse = true)
            for (i in 0 until n) y[p + step + i] += re[i] / n * hann[i]
            p += step
        }
        for (t in x.indices) x[t] = softLimit(y[t + step].toFloat())
    }

    private fun applyDereverb(x: FloatArray, hz: Int) {
        val n = fftSize(hz)
        val step = n / 2
        val fft = Fft(n)
        val hann = hannWindow(n)
        val bin = n / 2 + 1
        val delay = max(1, (0.080 * hz / step).toInt())
        val past = Array(delay + 1) { DoubleArray(bin) }
        val decay = exp(-2 * (3 * ln(10.0) / 0.8) * (delay * step.toDouble() / hz))
        val floor = 0.2
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        val g = DoubleArray(bin)
        val memory = DoubleArray(bin) { 1.0 }
        val y = DoubleArray(x.size + 2 * n)
        var frameIdx = 0
        var p = -step
        while (p < x.size) {
            for (i in 0 until n) {
                val t = p + i
                re[i] = if (t in x.indices) x[t] * hann[i] else 0.0
                im[i] = 0.0
            }
            fft.transform(re, im)
            val older = past[frameIdx % past.size]
            val now = past[(frameIdx + delay) % past.size]
            for (k in 0 until bin) {
                val power = re[k] * re[k] + im[k] * im[k] + 1e-12
                val late = 0.8 * decay * older[k]
                g[k] = max(max(1.0 - late / power, floor), memory[k] * 0.6)
                now[k] = power
            }
            for (k in 0 until bin) {
                memory[k] = (g[max(0, k - 1)] + 2 * g[k] + g[min(bin - 1, k + 1)]) / 4.0
            }
            for (k in 0 until bin) {
                re[k] *= memory[k]
                im[k] *= memory[k]
                if (k in 1 until n / 2) {
                    re[n - k] = re[k]
                    im[n - k] = -im[k]
                }
            }
            fft.transform(re, im, inverse = true)
            for (i in 0 until n) y[p + step + i] += re[i] / n * hann[i]
            p += step
            frameIdx++
        }
        for (t in x.indices) x[t] = softLimit(y[t + step].toFloat())
    }

    private fun applyFade(channels: Array<FloatArray>, hz: Int, seconds: Float) {
        val total = channels.firstOrNull()?.size ?: return
        val len = min((seconds * hz).toInt(), total / 2).coerceAtLeast(1)
        for (t in 0 until len) {
            val g = (0.5 - 0.5 * cos(PI * t / len)).toFloat()
            for (ch in channels) {
                ch[t] *= g
                ch[total - 1 - t] *= g
            }
        }
    }
}
