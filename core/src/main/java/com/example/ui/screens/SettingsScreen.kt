package com.example.ui.screens

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.adb.AdbStage
import com.example.adb.AdbWirelessManager
import com.example.model.AmanSettings
import com.example.model.AppLanguage
import com.example.model.MicTestStatus
import com.example.model.SensitivityLevel
import com.example.model.ThemeMode
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass

import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import java.util.Locale
import com.example.R
import com.example.ui.i18n.str

@Composable
fun SettingsScreen(
    settings: AmanSettings,
    isDefaultDialer: Boolean,
    onRefreshDefaultDialer: () -> Unit,
    denoiserEngine: Pair<String, Boolean>,
    verifierEngine: Pair<String, Boolean>,
    pyvoEngine: Pair<String, Boolean> = "pyvo 1.7 (not loaded)" to false,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetFamilySafeWord: (String) -> Unit,
    onSetSensitivity: (SensitivityLevel) -> Unit,
    onSetLiveNotesEnabled: (Boolean) -> Unit,
    onOpenMicTest: () -> Unit,
    onOpenDemoMode: () -> Unit,
    onOpenTestLab: () -> Unit = {},
    onOpenAudioRoute: () -> Unit = {},
    onDeleteAllVoiceData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val context = LocalContext.current

    var safeWordInput by remember { mutableStateOf(settings.familySafeWord) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(settings.familySafeWord) {
        if (safeWordInput != settings.familySafeWord) {
            safeWordInput = settings.familySafeWord
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshDefaultDialer()
    }

    fun launchDialerRoleRequest() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                    !rm.isRoleHeld(RoleManager.ROLE_DIALER)
                ) {
                    roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                }
            } else {
                @Suppress("DEPRECATION")
                val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(
                    TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME,
                    context.packageName
                )
                roleLauncher.launch(intent)
            }
        } catch (_: Exception) {
            onRefreshDefaultDialer()
        }
    }

    val dialerPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Android may reject ROLE_DIALER until the sensitive phone permissions
        // are granted, so always request the role only after this callback.
        launchDialerRoleRequest()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = str(R.string.settings_privacy),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Language & Theme Glass Card
        LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = str(R.string.language_appearance),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SegmentedGlassOption(
                        label = "العربية (RTL)",
                        selected = settings.language == AppLanguage.AR,
                        onClick = { onSetLanguage(AppLanguage.AR) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lang_arabic_button")
                    )
                    SegmentedGlassOption(
                        label = "English (LTR)",
                        selected = settings.language == AppLanguage.EN,
                        onClick = { onSetLanguage(AppLanguage.EN) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lang_english_button")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SegmentedGlassOption(
                        label = str(R.string.dark),
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { onSetThemeMode(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f).testTag("theme_dark_button")
                    )
                    SegmentedGlassOption(
                        label = str(R.string.light),
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f).testTag("theme_light_button")
                    )
                    SegmentedGlassOption(
                        label = str(R.string.system),
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f).testTag("theme_system_button")
                    )
                }
            }
        }

        // Family Safe Word Card
        LiquidGlassCard(cornerRadius = 24.dp, accentTint = glass.listening, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = glass.listening, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str(R.string.family_safe_word),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = str(R.string.a_secret_word_shared_with_family_shown_as_a_quic),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = safeWordInput,
                        onValueChange = { safeWordInput = it },
                        singleLine = true,
                        placeholder = { Text(str(R.string.e_g_blue_cedar)) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("family_safe_word_input")
                    )
                    Button(
                        onClick = { onSetFamilySafeWord(safeWordInput) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("save_safe_word_button")
                    ) {
                        Text(str(R.string.save))
                    }
                }
            }
        }

        // Detection Sensitivity & Live Notes
        LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = str(R.string.detection_sensitivity),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SegmentedGlassOption(
                        label = str(R.string.low),
                        selected = settings.sensitivity == SensitivityLevel.LOW,
                        onClick = { onSetSensitivity(SensitivityLevel.LOW) },
                        modifier = Modifier.weight(1f).testTag("sensitivity_low")
                    )
                    SegmentedGlassOption(
                        label = str(R.string.balanced),
                        selected = settings.sensitivity == SensitivityLevel.BALANCED,
                        onClick = { onSetSensitivity(SensitivityLevel.BALANCED) },
                        modifier = Modifier.weight(1f).testTag("sensitivity_balanced")
                    )
                    SegmentedGlassOption(
                        label = str(R.string.high),
                        selected = settings.sensitivity == SensitivityLevel.HIGH,
                        onClick = { onSetSensitivity(SensitivityLevel.HIGH) },
                        modifier = Modifier.weight(1f).testTag("sensitivity_high")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = str(R.string.live_call_notes),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = str(R.string.show_short_calm_timestamped_bubbles_during_calls),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.subtleText
                        )
                    }
                    Switch(
                        checked = settings.liveNotesEnabled,
                        onCheckedChange = onSetLiveNotesEnabled,
                        modifier = Modifier.testTag("toggle_live_notes_switch")
                    )
                }
            }
        }

        // Wireless-debugging connection: Aman is its own ADB host, so no helper app is needed.
        run {
            val adbCtx = LocalContext.current
            val adbState by AdbWirelessManager.state.collectAsState()
            LaunchedEffect(Unit) { AdbWirelessManager.init(adbCtx) }
            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { AdbWirelessManager.turnOn(adbCtx) }
            LaunchedEffect(Unit) { AdbWirelessManager.refreshStatus(adbCtx) }
            val accent = when (adbState.stage) {
                AdbStage.CONNECTED, AdbStage.CAPTURING -> glass.safe
                AdbStage.FAILED -> glass.danger
                else -> glass.suspicious
            }
            LiquidGlassCard(
                cornerRadius = 24.dp,
                accentTint = accent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.PhoneInTalk,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = str(R.string.wireless_debugging_connection_no_helper_app),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = when {
                            adbState.connected -> str(R.string.connected)
                            adbState.messageAr.isNotBlank() ->
                                if (lang == AppLanguage.AR) adbState.messageAr else adbState.messageEn
                            else -> str(R.string.not_connected)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText,
                        modifier = Modifier.testTag("adb_stage_line")
                    )
                    if (!adbState.connected) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    AdbWirelessManager.turnOn(adbCtx)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("adb_turn_on")
                        ) {
                            Text(str(R.string.turn_on))
                        }
                    }
                    if (adbState.keyFingerprint.isNotBlank()) {
                        Text(
                            text = str(R.string.aman_key_fingerprint) +
                                adbState.keyFingerprint.ifBlank { str(R.string.not_available) }.let {
                                    if (it == "unavailable") str(R.string.not_available) else it
                                },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = glass.subtleText
                        )
                    }
                }
            }
        }

        if (com.example.data.Edition.isPro(context)) {
            StreamingModelCard()
        }

        RingtoneCard()

        ScamNumbersCard()

        // Privacy Note & Consent + Wipe All Data
        LiquidGlassCard(cornerRadius = 24.dp, accentTint = glass.safe, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PrivacyTip, contentDescription = null, tint = glass.safe, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str(R.string.privacy),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = str(R.string.voiceprints_clips_and_analysis_results_all_stay),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            }
        }

        Button(
            onClick = { showWipeConfirm = true },
            colors = ButtonDefaults.buttonColors(
                containerColor = glass.danger.copy(alpha = 0.20f),
                contentColor = glass.danger
            ),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("delete_all_voice_data_button")
        ) {
            Icon(Icons.Filled.DeleteForever, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = str(R.string.delete_all_voice_data),
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text(str(R.string.delete_all_voice_data_2)) },
            text = {
                Text(
                    str(R.string.this_permanently_removes_all_enrolled_local_voic)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAllVoiceData()
                        showWipeConfirm = false
                    }
                ) {
                    Text(str(R.string.delete_all), color = glass.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) {
                    Text(str(R.string.cancel_2))
                }
            }
        )
    }
}

@Composable
private fun SegmentedGlassOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassPill(
        onClick = onClick,
        accentTint = if (selected) MaterialTheme.colorScheme.primary else null,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            // الأحمر على خلفية حمرا فاتحة كان ٣.٩٩:١؛ الأحمر الغامق ٥.٦٥:١ في النهاري،
            // والحبر ٩.٩٨:١ في الليلي.
            color = when {
                !selected -> MaterialTheme.colorScheme.onSurface
                com.example.ui.theme.LocalPaperColors.current.isDark -> com.example.ui.theme.PaperPalette.ink
                else -> com.example.ui.theme.PaperPalette.redDeep
            },
            modifier = Modifier
                .align(Alignment.Center)
                .padding(vertical = 10.dp, horizontal = 8.dp)
        )
    }
}

@Composable
private fun ActionSettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    val glass = LocalLiquidGlass.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        LiquidGlassPill(
            onClick = onClick,
            accentTint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag(testTag)
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}
