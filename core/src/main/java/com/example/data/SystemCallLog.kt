package com.example.data

import android.content.Context
import android.provider.CallLog
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager

/**
 * سجل المكالمات بتاع الموبايل نفسه.
 *
 * ليه ده موجود: أمان بيشوف المكالمة بس لما يكون هو تطبيق الاتصال الافتراضي، لأن الـ InCallService
 * بيتبعت له وقتها بس. لو المستخدم اتصل من تطبيق الموبايل، مفيش أي نداء بيوصل لأمان، فمفيش صف
 * بيتكتب في call_records والمكالمة كانت بتختفي من «الأخيرة». ده بيقرأ السجل عشان المكالمة تبان،
 * ويتكتب جنبها إنها مش متسجلة.
 */
data class SystemCall(
    val number: String,
    val name: String,
    val atMillis: Long,
    val durationSec: Int,
    val isIncoming: Boolean
)

object SystemCallLog {

    fun hasPermission(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CALL_LOG
    ) == PackageManager.PERMISSION_GRANTED

    fun recent(context: Context, limit: Int = 100): List<SystemCall> {
        if (!hasPermission(context)) return emptyList()
        val out = ArrayList<SystemCall>()
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION,
                    CallLog.Calls.TYPE
                ),
                null,
                null,
                CallLog.Calls.DATE + " DESC"
            )?.use { cursor ->
                while (cursor.moveToNext() && out.size < limit) {
                    val number = cursor.getString(0).orEmpty()
                    if (number.isBlank()) continue
                    val type = cursor.getInt(4)
                    // المكالمات المرفوضة والمسجلة في البريد الصوتي مش مكالمات حقيقية.
                    if (type == CallLog.Calls.REJECTED_TYPE || type == CallLog.Calls.VOICEMAIL_TYPE) continue
                    out.add(
                        SystemCall(
                            number = number,
                            name = cursor.getString(1).orEmpty(),
                            atMillis = cursor.getLong(2),
                            durationSec = cursor.getInt(3),
                            isIncoming = type == CallLog.Calls.INCOMING_TYPE
                        )
                    )
                }
            }
        }
        return out
    }
}
