package com.example.scam

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.KeywordRisk
import com.example.data.Plan
import com.example.ml.LiveTranscript
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL

/** بيبعت نص المكالمة للمزوّد كل فترة. لو مفيش نت أو الطلب فشل، بنرجع للكلمات المفتاحية. */
object AiAnalyzer {
    /** true = آخر رد من الموديل نجح، فالكلمات المفتاحية متتحسبش. */
    @Volatile var active = false
        private set
    private var job: Job? = null

    @Synchronized fun start(context: Context) {
        stop()
        val c = context.applicationContext
        if (Plan.current(c) == null) return
        val prefs = c.getSharedPreferences("aman_ai", Context.MODE_PRIVATE)
        val provider = runCatching { LlmProvider.valueOf(prefs.getString("provider", null) ?: "GEMINI") }
            .getOrDefault(LlmProvider.GEMINI)
        val key = SecureKeys.load(c, provider.name) ?: return
        val model = prefs.getString("model", null) ?: provider.defaultModel
        val url = provider.endpoint(model, prefs.getString("url", "").orEmpty())
        if (!url.startsWith("https://")) return
        val every = prefs.getInt("interval", 10).coerceIn(5, 60) * 1000L
        job = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            var sent = ""
            while (isActive) {
                delay(every)
                val text = LiveTranscript.state.value.text
                val verdict = if (online(c) && text.isNotBlank() && text != sent)
                    ask(provider, url, model, key, text) else null
                ensureActive()
                if (verdict != null) {
                    active = true
                    sent = text
                    val s = LiveTranscript.state.value
                    LiveTranscript.state.value = s.copy(risk = verdict.risk, reason = verdict.reason)
                } else if (!online(c) || text != sent) {
                    active = false
                    val s = LiveTranscript.state.value
                    val kw = KeywordRisk.score(s.text, KeywordRisk.all(c))
                    LiveTranscript.state.value = s.copy(risk = maxOf(s.risk, kw))
                }
            }
        }
    }

    @Synchronized fun stop() {
        job?.cancel()
        job = null
        active = false
    }

    private fun online(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private fun ask(p: LlmProvider, url: String, model: String, key: String, text: String): LlmProvider.Verdict? =
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 8000
                conn.readTimeout = 15000
                conn.doOutput = true
                conn.instanceFollowRedirects = false
                p.headers(key).forEach { (k, v) -> conn.setRequestProperty(k, v) }
                conn.outputStream.use { it.write(p.requestBody(model, text).toByteArray()) }
                if (conn.responseCode >= 300) {
                    Log.w("AiAnalyzer", "HTTP ${conn.responseCode}")
                    null
                } else {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    p.extractText(body)?.let { p.parseVerdict(it) }
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
}
