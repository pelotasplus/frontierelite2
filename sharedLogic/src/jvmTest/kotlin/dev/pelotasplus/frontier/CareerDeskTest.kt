package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Whole visits to a port with passengers, crew, missing persons and contracts, choice by choice, as the game's own code had them. */
class CareerDeskTest {
    private val performer = Performer()

    /** [held]: so many wait for the talks of the next task. */
    private fun check(name: String, count: Int, held: Int) {
        val set = Reference.calls(name, "step6")
        assertEquals(count, set.cases.size)
        var waiting = 0
        val wrong = set.cases.flatMap { call ->
            performer.wrong(set, listOf(call)).also { if (performer.chosen.any { text -> text in LATER }) waiting++ }.filter { performer.chosen.none { text -> text in LATER } }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} of $count\n" + wrong.take(8).joinToString("\n"))
        assertEquals(held, waiting)
    }

    @Test fun everyWalkAtTheDesk() = check("desk", 1390, 313)
    @Test fun everyWalkInTheShop() = check("shop", 92, 20)
    @Test fun everyWalkAtTheCounters() = check("counters", 753, 376)

    /** The page of the crew is painted anew in the pass in which somebody goes. */
    @Test fun aHandIsSeenNoMore() {
        val player = Player(2).alone()
        assertEquals(Doing.IN_BERTH, player.doing)
        player.state.cockpit.hands = 0
        player.screen.game.rules.crew.hire(77, 100)
        while (player.state.status.page != StatusBook.THE_CREW || !player.state.status.isOpen) player.press(Key.F3)
        player.go(3)
        fun row(n: Int) = (0..7).flatMap { y -> (0..150).map { x -> player.view()[320 * (0x23 + 10 * n + y) + x] } }
        fun isSeen() = row(0) != row(5)
        assertTrue(isSeen())
        player.press(0x80)
        assertEquals(0, player.state.cockpit.hands)
        assertFalse(isSeen())
    }

    private companion object {
        val LATER = (0x981E..0x9821) + (0x9826..0x9827) + (0x9853..0x9867)
    }
}
