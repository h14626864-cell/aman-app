package com.example.service

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** الرن والاهتزاز بيشتغلوا من التطبيق نفسه، حتى وهو الديلر الافتراضي. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CallRingerTest {

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun ringsAndVibratesInNormalMode() {
        val c = context()
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        CallRinger.setVibrationEnabled(c, true)
        CallRinger.start(c)
        val vibrator = c.getSystemService(android.os.Vibrator::class.java)
        assertTrue("المفروض يهزّ", shadowOf(vibrator).isVibrating)
        CallRinger.stop()
        assertFalse(shadowOf(vibrator).isVibrating)
    }

    @Test
    fun staysQuietInSilentMode() {
        val c = context()
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_SILENT
        CallRinger.setVibrationEnabled(c, true)
        CallRinger.start(c)
        val vibrator = c.getSystemService(android.os.Vibrator::class.java)
        assertFalse("السايلنت معناه مفيش هزّة", shadowOf(vibrator).isVibrating)
    }

    @Test
    fun vibratesInVibrateModeEvenWithPrefOff() {
        val c = context()
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        CallRinger.setVibrationEnabled(c, false)
        CallRinger.start(c)
        val vibrator = c.getSystemService(android.os.Vibrator::class.java)
        assertTrue("وضع الاهتزاز لازم يهزّ", shadowOf(vibrator).isVibrating)
    }
}
