package com.example.data

import android.content.Context
import org.json.JSONObject

/** تفعيل نسخة Pro بكود من الأدمن، والتحقق من الخطة المحفوظة عند كل تشغيل. */
object Activation {
    private const val PREFS = "aman_activation"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** الخطة المفعّلة على الجهاز، أو null. */
    fun plan(context: Context): String? = prefs(context).getString("plan", null)

    fun isActive(context: Context): Boolean = plan(context) != null

    /** بتتثبت من الجلسة المحفوظة عند الفتح، قبل ما السيرفر يرد. */
    fun setLocalPlan(context: Context, plan: String?) = save(context, plan)

    private fun save(context: Context, plan: String?) {
        prefs(context).edit().apply {
            if (plan.isNullOrBlank()) remove("plan") else putString("plan", plan)
        }.apply()
    }

    /**
     * يبعت الكود للسيرفر. النتيجة: ok=true لو اتفعّل، وإلا رسالة سبب جاهزة للعرض.
     * السبب بييجي من السيرفر: unknown / redeemed / bad_code.
     */
    fun redeem(context: Context, code: String, onDone: (ok: Boolean, reason: String?) -> Unit) {
        val token = Account.token
        if (token == null) {
            onDone(false, "signed_out")
            return
        }
        val body = JSONObject()
            .put("p_token", token)
            .put("p_code", code.trim())
            .put("p_device", Edition.deviceId(context))
        Supa.rpc(
            "redeem_code",
            body,
            ok = { text ->
                val json = runCatching { JSONObject(text) }.getOrNull()
                val valid = json?.optBoolean("valid", false) ?: false
                if (valid) {
                    val plan = json?.optString("plan")?.takeIf { it.isNotBlank() } ?: "pro"
                    save(context, plan)
                    Account.setPlan(plan)
                    onDone(true, null)
                } else {
                    onDone(false, json?.optString("reason")?.takeIf { it.isNotBlank() })
                }
            },
            error = { onDone(false, "network") }
        )
    }

    /** بعد إعادة التثبيت: يسأل السيرفر عن خطة المستخدم الحالي ويثبتها محلياً. */
    fun refresh(context: Context, onDone: (String?) -> Unit = {}) {
        val token = Account.token ?: run { save(context, null); onDone(null); return }
        Supa.rpc(
            "my_plan",
            JSONObject().put("p_token", token),
            ok = { text ->
                val plan = runCatching { JSONObject("{\"p\":$text}").optString("p") }.getOrNull()
                    ?.takeIf { it.isNotBlank() && it != "null" }
                save(context, plan)
                Account.setPlan(plan)
                onDone(plan)
            },
            error = { onDone(plan(context)) }
        )
    }
}
