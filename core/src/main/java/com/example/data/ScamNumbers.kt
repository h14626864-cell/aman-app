package com.example.data

import android.content.Context
import android.telecom.Call
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

data class ScamNumber(val number: String, val reports: Int, val verified: Boolean) {
    /** One person's report is not enough to block somebody's phone. */
    val blockable get() = verified || reports >= 3
}

object ScamNumbers {

    fun isPro(context: Context) = Plan.current(context) != null

    /** للتجربة في نسخة debug بس. */
    fun setPro(context: Context, value: Boolean) = Activation.setLocalPlan(context, if (value) "max" else null)

    /** Egyptian numbers to local form: +20 10... -> 010... */
    fun normalize(raw: String): String {
        var n = raw.mapNotNull { c -> c.digitToIntOrNull()?.toString() }.joinToString("")
        if (n.startsWith("0020")) n = "0" + n.drop(4)
        else if (n.startsWith("20") && n.length >= 11) n = "0" + n.drop(2)
        return n
    }

    private fun parse(text: String): List<ScamNumber> {
        val a = JSONArray(text)
        return (0 until a.length()).map { a.getJSONObject(it).run { ScamNumber(getString("number"), getInt("reports"), getBoolean("verified")) } }
    }

    fun report(raw: String, done: (Boolean) -> Unit) {
        val n = normalize(raw)
        if (n.length !in 5..15) return done(false)
        Supa.rpc("report_number", JSONObject().put("p_token", Account.token).put("p_number", n), { done(true) }, { done(false) })
    }

    fun find(raw: String, result: (ScamNumber?) -> Unit, error: () -> Unit) =
        Supa.rpc("find_number", JSONObject().put("p_number", normalize(raw)), { result(parse(it).firstOrNull()) }, { error() })

    /** Pro sees the latest 500, Lite sees 3. */
    fun latest(pro: Boolean, result: (List<ScamNumber>) -> Unit, error: () -> Unit) =
        Supa.rpc("latest_numbers", JSONObject().put("p_token", Account.token), { result(parse(it)) }, { error() })

    /** Pro only: reject an incoming call from a reported number. Lite rings as usual. */
    fun screen(context: Context, call: Call) {
        @Suppress("DEPRECATION")
        if (Plan.current(context)?.autoReject != true || call.state != Call.STATE_RINGING) return
        val number = call.details?.handle?.schemeSpecificPart ?: return
        val app = context.applicationContext
        find(number, { hit ->
            @Suppress("DEPRECATION")
            if (hit?.blockable == true && call.state == Call.STATE_RINGING) {
                call.reject(false, null)
                Toast.makeText(app, "أمان قفل مكالمة من رقم متبلّغ عنه: $number", Toast.LENGTH_LONG).show()
            }
        }, {})
    }
}
