package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.screens.Key

/** Fights: ships that shoot at us, many of them with missiles, the bomb, a wreck close by, and the police. */
internal class Battles(program: Program, scenery: Scenery, private val ear: Ear? = null) : Played(program, scenery, ear) {
    /** The ships of this fight; others may hunt us as well. */
    private var ours = emptyList<SpaceObject>()

    fun measure() {
        repeat(2) { isOutside ->
            fight(ships = 3)
            if (isOutside == 1) look(Look.OUTSIDE)
            fought(if (isOutside == 1) "three hunters from outside" else "three hunters ahead")
        }
        fight(ships = 8)
        state.world.target = ours.last().slot
        for (pylon in 1..4) {
            Fields(state.ship.bytes).words(PYLONS, 2)[(pylon - 1) / 2] = 0x8383
            state.cockpit.armed = pylon
            press(MISSILE)
        }
        check(state.things.any { it.flag != 0 && it.of(ORDER) == A_MISSILE }) { "no missile" }
        fought("eight ships and missiles")
        fight(ships = 5)
        Fields(state.ship.bytes).longs(FITTED, 1).let { it[0] = it[0] or (1 shl A_BOMB) }
        for (ship in ours) ship.set(HULL, 1)
        press(BOMB)
        check(state.things.any { it.flag != 0 && it.of(ORDER) == A_CLOUD }) { "nobody was hit" }
        fought("the bomb")
        fight(ships = 1, metres = 300)
        ours.single().set(HULL, 1)
        go(3, SPACE)
        check(state.things.any { it.flag != 0 && it.of(ORDER) == A_CLOUD }) { "no wreck" }
        fought("a wreck close by")
        policeOverTown()
    }

    /** Five ships that shoot, and a tune. */
    fun withMusic(tune: Int) {
        fight(ships = 5)
        checkNotNull(ear).box.slots.tune(tune)
        fought("five hunters with tune $tune")
        check(state.files.tune == tune && ear.sum != 0f) { "it was silent" }
    }

    /** The first shot of the day before a town, and whom it sends. */
    private fun policeOverTown() {
        start(MARS)
        press(Key.F4, LAUNCH)
        go(20)
        press(ENGINE)
        go(40)
        go(1, SPACE)
        var most = 0
        while (state.law.policeOut == 0) {
            check(most++ < 5000) { "no police" }
            spare()
            go()
        }
        fought("the police over a town")
    }

    private fun fight(ships: Int, metres: Int = 900) {
        start(LAVE)
        press(Key.F4, LAUNCH)
        go(20)
        press(ENGINE)
        var most = 0
        while (state.world.state != Doing.BY_HAND) {
            check(most++ < 5000) { "no flight" }
            go()
        }
        ours = List(ships) { hunter(metres + 200 * it) }
        look(Look.AHEAD)
    }

    /** Another of our own ship, so far ahead of us, which comes after us. */
    private fun hunter(metres: Int): SpaceObject {
        val ship = checkNotNull(state.add(0x4F, state.ship, state.ship.model)) { "no room" }
        val nose = Fields(ship.bytes).words(0, 9)
        val place = Fields(ship.bytes).longs(PLACE, 6)
        for (n in 0..2) {
            val old = (place[n].toLong() and 0xFFFFFFFFL) or (place[n + 3].toLong() shl 32)
            val new = old + metres * 1000L * nose[3 * n + 2].toShort() / 0x7FFF
            place[n] = new.toInt()
            place[n + 3] = (new shr 32).toInt()
        }
        ship.set(MOVER, OTHERS)
        ship.set(OWNER, HUNTER)
        ship.set(GOAL, state.ship.slot)
        ship.set(ORDER, NEW_AIM)
        ship.set(GUN, BEAM)
        return ship
    }

    private fun look(way: Int) {
        while (state.world.look != way) press(Key.F1)
    }

    /** Nobody is lost while it is measured. */
    private fun spare() = Fields(state.ship.bytes).words(HULL, 1).set(0, 30_000)

    private fun fought(name: String) = report(name, LongArray(60) {
        spare()
        timed()
    })

    private fun SpaceObject.of(at: Int) = bytes[at].toInt() and 0xFF
    private fun SpaceObject.set(at: Int, value: Int) {
        bytes[at] = value.toByte()
        if (at == HULL) bytes[at + 1] = 0
    }

    private companion object {
        // Where it stands in a thing: of a place first the three lower halves.
        const val PLACE = 0x2C
        const val MOVER = 0x5E
        const val FITTED = 0x9E
        const val GUN = 0xA8
        const val PYLONS = 0xAC
        const val HULL = 0xB8
        const val GOAL = 0xD2
        const val ORDER = 0xD3
        const val OWNER = 0xEC

        const val OTHERS = 0x0B
        const val HUNTER = 0xFB
        const val NEW_AIM = 0x14
        const val A_MISSILE = 0x44
        const val A_CLOUD = 0x64
        const val BEAM = 0x9A
        const val A_BOMB = 0x1A
        const val SPACE = 0x39
        const val MISSILE = 'm'.code
        const val BOMB = 'b'.code
    }
}
