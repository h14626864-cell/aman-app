package com.example.ml

import android.content.Context
import android.util.Log
import com.example.data.KeywordRisk
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

/**
 * التحويل المباشر بكلمة كلمة (sherpa-onnx streaming zipformer).
 *
 * الفرق عن Whisper: ده بيطلع نص جزئي وانت لسه بتتكلم، كل ~320 مللي ثانية،
 * مش بيستنى آخر الجملة. القياس على ٥ مقاطع مصرية: غلط ١٠.٩٪ وسرعة ١١ ضعف الصوت.
 *
 * الموديل ٣٣٩ ميجا، فبينزل مرة واحدة على الجهاز، والتطبيق نفسه بيفضل صغير.
 */
object SherpaStreaming {
    private const val TAG = "SherpaStreaming"
    private const val DIR = "sherpa"
    private const val ENCODER = "encoder.int8.onnx"
    private const val DECODER = "decoder.onnx"
    private const val JOINER = "joiner.int8.onnx"
    private const val TOKENS = "tokens.txt"

    private const val BASE =
        "https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10/resolve/main/"

    /** الاسم المحلي -> الاسم على المستودع. */
    private val REMOTE = mapOf(
        ENCODER to "encoder-epoch-75-avg-11-chunk-16-left-128.int8.onnx",
        DECODER to "decoder-epoch-75-avg-11-chunk-16-left-128.onnx",
        JOINER to "joiner-epoch-75-avg-11-chunk-16-left-128.int8.onnx",
        TOKENS to "tokens.txt"
    )

    /** أحجام الملفات الحقيقية، عشان شريط التحميل يقول رقم مش تخمين. */
    private val SIZES = mapOf(
        ENCODER to 296_583_597L,
        DECODER to 33_837_085L,
        JOINER to 8_257_421L,
        TOKENS to 195_244L
    )

    val totalBytes: Long = SIZES.values.sum()

    private fun dir(c: Context) = File(c.filesDir, DIR).apply { mkdirs() }
    private fun file(c: Context, name: String) = File(dir(c), name)

    fun isReady(c: Context) = REMOTE.keys.all { file(c, it).length() == SIZES[it] }

    fun installedBytes(c: Context) = REMOTE.keys.sumOf { file(c, it).length() }

