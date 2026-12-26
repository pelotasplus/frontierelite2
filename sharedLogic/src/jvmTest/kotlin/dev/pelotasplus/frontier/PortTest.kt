package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.trade.Trade
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import kotlin.test.*

/** What a player does in a port and with the radio, by keys and clicks alone. */
class PortTest {
    private val Player.rows get() = screen.game.rules.desk.rows
    private val Player.page get() = state.desk.page
    private fun Player.texts() = rows.all.map { it.text }

    /** The text of a service, found on the page that is open; then its key. */
    private fun Player.choose(text: Int) = press('1'.code + texts().indexOf(text).also { check(it >= 0) { "$text is not there" } })

    /** A row of a list; those further down come into sight first. */
    private fun Player.row(n: Int, isSecond: Boolean = false) = also {
        while (n - state.desk.first > 13) press(DOWN)
        while (n < state.desk.first) press(UP)
        press((if (isSecond) 0x90 else 0x80) + n - state.desk.first)
    }

    /** Out of the berth, and up. */
    private fun Player.flies() = launch().go(20).press(Player.ENGINE).until("the flight") { doing == Doing.BY_HAND || state.cockpit.height > 1000 }

    private fun Player.shipyard(text: Int) = press(Key.F4).choose(Desk.SHIPYARD).choose(text)

    @Test fun buysAndSells() {
        val player = Player(0x101)
        val state = player.state
        state.career.money = 1_000_000
        player.press(Key.F4).choose(Desk.STOCK_MARKET)
        assertEquals(Desk.MARKET, player.page)
        val port = Port(state.world.data, state.desk.port)
        val n = player.rows.all.indices.first { player.rows[it].b > state.hold.room && player.rows[it].a > 0 }
        val good = player.rows[n].who - 0x8E00
        val had = state.hold.goods[good]
        val money = state.career.money
        val stock = port.stock(good)
        var paid = 0
        var bought = 0
        while (state.hold.used < state.hold.room) {
            paid += port.price(good)
            player.row(n)
            bought++
            assertTrue(bought < 1000)
        }
        assertEquals(had + bought, state.hold.goods[good])
        assertEquals(stock - bought, port.stock(good))
        assertEquals(money - paid, state.career.money)
        // One more: the hold is full, and nothing is taken.
        player.row(n)
        assertEquals(money - paid, state.career.money)
        assertEquals(Trade.FULL, player.lastSaid)
        while (state.hold.goods[good] > 0) {
            paid -= port.price(good)
            player.row(n, isSecond = true)
        }
        assertEquals(money - paid, state.career.money)
        assertEquals(stock + had, port.stock(good))
        player.row(n, isSecond = true)
        assertEquals(Trade.NOT_HELD, player.lastSaid)
    }

    private val Player.lastSaid get() = screen.game.rules.messages.message?.text

    /** While the radio is open 5 shows the next four; elsewhere it is F5. */
    @Test fun fiveMeansFive() {
        val player = Player(0x201).flies()
        val before = player.state.cockpit.areWeaponsShown
        player.press('5'.code)
        assertNotEquals(before, player.state.cockpit.areWeaponsShown)
        // Another ship has five things to be asked.
        player.state.world.target = player.state.things.first { it.flag != 0 && it.mover == ANOTHERS && it.model in 0x14..0x4E }.slot
        player.press(Key.F4, '2'.code)
        assertTrue(player.state.desk.isRadioOn)
        val many = player.rows.count
        assertEquals(5, many)
        val shown = player.state.cockpit.areWeaponsShown
        player.press('5'.code)
        assertEquals(4, player.state.desk.first)
        assertEquals(shown, player.state.cockpit.areWeaponsShown)
        player.press('5'.code)
        assertEquals(0, player.state.desk.first)
    }

    private fun Player.toFiles(key: Int) = also {
        press(Key.ESCAPE)
        if (state.files.mode == 0) press(Key.ESCAPE)
        press(key)
    }

