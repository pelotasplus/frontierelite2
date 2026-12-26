package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.SaveFile
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.game.End
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.careers.Roster
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.rules.own.Capsule
import dev.pelotasplus.frontier.rules.trade.Boards
import dev.pelotasplus.frontier.rules.trade.Machines
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** Livings that a player makes with the keys: what was agreed at the desk, the way there, and what is paid. */
class LivingTest {
    private val Player.rules get() = screen.game.rules
    private val Player.galaxy get() = rules.scenery.galaxy

    // ---------------------------------------------------------- what a player does

    /** A row of the desk by its text; those further down come into sight first. */
    private fun Player.say(text: Int) = also {
        val n = rules.desk.rows.all.indexOfFirst { it.text == text }
        check(n >= 0) { "${text.toString(16)} is not among ${rules.desk.rows.all.map { it.text.toString(16) }}" }
        val shown = if (state.desk.page in LONG_PAGES) 14 else 4
        while (n - state.desk.first >= shown) press(LINE_DOWN)
        while (n < state.desk.first) press(LINE_UP)
        press(if (state.desk.page == 0) '1'.code + n else 0x80 + n - state.desk.first)
    }

    private fun Player.board() = press(Key.F4).say(Desk.BOARD)

    /** The only advertisement at our port. */
    private fun Player.advert(text: Int, b: Int, pay: Int, kind: Int, star: Int, who: Int) = also {
        rules.desk.close()
        val station = checkNotNull(state.world.station)
        with(state.ports.all.first { it.slot == station.number }) {
            adverts = 1
            for ((n, value) in intArrayOf(text, b, pay, kind).withIndex()) put16(Boards.LIST + 2 * n, value)
            put16(Boards.LIST + 8, star); put16(Boards.LIST + 10, star ushr 16)
            put16(Boards.LIST + 12, who); put16(Boards.LIST + 14, who ushr 16)
        }
    }

    private fun Player.wantsToGo(star: Int, kind: Int = 0, who: Int = SOMEBODY) = advert(A_PASSENGER, WHY, PAY, kind, star, who).board().say(A_PASSENGER).say(AGREED)

    /** The nearest star that the ship can reach, and where people live. */
    private fun Player.neighbour(): Facts {
        val at = StarNumber(state.here.star).square
        val here = with(state.here) { Place(x, y, z) }
        return (-2..2).flatMap { x -> (-2..2).map { y -> Square(at.x + x, at.y + y) } }
            .flatMap { square -> List(galaxy.count(square)) { galaxy.facts(StarNumber(square, it)) } }.filterNotNull()
            .filter { it.number.bits != state.here.star && it.population > 0 && rules.reach.measure(state.ship, galaxy.distance(it.place, here)).isPossible }
            .minBy { galaxy.distance(it.place, here) }
    }

    /** Out of the port and away; one in space has no height. */
    private fun Player.leaves() = also {
        if (doing == Doing.IN_BERTH) away() else {
            launch().until("space") { doing == Doing.BY_HAND }
            hold(100, 0x1C).go(200)
        }
    }

    /** By hand, up from the port, and through the clouds. */
    private fun Player.jumps(star: Int, isForced: Boolean = false) = also {
        if (doing != Doing.BY_HAND) leaves()
        rules.jumps.choose(checkNotNull(galaxy.facts(StarNumber(star))))
        state.panel.jumpChosen = 1
        go(2)
        if (isForced) pass(Input(keys = listOf(JUMP), held = setOf(Cockpit.ALT))) else press(JUMP)
        assertEquals(Doing.JUMPING, doing)
        until("the other system") { doing != Doing.JUMPING }
        go(30)
    }

    /** The autopilot, to the nearest port and into its berth. */
    private fun Player.docks() = also {
        fun away(port: SpaceObject) = rules.laws.distance(state.ship, port).let { (parts, exponent) -> exponent * 100.0 + parts.maxOf { kotlin.math.abs(it) } / 32768.0 }
        state.ship.fitted = state.ship.fitted or (1 shl AUTOPILOT)
        val port = state.things.filter { it.flag != 0 && it.traits and Trait.STATION != 0 }.minBy(::away)
        // Whoever has a berth there may stay for days, and then all are taken.
        for (other in state.things) if (other.flag != 0 && other.mover == ANOTHERS && other.order == Order.DOCKED && other.goal == port.slot) {
            rules.berths.leave(port, other.slot)
            state.remove(other)
        }
        state.world.target = port.slot
        while (!state.cockpit.isOpen) press(Key.F1)
        repeat(3) { if (doing != Doing.AUTOPILOT) press(Player.ENGINE) }
        assertEquals(Doing.AUTOPILOT, doing)
        until("the port", 9000, 0xC5) { state.ship.space == port.slot || doing != Doing.AUTOPILOT }
        // With long steps it flies round a port for ever.
        press(0xC3)
        until("the berth", 9000, 0xC3) { isInPort }
    }

    private val Player.isInPort get() = doing == Doing.BERTHED || doing == Doing.IN_BERTH

