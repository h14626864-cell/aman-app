package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ScamNumbers
import com.example.scam.LlmProvider
import com.example.scam.SecureKeys
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.R
import com.example.ui.i18n.str

/**
 * إعدادات تحليل المكالمة بالموديل. دي جزء من Pro، ومكانها تحت الخطة في تبويب الحساب.
 * المستخدم Lite مش بيشوف أي حاجة عن الموديلات أو المفاتيح: عنده كلماته بس ونسبة الشك.
 */
@Composable
fun ProAiCard() {
    val context = LocalContext.current
    if (!ScamNumbers.isPro(context)) return

    val lang = LocalAppLanguage.current
    val prefs = remember { context.getSharedPreferences("aman_ai", Context.MODE_PRIVATE) }
    var provider by remember {
        mutableStateOf(runCatching { LlmProvider.valueOf(prefs.getString("provider", null) ?: LlmProvider.GEMINI.name) }
            .getOrDefault(LlmProvider.GEMINI))
    }
    var model by remember { mutableStateOf(prefs.getString("model", null) ?: provider.defaultModel) }
    var customUrl by remember { mutableStateOf(prefs.getString("url", "").orEmpty()) }
    var keyInput by remember { mutableStateOf("") }
    var savedKey by remember { mutableStateOf(SecureKeys.has(context, provider.name)) }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("pro_ai_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(str(R.string.model_analysis), style = MaterialTheme.typography.titleMedium)
        Text(
            str(R.string.the_call_transcript_goes_to_the_provider_you_pic),
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LlmProvider.entries.take(3).forEach { p ->
                FilterChip(
                    selected = provider == p,
                    onClick = {
                        provider = p
                        model = p.defaultModel
                        prefs.edit().putString("provider", p.name).putString("model", p.defaultModel).apply()
                        savedKey = SecureKeys.has(context, p.name)
                    },
                    label = { Text(p.label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LlmProvider.entries.drop(3).forEach { p ->
                FilterChip(
                    selected = provider == p,
                    onClick = {
                        provider = p
                        model = p.defaultModel
                        prefs.edit().putString("provider", p.name).putString("model", p.defaultModel).apply()
                        savedKey = SecureKeys.has(context, p.name)
                    },
                    label = { Text(p.label) }
                )
            }
        }
        OutlinedTextField(
            value = model,
            onValueChange = { model = it; prefs.edit().putString("model", it).apply() },
            label = { Text(str(R.string.model_id)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (provider == LlmProvider.CUSTOM) {
            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it; prefs.edit().putString("url", it).apply() },
                label = { Text(str(R.string.endpoint_url)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = { Text(str(R.string.api_key)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (keyInput.isNotBlank()) {
                        SecureKeys.save(context, provider.name, keyInput.trim())
                        savedKey = true
                        keyInput = ""
                    }
                },
                enabled = keyInput.isNotBlank(),
                modifier = Modifier.weight(1f)
            ) { Text(str(R.string.save_key)) }
            if (savedKey) {
                TextButton(onClick = { SecureKeys.clear(context, provider.name); savedKey = false }) {
                    Text(str(R.string.clear))
                }
            }
        }
        Text(
            if (savedKey) str(R.string.the_key_is_stored_encrypted_on_this_device)
            else str(R.string.no_key_saved),
            style = MaterialTheme.typography.bodySmall
        )
    }
}
