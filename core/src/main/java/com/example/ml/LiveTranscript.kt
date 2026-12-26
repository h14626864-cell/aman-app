package com.example.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import com.example.data.KeywordRisk
import java.io.File
import java.net.URL
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Whisper base (ONNX, quantized) على الجهاز: كل 8 ثواني صوت -> نص -> نسبة شك. */
object LiveTranscript {
    data class State(val text: String = "", val risk: Int = 0, val reason: String = "")
    val state = MutableStateFlow(State())

    // tiny هو الافتراضي (حوالي ٤٠ ميجا). base أدق (حوالي ١٤٠ ميجا) واختياري.
    // الاتنين بقوا بيستخدموا decoder-with-past، فالتحليل مش بيتأخر زي الأول.
    const val MODEL_TINY = "tiny"
    const val MODEL_BASE = "base"
    private const val BASE_TINY = "https://huggingface.co/Xenova/whisper-tiny/resolve/main/"
    private const val BASE_BASE = "https://huggingface.co/Xenova/whisper-base/resolve/main/"
    private fun baseFor(model: String) = if (model == MODEL_BASE) BASE_BASE else BASE_TINY
    private val FILES = listOf("onnx/encoder_model_quantized.onnx", "onnx/decoder_model_quantized.onnx", "vocab.json")
    // اختياري: نسخة الـ decoder اللي بتاخد الكاش. من غيرها بنرجع للطريقة القديمة.
    private const val WITH_PAST_FILE = "onnx/decoder_with_past_model_quantized.onnx"
    // نافذة 4 ثواني: التحليل بيظهر كل 4 ثواني تقريباً بدل 15.
    private const val WINDOW = 16000 * 4

    /** أقصى عدد توكنات للمقطع الواحد. 8 ثواني كلام عادة أقل من 40 توكن. */
    private const val MAX_TOKENS = 32

