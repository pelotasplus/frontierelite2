package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Whole visits to a port with passengers, crew, missing persons and contracts, choice by choice, as the game's own code had them. */
class CareerDeskTest {
    private val performer = Performer()

    private fun check(name: String, count: Int) {
        val set = Reference.calls(name, "step6")
        assertEquals(count, set.cases.size)
        val wrong = performer.wrong(set)
        assertTrue(wrong.isEmpty(), "${wrong.size} of $count\n" + wrong.take(8).joinToString("\n"))
    }

    @Test fun everyWalkAtTheDesk() = check("desk", 1390)
    @Test fun everyWalkInTheShop() = check("shop", 92)
    @Test fun everyWalkAtTheCounters() = check("counters", 753)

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

    // ------------------------------------------------------------ contracts

    private val state = performer.state
    private val rules = performer.rules
    private val desk = rules.desk
    private val replies get() = state.said.filter { it.isBelow }.map { said -> said.values.e?.number?.takeIf { it in 0x9800..0x9AFF } ?: said.text }.also { state.said.clear() }

    /** In a port, with one offer of the forces: a [deed] at a base of YZ Canis Minoris. */
    private fun offered(deed: Int) {
        Reference.calls("desk", "step6").let { set -> state.load(set.before(set.cases.first { it.args[0] == false })) }
        state.world.stageLeft = -1
        state.contracts.count = 0
        val list = Fields(state.world.data).longs(0x43A7, 12)
        intArrayOf(deed, YZ_CANIS_MINORIS, state.world.day + 20, 700, A_FACTORY, 1234, 0).forEachIndexed { n, value -> list[n] = value }
        desk.open()
        desk.rows.clear()
        desk.rows.add(FEDERAL)
        desk.choose(0)
        desk.choose(0)
        state.said.clear()
    }

    private fun say(text: Int) = desk.choose(desk.rows.all.indexOfFirst { it.text == text }.also { assertTrue(it >= 0, text.toString(16)) })

    @Test fun theSeventhContract() {
        offered(A_PICTURE)
        state.contracts.count = 6
        say(I_DO_IT)
        assertEquals(listOf(0x99B4), replies)
        assertEquals(6, state.contracts.count)
        assertEquals(1, rules.offers.all.size)
    }

    @Test fun aCameraThatWasBroken() {
        offered(A_PICTURE)
        val ship = state.ourShip!!
        ship.fitted = 0
        ship.broken = 4 or 1
        val money = state.career.money
        say(I_DO_IT)
        assertEquals(listOf(0x99B3), replies)
        assertEquals(listOf(4, 1, money), listOf(ship.fitted, ship.broken, state.career.money))
        assertEquals(1, state.contracts.count)
        assertTrue(rules.offers.all.isEmpty())
        val contract = state.contracts[0]
        assertEquals(listOf(YZ_CANIS_MINORIS, state.world.day + 20, 700), listOf(contract.i32(2), contract.i32(0x0A), contract.u16(0x10)))
        assertTrue(contract.text(Contracts.PLACE).isNotEmpty())
    }

    private fun pylons() = state.flightWord(state.ourShip!!.model, 0x12)

    @Test fun aBombWithoutAPylon() {
        offered(A_BOMB)
        val ship = state.ourShip!!
        state.hold.room = 50
        state.hold.used = 10
        repeat(pylons()) { ship.put8(PYLONS + it, 0x81) }
        say(I_DO_IT)
        assertEquals(listOf(0x98E1), replies)
        assertEquals(0 to 50, state.contracts.count to state.hold.room)
        assertTrue(pylons() > 1)
        ship.put8(PYLONS, 0)
        say(I_DO_IT)
        assertEquals(1 to 49, state.contracts.count to state.hold.room)
        assertEquals(0x85, ship.u8(PYLONS))
    }

    @Test fun aBombWithoutRoom() {
        offered(A_BOMB)
        state.ourShip!!.put8(PYLONS, 0)
        state.hold.room = 10
        state.hold.used = 10
        say(I_DO_IT)
        assertEquals(listOf(0x98E1), replies)
        assertEquals(0 to 10, state.contracts.count to state.hold.room)
    }

    /** At midnight it was taken from the list; who talks about it already can still agree, and nothing else goes. */
    @Test fun theOfferIsGone() {
        offered(A_PICTURE)
        val list = Fields(state.world.data).longs(0x43A7, 12)
        list[2] = list[2] + 1
        say(I_DO_IT)
        assertEquals(1, state.contracts.count)
        assertEquals(1, rules.offers.all.size)
    }

    /** What was saved in the middle of a talk: what was found elsewhere is not in the save. */
    @Test fun aContractAfterLoading() {
        offered(A_PICTURE)
        // The page of the files takes the place of the desk before anything can be saved.
        rules.view()
        val save = state.toSave()
        val later = Performer()
        later.state.take(save)
        val rows = later.rules.desk.rows.all
        for ((n, row) in rows.withIndex()) if (row.text != 0x985F) later.rules.desk.choose(n)
        for (said in later.state.said) later.state.texts.expand(said.text, said.values)
        assertEquals(0, later.state.contracts.count)
        later.state.world.state = Doing.IN_BERTH
        later.rules.goOn()
        assertFalse(later.rules.desk.isOpen)
        assertFalse(later.rules.desk.call())
        assertEquals(Desk.SERVICES, later.state.desk.page)
    }

    /** ORIGINAL BUG: to talk about a killing in the system of Edexphi stops the original for ever. */
    @Test(timeout = 20_000) fun anEndlessSystem() {
        offered(A_PICTURE)
        state.career.score = 0x100000
        desk.rows.clear()
        desk.rows.add(0x981E, EDEXPHI, 0x999D, 10, 20, 7)
        desk.choose(0)
        assertEquals(Desk.ANSWERS, state.desk.page)
        assertTrue(desk.rows.count > 0)
    }

    private companion object {
        const val YZ_CANIS_MINORIS = 0xA925C682.toInt()
        const val EDEXPHI = 0xAA05C586.toInt()
        const val A_FACTORY = 0x994F
        const val FEDERAL = 0x9826
        const val A_PICTURE = 0x9854
        const val A_BOMB = 0x9855
        const val I_DO_IT = 0x9857
        const val PYLONS = 0xAC
    }
}
