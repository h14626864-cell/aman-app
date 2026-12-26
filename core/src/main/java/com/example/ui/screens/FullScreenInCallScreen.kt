package com.example.ui.screens

import android.telecom.Call
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PaperPalette
import androidx.compose.ui.unit.sp
import com.example.model.AppLanguage
import com.example.model.LiveCallUiState
import com.example.model.RiskLevel
import com.example.model.formatDurationMMSS
import com.example.service.SimAccountOption
import com.example.service.SystemCallUiState
import com.example.ui.components.FloatingAlertActionsGlassDock
import com.example.ui.components.FloatingLiquidCallCard
import com.example.ui.components.FloatingListeningGlassCard
import com.example.ui.components.FloatingLiveNoteGlassBubble
import com.example.ui.components.FloatingSpeakerPromptGlassCard
import com.example.ui.components.FloatingVerdictGlassCard
import com.example.ui.components.LiquidAuroraBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassCircleButton
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.riskColorFor
import com.example.ui.i18n.AmanCopy
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.tr
import com.example.ui.theme.AmanDangerRed
import com.example.ui.theme.AmanSafeGreen
import com.example.ui.theme.AmanSuspiciousAmber
import com.example.ui.theme.DarkKeySurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.delay
import com.example.R
import com.example.ui.i18n.str

/**
 * Flagship Native OLED-Black Full-Screen In-Call & Incoming Call Interface.
 * - Rich, tactile incoming call experience with breathing Liquid Glass portrait medallion,
 *   caller voiceprint verification status, SIM line badge, 1-tap "Answer with Speaker + Aman",
 *   ringer silence, quick SMS decline sheet, and sculpted halo Accept/Decline controls.
 * - Instant Dual-SIM picker when Telecom enters STATE_SELECT_PHONE_ACCOUNT.
 * - Restrained frosted-glass Aman live analysis strip during active calls.
 */
