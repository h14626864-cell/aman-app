package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.ui.components.LiquidGlassCard
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass
import com.example.viewmodel.DemoModeUiState
import com.example.R
import com.example.ui.i18n.str

@Composable
fun DemoModeScreen(
    state: DemoModeUiState,
    onPickRealAudio: (android.net.Uri) -> Unit,
    onPickSuspectAudio: (android.net.Uri) -> Unit,
    onRecordRealSample: () -> Unit,
    onRecordSuspectSample: () -> Unit,
    onStopRecording: () -> Unit,
    onSetFastReplay: (Boolean) -> Unit,
    onStartReplay: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current

    BackHandler(onBack = onBack)

    // Zero-permission Android Storage Access Framework document pickers (Play Policy compliant)
    val realPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onPickRealAudio) }

    val suspectPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onPickSuspectAudio) }

    val micForRealLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onRecordRealSample() }

    val micForSuspectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onRecordSuspectSample() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("demo_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = str(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.width(6.dp))
            Column {
                Text(
                    text = str(R.string.live_pipeline_demo_mode),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = str(R.string.pick_two_audio_files_real_vs_suspect_and_replay),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            }
        }

        // Slot 1: Real Voice Reference
        LiquidGlassCard(
            cornerRadius = 24.dp,
            accentTint = if (state.realVoiceprint != null) glass.safe else glass.listening,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (state.realVoiceprint != null) Icons.Filled.CheckCircle else Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = if (state.realVoiceprint != null) glass.safe else glass.listening
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str(R.string.s_1_real_voice_reference_voiceprint),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (state.isLoadingReal) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(str(R.string.extracting_local_voiceprint), style = MaterialTheme.typography.bodySmall)
                    }
                } else if (state.realVoiceprint != null) {
                    val vp = state.realVoiceprint
                    Text(
                        text = "${state.realFileName} (${state.realDurationSec}s • F0 ${vp.f0MeanHz.toInt()} Hz)",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = glass.safe
                    )
                } else {
                    Text(
                        text = str(R.string.pick_a_real_voice_audio_file_wav_mp3_m4a_or_reco),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.subtleText
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { realPicker.launch(arrayOf("audio/*")) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("demo_pick_real_button")
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.pick_file))
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.isRecordingReal) onStopRecording()
                            else micForRealLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("demo_record_real_button")
                    ) {
                        Icon(
                            imageVector = if (state.isRecordingReal) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.isRecordingReal) "${str(R.string.stop)} (${state.recordingSec}s)"
                            else str(R.string.record)
                        )
                    }
                }
            }
        }

        // Slot 2: Suspect Voice Audio
        LiquidGlassCard(
            cornerRadius = 24.dp,
            accentTint = if (state.suspectPcm != null) glass.suspicious else null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (state.suspectPcm != null) Icons.Filled.CheckCircle else Icons.Filled.Science,
                        contentDescription = null,
                        tint = if (state.suspectPcm != null) glass.suspicious else MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str(R.string.s_2_suspect_call_audio_to_replay_live),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (state.isLoadingSuspect) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(str(R.string.decoding_audio_into_16khz_pcm), style = MaterialTheme.typography.bodySmall)
                    }
                } else if (state.suspectPcm != null) {
                    Text(
                        text = "${state.suspectFileName} (${state.suspectDurationSec}s • ${(state.suspectDurationSec + 4) / 5} × 5s chunks)",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = glass.suspicious
                    )
                } else {
                    Text(
                        text = str(R.string.pick_a_suspect_audio_file_25s_recommended_to_see),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.subtleText
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { suspectPicker.launch(arrayOf("audio/*")) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("demo_pick_suspect_button")
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.pick_file))
                    }
                    OutlinedButton(
                        onClick = {
                            if (state.isRecordingSuspect) onStopRecording()
                            else micForSuspectLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("demo_record_suspect_button")
                    ) {
                        Icon(
                            imageVector = if (state.isRecordingSuspect) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.isRecordingSuspect) "${str(R.string.stop)} (${state.recordingSec}s)"
                            else str(R.string.record)
                        )
                    }
                }
            }
        }

        // Fast Replay Option
        LiquidGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = str(R.string.fast_demo_replay_2x),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = str(R.string.streams_the_exact_same_5s_audio_chunks_in_half_t),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.subtleText
                    )
                }
                Switch(
                    checked = state.fastReplay2x,
                    onCheckedChange = onSetFastReplay,
                    modifier = Modifier.testTag("demo_fast_replay_switch")
                )
            }
        }

        val err = if (lang == AppLanguage.AR) state.errorAr else state.errorEn
        if (!err.isNullOrBlank()) {
            LiquidGlassCard(cornerRadius = 16.dp, accentTint = glass.danger, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.danger,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Button(
            enabled = state.suspectPcm != null && !state.isLoadingReal && !state.isLoadingSuspect &&
                !state.isRecordingReal && !state.isRecordingSuspect,
            onClick = onStartReplay,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("start_demo_replay_button")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = str(R.string.start_live_pipeline_replay),
                fontWeight = FontWeight.Bold
            )
        }
    }
}
