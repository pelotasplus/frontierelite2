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

    @Test fun everyWalkIsRead() {
        val walks = mapOf("desk" to 2928, "desk-radio" to 716, "shop" to 1430, "counters" to 747, "counters-radio" to 576, "yard" to 2474, "cargo" to 239, "rows" to 69)
        for ((set, many) in walks) {
            val kept = Reference.calls(set, "step4")
            assertEquals(many, kept.cases.size, set)
            assertTrue(kept.cases.all { it.after.over(kept.before(it)).size == SNAPSHOT }, set)
        }
    }

    @Test fun everyCareerIsRead() {
        val careers = CAREERS.flatMap { Reference.courses("career$it", "step4") }
        assertEquals(136, careers.size)
        assertEquals(1741, careers.sumOf { it.size })
        assertEquals(1741, careers.sumOf { course -> course.passes.count() + if (course.end != null) 1 else 0 })
        assertEquals(100, (1..5).sumOf { n -> Reference.courses("ownsave$n", "step4").sumOf { it.size } })
    }

    @Test fun everyShotAndFightIsRead() {
        val sets = mapOf("guns" to 1800, "missiles" to 1800, "duels" to 1800, "edges" to 1327, "orders" to 1800, "police" to 2700, "margins" to 793)
        for ((set, many) in sets) {
            val kept = Reference.calls(set, "step5")
            assertEquals(many, kept.cases.size, set)
            assertTrue(kept.cases.all { it.after.over(kept.before(it)).size == SNAPSHOT }, set)
        }
        fun passes(names: List<String>) = names.flatMap { Reference.courses(it, "step5") }.map { it.passes.count() + if (it.end != null) 1 else 0 }
        assertEquals(55 to 1606, passes((1..19).map { "fight$it" }).let { it.size to it.sum() })
        assertEquals(8 to 155, passes(listOf(14, 16, 19, 20).map { "career$it" }).let { it.size to it.sum() })
        assertEquals(9, Reference.head("journeys", "step5").list("cases").size)
    }

    @Test fun everyLastCareerIsRead() {
        val sets = mapOf("contracts" to 2417, "mining" to 1661, "margins" to 213, "desk" to 1390, "counters" to 753, "shop" to 92)
        for ((set, many) in sets) {
            val kept = Reference.calls(set, "step6")
            assertEquals(many, kept.cases.size, set)
            assertTrue(kept.cases.all { it.after.over(kept.before(it)).size == SNAPSHOT }, set)
        }
        val careers = LAST_CAREERS.flatMap { Reference.courses("career$it", "step6") }.map { it.passes.count() + if (it.end != null) 1 else 0 }
        assertEquals(40 to 978, careers.size to careers.sum())
        assertEquals(3, Reference.head("livings", "step6").list("cases").size)
    }

    @Test fun everyPageAndFileIsRead() {
        val sets = mapOf("status" to 135, "status-live" to 28, "status-said" to 24, "models" to 66, "talk" to 432, "odd" to 51, "prison" to 6, "radio" to 210,
            "deskpages" to 278, "deskpages-live" to 27, "filepages" to 132, "filepages-live" to 26, "disk" to 1600, "saves" to 15, "keytable" to 47)
        for ((set, many) in sets) assertEquals(many, Reference.cases(set, "step4").size, set)
    }

    @Test fun everySoundIsRead() {
        val sets = mapOf("speaker" to 410, "adlib" to 504, "asked" to 1986, "clicks" to 12, "played" to 8, "chip" to 44, "heard" to 251)
        for ((set, many) in sets) assertEquals(many, Reference.stream(set, "step7").count(), set)
    }

    @Test fun everyPictureIsRead() {
        for ((set, many) in pictures) assertEquals(many, Reference.cases(set, "step3").size, set)
    }
}

/** The careers that have scenes without fights, contracts and crew. */
val CAREERS = (1..28) - setOf(2, 5, 13, 15, 16, 17, 18)

/** Those with scenes about contracts, passengers, crew and machines. */
val LAST_CAREERS = listOf(1, 2, 3, 4, 5, 6, 8, 13, 15, 17, 18)
