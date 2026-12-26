package com.example.ml

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Preprocessing for the Pyvo 1.7 synthetic-speech model (pyvo17_fp16.onnx / pyvo17.onnx).
 *
 * Follows the model's documented contract (PREPROCESSING.md on the model card) exactly:
 *  - float32 PCM, channels averaged to mono, linear resample to 16,000 Hz
 *  - one window is 64,600 samples (4.0375 s); shorter audio is reflect-padded on the right
 *  - log-mel: power mel energy, 512-point PERIODIC Hann, hop 160, centred STFT with reflection
 *    padding, 64 HTK mel bins from 20 Hz to 7,600 Hz, no mel normalisation,
 *    natural log(mel + 1e-6)
 *  - one window produces a float32 [1, 1, 64, 404] tensor with mel bins before time
 *
 * Per-clip mean/std normalisation happens INSIDE the ONNX graph, so it is deliberately absent
 * here: normalising a second time would feed the model a different distribution than the one it
 * was trained and validated on.
 *
 * This file is pure Kotlin (no Android imports) so it can be checked by JVM unit tests.
 */
object PyvoPreprocess {

    const val SAMPLE_RATE = 16000
    const val WINDOW_SAMPLES = 64600
    const val N_FFT = 512
    const val HOP_LENGTH = 160
    const val N_MELS = 64
    const val F_MIN = 20.0
    const val F_MAX = 7600.0
    const val MEL_FRAMES = 404
    const val TENSOR_ELEMENTS = N_MELS * MEL_FRAMES // 25,856
    const val LOG_EPS = 1e-6
    const val N_WINDOWS_PER_CLIP = 3

    private const val BINS = N_FFT / 2 + 1 // 257
    private const val PAD = N_FFT / 2        // 256, centred STFT

    /** Periodic Hann window, i.e. torch.hann_window(512, periodic=True) / scipy fftbins=True. */
    private val periodicHann = DoubleArray(N_FFT) { i ->
        0.5 - 0.5 * cos(2.0 * PI * i / N_FFT)
    }

    /** HTK mel scale, as used by torchaudio's MelSpectrogram default (mel_scale="htk"). */
    private fun hzToMel(hz: Double): Double = 2595.0 * kotlin.math.log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    /**
     * Triangular mel filters over the linear frequency grid, HTK mel points, no area
     * normalisation (torchaudio melscale_fbanks(..., norm=None)). Shape [bins][n_mels].
     */
    /**
     * Triangular mel filters, built exactly like torchaudio's melscale_fbanks(..., norm=None):
     * HTK mel points linearly spaced between 20 Hz and 7,600 Hz, triangles over the linear
     * frequency grid of the 257 STFT bins, no area normalisation. Shape [64][257].
     */
    internal val melWeights: Array<DoubleArray> by lazy {
        val allFreqs = DoubleArray(BINS) { i -> (SAMPLE_RATE / 2.0) * i / (BINS - 1) }
        val melLow = hzToMel(F_MIN)
        val melHigh = hzToMel(F_MAX)
        val fPts = DoubleArray(N_MELS + 2) { i ->
            melToHz(melLow + (melHigh - melLow) * i / (N_MELS + 1))
        }
        val fDiff = DoubleArray(N_MELS + 1) { i -> fPts[i + 1] - fPts[i] }
        Array(N_MELS) { m ->
            DoubleArray(BINS) { b ->
                // Same triangles as torchaudio's melscale_fbanks: the falling edge starts at
                // f_pts[m] and the rising edge ends at f_pts[m + 2].
                val down = (allFreqs[b] - fPts[m]) / fDiff[m]
                val up = (fPts[m + 2] - allFreqs[b]) / fDiff[m + 1]
                min(down, up).coerceAtLeast(0.0)
            }
        }
    }

    /** Decodes 16-bit PCM into float32 in [-1, 1). */
    fun pcm16ToFloat(pcm: ShortArray): FloatArray {
        val out = FloatArray(pcm.size)
        for (i in pcm.indices) out[i] = pcm[i] / 32768.0f
        return out
    }

    /** Averages interleaved channels down to mono. */
    fun averageToMono(interleaved: FloatArray, channels: Int): FloatArray {
        if (channels <= 1) return interleaved
        val frames = interleaved.size / channels
        val out = FloatArray(frames)
        for (i in 0 until frames) {
            var sum = 0.0
            for (c in 0 until channels) sum += interleaved[i * channels + c]
            out[i] = (sum / channels).toFloat()
        }
        return out
    }

