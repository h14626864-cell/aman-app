package com.example.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Minimal Supabase REST client with an anonymous session. */
object Supa {
    // Fill these from Supabase: Project Settings -> API. Use the anon/publishable key only.
    private const val URL_BASE = "https://jdthkptetlussbkcefvf.supabase.co"
    private const val KEY = "sb_publishable_8PjsfWHc1nVVDFpC0XBb1A_w1XNg_wi"

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    fun init(c: Context) { if (app == null) app = c.applicationContext }

    private fun http(path: String, body: JSONObject, token: String?): Pair<Int, String> {
        val c = URL(URL_BASE + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10000
            c.readTimeout = 15000
            c.doOutput = true
            c.setRequestProperty("apikey", KEY)
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            c.disconnect()
        }
    }

    fun post(path: String, body: JSONObject, ok: (String) -> Unit, error: (String) -> Unit) {
        io.execute {
            val result = runCatching {
                val r = http(path, body, null)
                check(r.first < 400) {
                    runCatching { JSONObject(r.second).getString("message") }.getOrDefault("حصلت مشكلة")
                }
                r.second
            }
            main.post { result.fold(ok) { error(it.message ?: "حصلت مشكلة") } }
        }
    }

    fun rpc(name: String, body: JSONObject, ok: (String) -> Unit, error: (String) -> Unit) =
        post("/rest/v1/rpc/$name", body, ok, error)

    
}
