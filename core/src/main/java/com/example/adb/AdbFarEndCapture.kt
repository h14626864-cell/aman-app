package com.example.adb

import android.content.Context
import android.util.Log
import com.example.shell.FarEndStream
import io.github.muntashirakon.adb.AdbStream
import java.io.FilterInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Far-end call audio through Aman's own ADB connection.
 *
 * The app opens a `shell:` stream on its ADB connection and runs a second copy of its own code
 * through app_process. That helper runs as the shell uid (2000), which is what Android requires
 * before a process may read the call downlink, and it streams 16 kHz mono PCM16 back over a
 * loopback socket. No third-party app is involved.
 *
 * Every failure leaves a specific reason in [lastError] so the UI can say which step broke:
 * not connected, helper never started, or helper started but no audio.
 */
object AdbFarEndCapture {
    private const val TAG = "AdbFarEndCapture"
    private const val MAIN_CLASS = "com.example.shell.ShellAudioMain"
    private const val ACCEPT_TIMEOUT_MS = 9_000

    @Volatile
    var lastError: String = ""
        private set

    suspend fun open(context: Context, manager: AdbConnectionManager): FarEndStream? = withContext(Dispatchers.IO) {
        lastError = ""
        if (!manager.isAlive()) {
            lastError = "not connected to the phone's ADB daemon"
            return@withContext null
        }
        var server: ServerSocket? = null
        var adbStream: AdbStream? = null
        try {
            val listener = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
            server = listener
            listener.soTimeout = ACCEPT_TIMEOUT_MS
            val port = listener.localPort
            val apkPath = context.applicationInfo.sourceDir
            val command = "CLASSPATH=$apkPath /system/bin/app_process /system/bin $MAIN_CLASS $port"
            val stream = try {
                manager.openShell(command)
            } catch (t: Throwable) {
                lastError = "could not start the audio helper: ${t.javaClass.simpleName}: ${t.message}"
                Log.w(TAG, lastError, t)
                return@withContext null
            }
            adbStream = stream

            val accepted: Socket? = try {
                listener.accept()
            } catch (t: Throwable) {
                Log.w(TAG, "helper never connected back: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
            if (accepted == null) {
                lastError = "the audio helper started but never connected back (no shell audio)"
                try { stream.close() } catch (_: Throwable) {}
                return@withContext null
            }
            val rawInput: InputStream = try {
                accepted.getInputStream()
            } catch (t: Throwable) {
                accepted.close()
                throw t
            }
            val wrapped = object : FilterInputStream(rawInput) {
                override fun close() {
                    try { super.close() } catch (_: Throwable) {}
                    try { accepted.close() } catch (_: Throwable) {}
                    try { stream.close() } catch (_: Throwable) {}
                    try { listener.close() } catch (_: Throwable) {}
                }
            }
            Log.i(TAG, "ADB far-end capture connected on port $port")
            FarEndStream(wrapped, "ADB_VOICE_DOWNLINK")
        } catch (t: Throwable) {
            lastError = "ADB far-end capture failed: ${t.javaClass.simpleName}: ${t.message}"
            Log.w(TAG, lastError, t)
            try { adbStream?.close() } catch (_: Throwable) {}
            null
        } finally {
            try { server?.close() } catch (_: Throwable) {}
        }
    }
}
