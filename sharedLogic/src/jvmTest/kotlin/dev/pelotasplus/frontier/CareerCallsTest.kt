package dev.pelotasplus.frontier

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

    @Test fun ranksBeginAtFourthPowers() {
        for (n in 1..12) {
            assertEquals(n, performer.rules.ranks.rank(n * n * n * n))
            assertEquals(n - 1, performer.rules.ranks.rank(n * n * n * n - 1))
        }
    }
}
