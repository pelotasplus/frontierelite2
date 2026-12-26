package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.screens.Key

/** The pages of the desk, those about ourselves, the radio, the preferences and a list of 99 saved games; then a game that is loaded, and one that is saved. */
internal class Desks(program: Program, scenery: Scenery) : Played(program, scenery) {
    fun measure() {
        start(LAVE)
        // Something to mend, to pay and to sell.
        val record = Fields(state.ship.bytes)
        record.words(HULL, 1)[0] /= 2
        record.longs(FITTED, 2).let { it[1] = it[0] }
        state.law.fine = 700
        state.career.money = 1_000_000
        page("desk", Desk.SERVICES, Key.F4)
        page("bulletin board", Desk.ADVERTS, Key.F4, BOARD)
        page("stock market", Desk.MARKET, Key.F4, MARKET)
        page("shop", Desk.UPGRADES, Key.F4, YARD, '1'.code)
        page("repairs", Desk.REPAIRS, Key.F4, YARD, '2'.code)
        page("ships on sale", Desk.SHIPS, Key.F4, YARD, '3'.code)
        page("a ship on sale", Desk.A_SHIP, Key.F4, YARD, '3'.code, SECOND_WORD)
        page("police", Desk.ANSWERS, Key.F4, YARD, '4'.code)
        fill()
        for ((page, name) in PAGES) {
            press(Key.F1)
            state.status.next = page
            press(Key.F3)
            check(state.status.isOpen && state.status.page == page) { "$name is not open" }
            sixty(name)
        }
        files()
        state.law.fine = 0
        start(LAVE)
        press(Key.F4, LAUNCH)
        go(60)
        state.world.target = checkNotNull(state.world.station).slot
        press(Key.F4)
        check(state.desk.isRadioOn) { "no radio" }
        sixty("radio")
        check(state.desk.isRadioOn) { "the radio has ended" }
    }

    private fun page(name: String, page: Int, vararg keys: Int) {
        press(*keys)
        check(state.desk.isOpen && state.desk.page == page) { "$name is not open" }
        sixty(name)
        check(state.desk.isOpen && state.desk.page == page) { "$name has closed" }
    }

    /** As many of everything as the pages have room for. */
    private fun fill() {
        val data = Fields(state.world.data)
        for (n in 0..<state.hold.goods.size) state.hold.goods[n] = 1
        state.cockpit.hands = StatusBook.HANDS
        state.status.clients = CLIENTS
        val clients = data.longs(0x4C1D, 4 * CLIENTS)
        for (n in 0..<4 * CLIENTS) clients[n] = 0x1234_0000 * (n % 4) + n
        val hands = data.words(0x50E3, 3 * StatusBook.HANDS)
        for (n in 0..<3 * StatusBook.HANDS) hands[n] = 77 * n
        state.contracts.count = Contracts.MOST
        data.words(0x518F, 1)[0] = Machines.MOST
    }

    private fun files() {
        press(Key.F1)
        if (!state.time.isPaused) press(Key.ESCAPE)
        press(Key.ESCAPE)
        check(state.files.mode == Filing.PREFERENCES) { "no preferences" }
        sixty("preferences")
        press(TO_SAVE)
        report("saving", LongArray(FIFTEEN) { timed(ENTER) })
        val (name, save) = disk.files.entries.first()
        for (n in 1..99) disk.put(name.dropLast(2) + n.toString().padStart(2, '0'), save)
        press(TO_LOAD)
        check(disk.files.size >= 99 && state.files.mode == Filing.LOAD) { "no list" }
        sixty("a full list")
        report("loading", LongArray(FIFTEEN) {
            // It has stood still since the save.
            if (state.files.mode == 0) press(Key.ESCAPE)
            if (state.files.mode == 0) press(Key.ESCAPE)
            press(TO_LOAD)
            timed(FIRST_FILE).also { check(state.files.mode == 0) { "nothing was loaded" } }
        })
    }

    private companion object {
        const val HULL = 0xB8
        /** What is fitted, and what of it is broken. */
        const val FITTED = 0x9E
        const val YARD = '2'.code
        const val BOARD = '3'.code
        const val MARKET = '4'.code
        const val SECOND_WORD = 0x90
        const val TO_LOAD = 0xF7
        const val TO_SAVE = 0xF8
        const val ENTER = 0x0D
        /** Behind the drive and the way up. */
        const val FIRST_FILE = 0x82
        const val FIFTEEN = 15
        const val CLIENTS = 13
        val PAGES = mapOf(
            StatusBook.THE_SHIP to "about the ship", StatusBook.OURSELVES to "about ourselves", StatusBook.THE_CREW to "the crew", StatusBook.THE_HOLD to "the hold",
            StatusBook.CLIENTS to "passengers", StatusBook.CONTRACTS to "contracts", StatusBook.MACHINES to "machines",
        )
    }
}
