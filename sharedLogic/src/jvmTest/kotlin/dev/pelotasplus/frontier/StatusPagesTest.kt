package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.screens.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pages about ourselves, against whole pictures and calls of the original. */
class StatusPagesTest {
    private fun status(sheets: Sheets): String? {
        val page = StatusPages(sheets.side, sheets.rules.status, sheets.rules.reach, sheets.rules.machines, ShipPicture(sheets.side))
        page.isFresh = !sheets.isGoingOn
        page.isMessageNewer = sheets.at == "said"
        if (!sheets.isGoingOn && sheets.state.status.page != StatusBook.CONTRACTS) assertEquals(if (sheets.ships == 2) 2 else 1, sheets.ships)
        page.ships = maxOf(sheets.ships, 1)
        page.draw(sheets.on, sheets.leftovers)
        return sheets.wrong(page)
    }

    @Test fun everyStatusPage() = Sheets.check("status", 135, ::status)
    @Test fun everyStatusPageOfAFlight() = Sheets.check("status-live", 28, ::status)
    @Test fun everyStatusPageWithAMessage() = Sheets.check("status-said", 24, ::status)
    @Test fun everyOwnShip() = Sheets.check("models", 66, ::status)

    /** A key on one of the pages. */
    @Test fun everyRow() {
        val performer = Performer()
        val set = Reference.calls("rows", "step4")
        assertEquals(69, set.cases.size)
        val wrong = performer.wrong(set)
        assertTrue(wrong.isEmpty(), "${wrong.size}\n" + wrong.take(8).joinToString("\n"))
        assertTrue(performer.heldBack.isEmpty())
    }

    /** F3 again: only pages that have something to show; closed and opened, the page that was seen last. */
    @Test fun theKeyTurnsThePages() {
        val state = Performer().also { it.state.load(Reference.calls("rows", "step4").bases[0]) }
        val book = state.rules.status
        val words = state.state.status
        words.isOpen = false
        words.next = 0
        state.state.cockpit.hands = 0
        words.clients = 0
        state.state.contracts.count = 0
        state.state.hold.used = 1
        state.rules.machines.count = 0
        val seen = List(4) { book.open(); words.page }
        assertEquals(listOf(StatusBook.THE_SHIP, StatusBook.OURSELVES, StatusBook.THE_HOLD, StatusBook.THE_SHIP), seen)
        assertTrue(words.isOpen)
        state.rules.turner.to(3)
        assertFalse(words.isOpen)
        book.open()
        assertEquals(StatusBook.THE_SHIP, words.page)
        state.state.hold.used = 0
        assertEquals(listOf(StatusBook.OURSELVES, StatusBook.THE_SHIP), List(2) { book.open(); words.page })
    }
}
