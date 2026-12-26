package com.example.pipeline

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.audio.FftMath
import com.example.data.CallRecordDao
import com.example.data.CallRecordEntity
import com.example.ml.AudioDenoiser
import com.example.ml.PyvoConfig
import com.example.ml.PyvoDetector
import com.example.ml.PyvoLiveScorer
import com.example.ml.PyvoSpeechGate
import com.example.ml.PyvoVerdict
import com.example.ml.SpeakerVerifier
import com.example.model.AmanSettings
import com.example.model.HighestRiskMoment
import com.example.model.LiveCallUiState
import com.example.model.LiveNote
import com.example.model.RiskLevel
import com.example.model.SensitivityLevel
import com.example.model.VoiceprintProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "LiveCallPipeline"

data class RawAudioChunk(
    val chunkIndex: Int,
    val timestampSec: Int,
    val pcm16: ShortArray,
    val sampleRate: Int = 16000
)

/**
 * Real-time live call voice-clone analysis pipeline:
 * - Processes consecutive audio chunks without ever blocking the UI.
 * - Combines:
 *   1) On-device denoiser + telephony-band speaker voiceprint matching (rolling window)
 *   2) On-device pyvo 1.7 synthetic-speech detector on the far-end (downlink) audio only, scored
 *      as a sliding 64,600-sample window on a 1 s hop, with a speech gate in front of the model
 *   3) On-device acoustic forensic hint (F0 jitter, shimmer, pitch flatness, spectral flatness)
 * - No audio leaves the device: there is no network path for call audio anywhere in the app.
 * - Persists final verdict, highest risk moment, and timeline notes into Room.
 */
