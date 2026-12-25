package dev.pelotasplus.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The market and the shipyard call by call, and what the player does with the cargo in space. */
class YardTest {
    private val performer = Performer()

    private fun check(calls: List<Call>, set: Calls, count: Int) {
        assertEquals(count, calls.size)
        val wrong = performer.wrong(set, calls)
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${calls.size}\n" + wrong.take(8).joinToString("\n"))
        assertEquals(0, performer.heldBack.size, "${performer.wanted}")
    }

    @Test fun everyYardCall() = Reference.calls("yard", "step4").let { set ->
        val met = set.cases.groupingBy { it.call }.eachCount()
        assertEquals(setOf("trade", "fit", "remove", "repairs", "repair", "service", "worth", "ships", "exchange"), met.keys)
        check(set.cases, set, 2474)
    }

    @Test fun everyJettison() = Reference.calls("cargo", "step4").let { set -> check(set.cases.filter { it.call == "jettison" }, set, 125) }

    @Test fun everyRefuel() = Reference.calls("cargo", "step4").let { set -> check(set.cases.filter { it.call == "refuel" }, set, 114) }
}
