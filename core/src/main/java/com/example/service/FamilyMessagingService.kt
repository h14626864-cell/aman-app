package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import com.example.data.Family
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class FamilyMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        if (com.example.data.Account.signedIn) Family.register(this, null, {}, {})
    }

    /** Only called while the app is open; otherwise Android shows the notification itself. */
    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        Family.createChannel(this)
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, Family.CHANNEL)
        else Notification.Builder(this).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL)
        builder.setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setStyle(Notification.BigTextStyle().bigText(n.body))
            .setAutoCancel(true)
        getSystemService(NotificationManager::class.java).notify(7001, builder.build())
    }
}
