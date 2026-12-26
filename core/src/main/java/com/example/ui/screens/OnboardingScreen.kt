package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.LocalContext
import com.example.audio.CallRecorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.ui.components.PaperBackground
import com.example.ui.components.TornCtaButton
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.KufamFamily
import com.example.ui.theme.PaperPalette
import com.example.R
import com.example.ui.i18n.str

private data class Slide(val icon: ImageVector, val title: String, val body: String)

/** Shown until consent is given: three feature slides, then consent. The policy has its own page. */
@Composable
fun OnboardingScreen(
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    var readPolicy by rememberSaveable { mutableStateOf(false) }
    var takeResponsibility by rememberSaveable { mutableStateOf(false) }
    var allowRecording by rememberSaveable { mutableStateOf(false) }
    val slides = listOf(
        Slide(
            Icons.Filled.GraphicEq,
            str(R.string.spot_fake_voices),
            str(R.string.aman_analyses_the_call_and_warns_you_when_the_vo)
        ),
        Slide(
            Icons.Filled.RecordVoiceOver,
            str(R.string.voiceprints_for_your_people),
            str(R.string.enroll_your_family_s_voices_and_aman_compares_ca)
        ),
        Slide(
            Icons.Filled.Lock,
            str(R.string.private_by_design),
            str(R.string.everything_is_analysed_on_your_phone_no_call_aud)
        )
    )
    BackHandler { if (showPolicy) showPolicy = false else if (page > 0) page-- }

    if (showPolicy) {
        PrivacyPolicyPage(onBack = { showPolicy = false }, modifier = modifier)
        return
    }

    PaperBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (page < slides.size) {
                    val slide = slides[page]
                    Icon(slide.icon, contentDescription = null, tint = PaperPalette.green, modifier = Modifier.size(120.dp))
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = slide.title,
                        fontFamily = KufamFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 28.sp,
                        color = PaperPalette.ink,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = slide.body,
                        fontFamily = KufamFamily,
                        fontSize = 16.sp,
                        color = PaperPalette.inkSoft,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(str(R.string.privacy_and_consent), fontFamily = KufamFamily, fontWeight = FontWeight.Black, fontSize = 24.sp, color = PaperPalette.ink)
                    Spacer(Modifier.height(12.dp))
                    ConsentRow(str(R.string.i_accept_the_privacy_policy), readPolicy) { readPolicy = it }
                    Text(
                        text = str(R.string.read_the_privacy_policy),
                        fontFamily = KufamFamily,
                        fontSize = 14.sp,
                        color = PaperPalette.green,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { showPolicy = true }.padding(12.dp)
                    )
                    ConsentRow(str(R.string.i_am_fully_responsible_for_recording_including_t), takeResponsibility) { takeResponsibility = it }
                    ConsentRow(str(R.string.i_agree_to_my_calls_being_recorded), allowRecording) { allowRecording = it }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(slides.size + 1) { index ->
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(if (index == page) PaperPalette.ink else PaperPalette.inkFaint.copy(alpha = 0.35f), CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            if (page < slides.size || (readPolicy && takeResponsibility && allowRecording)) {
                TornCtaButton(
                    text = if (page < slides.size) str(R.string.next) else str(R.string.agree_and_start),
                    onClick = {
                        if (page < slides.size) {
                            page++
                        } else {
                            CallRecorder.giveConsent(context)
                            onStart()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(str(R.string.tick_all_three_to_continue), color = PaperPalette.inkFaint)
            }
        }
    }
}

@Composable
private fun PrivacyPolicyPage(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val lang = LocalAppLanguage.current
    PaperBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 26.dp)) {
            Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(str(R.string.privacy_policy), fontFamily = KufamFamily, fontWeight = FontWeight.Black, fontSize = 24.sp, color = PaperPalette.ink)
                Spacer(Modifier.height(16.dp))
                Text(
                    str(R.string.aman_records_call_audio_and_analyses_it_on_your),
                    fontFamily = KufamFamily, fontSize = 15.sp, color = PaperPalette.inkSoft
                )
            }
            Spacer(Modifier.height(20.dp))
            TornCtaButton(text = str(R.string.back), onClick = onBack, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ConsentRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
        Text(text, fontFamily = KufamFamily, fontSize = 14.sp, color = PaperPalette.ink)
    }
}
