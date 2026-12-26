package com.example.shell

import android.media.AudioFormat
import android.media.AudioRecord
import java.net.Socket
import kotlin.system.exitProcess

/**
 * Recorder entry point for the privileged helper process.
 *
 * Started by the app itself, either through its own ADB connection:
 *
 *   CLASSPATH=<app.apk> /system/bin/app_process /system/bin com.example.shell.ShellAudioMain <port>
 *
 * or, on a rooted phone, through `su -c "<same command>"`. Both give the process a privileged uid
 * (shell 2000, or root 0), which is the only way an app can read the call downlink on Android:
 * [AudioRecord] source VOICE_DOWNLINK / VOICE_CALL is gated behind CAPTURE_AUDIO_OUTPUT.
 *
 * The helper connects back to the app on 127.0.0.1:<port> and streams 16 kHz mono PCM16 until the
 * app closes the socket.
 */
object ShellAudioMain {

    private const val SAMPLE_RATE = 16000
    private const val SOURCE_VOICE_DOWNLINK = 3
    private const val SOURCE_VOICE_CALL = 4

    @JvmStatic
    fun main(args: Array<String>) {
        val port = args.getOrNull(0)?.toIntOrNull() ?: exitProcess(2)

        // Running as shell uid: give the bare app_process a package context that AudioRecord accepts.
        try {
            ShellEnv.ensureReady()
        } catch (_: Throwable) {
            // Root does not need it; if it fails here the recorder below reports the real error.
        }

        var socket: Socket? = null
        var recorder: AudioRecord? = null
        try {
            socket = Socket("127.0.0.1", port)
            val output = socket.getOutputStream()
            // Two tracks: the caller alone (for analysis) and the whole call (for the recording).
            val rec = openRecorder(SOURCE_VOICE_DOWNLINK) ?: openRecorder(SOURCE_VOICE_CALL) ?: exitProcess(3)
            recorder = rec
            rec.startRecording()
            val both = if (rec.audioSource == SOURCE_VOICE_DOWNLINK) {
                openRecorder(SOURCE_VOICE_CALL)?.takeIf {
                    runCatching { it.startRecording() }.isSuccess &&
                        it.recordingState == AudioRecord.RECORDSTATE_RECORDING
                }
            } else null
            val caller = ShortArray(1600)
            val call = ShortArray(1600)
            val frame = java.nio.ByteBuffer.allocate(caller.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            while (true) {
                if (!readFully(rec, caller)) break
                val hasCall = both != null && readFully(both, call) && call.any { it.toInt() != 0 }
                frame.clear()
                // Interleaved: caller, then full call.
                for (i in caller.indices) {
                    frame.putShort(caller[i])
                    frame.putShort(if (hasCall) call[i] else caller[i])
                }
                output.write(frame.array())
                output.flush()
            }
        } catch (_: Throwable) {
            // The app side closed the socket or the call ended.
        } finally {
            try { recorder?.stop() } catch (_: Throwable) {}
            try { recorder?.release() } catch (_: Throwable) {}
            try { socket?.close() } catch (_: Throwable) {}
            exitProcess(0)
        }
    }

    private fun readFully(record: AudioRecord, target: ShortArray): Boolean {
        var filled = 0
        while (filled < target.size) {
            val n = record.read(target, filled, target.size - filled)
            if (n <= 0) return false
            filled += n
        }
        return true
    }

    private fun openRecorder(source: Int): AudioRecord? {
            try {
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build()
                val minimum = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufferSize = if (minimum > 0) minimum * 4 else SAMPLE_RATE
                val record = AudioRecord.Builder()
                    .setAudioSource(source)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .build()
                if (record.state == AudioRecord.STATE_INITIALIZED) return record
                try { record.release() } catch (_: Throwable) {}
            } catch (_: Throwable) {
                // The caller tries another source.
            }
        return null
    }
}
