package com.example.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import java.io.File
import java.nio.FloatBuffer

/**
 * The three states the Pyvo 1.7 model can report, plus "no verdict" for the cases where the
 * speech gate refuses to score a window (silence, noise, less than a second of speech).
 */
enum class PyvoVerdict {
    SYNTHETIC,
    INCONCLUSIVE,
    HUMAN,
    NO_VERDICT;

    val isVerdict: Boolean get() = this != NO_VERDICT
}

/**
 * Pyvo 1.7 configuration: the model's documented contract, its two decision boundaries, and the
 * live-call alarm rule.
 *
 * The boundaries are the model author's measured operating points (thresholds.json on the model
 * card): 0.9138 is the 10th percentile of the spoof clips in the validation carve, 0.700 is the
 * 93rd percentile of the genuine clips. They are deliberately not tunable in the app: moving them
 * would move the model off the numbers it was validated at.
 */
object PyvoConfig {
    const val MODEL_ASSET_FP16 = "models/pyvo17_fp16.onnx"
    const val MODEL_ASSET_FP32 = "models/pyvo17.onnx"
    const val MODEL_ASSET_FP32_DATA = "models/pyvo17.onnx.data"

    const val INPUT_TENSOR_NAME = "logmel"
    const val OUTPUT_TENSOR_NAME = "fake_prob"

    const val TAU_HI = 0.9138f // at or above -> synthetic
    const val TAU_LO = 0.700f  // at or below -> human

    const val SAMPLE_RATE = PyvoPreprocess.SAMPLE_RATE
    const val WINDOW_SAMPLES = PyvoPreprocess.WINDOW_SAMPLES

    /** Live scoring: score the last 64,600 samples on a 1 s hop. */
    const val LIVE_HOP_SAMPLES = WINDOW_SAMPLES // back-to-back 4 s windows, no overlap
    /** Alarm needs 3 of the last 5 scored windows over TAU_HI, so one noisy window cannot fire it. */
    const val ALARM_WINDOW_COUNT = 5
    const val ALARM_MIN_OVER = 3

    /** Raw-audio sanity checks used by Test Lab and the live pipeline (not model thresholds). */
    const val MIN_USABLE_SAMPLES = 8000
    const val MIN_USABLE_RMS_DB = -52.0f
    const val CLIPPING_SAMPLE_ABS = 32600
    const val MAX_CLIPPING_RATIO = 0.035f

    /**
     * Raw-audio quality check used by Test Lab and the live pipeline: is this chunk loud enough,
     * not clipping, and not buried in noise? This is a capture check, not a model threshold.
     */
    fun evaluateQualityGate(pcm16: ShortArray, snrEstimateDb: Float? = null): AudioQualityGateResult {
        if (pcm16.size < MIN_USABLE_SAMPLES) {
            return AudioQualityGateResult(false, QualityRejectReason.TOO_SHORT, -90f, 0f, 0f, snrEstimateDb ?: 0f)
        }
        var sumSq = 0.0
        var clipped = 0
        var maxAbs = 0
        for (sample in pcm16) {
            val v = sample.toInt()
            sumSq += (sample / 32768.0) * (sample / 32768.0)
            val a = kotlin.math.abs(v)
            if (a > maxAbs) maxAbs = a
            if (a >= CLIPPING_SAMPLE_ABS) clipped++
        }
        val rms = kotlin.math.sqrt(sumSq / pcm16.size)
        val rmsDb = if (rms < 1e-6) -90f else (20.0 * kotlin.math.log10(rms)).toFloat()
        val peakRatio = (maxAbs / 32768.0f).coerceIn(0f, 1f)
        val clippingRatio = clipped.toFloat() / pcm16.size.toFloat()
        val snr = snrEstimateDb ?: 12f
        val reason = when {
            rmsDb < MIN_USABLE_RMS_DB -> QualityRejectReason.TOO_QUIET
            clippingRatio > MAX_CLIPPING_RATIO -> QualityRejectReason.CLIPPING
            snr < 3.0f -> QualityRejectReason.LOW_SNR
            else -> null
        }
        return AudioQualityGateResult(reason == null, reason, rmsDb, peakRatio, clippingRatio, snr)
    }

