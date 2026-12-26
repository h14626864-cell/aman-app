package com.example

import com.example.ml.PyvoConfig
import com.example.ml.PyvoLiveScorer
import com.example.ml.PyvoPreprocess
import com.example.ml.PyvoSpeechGate
import com.example.ml.PyvoVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * Checks the pyvo 1.7 preprocessing contract and the live sliding-window rule on the JVM, with no
 * device and no ONNX Runtime involved.
 *
 * The golden log-mel numbers come from scripts/pyvo_verify.py (an independent numpy implementation
 * that reproduces the model card's own reference harness), so a change that breaks the contract
 * fails here.
 */
class PyvoPipelineUnitTest {

    /** Deterministic signal used for the golden values; same formula as scripts/pyvo_verify.py. */
    private fun testSignal(samples: Int = PyvoPreprocess.WINDOW_SAMPLES): FloatArray {
        val out = FloatArray(samples)
        for (i in 0 until samples) {
            val t = i.toDouble() / PyvoPreprocess.SAMPLE_RATE
            out[i] = (0.12 * sin(2 * PI * 220.0 * t) + 0.05 * sin(2 * PI * 1330.0 * t)).toFloat()
        }
        return out
    }

    /** Speech-like bursts: harmonic carrier gated by alternating loud/quiet segments. */
    private fun burstSignal(samples: Int): ShortArray {
        val out = ShortArray(samples)
        for (i in 0 until samples) {
            val t = i.toDouble() / PyvoPreprocess.SAMPLE_RATE
            var carrier = 0.0
            val amps = doubleArrayOf(1.0, 0.6, 0.4, 0.25, 0.15)
            for ((k, amp) in amps.withIndex()) {
                carrier += amp * sin(2 * PI * 200.0 * (k + 1) * t)
            }
            val loud = ((t / 0.25).toInt() % 2) == 0
            val env = if (loud) 0.25 else 0.02
            out[i] = (carrier * env * 32768.0).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    @Test
    fun `log-mel of one window is 64 by 404 with mel bins before time`() {
        val mel = PyvoPreprocess.logMel(testSignal())
        assertEquals(PyvoPreprocess.TENSOR_ELEMENTS, mel.size)
        assertEquals(64 * 404, mel.size)
        assertTrue(mel.all { it.isFinite() })
    }

    @Test
    fun `log-mel matches the reference implementation`() {
        // Goldens printed by: python3 scripts/pyvo_verify.py --goldens
        val mel = PyvoPreprocess.logMel(testSignal())
        val row0 = floatArrayOf(2.176903f, -0.168105f, -11.093864f, -11.112271f, -10.675776f)
        val row32 = floatArrayOf(-1.393979f, -3.745611f, -12.964928f, -12.952104f, -12.959523f)
        for (i in 0 until 5) {
            assertEquals("row0 frame $i", row0[i], mel[i], 2e-3f)
            assertEquals("row32 frame $i", row32[i], mel[32 * PyvoPreprocess.MEL_FRAMES + i], 2e-3f)
        }
        assertEquals(-9.93353f, mel[63 * PyvoPreprocess.MEL_FRAMES + 403], 2e-3f)
    }

    @Test
    fun `resample is linear with the documented length and endpoints`() {
        val input = FloatArray(8000) { i -> i / 8000.0f }
        val out = PyvoPreprocess.resampleLinear(input, 8000, 16000)
        assertEquals(16000, out.size)
        assertEquals(input.first(), out.first(), 1e-6f)
        assertEquals(input.last(), out.last(), 1e-6f)
        // A linear ramp resampled linearly stays a ramp.
        assertEquals(0.5f, out[8000], 2e-3f)
        // 44.1 kHz telephony-ish input: length is round(n * 16000 / rate).
        assertEquals(16000, PyvoPreprocess.resampleLinear(FloatArray(44100) { 0.1f }, 44100, 16000).size)
    }

    @Test
    fun `short audio is reflect-padded on the right without repeating the edge sample`() {
        val input = floatArrayOf(1f, 2f, 3f, 4f)
        val padded = PyvoPreprocess.reflectPadRight(input, 8)
        assertEquals(8, padded.size)
        // numpy reflect: 1 2 3 4 | 3 2 1 2
        assertEquals(listOf(1f, 2f, 3f, 4f, 3f, 2f, 1f, 2f), padded.toList())
    }

    @Test
    fun `three windows are start middle end for long clips and one for short clips`() {
        assertEquals(listOf(0), PyvoPreprocess.windowStarts(64600).toList())
        val starts = PyvoPreprocess.windowStarts(64600 * 2)
        assertEquals(3, starts.size)
        assertEquals(0, starts[0])
        assertEquals(64600 / 2, starts[1])
        assertEquals(64600, starts[2])
    }

    @Test
    fun `verdict uses both boundaries and leaves the middle undecided`() {
        assertEquals(PyvoVerdict.SYNTHETIC, PyvoConfig.verdictFor(0.9138f))
        assertEquals(PyvoVerdict.SYNTHETIC, PyvoConfig.verdictFor(0.99f))
        assertEquals(PyvoVerdict.INCONCLUSIVE, PyvoConfig.verdictFor(0.9137f))
        assertEquals(PyvoVerdict.INCONCLUSIVE, PyvoConfig.verdictFor(0.85f))
        assertEquals(PyvoVerdict.INCONCLUSIVE, PyvoConfig.verdictFor(0.7001f))
        assertEquals(PyvoVerdict.HUMAN, PyvoConfig.verdictFor(0.700f))
        assertEquals(PyvoVerdict.HUMAN, PyvoConfig.verdictFor(0.01f))
        assertEquals(PyvoVerdict.NO_VERDICT, PyvoConfig.verdictFor(null))
    }

    @Test
    fun `speech gate rejects silence and noise but accepts speech-like bursts`() {
        val silence = PyvoSpeechGate.measure(FloatArray(64600))
        assertFalse("silence must not be scored", PyvoSpeechGate.passes(silence))

        val noise = FloatArray(64600) { i -> ((i * 1103515245 + 12345) and 0x7FFF) / 32768.0f - 0.5f }
        val noiseMeasure = PyvoSpeechGate.measure(noise)
        assertFalse("white noise must not be scored", PyvoSpeechGate.passes(noiseMeasure))

        val bursts = PyvoPreprocess.pcm16ToFloat(burstSignal(64600))
        val burstMeasure = PyvoSpeechGate.measure(bursts)
        assertTrue("speech-like bursts should pass", PyvoSpeechGate.passes(burstMeasure))
        assertTrue(burstMeasure.activeSpeechSec >= PyvoSpeechGate.MIN_ACTIVE_SEC)
        assertTrue(burstMeasure.flatness <= PyvoSpeechGate.MAX_FLATNESS)
    }

    @Test
    fun `live scorer waits for a full window then scores on a one second hop`() {
        val scorer = PyvoLiveScorer({ 0.95f }, hopSamples = 16000)
        // 3 s: not a full window yet, so no verdict at all.
        var update = scorer.feed(burstSignal(16000 * 3))
        assertEquals(0, update.windowsScored)
        assertEquals(PyvoVerdict.NO_VERDICT, update.verdict)

        // 4.04 s: exactly one window.
        update = scorer.feed(burstSignal(16000 * 1 + 600))
        assertEquals(1, update.windowsScored)

        // +2 s -> two more windows (1 s hop).
        update = scorer.feed(burstSignal(16000 * 2))
        assertEquals(3, update.windowsScored)
        assertEquals(PyvoVerdict.SYNTHETIC, update.verdict)
        assertTrue(update.alarm)
    }

    @Test
    fun `alarm needs three of the last five windows over the boundary`() {
        var high = true
        val scorer = PyvoLiveScorer({ if (high) 0.95f else 0.10f }, hopSamples = 16000)
        // Fill one window, then one window per second of audio.
        scorer.feed(burstSignal(PyvoPreprocess.WINDOW_SAMPLES))
        var update = scorer.feed(burstSignal(16000))
        assertEquals(2, update.windowsScored)
        assertFalse("two windows is not enough", update.alarm)

        update = scorer.feed(burstSignal(16000))
        assertEquals(3, update.windowsScored)
        assertTrue("three of five over 0.9138 must alarm", update.alarm)

        // Two clean windows in a row leave 3 of the last 5 still over the boundary.
        high = false
        update = scorer.feed(burstSignal(16000))
        assertTrue(update.alarm)
        update = scorer.feed(burstSignal(16000))
        assertTrue(update.alarm)

        // A third clean window pushes the high ones out of the window.
        update = scorer.feed(burstSignal(16000))
        assertFalse("alarm must clear once the high windows age out", update.alarm)
    }

    @Test
    fun `gated windows are not counted and do not move the average`() {
        var calls = 0
        val scorer = PyvoLiveScorer({ calls++; 0.95f })
        // Silence: gate rejects every window, so the model is never asked.
        val update = scorer.feed(ShortArray(16000 * 8))
        assertEquals(0, update.windowsScored)
        assertEquals(0, calls)
        assertNull(update.lastProbability)
        assertEquals(PyvoVerdict.NO_VERDICT, update.verdict)
        assertFalse(update.alarm)
    }

    @Test
    fun `stereo input is averaged to mono`() {
        val interleaved = floatArrayOf(1f, -1f, 0.5f, -0.5f)
        val mono = PyvoPreprocess.averageToMono(interleaved, 2)
        assertEquals(2, mono.size)
        assertEquals(0f, mono[0], 1e-6f)
        assertEquals(0f, mono[1], 1e-6f)
    }

    @Test
    fun `quality gate rejects short clips`() {
        val result = PyvoConfig.evaluateQualityGate(ShortArray(1000))
        assertFalse(result.isUsable)
        assertNotNull(result.rejectReason)
    }
}
