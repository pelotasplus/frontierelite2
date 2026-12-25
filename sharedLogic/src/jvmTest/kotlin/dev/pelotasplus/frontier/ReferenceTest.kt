package dev.pelotasplus.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SNAPSHOT = 50_360

class ReferenceTest {
    private val calls = mapOf("laws" to 2400, "hits" to 2387, "steer" to 2378, "passes" to 2394, "jumps" to 2400, "damage" to 1726, "ends" to 337,
        "asked" to 128, "market" to 1350, "board" to 3600)
    private val pictures = mapOf("cockpit" to 219, "panels" to 20, "scanner" to 34, "starmap" to 110, "galaxymap" to 62, "systemmap" to 237, "orbits" to 47,
        "orbits-live" to 30, "orbits-views" to 20, "mapkeys" to 4800, "keys" to 3093, "keytable" to 90, "newgame" to 3)

    @Test fun everyCallIsRead() {
        for ((set, many) in calls) {
            val kept = Reference.calls(set)
            assertEquals(many, kept.cases.size, set)
            assertTrue(kept.bases.all { it.size == SNAPSHOT }, set)
            assertTrue(kept.cases.all { it.after.over(kept.before(it)).size == SNAPSHOT }, set)
        }
    }

    @Test fun everyFlightIsRead() {
        fun passes(names: List<String>) = names.flatMap { Reference.courses(it) }.sumOf { course ->
            course.passes.count { it.moved.size == SNAPSHOT && it.drawn.size == SNAPSHOT && it.next.size == SNAPSHOT }
        }
        assertEquals(1310, passes((1..15).map { "fly$it" }))
        assertEquals(396, passes((1..6).map { "jump$it" }))
        assertEquals(16, (1..6).sumOf { Reference.courses("jump$it").size })
    }

    @Test fun everyPictureIsRead() {
        for ((set, many) in pictures) assertEquals(many, Reference.cases(set, "step3").size, set)
    }
}
