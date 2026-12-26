package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.trade.Boards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Talks with those who place an advertisement, where something is missing or asked for twice; worked out by hand, on Wasm too. */
class TalksTest {
    private val state = Made.state().also { state ->
        state.world.ship = 3
        state.ourShip = state.things[3]
        state.things[3].flag = 0x4F
        state.things[9].flag = 0x0F
        state.world.station = state.things[9]
        state.ports.count = 1
        state.ports.at(0).slot = 9
        state.world.state = Doing.BERTHED
        state.world.day = 1_170_000
        state.world.stageLeft = -1
        state.career.reputation = 5
    }
    private val rules = Rules(state, Scenery(Made.program))
    private val desk = rules.desk
    private val port = Port(state.world.data, PortList.FIRST)
    private val replies get() = state.said.filter { it.isBelow }.map { said -> said.values.e?.number ?: said.text }.also { state.said.clear() }

    private fun advert(line: Int, text: Int, b: Int = 0, c: Int = 0, d: Int = 0, who: Int = 5) {
        val at = Boards.LIST + Boards.SIZE * line
        port.put16(at, text)
        port.put16(at + 2, b)
        port.put16(at + 4, c)
        port.put16(at + 6, d)
        port.put32(at + 8, 77)
        port.put32(at + 12, who)
        port.adverts = maxOf(port.adverts, line + 1)
    }

    private fun board() {
        desk.open()
        desk.choose(2)
        state.said.clear()
    }

    private fun say(text: Int) = desk.choose(desk.rows.all.indexOfFirst { it.text == text }.also { assertTrue(it >= 0, text.toString(16)) })

    /** Two people, for 100 credits. */
    private fun passengers(who: Int = 5) = advert(1, PASSENGER, c = 100, d = 4, who = who)

    @Test fun boughtWithNoCabin() {
        passengers()
        board()
        desk.choose(0)
        state.hold.freeCabins = 3
        state.hold.passengers = 2
        say(AGREED)
        assertEquals(listOf(0x9906, 0x9911), replies)
        assertEquals(0, state.status.clients)
        assertEquals(2, state.hold.passengers)
        state.hold.freeCabins = 4
        say(AGREED)
        assertEquals(listOf(0x9913), replies)
        assertEquals(1 to 4, state.status.clients to state.hold.passengers)
        assertEquals(listOf(100, 1_170_028, 5), state.status.client(0).let { listOf(it.u16(0), it.i32(8), it.i32(12)) })
        assertEquals(0, port.u16(Boards.LIST + Boards.SIZE))
    }

    @Test fun theFullRoster() {
        state.status.clients = 59
        state.hold.freeCabins = 9
        passengers()
        board()
        desk.choose(0)
        say(AGREED)
        assertEquals(listOf(0x9906, 0x9912), replies)
        assertEquals(59 to 0, state.status.clients to state.hold.passengers)
    }

    @Test fun askedTwice() {
        state.hold.freeCabins = 9
        passengers()
        board()
        desk.choose(0)
        state.said.clear()
        repeat(2) { say(MORE) }
        repeat(2) { say(HALF_NOW) }
        assertEquals(listOf(0x9910, 0x990F, 0x990C, 0x990F), replies)
        say(AGREED)
        // Not quite a tenth more, 109, and half of it now.
        assertEquals(540, state.career.money)
        assertEquals(54, state.status.client(0).u16(0))
    }

    /** ORIGINAL BUG: the board of the next day has another advertisement in that line, and that one goes. */
    @Test fun aNightDuringTheTalk() {
        state.hold.freeCabins = 9
        passengers()
        board()
        desk.choose(0)
        advert(1, 0x982B)
        advert(2, PASSENGER)
        say(AGREED)
        assertEquals(listOf(0, PASSENGER), listOf(1, 2).map { port.u16(Boards.LIST + Boards.SIZE * it) })
    }

    @Test fun twoClicksInOnePass() {
        state.hold.freeCabins = 9
        passengers()
        board()
        desk.choose(0)
        say(HALF_NOW)
        repeat(2) { desk.choose(0) }
        assertEquals(1, state.status.clients)
        assertEquals(500, state.career.money)
        assertEquals(Desk.ADVERTS, state.desk.page)
    }

    @Test fun aHandIsHired() {
        advert(0, 0x9824, who = 0x4000)
        board()
        desk.choose(0)
        state.said.clear()
        say(0x9844)
        assertEquals(listOf(0x9920), replies)
        state.cockpit.handsWanted = 1
        say(0x9845)
        assertEquals(listOf(0x991D), replies)
        assertEquals(0, state.cockpit.hands)
        say(0x9844)
        assertEquals(listOf(0x991C), replies)
        assertEquals(listOf(0x4000, 100), state.status.hand(0).let { listOf(it.i32(0), it.u16(4)) })
        assertEquals(0, port.u16(Boards.LIST))
    }

    /** Who is missed sits in one of our cabins. */
    @Test fun aGuestIsHandedOver() {
        state.hold.passengers = 3
        rules.roster.take(1, 2, 3, 4, 88)
        advert(0, 0x981C, c = 30, who = 88)
        board()
        desk.choose(0)
        state.said.clear()
        say(0x9846)
        assertEquals(listOf(0x992C), replies)
        assertEquals(listOf(0, 1, -3, 300), listOf(state.status.clients, state.hold.passengers, state.career.reputation, state.career.money))
    }

    @Test fun aHandIsSentAway() {
        var painted = 0
        rules.status.changed = { painted++ }
        repeat(2) { rules.crew.hire(it + 1, 10) }
        state.status.isOpen = true
        state.status.page = StatusBook.THE_CREW
        fun key(row: Int) = rules.status.key(0x80 + row)
        assertTrue(key(2))
        assertEquals(2 to 0, state.cockpit.hands to state.said.size)
        state.world.state = Doing.BY_HAND
        key(0)
        assertEquals(listOf(0x9C1A), state.said.map { it.text })
        assertEquals(2 to 0, state.cockpit.hands to painted)
        state.world.state = Doing.IN_BERTH
        key(0)
        assertEquals(1 to 1, state.cockpit.hands to painted)
        assertEquals(2, state.status.hand(0).i32(0))
        state.world.state = Doing.BERTHED
        key(0)
        key(0)
        assertEquals(0 to 2, state.cockpit.hands to painted)
        assertFalse(rules.status.key(0x94))
    }

    private companion object {
        const val PASSENGER = 0x9819
        const val AGREED = 0x9832
        const val MORE = 0x9839
        const val HALF_NOW = 0x983A
    }
}
