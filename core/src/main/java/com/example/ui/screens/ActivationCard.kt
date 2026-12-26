package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Activation
import com.example.ui.i18n.str
import com.example.ui.theme.PaperPalette

/**
 * تفعيل النسخة بكود من الأدمن. النسخة بتفضل مفعّلة على نفس الجهاز بعد إعادة التثبيت،
 * لأن الكود مرتبط بمعرّف الجهاز على السيرفر.
 */
@Composable
fun ProActivationCard() {
    val context = LocalContext.current
    var active by remember { mutableStateOf(Activation.isActive(context)) }
    var plan by remember { mutableStateOf(Activation.plan(context)) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorLine by remember { mutableStateOf<String?>(null) }
    var doneLine by remember { mutableStateOf<String?>(null) }
    // النصوص بتتحل بره الـ callback: جوه onClick مفيش composition.
    val msgOk = str(R.string.activation_ok)
    val msgBad = str(R.string.activation_bad)
    val msgUsed = str(R.string.activation_used)
    val msgNet = str(R.string.activation_network)
    val msgSignedOut = str(R.string.activation_signed_out)

    Column(
        modifier = Modifier.fillMaxWidth().testTag("activation_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(str(R.string.activation_title), style = MaterialTheme.typography.titleMedium)
            Text(
                if (active) str(R.string.activation_status_active, plan ?: "pro")
                else str(R.string.activation_status_inactive),
                style = MaterialTheme.typography.labelLarge,
                color = if (active) PaperPalette.green else MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("activation_status")
            )
        }

        if (!active) {
            Text(
                str(R.string.activation_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase(); errorLine = null },
                modifier = Modifier.fillMaxWidth().testTag("activation_input"),
                singleLine = true,
                label = { Text(str(R.string.activation_code_label)) }
            )
            Button(
                modifier = Modifier.fillMaxWidth().testTag("activation_button"),
                enabled = !busy && code.trim().length >= 4,
                onClick = {
                    busy = true
                    errorLine = null
                    doneLine = null
                    Activation.redeem(context, code) { ok, reason ->
                        busy = false
                        if (ok) {
                            active = true
                            plan = Activation.plan(context)
                            doneLine = msgOk
                            code = ""
                        } else {
                            errorLine = when (reason) {
                                "redeemed" -> msgUsed
                                "unknown", "bad_code" -> msgBad
                                "signed_out" -> msgSignedOut
                                else -> msgNet
                            }
                        }
                    }
                }
            ) { Text(if (busy) str(R.string.activation_checking) else str(R.string.activation_button)) }
        } else {
            Text(
                str(R.string.activation_restore_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        errorLine?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("activation_error"))
        }
        doneLine?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = PaperPalette.green,
                modifier = Modifier.testTag("activation_done"))
        }
    }
}