    fun verdictFor(probability: Float?): PyvoVerdict = when {
        probability == null || probability.isNaN() -> PyvoVerdict.NO_VERDICT
        probability >= TAU_HI -> PyvoVerdict.SYNTHETIC
        probability <= TAU_LO -> PyvoVerdict.HUMAN
        else -> PyvoVerdict.INCONCLUSIVE
    }
}

enum class QualityRejectReason { TOO_SHORT, TOO_QUIET, CLIPPING, LOW_SNR }

data class AudioQualityGateResult(
    val isUsable: Boolean,
    val rejectReason: QualityRejectReason?,
    val rmsDb: Float,
    val peakRatio: Float,
    val clippingRatio: Float,
    val snrDb: Float
)

data class PyvoWindowResult(
    val probability: Float?,
    val verdict: PyvoVerdict,
    val activeSpeechSec: Float,
    val flatness: Float,
    val gated: Boolean
)

data class PyvoClipResult(
    val probability: Float?,
    val verdict: PyvoVerdict,
    val perWindow: List<Float>,
    val windows: List<PyvoWindowResult>,
    val activeSpeechSec: Float,
    val flatness: Float,
    val gateReason: String?,
    val modelLoaded: Boolean
)

data class PyvoLiveUpdate(
    val newWindows: List<PyvoWindowResult>,
    val history: List<Float>,
    val windowsScored: Int,
    val verdict: PyvoVerdict,
    val lastProbability: Float?,
    val alarm: Boolean,
    val activeSpeechSec: Float,
    val flatness: Float
)

/**
 * On-device Pyvo 1.7 detector.
 *
 * Loads `assets/models/pyvo17_fp16.onnx` (single file, no external data) and falls back to the
 * float32 pair `pyvo17.onnx` + `pyvo17.onnx.data` when the fp16 graph cannot be created. The
 * float32 model keeps its weights in a sibling `.data` file, which ONNX Runtime can only resolve
 * from a real file path, so that path is copied out of the assets first.
 */
