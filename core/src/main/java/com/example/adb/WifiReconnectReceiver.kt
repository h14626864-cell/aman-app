package com.example.adb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Woken by the system when Wi-Fi comes up (even if the app is closed) and after a reboot. */
class WifiReconnectReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) watch(app)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(9_000) { AdbWirelessManager.reconnect(app) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun watch(context: Context) {
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val operation = PendingIntent.getBroadcast(
                    context, 4730, Intent(context, WifiReconnectReceiver::class.java), flags
                )
                cm.registerNetworkCallback(request, operation)
            } catch (t: Throwable) {
                Log.w("AdbWireless", "Could not watch Wi-Fi", t)
            }
        }
    }
}
