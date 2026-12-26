package dev.pelotasplus.frontier.audio

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeeperTest {
    private fun Beeper.play(divider: Int) {
        write(0x43, 0xB6)
        write(0x42, divider and 0xFF)
        write(0x42, divider shr 8)
    }

    private fun on(divider: Int) = Beeper().apply {
        play(divider)
        write(0x61, 3)
    }

    /** How often a second it swings. */
    private fun Beeper.pitch(seconds: Int): Double {
        var last = next()
        var rises = 0
        repeat(seconds * Opl2.RATE) {
            val now = next()
            if (last <= 0 && now > 0) rises++
            last = now
        }
        return rises.toDouble() / seconds
    }

    @Test fun theDividerIsThePitch() {
        for (divider in intArrayOf(100, 1000, 2711, 9999, 0)) {
            val wanted = 1193182.0 / if (divider == 0) 65536 else divider
            val found = on(divider).pitch(2)
            assertTrue(abs(found - wanted) <= maxOf(wanted / 1000, 0.5), "$divider: $found, not $wanted")
        }
    }

    @Test fun bothBitsOpenTheGate() {
        for (value in intArrayOf(0, 1, 2)) {
            val beeper = Beeper().apply { play(1000); write(0x61, value) }
            assertTrue((0..999).all { beeper.next() == 0 }, "$value")
        }
        assertTrue((0..999).any { on(1000).run { next() != 0 } })
    }

    /** Nothing stands at a level where no note is, and a divider that is no wave at all does not hang. */
    @Test fun silenceIsNothing() {
        val beeper = on(1000)
        repeat(500) { beeper.next() }
        beeper.write(0x61, 0)
        assertEquals(0, beeper.next())
        on(1).run { repeat(100) { next() } }
    }

    /** Half of a divider is no divider. */
    @Test fun halfADivider() {
        val beeper = on(1000)
        beeper.write(0x42, 0)
        assertTrue(abs(beeper.pitch(1) - 1193.182) < 2)
    }
}
