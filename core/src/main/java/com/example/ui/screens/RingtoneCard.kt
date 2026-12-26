package com.example.ui.screens

import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.service.CallRinger
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.R
import com.example.ui.i18n.str

/**
 * قسم الرنين: أي نغمة شغالة، تجربتها فورًا، والاهتزاز.
 *
 * الأهم إن الشاشة تقول الحقيقة: لو أمان هو الهاتف الأساسي فالنظام هو اللي بيرن،
 * ولو مش كده فالرنة الاحتياطية بتاعة أمان هي اللي بتشتغل، وبنعرض زر يظبط ده.
 */
@Composable
fun RingtoneCard() {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    var state by remember { mutableStateOf(CallRinger.state(context)) }
    var expanded by remember { mutableStateOf(false) }

    val tones = remember {
        val mgr = RingtoneManager(context)
        mgr.setType(RingtoneManager.TYPE_RINGTONE)
        (0 until minOf(mgr.cursor.count, 12)).mapNotNull { i ->
            val uri = runCatching { mgr.getRingtoneUri(i) }.getOrNull()
            val title = runCatching { mgr.getRingtone(i)?.getTitle(context) }.getOrNull()
            if (uri == null) null else uri to (title ?: "نغمة ${i + 1}")
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("ringtone_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(str(R.string.ringtone), style = MaterialTheme.typography.titleMedium)

        Text(
            text = if (state.isDefaultDialer) {
                str(R.string.system_ringtone_aman_is_the_default_phone_app)
            } else {
                str(R.string.aman_s_fallback_ringtone)
            },
            style = MaterialTheme.typography.bodyMedium
        )

        if (!state.isDefaultDialer) {
            Text(
                str(R.string.make_aman_the_default_phone_app_so_the_system_ri),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                modifier = Modifier.testTag("ringtone_set_default"),
                onClick = {
                    val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                    runCatching { context.startActivity(intent) }
                }
            ) { Text(str(R.string.set_aman_as_default)) }
        }

        Text(
            str(R.string.ringtone_2) + (state.ringtoneName ?: str(R.string.system_default)),
            style = MaterialTheme.typography.bodySmall
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                modifier = Modifier.testTag("ringtone_preview"),
                onClick = { CallRinger.preview(context, CallRinger.selectedUri(context)) }
            ) { Text(str(R.string.test)) }
            OutlinedButton(
                modifier = Modifier.testTag("ringtone_choose"),
                onClick = { expanded = !expanded }
            ) { Text(if (expanded) str(R.string.close) else str(R.string.change_ringtone)) }
        }

        if (expanded) {
            tones.forEach { (uri: Uri, title: String) ->
                TextButton(
                    modifier = Modifier.fillMaxWidth().testTag("ringtone_option"),
                    onClick = {
                        CallRinger.setRingtone(context, uri)
                        state = CallRinger.state(context)
                        CallRinger.preview(context, uri)
                        expanded = false
                    }
                ) { Text(title, modifier = Modifier.fillMaxWidth()) }
            }
            TextButton(onClick = { CallRinger.setRingtone(context, null); state = CallRinger.state(context) }) {
                Text(str(R.string.use_system_default))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(str(R.string.vibrate_with_the_ring))
            Switch(
                checked = state.vibrationEnabled,
                modifier = Modifier.testTag("ringtone_vibrate"),
                onCheckedChange = {
                    CallRinger.setVibrationEnabled(context, it)
                    state = CallRinger.state(context)
                }
            )
        }
        OutlinedButton(
            modifier = Modifier.testTag("ringtone_vibrate_test"),
            onClick = {
                CallRinger.setVibrationEnabled(context, true)
                CallRinger.preview(context, null)
            }
        ) { Text(str(R.string.test_vibration)) }

        if (state.ringerMode == AudioManager.RINGER_MODE_SILENT || state.dndActive) {
            Text(
                str(R.string.the_phone_is_silent_or_in_do_not_disturb_so_noth),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