class LiveCallPipeline(
    private val context: Context,
    private val denoiser: AudioDenoiser,
    private val verifier: SpeakerVerifier,
    private val pyvoDetector: PyvoDetector = PyvoDetector(context),
    private val callRecordDao: CallRecordDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Sliding-window pyvo scorer: keeps the rolling far-end buffer, scores the last 64,600 samples
     * every 1 s, and raises the alarm only when 3 of the last 5 scored windows are at or above
     * 0.9138. The first verdict cannot appear before ~4.04 s of audio.
     */
    private val pyvoScorer = PyvoLiveScorer(scoreWindow = { window -> pyvoDetector.scoreWindow(window) })

    private val _state = MutableStateFlow(
        LiveCallUiState(
            activeDenoiserEngine = denoiser.engineName,
            activeVerifierEngine = verifier.engineName,
            pyvoEngineName = pyvoDetector.engineName,
            pyvoModelLoaded = pyvoDetector.isModelLoaded
        )
    )
    val state: StateFlow<LiveCallUiState> = _state.asStateFlow()

    private var chunkChannel: Channel<RawAudioChunk>? = null
    private var workerJob: Job? = null
    private var timerJob: Job? = null

    private var enrolledVoiceprint: VoiceprintProfile? = null
    private var currentSettings: AmanSettings = AmanSettings()
    private var sessionStartTimeMs: Long = 0L

    // Rolling windows
    private val rollingSimilarity = ArrayDeque<Float>()
    private var worstVerdict: RiskLevel? = null
    private var worstConfidence = 0
    private var voiceBuffer = ShortArray(0)
    private var lastProbe: com.example.model.VoiceprintProfile? = null
    private var lastChunkIndex: Int? = null
    private var silentSamples = 0
    private var lastSyntheticNoteSec = -100
    private var silentStreakCount: Int = 0
    private var isFarEndCapture: Boolean = false
    private var captureNoticeAr: String? = null
    private var captureNoticeEn: String? = null
    private var previousRevealedVerdict: RiskLevel = RiskLevel.LISTENING
    private var previousSimilarityAvg: Int? = null
    private var highestRiskMoment: HighestRiskMoment? = null
    private var noteCounter = 0
    private var pyvoAlarmAnnounced = false

    fun updateSettings(settings: AmanSettings) {
        currentSettings = settings
        _state.update {
            it.copy(
                pyvoEngineName = pyvoDetector.engineName,
                pyvoModelLoaded = pyvoDetector.isModelLoaded
            )
        }
    }

    fun updateSpeakerState(isSpeakerOn: Boolean) {
        _state.update { it.copy(isSpeakerOn = isSpeakerOn) }
    }

    fun updateAudioSourceLabel(label: String) {
        isFarEndCapture = label.startsWith("FAR_END") || label.startsWith("ADB") || label.startsWith("ROOT")
        _state.update { it.copy(audioSourceLabel = label) }
    }

    /**
     * Surfaces a capture problem in the live call UI. The far-end path must never fail
     * quietly and leave the user thinking the call is being analyzed.
     */
    fun reportCaptureProblem(reasonAr: String, reasonEn: String) {
        captureNoticeAr = reasonAr
        captureNoticeEn = reasonEn
        _state.update { it.copy(warningBannerAr = reasonAr, warningBannerEn = reasonEn) }
    }

    fun clearCaptureProblem() {
        captureNoticeAr = null
        captureNoticeEn = null
    }

    fun pushLiveAmplitude(normalizedAmp: Float) {
        _state.update { s ->
            if (!s.isActive) return@update s
            val next = s.liveAmplitudes.drop(1) + normalizedAmp.coerceIn(0.05f, 1f)
            s.copy(liveAmplitudes = next)
        }
    }

    fun startSession(
        contactName: String,
        phoneNumber: String,
        voiceprint: VoiceprintProfile?,
        isDemo: Boolean,
        settings: AmanSettings
    ) {
        stopJobsOnly()
        currentSettings = settings
        enrolledVoiceprint = voiceprint
        sessionStartTimeMs = System.currentTimeMillis()
        rollingSimilarity.clear()
        worstVerdict = null
        worstConfidence = 0
        voiceBuffer = ShortArray(0)
        lastProbe = null
        lastChunkIndex = null
        silentSamples = 0
        lastSyntheticNoteSec = -100
        pyvoScorer.reset()
        silentStreakCount = 0
        isFarEndCapture = false
        captureNoticeAr = null
        captureNoticeEn = null
        previousRevealedVerdict = RiskLevel.LISTENING
        previousSimilarityAvg = null
        highestRiskMoment = null
        noteCounter = 0
        pyvoAlarmAnnounced = false

        _state.value = LiveCallUiState(
            isActive = true,
            isDemo = isDemo,
            contactName = contactName.ifBlank { phoneNumber.ifBlank { "مكالمة نشطة" } },
            phoneNumber = phoneNumber,
            hasEnrolledVoiceprint = voiceprint != null,
            elapsedSec = 0,
            warmupProgress = 0f,
            verdictRevealed = false,
            pyvoAnalyzing = true,
            riskLevel = RiskLevel.LISTENING,
            activeDenoiserEngine = denoiser.engineName,
            activeVerifierEngine = verifier.engineName,
            pyvoEngineName = pyvoDetector.engineName,
            pyvoModelLoaded = pyvoDetector.isModelLoaded,
            pyvoVerdict = PyvoVerdict.NO_VERDICT,
            pyvoProbability = null,
            pyvoWindowsScored = 0,
            pyvoAlarm = false
        )

        val channel = Channel<RawAudioChunk>(
            capacity = 8,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
            onUndeliveredElement = { _ -> _state.update { it.copy(chunksQueued = (it.chunksQueued - 1).coerceAtLeast(0)) } }
        )
        chunkChannel = channel

        timerJob = scope.launch {
            while (isActive) {
                delay(1000L)
                _state.update { s ->
                    if (!s.isActive) return@update s
                    val nextElapsed = s.elapsedSec + 1
                    val progress = (nextElapsed / 6f).coerceIn(0f, 1f)
                    val shouldReveal = s.verdictRevealed
                    s.copy(
                        elapsedSec = nextElapsed,
                        warmupProgress = progress,
                        verdictRevealed = shouldReveal
                    )
                }
            }
        }

        workerJob = scope.launch {
            for (chunk in channel) {
                try {
                    processChunk(chunk)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Chunk #${chunk.chunkIndex} processing error; continuing", e)
                } finally {
                    _state.update { it.copy(chunksQueued = (it.chunksQueued - 1).coerceAtLeast(0)) }
                }
            }
        }
    }

    fun submitChunk(chunk: RawAudioChunk) {
        val ch = chunkChannel ?: return
        _state.update { it.copy(chunksQueued = it.chunksQueued + 1) }
        ch.trySend(chunk)
    }

    suspend fun stopSessionAndSave(): CallRecordEntity? {
        val snapshot = _state.value
        stopJobsOnly()
        _state.update { it.copy(isActive = false) }

        // Fail open: أي مكالمة بدأت لازم تسيب صف في «الأخيرة»، حتى لو مفيش صوت اتسجل.
        if (sessionStartTimeMs <= 0L) return null

        val finalVerdict = worstVerdict ?: RiskLevel.LISTENING
        val finalConfidence = if (worstVerdict != null) worstConfidence else 0

        val entity = CallRecordEntity(
            contactName = snapshot.contactName.ifBlank { snapshot.phoneNumber.ifBlank { "غير معروف" } },
            phoneNumber = snapshot.phoneNumber,
            isDemo = snapshot.isDemo,
            startedAt = if (sessionStartTimeMs > 0) sessionStartTimeMs else System.currentTimeMillis(),
            durationSec = snapshot.elapsedSec,
            finalVerdict = finalVerdict.name,
            finalConfidence = finalConfidence,
            speakerSimilarity = snapshot.speakerSimilarityPercent,
            syntheticPercent = snapshot.syntheticPercent,
            highestRiskTimestampSec = highestRiskMoment?.timestampSec,
            highestRiskScore = highestRiskMoment?.riskScore,
            highestRiskVerdict = highestRiskMoment?.verdict?.name,
            highestRiskReasonAr = highestRiskMoment?.reasonAr,
            highestRiskReasonEn = highestRiskMoment?.reasonEn,
            reasonsArJson = CallRecordEntity.stringListToJson(
                listOfNotNull(captureNoticeAr).takeIf { it.isNotEmpty() }?.plus(snapshot.reasonsAr) ?: snapshot.reasonsAr
            ),
            reasonsEnJson = CallRecordEntity.stringListToJson(
                listOfNotNull(captureNoticeEn).takeIf { it.isNotEmpty() }?.plus(snapshot.reasonsEn) ?: snapshot.reasonsEn
            ),
            timelineNotesJson = LiveNote.listToJson(snapshot.notes),
            recordingUri = com.example.audio.CallRecorder.lastUri
        )
        com.example.audio.CallRecorder.lastUri = null
        callRecordDao.insert(entity)
        return entity
    }

    private fun stopJobsOnly() {
        timerJob?.cancel()
        timerJob = null
        chunkChannel?.close()
        chunkChannel = null
        workerJob?.cancel()
        workerJob = null
    }

    private suspend fun processChunk(chunk: RawAudioChunk) {
        // A dropped chunk breaks continuity: never splice audio across the gap.
        val previousIndex = lastChunkIndex
        if (previousIndex != null && chunk.chunkIndex > previousIndex + 1) {
            pyvoScorer.skipGap((chunk.chunkIndex - previousIndex - 1) * chunk.pcm16.size)
        }
        lastChunkIndex = chunk.chunkIndex
        // لو موديل اللايف متحمّل بنستخدمه (كلمة كلمة)، وإلا بنرجع لـ Whisper.
        if (com.example.ml.SherpaStreaming.isReady(context)) {
            com.example.ml.SherpaStreaming.feed(context, chunk.pcm16)
        } else {
            com.example.ml.LiveTranscript.feed(chunk.pcm16)
        }

        // Silence is fed too, so that old evidence ages out.
        val pyvo = pyvoScorer.feed(chunk.pcm16, chunk.sampleRate)
        val pyvoAlarm = pyvo.alarm

        silentSamples = if (FftMath.computeRmsDb(chunk.pcm16) < -72f) silentSamples + chunk.pcm16.size else 0
        val longSilence = silentSamples >= chunk.sampleRate * 10

        // Voiceprint needs about 5 s of speech, so it runs on its own slower buffer.
        var newProbe = false
        voiceBuffer += chunk.pcm16
        if (voiceBuffer.size >= chunk.sampleRate * 5) {
            val denoised = denoiser.denoise(voiceBuffer, chunk.sampleRate)
            lastProbe = verifier.extractVoiceprint(denoised, chunk.sampleRate)
            voiceBuffer = ShortArray(0)
            newProbe = true
        }
        val probeProfile = lastProbe
        val noisy = probeProfile != null && probeProfile.snrEstimateDb < 4.0f && probeProfile.voicedDurationSec < 0.7f
        val noisyWarningAr = if (noisy) "ضوضاء مرتفعة حولك — قد تقل دقة التحليل مؤقتاً" else null
        val noisyWarningEn = if (noisy) "High background noise — estimate accuracy may be reduced" else null

        val newReasonsAr = mutableListOf<String>()
        val newReasonsEn = mutableListOf<String>()
        val generatedNotes = mutableListOf<LiveNote>()

        for (window in pyvo.newWindows) {
            if (window.gated || window.probability == null) continue
            if (window.verdict == PyvoVerdict.SYNTHETIC) {
                if (chunk.timestampSec - lastSyntheticNoteSec < 10) continue
                lastSyntheticNoteSec = chunk.timestampSec
            }
            when (window.verdict) {
                PyvoVerdict.SYNTHETIC -> {
                    val probability = formatProbability(window.probability)
                    newReasonsAr.add("الصوت في آخر ٤ ثوانٍ يبان مُصنّع (درجة $probability)")
                    newReasonsEn.add("The last four seconds sound synthetic (score $probability)")
                    generatedNotes.add(
                        LiveNote(
                            id = "note_${++noteCounter}",
                            timestampSec = chunk.timestampSec,
                            textAr = "صوت مُصنّع محتمل — درجة $probability (الحد 0.9138)",
                            textEn = "Possibly synthetic voice — score $probability (boundary 0.9138)",
                            severity = RiskLevel.SUSPICIOUS
                        )
                    )
                }
                PyvoVerdict.INCONCLUSIVE -> {
                    // Between the two boundaries: the model declines to decide, so no claim is made.
                }
                else -> Unit
            }
        }

        if (pyvoAlarm && !pyvoAlarmAnnounced) {
            pyvoAlarmAnnounced = true
            val over = pyvo.history.count { it >= PyvoConfig.TAU_HI }
            generatedNotes.add(
                LiveNote(
                    id = "note_${++noteCounter}",
                    timestampSec = chunk.timestampSec,
                    textAr = "تأكيد: $over من آخر ${pyvo.history.size} نوافذ فوق حد التصنيع (0.9138) — الصوت يبان مُصنّع",
                    textEn = "Confirmed: $over of the last ${pyvo.history.size} windows are above the synthetic boundary (0.9138) - the voice sounds synthetic",
                    severity = RiskLevel.DANGER
                )
            )
        } else if (!pyvoAlarm) {
            pyvoAlarmAnnounced = false
        }

        // Speaker verification (rolling average): identity is a separate signal.
        val enrolled = enrolledVoiceprint
        if (newProbe && enrolled != null && probeProfile != null && probeProfile.voicedDurationSec >= 0.4f) {
            val match = verifier.compareVoiceprints(enrolled, probeProfile)
            pushRolling(rollingSimilarity, match.similarityPercent.toFloat(), maxSize = 6)
        }
        val currentSimilarityAvg: Int? = if (rollingSimilarity.isEmpty()) null
        else rollingSimilarity.average().roundToInt().coerceIn(5, 96)

        // Local speaker-match trend note
        if (currentSimilarityAvg != null && chunk.timestampSec >= 20) {
            val prev = previousSimilarityAvg
            if (prev != null && currentSimilarityAvg - prev >= 12) {
                generatedNotes.add(
                    LiveNote(
                        id = "note_${++noteCounter}",
                        timestampSec = chunk.timestampSec,
                        textAr = "تحسّن تطابق الصوت ($currentSimilarityAvg%)",
                        textEn = "Voice match improved ($currentSimilarityAvg%)",
                        severity = RiskLevel.SAFE
                    )
                )
            } else if (prev != null && prev - currentSimilarityAvg >= 14 && currentSimilarityAvg < 52) {
                generatedNotes.add(
                    LiveNote(
                        id = "note_${++noteCounter}",
                        timestampSec = chunk.timestampSec,
                        textAr = "انخفاض تطابق الصوت مع البصمة ($currentSimilarityAvg%)",
                        textEn = "Voice similarity dropped ($currentSimilarityAvg%)",
                        severity = RiskLevel.SUSPICIOUS
                    )
                )
            }
            previousSimilarityAvg = currentSimilarityAvg
        }

        // Only recent pyvo scores count as evidence; with none there is no verdict.
        val evidence = pyvo.history.isNotEmpty() && pyvoDetector.isModelLoaded
        val baseAvgSynth = weightedRecentAverage(ArrayDeque(pyvo.history))
        val fusion = fuseRisk(
            syntheticIndicator = baseAvgSynth,
            speakerSimilarityPercent = currentSimilarityAvg,
            sensitivity = currentSettings.sensitivity,
            confirmedAlarm = pyvoAlarm
        )
        val avgSynth = fusion.syntheticIndicator
        val fusedRisk = fusion.risk
        val computedVerdict = fusion.verdict

        val chunkSupport = (pyvo.windowsScored / 4f).coerceIn(0.48f, 1f)
        val distanceFromBorder = when (computedVerdict) {
            RiskLevel.DANGER -> ((fusedRisk - fusion.dangerThreshold) / (1f - fusion.dangerThreshold)).coerceIn(0f, 1f)
            RiskLevel.SUSPICIOUS -> 0.58f
            else -> ((fusion.suspiciousThreshold - fusedRisk) / fusion.suspiciousThreshold).coerceIn(0f, 1f)
        }
        val confidence = ((58f + distanceFromBorder * 34f) * chunkSupport).roundToInt().coerceIn(45, 95)

        val contactLabel = _state.value.contactName
        val combinedReasonsAr = buildList {
            if (currentSimilarityAvg != null && currentSimilarityAvg < 52) {
                add("تشابه الصوت مع $contactLabel منخفض ($currentSimilarityAvg%)")
            } else if (currentSimilarityAvg != null && currentSimilarityAvg >= 70 && computedVerdict == RiskLevel.SAFE) {
                add("تطابق الصوت مع $contactLabel طبيعي ($currentSimilarityAvg%)")
            }
            addAll(newReasonsAr)
            if (isEmpty()) {
                when (pyvo.verdict) {
                    PyvoVerdict.HUMAN -> add("الصوت بيبان بشري (درجة ${formatProbability(pyvo.lastProbability)})")
                    PyvoVerdict.INCONCLUSIVE -> add("الكاشف مش حاسم في النافذة الأخيرة (بين 0.700 و0.9138)")
                    PyvoVerdict.NO_VERDICT -> add("مفيش كلام كافي في النافذة الأخيرة لسه — الكاشف مستني كلام أوضح")
                    PyvoVerdict.SYNTHETIC -> add("الصوت بيبان مُصنّع")
                }
            }
        }.distinct().take(3)

        val combinedReasonsEn = buildList {
            if (currentSimilarityAvg != null && currentSimilarityAvg < 52) {
                add("Low voice match to $contactLabel ($currentSimilarityAvg%)")
            } else if (currentSimilarityAvg != null && currentSimilarityAvg >= 70 && computedVerdict == RiskLevel.SAFE) {
                add("Voice matches $contactLabel ($currentSimilarityAvg%)")
            }
            addAll(newReasonsEn)
            if (isEmpty()) {
                when (pyvo.verdict) {
                    PyvoVerdict.HUMAN -> add("The voice sounds human (score ${formatProbability(pyvo.lastProbability)})")
                    PyvoVerdict.INCONCLUSIVE -> add("Detector is undecided on the last window (between 0.700 and 0.9138)")
                    PyvoVerdict.NO_VERDICT -> add("Not enough speech in the last window yet - waiting for clearer speech")
                    PyvoVerdict.SYNTHETIC -> add("The voice sounds synthetic")
                }
            }
        }.distinct().take(3)

        val currentHighest = highestRiskMoment
        if (evidence && (currentHighest == null || fusedRisk > currentHighest.riskScore)) {
            highestRiskMoment = HighestRiskMoment(
                timestampSec = chunk.timestampSec,
                riskScore = fusedRisk,
                verdict = computedVerdict,
                reasonAr = combinedReasonsAr.firstOrNull() ?: "تقييم المكالمة",
                reasonEn = combinedReasonsEn.firstOrNull() ?: "Peak call risk estimate"
            )
        }

        val effectiveVerdict = if (evidence) computedVerdict else RiskLevel.LISTENING

        var escalated = false
        if (evidence) {
            val worst = worstVerdict
            if (worst == null || effectiveVerdict.severityRank > worst.severityRank) {
                worstVerdict = effectiveVerdict
                worstConfidence = confidence
            }
            val before = previousRevealedVerdict
            val rose = if (before == RiskLevel.LISTENING) {
                effectiveVerdict.severityRank >= RiskLevel.SUSPICIOUS.severityRank
            } else {
                effectiveVerdict.severityRank > before.severityRank
            }
            if (rose) {
                escalated = true
                triggerRiskVibration(effectiveVerdict)
            }
            previousRevealedVerdict = effectiveVerdict
        }

        val pyvoAnalyzingNow = pyvo.windowsScored == 0
        _state.update { s ->
            val updatedNotes = if (currentSettings.liveNotesEnabled && generatedNotes.isNotEmpty()) {
                (s.notes + generatedNotes).takeLast(30)
            } else {
                s.notes
            }
            s.copy(
                elapsedSec = maxOf(s.elapsedSec, chunk.timestampSec),
                warmupProgress = if (evidence) 1f else s.warmupProgress,
                verdictRevealed = evidence,
                riskLevel = effectiveVerdict,
                confidencePercent = confidence,
                speakerSimilarityPercent = currentSimilarityAvg,
                syntheticPercent = if (evidence) (avgSynth * 100f).roundToInt().coerceIn(0, 100) else 0,
                reasonsAr = combinedReasonsAr,
                reasonsEn = combinedReasonsEn,
                notes = updatedNotes,
                warningBannerAr = listOfNotNull(captureNoticeAr, fusion.bannerAr).joinToString("\n").ifEmpty { null } ?: noisyWarningAr ?:
                    if (longSilence) "مفيش صوت واصل من المكالمة" else null,
                warningBannerEn = listOfNotNull(captureNoticeEn, fusion.bannerEn).joinToString("\n").ifEmpty { null } ?: noisyWarningEn ?:
                    if (longSilence) "No call audio is arriving" else null,
                chunksProcessed = s.chunksProcessed + 1,
                pyvoAnalyzing = pyvoAnalyzingNow,
                pyvoModelMissing = !pyvoDetector.isModelLoaded,
                pyvoEngineName = pyvoDetector.engineName,
                pyvoModelLoaded = pyvoDetector.isModelLoaded,
                pyvoVerdict = pyvo.verdict,
                pyvoProbability = pyvo.lastProbability,
                pyvoWindowsScored = pyvo.windowsScored,
                pyvoAlarm = pyvoAlarm,
                pyvoActiveSpeechSec = pyvo.activeSpeechSec,
                pyvoFlatness = pyvo.flatness,
                escalationTriggerCount = if (escalated) s.escalationTriggerCount + 1 else s.escalationTriggerCount,
                highestRiskMoment = highestRiskMoment
            )
        }
    }

    private data class FusedRisk(
        val verdict: RiskLevel,
        val risk: Float,
        val syntheticIndicator: Float,
        val suspiciousThreshold: Float,
        val dangerThreshold: Float,
        val bannerAr: String?,
        val bannerEn: String?
    )

    /**
     * Turns the pyvo signal (plus the optional voiceprint match) into a risk level.
     *
     * The red level needs the confirmed alarm: 3 of the last 5 scored windows at or above 0.9138.
     * One noisy window can therefore raise "suspicious" but never "danger". The wording stays
     * about the voice sounding synthetic, not about the caller being a scammer.
     */
    private fun fuseRisk(
        syntheticIndicator: Float,
        speakerSimilarityPercent: Int?,
        sensitivity: SensitivityLevel,
        confirmedAlarm: Boolean
    ): FusedRisk {
        val speakerRisk = speakerSimilarityPercent?.let { ((100f - it) / 100f).coerceIn(0f, 1f) }
        val fusedRisk = if (speakerRisk != null) {
            (0.62f * syntheticIndicator + 0.38f * speakerRisk).coerceIn(0f, 1f)
        } else {
            syntheticIndicator.coerceIn(0f, 1f)
        }
        val (suspiciousThreshold, dangerThreshold) = when (sensitivity) {
            SensitivityLevel.LOW -> 0.52f to 0.76f
            SensitivityLevel.BALANCED -> 0.40f to 0.65f
            SensitivityLevel.HIGH -> 0.30f to 0.54f
        }
        val verdict = when {
            confirmedAlarm && fusedRisk >= dangerThreshold -> RiskLevel.DANGER
            confirmedAlarm -> RiskLevel.SUSPICIOUS
            fusedRisk >= suspiciousThreshold -> RiskLevel.SUSPICIOUS
            else -> RiskLevel.SAFE
        }
        val bannerAr = if (!pyvoDetector.isModelLoaded) {
            "نموذج pyvo مش محمّل — كشف الصوت المُصنّع متوقف"
        } else null
        val bannerEn = if (!pyvoDetector.isModelLoaded) {
            "The pyvo model is not loaded - synthetic-voice detection is off"
        } else null
        return FusedRisk(verdict, fusedRisk, syntheticIndicator, suspiciousThreshold, dangerThreshold, bannerAr, bannerEn)
    }

    private fun formatProbability(probability: Float?): String =
        probability?.let { String.format(Locale.US, "%.3f", it) } ?: "—"

    /**
     * Pure-Kotlin local forensic estimate of over-smoothed synthetic voices using
     * micro-pitch jitter, F0 variance, and spectral flatness. Conservative to avoid false alarms,
     * and only used until the first pyvo window is scored.
     */
    private fun computeLocalAcousticSyntheticHint(p: VoiceprintProfile): Float {
        if (p.voicedDurationSec < 1.0f || p.f0MeanHz < 75f) return 0.12f
        var score = 0.08f
        if (p.pitchJitterPercent < 0.45f) score += 0.22f
        else if (p.pitchJitterPercent < 0.70f) score += 0.09f
        if (p.f0StdHz < 8.5f) score += 0.18f
        else if (p.f0StdHz < 12f) score += 0.07f
        if (p.amplitudeShimmerPercent < 1.6f) score += 0.12f
        if (p.spectralFlatness > 0.36f && p.snrEstimateDb > 12f) score += 0.12f
        return score.coerceIn(0.05f, 0.72f)
    }

    private fun weightedRecentAverage(queue: ArrayDeque<Float>): Float {
        if (queue.isEmpty()) return 0f
        var weightedSum = 0f
        var weightTotal = 0f
        queue.forEachIndexed { idx, value ->
            val w = 1f + idx * 0.35f // newer windows weigh more
            weightedSum += value * w
            weightTotal += w
        }
        return weightedSum / weightTotal.coerceAtLeast(1f)
    }

    private fun pushRolling(queue: ArrayDeque<Float>, value: Float, maxSize: Int) {
        if (queue.size >= maxSize) queue.removeFirst()
        queue.addLast(value)
    }

    private fun triggerRiskVibration(verdict: RiskLevel) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            val pattern = if (verdict == RiskLevel.DANGER) {
                longArrayOf(0, 220, 120, 260, 120, 320)
            } else {
                longArrayOf(0, 180, 140, 180)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        } catch (_: Exception) {
        }
    }
}