    /** Straight into the berth of a port of this system, as if the flight were over. */
    private fun Player.isDocked() = also { rules.events.send(5, state.ship) }

    /** One more jump home needs it. */
    private fun Player.fuel() = also {
        state.hold.goods[Hold.HYDROGEN] = 10
        state.hold.used = maxOf(state.hold.used, 10)
    }

    /** The page about ourselves that has [page]. */
    private fun Player.opens(page: Int) = also {
        press(Key.F1)
        state.status.next = page
        press(Key.F3).go(3)
        assertEquals(page, state.status.page)
    }

    /** All that is written on the row [n] of an open page. */
    private fun Player.row(n: Int) = view().let { all -> (0..7).flatMap { y -> (0..150).map { x -> all[320 * (0x23 + 10 * n + y) + x] } } }

    /** What is said until [isDone]. */
    private fun Player.hears(what: String, most: Int = 3000, isDone: () -> Boolean): List<Int> {
        val heard = mutableListOf<Int>()
        until(what, most) {
            shown?.let { if (heard.lastOrNull() != it) heard += it }
            isDone()
        }
        repeat(400) {
            go()
            shown?.let { if (heard.lastOrNull() != it) heard += it }
        }
        return heard
    }

    private fun Player.client(star: Int, days: Int = 20, kind: Int = 0, who: Int = SOMEBODY) = also {
        rules.roster.take(star, state.world.day + days, PAY, kind, who)
        if (kind != Roster.A_PARCEL) state.hold.passengers++
    }

    private fun Player.nextDay() = also {
        state.world.clock = -3
        go(2)
    }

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

    // ---------------------------------------------------------- contracts

    /** The place in a contract where its thing is. */
    private val Player.base get() = state.contracts[0].u8(0x0E)

    @Test fun aKillingForMoney() {
        val player = Player().alone()
        val state = player.state
        val home = state.here.star
        val star = player.neighbour().number.bits
        state.career.score = 0x10000
        val day = state.world.day + 12
        player.advert(A_KILLING, VICTIM, PAY, day - YEAR_3200, star, VICTIMS_NUMBER).board().say(A_KILLING).say(AGREED_TO_KILL)
        assertEquals(1, state.contracts.count)
        player.jumps(star)
        val victim = state.things.single { it.flag != 0 && it.mover == ANOTHERS && it.i32(0x7E) == VICTIMS_NUMBER }
        assertEquals(Order.DOCKED, victim.order)
        assertTrue(state.things[victim.goal].traits and Trait.STATION != 0)
        // Who is shot at in his berth is warned, and that is too early; on his day he leaves.
        player.until("his day", 9000, 0xC5) { victim.order != Order.DOCKED }
        // As one shot after the other would do it.
        player.rules.damage.hurt(victim, 0x100_0000, state.world.ship)
        assertTrue(state.contracts[0].u8(1) and 0x80 != 0)
        val score = state.career.score
        player.fuel().jumps(home).docks()
        var before = state.career.money
        val heard = player.hears("the pay") {
            if (state.contracts.count != 0) before = state.career.money
            state.contracts.count == 0
        }
        assertTrue(WELL_DONE in heard, heard.map { it.toString(16) }.toString())
        assertEquals(before + 10 * PAY, state.career.money)
        assertEquals(score + 0x200, state.career.score)
    }

    /** A saved game may have a contract without a ship in it: then nobody is there. */
    @Test fun aVictimWithoutAShip() {
        val player = Player().alone()
        val state = player.state
        val port = checkNotNull(state.world.station)
        for (model in listOf(0, 1, 0x13, 0x50, 0xFFFF)) {
            state.contracts.count = 0
            player.rules.missions.take(1, state.here.star, state.world.day + 9, SOMEBODY, PAY, model, port.name)
            val before = state.things.count { it.flag != 0 }
            player.rules.missions.appear()
            assertEquals(port.slot, state.status.found)
            assertEquals(before, state.things.count { it.flag != 0 }, "$model")
            player.go(3)
        }
    }

