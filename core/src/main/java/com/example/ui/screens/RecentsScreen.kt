package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.CallSummaryRecord
import com.example.model.RiskLevel
import com.example.model.formatDurationMMSS
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.RubberStamp
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.riskColorFor
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.i18n.str

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentsScreen(
    recents: List<CallSummaryRecord>,
    unseenCalls: List<com.example.data.SystemCall> = emptyList(),
    onDeleteRecording: (CallSummaryRecord) -> Unit = {},
    onCallBack: (String) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onOpenDemoMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    var selectedRecord by remember { mutableStateOf<CallSummaryRecord?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
            .padding(top = 12.dp)
    ) {
        Text(
            text = str(R.string.recents),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(Modifier.height(14.dp))

        // التسجيلات اللي على الجهاز: مكانها ظاهر، وتشغيل ومشاركة ومسح.
        val recordings = recents.filter { !it.recordingUri.isNullOrBlank() }
        if (recordings.isNotEmpty()) {
            Text(
                text = str(R.string.recordings_recordings_size, recordings.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            recordings.take(5).forEach { rec ->
                RecordingRow(record = rec, onDelete = { onDeleteRecording(rec) })
            }
            Spacer(Modifier.height(10.dp))
        }

        // مكالمات حصلت على الموبايل ومفيش ليها تسجيل: بتتعرض الأول عشان متضيعش.
        if (unseenCalls.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(unseenCalls, key = { it.atMillis.toString() + it.number }) { call ->
                    UnrecordedCallRow(call = call, onCallBack = { onCallBack(call.number) })
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (recents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = str(R.string.no_recent_calls),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = str(R.string.analyzed_calls_and_demo_mode_runs_appear_here),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.subtleText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(18.dp))
                    LiquidGlassPill(
                        onClick = onOpenDemoMode,
                        modifier = Modifier.testTag("recents_empty_demo_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Science,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = str(R.string.try_demo),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(recents, key = { it.id }) { record ->
                    RecentCallCard(
                        record = record,
                        onClick = { selectedRecord = record },
                        onCallBack = { onCallBack(record.phoneNumber) }
                    )
                }
            }
        }
    }

    selectedRecord?.let { rec ->
        ModalBottomSheet(
            onDismissRequest = { selectedRecord = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CallRecordDetailSheet(
                record = rec,
                onCallBack = {
                    selectedRecord = null
                    onCallBack(rec.phoneNumber)
                },
                onDelete = {
                    onDeleteRecord(rec.id)
                    selectedRecord = null
                }
            )
        }
    }
}

@Composable
private fun RecentCallCard(
    record: CallSummaryRecord,
    onClick: () -> Unit,
    onCallBack: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val verdictColor = riskColorFor(record.finalVerdict)
    val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()) }

    LiquidGlassCard(
        cornerRadius = 24.dp,
        accentTint = verdictColor,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_call_${record.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = when (record.finalVerdict) {
                            RiskLevel.LISTENING -> Icons.Filled.Info
                            RiskLevel.DANGER -> Icons.Filled.Error
                            RiskLevel.SUSPICIOUS -> Icons.Filled.Warning
                            else -> Icons.Filled.CheckCircle
                        },
                        contentDescription = null,
                        tint = verdictColor,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = record.contactName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (record.isDemo) {
                                Spacer(Modifier.width(6.dp))
                                LiquidGlassPill(accentTint = glass.listening) {
                                    Text(
                                        text = str(R.string.demo_2),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.listening,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${dateFmt.format(Date(record.startedAt))}  •  ${formatDurationMMSS(record.durationSec)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = glass.subtleText
                            )
                            Spacer(Modifier.width(8.dp))
                            RubberStamp(
                                text = when (record.finalVerdict) {
                                    RiskLevel.LISTENING -> str(R.string.no_verdict)
                                    RiskLevel.DANGER -> str(R.string.danger)
                                    RiskLevel.SUSPICIOUS -> str(R.string.suspicious)
                                    else -> str(R.string.safe)
                                },
                                color = verdictColor,
                                rotation = -4f,
                                textSize = 10
                            )
                        }
                    }
                }

                LiquidGlassPill(accentTint = verdictColor) {
                    Text(
                        text = if (record.finalVerdict == RiskLevel.LISTENING) str(R.string.no_verdict_2)
                        else "${verdictLabel(lang, record.finalVerdict)} ${record.finalConfidence}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = verdictColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            val topReason = if (lang == AppLanguage.AR) record.reasonsAr.firstOrNull() else record.reasonsEn.firstOrNull()
            if (!topReason.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = topReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (record.highestRiskMoment != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str(R.string.peak_risk_at_formatdurationmmss_record_highestri, formatDurationMMSS(record.highestRiskMoment.timestampSec)),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = riskColorFor(record.highestRiskMoment.verdict)
                    )
                    if (!record.isDemo && record.phoneNumber.isNotBlank()) {
                        IconButton(onClick = onCallBack, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = str(R.string.call_back),
                                tint = glass.safe,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallRecordDetailSheet(
    record: CallSummaryRecord,
    onCallBack: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val verdictColor = riskColorFor(record.finalVerdict)
    val reasons = if (lang == AppLanguage.AR) record.reasonsAr else record.reasonsEn

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = record.contactName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${record.phoneNumber} • ${formatDurationMMSS(record.durationSec)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = glass.subtleText
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = str(R.string.delete_record),
                    tint = glass.danger
                )
            }
        }

        // Verdict Summary Card
        LiquidGlassCard(cornerRadius = 22.dp, accentTint = verdictColor, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = verdictLabel(lang, record.finalVerdict),
                        style = MaterialTheme.typography.titleLarge,
                        color = verdictColor
                    )
                    Text(
                        text = "${record.finalConfidence}% ${str(R.string.est)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = verdictColor
                    )
                }
                Text(
                    text = str(R.string.this_is_a_probabilistic_estimate_never_100_certa),
                    style = MaterialTheme.typography.labelSmall,
                    color = glass.subtleText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    record.speakerSimilarity?.let { sim ->
                        StatChip(
                            label = str(R.string.voice_match),
                            value = "$sim%",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    StatChip(
                        label = str(R.string.synthetic_score_pyvo),
                        value = "${record.syntheticPercent}%",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Highest Risk Moment
        record.highestRiskMoment?.let { peak ->
            val peakColor = riskColorFor(peak.verdict)
            LiquidGlassCard(cornerRadius = 20.dp, accentTint = peakColor, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = str(R.string.highest_risk_moment_formatdurationmmss_peak_time, formatDurationMMSS(peak.timestampSec)),
                        style = MaterialTheme.typography.titleSmall,
                        color = peakColor
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (lang == AppLanguage.AR) peak.reasonAr else peak.reasonEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Key Reasons
        if (reasons.isNotEmpty()) {
            Text(
                text = str(R.string.key_reasons),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            reasons.forEach { r ->
                Text(
                    text = "• $r",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                )
            }
        }

        // Timeline Notes
        if (record.timelineNotes.isNotEmpty()) {
            Text(
                text = str(R.string.timeline_of_notes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            record.timelineNotes.forEach { note ->
                val noteColor = riskColorFor(note.severity)
                LiquidGlassCard(cornerRadius = 16.dp, accentTint = noteColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = note.formattedTimestamp(),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = noteColor
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (lang == AppLanguage.AR) note.textAr else note.textEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (!record.isDemo && record.phoneNumber.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onCallBack,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Filled.Call, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(str(R.string.call_back_number))
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    val glass = LocalLiquidGlass.current
    LiquidGlassCard(cornerRadius = 14.dp, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = glass.subtleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun verdictLabel(lang: AppLanguage, level: RiskLevel): String = when (level) {
    RiskLevel.LISTENING -> str(R.string.listening)
    RiskLevel.SAFE -> str(R.string.safe_2)
    RiskLevel.SUSPICIOUS -> str(R.string.suspicious_2)
    RiskLevel.DANGER -> str(R.string.danger_2)
}

/**
 * صف لمكالمة من سجل الموبايل مش متسجلة. بيقول صريح إنها مش متسجلة وليه، بدل ما تختفي.
 */
@Composable
private fun UnrecordedCallRow(call: com.example.data.SystemCall, onCallBack: () -> Unit) {
    val lang = LocalAppLanguage.current
    val time = remember(call.atMillis) {
        java.text.SimpleDateFormat("dd/MM  HH:mm", java.util.Locale.US).format(java.util.Date(call.atMillis))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = call.name.ifBlank { call.number },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = str(R.string.time_call_durationsec_s_not_recorded_aman_did_no, time, call.durationSec),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
            )
        }
        IconButton(onClick = onCallBack) {
            Icon(Icons.Filled.Call, contentDescription = str(R.string.call_2), modifier = Modifier.size(18.dp))
        }
    }
}

/** صف تسجيل: الرقم والوقت والمدة والحجم، ومعاه تشغيل ومشاركة ومسح. */
@Composable
private fun RecordingRow(record: CallSummaryRecord, onDelete: () -> Unit) {
    val lang = LocalAppLanguage.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var playing by remember { mutableStateOf(false) }
    val player = remember { androidx.compose.runtime.mutableStateOf<android.media.MediaPlayer?>(null) }
    val time = remember(record.startedAt) {
        java.text.SimpleDateFormat("dd/MM  HH:mm", java.util.Locale.US).format(java.util.Date(record.startedAt))
    }
    val uri = remember(record.recordingUri) { record.recordingUri?.let { ref ->
        if (ref.startsWith("content://")) android.net.Uri.parse(ref) else android.net.Uri.fromFile(java.io.File(ref))
    } }
    val sizeText = remember(record.recordingUri) {
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri!!, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).let { bytes ->
            if (bytes <= 0) "" else String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
        }
    }

    androidx.compose.foundation.layout.Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Text(
            text = record.contactName.ifBlank { record.phoneNumber },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = listOf(time, "${record.durationSec} ث", sizeText).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = {
                if (playing) {
                    runCatching { player.value?.stop(); player.value?.release() }
                    player.value = null
                    playing = false
                } else {
                    runCatching {
                        val mp = android.media.MediaPlayer()
                        mp.setDataSource(context, uri!!)
                        mp.setOnCompletionListener {
                            playing = false
                            it.release()
                            player.value = null
                        }
                        mp.prepare()
                        mp.start()
                        player.value = mp
                        playing = true
                    }.onFailure { playing = false }
                }
            }) { Text(if (playing) str(R.string.stop) else str(R.string.play)) }

            TextButton(onClick = {
                runCatching {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "audio/wav"
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(android.content.Intent.createChooser(send, record.contactName))
                }
            }) { Text(str(R.string.share)) }

            TextButton(onClick = {
                runCatching { player.value?.release() }
                player.value = null
                playing = false
                onDelete()
            }) { Text(str(R.string.delete_2)) }
        }
    }
}
