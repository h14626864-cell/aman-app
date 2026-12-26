package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ScamNumber
import com.example.data.ScamNumbers
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.R
import com.example.ui.i18n.str

@Composable
fun ScamNumbersCard() {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val pro = ScamNumbers.isPro(context)

    Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(str(R.string.reported_numbers))
    }
    if (!open) return

    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var list by remember { mutableStateOf(emptyList<ScamNumber>()) }
    val failed = str(R.string.something_went_wrong_check_your_connection)
    val sent = str(R.string.report_saved)
    val notSaved = str(R.string.not_saved_you_may_have_reported_it_already_or_yo)
    val none = str(R.string.no_reports_for_this_number)
    fun load() = ScamNumbers.latest(pro, { list = it }, { message = failed })
    LaunchedEffect(Unit) { load() }

    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(str(R.string.watch_out_for_these_numbers), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(input, { input = it }, label = { Text(str(R.string.phone_number_2)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        ScamNumbers.report(input) { ok -> message = if (ok) sent else notSaved; if (ok) load() }
                    }) { Text(str(R.string.report)) }
                    if (pro) OutlinedButton(onClick = {
                        ScamNumbers.find(input, { hit -> list = listOfNotNull(hit); message = if (hit == null) none else "" }, { message = failed })
                    }) { Text(str(R.string.search)) }
                }
                if (!pro) Text(str(R.string.lite_shows_the_latest_3_search_and_the_full_list))
                if (message.isNotEmpty()) Text(message)
                LazyColumn(Modifier.weight(1f)) {
                    items(list) { item ->
                        ListItem(
                            headlineContent = { Text(item.number) },
                            supportingContent = { Text(str(R.string.reports_item_reports, item.reports) + if (item.verified) " ✓" else "") }
                        )
                    }
                }
                TextButton(onClick = { open = false }) { Text(str(R.string.back)) }
            }
        }
    }
}