    @Test fun aBaseIsBombed() {
        val player = Player().alone()
        val state = player.state
        val home = state.here.star
        val reached = player.neighbour().number.bits
        // A system with a base in it.
        val star = listOf(reached, *near(player).toTypedArray()).first { player.rules.elsewhere.base(it, SOMEBODY) != null }
        Fields(state.world.data).longs(0x43A7, 7).let { list ->
            intArrayOf(TO_BOMB, star, state.world.day + 60, PAY, A_FACTORY, SOMEBODY, 0).forEachIndexed { n, value -> list[n] = value }
        }
        // Its first pylon has a missile on it.
        state.ship.put8(0xAC, 0)
        player.advert(FEDERATION, 0, 0, 0, 0, 0).board().say(FEDERATION).say(TO_BOMB).say(I_DO_IT)
        assertEquals(1, state.contracts.count)
        val pylon = (0..7).first { state.ship.u8(0xAC + it) == 0x85 }
        player.jumps(star)
        val base = state.things[player.base]
        // Beside it, a few kilometres up.
        with(state.ship) {
            space = base.space
            turning = base.turning
            val up = base.column(UP)
            putPlaces(0x2C, LongArray(3) { base.place[it] + 8_000L * 1000 * up[it] / 0x7FFF })
            speed = base.speed
        }
        player.isLeftAlone = false
        val before = state.things.filter { it.flag != 0 }.map { it.slot }.toSet()
        player.until("a ship of the base", 3000) { state.things.any { it.flag != 0 && it.slot !in before && it.mover == ANOTHERS && it.goal == state.world.ship } }
        player.alone()
        state.world.target = base.slot
        while (!state.cockpit.isOpen) player.press(Key.F1)
        player.press(0x10 + pylon, 'm'.code)
        player.until("the end of the base", 3000) { state.contracts[0].u8(1) != 0 }
        with(state.ship) { putPlaces(0x2C, LongArray(3) { place[it] * 100 }) }
        player.go(5)
        val points = state.career.forFederation
        player.fuel().jumps(home).docks()
        val heard = player.hears("the thanks") { state.contracts.count == 0 }
        assertEquals(1, heard.count { it == WELL_DONE }, heard.map { it.toString(16) }.toString())
        assertEquals(points + 0x12, state.career.forFederation)
        assertEquals(0, state.contracts.count)
    }

    private fun near(player: Player): List<Int> {
        val at = StarNumber(player.state.here.star).square
        val here = with(player.state.here) { Place(x, y, z) }
        return (-2..2).flatMap { x -> (-2..2).map { y -> Square(at.x + x, at.y + y) } }
            .flatMap { square -> List(player.galaxy.count(square)) { player.galaxy.facts(StarNumber(square, it)) } }.filterNotNull()
            .filter { it.number.bits != player.state.here.star && player.rules.reach.measure(player.state.ship, player.galaxy.distance(it.place, here)).isPossible }
            .sortedBy { player.galaxy.distance(it.place, here) }.map { it.number.bits }
    }

    // ---------------------------------------------------------- mining machines

    @Test fun theMiner() {
        val player = Player(0x101).alone()
        val state = player.state
        player.rules.machines.buy()
        state.hold.room = 40
        // On the ground, and no port around.
        state.world.state = Doing.LANDED
        while (!state.cockpit.isOpen) player.press(Key.F1)
        player.press(D)
        assertEquals(0 to 70, state.notes.machinesAboard to state.hold.room)
        val machine = state.things.single { it.flag != 0 && it.model == 0x78 }
        player.opens(StatusBook.MACHINES)
        val asleep = player.row(1)
        state.world.target = 0
        player.press(0x80)
        assertEquals(machine.slot, state.world.target)
        val one = player.rules.machines[0]
        val inTheGround = one.u8(Machines.LEFT)
        state.world.day = state.world.day.let { it + (7 - (it and 0xFFFF) % 7) % 7 }
        player.nextDay()
        assertEquals(minOf(inTheGround, 1), one.u8(Machines.HELD))
        one.put8(Machines.HELD, 3)
        player.press(Key.F1)
        while (state.world.look != Look.OUTSIDE) player.press(Key.F1)
        player.until("it stands beside us", 100) { state.notes.isMachineNear }
        player.press(D)
        assertEquals(0 to 3, one.u8(Machines.HELD) to state.hold.used)
        player.press(D).until("it is aboard", 1000) { state.notes.machinesAboard == 1 }
        assertEquals(40, state.hold.room)
        assertEquals(0, machine.flag)
        player.opens(StatusBook.MACHINES)
        assertEquals(1, player.rules.machines.count)
        assertNotNull(asleep)
        // Nothing here any more: the camera, and there is none.
        val said = player.go(200).press(Key.F1).shown
        state.ship.fitted = state.ship.fitted and 4.inv()
        state.world.state = Doing.BY_HAND
        player.press(D)
        assertEquals(said, player.shown)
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

    private companion object {
        val LONG_PAGES = setOf(2, 6, 8, 10, 12)
        const val LINE_UP = 5
        const val LINE_DOWN = 6
        const val JUMP = 0xF8
        /** A row that is always empty. */
        const val NOBODY = 9
        const val AUTOPILOT = 0x15
        const val D = 0x64

        const val SOMEBODY = 0x1234567
        /** The port that it chooses has a berth left. */
        const val VICTIMS_NUMBER = 0x123E567
        const val PAY = 400
        const val WHY = 0x9945
        const val A_PASSENGER = 0x9819
        const val AGREED = 0x9832
        const val WANTS_WORK = 0x9824
        const val TWENTY_A_WEEK = 0x9842
        const val A_KILLING = 0x981E
        const val AGREED_TO_KILL = 0x9860
        const val VICTIM = 0x999D
        const val YEAR_3200 = 0x11D5A0
        const val FEDERATION = 0x9826
        const val TO_BOMB = 0x9855
        const val I_DO_IT = 0x9857
        const val A_FACTORY = 0x994F

        const val THANKS = 0x9C2E
        const val WAITS = 0x9C33
        const val LEAVES = 0x9C34
        const val WELL_DONE = 0x9C27
        const val NO_CREW = 0x9921
    }
}
