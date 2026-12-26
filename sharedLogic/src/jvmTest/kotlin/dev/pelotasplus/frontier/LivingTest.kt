package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.game.End
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.careers.Roster
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.own.Capsule
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** Livings that a player makes with the keys: what was agreed at the desk, the way there, and what is paid. Those of others are in [ErrandsTest]. */
internal class LivingTest : Living() {
    // ---------------------------------------------------------- passengers and parcels

    @Test fun aPassengerFromTheBoard() {
        val player = Player().alone()
        val state = player.state
        state.hold.cabins = 1
        val star = player.neighbour().number.bits
        player.wantsToGo(star)
        assertEquals(1 to 1, state.status.clients to state.hold.passengers)
        val name = state.career.reputation
        player.jumps(star)
        assertEquals(1, state.status.clients)
        player.docks()
        var paid = 0
        player.until("the pay", 500) {
            if (state.status.clients == 0) return@until true
            paid = state.career.money
            false
        }
        assertEquals(paid + 10 * PAY, state.career.money)
        assertEquals(0 to name + 1, state.hold.passengers to state.career.reputation)
        // And once only.
        val money = state.career.money
        assertTrue(THANKS in player.hears("the thanks") { true })
        assertEquals(money, state.career.money)
    }

    /**
     * ORIGINAL BUG: a parcel from the board has the mark of one of the forces, so nobody asks where it is; that it is late costs the name twice as
     * much as it brought, and it stays in the list until we are there.
     */
    @Test fun aLateParcel() {
        val player = Player().alone()
        val state = player.state
        val star = player.neighbour().number.bits
        player.wantsToGo(star, Roster.FOR_THE_FORCES or Roster.A_PARCEL)
        assertEquals(1 to 0, state.status.clients to state.hold.passengers)
        val name = state.career.reputation
        state.world.day += 28
        player.nextDay().go(300)
        assertEquals(listOf(name - 2, 1), listOf(state.career.reputation, state.status.clients))
        player.nextDay().jumps(star).docks()
        val money = state.career.money
        val heard = player.hears("the end of it") { state.status.clients == 0 }
        assertTrue(LEAVES in heard && WAITS !in heard, heard.map { it.toString(16) }.toString())
        assertEquals(listOf(name - 2, 0), listOf(state.career.reputation, state.hold.passengers))
        assertTrue(state.career.money <= money)
    }

    @Test fun aLatePassenger() {
        val player = Player().alone()
        val state = player.state
        state.hold.cabins = 1
        player.wantsToGo(player.neighbour().number.bits)
        val name = state.career.reputation
        state.world.day += 28
        player.nextDay()
        // He asks when we go: that costs two. In a port he leaves at once, which costs two more.
        assertEquals(name - 2, state.career.reputation)
        val heard = player.hears("the end of it") { state.status.clients == 0 }
        assertTrue(WAITS in heard && LEAVES in heard, heard.map { it.toString(16) }.toString())
        assertEquals(name - 4, state.career.reputation)
        // ORIGINAL BUG: his cabin is not free again; another one is taken.
        assertEquals(2, state.hold.passengers)
    }

    /** Alt and the jump: we come out anywhere, or never. Who is aboard stays there, and is not paid for. */
    @Test fun aWrongJumpWithAPassenger() {
        val before = Player().alone()
        before.state.hold.cabins = 1
        val star = before.neighbour().number.bits
        before.wantsToGo(star).leaves()
        val save = before.state.toSave().write()
        val ends = (1..8).map { n ->
            val player = Player().alone()
            val state = player.state
            state.take(assertNotNull(SaveFile.read(save)))
            player.rules.goOn()
            state.dice.a = n * 0x7654321
            player.rules.jumps.choose(checkNotNull(player.galaxy.facts(StarNumber(star))))
            state.panel.jumpChosen = 1
            player.pass(Input(keys = listOf(JUMP), held = setOf(Cockpit.ALT)))
            if (player.doing == Doing.GONE) return@map 0
            player.until("the end of the clouds") { player.doing != Doing.JUMPING }
            assertEquals(1 to 1, state.status.clients to state.hold.passengers)
            player.opens(StatusBook.CLIENTS)
            assertNotEquals(player.row(0), player.row(NOBODY))
            player.press(Key.F2, Key.F1).go(50)
            assertEquals(1, state.status.clients)
            if (state.here.star == star) 1 else 2
        }
        assertTrue(ends.count { it != 0 } >= 4 && ends.toSet().size > 1, "$ends")
    }

