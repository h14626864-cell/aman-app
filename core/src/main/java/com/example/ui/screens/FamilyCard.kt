package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.Family
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.R
import com.example.ui.i18n.str

@Composable
fun FamilyCard() {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(str(R.string.family_link))
    }
    if (!open) return

    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var state by remember { mutableStateOf<Map<*, *>>(emptyMap<Any, Any>()) }
    var message by remember { mutableStateOf("") }
    val show: (Map<*, *>) -> Unit = { state = it; message = ""; if (name.isBlank()) name = it["name"] as? String ?: "" }
    val error: (String) -> Unit = { message = it }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        Family.register(context, null, show, error)
    }

    Dialog(onDismissRequest = { open = false }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(str(R.string.your_name)) }, singleLine = true)
                Button(onClick = { Family.register(context, name, show, error) }) { Text(str(R.string.save_name)) }
                Text(str(R.string.your_code) + (state["code"] ?: "..."), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(code, { code = it }, label = { Text(str(R.string.family_member_s_code)) }, singleLine = true)
                Button(onClick = { Family.call(mapOf("action" to "link", "code" to code.trim()), show, error) }) { Text(str(R.string.link)) }
                (state["family"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().forEach { member ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text((member["name"] as? String).orEmpty().ifBlank { str(R.string.unnamed) }, Modifier.weight(1f))
                        TextButton(onClick = { Family.call(mapOf("action" to "unlink", "other" to member["id"]), show, error) }) {
                            Text(str(R.string.unlink))
                        }
                    }
                }
                if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { open = false }) { Text(str(R.string.back)) }
            }
        }
    }
}

/** Shown during a call: warns every linked family member. */
@Composable
fun FamilyAlertButton(modifier: Modifier = Modifier) {
    val lang = LocalAppLanguage.current
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val sent = str(R.string.family_alerted)
    val label = str(R.string.alert_family)
    Button(
        onClick = {
            sending = true
            Family.call(mapOf("action" to "alert"), { message = sent; sending = false }, { message = it; sending = false })
        },
        enabled = !sending,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = modifier
    ) { Text(message.ifEmpty { label }) }
}