    /**
     * Linear resampling, endpoints included: output length is round(n * toRate / fromRate) and
     * sample i sits at position i * (n - 1) / (m - 1), matching the reference harness
     * (np.interp(np.linspace(0, n - 1, m), np.arange(n), a)).
     */
    fun resampleLinear(input: FloatArray, fromRate: Int, toRate: Int = SAMPLE_RATE): FloatArray {
        if (fromRate == toRate || input.isEmpty()) return input
        val n = input.size
        val m = (n.toDouble() * toRate / fromRate).roundToInt().coerceAtLeast(1)
        if (n == 1) return FloatArray(m) { input[0] }
        val out = FloatArray(m)
        val step = (n - 1).toDouble() / (m - 1).coerceAtLeast(1)
        for (i in 0 until m) {
            val pos = i * step
            val i0 = pos.toInt()
            if (i0 >= n - 1) {
                out[i] = input[n - 1]
            } else {
                val frac = pos - i0
                out[i] = (input[i0] * (1.0 - frac) + input[i0 + 1] * frac).toFloat()
            }
        }
        return out
    }

    /**
     * Reflect-pads on the right to [size] samples (numpy mode="reflect": the edge sample is not
     * repeated). Longer input is truncated to the first [size] samples.
     */
    fun reflectPadRight(input: FloatArray, size: Int = WINDOW_SAMPLES): FloatArray {
        val n = input.size
        if (n >= size) return input.copyOf(size)
        val out = FloatArray(size)
        System.arraycopy(input, 0, out, 0, n)
        if (n == 1) {
            for (i in n until size) out[i] = input[0]
            return out
        }
        val period = 2 * (n - 1)
        for (j in n until size) {
            val m = j % period
            out[j] = if (m < n) input[m] else input[period - m]
        }
        return out
    }

    /**
     * Start offsets of the windows scored for a clip: three evenly spaced windows
     * (start / middle / end) for anything longer than one window, a single window otherwise.
     */
    fun windowStarts(totalSamples: Int, windowSamples: Int = WINDOW_SAMPLES, count: Int = N_WINDOWS_PER_CLIP): IntArray {
        if (totalSamples <= windowSamples) return intArrayOf(0)
        val last = totalSamples - windowSamples
        val k = count.coerceAtLeast(1)
        return IntArray(k) { i -> (last.toDouble() * i / (k - 1)).toInt() }
    }

    /** Cuts (or reflect-pads) one window out of a longer waveform. */
    fun windowAt(samples: FloatArray, start: Int, windowSamples: Int = WINDOW_SAMPLES): FloatArray {
        if (samples.size <= windowSamples) return reflectPadRight(samples, windowSamples)
        val from = start.coerceIn(0, samples.size - windowSamples)
        return samples.copyOfRange(from, from + windowSamples)
    }

    /**
     * Log-mel of one 64,600-sample window: float32 [64][404], row-major, mel bins before time.
     * No normalisation is applied (the ONNX graph owns it).
     */
    fun logMel(window: FloatArray): FloatArray {
        require(window.size == WINDOW_SAMPLES) {
            "Pyvo window must be $WINDOW_SAMPLES samples, got ${window.size}"
        }
        val padded = DoubleArray(window.size + 2 * PAD)
        for (i in 0 until PAD) {
            // reflection padding, numpy mode="reflect"
            padded[PAD - 1 - i] = window[i + 1].toDouble()
            val tailIndex = window.size - 2 - i
            padded[PAD + window.size + i] = window[tailIndex.coerceAtLeast(0)].toDouble()
        }
        for (i in window.indices) padded[PAD + i] = window[i].toDouble()

        val out = FloatArray(N_MELS * MEL_FRAMES)
        val re = DoubleArray(N_FFT)
        val im = DoubleArray(N_FFT)
        val power = DoubleArray(BINS)
        for (frame in 0 until MEL_FRAMES) {
            val offset = frame * HOP_LENGTH
            for (i in 0 until N_FFT) {
                re[i] = padded[offset + i] * periodicHann[i]
                im[i] = 0.0
            }
            fftInPlace(re, im)
            for (b in 0 until BINS) power[b] = re[b] * re[b] + im[b] * im[b]
            for (m in 0 until N_MELS) {
                val weights = melWeights[m]
                var acc = 0.0
                for (b in 0 until BINS) {
                    val w = weights[b]
                    if (w != 0.0) acc += power[b] * w
                }
                out[m * MEL_FRAMES + frame] = ln(acc + LOG_EPS).toFloat()
            }
        }
        return out
    }

    /** Radix-2 Cooley-Tukey FFT, in place, no scaling. [re] and [im] must be powers of two. */
    fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            val half = len shr 1
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                for (k in 0 until half) {
                    val uR = re[i + k]
                    val uI = im[i + k]
                    val vR = re[i + k + half] * wR - im[i + k + half] * wI
                    val vI = re[i + k + half] * wI + im[i + k + half] * wR
                    re[i + k] = uR + vR
                    im[i + k] = uI + vI
                    re[i + k + half] = uR - vR
                    im[i + k + half] = uI - vI
                    val nextR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextR
                }
                i += len
            }
            len = len shl 1
        }
    }
}

