package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes the captured call audio (16-bit mono PCM) to a WAV file, only with consent. */
class CallRecorder private constructor(private val context: Context, private val file: File) {

    private val out = RandomAccessFile(file, "rw").apply { write(ByteArray(44)) }
    private var bytes = 0
    private var closed = false

    @Synchronized
    fun write(pcm: ByteArray, length: Int) {
        if (closed) return
        runCatching { out.write(pcm, 0, length); bytes += length }
    }

    fun write(pcm: ShortArray, length: Int) {
        val buffer = ByteBuffer.allocate(length * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asShortBuffer().put(pcm, 0, length)
        write(buffer.array(), length * 2)
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        try {
            val rate = MicCaptureController.SAMPLE_RATE
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
            h.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            h.put("data".toByteArray()).putInt(bytes)
            out.seek(0)
            out.write(h.array())
            out.close()
            if (bytes == 0) {
                file.delete()
            } else {
                lastUri = publish()
            }
        } catch (t: Throwable) {
            Log.w("CallRecorder", "Could not finish recording", t)
        }
    }

    /**
     * بينقل التسجيل لمكان المستخدم يشوفه: Music/Aman في التخزين العام.
     *
     * أندرويد ١٠ وأحدث: MediaStore مع IS_PENDING، من غير أي إذن تخزين، والملف بيظهر في أي
     * مدير ملفات ومشغل صوت. أقدم من ١٠: MediaStore بالمسار القديم لو الإذن ممنوح، وإلا بيفضل
     * في مجلد التطبيق وبنرجع مساره عشان التطبيق نفسه يشغله ويشاركه.
     *
     * بيرجع URI أو مسار نقدر نشغل منه بعدين، أو null لو الكتابة فشلت.
     */
    private fun publish(): String? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Aman")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            } else {
                val dir = File(android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_MUSIC), "Aman")
                if (!dir.exists() && !dir.mkdirs()) return file.absolutePath
                put(MediaStore.Audio.Media.DATA, File(dir, file.name).absolutePath)
            }
        }
        val uri = runCatching { resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) }
            .getOrNull() ?: return file.absolutePath
        val wrote = runCatching {
            resolver.openOutputStream(uri)?.use { target -> file.inputStream().use { it.copyTo(target) } } != null
        }.getOrDefault(false)
        if (!wrote) {
            runCatching { resolver.delete(uri, null, null) }
            return file.absolutePath
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            }
        }
        file.delete()
        return uri.toString()
    }

    companion object {
        /** آخر تسجيل اتنشر: URI في MediaStore أو مسار ملف. الجلسة بتحفظه على صف المكالمة. */
        @Volatile
        var lastUri: String? = null

        private const val PREFS = "aman_consent"
        private const val KEY = "recording_v1"

        fun hasConsent(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

        fun giveConsent(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
        }

        fun startIfAllowed(context: Context): CallRecorder? {
            if (!hasConsent(context)) return null
            return runCatching {
                val dir = context.getExternalFilesDir("recordings") ?: context.filesDir
                CallRecorder(context.applicationContext, File(dir, "call_${System.currentTimeMillis()}.wav"))
            }.getOrNull()
        }
    }
}
