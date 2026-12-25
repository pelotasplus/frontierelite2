package dev.pelotasplus.frontier.numbers

import kotlin.test.Test
import kotlin.test.assertEquals

class DiceTest {
    @Test fun belowNothingIsNothing() = assertEquals(0, Dice().below(0))

    @Test fun oneThrowByHand() {
        val dice = Dice(1, 0)
        assertEquals(0x2000, dice.raw())
        assertEquals(0x2000, dice.b)
    }

    @Test fun anEventAndMidnightInTheirOrder() {
        val clock = Clock(7, -1)
        assertEquals(listOf(0x15, 0x10, 0x0F), clock.advance(5, Moment(8, 2)))
        assertEquals(8 to 2, clock.day to clock.fraction)
    }

    @Test fun ticksGatherTheRate() = assertEquals(3 * 0x3E2, stepOf(3, 0x3E2))
}