/**
 * Speech-presence gate that runs before the model (speech_gate.py on the model card).
 *
 * Why it exists: the model normalises each clip by its own standard deviation, so a silent or
 * near-silent window would be amplified into a full-scale pattern and scored with high
 * confidence. Silence and noise must therefore never reach the network.
 *
 * Ported exactly: 25 ms frames (400 samples), 10 ms hop, activity threshold
 * max(-50 dBFS, 3x the 10th-percentile frame RMS), spectral flatness over active frames only
 * (every third active frame, symmetric Hann), geometric mean over arithmetic mean.
 */
object PyvoSpeechGate {

    const val FRAME = 400
    const val HOP = 160
    const val ABS_FLOOR = 0.00316f // -50 dBFS
    const val MAX_FLATNESS = 0.45f
    const val MIN_ACTIVE_SEC = 1.0f

    private val symmetricHann = DoubleArray(FRAME) { i ->
        0.5 - 0.5 * cos(2.0 * PI * i / (FRAME - 1))
    }

    data class Measure(
        val activeSpeechSec: Float,
        val flatness: Float,
        val rms: Float
    )

    fun measure(samples: FloatArray): Measure {
        if (samples.isEmpty()) return Measure(0f, 1f, 0f)
        val frameCount = if (samples.size < FRAME) 1 else 1 + (samples.size - FRAME) / HOP
        val padded = if (samples.size < FRAME) FloatArray(FRAME) { if (it < samples.size) samples[it] else 0f } else samples

        val rms = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            var sum = 0.0
            val start = f * HOP
            for (i in 0 until FRAME) {
                val v = padded[start + i].toDouble()
                sum += v * v
            }
            rms[f] = sqrt(sum / FRAME + 1e-12).toFloat()
        }
        val noiseFloor = percentile(rms, 10.0)
        val threshold = maxOf(ABS_FLOOR, noiseFloor * 3f)

        var activeCount = 0
        val flatnessValues = ArrayList<Float>()
        val re = DoubleArray(FRAME)
        val magnitude = DoubleArray(FRAME / 2 + 1)
        for (f in 0 until frameCount) {
            if (rms[f] <= threshold) continue
            if (activeCount % 3 == 0) {
                val start = f * HOP
                for (i in 0 until FRAME) {
                    re[i] = padded[start + i] * symmetricHann[i]
                }
                // 25 ms frames are 400 samples, which is not a power of two, so the gate cannot use
                // the radix-2 FFT. A direct DFT of one 400-sample frame is cheap and matches
                // np.fft.rfft(f * win) exactly, which is what the reference gate computes.
                directRfftMagnitudes(re, magnitude)
                var logSum = 0.0
                var linSum = 0.0
                for (b in magnitude.indices) {
                    val mag = magnitude[b] + 1e-12
                    magnitude[b] = mag
                    logSum += ln(mag)
                    linSum += mag
                }
                val geo = exp(logSum / magnitude.size)
                val arith = linSum / magnitude.size
                flatnessValues.add((geo / arith).toFloat())
            }
            activeCount++
        }
        val flatness = if (flatnessValues.isEmpty()) 1f else flatnessValues.average().toFloat()
        val activeSec = activeCount * HOP.toFloat() / PyvoPreprocess.SAMPLE_RATE.toFloat()
        val clipRms = sqrt(samples.fold(0.0) { acc, v -> acc + v.toDouble() * v } / samples.size).toFloat()
        return Measure(activeSec, flatness, clipRms)
    }

    /**
     * Magnitudes of a real N-point DFT for arbitrary N (the gate's 400-sample frames):
     * magnitude[k] = |sum_n x[n] * exp(-2*pi*i*k*n/N)| for k = 0..N/2.
     */
    private fun directRfftMagnitudes(x: DoubleArray, out: DoubleArray) {
        val n = x.size
        val bins = out.size
        for (k in 0 until bins) {
            var re = 0.0
            var im = 0.0
            val step = -2.0 * PI * k / n
            for (t in 0 until n) {
                val angle = step * t
                re += x[t] * cos(angle)
                im += x[t] * sin(angle)
            }
            out[k] = sqrt(re * re + im * im)
        }
    }

    /** np.percentile(x, p) with linear interpolation between the two neighbouring samples. */
    fun percentile(values: FloatArray, p: Double): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.copyOf()
        sorted.sort()
        val pos = (sorted.size - 1) * (p / 100.0)
        val lower = pos.toInt()
        val upper = min(lower + 1, sorted.size - 1)
        val frac = pos - lower
        return (sorted[lower] * (1.0 - frac) + sorted[upper] * frac).toFloat()
    }

    /** True when the window carries enough speech and is speech-like enough to be scored. */
    fun passes(m: Measure, minActiveSec: Float = MIN_ACTIVE_SEC): Boolean =
        m.activeSpeechSec >= minActiveSec && m.flatness <= MAX_FLATNESS
}
