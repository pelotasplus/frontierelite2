package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.game.NewGame
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.State
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewGameTest {
    private val set = Reference.head("newgame", "step3")
    private val cases = set.list("cases").map { Case(it.obj) }
    private val skip = ranges(set.list("skip"))

    @Test fun everyNewGame() {
        assertEquals(3, cases.size)
        for (case in cases) {
            val rules = Rules(State.of(Original.program), Recorded.scenery)
            rules.state.load(case.bytes("before"))
            rules.jumps.leftovers = case.bytes("list")
            NewGame(rules).start(case.int("choice"))
            rules.messages.put()
            val found = Performer.differences(rules.state.snapshot(), case.bytes("after"), skip + ranges(case.list("left")))
            assertTrue(found.isEmpty(), "${case.name}: ${found.size}: ${found.take(40)}")
            // Only the upper half of the pointer is among what is compared; the first steering starts from where it is.
            assertContentEquals(intArrayOf(0, 0x200), rules.state.cockpit.pointer)
        }
    }

    /**
     * In the app nothing was in the memory before but the files. What else the original has there is where it keeps its modules,
     * pictures and lists, its timer, the light of the opening and the ending of saved games.
     */
    @Test fun aNewGameFromTheFilesAlone() {
        val ofThePc = listOf(
            0x380..0x395, 0x1F79..0x1FB0, 0x1FE1..0x2004, 0x56F7..0x5708, 0x57BD..0x5BDA, 0x5BF9..0x5BF9, 0x8911..0x8923, 0x8931..0x8933,
            0x892A..0x892A, 0x8975..0x8975, 0x89C9..0x89F7, 0x8A0E..0x8A11,
        )
        for (case in cases) {
            val rules = Rules(State.of(Original.program), Recorded.scenery)
            NewGame(rules).apply { first() }.start(case.int("choice"))
            val found = Performer.differences(rules.state.snapshot(), case.bytes("after"), skip + ranges(case.list("left")) + ofThePc)
            assertTrue(found.isEmpty(), "${case.name}: ${found.size}: ${found.joinToString()}")
        }
    }
}
