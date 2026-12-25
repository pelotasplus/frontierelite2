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
        assertEquals(held, performer.heldBack.size, "calls that want something of a later task: ${performer.wanted}")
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

    @Test fun everyThought() = Reference.calls("steer").let { set -> check(set, set.cases.filter { it.call == "think" }, 1435) }

    @Test fun everyMove() = Reference.calls("steer").let { set -> check(set, set.cases.filter { it.call == "steered" }, 943) }

    @Test fun everyRange() = Reference.calls("jumps").let { set -> check(set, set.cases.filter { it.call == "measure" }, 268) }

    private fun of(name: String, call: String, count: Int, held: Int = 0) = Reference.calls(name).let { set -> check(set, set.cases.filter { it.call == call }, count, held) }

    @Test fun everyFight() = Reference.calls("fights").let { set -> check(set, set.cases, 2198) }

    @Test fun everyHit() = of("damage", "hit", 1726)

    @Test fun everyHurt() = of("hits", "hurt", 237)

    @Test fun everyPassOfOurs() = of("passes", "pass", 1278)

    @Test fun everySlowPass() = of("passes", "slowly", 305)

    @Test fun everyStage() = of("passes", "stage", 283)

    @Test fun everyOrder() = of("passes", "order", 268)

    @Test fun everyStart() = of("passes", "may_start", 260)

    @Test fun everyEnd() = Reference.calls("ends").let { set -> check(set, set.cases, 337) }

    @Test fun everyAskedDock() = Reference.calls("asked").let { set -> check(set, set.cases, 128) }

    @Test fun everyMarket() = Reference.calls("market").let { set -> check(set, set.cases, 1350) }

    @Test fun everyAdvert() = Reference.calls("board").let { set -> check(set, set.cases, 3600) }

    @Test fun everyJump() = of("jumps", "start", 1580)

    @Test fun everyArrival() = of("jumps", "arrive", 297)

    @Test fun everyTraffic() = of("jumps", "ordinary", 255)
}