    /**
     * التوكنات الممنوعة: 50256 (<|startoflm|>) وكل الخصوصيات من 50258 لفوق، وده يشمل توكنات
     * الوقت 50364+ واللغات. من غير المنع ده الموديل بيطلّع طوابع وقت وموسيقى وجمل مكررة.
     * 50257 (<|endoftext|>) مسموح لأنه هو اللي بيوقف التوليد.
     */
    private val SUPPRESSED: BooleanArray by lazy {
        BooleanArray(51865).also { blocked ->
            blocked[50256] = true
            for (id in 50258..51864) blocked[id] = true
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var app: Context? = null
    private var buffer = ShortArray(0)
    private var job: Job? = null
    @Volatile private var session = 0

    private fun file(c: Context, name: String) = File(c.filesDir, "whisper-tiny/" + name.substringAfterLast('/'))
    private fun savedModel(c: Context): String =
        c.getSharedPreferences("aman_whisper", Context.MODE_PRIVATE).getString("model", "") ?: ""

    /** لايت = موديل الـ١٢٠ ميجا بس: أي موديل قديم مش بيتحسب جاهز. */
    fun isReady(c: Context) = savedModel(c) == MODEL_BASE && FILES.all { file(c, it).exists() }

    fun delete(c: Context) {
        FILES.forEach { file(c, it).delete() }
        file(c, WITH_PAST_FILE).delete()
        c.getSharedPreferences("aman_whisper", Context.MODE_PRIVATE).edit().remove("model").apply()
    }

    /** الموديل المثبت على الجهاز: tiny أو base. */
    fun installedModel(c: Context): String? = if (isReady(c)) savedModel(c) else null

    /** أحجام الملفات قبل التنزيل، عشان الشريط يقول رقم حقيقي مش تخمين. */
    private fun sizesFor(model: String): Map<String, Long> =
        (FILES + WITH_PAST_FILE).associateWith { name ->
            runCatching {
                val con = URL(baseFor(model) + name).openConnection() as java.net.HttpURLConnection
                con.requestMethod = "HEAD"
                con.connectTimeout = 15000
                con.readTimeout = 15000
                con.contentLengthLong.coerceAtLeast(0L)
            }.getOrDefault(0L)
        }

    suspend fun download(
        c: Context,
        model: String = MODEL_TINY,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            // موديل تاني معناه إن الملفات القديمة مش هتنفع: بنمسحها قبل التنزيل.
            file(c, FILES[0]).parentFile?.listFiles()?.forEach { it.delete() }
            val sizes = sizesFor(model)
            val total = sizes.values.sum()
            var done = 0L
            onProgress(0L, total)
            (FILES + WITH_PAST_FILE).filterNot { file(c, it).exists() }.forEach { name ->
                val out = file(c, name).apply { parentFile?.mkdirs() }
                val tmp = File(out.path + ".part")
                val con = URL(baseFor(model) + name).openConnection()
                con.connectTimeout = 15000; con.readTimeout = 30000
                val n = runCatching {
                    con.getInputStream().use { input ->
                        tmp.outputStream().use { sink ->
                            val buf = ByteArray(64 * 1024)
                            var read = input.read(buf)
                            while (read > 0) {
                                sink.write(buf, 0, read)
                                done += read
                                onProgress(done, total)
                                read = input.read(buf)
                            }
                        }
                    }
                }.getOrElse { tmp.delete(); if (name == WITH_PAST_FILE) 0L else throw it }
                if (name != WITH_PAST_FILE) check(con.contentLengthLong < 0 || n == con.contentLengthLong)
                if (!tmp.renameTo(out)) {
                    if (name == WITH_PAST_FILE) tmp.delete() else check(false)
                }
            }
            c.getSharedPreferences("aman_whisper", Context.MODE_PRIVATE).edit()
                .putString("model", model).apply()
        }.isSuccess
    }

    @Synchronized fun start(c: Context) { app = c.applicationContext; reset() }
    @Synchronized fun stop() { app = null; reset() }
    private fun reset() {
        session++
        buffer = ShortArray(0)
        pending.clear()
        vad.reset()
        state.value = State()
    }

    // ===== VAD: بنقطع المقطع على السكوت بدل نافذة ثابتة =====
    /** فريم 20ms على 16kHz. */
    private const val FRAME = 320
    /** سكوت مستمر بالملي ثانية قبل ما نقطع المقطع. */
    private const val SILENCE_MS = 400
    /** أقصر مقطع نعتبره كلام (أقل من كده كحة أو دوسة). */
    private const val MIN_SEG_MS = 500
    /** أطول مقطع من غير سكتة: بنقطع غصباً عشان مفيش حاجة تستنى كتير. */
    private const val MAX_SEG_MS = 4000
    private const val SILENCE_FRAMES = SILENCE_MS / 20
    private const val MIN_SEG_SAMPLES = MIN_SEG_MS * 16
    private const val MAX_SEG_SAMPLES = MAX_SEG_MS * 16

    private data class Segment(val pcm: ShortArray, val reason: String)

    /** true = نقطع على السكوت (الافتراضي). false = نافذة 4 ثواني الثابتة (خطة الاحتياط). */
    @Volatile var useVad = true

    private val vad = VadSegmenter()
    private val pending = ArrayDeque<Segment>()

    @Synchronized fun feed(pcm: ShortArray) {
        val c = app ?: return
        if (!isReady(c)) return
        if (useVad) {
            vad.feed(pcm).forEach { queue(it.pcm, it.reason) }
        } else {
            buffer += pcm
            windowCut()
        }
        pump(c)
    }

    /** الخطة القديمة: كل 4 ثواني مقطع. بتشتغل لو useVad=false. */
    private fun windowCut() {
        if (buffer.size > WINDOW * 2) buffer = buffer.copyOfRange(buffer.size - WINDOW, buffer.size)
        if (buffer.size < WINDOW) return
        val audio = buffer.copyOf(WINDOW)
        buffer = buffer.copyOfRange(WINDOW, buffer.size)
        queue(audio, "window")
    }

    private fun queue(seg: ShortArray, reason: String) {
        val ms = seg.size / 16
        if (seg.isEmpty() || ms < MIN_SEG_MS) {
            Log.i("LiveTranscript", "segment ${ms}ms cut=$reason dropped (too short)")
            return
        }
        if (seg.sumOf { abs(it.toInt()).toLong() } / seg.size < 100) {
            Log.i("LiveTranscript", "segment ${ms}ms cut=$reason dropped (silent)")
            return
        }
        if (pending.size >= 2) pending.removeFirst()
        pending.addLast(Segment(seg, reason))
    }

    /** بيشتغل على المقاطع واحد ورا التاني، عشان decode ميتزاحمش مع نفسه. */
    private fun pump(c: Context) {
        if (job?.isActive == true) return
        val mine = session
        job = scope.launch {
            while (true) {
                val seg = synchronized(this@LiveTranscript) {
                    if (pending.isEmpty()) null else pending.removeFirst()
                } ?: break
                val started = android.os.SystemClock.elapsedRealtime()
                val text = runCatching { transcribe(c, seg.pcm) }
                    .onFailure { Log.e("LiveTranscript", "transcribe failed", it) }
                    .getOrNull()
                val ms = android.os.SystemClock.elapsedRealtime() - started
                if (seg.reason == "window") {
                    Log.i("LiveTranscript", "window decode ${ms}ms (4s of audio); budget 4000ms")
                } else {
                    Log.i("LiveTranscript", "segment decode ${seg.pcm.size / 16}ms audio, cut=${seg.reason}, ${ms}ms; budget 4000ms")
                }
                if (ms > 4000) {
                    Log.w("LiveTranscript", "decode took ${ms}ms for a ${seg.pcm.size / 16}ms segment; the cadence is falling behind")
                }
                if (text != null && mine == session) {
                    val joined = (state.value.text + " " + text).trim().takeLast(1000)
                    val risk = KeywordRisk.score(joined, KeywordRisk.all(c))
                    val kw = if (com.example.scam.AiAnalyzer.active) 0 else risk
                    state.value = state.value.copy(text = joined, risk = max(kw, state.value.risk))
                }
            }
        }
    }

    private val env by lazy { OrtEnvironment.getEnvironment() }
    private var sessions: Pair<OrtSession, OrtSession>? = null
    private var withPast: OrtSession? = null
    /** input name -> output name للكاش، وبيتقرأ من الجلسة نفسها مش من اسم مفترض. */
    private var decPairs: List<Pair<String, String>> = emptyList()
    private var encPairs: List<Pair<String, String>> = emptyList()
    private var vocab: Map<Int, String> = emptyMap()

    private fun load(c: Context) = sessions ?: run {
        val json = org.json.JSONObject(file(c, FILES[2]).readText())
        vocab = json.keys().asSequence().associateBy { json.getInt(it) }
        val encoder = env.createSession(file(c, FILES[0]).path)
        val decoder = env.createSession(file(c, FILES[1]).path)
        val past = runCatching { env.createSession(file(c, WITH_PAST_FILE).path) }.getOrNull()
        if (past != null) {
            val inputs = past.inputNames.filter { it.startsWith("past_key_values") }
            val outputs = past.outputNames.toSet()
            val decoderOutputs = decoder.outputNames.toSet()
            val dec = inputs.filterNot { it.contains(".encoder.") }
                .map { it to it.replace("past_key_values", "present") }
            val enc = inputs.filter { it.contains(".encoder.") }
                .map { it to it.replace("past_key_values", "present") }
            // كاش الـ encoder مدخلات بس في موديل with-past: مش بيرجّعه، فبييجي من أول خطوة كاملة.
            val missing = dec.filterNot { it.second in outputs } + enc.filterNot { it.second in decoderOutputs }
            if (inputs.isEmpty() || dec.isEmpty() || missing.isNotEmpty()) {
                // بنقول الأسماء الحقيقية بدل ما نفشل بصمت ونرجع للطريقة القديمة من غير سبب.
                Log.e("LiveTranscript", "with-past names unexpected: inputs=$inputs outputs=${past.outputNames} missing=$missing")
                runCatching { past.close() }
            } else {
                withPast = past
                decPairs = dec
                encPairs = enc
                Log.i("LiveTranscript", "with-past decoder ready: ${dec.size} decoder + ${enc.size} encoder cache tensors")
            }
        } else {
            Log.w("LiveTranscript", "no with-past decoder on disk; falling back to the full-sequence decoder")
        }
        (encoder to decoder).also { sessions = it }
    }

    private fun transcribe(c: Context, pcm: ShortArray): String {
        val (encoder, decoder) = load(c)
        val pastSession = withPast
        OnnxTensor.createTensor(env, FloatBuffer.wrap(mel(pcm)), longArrayOf(1, 80, 3000)).use { input ->
            encoder.run(mapOf("input_features" to input)).use { enc ->
                val hidden = enc[0] as OnnxTensor
                val ids = mutableListOf(50258L, 50272L, 50359L, 50363L) // <|sot|> <|ar|> <|transcribe|> <|notimestamps|>
                var previous = -1
                var repeats = 0
                val past = HashMap<String, OnnxTensor>()
                var cacheOn = pastSession != null && decPairs.isNotEmpty()
                var firstHeld: ai.onnxruntime.OrtSession.Result? = null
                var held: ai.onnxruntime.OrtSession.Result? = null
                var first = true
                try {
                    while (ids.size - 4 < MAX_TOKENS) {
                        val usePast = cacheOn && !first && past.isNotEmpty()
                        val feedIds = if (usePast) longArrayOf(ids.last()) else ids.toLongArray()
                        val stepSession = if (usePast) pastSession ?: decoder else decoder
                        val result = OnnxTensor.createTensor(
                            env, LongBuffer.wrap(feedIds), longArrayOf(1, feedIds.size.toLong())
                        ).use { t ->
                            val inputs = HashMap<String, OnnxTensor>()
                            inputs["input_ids"] = t
                            // with-past مش بياخد encoder_hidden_states: كاش الـ encoder بيقوم مقامه.
                            if (!usePast) inputs["encoder_hidden_states"] = hidden
                            inputs.putAll(past)
                            stepSession.run(inputs)
                        }
                        val next: Int
                        try {
                            @Suppress("UNCHECKED_CAST")
                            val last = (result.get(0).value as Array<Array<FloatArray>>)[0].last()
                            var best = -1
                            var bestScore = Float.NEGATIVE_INFINITY
                            for (i in last.indices) {
                                if (i < SUPPRESSED.size && SUPPRESSED[i]) continue
                                if (last[i] > bestScore) { bestScore = last[i]; best = i }
                            }
                            next = best
                            if (cacheOn) {
                                // أول خطوة: الكاش كله (decoder + encoder) من نتيجة الـ decoder الكامل.
                                val wanted = if (usePast) decPairs else encPairs + decPairs
                                val fresh = wanted.mapNotNull { (inputName, outputName) ->
                                    (result.get(outputName) as? OnnxTensor)?.let { inputName to it }
                                }
                                if (fresh.size == wanted.size) {
                                    if (!usePast) firstHeld = result
                                    fresh.forEach { (name, tensor) -> past[name] = tensor }
                                } else {
                                    // أسماء مش متوقعة: بنرجع للـ decoder الكامل بدل ما نفشل المكالمة.
                                    Log.w("LiveTranscript", "with-past cache missing ${wanted.size - fresh.size} tensors; full decoder from here")
                                    cacheOn = false
                                    past.clear()
                                }
                            }
                        } finally {
                            // النتيجة اللي الكاش بيقرأ منها لازم تفضل مفتوحة لحد ما الخطوة اللي بعدها تخلص.
                            if (result !== firstHeld) { held?.close(); held = result }
                        }
                        first = false
                        if (next < 0 || next == 50257) break
                        repeats = if (next == previous) repeats + 1 else 0
                        previous = next
                        if (repeats >= 6) break
                        ids += next.toLong()
                    }
                } finally {
                    held?.close()
                    firstHeld?.close()
                }
                return decode(ids.drop(4).map { vocab[it.toInt()].orEmpty() }.joinToString(""))
            }
        }
    }

    /** عكس ترميز البايتات بتاع GPT-2 */
    private fun decode(s: String): String {
        val printable = (33..126) + (161..172) + (174..255)
        val map = HashMap<Char, Int>()
        printable.forEach { map[it.toChar()] = it }
        (0..255).filterNot { it in printable }.forEachIndexed { n, b -> map[(256 + n).toChar()] = b }
        return String(s.mapNotNull { map[it]?.toByte() }.toByteArray(), Charsets.UTF_8).trim()
    }

    private val cosT = FloatArray(400) { cos(2 * PI * it / 400).toFloat() }
    private val sinT = FloatArray(400) { sin(2 * PI * it / 400).toFloat() }
    private val window = FloatArray(400) { 0.5f - 0.5f * cosT[it] }

    /** فلاتر Slaney mel زي اللي Whisper اتدرب عليها */
    private val filters: Array<FloatArray> by lazy {
        val step = ln(6.4) / 27
        fun toMel(f: Double) = if (f < 1000) f * 3 / 200 else 15 + ln(f / 1000) / step
        fun toHz(m: Double) = if (m < 15) m * 200 / 3 else 1000 * exp(step * (m - 15))
        val pts = DoubleArray(82) { toHz(toMel(8000.0) * it / 81) }
        Array(80) { m ->
            FloatArray(201) { k ->
                val f = k * 40.0
                val w = min((f - pts[m]) / (pts[m + 1] - pts[m]), (pts[m + 2] - f) / (pts[m + 2] - pts[m + 1]))
                (max(0.0, w) * 2 / (pts[m + 2] - pts[m])).toFloat()
            }
        }
    }

    private fun mel(pcm: ShortArray): FloatArray {
        val out = FloatArray(80 * 3000) { -10f }
        val power = FloatArray(201)
        val n = pcm.size
        for (t in 0 until min(3000, n / 160)) {
            for (k in 0..200) {
                var re = 0f; var im = 0f
                for (j in 0 until 400) {
                    var i = abs(t * 160 + j - 200) // reflect padding
                    if (i >= n) i = 2 * n - 2 - i
                    val v = pcm[i] / 32768f * window[j]
                    val a = k * j % 400
                    re += v * cosT[a]; im -= v * sinT[a]
                }
                power[k] = re * re + im * im
            }
            for (m in 0 until 80) {
                var sum = 0f
                for (k in 0..200) sum += filters[m][k] * power[k]
                out[m * 3000 + t] = log10(max(sum, 1e-10f))
            }
        }
        val floor = out.max() - 8f
        for (i in out.indices) out[i] = (max(out[i], floor) + 4f) / 4f
        return out
    }
}
