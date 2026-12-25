package dev.pelotasplus.frontier.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PaceTest {
    private val second = 1_000_000_000L

    private fun passes(vararg frames: Long): List<Boolean> = Pace().let { pace -> frames.map(pace::isDue) }

    @Test fun twentyFiveASecond() {
        for (rate in listOf(60, 50, 75, 90, 120, 144)) {
            val pace = Pace()
            val made = (0L..<10L * rate).count { pace.isDue(it * second / rate) }
            assertEquals(true, made in 249..251, "$made at $rate")
        }
    }

    /** A late pass is not made up for: the next one is a whole pass away. */
    @Test fun afterALongStopOnlyOne() {
        val stop = 600 * second
        assertEquals(listOf(true, true, false, true), passes(0, stop, stop + second / 60, stop + second / 25))
    }

    @Test fun aClockThatGoesBack() = assertEquals(listOf(true, true, false), passes(100 * second, 5, second / 60))
}