    @Test fun aNameWithCapitals() {
        val player = Player().toFiles(SAVE).press(NAME)
        assertTrue(player.screen.isTyping)
        repeat(8) { player.press(BACKSPACE) }
        player.type("Ab[5]_1Z")
        assertEquals("Ab5_1Z", player.state.career.name.decodeToString())
        assertEquals(TimeWords.NORMAL, Player().state.time.pace)
        assertTrue(player.state.time.isPaused, "a bracket has started the time")
        player.press(ENTER)
        assertFalse(player.screen.isTyping)
        assertEquals("AB5_1Z", player.state.career.shouted.decodeToString())
        player.press(ENTER)
        assertEquals(listOf("AB5_1Z._01"), player.lasting.disk.find("C:\\COMMANDR\\", false).map { it.name })
        // Elsewhere a capital is a small letter: S sees to the same as s.
        val small = Player().press('r'.code).state.cockpit.isTargetScanned
        assertEquals(small, Player().press('R'.code).state.cockpit.isTargetScanned)
        assertNotEquals(small, Player().state.cockpit.isTargetScanned)
    }

    /** What stands in the middle of the panel: a message takes the place of the weapons, or of the scanner, and gives it back. On every page. */
    @Test fun theMiddleOfThePanel() {
        for ((name, way) in mapOf("view" to intArrayOf(), "desk" to intArrayOf(Key.F4), "status" to intArrayOf(Key.F3), "preferences" to intArrayOf(Key.ESCAPE, Key.ESCAPE))) {
            for (isArmed in listOf(false, true)) {
                val player = Player()
                if (isArmed) player.press(Key.F5)
                assertEquals(isArmed, player.state.cockpit.areWeaponsShown)
                player.press(*way)
                player.state.said.clear()
                // The desk greets, and on the pages of the files the time stands still.
                fun middle() = player.screen.shown.pixels.let { all -> (0xAA..0xC6).flatMap { y -> (0x59..0xE6).map { x -> all[320 * y + x] } } }
                val before = middle()
                player.state.say(NO_DRIVE)
                player.go(2)
                val message = middle()
                assertEquals(NO_DRIVE, player.lastSaid, "$name, $isArmed")
                assertNotEquals(before, message, "$name, $isArmed: the message is not seen")
                player.screen.game.rules.messages.left = 0
                player.state.time.plainGathered = 1
                player.go(2)
                assertNull(player.lastSaid)
                if (name != "desk") assertTrue(before.zip(middle()).count { (a, b) -> a != b } < 60, "$name, $isArmed: the message stays")
                // F5 changes from one to the other.
                assertEquals(isArmed, player.state.cockpit.areWeaponsShown)
                val one = middle()
                player.press(Key.F5)
                assertNotEquals(isArmed, player.state.cockpit.areWeaponsShown, name)
                assertTrue(one.zip(middle()).count { (a, b) -> a != b } > 60, "$name, $isArmed: F5 is not seen")
            }
        }
    }

    @Test fun noDriveNoStart() {
        val player = Player()
        assertNotEquals(0, player.state.ship.drive)
        player.shipyard(UPGRADES)
        // Whatever drive it has, one of the rows is it.
        var n = 0
        while (player.state.ship.drive != 0) player.row(n++, isSecond = true)
        val money = player.state.career.money
        player.press(Key.F4, '1'.code)
        assertEquals(NO_DRIVE, player.lastSaid)
        assertTrue(player.state.desk.isOpen)
        player.go(50)
        assertEquals(Doing.BERTHED.takeIf { it == player.doing } ?: Doing.IN_BERTH, player.doing)
        assertEquals(money, player.state.career.money)
    }

