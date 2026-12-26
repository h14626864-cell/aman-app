package com.example.adb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps mDNS discovery alive while the user is in Settings. Without a foreground service the
 * app is in the background there and may be frozen before the pairing dialog appears.
 */
class PairingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { stopSelf() }
    private val fallback = Runnable { AdbWirelessManager.notifyManualFallback(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Aman pairing search", NotificationManager.IMPORTANCE_LOW)
            )
        }
        // Android requires this one; it is silent. The code prompt is a separate notification.
        val quiet = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("مستنيين كود الاقتران")
            .setContentText("افتح «اقتران الجهاز بكود»")
            .setSilent(true)
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(
            this, ID, quiet,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else 0
        )
        AdbWirelessManager.discover(this)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, 10 * 60_000L)
        handler.removeCallbacks(fallback)
        handler.postDelayed(fallback, 60_000L)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(fallback)
        AdbWirelessManager.stopDiscovery()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "aman_pairing_search"
        private const val ID = 4712

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, PairingService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PairingService::class.java))
        }
    }
}
