package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.galaxy.Facts
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.Square
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.careers.Roster
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.trade.Boards
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** What a player does with the keys who makes a living, for the tests of whole livings. */
internal abstract class Living {
    protected val Player.rules get() = screen.game.rules
    protected val Player.galaxy get() = rules.scenery.galaxy

    // ---------------------------------------------------------- what a player does

    /** A row of the desk by its text; those further down come into sight first. */
    protected fun Player.say(text: Int) = also {
        val n = rules.desk.rows.all.indexOfFirst { it.text == text }
        check(n >= 0) { "${text.toString(16)} is not among ${rules.desk.rows.all.map { it.text.toString(16) }}" }
        val shown = if (state.desk.page in LONG_PAGES) 14 else 4
        while (n - state.desk.first >= shown) press(LINE_DOWN)
        while (n < state.desk.first) press(LINE_UP)
        press(if (state.desk.page == 0) '1'.code + n else 0x80 + n - state.desk.first)
    }

    protected fun Player.board() = press(Key.F4).say(Desk.BOARD)

    /** The only advertisement at our port. */
    protected fun Player.advert(text: Int, b: Int, pay: Int, kind: Int, star: Int, who: Int) = also {
        rules.desk.close()
        val station = checkNotNull(state.world.station)
        with(state.ports.all.first { it.slot == station.number }) {
            adverts = 1
            for ((n, value) in intArrayOf(text, b, pay, kind).withIndex()) put16(Boards.LIST + 2 * n, value)
            put16(Boards.LIST + 8, star); put16(Boards.LIST + 10, star ushr 16)
            put16(Boards.LIST + 12, who); put16(Boards.LIST + 14, who ushr 16)
        }
    }

    protected fun Player.wantsToGo(star: Int, kind: Int = 0, who: Int = SOMEBODY) = advert(A_PASSENGER, WHY, PAY, kind, star, who).board().say(A_PASSENGER).say(AGREED)

    /** The nearest star that the ship can reach, and where people live. */
    protected fun Player.neighbour(): Facts {
        val at = StarNumber(state.here.star).square
        val here = with(state.here) { Place(x, y, z) }
        return (-2..2).flatMap { x -> (-2..2).map { y -> Square(at.x + x, at.y + y) } }
            .flatMap { square -> List(galaxy.count(square)) { galaxy.facts(StarNumber(square, it)) } }.filterNotNull()
            .filter { it.number.bits != state.here.star && it.population > 0 && rules.reach.measure(state.ship, galaxy.distance(it.place, here)).isPossible }
            .minBy { galaxy.distance(it.place, here) }
    }

    /** Out of the port and away; one in space has no height. */
    protected fun Player.leaves() = also {
        if (doing == Doing.IN_BERTH) away() else {
            launch().until("space") { doing == Doing.BY_HAND }
            hold(100, 0x1C).go(200)
        }
    }

    /** By hand, up from the port, and through the clouds. */
    protected fun Player.jumps(star: Int, isForced: Boolean = false) = also {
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
    protected fun Player.docks() = also {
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

    protected val Player.isInPort get() = doing == Doing.BERTHED || doing == Doing.IN_BERTH

    /** Straight into the berth of a port of this system, as if the flight were over. */
    protected fun Player.isDocked() = also { rules.events.send(5, state.ship) }

    /** One more jump home needs it. */
    protected fun Player.fuel() = also {
        state.hold.goods[Hold.HYDROGEN] = 10
        state.hold.used = maxOf(state.hold.used, 10)
    }

    /** The page about ourselves that has [page]. */
    protected fun Player.opens(page: Int) = also {
        press(Key.F1)
        state.status.next = page
        press(Key.F3).go(3)
        assertEquals(page, state.status.page)
    }

    /** All that is written on the row [n] of an open page. */
    protected fun Player.row(n: Int) = view().let { all -> (0..7).flatMap { y -> (0..150).map { x -> all[320 * (0x23 + 10 * n + y) + x] } } }

    /** What is said until [isDone]. */
    protected fun Player.hears(what: String, most: Int = 3000, isDone: () -> Boolean): List<Int> {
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

    protected fun Player.client(star: Int, days: Int = 20, kind: Int = 0, who: Int = SOMEBODY) = also {
        rules.roster.take(star, state.world.day + days, PAY, kind, who)
        if (kind != Roster.A_PARCEL) state.hold.passengers++
    }

    protected fun Player.nextDay() = also {
        state.world.clock = -3
        go(2)
    }

    protected fun near(player: Player): List<Int> {
        val at = StarNumber(player.state.here.star).square
        val here = with(player.state.here) { Place(x, y, z) }
        return (-2..2).flatMap { x -> (-2..2).map { y -> Square(at.x + x, at.y + y) } }
            .flatMap { square -> List(player.galaxy.count(square)) { player.galaxy.facts(StarNumber(square, it)) } }.filterNotNull()
            .filter { it.number.bits != player.state.here.star && player.rules.reach.measure(player.state.ship, player.galaxy.distance(it.place, here)).isPossible }
            .sortedBy { player.galaxy.distance(it.place, here) }.map { it.number.bits }
    }

    protected companion object {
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
