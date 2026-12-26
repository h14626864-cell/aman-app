package com.example.ml

import kotlin.math.abs
import kotlin.math.max

/**
 * بيقطع الصوت لمقاطع على السكوت.
 * منطق خالص من غير أندرويد، عشان يتست على الـ JVM.
 *
 * الطاقة بتتحسب لكل فريم 20ms، وأرضية الضوضاء بتتعلّم من السكوت نفسه.
 * القطع بيحصل في حالتين: سكوت مستمر 400ms، أو سقف 4 ثواني كلام متواصل.
 */
class VadSegmenter(
    private val frame: Int = 320,
    private val silenceMs: Int = 400,
    private val minSegMs: Int = 500,
    private val maxSegMs: Int = 4000,
    private val minLevel: Double = 260.0,
) {
    data class Segment(val pcm: ShortArray, val reason: String)

    private val silenceFrames = silenceMs / 20
    private val minSamples = minSegMs * 16
    private val maxSamples = maxSegMs * 16

    private var buf = ShortArray(0)
    private var noiseFloor = 180.0
    private var inSpeech = false
    private var silenceRun = 0
    private var segStart = 0
    private var scanPos = 0

    fun feed(pcm: ShortArray): List<Segment> {
        buf = buf + pcm
        val out = ArrayList<Segment>(1)
        while (true) {
            var cutAt = -1
            var reason = ""
            while (cutAt < 0 && scanPos + frame <= buf.size) {
                var sum = 0L
                for (i in scanPos until scanPos + frame) sum += abs(buf[i].toInt())
                val level = sum.toDouble() / frame
                val speech = level > max(noiseFloor * 2.5, minLevel)
                if (speech) {
                    if (!inSpeech) {
                        inSpeech = true
                        segStart = scanPos
                        silenceRun = 0
                    }
                    silenceRun = 0
                } else {
                    noiseFloor = noiseFloor * 0.95 + level * 0.05
                    if (inSpeech) {
                        silenceRun++
                        if (silenceRun >= silenceFrames) {
                            cutAt = scanPos + frame - silenceRun * frame
                            reason = "silence"
                        }
                    }
                }
                if (cutAt < 0) {
                    scanPos += frame
                    if (inSpeech && scanPos - segStart >= maxSamples) {
                        cutAt = scanPos
                        reason = "ceiling"
                    }
                }
            }
            if (cutAt < 0) break
            val end = cutAt.coerceIn(0, buf.size)
            val seg = if (end > segStart) buf.copyOfRange(segStart, end) else ShortArray(0)
            buf = buf.copyOfRange(end, buf.size)
            scanPos = 0
            segStart = 0
            inSpeech = false
            silenceRun = 0
            if (seg.size >= minSamples &&
                seg.sumOf { abs(it.toInt()).toLong() } / seg.size >= 100
            ) {
                out.add(Segment(seg, reason))
            }
        }
        return out
    }

    fun reset() {
        buf = ShortArray(0)
        noiseFloor = 180.0
        inSpeech = false
        silenceRun = 0
        segStart = 0
        scanPos = 0
    }
}