    /** Buys the first ship on sale of which [isWanted] says yes; whatever is on sale here, there is one. */
    private fun Player.buysAShip(model: Int): Int {
        state.career.money = 100_000_000
        shipyard(Desk.OTHER_SHIPS)
        assertEquals(Desk.SHIPS, page)
        // The first of the list is that one now.
        val port = Port(state.world.data, state.desk.port)
        port.put16(0x1A0, model)
        shipyard(Desk.OTHER_SHIPS)
        assertEquals(model, rows[0].d and 0xFFFF)
        return model.also { row(0) }
    }

    private fun manyHands(player: Player) = (0x14..0x4E step 2).first { player.state.isShip(it) && player.state.flightWord(it, 0x10) == 4 }

    @Test fun aShipForThree() {
        val player = Player()
        player.buysAShip(manyHands(player))
        assertEquals(3, player.state.cockpit.handsWanted)
        assertEquals(0, player.state.cockpit.hands)
        player.screen.game.rules.isPeaceful = false
        player.press(Key.F4, '1'.code)
        assertEquals(NO_CREW, player.lastSaid)
        assertTrue(player.state.desk.isOpen)
        player.screen.game.rules.isPeaceful = true
        player.flies()
        assertFalse(player.state.desk.isOpen)
    }

    @Test fun fitsAndLaunches() {
        val player = Player()
        player.state.career.money = 10_000_000
        player.shipyard(UPGRADES)
        assertEquals(Desk.UPGRADES, player.page)
        val before = player.state.ship.fitted
        val room = player.state.hold.room
        var n = 0
        while (player.state.ship.fitted == before) player.row(n++)
        val with = player.state.ship.fitted
        assertTrue(player.state.hold.room < room)
        player.flies()
        assertEquals(with, player.state.ship.fitted)
        assertTrue(player.state.cockpit.isOpen)
    }

    @Test fun changesTheShip() {
        val player = Player()
        val old = player.state.ship.model
        while (player.state.world.look != Look.OUTSIDE) player.press(Key.F1)
        val view = player.go(3).view()
        val new = (0x14..0x4E step 2).first { it != old && player.state.isShip(it) && player.state.flightWord(it, 0x10) == 1 }
        player.buysAShip(new)
        assertEquals(new, player.state.ship.model)
        player.press(Key.F1)
        while (player.state.world.look != Look.OUTSIDE) player.press(Key.F1)
        assertFalse(view.contentEquals(player.go(3).view()))
        // Its own numbers.
        assertEquals(player.state.flightWord(new, 6) * 4 and 0xFFFF, player.state.ship.hull)
        assertEquals(0, player.state.hold.used)
        player.press(Key.F3).go(2).flies()
    }

    /** The day changes with the market open: the numbers are new, and the page is the same. */
    @Test fun midnightAtTheMarket() {
        val player = Player().press(Key.F4)
        player.choose(Desk.STOCK_MARKET)
        val port = Port(player.state.world.data, player.state.desk.port)
        fun numbers() = player.rows.all.map { it.a to it.b }
        val day = player.state.world.day
        var before = numbers()
        var changes = 0
        repeat(5) {
            player.state.world.clock = -3
            player.go(2)
            if (numbers() != before) changes++
            before = numbers()
            assertEquals(numbers(), player.rows.all.map { port.price(it.who - 0x8E00) to (port.stock(it.who - 0x8E00) and 0xFFFF) })
            assertEquals(Desk.MARKET, player.page)
            assertTrue(player.state.desk.isOpen)
        }
        assertEquals(day + 5, player.state.world.day)
        assertTrue(changes > 0)
    }

    @Test fun prisonEndsTheGame() {
        val player = Player()
        player.state.law.fine = 5000
        val year = player.state.world.day
        player.press(Key.F4, '1'.code)
        assertSame(Next.Stay, player.last)
        assertTrue(player.state.world.day >= year + 365)
        val page = player.screen.shown.pixels.copyOf()
        player.go(3)
        assertContentEquals(page, player.screen.shown.pixels, "the page does not stand still")
        player.press('x'.code)
        assertFalse(page.contentEquals(player.screen.shown.pixels), "no stone")
        assertSame(Next.Stay, player.last)
        player.press('x'.code)
        assertSame(Next.Leave, player.last)
    }