class PyvoDetector(
    private val context: Context,
    private val assetFp16: String = PyvoConfig.MODEL_ASSET_FP16,
    private val assetFp32: String = PyvoConfig.MODEL_ASSET_FP32
) {

    companion object {
        private const val TAG = "PyvoDetector"
    }

    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var inputName: String = PyvoConfig.INPUT_TENSOR_NAME

    @Volatile
    var isModelLoaded: Boolean = false
        private set

    @Volatile
    var loadDiagnosticMessage: String = "Not initialized"
        private set

    /** "pyvo17_fp16.onnx" or "pyvo17.onnx", once loaded. */
    @Volatile
    var loadedPrecision: String = ""
        private set

    val engineName: String
        get() = if (isModelLoaded) "pyvo 1.7 ONNX ($loadedPrecision)" else "pyvo 1.7 (not loaded)"

    init {
        tryLoadModel()
    }

    @Synchronized
    fun tryLoadModel() {
        try {
            session?.close()
        } catch (_: Exception) {
        }
        session = null
        isModelLoaded = false
        loadedPrecision = ""

        val environment = try {
            OrtEnvironment.getEnvironment()
        } catch (t: Throwable) {
            loadDiagnosticMessage = "ONNX Runtime unavailable: ${t.javaClass.simpleName}"
            Log.e(TAG, "ONNX Runtime unavailable", t)
            return
        }
        env = environment

        val fp16 = loadFromAssets(environment, assetFp16, singleFile = true)
        if (fp16 != null) {
            session = fp16
            isModelLoaded = true
            loadedPrecision = assetFp16.substringAfterLast('/')
            loadDiagnosticMessage = "Loaded ${loadedPrecision} from assets"
            Log.i(TAG, loadDiagnosticMessage)
            return
        }

        val fp32 = loadFromAssets(environment, assetFp32, singleFile = false)
        if (fp32 != null) {
            session = fp32
            isModelLoaded = true
            loadedPrecision = assetFp32.substringAfterLast('/')
            loadDiagnosticMessage = "Loaded ${loadedPrecision} from assets (float32 fallback)"
            Log.i(TAG, loadDiagnosticMessage)
            return
        }

        loadDiagnosticMessage = "pyvo model missing from assets/models/ (looked for ${assetFp16.substringAfterLast('/')} and ${assetFp32.substringAfterLast('/')})"
        Log.w(TAG, loadDiagnosticMessage)
    }

    private fun loadFromAssets(environment: OrtEnvironment, assetPath: String, singleFile: Boolean): OrtSession? {
        return try {
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(1)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            if (singleFile) {
                val bytes = context.assets.open(assetPath).use { it.readBytes() }
                environment.createSession(bytes, options)
            } else {
                // External data (.onnx.data) resolves relative to the model file, so it needs a path.
                val dir = File(context.filesDir, "pyvo").apply { mkdirs() }
                val modelFile = File(dir, assetPath.substringAfterLast('/'))
                context.assets.open(assetPath).use { input ->
                    modelFile.outputStream().use { output -> input.copyTo(output) }
                }
                val dataAsset = "$assetPath.data"
                try {
                    val dataFile = File(dir, modelFile.name + ".data")
                    context.assets.open(dataAsset).use { input ->
                        dataFile.outputStream().use { output -> input.copyTo(output) }
                    }
                } catch (_: Exception) {
                    // No side-car file: fine if the graph is self-contained.
                }
                environment.createSession(modelFile.absolutePath, options)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not load $assetPath: ${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }

    /** True when the model is loaded and can score. */
    fun isReady(): Boolean = isModelLoaded && session != null

    /**
     * Scores one 64,600-sample window (already 16 kHz mono float32) and returns the model's
     * synthetic-speech confidence in [0, 1], or null when the model is unavailable.
     *
     * Preprocessing is exactly [PyvoPreprocess.logMel]; the tensor is float32 [1, 1, 64, 404].
     */
    @Synchronized
    fun scoreWindow(window: FloatArray): Float? {
        val activeSession = session ?: return null
        val activeEnv = env ?: return null
        return try {
            val mel = PyvoPreprocess.logMel(window)
            OnnxTensor.createTensor(
                activeEnv,
                FloatBuffer.wrap(mel),
                longArrayOf(1L, 1L, PyvoPreprocess.N_MELS.toLong(), PyvoPreprocess.MEL_FRAMES.toLong())
            ).use { tensor ->
                activeSession.run(mapOf(inputName to tensor)).use { result ->
                    extractProbability(result.get(0).value)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "pyvo inference failed", t)
            null
        }
    }

    private fun extractProbability(value: Any?): Float? = when (value) {
        is FloatArray -> value.firstOrNull()
        is Array<*> -> {
            val first = value.firstOrNull()
            when (first) {
                is FloatArray -> first.firstOrNull()
                is Array<*> -> (first.firstOrNull() as? FloatArray)?.firstOrNull()
                else -> null
            }
        }
        else -> null
    }?.coerceIn(0f, 1f)

    /**
     * Scores a whole recording the way the model card does: gate the clip, then score up to three
     * evenly spaced windows and keep the highest confidence. A clip that fails the gate gets
     * [PyvoVerdict.NO_VERDICT] and never reaches the model.
     */
    fun analyzeClip(pcm16: ShortArray, sampleRate: Int = PyvoConfig.SAMPLE_RATE): PyvoClipResult {
        if (!isModelLoaded) {
            return PyvoClipResult(null, PyvoVerdict.NO_VERDICT, emptyList(), emptyList(), 0f, 1f, "model_not_loaded", false)
        }
        val mono = PyvoPreprocess.resampleLinear(
            PyvoPreprocess.pcm16ToFloat(pcm16), sampleRate, PyvoConfig.SAMPLE_RATE
        )
        val gate = PyvoSpeechGate.measure(mono)
        if (!PyvoSpeechGate.passes(gate)) {
            val reason = if (gate.activeSpeechSec < PyvoSpeechGate.MIN_ACTIVE_SEC) "no_speech" else "not_speech_like"
            return PyvoClipResult(
                probability = null,
                verdict = PyvoVerdict.NO_VERDICT,
                perWindow = emptyList(),
                windows = emptyList(),
                activeSpeechSec = gate.activeSpeechSec,
                flatness = gate.flatness,
                gateReason = reason,
                modelLoaded = true
            )
        }
        val starts = PyvoPreprocess.windowStarts(mono.size)
        val windows = ArrayList<PyvoWindowResult>()
        val probabilities = ArrayList<Float>()
        for (start in starts) {
            val window = PyvoPreprocess.windowAt(mono, start)
            val windowGate = PyvoSpeechGate.measure(window)
            if (!PyvoSpeechGate.passes(windowGate)) {
                windows.add(
                    PyvoWindowResult(null, PyvoVerdict.NO_VERDICT, windowGate.activeSpeechSec, windowGate.flatness, true)
                )
                continue
            }
            val p = scoreWindow(window)
            if (p != null) probabilities.add(p)
            windows.add(
                PyvoWindowResult(p, PyvoConfig.verdictFor(p), windowGate.activeSpeechSec, windowGate.flatness, p == null)
            )
        }
        val best = probabilities.maxOrNull()
        return PyvoClipResult(
            probability = best,
            verdict = PyvoConfig.verdictFor(best),
            perWindow = probabilities,
            windows = windows,
            activeSpeechSec = gate.activeSpeechSec,
            flatness = gate.flatness,
            gateReason = if (probabilities.isEmpty()) "no_scorable_window" else null,
            modelLoaded = true
        )
    }

    fun release() {
        try {
            session?.close()
        } catch (_: Exception) {
        }
        session = null
        isModelLoaded = false
    }
}

/**
 * Live sliding-window scorer for the call pipeline.
 *
 * Keeps a rolling buffer of the far-end (downlink) audio only, scores the last 64,600 samples on
 * a 1 s hop, and raises the alarm when 3 of the last 5 scored windows sit at or above the
 * synthetic boundary. Windows that fail the speech gate are skipped rather than counted, so a
 * pause in the conversation cannot pull the average around.
 *
 * The scoring function is injected so the hop/commit/alarm logic can be unit-tested on the JVM
 * without ONNX Runtime.
 */
class PyvoLiveScorer(
    private val scoreWindow: (FloatArray) -> Float?,
    private val hopSamples: Int = PyvoConfig.LIVE_HOP_SAMPLES,
    private val windowSamples: Int = PyvoConfig.WINDOW_SAMPLES,
    private val alarmHistory: Int = PyvoConfig.ALARM_WINDOW_COUNT,
    private val alarmMinOver: Int = PyvoConfig.ALARM_MIN_OVER
) {
    private val window = FloatArray(windowSamples)
    private var windowValid = 0
    private var sinceScore = 0
    private val history = ArrayDeque<Float>()
    private val scoredAt = ArrayDeque<Long>()
    private var samplesSeen = 0L
    private var scored = 0

    @Volatile
    var alarm: Boolean = false
        private set

    @Volatile
    var lastVerdict: PyvoVerdict = PyvoVerdict.NO_VERDICT
        private set

    @Volatile
    var lastProbability: Float? = null
        private set

    @Volatile
    var lastActiveSpeechSec: Float = 0f
        private set

    @Volatile
    var lastFlatness: Float = 1f
        private set

    val windowsScored: Int get() = scored

    fun reset() {
        windowValid = 0
        sinceScore = 0
        history.clear()
        scoredAt.clear()
        samplesSeen = 0L
        scored = 0
        alarm = false
        lastVerdict = PyvoVerdict.NO_VERDICT
        lastProbability = null
        lastActiveSpeechSec = 0f
        lastFlatness = 1f
    }

    /**
     * Feeds far-end PCM. The first window is scored as soon as 64,600 samples (4.0375 s) exist,
     * then every 1 s of new audio. Returns the windows scored during this call: none before
     * ~4.04 s of audio, then one per second.
     */
    @Synchronized
    fun feed(pcm16: ShortArray, sampleRate: Int = PyvoConfig.SAMPLE_RATE): PyvoLiveUpdate {
        val produced = ArrayList<PyvoWindowResult>()
        val mono = if (sampleRate == PyvoConfig.SAMPLE_RATE) {
            PyvoPreprocess.pcm16ToFloat(pcm16)
        } else {
            PyvoPreprocess.resampleLinear(PyvoPreprocess.pcm16ToFloat(pcm16), sampleRate, PyvoConfig.SAMPLE_RATE)
        }
        var index = 0
        val feedStart = samplesSeen
        while (index < mono.size) {
            samplesSeen = feedStart + index
            if (windowValid < windowSamples) {
                val take = minOf(windowSamples - windowValid, mono.size - index)
                System.arraycopy(mono, index, window, windowValid, take)
                windowValid += take
                index += take
                if (windowValid == windowSamples) {
                    sinceScore = 0
                    scoreCurrentWindow()?.let { produced.add(it) }
                }
            } else {
                val take = minOf(hopSamples - sinceScore, mono.size - index)
                System.arraycopy(window, take, window, 0, windowSamples - take)
                System.arraycopy(mono, index, window, windowSamples - take, take)
                index += take
                sinceScore += take
                if (sinceScore >= hopSamples) {
                    sinceScore = 0
                    scoreCurrentWindow()?.let { produced.add(it) }
                }
            }
        }
        samplesSeen = feedStart + mono.size
        expireOld()
        return PyvoLiveUpdate(
            newWindows = produced,
            history = history.toList(),
            windowsScored = scored,
            verdict = lastVerdict,
            lastProbability = lastProbability,
            alarm = alarm,
            activeSpeechSec = lastActiveSpeechSec,
            flatness = lastFlatness
        )
    }

    /** Audio was dropped: restart the window so nothing is spliced, but keep recent scores. */
    @Synchronized
    fun skipGap(samples: Int) {
        windowValid = 0
        sinceScore = 0
        samplesSeen += samples
        expireOld()
    }

    /** Scores older than 20 s of audio (five windows) no longer count. */
    private fun expireOld() {
        while (scoredAt.isNotEmpty() && samplesSeen - scoredAt.first() > 20L * PyvoConfig.SAMPLE_RATE) {
            scoredAt.removeFirst()
            history.removeFirst()
        }
        alarm = history.count { it >= PyvoConfig.TAU_HI } >= alarmMinOver
    }

    private fun scoreCurrentWindow(): PyvoWindowResult? {
        val gate = PyvoSpeechGate.measure(window)
        lastActiveSpeechSec = gate.activeSpeechSec
        lastFlatness = gate.flatness
        if (!PyvoSpeechGate.passes(gate)) {
            // No verdict for this window: silence or noise never reaches the model.
            lastVerdict = PyvoVerdict.NO_VERDICT
            lastProbability = null
            return PyvoWindowResult(null, PyvoVerdict.NO_VERDICT, gate.activeSpeechSec, gate.flatness, true)
        }
        val p = scoreWindow(window.copyOf())
        if (p == null) {
            lastVerdict = PyvoVerdict.NO_VERDICT
            lastProbability = null
            return PyvoWindowResult(null, PyvoVerdict.NO_VERDICT, gate.activeSpeechSec, gate.flatness, true)
        }
        scored++
        lastProbability = p
        lastVerdict = PyvoConfig.verdictFor(p)
        if (history.size >= alarmHistory) history.removeFirst()
        history.addLast(p)
        if (scoredAt.size >= alarmHistory) scoredAt.removeFirst()
        scoredAt.addLast(samplesSeen)
        alarm = history.count { it >= PyvoConfig.TAU_HI } >= alarmMinOver
        return PyvoWindowResult(p, lastVerdict, gate.activeSpeechSec, gate.flatness, false)
    }
}
