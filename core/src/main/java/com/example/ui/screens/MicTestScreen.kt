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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.MicTestStatus
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiveWaveformVisualizer
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass
import com.example.viewmodel.MicTestUiState
import com.example.R
import com.example.ui.i18n.str

@Composable
fun MicTestScreen(
    state: MicTestUiState,
    savedStatus: MicTestStatus,
    onRunTest: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current

    BackHandler(onBack = onBack)

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onRunTest()
    }

    val effectiveStatus = if (state.resultStatus != MicTestStatus.UNKNOWN) state.resultStatus else savedStatus

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("mic_test_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = str(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = str(R.string.mic_test_during_call),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        LiquidGlassCard(
            cornerRadius = 26.dp,
            accentTint = when (effectiveStatus) {
                MicTestStatus.SUPPORTED -> glass.safe
                MicTestStatus.SILENCED -> glass.danger
                MicTestStatus.UNKNOWN -> glass.listening
            },
            strong = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    state.isRunning -> {
                        CircularProgressIndicator(color = glass.listening)
                        Text(
                            text = str(R.string.testing_mic_capture_speak_now),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    effectiveStatus == MicTestStatus.SUPPORTED -> {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = glass.safe, modifier = Modifier.size(48.dp))
                        Text(
                            text = str(R.string.microphone_capture_supported),
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.safe
                        )
                        Text(
                            text = str(R.string.your_device_captures_voice_clearly_remember_to_t),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.subtleText,
                            textAlign = TextAlign.Center
                        )
                    }
                    effectiveStatus == MicTestStatus.SILENCED -> {
                        Icon(Icons.Filled.Error, contentDescription = null, tint = glass.danger, modifier = Modifier.size(48.dp))
                        Text(
                            text = str(R.string.microphone_silenced_blocked),
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.danger,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = str(R.string.no_audio_signal_was_detected_some_android_device),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.subtleText,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = glass.listening, modifier = Modifier.size(48.dp))
                        Text(
                            text = str(R.string.first_run_compatibility_check),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = str(R.string.tap_run_test_and_speak_for_4_seconds_for_best_ac),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.subtleText,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                LiveWaveformVisualizer(
                    amplitudes = state.amplitudes,
                    color = glass.listening,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                )

                state.peakDb?.let { db ->
                    Text(
                        text = "Peak RMS: ${"%.1f".format(db)} dBFS",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = glass.subtleText
                    )
                }
            }
        }

        Button(
            enabled = !state.isRunning,
            onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("run_mic_test_button")
        ) {
            Icon(Icons.Filled.Mic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = str(R.string.run_4_second_mic_test),
                fontWeight = FontWeight.Bold
            )
        }
    }
}
