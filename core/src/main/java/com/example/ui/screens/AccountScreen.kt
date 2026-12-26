package com.example.ui.screens

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.KeywordRisk
import com.example.data.ScamNumbers
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.R
import com.example.ui.i18n.str

@Composable
fun AccountScreen() {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    var editing by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf(com.example.data.AuthStore.profile(context)) }
    if (editing) {
        ProfileEditScreen(
            onDone = { profile = com.example.data.AuthStore.profile(context); editing = false },
            onCancel = { editing = false }
        )
        return
    }
    var words by remember { mutableStateOf(KeywordRisk.all(context)) }
    var word by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf("30") }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(str(R.string.account), style = MaterialTheme.typography.headlineMedium)

            com.example.data.Account.name()?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("account_name"))
            }
            com.example.data.Account.phone()?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("account_phone"))
            }
            val me = profile
            if (me != null && me.name.isNotBlank()) {
                Text(me.name, style = MaterialTheme.typography.titleLarge)
                Text(me.phone)
            }
            OutlinedButton(
                modifier = Modifier.testTag("edit_profile"),
                onClick = { editing = true }
            ) { Text(str(R.string.update_profile)) }

            // لايت: كارت موديل الكلام (١٢٠ ميجا) وبس. برو: كارت الموديل الكبير في الإعدادات.
            if (!com.example.data.Edition.isPro(context)) {
                WhisperDownload()
            }
            if (com.example.data.Edition.isPro(context)) {
                ProCard()
                ProAiCard()
                com.example.ui.screens.ProActivationCard()
            }
            FamilyCard()

            Text(str(R.string.suspicious_keywords), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(word, { word = it }, Modifier.fillMaxWidth().testTag("keyword_input"), singleLine = true,
                label = { Text(str(R.string.word_or_phrase)) })
            OutlinedTextField(percent, { percent = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(str(R.string.suspicion)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(
                modifier = Modifier.testTag("keyword_add"),
                enabled = word.isNotBlank() && percent.toIntOrNull() in 1..100,
                onClick = {
                    KeywordRisk.put(context, word, percent.toInt())
                    words = KeywordRisk.all(context); word = ""
                }
            ) { Text(str(R.string.add)) }
            OutlinedButton(
                modifier = Modifier.fillMaxWidth().testTag("sign_out"),
                onClick = {
                    com.example.data.Account.signOut()
                    com.example.data.AuthStore.signOut(context)
                    (context as? Activity)?.recreate()
                }
            ) { Text(str(R.string.sign_out)) }

            words.forEach { (w, p) ->
                TextButton(onClick = { KeywordRisk.remove(context, w); words = KeywordRisk.all(context) }) {
                    Text("$w — $p%  ✕")
                }
            }
        }
    }
}
