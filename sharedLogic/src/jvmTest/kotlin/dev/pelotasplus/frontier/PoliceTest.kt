package dev.pelotasplus.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the police note, whom they send, and what a port wants for a landing and a night: as single calls of the original's routines. */
class PoliceTest {
    private val performer = Performer()

    private fun check(set: String, call: String, count: Int) {
        val kept = Reference.calls(set, "step5")
        val calls = kept.cases.filter { it.call == call }
        assertEquals(count, calls.size)
        val wrong = performer.wrong(kept, calls)
        assertTrue(wrong.isEmpty(), "${wrong.size} of ${calls.size}\n" + wrong.take(8).joinToString("\n"))
    }

    @Test fun everyOffence() {
        check("orders", "offence", 326)
        check("edges", "offence", 76)
        check("margins", "offence", 278)
    }

    @Test fun everyPatrol() {
        check("police", "police_start", 1037)
        check("margins", "police_start", 110)
        check("police", "police_count", 360)
    }

    @Test fun everyVisit() {
        check("police", "docked", 337)
        check("police", "night", 331)
        check("police", "searched", 297)
        check("police", "to_launch", 338)
    }

    @Test fun everyShipOfAKind() {
        check("margins", "made", 254)
        check("margins", "traffic_event", 151)
    }

    /** The places of the file, for each kind of port; a base for two ships has others than one for four. */
    @Test fun everyStartingPlace() {
        val state = performer.state
        val port = state.things[9]
        port.bytes.fill(0)
        fun places(traits: Int, last: Int): List<List<Int>> {
            port.put8(0x118, traits)
            port.put16(0xA4, last)
            port.put16s(0, intArrayOf(0x4000, 0, 0, 0, 0x4000, 0, 0, 0, 0x4000))
            // Half a unit along each axis, twice, and 10 bits less: 512 for one.
            return (0..3).map { performer.rules.berths.startingPlace(port, it).toList() }
        }
        fun of(vararg place: Int) = place.map { it * 512 }
        assertEquals(listOf(of(-280, 30, 95), of(-220, 30, 95), of(-280, 60, 95), of(-220, 60, 95)), places(0x50, 1))
        assertEquals(of(810, 50, -1270), places(0x50, 3)[0])
        assertEquals(of(-970, 50, -1470), places(0x50, 5)[3])
        assertEquals(places(0x50, 5), places(0x50, 2))
        assertEquals(of(1740, 60, -1220), places(0x70, 0)[2])
        assertEquals(of(40, 9, -40), places(0x30, 0)[3])
        // ORIGINAL BUG: beside a station in space they do not turn with it.
        assertEquals(listOf(-25000, 0, 120000), places(0x10, 0)[0])
    }
}