    /** Five go here. The page shows as many as there still are, in each pass. */
    @Test fun settledWithThePageOpen() {
        val player = Player().alone()
        val state = player.state
        repeat(5) { player.client(state.here.star, who = SOMEBODY + it) }
        player.isDocked().opens(StatusBook.CLIENTS)
        val seen = mutableSetOf<Int>()
        var many = 5
        player.until("the last", 3000) {
            // Who is served after the picture is gone in the next.
            seen += many
            val nobody = player.row(NOBODY)
            for (n in 0..5) assertEquals(n < many, player.row(n) != nobody, "row $n of $many")
            (many == 0).also { many = state.status.clients }
        }
        assertEquals((0..5).toSet(), seen)
        assertTrue(state.status.isOpen)
    }

    /** Saved after the second of five: loaded again the other three come, and none twice. */
    @Test fun aSaveWhileSettling() {
        val player = Player().alone()
        repeat(5) { player.client(player.state.here.star, who = SOMEBODY + it) }
        player.isDocked().until("the second", 1000) { player.state.status.clients == 3 }
        val file = player.state.toSave().write()
        fun ends(player: Player): Pair<Int, Int> {
            val money = player.state.career.money
            player.until("the last", 1000) { player.state.status.clients == 0 }.go(100)
            return player.state.career.money - money to player.state.career.reputation
        }
        val again = Player().alone().apply {
            state.take(assertNotNull(SaveFile.read(file)))
            rules.goOn()
        }
        assertEquals(3, again.state.status.clients)
        val expected = ends(player)
        assertEquals(30 * PAY, expected.first)
        assertEquals(expected, ends(again))
    }

    // ---------------------------------------------------------- the crew

    private fun Player.hires(who: Int) = advert(WANTS_WORK, 0, 0, 0, 0, who).board().say(WANTS_WORK).say(TWENTY_A_WEEK)

    @Test fun hiredAndPaid() {
        val player = Player().alone()
        val state = player.state
        state.cockpit.handsWanted = 3
        player.hires(1)
        assertEquals(1, state.cockpit.hands)
        player.launch()
        assertEquals(NO_CREW, player.rules.messages.message?.text)
        assertTrue(player.isInPort && state.desk.isOpen)
        // A day that is no pay day costs the berth alone.
        state.career.money = 10_000
        state.world.day = state.world.day / 7 * 7 + 1
        player.nextDay()
        val berth = 10_000 - state.career.money
        player.hires(2).hires(3)
        assertEquals(3, state.cockpit.hands)
        state.career.money = 10_000
        fun payDay() {
            state.world.day = (state.world.day and 0xFFFF).let { state.world.day + (7 - it % 7) % 7 }
            player.nextDay()
        }
        payDay()
        assertEquals(10_000 - 600 - berth, state.career.money)
        state.career.money = 100
        payDay()
        assertEquals(500, state.status.wagesOwed)
        assertEquals(0, state.career.money)
        state.law.fine = 0
        state.career.money = 10_000
        payDay()
        assertEquals(0, state.status.wagesOwed)
        assertEquals(10_000 - 600 - 500 - berth, state.career.money)
        player.away()
        assertEquals(Doing.BY_HAND, player.doing)
    }

    /** Until step 6 a large ship flew without a crew, and such a game was saved. */
    @Test fun aLargeShipOfStepFive() {
        val before = Player().alone()
        before.state.cockpit.handsWanted = 2
        before.state.cockpit.hands = 0
        fun load() = Player().alone().apply {
            state.take(assertNotNull(SaveFile.read(before.state.toSave().write())))
            rules.goOn()
            go(5)
        }
        val player = load().launch()
        assertEquals(NO_CREW, player.rules.messages.message?.text)
        player.hires(1).hires(2).away()
        assertEquals(Doing.BY_HAND, player.doing)
        // In space it flies on.
        before.state.cockpit.hands = 2
        before.away()
        before.state.cockpit.hands = 0
        val flying = load()
        val height = flying.state.cockpit.height
        flying.go(200)
        assertTrue(flying.doing == Doing.BY_HAND && flying.state.cockpit.height > height)
    }

