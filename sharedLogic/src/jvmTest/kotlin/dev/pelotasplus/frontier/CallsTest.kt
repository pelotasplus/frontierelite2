package dev.pelotasplus.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Single calls of the original's routines: the state it had, and what it left. */
class CallsTest {
    private val performer = Performer()

    private fun check(set: Calls, calls: List<Call>, count: Int, held: Int = 0) {
        assertEquals(count, calls.size)
        val wrong = performer.wrong(set, calls)
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${calls.size}\n" + wrong.take(8).joinToString("\n"))
        assertEquals(held, performer.heldBack.size, "calls that want something of a later task")
    }

    @Test fun everyLaw() {
        val laws = Reference.calls("laws")
        val met = laws.cases.groupingBy { it.call }.eachCount()
        assertEquals(15, met.size)
        assertTrue(met.values.all { it >= 140 }, "$met")
        check(laws, laws.cases, 2400)
    }

    @Test fun everyTouch() = Reference.calls("hits").let { set -> check(set, set.cases.filter { it.call == "touch" }, 1211) }

    @Test fun everyRay() = Reference.calls("hits").let { set -> check(set, set.cases.filter { it.call == "ray" }, 939) }

    @Test fun everyThought() = Reference.calls("steer").let { set -> check(set, set.cases.filter { it.call == "think" }, 1435, held = 84) }

    @Test fun everyMove() = Reference.calls("steer").let { set -> check(set, set.cases.filter { it.call == "steered" }, 943) }

    @Test fun everyRange() = Reference.calls("jumps").let { set -> check(set, set.cases.filter { it.call == "measure" }, 268) }
}
