package com.example.service

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telecom.TelecomManager
import android.util.Log

/**
 * نغمة الرنين.
 *
 * أمان ديلر افتراضي، فالنظام (Telecom) هو اللي بيرن، وده اللي بيحترم وضع الرنين
 * وعدم الإزعاج لوحده. الكلاس ده بيسكت نفسه في الحالة دي، وبيرن بنفسه بس لو أمان
 * مش الديلر الافتراضي، عشان مايبقاش فيه نغمتين في نفس الوقت.
 */
object CallRinger {
    private const val TAG = "CallRinger"
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null


    /** حالة الرنين الحالية، عشان شاشة الإعدادات تقول الحقيقة بدل ما تخمّن. */
    data class RingState(
        val isDefaultDialer: Boolean,
        val ringerMode: Int,
        val dndActive: Boolean,
        val ringtoneName: String?,
        val vibrationEnabled: Boolean
    )

    fun state(context: Context): RingState {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val filter = runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter
        }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
        val uri = selectedUri(context)
        val name = runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
        return RingState(
            isDefaultDialer = isDefaultDialer(context),
            ringerMode = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL,
            dndActive = filter != NotificationManager.INTERRUPTION_FILTER_ALL,
            ringtoneName = name,
            vibrationEnabled = prefs(context).getBoolean("vibrate", true)
        )
    }

    private fun prefs(context: Context) = context.getSharedPreferences("aman_ringer", Context.MODE_PRIVATE)

    fun vibrationEnabled(context: Context) = prefs(context).getBoolean("vibrate", true)
    fun setVibrationEnabled(context: Context, on: Boolean) =
        prefs(context).edit().putBoolean("vibrate", on).apply()

    /** النغمة المختارة: اللي المستخدم اختارها، وإلا نغمة النظام. */
    fun selectedUri(context: Context): Uri? {
        val saved = prefs(context).getString("uri", null)
        return saved?.let { Uri.parse(it) } ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
    }

    fun setRingtone(context: Context, uri: Uri?) =
        prefs(context).edit().apply { if (uri == null) remove("uri") else putString("uri", uri.toString()) }.apply()

    /** معاينة: بتشغّل النغمة ٤ ثواني وتقف بنفس مسار الإيقاف بتاع المكالمة. */
    fun preview(context: Context, uri: Uri?) {
        stop()
        val target = uri ?: return
        ringtone = RingtoneManager.getRingtone(context, target)?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = false
            play()
        }
        if (vibrationEnabled(context)) vibrate(context)
        previewHandler.removeCallbacksAndMessages(null)
        previewHandler.postDelayed({ stop() }, 4000)
    }

    private val previewHandler = android.os.Handler(android.os.Looper.getMainLooper())

    fun isDefaultDialer(context: Context): Boolean = runCatching {
        val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        tm.defaultDialerPackage == context.packageName
    }.getOrDefault(false)

    @Synchronized
    fun start(context: Context) {
        // أمان هو الديلر الافتراضي، بس كده مش معناه إن حد بيرن: الإشعار بتاع المكالمة
        // قناته ساكتة بالتصميم، وTelecom على أجهزة كتير مابيرنش لما التطبيق يعرض CallStyle.
        // فالتطبيق بيرن ويهزّ بنفسه، وده اللي بيخلي الصوت والاهتزاز يشتغلوا فعلاً.
        stop()
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mode = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val filter = runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).currentInterruptionFilter
        }.getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
        val uri = selectedUri(context)
        val ringVolume = am?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
        Log.i(
            TAG,
            "ringing=aman defaultDialer=${isDefaultDialer(context)} ringerMode=$mode dnd=$filter " +
                "ringtone=$uri ringVolume=$ringVolume vibrate=${vibrationEnabled(context)}"
        )
        if (filter != NotificationManager.INTERRUPTION_FILTER_ALL) return
        if (mode == AudioManager.RINGER_MODE_SILENT) return

        val canSound = mode == AudioManager.RINGER_MODE_NORMAL && uri != null && ringVolume > 0
        if (canSound) {
            ringtone = RingtoneManager.getRingtone(context, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                play()
            }
        }
        // الاهتزاز مستقل عن الصوت: بيشتغل لو الإعداد مفعّل، أو لو مفيش صوت أصلاً
        // (نغمة مش مختارة / الصوت على صفر) عشان المكالمة ماتعدّيش في السكات.
        if (vibrationEnabled(context) || !canSound) vibrate(context)
    }

    private fun vibrate(context: Context) {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        vibrator = v
        runCatching {
            val pattern = longArrayOf(0, 1000, 800)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, 0)
            }
        }
    }

    @Synchronized
    fun stop() {
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }
}
