package com.example.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject

object Family {
    const val CHANNEL = "family_alerts"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "تنبيهات العيلة", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    fun call(data: Map<String, Any?>, ok: (Map<*, *>) -> Unit, error: (String) -> Unit) {
        if (data["action"] == "alert") {
            Supa.post("/functions/v1/alert", JSONObject().put("p_token", Account.token), { ok(emptyMap<Any, Any>()) }, error)
            return
        }
        val body = JSONObject()
        data.forEach { (k, v) -> if (v != null) body.put(if (k == "token") "p_fcm" else "p_$k", v) }
        body.put("p_token", Account.token)
        Supa.rpc("family_v2", body, { text ->
            val json = JSONObject(text)
            val members = json.getJSONArray("family")
            ok(mapOf(
                "code" to json.getString("code"),
                "name" to json.optString("name"),
                "family" to (0 until members.length()).map { i ->
                    members.getJSONObject(i).run { mapOf("id" to getString("id"), "name" to optString("name")) }
                }
            ))
        }, error)
    }

    fun register(context: Context, name: String?, ok: (Map<*, *>) -> Unit, error: (String) -> Unit) {
        createChannel(context)
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                // p_pro مش بيتبعت: السيرفر بقى هو اللي بيقرر الخطة، والعميل مش مصدر ثقة.
                call(mapOf("action" to "register", "name" to name, "token" to token), ok, error)
            }
            .addOnFailureListener { error(it.message ?: "حصلت مشكلة") }
    }
}
