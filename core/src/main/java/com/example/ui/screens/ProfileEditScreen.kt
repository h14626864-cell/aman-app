package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.data.AuthStore
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.PaperPalette
import com.example.R
import com.example.ui.i18n.str
import com.example.ui.i18n.strFor

/**
 * تعديل بيانات الحساب: نفس الحقول اللي اتسجلت وقت إنشاء الحساب، بنفس التحقق.
 * دي بتحل محل معالج التسجيل القديم اللي كان بيفتح من «تحديث البيانات».
 */
@Composable
fun ProfileEditScreen(onDone: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val stored = remember { AuthStore.profile(context) }
    val parts = remember { stored?.birthDate?.split("-").orEmpty() }

    var name by remember { mutableStateOf(stored?.name.orEmpty()) }
    var phone by remember { mutableStateOf(stored?.phone.orEmpty()) }
    var year by remember { mutableStateOf(parts.getOrNull(0).orEmpty()) }
    var month by remember { mutableStateOf(parts.getOrNull(1).orEmpty()) }
    var day by remember { mutableStateOf(parts.getOrNull(2).orEmpty()) }
    var gender by remember { mutableStateOf(stored?.gender.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = PaperPalette.paper,
        unfocusedContainerColor = PaperPalette.paper,
        focusedTextColor = PaperPalette.ink,
        unfocusedTextColor = PaperPalette.ink,
        focusedLabelColor = PaperPalette.inkFaint,
        unfocusedLabelColor = PaperPalette.inkFaint,
        focusedBorderColor = PaperPalette.red,
        unfocusedBorderColor = PaperPalette.inkFaint,
        cursorColor = PaperPalette.red
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperPalette.kraft)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            str(R.string.my_details),
            style = MaterialTheme.typography.headlineMedium,
            color = PaperPalette.ink
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = { Text(str(R.string.name)) },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("edit_name")
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it; error = null },
            label = { Text(str(R.string.phone)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            // الأرقام LTR جوه واجهة عربية، وإلا علامة + بتقفز لآخر الرقم
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("edit_phone")
        )

        Text(str(R.string.date_of_birth), color = PaperPalette.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = day, onValueChange = { day = it.filter(Char::isDigit).take(2); error = null },
                label = { Text(str(R.string.day)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, colors = fieldColors,
                modifier = Modifier.weight(1f).testTag("edit_day")
            )
            OutlinedTextField(
                value = month, onValueChange = { month = it.filter(Char::isDigit).take(2); error = null },
                label = { Text(str(R.string.month)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, colors = fieldColors,
                modifier = Modifier.weight(1f).testTag("edit_month")
            )
            OutlinedTextField(
                value = year, onValueChange = { year = it.filter(Char::isDigit).take(4); error = null },
                label = { Text(str(R.string.year)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, colors = fieldColors,
                modifier = Modifier.weight(1.3f).testTag("edit_year")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("male" to str(R.string.male), "female" to str(R.string.female)).forEach { (key, label) ->
                if (gender == key) {
                    Button(
                        onClick = { gender = key; error = null },
                        modifier = Modifier.weight(1f).testTag("edit_gender_$key")
                    ) { Text("✓ $label") }
                } else {
                    OutlinedButton(
                        onClick = { gender = key; error = null },
                        modifier = Modifier.weight(1f).testTag("edit_gender_$key"),
                        border = BorderStroke(1.dp, PaperPalette.inkFaint)
                    ) { Text(label, color = PaperPalette.ink) }
                }
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

        Button(
            modifier = Modifier.fillMaxWidth().testTag("edit_save"),
            onClick = {
                if (!AuthStore.validName(name)) {
                    error = context.strFor(lang, R.string.enter_your_name_at_least_2_letters)
                    return@Button
                }
                val normalized = AuthStore.normalizePhone(phone)
                if (normalized == null) {
                    error = context.strFor(lang, R.string.that_phone_number_is_not_valid)
                    return@Button
                }
                val birth = AuthStore.validBirth(year.toIntOrNull() ?: 0, month.toIntOrNull() ?: 0, day.toIntOrNull() ?: 0)
                if (birth == null) {
                    error = context.strFor(lang, R.string.that_date_of_birth_is_not_valid)
                    return@Button
                }
                if (gender.isBlank()) {
                    error = context.strFor(lang, R.string.choose_your_gender)
                    return@Button
                }
                AuthStore.save(
                    context,
                    AuthStore.Profile(name.trim(), normalized, birth.toString(), gender, stored?.verified ?: false)
                )
                onDone()
            }
        ) { Text(str(R.string.save)) }

        OutlinedButton(modifier = Modifier.fillMaxWidth().testTag("edit_cancel"), onClick = onCancel) {
            Text(str(R.string.cancel_2), color = PaperPalette.ink)
        }
    }
}
