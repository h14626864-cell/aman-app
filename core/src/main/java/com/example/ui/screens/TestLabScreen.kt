package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ml.PyvoConfig
import com.example.model.AppLanguage
import com.example.model.TestLabClip
import com.example.ui.components.ScoreRuler
import com.example.ui.components.MicroLabel
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.LiveWaveformVisualizer
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass
import com.example.viewmodel.TestLabUiState
import java.util.Locale
import kotlin.math.roundToInt
import com.example.R
import com.example.ui.i18n.str

private enum class TestLabTab { RECORD_CLIPS, CALIBRATE_THRESHOLD }

/**
 * Test Lab screen (مختبر الاختبار):
 * - Replicates the exact raw speakerphone/mic capture path used during live calls (16 kHz mono,
 *   no NoiseSuppressor, no AEC, no AGC).
 * - Shows a live level meter (dBFS + waveform) and clipping warning while recording 10–20s clips.
 * - Immediately scores the clip with pyvo 1.7 and shows its three-state verdict.
 * - Lets the user label each clip ("Real human" or "AI voice") + optional tool/phone used,
 *   stores clips locally (WAV + Room DB), and exports `real/` & `fake/` folders + CSV.
 * - Provides an interactive threshold calibration tab showing false flags on real clips vs AI clips caught,
 *   a warning below 30 clips per class. There is no per-phone calibration.
 */
