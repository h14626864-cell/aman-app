package com.example.data

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import java.util.UUID

/**
 * نفس الكود بيتبني نسختين: لايت وبرو. الفرق بيتقرأ من manifest التطبيق (meta-data "aman.pro")،
 * مش من الكود، عشان الكود المشترك يفضل واحد ومفيش تفريعات.
 */
object Edition {
    @Volatile private var proCached: Boolean? = null

    fun isPro(context: Context): Boolean {
        proCached?.let { return it }
        val value = runCatching {
            val info = context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.GET_META_DATA
            )
            info.metaData?.getBoolean("aman.pro", false) ?: false
        }.getOrDefault(false)
        proCached = value
        return value
    }

    /**
     * معرّف جهاز ثابت، مش عشوائي كل تشغيل: الكود اللي اتفعّل بيرجع لنفس الجهاز
     * لو المستخدم مسح البيانات أو أعاد التثبيت.
     */
    fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences("aman_device", Context.MODE_PRIVATE)
        prefs.getString("id", null)?.let { return it }
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val id = if (!androidId.isNullOrBlank()) "a-$androidId" else "u-${UUID.randomUUID()}"
        prefs.edit().putString("id", id).apply()
        return id
    }
}
