package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.audio.MicCaptureController
import com.example.ml.SherpaStreaming
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.str
import com.example.ui.theme.PaperPalette
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** مرحلة تحميل الموديل، عشان الشريط يقول حاجة صريحة بدل ما يفضل يدور. */
enum class ModelPhase { IDLE, DOWNLOADING, PAUSED, FAILED, READY }

/** كل اللي الشريط محتاجه: كام نزل، من كام، وهو في أنهي حالة. */
data class ModelDownloadUi(
    val phase: ModelPhase,
    val doneBytes: Long,
    val totalBytes: Long,
    val resumable: Boolean = false
) {
    val fraction: Float
        get() = if (totalBytes <= 0L) 0f else (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    /** النسبة والميجا من نفس البايتات، وبقاعدة تقريب واحدة (round) عشان ما يتناقضوش أبداً. */
    val percent: Int get() = Math.round(fraction * 100f).coerceIn(0, 100)
    val doneMb: String get() = mb(doneBytes)
    val totalMb: String get() = mb(totalBytes)

    companion object {
        fun mb(bytes: Long): String =
            String.format(Locale.US, "%.1f", bytes / 1_000_000.0)
    }
}

/** حالة اختبار الموديل: مفيش / بيسجل / طلع نص / مفيش كلام. */
sealed interface ModelTestState {
    data object Idle : ModelTestState
    data class Recording(val seconds: Int) : ModelTestState
    data class Heard(val text: String) : ModelTestState
    data object Empty : ModelTestState
}

/**
 * التحويل المباشر: كلمة كلمة وانت بتتكلم، بدل ما نستنى آخر الجملة.
 * الموديل ٣٣٩ ميجا وبينزل مرة واحدة، والتطبيق نفسه بيفضل صغير.
 */
@Composable
fun StreamingModelCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val total = SherpaStreaming.totalBytes
    var ui by remember {
        mutableStateOf(
            if (SherpaStreaming.isReady(context)) {
                ModelDownloadUi(ModelPhase.READY, total, total)
            } else {
                ModelDownloadUi(ModelPhase.IDLE, SherpaStreaming.bytesOnDisk(context), total, SherpaStreaming.hasPartial(context))
            }
        )
    }
    var test by remember { mutableStateOf<ModelTestState>(ModelTestState.Idle) }
    var recording by remember { mutableStateOf(false) }

    fun refresh(phase: ModelPhase) {
        ui = ModelDownloadUi(
            phase = phase,
            doneBytes = SherpaStreaming.bytesOnDisk(context),
            totalBytes = total,
            resumable = SherpaStreaming.hasPartial(context)
        )
    }

    ModelCardBody(
        ui = ui,
        test = test,
        recording = recording,
        onDownload = {
            refresh(ModelPhase.DOWNLOADING)
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    SherpaStreaming.download(context) { done, _ ->
                        ui = ui.copy(phase = ModelPhase.DOWNLOADING, doneBytes = done)
                    }
                }
                refresh(if (ok) ModelPhase.READY else ModelPhase.FAILED)
            }
        },
        onRemove = {
            SherpaStreaming.delete(context)
            test = ModelTestState.Idle
            refresh(ModelPhase.IDLE)
        },
        onTest = {
            if (!recording) {
                recording = true
                test = ModelTestState.Recording(0)
                scope.launch {
                    val pcm = runCatching {
                        MicCaptureController.recordSample(
                            maxDurationSec = 5,
                            onAmplitude = {},
                            onProgressSec = { sec -> test = ModelTestState.Recording(sec) },
                            shouldStop = { false }
                        )
                    }.getOrNull()
                    val text = withContext(Dispatchers.Default) {
                        pcm?.let { SherpaStreaming.transcribeOnce(context, it) }
                    }
                    recording = false
                    test = if (text.isNullOrBlank()) ModelTestState.Empty else ModelTestState.Heard(text)
                }
            }
        }
    )
}

