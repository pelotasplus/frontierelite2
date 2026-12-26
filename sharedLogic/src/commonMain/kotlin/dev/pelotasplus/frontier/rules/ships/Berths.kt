package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*

/** What the door of a station does (+ 9fh). */
internal object Door {
    const val SHUT = 0
    const val SHUTTING = 1
    const val MOVING = 2
    const val IN_USE = 3
    const val OPEN = 0xFE
    const val OPENING = 0xFF
}

/** A berth that a station gives: whether it was not the ship's before, and its [place] from the middle. */
class Berth(val isNew: Boolean, val place: IntArray)

/** The berths and the door of a station (el2m07). Everybody waits for a turn. */
class Berths(private val state: State) {
    private val code = state.program["el2m07"]

    /** el2m07:15c3: the berth the ship has, or the highest free one, which is its own from now on; null when all are taken. */
    fun take(station: SpaceObject, ship: Int): Int? = find(station, ship)?.also { station.put8(WHO + it, ship) }

    private fun find(station: SpaceObject, ship: Int) =
        (station.u16(LAST) downTo 0).firstOrNull { station.u8(WHO + it).let { who -> who == ship || who == 0 } }

    /** Where a berth is, from the middle of the station; in space all are its middle. */
    fun place(station: SpaceObject, berth: Int): IntArray {
        if (station.traits and Trait.INSIDE == 0) return intArrayOf(0, 0, -1)
        val list = when (station.u16(LAST)) {
            1 -> TWO
            3 -> FOUR
            else -> SIX
        } + 8 * berth
        return station.outwards(code.s16(list), code.s16(list + 2), code.s16(list + 4)).let { out -> IntArray(3) { out[it] shr 6 } }
    }

    /**
     * el2m07:1996: where a ship is put that comes out of a station or a base, from its middle; [n] from 0 to 3. ORIGINAL BUG: beside a station in
     * space the place does not turn with it.
     */
    fun startingPlace(station: SpaceObject, n: Int): IntArray {
        val list = 8 * n + if (station.traits and Trait.INSIDE != 0) when (station.u16(LAST)) {
            0 -> START_ONE
            1 -> START_TWO
            3 -> START_FOUR
            else -> START_SIX
        } else if (station.traits and Trait.ON_THE_GROUND != 0) START_ON_THE_GROUND else START_IN_SPACE
        val x = code.s16(list)
        val y = code.s16(list + 2)
        val z = code.s16(list + 4)
        if (list - 8 * n == START_IN_SPACE) return intArrayOf(x, y, 4 * z)
        return station.outwards(x, y, z).let { out -> IntArray(3) { out[it] shr 6 } }
    }

    internal fun reserve(ship: Int, station: SpaceObject): Berth? {
        val berth = find(station, ship) ?: return null
        val isNew = station.u8(WHO + berth) != ship
        take(station, ship)
        if (state.isOurs(ship)) state.world.pad = berth
        return Berth(isNew, place(station, berth))
    }

    /** el2m07:17bf: may it dock? */
    fun clearance(ship: SpaceObject, station: SpaceObject): Berth? {
        val isOurs = state.isOurs(ship.number)
        fun say(text: Int) {
            if (!isOurs) return
            if (text == YOURS && state.preferences.hasMusicForDocking && state.files.tune != Tune.DOCKING) state.sounds.tune(Tune.DOCKING)
            state.sayFrom(station, text, b = state.world.pad + 1)
        }
        if (isOurs && (state.law.fine.toUInt() >= MOST_FINE || state.law.trust == 0)) return null.also { say(REFUSED) }
        if (!openDoor(station, ship.number)) return null.also { say(DOOR_BUSY) }
        val berth = reserve(ship.number, station)
        if (berth == null) door(station, Door.SHUT)
        say(if (berth == null) FULL else if (berth.isNew) YOURS else AGAIN)
        return berth
    }

    // ------------------------------------------------------------- the door

    internal fun door(station: SpaceObject, now: Int, who: Int = 0, patience: Int = 0) {
        station.put8(DOOR, now)
        station.put8(TURN, who)
        station.put16(PATIENCE, patience)
    }

    /** el2m07:1787: is it this ship's turn? Then the door opens. */
    internal fun openDoor(station: SpaceObject, ship: Int): Boolean {
        val now = station.u8(DOOR)
        if (now != Door.SHUT && now != Door.SHUTTING && station.u8(TURN) != ship) return false
        door(station, Door.OPENING, ship, LONGEST)
        return true
    }

    /** el2m07:1712. */
    fun leave(station: SpaceObject, slot: Int) {
        (station.u16(LAST) downTo 0).firstOrNull { station.u8(WHO + it) == slot }?.let { station.put8(WHO + it, 0) }
        door(station, Door.SHUTTING)
    }

    /** el2m07:1746: through the door; only the ship whose turn it is. */
    internal fun dock(station: SpaceObject, slot: Int): Boolean {
        if (station.u8(TURN) != slot) return false
        station.put8(DOOR, Door.IN_USE)
        station.put16(PATIENCE, LONGEST)
        return true
    }

    /**
     * el2m01:025e, entry 6 of module 1. ORIGINAL BUG: when the time of the player's autopilot runs out, 20h goes into the
     * station's own + 0d3h, not into the ship's, so nothing starts again.
     */
    fun stationClock(slot: Int, units: Int) {
        val station = state.things[slot]
        if (station.u16(PATIENCE) != 0) {
            val left = station.u16(PATIENCE) - (units and 0xFFFF)
            station.put16(PATIENCE, maxOf(left, 0))
            if (left <= 0) {
                val who = station.u8(TURN)
                if (state.isOurs(who)) {
                    if (state.world.state == Doing.AUTOPILOT) station.order = Order.START
                    state.sayFrom(station, TOO_LATE)
                }
                leave(station, who)
            }
        }
        if (station.traits and Trait.ON_THE_GROUND != 0 && station.farness < state.things[state.here.town].farness) state.here.town = slot
    }

    internal companion object {
        const val DOOR = 0x9F
        const val TURN = 0xA0
        const val LAST = 0xA4
        const val WHO = 0xA6
        const val PATIENCE = 0xAE
        private const val TWO = 0x443
        private const val FOUR = 0x451
        private const val SIX = 0x46F
        private const val START_TWO = 0x5BB
        private const val START_FOUR = 0x5D9
        private const val START_SIX = 0x5F7
        private const val START_ONE = 0x615
        private const val START_IN_SPACE = 0x633
        private const val START_ON_THE_GROUND = 0x651
        private const val LONGEST = 0xE10
        private const val MOST_FINE = 0x2710u
        private const val DOOR_BUSY = 0x98A0
        private const val FULL = 0x98A1
        private const val REFUSED = 0x98A2
        private const val YOURS = 0x98A3
        private const val AGAIN = 0x98A5
        private const val TOO_LATE = 0x98A6
    }
}
