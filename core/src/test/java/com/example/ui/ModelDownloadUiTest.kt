package com.example.ui

import com.example.ui.screens.ModelDownloadUi
import com.example.ui.screens.ModelPhase
import org.junit.Assert.assertEquals
import org.junit.Test

/** النسبة والميجا لازم يطلعوا من نفس البايتات، وما يتناقضوش أبداً. */
class ModelDownloadUiTest {

    private val total = 338_914_903L

    private fun ui(done: Long) = ModelDownloadUi(ModelPhase.DOWNLOADING, done, total)

    @Test
    fun percentMatchesTheBytePair() {
        val cases = listOf(0.08, 0.37, 0.5, 0.62, 0.78, 0.995)
        for (f in cases) {
            val done = (total * f).toLong()
            val u = ui(done)
            val fromPair = Math.round(u.doneMb.toDouble() / u.totalMb.toDouble() * 100.0).toInt()
            assertEquals("done=$done percent=${u.percent} pair=${u.doneMb}/${u.totalMb}", u.percent, fromPair)
        }
    }

    @Test
    fun theThirtySevenCaseIsThirtySeven() {
        val u = ui((total * 0.37).toLong())
        assertEquals("125.4", u.doneMb)
        assertEquals("338.9", u.totalMb)
        assertEquals(37, u.percent)
    }

    @Test
    fun endsAreClamped() {
        assertEquals(0, ui(0L).percent)
        assertEquals(100, ui(total).percent)
        assertEquals(100, ui(total + 5_000_000L).percent)
    }
}
