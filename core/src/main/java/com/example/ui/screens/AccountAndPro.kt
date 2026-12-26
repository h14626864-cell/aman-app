package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ScamNumbers
import com.example.ui.components.PaperBackground
import com.example.ui.components.TornCtaButton
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.KufamFamily
import com.example.ui.theme.PaperPalette
import java.util.Calendar
import com.example.R
import com.example.ui.i18n.str

@Composable
private fun FullPage(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        PaperBackground(modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content
            )
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, fontFamily = KufamFamily, fontWeight = FontWeight.Black, fontSize = 26.sp, color = PaperPalette.ink)

/** First run: phone, name, birth date and gender, then the Pro offer. */
@Composable
fun AccountGate() {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val prefs = remember { context.getSharedPreferences("aman_account", Context.MODE_PRIVATE) }
    var done by remember { mutableStateOf(prefs.getBoolean("done", false)) }
    var offer by rememberSaveable { mutableStateOf(false) }
    if (offer) ProScreen { offer = false }
    if (done) return

    var step by rememberSaveable { mutableIntStateOf(0) }
    var phone by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var birth by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableIntStateOf(0) }
    var gender by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    fun pickDate() {
        val now = Calendar.getInstance()
        DatePickerDialog(context, { _, y, m, d ->
            birth = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d)
            val beforeBirthday = now.get(Calendar.MONTH) < m || (now.get(Calendar.MONTH) == m && now.get(Calendar.DAY_OF_MONTH) < d)
            age = now.get(Calendar.YEAR) - y - if (beforeBirthday) 1 else 0
        }, 2000, 0, 1).apply { datePicker.maxDate = now.timeInMillis }.show()
    }

    fun save() {
        saving = true
        failed = false
        val body = org.json.JSONObject()
            .put("p_phone", ScamNumbers.normalize(phone)).put("p_name", name.trim())
            .put("p_birth", birth).put("p_gender", gender)
        com.example.data.Supa.rpc("save_profile", body, {
            prefs.edit().putBoolean("done", true)
                .putString("name", name.trim()).putString("phone", ScamNumbers.normalize(phone)).apply()
            offer = true
            done = true
        }, { saving = false; failed = true })
    }

    FullPage(onBack = { if (step > 0) step-- }) {
        LinearProgressIndicator(progress = { (step + 1) / 3f }, modifier = Modifier.fillMaxWidth())
        val valid = when (step) {
            0 -> ScamNumbers.normalize(phone).matches(Regex("01[0125][0-9]{8}"))
            1 -> name.trim().length in 2..40
            else -> birth.isNotEmpty() && gender.isNotEmpty()
        }
        when (step) {
            0 -> {
                Title(str(R.string.your_mobile_number))
                OutlinedTextField(phone, { phone = it }, placeholder = { Text("01xxxxxxxxx") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            }
            1 -> {
                Title(str(R.string.what_is_your_name))
                OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            else -> {
                Title(str(R.string.birth_date_and_gender))
                OutlinedButton(onClick = ::pickDate, modifier = Modifier.fillMaxWidth()) {
                    Text(if (birth.isEmpty()) str(R.string.pick_your_birth_date) else birth)
                }
                if (birth.isNotEmpty()) Text(str(R.string.age_age, age), color = PaperPalette.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(gender == "male", { gender = "male" }, { Text(str(R.string.male)) })
                    FilterChip(gender == "female", { gender = "female" }, { Text(str(R.string.female)) })
                }
            }
        }
        if (saving) Text(str(R.string.saving_make_sure_you_are_online), color = PaperPalette.ink)
        if (failed) Text(str(R.string.could_not_save_try_again), color = PaperPalette.ink)
        if (valid && !saving) {
            TornCtaButton(text = str(R.string.next), onClick = { if (step < 2) step++ else save() }, modifier = Modifier.fillMaxWidth())
        }
    }
    BackHandler(enabled = step > 0) { step-- }
}

@Composable
fun ProScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var pro by remember { mutableStateOf(ScamNumbers.isPro(context)) }
    var soon by remember { mutableStateOf(false) }
    FullPage(onBack = onClose) {
        ProPageContent(
            pro = pro,
            soon = soon,
            onSubscribe = {
                // TODO: start the Play Billing purchase here.
                if (com.example.BuildConfig.DEBUG) { ScamNumbers.setPro(context, true); pro = true } else soon = true
            },
            onBackToLite = { ScamNumbers.setPro(context, false); pro = false },
            onClose = onClose
        )
    }
}

/**
 * صفحة Pro: جدول واضح بين Lite و Pro، وعمود Pro هو اللي بيشد العين، وزر واحد أساسي.
 *
 * كل لون هنا من أدوار الثيم (primary / surface / onSurface / primaryContainer) عشان يفضل مقروء
 * في الفاتح والغامق، ومفيش لون مكتوب بالإيد.
 */
@Composable
fun ProPageContent(
    pro: Boolean,
    soon: Boolean,
    onSubscribe: () -> Unit,
    onBackToLite: () -> Unit,
    onClose: () -> Unit
) {
    val current = com.example.data.Plan.current(LocalContext.current)
    Title(str(R.string.aman_pro))
    com.example.data.Plan.entries.forEach { plan ->
        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (plan == current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("${plan.title} • ${plan.price} ج.م / شهر", style = MaterialTheme.typography.titleMedium)
                plan.features().forEach { Text("✓ $it") }
                if (plan == current) Text("باقتك الحالية")
            }
        }
    }
    Text("للاشتراك، فعّل كود الباقة من صفحة الحساب.")
    if (com.example.BuildConfig.DEBUG) {
        androidx.compose.material3.TextButton(onClick = if (pro) onBackToLite else onSubscribe) {
            Text(if (pro) "إلغاء (debug)" else "تجربة (debug)")
        }
    }
}

@Composable
fun ProCard() {
    val lang = LocalAppLanguage.current
    var open by remember { mutableStateOf(false) }
    Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(str(R.string.pro_features)) }
    if (open) ProScreen { open = false }
}