@Composable
fun TestLabScreen(
    state: TestLabUiState,
    clips: List<TestLabClip>,
    onSetDurationSec: (Int) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onSelectPendingClass: (isRealHuman: Boolean) -> Unit,
    onUpdateToolOrPhoneNote: (String) -> Unit,
    onSaveRecordedClip: () -> Unit,
    onDiscardPendingClip: () -> Unit,
    onDeleteClip: (TestLabClip) -> Unit,
    onExportDataset: () -> Unit,
    onRescoreAllClips: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val context = LocalContext.current

    BackHandler(onBack = onBack)

    var selectedTab by rememberSaveable { mutableStateOf(TestLabTab.RECORD_CLIPS) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRecording()
    }


    val realClips = remember(clips) { clips.filter { it.isRealHuman } }
    val fakeClips = remember(clips) { clips.filter { !it.isRealHuman } }
    val scoredRealClips = remember(realClips) { realClips.filter { it.detectorScore != null } }
    val scoredFakeClips = remember(fakeClips) { fakeClips.filter { it.detectorScore != null } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("test_lab_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = str(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column {
                    Text(
                        text = str(R.string.test_lab),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = str(R.string.raw_clip_capture_with_the_three_state_pyvo_1_7_v),
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.subtleText
                    )
                }
            }
        }

        // Fixed boundaries banner: pyvo's own validation numbers, not a per-phone calibration.
        LiquidGlassCard(
            cornerRadius = 20.dp,
            accentTint = glass.safe,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("test_lab_fixed_boundaries_banner")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = str(R.string.fixed_boundaries_0_9138_synthetic_0_700_human),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = glass.safe
                )
                // The printed ruler from the mockups: both boundaries marked on one scale.
                ScoreRuler(
                    score = 0.9138f,
                    threshold = 0.9138f,
                    markerColor = glass.safe
                )
                MicroLabel("0.700 HUMAN · 0.9138 SYNTHETIC", color = glass.subtleText)
                Text(
                    text = str(R.string.these_numbers_come_from_the_model_s_own_validati),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            }
        }

        // ONNX Model Status & Import Card
        LiquidGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = if (state.isModelLoaded) glass.safe else glass.suspicious,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = state.engineName,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (state.isModelLoaded) glass.safe else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = state.modelDiagnostic,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.subtleText
                            )
                        }
                    }
                }

                if (state.isModelLoaded && clips.any { it.detectorScore == null }) {
                    LiquidGlassPill(
                        accentTint = glass.safe,
                        onClick = onRescoreAllClips,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_lab_rescore_clips_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = glass.safe, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = str(R.string.re_score_saved_clips_with_onnx_model),
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.safe
                            )
                        }
                    }
                }
            }
        }

        // Mode Switcher Tabs: Record Clips vs Threshold Calibration
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassPill(
                onClick = { selectedTab = TestLabTab.RECORD_CLIPS },
                accentTint = if (selectedTab == TestLabTab.RECORD_CLIPS) MaterialTheme.colorScheme.primary else null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_test_lab_record")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = null,
                        tint = if (selectedTab == TestLabTab.RECORD_CLIPS) MaterialTheme.colorScheme.primary else glass.subtleText,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = str(R.string.record_clips_clips_size, clips.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selectedTab == TestLabTab.RECORD_CLIPS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            LiquidGlassPill(
                onClick = { selectedTab = TestLabTab.CALIBRATE_THRESHOLD },
                accentTint = if (selectedTab == TestLabTab.CALIBRATE_THRESHOLD) MaterialTheme.colorScheme.primary else null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_test_lab_calibrate")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = if (selectedTab == TestLabTab.CALIBRATE_THRESHOLD) MaterialTheme.colorScheme.primary else glass.subtleText,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = str(R.string.fixed_boundaries),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selectedTab == TestLabTab.CALIBRATE_THRESHOLD) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (selectedTab == TestLabTab.RECORD_CLIPS) {
            RecordAndLabelClipsSection(
                lang = lang,
                state = state,
                clips = clips,
                realCount = realClips.size,
                fakeCount = fakeClips.size,
                onSetDurationSec = onSetDurationSec,
                onRequestStartRecording = {
                    val hasPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasPerm) {
                        onStartRecording()
                    } else {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onStopRecording = onStopRecording,
                onSelectPendingClass = onSelectPendingClass,
                onUpdateToolOrPhoneNote = onUpdateToolOrPhoneNote,
                onSaveRecordedClip = onSaveRecordedClip,
                onDiscardPendingClip = onDiscardPendingClip,
                onDeleteClip = onDeleteClip,
                onExportDataset = onExportDataset
            )
        } else {
            FixedBoundariesSection(
                lang = lang,
                realClips = realClips,
                fakeClips = fakeClips
            )
        }
    }
}

@Composable
private fun RecordAndLabelClipsSection(
    lang: AppLanguage,
    state: TestLabUiState,
    clips: List<TestLabClip>,
    realCount: Int,
    fakeCount: Int,
    onSetDurationSec: (Int) -> Unit,
    onRequestStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onSelectPendingClass: (Boolean) -> Unit,
    onUpdateToolOrPhoneNote: (String) -> Unit,
    onSaveRecordedClip: () -> Unit,
    onDiscardPendingClip: () -> Unit,
    onDeleteClip: (TestLabClip) -> Unit,
    onExportDataset: () -> Unit
) {
    val glass = LocalLiquidGlass.current

    // 1. Raw Recorder Card with Live Level Meter & Clipping Warning
    LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = str(R.string.record_raw_clip_10_20s),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = str(R.string.s_16_khz_mono_raw_path_no_noisesuppressor_no_aec_n),
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.subtleText
                    )
                }
            }

            // Duration selector: 10s, 15s, 20s
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(10, 15, 20).forEach { sec ->
                    val selected = state.targetDurationSec == sec
                    LiquidGlassPill(
                        onClick = { if (!state.isRecording) onSetDurationSec(sec) },
                        accentTint = if (selected) MaterialTheme.colorScheme.primary else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_lab_duration_${sec}s")
                    ) {
                        Text(
                            text = str(R.string.sec_s, sec),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(vertical = 8.dp)
                        )
                    }
                }
            }

            // Live Level Meter & Waveform
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = str(R.string.live_input_level),
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.subtleText
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.1f", state.liveRmsDb)} dBFS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = when {
                            state.clippingDetected -> glass.danger
                            state.liveRmsDb > -48f -> glass.safe
                            else -> glass.subtleText
                        }
                    )
                }

                // Normalized dBFS bar (-65 dBFS .. 0 dBFS)
                val meterFraction = ((state.liveRmsDb + 65f) / 65f).coerceIn(0.02f, 1f)
                LinearProgressIndicator(
                    progress = { meterFraction },
                    color = when {
                        state.clippingDetected || state.liveRmsDb > -1.5f -> glass.danger
                        state.liveRmsDb > -12f -> glass.suspicious
                        else -> glass.safe
                    },
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(com.example.ui.theme.AmanPill)
                        .testTag("test_lab_level_meter_bar")
                )

                LiveWaveformVisualizer(
                    amplitudes = state.amplitudes,
                    color = if (state.clippingDetected) glass.danger else MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                )
            }

            // Clipping Warning Banner
            AnimatedVisibility(visible = state.clippingDetected) {
                LiquidGlassCard(
                    cornerRadius = 14.dp,
                    accentTint = glass.danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_lab_clipping_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = glass.danger,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = str(R.string.clipping_detected_input_signal_is_saturating_low),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.danger
                        )
                    }
                }
            }

            // Record / Stop Button
            if (!state.isRecording) {
                Button(
                    onClick = onRequestStartRecording,
                    enabled = !state.isScoringClip,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("test_lab_start_record_button")
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str(R.string.record_clip_state_targetdurationsec_s, state.targetDurationSec),
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onStopRecording,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glass.danger,
                        contentColor = Color.White
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("test_lab_stop_record_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str(R.string.stop_recording_state_recordingelapsedsec_s_state, state.recordingElapsedSec, state.targetDurationSec),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // 2. Immediate Post-Recording Detector Score & Labeling Card
    AnimatedVisibility(visible = state.hasPendingClip || state.isScoringClip) {
        LiquidGlassCard(
            cornerRadius = 24.dp,
            accentTint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("test_lab_pending_clip_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = str(R.string.recorded_clip_score_label),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Immediate detector score box
                LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = str(R.string.detector_indicator_logits_1_logits_0),
                                style = MaterialTheme.typography.labelMedium,
                                color = glass.subtleText
                            )
                            Text(
                                text = str(
                                    R.string.higher_more_human_duration_s,
                                    String.format(Locale.US, "%.1f", state.pendingDurationSec)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.subtleText
                            )
                        }
                        Text(
                            text = when {
                                state.isScoringClip -> "..."
                                state.pendingDetectorScore != null ->
                                    String.format(Locale.US, "%.3f", state.pendingDetectorScore)
                                else -> str(R.string.n_a_no_model)
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("test_lab_pending_score_value")
                        )
                    }
                }

                // Class Label Selector: "Real human" vs "AI voice"
                Text(
                    text = str(R.string.label_this_clip),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassPill(
                        onClick = { onSelectPendingClass(true) },
                        accentTint = if (state.pendingIsRealHuman) glass.safe else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("label_real_human_button")
                    ) {
                        Text(
                            text = str(R.string.real_human),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (state.pendingIsRealHuman) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (state.pendingIsRealHuman) glass.safe else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(vertical = 10.dp, horizontal = 8.dp)
                        )
                    }

                    LiquidGlassPill(
                        onClick = { onSelectPendingClass(false) },
                        accentTint = if (!state.pendingIsRealHuman) glass.danger else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("label_ai_voice_button")
                    ) {
                        Text(
                            text = str(R.string.ai_voice),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (!state.pendingIsRealHuman) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (!state.pendingIsRealHuman) glass.danger else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(vertical = 10.dp, horizontal = 8.dp)
                        )
                    }
                }

                // Optional tool / phone used
                OutlinedTextField(
                    value = state.pendingToolOrPhoneNote,
                    onValueChange = onUpdateToolOrPhoneNote,
                    singleLine = true,
                    label = {
                        Text(
                            str(R.string.tool_or_phone_used_optional)
                        )
                    },
                    placeholder = {
                        Text(
                            str(R.string.e_g_elevenlabs_galaxy_s24_speaker_whatsapp)
                        )
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_lab_tool_note_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSaveRecordedClip,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_lab_save_clip_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(str(R.string.save_clip_wav))
                    }
                    TextButton(
                        onClick = onDiscardPendingClip,
                        modifier = Modifier.testTag("test_lab_discard_clip_button")
                    ) {
                        Text(str(R.string.discard), color = glass.subtleText)
                    }
                }
            }
        }
    }

    // 3. Stored Clips Summary & Export (`real/` & `fake/` folders + CSV)
    LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = str(R.string.saved_local_clips_export),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = str(R.string.real_human_real_realcount_ai_voice_fake_fakecoun, realCount, fakeCount),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = glass.subtleText
                    )
                }

                Button(
                    onClick = onExportDataset,
                    enabled = clips.isNotEmpty() && !state.isExporting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.testTag("test_lab_export_button")
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.export_wav_csv))
                }
            }

            if (!state.lastExportPath.isNullOrBlank()) {
                LiquidGlassCard(
                    cornerRadius = 14.dp,
                    accentTint = glass.safe,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("test_lab_export_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = str(R.string.exported_real_and_fake_wav_folders_scores_labels),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = glass.safe
                        )
                        Text(
                            text = state.lastExportPath,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (clips.isEmpty()) {
                Text(
                    text = str(R.string.no_clips_recorded_yet_record_real_human_and_ai_v),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    clips.forEach { clip ->
                        SavedClipRow(
                            lang = lang,
                            clip = clip,
                            onDelete = { onDeleteClip(clip) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedClipRow(
    lang: AppLanguage,
    clip: TestLabClip,
    onDelete: () -> Unit
) {
    val glass = LocalLiquidGlass.current
    val badgeColor = if (clip.isRealHuman) glass.safe else glass.danger

    LiquidGlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (clip.isRealHuman) {
                                str(R.string.real_human_2)
                            } else {
                                str(R.string.ai_voice_2)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${clip.durationSec}s",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = glass.subtleText
                        )
                        if (clip.clipped) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "CLIP",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = glass.danger
                            )
                        }
                    }
                    if (clip.toolOrPhoneNote.isNotBlank()) {
                        Text(
                            text = clip.toolOrPhoneNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = clip.fileName,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = glass.subtleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = clip.detectorScore?.let { String.format(Locale.US, "%.2f", it) }
                        ?: str(R.string.no_score),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = str(R.string.indicator),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.subtleText
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = str(R.string.delete_clip),
                    tint = glass.subtleText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FixedBoundariesSection(
    lang: AppLanguage,
    realClips: List<TestLabClip>,
    fakeClips: List<TestLabClip>
) {
    val glass = LocalLiquidGlass.current
    val tauHi = com.example.ml.PyvoConfig.TAU_HI
    val tauLo = com.example.ml.PyvoConfig.TAU_LO
    val verdictOf: (Float?) -> com.example.ml.PyvoVerdict = { com.example.ml.PyvoConfig.verdictFor(it) }

    val realSynthetic = realClips.count { verdictOf(it.detectorScore) == com.example.ml.PyvoVerdict.SYNTHETIC }
    val realHuman = realClips.count { verdictOf(it.detectorScore) == com.example.ml.PyvoVerdict.HUMAN }
    val realUndecided = realClips.count { verdictOf(it.detectorScore) == com.example.ml.PyvoVerdict.INCONCLUSIVE }
    val fakeSynthetic = fakeClips.count { verdictOf(it.detectorScore) == com.example.ml.PyvoVerdict.SYNTHETIC }
    val fakeHuman = fakeClips.count { verdictOf(it.detectorScore) == com.example.ml.PyvoVerdict.HUMAN }
    val fakeUndecided = fakeClips.count { verdictOf(it.detectorScore) == com.example.ml.PyvoVerdict.INCONCLUSIVE }

    LiquidGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = str(R.string.results_at_the_fixed_boundaries),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = String.format(Locale.US, "p >= %.4f -> synthetic   |   p <= %.3f -> human", tauHi, tauLo),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = glass.subtleText
            )
            BoundaryRow(
                lang = lang,
                label = str(R.string.human_clips_realclips_size, realClips.size),
                synthetic = realSynthetic,
                undecided = realUndecided,
                human = realHuman,
                glass = glass
            )
            BoundaryRow(
                lang = lang,
                label = str(R.string.synthetic_clips_fakeclips_size, fakeClips.size),
                synthetic = fakeSynthetic,
                undecided = fakeUndecided,
                human = fakeHuman,
                glass = glass
            )
            Text(
                text = str(R.string.synthetic_clips_should_land_in_synthetic_and_hum),
                style = MaterialTheme.typography.bodySmall,
                color = glass.subtleText
            )
            if (realClips.size < 30 || fakeClips.size < 30) {
                Text(
                    text = str(R.string.you_have_realclips_size_human_and_fakeclips_size, realClips.size, fakeClips.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.suspicious
                )
            }
            Text(
                text = str(R.string.clips_saved_without_a_score_can_be_scored_from_t),
                style = MaterialTheme.typography.labelSmall,
                color = glass.subtleText
            )
        }
    }
}

@Composable
private fun BoundaryRow(
    lang: AppLanguage,
    label: String,
    synthetic: Int,
    undecided: Int,
    human: Int,
    glass: com.example.ui.theme.LiquidGlassColors
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CountChip(
                text = str(R.string.synthetic) + " $synthetic",
                color = glass.danger,
                modifier = Modifier.weight(1f)
            )
            CountChip(
                text = str(R.string.undecided) + " $undecided",
                color = glass.suspicious,
                modifier = Modifier.weight(1f)
            )
            CountChip(
                text = str(R.string.human) + " $human",
                color = glass.safe,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CountChip(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .background(color.copy(alpha = 0.16f), MaterialTheme.shapes.small)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}