/** الجسم بدون حالة، عشان يتّرسم في الاختبارات بنفس الشكل اللي بيظهر في التطبيق. */
@Composable
internal fun ModelCardBody(
    ui: ModelDownloadUi,
    test: ModelTestState,
    recording: Boolean,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onTest: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("streaming_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(str(R.string.live_transcription_word_by_word), style = MaterialTheme.typography.titleMedium)
        Text(
            str(R.string.s_339_mb_10_9_error_on_egyptian_samples_text_appea),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when (ui.phase) {
            ModelPhase.DOWNLOADING, ModelPhase.PAUSED, ModelPhase.FAILED -> DownloadBlock(ui)
            ModelPhase.READY -> ReadyBlock(ui)
            ModelPhase.IDLE -> {
                if (ui.doneBytes > 0L) DownloadBlock(ui)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when (ui.phase) {
                ModelPhase.IDLE, ModelPhase.PAUSED, ModelPhase.FAILED -> Button(
                    enabled = ui.phase != ModelPhase.DOWNLOADING,
                    modifier = Modifier.testTag("model_download"),
                    onClick = onDownload
                ) { Text(if (ui.doneBytes > 0L) str(R.string.resume) else str(R.string.download)) }

                ModelPhase.DOWNLOADING -> Unit

                ModelPhase.READY -> {
                    Button(
                        enabled = !recording,
                        modifier = Modifier.testTag("model_test"),
                        onClick = onTest
                    ) { Text(str(R.string.test_model)) }
                    OutlinedButton(enabled = !recording, onClick = onRemove) {
                        Text(str(R.string.remove))
                    }
                }
            }
        }

        when (ui.phase) {
            ModelPhase.READY -> TestBlock(test, recording)
            ModelPhase.IDLE -> Text(
                str(R.string.test_model_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> Unit
        }
    }
}

@Composable
private fun DownloadBlock(ui: ModelDownloadUi) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                str(R.string.model_percent, ui.percent.toString()),
                style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Ltr),
                fontWeight = FontWeight.Bold,
                color = PaperPalette.ink
            )
            Text(
                stateLabel(ui),
                style = MaterialTheme.typography.labelMedium,
                color = when (ui.phase) {
                    ModelPhase.FAILED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        LinearProgressIndicator(
            progress = { ui.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .testTag("model_progress"),
            color = PaperPalette.green,
            trackColor = PaperPalette.paperEdge
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                str(R.string.model_mb_pair, ui.doneMb, ui.totalMb),
                style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (ui.resumable && ui.phase != ModelPhase.DOWNLOADING) {
                Text(
                    str(R.string.model_resume_from, ui.doneMb),
                    style = MaterialTheme.typography.labelMedium,
                    color = PaperPalette.mustard
                )
            }
        }
    }
}

@Composable
private fun stateLabel(ui: ModelDownloadUi): String = when (ui.phase) {
    ModelPhase.DOWNLOADING -> str(R.string.model_downloading)
    ModelPhase.PAUSED -> str(R.string.model_paused)
    ModelPhase.FAILED -> str(R.string.model_failed)
    ModelPhase.READY -> str(R.string.model_ready)
    ModelPhase.IDLE -> str(R.string.model_paused)
}

@Composable
private fun ReadyBlock(ui: ModelDownloadUi) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("✓", color = PaperPalette.green, style = MaterialTheme.typography.titleMedium)
        Text(str(R.string.model_ready), style = MaterialTheme.typography.bodyMedium)
        Text(
            str(R.string.model_mb_pair, ui.doneMb, ui.totalMb),
            style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TestBlock(test: ModelTestState, recording: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        when (test) {
            ModelTestState.Idle -> Text(
                str(R.string.test_model_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            is ModelTestState.Recording -> Text(
                str(R.string.test_recording, test.seconds.toString()),
                style = MaterialTheme.typography.bodyMedium,
                color = PaperPalette.mustard
            )
            ModelTestState.Empty -> Text(
                str(R.string.test_no_speech),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            is ModelTestState.Heard -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PaperPalette.graphPaper)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    str(R.string.test_heard),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(test.text, style = MaterialTheme.typography.bodyLarge, color = PaperPalette.ink)
            }
        }
    }
}
