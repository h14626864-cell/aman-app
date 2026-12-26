package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import com.example.R
import com.example.ui.i18n.str
import com.example.ui.theme.PaperPalette
import androidx.compose.ui.unit.dp
import com.example.ml.LiveTranscript
import kotlinx.coroutines.launch

@Composable
fun LiveRiskBadge(modifier: Modifier = Modifier) {
    val s by LiveTranscript.state.collectAsState()
    if (s.text.isEmpty()) return
    Surface(modifier.statusBarsPadding().padding(12.dp), shape = MaterialTheme.shapes.large,
        color = if (s.risk > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(12.dp)) {
            if (s.risk > 0) Text("نسبة الشك ${s.risk}٪", style = MaterialTheme.typography.titleLarge)
            if (s.reason.isNotBlank()) Text(s.reason, maxLines = 2)
            Text(s.text.takeLast(100), maxLines = 2)
        }
    }
}

/**
 * سطر واحد بيتحرك فيه الكلام اللي أمان سمعه، تحت نسبة الشك مباشرة.
 * بيتحدّث مع كل تحليل، وبيعرض آخر الكلام بس عشان يتقري في لمحة وسط المكالمة.
 */
@Composable
fun LiveTranscriptLine(modifier: Modifier = Modifier) {
    val s by LiveTranscript.state.collectAsState()
    if (s.text.isBlank()) return
    val line = s.text.takeLast(90)
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(
                text = line,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** حالة كارت موديل لايت، مفصولة عن الواجهة عشان نقدر نرسمها في الاختبارات. */
data class LiteModelUi(
    val ready: Boolean = false,
    val busy: Boolean = false,
    val failed: Boolean = false,
    val done: Long = 0L,
    val total: Long = 0L
) {
    val fraction: Float get() = if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    val percent: Int get() = Math.round(fraction * 100f).coerceIn(0, 100)
    fun mb(b: Long) = String.format(java.util.Locale.US, "%.1f", b / 1_000_000.0)
}

@Composable
fun LiteModelCardBody(ui: LiteModelUi, onDownload: () -> Unit, onRemove: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("whisper_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(str(R.string.lite_model_title), style = MaterialTheme.typography.titleMedium)
        Text(
            str(R.string.lite_model_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (ui.ready) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("✓", color = PaperPalette.green, style = MaterialTheme.typography.titleMedium)
                Text(str(R.string.model_ready), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(modifier = Modifier.testTag("whisper_remove"), onClick = onRemove) {
                Text(str(R.string.remove))
            }
        } else {
            if (ui.busy || ui.failed || ui.done > 0L) {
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
                        when {
                            ui.busy -> str(R.string.model_downloading)
                            ui.failed -> str(R.string.lite_model_failed)
                            else -> str(R.string.model_paused)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ui.failed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { ui.fraction },
                    modifier = Modifier.fillMaxWidth().height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .testTag("whisper_progress"),
                    color = PaperPalette.green,
                    trackColor = PaperPalette.paperEdge
                )
                Text(
                    str(R.string.model_mb_pair, ui.mb(ui.done), ui.mb(ui.total)),
                    style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                enabled = !ui.busy,
                modifier = Modifier.testTag("whisper_download"),
                onClick = onDownload
            ) {
                Text(if (ui.failed) str(R.string.lite_model_retry) else str(R.string.lite_model_download))
            }
        }
    }
}

@Composable
fun WhisperDownload() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ui by remember {
        mutableStateOf(LiteModelUi(ready = LiveTranscript.isReady(context)))
    }
    LiteModelCardBody(
        ui = ui,
        onDownload = {
            ui = ui.copy(busy = true, failed = false, done = 0L, total = 0L)
            scope.launch {
                val ok = LiveTranscript.download(context, LiveTranscript.MODEL_BASE) { d, t ->
                    ui = ui.copy(done = d, total = t)
                }
                ui = ui.copy(busy = false, ready = ok, failed = !ok)
            }
        },
        onRemove = {
            LiveTranscript.delete(context)
            ui = LiteModelUi()
        }
    )
}
