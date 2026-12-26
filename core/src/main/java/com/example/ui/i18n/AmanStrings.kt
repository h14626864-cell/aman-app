package com.example.ui.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.model.AppLanguage
import java.util.Locale

val LocalAppLanguage = compositionLocalOf { AppLanguage.AR }

/**
 * Concise bilingual helper (Arabic RTL default, English LTR toggle).
 */
fun tr(lang: AppLanguage, ar: String, en: String): String =
    if (lang == AppLanguage.AR) ar else en

/**
 * Resource-backed copy. The app carries its own language switch (LocalAppLanguage), which is not the
 * phone's locale, so plain stringResource() would show the wrong language: these helpers resolve the
 * string against the language the app is set to.
 */
@Composable
fun str(@StringRes id: Int): String = localizedResources().getString(id)

@Composable
fun str(@StringRes id: Int, vararg args: Any): String = localizedResources().getString(id, *args)

/** Same copy, for code that runs outside composition (click handlers, services). */
fun Context.strFor(lang: AppLanguage, @StringRes id: Int, vararg args: Any): String {
    val c = Configuration(resources.configuration)
    c.setLocale(Locale(lang.code))
    return createConfigurationContext(c).resources.getString(id, *args)
}

@Composable
private fun localizedResources(): android.content.res.Resources {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val conf = LocalConfiguration.current
    return remember(lang, conf) {
        val c = Configuration(conf)
        c.setLocale(Locale(lang.code))
        context.createConfigurationContext(c).resources
    }
}

object AmanCopy {

    val enrollmentSentencesAr = listOf(
        "السلام عليكم، أتحدث معك الآن لتسجيل بصمتي الصوتية في تطبيق أمان لحماية مكالماتنا.",
        "اليوم الجو لطيف وهادئ، وسأزور العائلة في المساء بإذن الله بعد انتهاء العمل.",
        "أرقام هاتفي ومعلوماتي الشخصية محفوظة على جهازي فقط ولا أشاركها مع أي جهة خارجية.",
        "إذا اتصلت بك يوماً لطلب أمر مهم أو عاجل، اسألني دائماً عن كلمة الأمان الخاصة بنا.",
        "أحب شرب القهوة في الصباح الباكر والاستماع إلى الأخبار قبل بدء مهام اليوم.",
        "شكراً لاستخدامك أمان، الآن أصبحت نبرة صوتي وإيقاع حديثي محفوظين بدقة على هاتفك."
    )

    val enrollmentSentencesEn = listOf(
        "Hello, I am speaking naturally now to enroll my real voiceprint in Aman to protect our calls.",
        "The weather is calm and pleasant today, and I plan to visit family later this evening after work.",
        "My voice profile stays stored locally on this phone and is never shared with anyone else.",
        "If I ever call you asking for something urgent, always check with our family safe word first.",
        "I enjoy drinking coffee early in the morning and catching up before starting my daily tasks.",
        "Thank you for setting up Aman. My vocal tone, pitch range, and cadence are now safely saved."
    )

    val securityQuestionsAr = listOf(
        "ما اسم أول حيوان أليف أو لقب طفولتي في العائلة؟",
        "ما آخر وجبة أكلناها معاً وأين كانت؟",
        "ما اسم الشارع أو الحي الذي كبرنا فيه؟",
        "عن ماذا تحدثنا في آخر مكالمة حقيقية بيننا؟",
        "ما اسم المطعم المفضل لدينا عندما نخرج معاً؟",
        "من آخر شخص من العائلة زرناه معاً مؤخراً؟",
        "ما اللون المفضل لسيارتي أو هاتفي الحالي؟"
    )

    val securityQuestionsEn = listOf(
        "What was the name of our family pet or my childhood nickname?",
        "What was the last meal we had together and where?",
        "What street or neighborhood did we grow up in?",
        "What did we talk about on our last real phone call?",
        "What is our favorite restaurant when we go out?",
        "Which family member did we visit together most recently?",
        "What color is my car or phone case right now?"
    )
}
