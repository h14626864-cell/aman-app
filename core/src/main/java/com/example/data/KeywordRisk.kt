package com.example.data

import android.content.Context

/**
 * كلمات الشك: كلمة -> نسبة. النتيجة = أعلى نسبة بين الكلمات اللي اتقالت فعلًا.
 *
 * المطابقة متسامحة مع العربية، لأن المطابقة الحرفية كانت بتفلت كلام حقيقي:
 *  - التشكيل والتطويل بيتشالوا (فِلُوس == فلوس)
 *  - الهمزات بتتوحد (أ إ آ -> ا) والى والة بيتوحدوا
 *  - «ال» التعريف بتتشال من أول الكلمة
 *  - لواحق الملك والجمع بتتقبل (حساب -> حسابك، محفظة -> محفظتهم)
 *  - ومفيش مطابقة من غير اللواحق دي، عشان «سري» ماتطابقش «سريع»
 */
object KeywordRisk {
    private fun prefs(c: Context) = c.getSharedPreferences("aman_keywords", Context.MODE_PRIVATE)

    fun all(c: Context): Map<String, Int> = prefs(c).all.mapNotNull { (k, v) -> (v as? Int)?.let { k to v } }.toMap()
    fun put(c: Context, word: String, percent: Int) = prefs(c).edit().putInt(word.trim(), percent.coerceIn(1, 100)).apply()
    fun remove(c: Context, word: String) = prefs(c).edit().remove(word).apply()

    /** اللواحق اللي بتتقبل بعد الكلمة: ملكية، جمع، تأنيث. */
    private val SUFFIXES = listOf(
        "ها", "هم", "هن", "كم", "كن", "نا", "ني", "ه", "ك", "ي",
        "ات", "ون", "ين", "ان", "تين", "تان", "يه", "ية",
        "اتك", "اته", "اتها", "اتهم", "اتنا", "تهم", "تها", "تنا", "تك"
    )

    /** «ال» و«و» و«ب» و«ل» و«ف» اللي بتلزق في أول الكلمة. */
    private val PREFIXES = listOf("وال", "بال", "كال", "فال", "لل", "ال", "و", "ب", "ل", "ف")

    fun normalize(s: String): String = s.lowercase()
        .replace(Regex("[\\u064B-\\u0652\\u0640\\u0670]"), "")   // تشكيل وتطويل
        .replace(Regex("[أإآٱ]"), "ا")
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    private fun tokens(s: String): List<String> = normalize(s).split(' ').filter { it.isNotEmpty() }

    /** بيشيل «ال» وأخواتها من أول الكلمة. */
    private fun stripPrefix(t: String): String {
        for (p in PREFIXES) {
            if (t.length > p.length + 1 && t.startsWith(p)) return t.substring(p.length)
        }
        return t
    }

    /** كلمة واحدة من النص تقابل كلمة من الكلمة المفتاحية؟ */
    private fun tokenMatches(textToken: String, keywordToken: String): Boolean {
        if (textToken == keywordToken) return true
        val bare = stripPrefix(textToken)
        if (bare == keywordToken) return true
        // «محفظة» في الإضافة بتبقى «محفظتهم»: الهاء بتتحول تاء
        if (keywordToken.endsWith("ه")) {
            val stem = keywordToken.dropLast(1)
            if (bare.startsWith(stem)) {
                val tail = bare.removePrefix(stem)
                if (tail.startsWith("ت") && tail.substring(1) in SUFFIXES) return true
            }
        }
        if (!bare.startsWith(keywordToken)) return false
        val rest = bare.removePrefix(keywordToken)
        if (rest in SUFFIXES) return true
        // «محفظتهم» = محفظ + ت + هم: التاء اللي جوه الإضافة
        if (rest.startsWith("ت") && rest.substring(1) in SUFFIXES) return true
        return false
    }

    /** الكلمة المفتاحية كلها (ممكن تكون أكتر من كلمة) ظهرت في النص؟ */
    fun matches(transcript: String, keyword: String): Boolean {
        val kw = tokens(keyword)
        if (kw.isEmpty()) return false
        val text = tokens(transcript)
        if (text.isEmpty()) return false
        var i = 0
        while (i + kw.size <= text.size) {
            var ok = true
            for (j in kw.indices) {
                if (!tokenMatches(text[i + j], kw[j])) { ok = false; break }
            }
            if (ok) return true
            i++
        }
        return false
    }

    fun score(transcript: String, words: Map<String, Int>): Int =
        words.entries.filter { matches(transcript, it.key) }.maxOfOrNull { it.value } ?: 0
}