    /**
     * بينزّل الموديل، وبيقدر يكمل من حيث وقف لو النت قطع: كل ملف بيتكتب في .part
     * وبيتحفظ اللي نزل بـ Range على السيرفر.
     */
    fun download(c: Context, onProgress: (Long, Long) -> Unit = { _, _ -> }): Boolean {
        var done = REMOTE.keys.sumOf { name -> file(c, name).takeIf { it.length() == SIZES[name] }?.length() ?: 0L }
        for ((local, remote) in REMOTE) {
            val out = file(c, local)
            if (out.length() == SIZES[local]) continue
            val tmp = File(out.path + ".part")
            var have = if (tmp.exists()) tmp.length() else 0L
            val con = (URL(BASE + remote).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = runCatching { con.responseCode }.getOrDefault(0)
            if (have > 0 && code != 206) have = 0L // السيرفر مش بيدعم الإكمال: نبدأ من الأول
            val ok = runCatching {
                con.inputStream.use { input ->
                    java.io.RandomAccessFile(tmp, "rw").use { raf ->
                        raf.seek(have)
                        val buf = ByteArray(64 * 1024)
                        var read = input.read(buf)
                        while (read > 0) {
                            raf.write(buf, 0, read)
                            have += read
                            onProgress(done + have, totalBytes)
                            read = input.read(buf)
                        }
                    }
                }
            }.isSuccess
            if (!ok || tmp.length() != SIZES[local]) {
                Log.w(TAG, "download stopped at ${tmp.length()} of ${SIZES[local]} for $local")
                return false
            }
            if (!tmp.renameTo(out)) return false
            done += SIZES[local] ?: 0L
            onProgress(done, totalBytes)
        }
        return isReady(c)
    }

    fun delete(c: Context) {
        stop()
        dir(c).listFiles()?.forEach { it.delete() }
    }


    /** اللي على القرص فعلاً: الملفات الكاملة + اللي نزل من الملف اللي بيتحمّل دلوقتي. */
    fun bytesOnDisk(c: Context): Long {
        val d = dir(c)
        var sum = 0L
        for (name in REMOTE.keys) {
            val done = file(c, name)
            val part = File(done.path + ".part")
            sum += when {
                done.length() == SIZES[name] -> done.length()
                part.exists() -> part.length()
                else -> 0L
            }
        }
        return sum.coerceAtMost(totalBytes)
    }

    /** جزء من الموديل موجود بالفعل، فالتحميل هيكمّل منه مش من الصفر. */
    fun hasPartial(c: Context): Boolean = REMOTE.keys.any { name ->
        file(c, name).length() != SIZES[name] && File(file(c, name).path + ".part").exists()
    }

    /**
     * يشغّل الموديل على مقطع واحد ويرجّع النص. للاختبار من الإعدادات: تسجيل ٥ ثواني -> نص،
     * عشان تعرف الموديل شغال على تليفونك ولا لأ قبل أي مكالمة.
     */
    fun transcribeOnce(c: Context, pcm: ShortArray): String? {
        if (!isReady(c)) return null
        val r = buildRecognizer(c) ?: return null
        val s = r.createStream("") ?: return null
        return runCatching {
            val f = FloatArray(pcm.size) { pcm[it] / 32768f }
            s.acceptWaveform(f, 16000)
            while (r.isReady(s)) r.decode(s)
            r.getResult(s).text.trim()
        }.getOrNull().also { runCatching { s.release() } }
    }

    private var recognizer: OnlineRecognizer? = null
    private var stream: OnlineStream? = null
    private var lastText = ""
    private var settled = ""
    private var model: String? = null

    /** يبني محرّك جديد من الملفات اللي على الجهاز. */
    private fun buildRecognizer(c: Context): OnlineRecognizer? {
        val modelConfig = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(
                encoder = file(c, ENCODER).absolutePath,
                decoder = file(c, DECODER).absolutePath,
                joiner = file(c, JOINER).absolutePath
            ),
            tokens = file(c, TOKENS).absolutePath,
            numThreads = 2,
            modelType = "zipformer2"
        )
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = modelConfig,
            enableEndpoint = true,
            decodingMethod = "greedy_search"
        )
        return runCatching { OnlineRecognizer(c.assets, config) }.getOrElse {
            Log.e(TAG, "recognizer failed to load", it)
            null
        }
    }

    @Synchronized
    fun start(c: Context): Boolean {
        if (recognizer != null) return true
        if (!isReady(c)) {
            Log.w(TAG, "streaming model not downloaded")
            return false
        }
        val r = buildRecognizer(c) ?: return false
        recognizer = r
        stream = r.createStream("")
        lastText = ""
        settled = ""
        Log.i(TAG, "streaming recognizer ready")
        return true
    }

    /** بندفع 16kHz مونو. اللي بيطلع بيتكتب في نفس الحالة اللي شاشة المكالمة بتقرا منها. */
    @Synchronized
    fun feed(c: Context, pcm: ShortArray) {
        val r = recognizer ?: return
        val s = stream ?: return
        val f = FloatArray(pcm.size) { pcm[it] / 32768f }
        runCatching {
            s.acceptWaveform(f, 16000)
            while (r.isReady(s)) r.decode(s)
            val text = r.getResult(s).text
            if (text.isNotBlank() && text != lastText) {
                lastText = text
                push(c, text)
            }
            if (r.isEndpoint(s)) {
                // خلص جملة: نثبتها ونبدأ من جديد عشان النص ميتراكمش على نفسه.
                settled = (settled + " " + text).trim()
                r.reset(s)
                lastText = ""
            }
        }.onFailure { Log.e(TAG, "decode failed", it) }
    }

    private fun push(c: Context, partial: String) {
        val joined = (settled + " " + partial).trim().takeLast(1000)
        val risk = KeywordRisk.score(joined, KeywordRisk.all(c))
        val s = LiveTranscript.state.value
        val kw = if (com.example.scam.AiAnalyzer.active) 0 else risk
        LiveTranscript.state.value = s.copy(text = joined, risk = max(kw, s.risk))
    }

    @Synchronized
    fun stop() {
        runCatching { stream?.release() }
        stream = null
        runCatching { recognizer?.release() }
        recognizer = null
        lastText = ""
        settled = ""
    }

    /** الاسم اللي بيتعرض في شاشة المكالمة عشان نعرف مين شغال. */
    fun engineLabel(): String? = if (recognizer != null) "SHERPA_STREAMING" else null
}
