package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.State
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

    /** The recordings have only the numbers of the texts. That the values are right is seen by what happened. */
    @Test fun aMessageTellsWhatHappened() {
        val names = mapOf(0x10 to 0x987B, 0x12 to 0x987C, 0x13 to 0x987F, 0x14 to 0x9885, 0x15 to 0x9880, 0x16 to 0x987E, 0x1C to 0x988B, 0x1F to 0x988F, 0x00 to 0x987A)
        val before = State.of(Original.program)
        val now = performer.state
        val met = HashMap<Int, Int>()
        performer.hears = { said, snapshot ->
            before.load(snapshot)
            val ship = now.world.ship
            val (a, b, c) = said.values.let { listOf(it.a, it.b, it.c) }
            val isKnown = when (said.text) {
                // A tonne of rubbish becomes one of rubbish.
                0x98B1 -> (a!! - 0x8E00).let { good -> if (good != 30) assertEquals(before.hold.goods[good] - 1, now.hold.goods[good]); good != 30 }
                0x98B2, 0x98B6 -> {
                    val bit = (before.things[ship].i32(0x9E) xor now.things[ship].i32(0x9E)).countTrailingZeroBits()
                    names[bit]?.let { assertEquals(it, a) } != null
                }
                0x98B4 -> { assertEquals(0, now.things[ship].u16(0x92 + 2 * (a!! - 0x9997))); true }
                0x98A3 -> {
                    assertEquals(now.world.pad + 1, b)
                    val station = now.things.single { it.name.contentEquals(said.sender) && it.i32(0x76).rotateLeft(16) == c }
                    assertEquals(ship, station.u8(0xA6 + now.world.pad))
                    true
                }
                0x8635 -> { assertEquals(before.career.money + 10 * (c!! and 0xFFFF), now.career.money); true }
                else -> false
            }
            if (isKnown) met.merge(said.text, 1, Int::plus)
        }
        for (set in listOf("damage", "passes", "asked")) Reference.calls(set).let { performer.wrong(it) }
        performer.hears = { _, _ -> }
        assertEquals(setOf(0x98B1, 0x98B2, 0x98B4, 0x98B6, 0x98A3, 0x8635), met.keys)
    }
}
