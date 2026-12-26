package com.example.data

import android.content.Context
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * حساب المستخدم: الاسم، الموبايل، تاريخ الميلاد، النوع.
 *
 * الدخول بالموبايل فقط (من غير باسورد) زي ما اتطلب. لكن تفعيل الدخول بالموبايل
 * في Supabase محتاج مزوّد SMS، والپروچكت الحالي فيه phone = false، فالتفعيل ده
 * محتاج إعداد في الداشبورد الأول (شوف OTP_ENABLED تحت).
 */
object AuthStore {
    /**
     * التحقق بكود SMS: المستخدم قرر إنه مش مطلوب، فالقيمة دي false بشكل دائم ومفيش أي
     * أثر ليها في الشاشة. المسار سايبه هنا عشان لو رجع في القرار يتحول لـtrue
     * ويتضاف استدعاء Supabase phone OTP في AuthScreen قبل الحفظ، من غير إعادة كتابة.
     */
    const val OTP_ENABLED = false

    private fun prefs(c: Context) = c.getSharedPreferences("aman_auth", Context.MODE_PRIVATE)

    data class Profile(val name: String, val phone: String, val birthDate: String, val gender: String, val verified: Boolean)

    fun profile(c: Context): Profile? {
        val p = prefs(c)
        val name = p.getString("name", null) ?: return null
        val phone = p.getString("phone", null) ?: return null
        return Profile(
            name = name,
            phone = phone,
            birthDate = p.getString("birth", "").orEmpty(),
            gender = p.getString("gender", "").orEmpty(),
            verified = p.getBoolean("verified", false)
        )
    }

    fun hasProfile(c: Context) = profile(c) != null

    fun save(c: Context, profile: Profile) = prefs(c).edit()
        .putString("name", profile.name)
        .putString("phone", profile.phone)
        .putString("birth", profile.birthDate)
        .putString("gender", profile.gender)
        .putBoolean("verified", profile.verified)
        .apply()

    fun signOut(c: Context) = prefs(c).edit().clear().apply()

    /** موبايل مصري: 01xxxxxxxxx أو +201xxxxxxxxx أو 00201... -> +20xxxxxxxxxx */
    fun normalizePhone(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        val n = when {
            digits.startsWith("0020") -> digits.drop(4)
            digits.startsWith("20") -> digits.drop(2)
            digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
        if (n.length != 10 || !n.startsWith("1")) return null
        return "+20$n"
    }

    /** تاريخ ميلاد حقيقي، والسن 13 على الأقل. */
    fun validBirth(year: Int, month: Int, day: Int): LocalDate? {
        val d = try {
            LocalDate.of(year, month, day)
        } catch (e: DateTimeParseException) {
            return null
        } catch (e: java.time.DateTimeException) {
            return null
        }
        val age = java.time.Period.between(d, LocalDate.now()).years
        return if (age in 13..120) d else null
    }

    fun validName(raw: String): Boolean = raw.trim().length in 2..60
}
