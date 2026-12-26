package com.example.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VadSegmenterTest {

    private fun speech(ms: Int, level: Int = 3000) = ShortArray(ms * 16) { if (it % 2 == 0) level.toShort() else (-level).toShort() }
    private fun silence(ms: Int, level: Int = 30) = ShortArray(ms * 16) { if (it % 2 == 0) level.toShort() else (-level).toShort() }

    @Test
    fun cutsWhenSilenceHolds() {
        val v = VadSegmenter()
        val out = ArrayList<VadSegmenter.Segment>()
        out += v.feed(speech(1200))
        assertEquals("still speaking, no cut", 0, out.size)
        out += v.feed(silence(600))
        assertEquals(1, out.size)
        assertEquals("silence", out[0].reason)
        assertEquals(1200 * 16, out[0].pcm.size)
    }

    @Test
    fun cutsAtCeilingWithoutAPause() {
        val v = VadSegmenter()
        val out = ArrayList<VadSegmenter.Segment>()
        repeat(4) { out += v.feed(speech(1200)) }
        assertEquals(1, out.size)
        assertEquals("ceiling", out[0].reason)
        assertEquals(4000 * 16, out[0].pcm.size)
    }

    @Test
    fun ignoresShortBlips() {
        val v = VadSegmenter()
        val out = v.feed(speech(200)) + v.feed(silence(600))
        assertTrue("a 200ms cough must not trigger a decode", out.isEmpty())
    }

    @Test
    fun dropsPureSilence() {
        val v = VadSegmenter()
        assertTrue(v.feed(silence(3000)).isEmpty())
    }

    @Test
    fun twoSentencesGiveTwoSegments() {
        val v = VadSegmenter()
        val out = ArrayList<VadSegmenter.Segment>()
        out += v.feed(speech(900))
        out += v.feed(silence(500))
        out += v.feed(speech(1100))
        out += v.feed(silence(500))
        assertEquals(2, out.size)
        assertEquals(900 * 16, out[0].pcm.size)
        assertEquals(1100 * 16, out[1].pcm.size)
        assertTrue(out.all { it.reason == "silence" })
    }
}
