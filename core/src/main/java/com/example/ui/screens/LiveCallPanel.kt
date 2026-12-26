package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ScamNumbers
import com.example.ml.LiveTranscript
import com.example.model.LiveCallUiState
import com.example.model.RiskLevel
import com.example.service.AmanServiceBridge
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.theme.PaperPalette
import com.example.ui.i18n.tr
import com.example.R
import com.example.ui.i18n.str

/**
 * شاشة المكالمة لهذه الميزة: كلام الطرف التاني هو العنصر الأساسي، ونسبة الشك مؤشر صغير واضح.
 *
 * ثلاث حالات لازم تبان، وكلها مقصودة:
 *  - الموديل مش متحمّل (Pro بس): بنقولها صريح بدل شاشة فاضية. Lite بيشوف «بيسمع…» على طول.
 *  - الموديل جاهز ولسه مفيش كلام مفهوم: «بيسمع…».
 *  - في كلام: آخر الكلام بخط كبير يتقري في لمحة، وتحته نسبة الشك والسبب في سطر واحد.
 *
 * وفوق كل ده سطر صغير بيقول الصوت جاي منين: مسار المكالمة المباشر ولا المايك (جودة أقل).
 */
@Composable
fun LiveCallPanel(
    modifier: Modifier = Modifier,
    // قيم اختيارية للعرض في الاختبارات والمعاينة فقط؛ في التطبيق بتيجي من الحالة الحقيقية.
    transcriptOverride: String? = null,
    riskOverride: Int? = null,
    routeOverride: String? = null,
    modelReadyOverride: Boolean? = null
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val transcript by LiveTranscript.state.collectAsState()
    val pipelineFlow = remember {
        AmanServiceBridge.activePipeline?.state ?: kotlinx.coroutines.flow.MutableStateFlow(LiveCallUiState())
    }
    val pipelineState by pipelineFlow.collectAsState()
    val modelReady = modelReadyOverride ?: remember { LiveTranscript.isReady(context) }
    // Lite مالوش دعوة بأي موديل: لو مش متحمّل بنعرض «بيسمع…» زي أي شاشة فاضية.
    val pro = remember { ScamNumbers.isPro(context) }

    val route = routeOverride ?: pipelineState.audioSourceLabel
    val direct = route.startsWith("FAR_END")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_call_panel")
            .background(PaperPalette.paper.copy(alpha = 0.96f), MaterialTheme.shapes.large)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // منين الصوت جاي - سطر واحد صغير
        Text(
            text = when {
                route.isEmpty() -> str(R.string.starting_to_listen)
                direct -> str(R.string.the_caller_s_audio_direct)
                else -> str(R.string.from_the_microphone_lower_quality)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (direct) PaperPalette.green else PaperPalette.mustard
        )

        // الكلام نفسه - العنصر الأساسي
        val text = (transcriptOverride ?: transcript.text).trim()
        when {
            !modelReady && pro -> Text(
                text = str(R.string.the_speech_model_is_not_downloaded_get_it_from_t),
                fontSize = 18.sp,
                color = PaperPalette.mustard
            )
            text.isEmpty() -> Text(
                text = str(R.string.listening_nothing_recognised_yet),
                fontSize = 20.sp,
                color = PaperPalette.inkFaint
            )
            else -> Text(
                text = text.takeLast(220),
                fontSize = 26.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold,
                color = PaperPalette.ink,
                textAlign = TextAlign.Start,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }

        // نسبة الشك - مؤشر صغير واضح، والسبب في سطر واحد
        val percent = riskOverride ?: maxOf(transcript.risk, pipelineState.confidencePercent)
        val danger = percent >= 60 || pipelineState.riskLevel == RiskLevel.DANGER
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = str(R.string.percent_risk, percent),
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = if (danger) PaperPalette.red else PaperPalette.green
            )
            val reason = pipelineState.reasonsAr.firstOrNull().orEmpty()
            if (reason.isNotBlank()) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = PaperPalette.inkSoft
                )
            }
        }
    }
}
