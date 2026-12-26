package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Passengers, parcels, contracts, the crew and the ranks: as single calls of the original's routines. */
class CareerCallsTest {
    private val performer = Performer()

    private fun check(set: String, call: String, count: Int) {
        val kept = Reference.calls(set, "step6")
        val calls = kept.cases.filter { it.call == call }
        assertEquals(count, calls.size)
        val wrong = performer.wrong(kept, calls)
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${calls.size}\n" + wrong.take(8).joinToString("\n"))
    }

    @Test fun everyPromotion() = check("contracts", "promote", 255)
    @Test fun everySettlement() = check("contracts", "settle", 863)
    @Test fun everyEvent() = check("contracts", "contract_event", 605)
    @Test fun everyProfile() = check("contracts", "profile", 141)
    @Test fun everyClientTaken() = check("contracts", "taken", 117)
    @Test fun everyHandSentAway() = check("contracts", "dismiss", 76)
    @Test fun everyPhotograph() = check("contracts", "photograph", 116)

    @Test fun everyBase() {
        check("contracts", "leaves_base", 244)
        check("margins", "leaves_base", 115)
    }

    @Test fun everyMachine() {
        check("mining", "set_down", 655)
        check("mining", "mining_event", 313)
        check("mining", "mining_moves", 264)
        check("mining", "load", 244)
        check("mining", "aim_at", 99)
        check("mining", "mining_lost", 86)
    }

    @Test fun everyRow() = check("margins", "row", 98)

    /** Key d, el2m03:4159: the machine beside us comes first, then the one on board, then the camera. */
    @Test fun whatDFinds() {
        val state = performer.state
        val kept = Reference.calls("mining", "step6")
        fun does(isNear: Boolean, aboard: Int, now: Int, isFitted: Boolean = true): List<Int> {
            state.load(kept.before(kept.cases.first { it.call == "set_down" && (it.told["said"] as List<*>).isNotEmpty() }))
            state.said.clear()
            state.notes.isMachineNear = isNear
            state.notes.machinesAboard = aboard
            state.world.state = now
            state.ship.fitted = if (isFitted) 4 else 0
            performer.rules.mining.beside(state.things[0])
            assertTrue(performer.rules.orders.take('d'.code))
            return state.said.map { it.text }
        }
        // There is nothing in that slot, so the hopper gives nothing; and it takes no picture.
        assertEquals(emptyList(), does(true, 1, Doing.LANDED))
        assertEquals(listOf(0xA20C, 0xA211), does(false, 1, Doing.LANDED))
        assertEquals(listOf(0x8633), does(false, 0, Doing.LANDED))
        assertEquals(listOf(0x8633), does(false, 1, Doing.BY_HAND))
        assertEquals(emptyList(), does(false, 1, Doing.BY_HAND, isFitted = false))
    }

    @Test fun ranksBeginAtFourthPowers() {
        for (n in 1..12) {
            assertEquals(n, performer.rules.ranks.rank(n * n * n * n))
            assertEquals(n - 1, performer.rules.ranks.rank(n * n * n * n - 1))
        }
    }
}