@Composable
fun FullScreenInCallScreen(
    systemCall: SystemCallUiState,
    liveState: LiveCallUiState,
    familySafeWord: String,
    liveNotesEnabled: Boolean,
    onSelectSim: (SimAccountOption) -> Unit,
    onAnswer: (enableSpeaker: Boolean) -> Unit,
    onSilenceRinger: () -> Unit,
    onQuickSmsReply: (phoneNumber: String, message: String) -> Unit,
    onDeclineOrHangUp: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onDtmfDigit: (Char) -> Unit,
    onDismissAfterEnd: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val haptic = LocalHapticFeedback.current

    var showDtmfPad by remember { mutableStateOf(false) }
    var dtmfBuffer by remember { mutableStateOf("") }
    var callDurationSec by remember { mutableIntStateOf(0) }
    var showQuickSmsSheet by remember { mutableStateOf(false) }

    var showSecurityQuestion by remember { mutableStateOf(false) }
    var questionIdx by remember { mutableIntStateOf(0) }
    var showSafeWord by remember { mutableStateOf(false) }
    var revealSafeWordText by remember { mutableStateOf(false) }

    val questions = if (lang == AppLanguage.AR) AmanCopy.securityQuestionsAr else AmanCopy.securityQuestionsEn

    LaunchedEffect(systemCall.callState, systemCall.connectedAtMs) {
        if (systemCall.callState == Call.STATE_ACTIVE && systemCall.connectedAtMs > 0L) {
            while (true) {
                callDurationSec = ((System.currentTimeMillis() - systemCall.connectedAtMs) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                delay(1000L)
            }
        }
    }

    val isRinging = systemCall.callState == Call.STATE_RINGING
    val isSelectingSim = systemCall.callState == Call.STATE_SELECT_PHONE_ACCOUNT &&
        systemCall.availableSimAccounts.isNotEmpty()
    val isDialing = systemCall.callState == Call.STATE_DIALING ||
        systemCall.callState == Call.STATE_CONNECTING ||
        (systemCall.callState == Call.STATE_SELECT_PHONE_ACCOUNT && !isSelectingSim)
    val isDisconnected = !systemCall.hasCall

    val ambientTint = when {
        liveState.isActive && liveState.verdictRevealed &&
            (liveState.riskLevel == RiskLevel.SUSPICIOUS || liveState.riskLevel == RiskLevel.DANGER) ->
            riskColorFor(liveState.riskLevel)
        isRinging && systemCall.hasEnrolledVoiceprint -> AmanSafeGreen
        else -> null
    }

    val displayName = systemCall.callerDisplayName.ifBlank {
        liveState.contactName.ifBlank { str(R.string.caller) }
    }
    val displayNumber = systemCall.phoneNumber.ifBlank { liveState.phoneNumber }

    val statusLine = when {
        isDisconnected -> systemCall.disconnectCauseLabel?.takeIf { it.isNotBlank() }
            ?: str(R.string.call_ended)
        isSelectingSim -> str(R.string.choose_sim_line)
        isRinging -> str(R.string.incoming_call)
        isDialing -> str(R.string.calling)
        systemCall.isOnHold -> str(R.string.on_hold)
        else -> formatDurationMMSS(maxOf(callDurationSec, liveState.elapsedSec))
    }

    val simBadgeText = systemCall.activeSimLabel?.takeIf { it.isNotBlank() }
        ?: systemCall.activeSimSlot?.let { slot ->
            str(R.string.sim_slot, slot)
        }

    LiquidAuroraBackground(accentOverride = ambientTint) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(if (isRinging || isDialing || isSelectingSim) 12.dp else 8.dp))

            // Top SIM & Call Status Pill
            LiquidGlassPill(
                accentTint = if (isRinging && systemCall.hasEnrolledVoiceprint) AmanSafeGreen else null
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isRinging) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(AmanSafeGreen)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = if (!isRinging && !isDialing && !isDisconnected && !isSelectingSim) {
                                JetBrainsMonoFamily
                            } else {
                                MaterialTheme.typography.labelLarge.fontFamily
                            },
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!simBadgeText.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.subtleText
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.SimCard,
                            contentDescription = null,
                            tint = AmanSafeGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = simBadgeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Caller Name
            Text(
                text = displayName,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 33.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (displayNumber.isNotBlank() && displayNumber != displayName) {
                Spacer(Modifier.height(4.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = displayNumber,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            letterSpacing = 0.8.sp
                        ),
                        color = glass.subtleText
                    )
                }
            }

            // Middle Dynamic Stage
            when {
                isSelectingSim -> {
                    Spacer(Modifier.weight(0.4f))
                    CallerPortraitMedallion(
                        displayName = displayName,
                        hasEnrolledVoiceprint = systemCall.hasEnrolledVoiceprint,
                        isProtectedContact = systemCall.isProtectedContact,
                        isAnimating = false
                    )
                    Spacer(Modifier.height(22.dp))
                    // Dual-SIM Picker Card
                    FloatingLiquidCallCard(
                        accentColor = Color.White,
                        cornerRadius = 26.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 390.dp)
                            .testTag("sim_selector_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = str(R.string.select_sim_line_for_call),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            systemCall.availableSimAccounts.forEach { sim ->
                                SimOptionRowCard(
                                    sim = sim,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSelectSim(sim)
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(0.6f))
                }

                isRinging -> {
                    Spacer(Modifier.weight(0.35f))

                    // Sculpted Breathing Liquid Glass Portrait Medallion
                    CallerPortraitMedallion(
                        displayName = displayName,
                        hasEnrolledVoiceprint = systemCall.hasEnrolledVoiceprint,
                        isProtectedContact = systemCall.isProtectedContact,
                        isAnimating = true
                    )

                    Spacer(Modifier.height(20.dp))

                    // Caller Trust & Voiceprint Readiness Glass Card
                    IncomingCallerTrustCard(
                        hasVoiceprint = systemCall.hasEnrolledVoiceprint,
                        isProtected = systemCall.isProtectedContact,
                        sampleSec = systemCall.enrolledSampleSec
                    )

                    Spacer(Modifier.weight(0.65f))
                }

                isDialing || isDisconnected -> {
                    Spacer(Modifier.weight(0.4f))

                    CallerPortraitMedallion(
                        displayName = displayName,
                        hasEnrolledVoiceprint = systemCall.hasEnrolledVoiceprint || liveState.hasEnrolledVoiceprint,
                        isProtectedContact = systemCall.isProtectedContact,
                        isAnimating = isDialing
                    )

                    Spacer(Modifier.height(18.dp))

                    if (isDialing) {
                        LiquidGlassCard(
                            cornerRadius = 20.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 360.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    tint = AmanSafeGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = str(R.string.aman_starts_scoring_the_call_as_soon_as_it_conne),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(0.6f))
                }

                else -> {
                    // Active Connected Call: Refined Aman Live Protection Layer
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 14.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FloatingSpeakerPromptGlassCard(
                            isSpeakerOn = systemCall.isSpeakerOn,
                            onToggleSpeaker = onToggleSpeaker
                        )

                        if (liveState.isActive) {
                            val warning = if (lang == AppLanguage.AR) liveState.warningBannerAr else liveState.warningBannerEn
                            AnimatedVisibility(visible = !warning.isNullOrBlank()) {
                                FloatingLiquidCallCard(
                                    accentColor = glass.suspicious,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = warning.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.suspicious,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }

                            AnimatedContent(
                                targetState = liveState.verdictRevealed,
                                transitionSpec = {
                                    fadeIn(spring(stiffness = Spring.StiffnessLow)) togetherWith fadeOut()
                                },
                                label = "incall_verdict_anim"
                            ) { revealed ->
                                if (!revealed) {
                                    FloatingListeningGlassCard(
                                        elapsedSec = liveState.elapsedSec,
                                        warmupProgress = liveState.warmupProgress,
                                        amplitudes = liveState.liveAmplitudes,
                                        pyvoVerdict = liveState.pyvoVerdict,
                                        pyvoProbability = liveState.pyvoProbability,
                                        pyvoAlarm = liveState.pyvoAlarm,
                                        pyvoModelLoaded = liveState.pyvoModelLoaded
                                    )
                                } else {
                                    FloatingVerdictGlassCard(
                                        riskLevel = liveState.riskLevel,
                                        confidencePercent = liveState.confidencePercent,
                                        speakerSimilarityPercent = liveState.speakerSimilarityPercent,
                                        syntheticPercent = liveState.syntheticPercent,
                                        pyvoVerdict = liveState.pyvoVerdict,
                                        pyvoProbability = liveState.pyvoProbability,
                                        pyvoAlarm = liveState.pyvoAlarm,
                                        pyvoModelLoaded = liveState.pyvoModelLoaded,
                                        pyvoAnalyzing = liveState.pyvoAnalyzing,
                                        reasons = if (lang == AppLanguage.AR) liveState.reasonsAr else liveState.reasonsEn,
                                        amplitudes = liveState.liveAmplitudes
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = liveState.verdictRevealed &&
                                    (liveState.riskLevel == RiskLevel.SUSPICIOUS || liveState.riskLevel == RiskLevel.DANGER)
                            ) {
                                FloatingAlertActionsGlassDock(
                                    accentColor = riskColorFor(liveState.riskLevel),
                                    isDemo = false,
                                    phoneNumber = displayNumber,
                                    familySafeWord = familySafeWord,
                                    currentSecurityQuestion = questions[questionIdx],
                                    showSecurityQuestion = showSecurityQuestion,
                                    showSafeWord = showSafeWord,
                                    revealSafeWordText = revealSafeWordText,
                                    onToggleSecurityQuestion = {
                                        showSecurityQuestion = !showSecurityQuestion
                                        showSafeWord = false
                                    },
                                    onNextSecurityQuestion = { questionIdx = (questionIdx + 1) % questions.size },
                                    onToggleSafeWord = {
                                        showSafeWord = !showSafeWord
                                        showSecurityQuestion = false
                                    },
                                    onToggleRevealSafeWord = { revealSafeWordText = !revealSafeWordText },
                                    onCallBackSavedNumber = onDeclineOrHangUp
                                )
                            }

                            if (liveNotesEnabled && liveState.notes.isNotEmpty()) {
                                liveState.notes.reversed().take(4).forEach { note ->
                                    FloatingLiveNoteGlassBubble(note = note)
                                }
                            }
                        }
                    }
                }
            }

            // Optional In-Call DTMF Pad
            AnimatedVisibility(
                visible = showDtmfPad && !isRinging && !isDisconnected && !isSelectingSim,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                InCallDtmfPad(
                    enteredDigits = dtmfBuffer,
                    onDigit = { ch ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        dtmfBuffer += ch
                        onDtmfDigit(ch)
                    },
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            // Bottom Native Phone Controls
            when {
                isDisconnected -> {
                    Box(
                        modifier = Modifier
                            .clip(com.example.ui.theme.AmanPill)
                            .background(if (glass.isDark) DarkKeySurface else PaperPalette.paperWarm)
                            .clickable(onClick = onDismissAfterEnd)
                            .padding(horizontal = 36.dp, vertical = 14.dp)
                            .testTag("incall_close_button")
                    ) {
                        Text(
                            text = str(R.string.close),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                isRinging -> {
                    IncomingCallBottomStage(
                        isRingerSilenced = systemCall.isRingerSilenced,
                        showQuickSmsSheet = showQuickSmsSheet,
                        onToggleQuickSms = { showQuickSmsSheet = !showQuickSmsSheet },
                        onSendQuickSms = { msg ->
                            showQuickSmsSheet = false
                            onQuickSmsReply(displayNumber, msg)
                        },
                        onSilenceRinger = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSilenceRinger()
                        },
                        onAnswerWithSpeaker = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAnswer(true)
                        },
                        onAnswerNormal = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAnswer(false)
                        },
                        onDecline = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDeclineOrHangUp()
                        }
                    )
                }

                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        if (!isSelectingSim) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 360.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                NativeInCallActionButton(
                                    icon = if (systemCall.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                    label = str(R.string.mute),
                                    active = systemCall.isMuted,
                                    onClick = onToggleMute,
                                    tag = "incall_mute_button"
                                )
                                NativeInCallActionButton(
                                    icon = Icons.Filled.Dialpad,
                                    label = str(R.string.keypad),
                                    active = showDtmfPad,
                                    onClick = { showDtmfPad = !showDtmfPad },
                                    tag = "incall_keypad_button"
                                )
                                NativeInCallActionButton(
                                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                                    label = str(R.string.speaker),
                                    active = systemCall.isSpeakerOn,
                                    onClick = onToggleSpeaker,
                                    tag = "incall_speaker_button"
                                )
                                NativeInCallActionButton(
                                    icon = if (systemCall.isOnHold) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    label = str(R.string.hold),
                                    active = systemCall.isOnHold,
                                    onClick = onToggleHold,
                                    tag = "incall_hold_button"
                                )
                            }
                        }

                        // Solid iOS Red Hang Up Button with subtle outer halo
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(AmanDangerRed.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(CircleShape)
                                    .background(AmanDangerRed)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onDeclineOrHangUp()
                                    }
                                    .testTag("incall_hangup_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CallEnd,
                                    contentDescription = str(R.string.end_call),
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sculpted 3-ring breathing Liquid Glass portrait medallion for incoming and dialing calls.
 */
@Composable
private fun CallerPortraitMedallion(
    displayName: String,
    hasEnrolledVoiceprint: Boolean,
    isProtectedContact: Boolean,
    isAnimating: Boolean
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current

    val infiniteTransition = rememberInfiniteTransition(label = "caller_portrait_pulse")
    val outerScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = if (isAnimating) 1.12f else 0.98f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outer_ring_scale"
    )
    val midScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = if (isAnimating) 1.06f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mid_ring_scale"
    )

    val badgeAccent = when {
        hasEnrolledVoiceprint -> AmanSafeGreen
        isProtectedContact -> Color.White
        else -> AmanSuspiciousAmber
    }

    val initialChar = displayName.trim().firstOrNull { it.isLetter() }?.uppercaseChar()?.toString()

    Box(
        modifier = Modifier.size(182.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer breathing frosted ring
        Box(
            modifier = Modifier
                .size(176.dp)
                .scale(outerScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            badgeAccent.copy(alpha = if (glass.isDark) 0.12f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .border(
                    width = 0.8.dp,
                    color = if (glass.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
                    shape = CircleShape
                )
        )

        // Middle glass halo ring
        Box(
            modifier = Modifier
                .size(142.dp)
                .scale(midScale)
                .clip(CircleShape)
                .background(
                    if (glass.isDark) PaperPalette.kraftShade.copy(alpha = 0.85f)
                    else PaperPalette.paper.copy(alpha = 0.7f)
                )
                .border(
                    width = 0.8.dp,
                    color = if (glass.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.08f),
                    shape = CircleShape
                )
        )

        // Inner sculpted Liquid Glass Avatar Medallion
        Box(
            modifier = Modifier
                .size(108.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (glass.isDark) {
                            listOf(PaperPalette.kraftLight, PaperPalette.paperWarm)
                        } else {
                            listOf(PaperPalette.paper, PaperPalette.paperWarm)
                        }
                    )
                )
                .border(
                    width = 1.1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (glass.isDark) 0.30f else 0.9f),
                            badgeAccent.copy(alpha = 0.35f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (initialChar != null) {
                Text(
                    text = initialChar,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(46.dp)
                )
            }
        }

        // Bottom-docked Verification Pill on the Medallion Rim
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clip(com.example.ui.theme.AmanPill)
                .background(if (glass.isDark) PaperPalette.paper else Color.White)
                .border(
                    width = 0.8.dp,
                    color = badgeAccent.copy(alpha = 0.55f),
                    shape = com.example.ui.theme.AmanPill
                )
                .padding(horizontal = 11.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (hasEnrolledVoiceprint) Icons.Filled.VerifiedUser else Icons.Filled.Shield,
                    contentDescription = null,
                    tint = badgeAccent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = when {
                        hasEnrolledVoiceprint -> str(R.string.voiceprint_enrolled_2)
                        isProtectedContact -> str(R.string.protected_contact)
                        else -> str(R.string.aman_shield_ready)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun IncomingCallerTrustCard(
    hasVoiceprint: Boolean,
    isProtected: Boolean,
    sampleSec: Int
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val accent = when {
        hasVoiceprint -> AmanSafeGreen
        isProtected -> Color.White
        else -> AmanSuspiciousAmber
    }

    FloatingLiquidCallCard(
        accentColor = accent,
        cornerRadius = 22.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 370.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (hasVoiceprint) Icons.Filled.VerifiedUser else Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        hasVoiceprint -> str(R.string.enrolled_voiceprint_samplesec_coerceatleast_15_s, sampleSec.coerceAtLeast(15))
                        isProtected -> str(R.string.protected_family_contact)
                        else -> str(R.string.aman_is_watching_this_call)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        hasVoiceprint -> str(R.string.aman_will_verify_caller_s_voice_against_their_re)
                        else -> str(R.string.tap_answer_with_speaker_so_aman_can_hear_and_ver)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            }
        }
    }
}

@Composable
private fun IncomingCallBottomStage(
    isRingerSilenced: Boolean,
    showQuickSmsSheet: Boolean,
    onToggleQuickSms: () -> Unit,
    onSendQuickSms: (String) -> Unit,
    onSilenceRinger: () -> Unit,
    onAnswerWithSpeaker: () -> Unit,
    onAnswerNormal: () -> Unit,
    onDecline: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current

    val infiniteTransition = rememberInfiniteTransition(label = "accept_halo")
    val acceptHaloScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "accept_scale"
    )

    val quickReplies = if (lang == AppLanguage.AR) {
        listOf(
            "لا أستطيع التحدث الآن، سأتصل بك لاحقاً.",
            "أنا في اجتماع حالياً، أرسل لي رسالة.",
            "سأعاود الاتصال بك بعد قليل."
        )
    } else {
        listOf(
            "Can't talk right now, I'll call you back.",
            "In a meeting — please text me.",
            "I'll call you back in a few minutes."
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 370.dp)
            .padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Expandable Quick SMS Decline Replies Card
        AnimatedVisibility(
            visible = showQuickSmsSheet,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            FloatingLiquidCallCard(
                accentColor = Color.White,
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = str(R.string.decline_with_quick_message),
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.subtleText
                    )
                    quickReplies.forEach { reply ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(if (glass.isDark) PaperPalette.paperWarm else PaperPalette.paperWarm)
                                .clickable { onSendQuickSms(reply) }
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Text(
                                text = reply,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Featured 1-Tap "Answer with Speaker + Aman Protection" Pill Button
        FloatingLiquidCallCard(
            accentColor = AmanSafeGreen,
            cornerRadius = 999.dp,
            onClick = onAnswerWithSpeaker,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("incall_accept_speaker_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = AmanSafeGreen,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = str(R.string.answer_on_speaker_aman_shield),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Secondary Quick Actions Row: Silence Ringtone & Quick SMS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassPill(
                onClick = onSilenceRinger,
                accentTint = if (isRingerSilenced) AmanSuspiciousAmber else null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("incall_silence_ringer_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isRingerSilenced) Icons.Filled.NotificationsOff else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = null,
                        tint = if (isRingerSilenced) AmanSuspiciousAmber else glass.subtleText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isRingerSilenced) {
                            str(R.string.silenced)
                        } else {
                            str(R.string.silence)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isRingerSilenced) AmanSuspiciousAmber else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            LiquidGlassPill(
                onClick = onToggleQuickSms,
                accentTint = if (showQuickSmsSheet) Color.White else null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("incall_quick_sms_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Message,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = str(R.string.quick_sms),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        // Main Sculpted Decline & Accept Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Decline Button with Crimson Halo
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(88.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .background(AmanDangerRed.copy(alpha = 0.15f))
                            .border(0.8.dp, AmanDangerRed.copy(alpha = 0.35f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(AmanDangerRed)
                            .clickable(onClick = onDecline)
                            .testTag("incall_decline_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = str(R.string.decline),
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = str(R.string.decline),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Accept Button with Breathing Emerald Halo
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(88.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .scale(acceptHaloScale)
                            .clip(CircleShape)
                            .background(AmanSafeGreen.copy(alpha = 0.18f))
                            .border(0.9.dp, AmanSafeGreen.copy(alpha = 0.45f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(AmanSafeGreen)
                            .clickable(onClick = onAnswerNormal)
                            .testTag("incall_accept_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = str(R.string.accept),
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = str(R.string.accept),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun SimOptionRowCard(
    sim: SimAccountOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val glass = LocalLiquidGlass.current
    val slotTitle = if (sim.slotNumber == 1) {
        str(R.string.line_1_sim_1)
    } else {
        str(R.string.line_2_sim_2)
    }
    val subtitle = buildString {
        if (sim.carrierName.isNotBlank()) append(sim.carrierName)
        if (sim.numberHint.isNotBlank()) {
            if (isNotEmpty()) append(" • ")
            append(sim.numberHint)
        }
    }.ifBlank {
        str(R.string.cellular_line_sim_slotnumber, sim.slotNumber)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (glass.isDark) PaperPalette.paperWarm else PaperPalette.paperWarm)
            .border(
                width = 0.7.dp,
                color = if (glass.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f),
                shape = MaterialTheme.shapes.medium
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("select_sim_${sim.slotNumber}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AmanSafeGreen.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SimCard,
                    contentDescription = null,
                    tint = AmanSafeGreen,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = slotTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.subtleText
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = null,
            tint = AmanSafeGreen,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Native iOS-style circular in-call action button:
 * Translucent dark charcoal when inactive -> crisp solid white with dark icon when active.
 */
@Composable
private fun NativeInCallActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val glass = LocalLiquidGlass.current
    val bgColor = when {
        active && glass.isDark -> Color.White
        active && !glass.isDark -> PaperPalette.paperWarm
        glass.isDark -> PaperPalette.kraftLight
        else -> PaperPalette.paperWarm
    }
    val iconColor = when {
        active && glass.isDark -> Color.Black
        active && !glass.isDark -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(
                    width = 0.6.dp,
                    color = if (glass.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                    shape = CircleShape
                )
                .clickable(onClick = onClick)
                .testTag(tag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.onSurface else glass.subtleText
        )
    }
}

@Composable
private fun InCallDtmfPad(
    enteredDigits: String,
    onDigit: (Char) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9'),
        listOf('*', '0', '#')
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 280.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (enteredDigits.isNotEmpty()) {
                Text(
                    text = enteredDigits.takeLast(16),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        letterSpacing = 2.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { ch ->
                        LiquidGlassCircleButton(
                            onClick = { onDigit(ch) },
                            size = 56.dp
                        ) {
                            Text(
                                text = ch.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
