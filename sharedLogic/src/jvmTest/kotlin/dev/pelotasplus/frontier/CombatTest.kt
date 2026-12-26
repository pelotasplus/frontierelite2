package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Loose
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Shots, missiles and the end of our ship, as single calls of the original's routines and in small scenes of our own. */
class CombatTest {
    private val performer = Performer()
    private val state = performer.state

    private fun check(set: String, call: String, count: Int, held: Int = 0) {
        val kept = Reference.calls(set, "step5")
        val calls = kept.cases.filter { it.call == call }
        assertEquals(count, calls.size)
        val before = performer.heldBack.size
        val wrong = performer.wrong(kept, calls)
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${calls.size}\n" + wrong.take(8).joinToString("\n"))
        assertEquals(held, performer.heldBack.size - before, "calls that want something of a later task: ${performer.wanted}")
    }

    @Test fun everyShot() = check("guns", "fire", 1800)

    @Test fun everyTrigger() {
        check("orders", "shoot", 156)
        check("edges", "shoot", 185)
    }

    /** The place is written one byte before thing 0, and that is then hit: the original's answer, and no end of the game. */
    @Test fun oreWithoutRoom() {
        val kept = Reference.calls("guns", "step5")
        state.load(kept.bases[0])
        for (thing in state.things) if (thing.flag == 0) thing.flag = 1
        for (thing in state.things) thing.flag = thing.flag and State.PASSING.inv() or 1
        val rock = state.things[0x30]
        rock.kind = 0x7C
        val before = state.things.drop(1).map { it.bytes.copyOf() }
        val last = performer.rules.guns.mine(state.ship, rock, longArrayOf(1, -2, 1L shl 40))
        assertEquals(0, last.flag)
        assertContentEquals(longArrayOf(1, -2, 1L shl 40), state.things[0].places(0x2B))
        for ((n, bytes) in before.withIndex()) assertContentEquals(bytes, state.things[n + 1].bytes)
        assertTrue(state.things.none { it.model == Loose.CARGO && it.places(0x2C)[0] == 1L })
    }
}