    /** The day of the question comes: the clerk is a policeman. */
    private fun Player.asked() = also {
        state.time.sinceStart = state.law.trust
        screen.game.rules.events.send(5, state.ship)
        press(Key.F4)
    }

    /** Whatever page is open, and on a pad too: the view comes, there is one end, and then the opening. */
    @Test fun lostWithAPageOpen() {
        val pages = mapOf("desk" to intArrayOf(Key.F4), "map" to intArrayOf(Key.F2), "status" to intArrayOf(Key.F3), "preferences" to intArrayOf(Key.ESCAPE, Key.ESCAPE), "pad on the ground" to intArrayOf())
        for ((name, way) in pages) {
            val player = Player(if (name == "pad on the ground") 0x101 else 1).press(*way)
            player.crash()
            assertEquals(Doing.GONE, player.doing, name)
            assertTrue(player.state.cockpit.isOpen, name)
            var passes = 0
            while (player.last == Next.Stay) {
                player.go()
                assertEquals(Doing.GONE, player.doing, name)
                assertTrue(++passes < 24 * 25 + 10, "$name: it never ends")
            }
        }
    }

    @Test fun theManual() {
        val player = Player()
        assertNull(player.press(Key.F4).screen.wanted, "he asks at once")
        val trust = player.state.law.trust
        val letter = assertNotNull(player.asked().screen.wanted)
        assertTrue(letter in 0..25)
        // Neither the view nor another page helps.
        player.press(Key.F1, Key.F2, Key.F3)
        assertEquals(letter, player.screen.wanted)
        player.press('A'.code + letter).go(2)
        assertNull(player.screen.wanted)
        assertEquals(4, player.rows.count)
        assertEquals(4 * trust, player.state.law.trust)
        assertTrue(player.state.desk.isOpen)

        val wrong = Player()
        repeat(2) {
            val asked = assertNotNull(wrong.asked().screen.wanted)
            wrong.press('a'.code + (asked + 1) % 26).go(2)
            assertNull(wrong.screen.wanted)
        }
        // Now each message costs, and in the end there is no money.
        wrong.state.career.money = 5
        wrong.state.say(NO_DRIVE)
        var passes = 0
        while (wrong.screen.game.end == null) {
            wrong.go()
            assertTrue(++passes < 500, "nobody takes him away")
        }
        assertEquals(dev.pelotasplus.frontier.game.End.PRISON, wrong.screen.game.end)
    }

    @Test fun f10EndsTheGame() {
        val player = Player().press(Key.ESCAPE, Key.ESCAPE)
        assertEquals(1, player.state.files.mode)
        val before = player.state.world.data.copyOfRange(0x4629, 0x464A)
        var key = 0
        // The first switch that moves.
        while (player.state.world.data.copyOfRange(0x4629, 0x464A).contentEquals(before)) player.press(SWITCHES[key++])
        val after = player.state.world.data.copyOfRange(0x4629, 0x464A)
        player.press(0xFA)
        assertSame(Next.Leave, player.last)
        val next = Player(lasting = player.lasting)
        assertContentEquals(after, next.state.world.data.copyOfRange(0x4629, 0x464A))
        assertContentEquals(before, Player().state.world.data.copyOfRange(0x4629, 0x464A))
    }

    private companion object {
        const val UP = 5
        const val DOWN = 6
        const val UPGRADES = 0x980D
        const val NO_DRIVE = 0x98A9
        const val NO_CREW = 0x9921
        const val SAVE = 0xF8
        const val NAME = 0xE0
        const val BACKSPACE = 8
        const val ENTER = 0x0D
        val SWITCHES = (0x80..0x9F) + (0xF1..0xF6)
    }
}
