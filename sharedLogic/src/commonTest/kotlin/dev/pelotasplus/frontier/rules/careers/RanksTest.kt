package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.Made
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The points with both forces at their ends, and who is told what; worked out by hand, on Wasm too. */
class RanksTest {
    private val state = Made.state()
    private val career = state.career
    private val ranks = Ranks(state)
    private val told get() = state.said.map { it.text to it.values.b }.also { state.said.clear() }

    @Test fun pointsStopAtBothEnds() {
        career.forFederation = 2
        assertTrue(ranks.promote(Ranks.FEDERATION, -5))
        assertEquals(0, career.forFederation)
        assertEquals(listOf<Pair<Int, Int?>>(0x9C37 to 0x9C4A), told)
        career.forFederation = 0xFFFE
        assertFalse(ranks.promote(Ranks.FEDERATION, 20))
        assertEquals(0xFFFF, career.forFederation)
        // Who comes to the very end is not told of a rank.
        career.forFederation = 20735
        assertFalse(ranks.promote(Ranks.FEDERATION, 0xFFFF))
        assertEquals(emptyList(), told)
    }

    @Test fun oneRankAtATimeIsTold() {
        assertTrue(ranks.promote(Ranks.EMPIRE, 81))
        assertEquals(3, ranks.rank(career.forEmpire))
        assertEquals(listOf<Pair<Int, Int?>>(0x9C36 to 0x9C57 + 1), told)
        assertTrue(ranks.promote(Ranks.EMPIRE, -81))
        assertEquals(listOf<Pair<Int, Int?>>(0x9C37 to 0x9C57 + 2), told)
        assertEquals(0, career.forFederation)
    }

    @Test fun aMedalIsToldOnce() {
        ranks.promote(Ranks.FEDERATION, 0, 3)
        ranks.promote(Ranks.FEDERATION, 0, 3)
        assertEquals(listOf<Pair<Int, Int?>>(0x9C6A to 0x9C6B + 3), told)
        assertEquals(1 shl 3, career.permits)
    }
}
