package com.example.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import android.util.Log

/**
 * Takes the pairing code the user typed straight into the notification.
 *
 * The notification carries a RemoteInput text box, so the code never has to travel through the app's
 * UI: he types it in the shade, Android hands it here, and the pairing runs from this receiver.
 */
class PairingReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AdbWirelessManager.ACTION_PAIRING_CODE) return
        val typed = runCatching {
            RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(AdbWirelessManager.EXTRA_CODE)
                ?.toString()
        }.getOrNull()
        if (typed.isNullOrBlank()) {
            Log.w("AdbWireless", "Pairing reply arrived with no text")
            return
        }
        AdbWirelessManager.submitPairingCode(context, typed)
    }
}
