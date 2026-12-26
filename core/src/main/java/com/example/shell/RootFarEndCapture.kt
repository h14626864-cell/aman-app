package com.example.shell

import android.content.Context
import android.util.Log
import java.io.FilterInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Root route for far-end call audio (kept for rooted phones; it is not required).
 *
 * `su` starts a second copy of this app's own code through app_process, running as uid 0, and that
 * process streams 16 kHz mono PCM16 back over a loopback socket.
 */
object RootFarEndCapture {
    private const val TAG = "RootFarEndCapture"
    private const val MAIN_CLASS = "com.example.shell.ShellAudioMain"
    private const val ACCEPT_TIMEOUT_MS = 9_000

    @Volatile
    private var availability: Boolean? = null

    /** True when `su` exists and answers as uid 0. Cached after the first check. */
    fun isAvailable(): Boolean {
        availability?.let { return it }
        val granted = try {
            val process = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            output.contains("uid=0")
        } catch (t: Throwable) {
            Log.w(TAG, "su not available: ${t.javaClass.simpleName}")
            false
        }
        availability = granted
        Log.i(TAG, "root availability = $granted")
        return granted
    }

    suspend fun open(context: Context): FarEndStream? = withContext(Dispatchers.IO) {
        if (!isAvailable()) return@withContext null
        var server: ServerSocket? = null
        var process: Process? = null
        try {
            val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
            server = listener
            listener.soTimeout = ACCEPT_TIMEOUT_MS
            val port = listener.localPort
            val apkPath = context.applicationInfo.sourceDir
            val command = "CLASSPATH=$apkPath /system/bin/app_process /system/bin $MAIN_CLASS $port"
            val started = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            process = started
            val accepted: Socket? = try {
                listener.accept()
            } catch (t: Throwable) {
                Log.w(TAG, "root recorder never connected: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
            if (accepted == null) {
                try { started.destroy() } catch (_: Throwable) {}
                return@withContext null
            }
            val rawInput: InputStream = accepted.getInputStream()
            val wrapped = object : FilterInputStream(rawInput) {
                override fun close() {
                    try { super.close() } catch (_: Throwable) {}
                    try { accepted.close() } catch (_: Throwable) {}
                    try { started.destroy() } catch (_: Throwable) {}
                    try { listener.close() } catch (_: Throwable) {}
                }
            }
            Log.i(TAG, "root far-end capture connected on port $port")
            FarEndStream(wrapped, "ROOT_VOICE_DOWNLINK")
        } catch (t: Throwable) {
            Log.w(TAG, "root far-end capture failed: ${t.javaClass.simpleName}: ${t.message}")
            try { process?.destroy() } catch (_: Throwable) {}
            null
        } finally {
            try { server?.close() } catch (_: Throwable) {}
        }
    }
}
