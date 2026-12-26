package com.example.ui.screens

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adb.AdbStage
import com.example.adb.AdbState
import com.example.model.AppLanguage
import com.example.ui.components.MicroLabel
import com.example.ui.components.PaperBackground
import com.example.ui.components.PaperCard
import com.example.ui.components.PaperPill
import com.example.ui.components.RubberStamp
import com.example.ui.components.TapeStrip
import com.example.ui.components.TornCtaButton
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.KufamFamily
import com.example.ui.theme.PaperPalette
import com.example.R
import com.example.ui.i18n.str

/**
 * Where the call audio is actually going, and the one control Aman owns: speakerphone.
 *
 * The list is read from the phone's own AudioManager every time the screen opens. Aman does not
 * switch routes itself beyond the speaker toggle it already had; the other devices are shown so he
 * can see what the phone picked.
 */
@Composable
fun AudioRouteScreen(
    speakerOn: Boolean,
    adbState: AdbState,
    onToggleSpeaker: () -> Unit,
    onPair: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var refreshTick by remember { mutableStateOf(0) }

    val outputs = remember(refreshTick) { listOutputRoutes(context) }
    val current = remember(refreshTick) { currentRouteLabel(context) }

    PaperBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            MicroLabel(str(R.string.audio_call_route))
            Spacer(Modifier.height(6.dp))
            Text(
                text = str(R.string.audio_route),
                fontFamily = KufamFamily,
                fontWeight = FontWeight.Black,
                fontSize = 38.sp,
                color = PaperPalette.ink
            )
            Spacer(Modifier.height(14.dp))

            Box {
                PaperCard(
                    modifier = Modifier.fillMaxWidth(),
                    seed = 44,
                    rotation = 0.4f,
                    accentTint = PaperPalette.green
                ) {
                    MicroLabel(str(R.string.right_now))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = current,
                        fontFamily = KufamFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = PaperPalette.ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (speakerOn) {
                            str(R.string.speakerphone_is_on_so_aman_can_hear_the_other_si)
                        } else {
                            str(R.string.speakerphone_is_off_the_call_uses_whichever_rout)
                        },
                        fontFamily = KufamFamily,
                        fontSize = 13.sp,
                        color = PaperPalette.inkSoft
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperPill(
                            onClick = onToggleSpeaker,
                            accentTint = if (speakerOn) PaperPalette.green else null
                        ) {
                            Text(
                                text = if (speakerOn) {
                                    str(R.string.speaker_off)
                                } else {
                                    str(R.string.speaker_on)
                                },
                                fontFamily = KufamFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = PaperPalette.ink
                            )
                        }
                        PaperPill(onClick = { refreshTick++ }) {
                            Text(
                                text = str(R.string.refresh),
                                fontFamily = KufamFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = PaperPalette.ink
                            )
                        }
                    }
                }
                TapeStrip(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 26.dp),
                    width = 64.dp,
                    rotation = 4f
                )
            }

            Spacer(Modifier.height(16.dp))
            PaperCard(modifier = Modifier.fillMaxWidth(), seed = 57, torn = false, dotGrid = true, shadow = 3.dp) {
                MicroLabel(str(R.string.available_devices_outputs_size, outputs.size))
                Spacer(Modifier.height(8.dp))
                if (outputs.isEmpty()) {
                    Text(
                        text = str(R.string.no_audio_devices_are_listed_right_now),
                        fontFamily = KufamFamily,
                        fontSize = 13.sp,
                        color = PaperPalette.inkSoft
                    )
                } else {
                    outputs.forEach { label ->
                        Text(
                            text = "·  $label",
                            fontFamily = KufamFamily,
                            fontSize = 14.sp,
                            color = PaperPalette.ink,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            PaperCard(modifier = Modifier.fillMaxWidth(), seed = 68, rotation = -0.3f) {
                MicroLabel(str(R.string.pairing))
                Spacer(Modifier.height(6.dp))
                Text(
                    text = adbState.messageAr.ifBlank {
                        str(R.string.aman_needs_to_pair_once_to_read_call_audio)
                    },
                    fontFamily = KufamFamily,
                    fontSize = 13.sp,
                    color = PaperPalette.inkSoft
                )
                if (adbState.stage == AdbStage.FAILED && !adbState.detail.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    MicroLabel(adbState.detail!!, color = PaperPalette.red)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaperPill(onClick = onPair, accentTint = PaperPalette.red) {
                        Text(
                            text = str(R.string.pair),
                            fontFamily = KufamFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            color = PaperPalette.ink
                        )
                    }
                    RubberStamp(
                        text = if (adbState.paired) str(R.string.paired) else str(R.string.not_paired),
                        color = if (adbState.paired) PaperPalette.green else PaperPalette.red
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            TornCtaButton(
                text = str(R.string.back),
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                background = PaperPalette.ink
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = str(R.string.switch_to_bluetooth_or_a_headset_from_the_phone),
                fontFamily = KufamFamily,
                fontSize = 12.sp,
                color = PaperPalette.inkFaint,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Reads the output devices the phone currently reports. Read-only; nothing is switched here. */
private fun listOutputRoutes(context: Context): List<String> {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .map { it.productName?.toString()?.takeIf { name -> name.isNotBlank() } ?: typeLabel(it.type) }
                .distinct()
        } else {
            emptyList()
        }
    } catch (_: Throwable) {
        emptyList()
    }
}

/** What the phone says the call is coming out of right now. */
private fun currentRouteLabel(context: Context): String {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return "مش معروف / Unknown"
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val device = am.communicationDevice
            if (device != null) return typeLabel(device.type)
        }
        if (am.isSpeakerphoneOn) typeLabel(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) else typeLabel(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
    } catch (_: Throwable) {
        "مش معروف / Unknown"
    }
}

private fun typeLabel(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "السبيكر / Speaker"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "سماعة الأذن / Earpiece"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "بلوتوث / Bluetooth"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "سماعة سلك / Wired headset"
    AudioDeviceInfo.TYPE_USB_HEADSET -> "USB / USB headset"
    AudioDeviceInfo.TYPE_HEARING_AID -> "سماعة طبية / Hearing aid"
    else -> "جهاز صوت / Audio device ($type)"
}
