package com.example.data

import android.content.Context
import org.json.JSONObject

/**
 * الحساب: اسم + رقم موبايل (+ تاريخ الميلاد عند إنشاء الحساب). مفيش إيميل ومفيش باسورد.
 * السيرفر بيدّي توكن بعد الدخول، والتطبيق بيحفظه ويعرضه في كل نداء، والسيرفر هو اللي
 * بيتحقق منه ويقرر الخطة — يعني مفيش حاجة بتتقرر من العميل.
 */
object Account {
    private var app: Context? = null

    /** لازم تتنادى مرة عند بداية التطبيق قبل أي قراءة. */
    fun init(c: Context) {
        if (app == null) {
            app = c.applicationContext
            SecureStore.init(c.applicationContext)
        }
    }

    private val prefs
        get() = app!!.getSharedPreferences("aman_account", Context.MODE_PRIVATE)

    /** التوكن في خزنة الـKeystore مش في prefs عادية. */
    val token: String? get() = SecureStore.get("token")
    val signedIn: Boolean get() = !token.isNullOrBlank()
    fun name(): String? = prefs.getString("name", null)
    fun phone(): String? = prefs.getString("phone", null)
    fun dob(): String? = prefs.getString("dob", null)
    fun plan(): String? = prefs.getString("plan", null)

    fun clear() {
        SecureStore.clear()
        prefs.edit().clear().apply()
    }

    private fun save(json: JSONObject) {
        prefs.edit()
            .putString("name", json.optString("name"))
            .putString("phone", json.optString("phone"))
            .putString("dob", json.optString("dob").takeIf { it.isNotBlank() && it != "null" })
            .putString("plan", json.optString("plan").takeIf { it.isNotBlank() && it != "null" })
            .apply()
    }

    fun setPlan(plan: String?) {
        prefs.edit().apply { if (plan.isNullOrBlank()) remove("plan") else putString("plan", plan) }.apply()
    }

    fun signUp(name: String, phone: String, dobIso: String?, onDone: (ok: Boolean, reason: String?) -> Unit) {
        val body = JSONObject().put("p_name", name.trim()).put("p_phone", phone.trim())
        if (dobIso.isNullOrBlank()) body.put("p_dob", JSONObject.NULL) else body.put("p_dob", dobIso)
        call("sign_up", body, onDone)
    }

    fun signIn(name: String, phone: String, onDone: (ok: Boolean, reason: String?) -> Unit) =
        call("sign_in", JSONObject().put("p_name", name.trim()).put("p_phone", phone.trim()), onDone)

    /** عند فتح التطبيق: نتأكد من التوكن وناخد الاسم والخطة من السيرفر. */
    fun restore(onDone: (Boolean) -> Unit) {
        val t = token ?: run { onDone(false); return }
        Supa.rpc(
            "my_account",
            JSONObject().put("p_token", t),
            ok = { text ->
                val json = runCatching { JSONObject(text) }.getOrNull()
                if (json?.optBoolean("ok", false) == true) {
                    save(json)
                    onDone(true)
                } else if (json?.optString("reason") == "signed_out") {
                    // السيرفر نفسه رفض التوكن (اتشال أو انتهى) — ده الحالة الوحيدة اللي بتسجّل خروج.
                    clear()
                    onDone(false)
                } else {
                    // رد مش مفهوم: منسجّلش خروج، بندخّله باللي محفوظ.
                    onDone(signedIn)
                }
            },
            error = { onDone(signedIn) }
        )
    }

    fun signOut() {
        val t = token
        if (t != null) Supa.rpc("sign_out", JSONObject().put("p_token", t), {}, {})
        clear()
    }

    private fun call(fn: String, body: JSONObject, onDone: (ok: Boolean, reason: String?) -> Unit) {
        Supa.rpc(
            fn,
            body,
            ok = { text ->
                val json = runCatching { JSONObject(text) }.getOrNull()
                val token = json?.optString("token").orEmpty()
                if (json?.optBoolean("ok", false) == true && token.isNotBlank()) {
                    save(json)
                    SecureStore.put("token", token)
                    onDone(true, null)
                } else {
                    onDone(false, json?.optString("reason")?.takeIf { it.isNotBlank() } ?: "unknown")
                }
            },
            error = { onDone(false, "network") }
        )
    }
}