    // ---------------------------------------------------------- everything at once

    /** The last of each list goes with its page open: the page is empty, and stays. */
    @Test fun aPageThatShrinks() {
        fun shrinks(page: Int, has: Player.() -> Unit, goes: Player.() -> Unit) {
            val player = Player(2).alone().apply(has).opens(page)
            assertNotEquals(player.row(NOBODY), player.row(0), "$page")
            player.goes()
            player.until("page $page without anything", 300) { player.row(0) == player.row(NOBODY) }
            player.press(0x80, 0x81).go(5)
            assertEquals(page, player.state.status.page)
            assertTrue(player.state.status.isOpen)
        }
        shrinks(StatusBook.THE_CREW, { rules.crew.hire(77, 100) }, { press(0x80) })
        shrinks(StatusBook.CLIENTS, { client(state.here.star) }, { isDocked() })
        shrinks(StatusBook.CONTRACTS, { rules.missions.take(2, state.here.star, state.world.day, SOMEBODY, PAY, 0x26, state.things[90].name); state.contracts.end(0, 0xFF) }, { isDocked() })
        shrinks(StatusBook.MACHINES, { rules.machines.buy(); state.world.state = Doing.LANDED; rules.mining.setDown(); state.world.state = Doing.IN_BERTH }, {
            rules.endings.vanish(state.things[rules.machines[0].u8(Machines.OBJECT)])
        })
    }

    private fun Player.hasEverything() = also {
        client(0x1234, who = 1).client(0x1235, kind = Roster.A_PARCEL, who = 2)
        rules.crew.hire(77, 100)
        state.cockpit.handsWanted = 2
        rules.missions.take(2, 0x1234, state.world.day + 20, SOMEBODY, PAY, 0x26, "Somewhere".encodeToByteArray())
        state.hold.room = 200
        repeat(2) { rules.machines.buy() }
    }

    /** Who flies in the capsule has nobody and no machine aboard. What was agreed about somebody's death holds, and so does a machine that stands elsewhere. */
    @Test fun capsuleWithEverything() {
        val player = Player(0x201).alone().hasEverything()
        val state = player.state
        val elsewhere = player.rules.machines[0]
        elsewhere.put32(Machines.STAR, 0x1234)
        state.notes.machinesAboard = 1
        state.cockpit.hands = 2
        player.leaves()
        state.ship.fitted = state.ship.fitted or (1 shl 0x1B)
        player.press('x'.code)
        assertEquals(Capsule.MODEL, state.ship.model)
        assertEquals(listOf(0, 0, 0, 1), listOf(state.status.clients, state.cockpit.hands, state.notes.machinesAboard, state.contracts.count))
        assertEquals(listOf(0x1234), List(player.rules.machines.count) { player.rules.machines[it].i32(Machines.STAR) }.filter { it != 0 })
        for (key in listOf(Key.F3, Key.F3, Key.F3, Key.F3, Key.F1, D)) player.press(key).go(3)
        player.docks().go(100)
        assertTrue(player.isInPort)
        assertNotEquals(Capsule.MODEL, state.ship.model)
        assertEquals(1, state.contracts.count)
    }

    @Test fun prisonWithEverything() {
        val player = Player().alone().hasEverything()
        player.state.cockpit.handsWanted = 1
        player.state.law.fine = 5000
        player.launch()
        assertEquals(End.PRISON, player.screen.game.end)
        player.go(3).press('x'.code, 'x'.code)
        val next = Player(lasting = player.lasting)
        with(next.state) { assertEquals(listOf(0, 0, 0, 0, 0), listOf(status.clients, cockpit.hands, contracts.count, next.rules.machines.count, notes.machinesAboard)) }
    }

}
