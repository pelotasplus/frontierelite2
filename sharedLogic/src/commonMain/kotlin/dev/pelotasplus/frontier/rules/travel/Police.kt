package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Door
import dev.pelotasplus.frontier.texts.Values

/** Offences, who saw them, and the ships that a station sends for them (el2m15). */
class Police(private val state: State, private val traffic: Traffic, private val berths: Berths) {
    private val law = state.law
    private val tables = state.program["el2m15"]
    private val seen = Seen(state)

    /**
     * el2m15:07d4: the nearest station, when it or a ship of the police is near enough; null when nobody saw it. One a little further away
     * sees it now and then.
     */
    private fun witness(near: Int): SpaceObject? {
        seen.far = NOWHERE
        seen.stationFar = NOWHERE
        seen.who = 0
        seen.station = null
        var station: SpaceObject? = null
        for (thing in state.things.reversed()) {
            if (thing.flag == 0 || thing.flag and State.PASSING != 0) continue
            val far = thing.farness
            if (thing.mover == A_BODY && thing.traits and Trait.STATION != 0) {
                if (far <= seen.stationFar) {
                    station = thing
                    seen.station = thing
                    seen.stationFar = far
                }
            } else if (thing.mover != ANOTHERS || thing.owner != POLICE) continue
            if (far <= seen.far) {
                seen.who = thing.slot
                seen.far = far
            }
        }
        if (station == null) return null
        val beyond = (seen.far - near).toByte()
        return if (beyond <= 0 || s16(near) > EVERYWHERE || state.dice.raw() and 7 > beyond) station else null
    }

    /** el2m15:08b3. [station] is the one that speaks where no witness is asked for. Was it noted? */
    fun note(number: Int, station: SpaceObject? = null): Boolean {
        val kind = KINDS + 8 * number
        val credits = tables.s16(kind + 2)
        val follows = tables.u16(kind + 4)
        val speaks = if (follows and NEEDS_A_WITNESS != 0) witness(tables.u16(kind + 6) + state.here.police and 0xFFFF) ?: return false else station
        state.policeStation = speaks
        val before = law.fine
        val after = before.toLong() + 10 * credits
        if (after == after.toInt().toLong()) law.fine = after.toInt()
        val whose = law.allegiance
        law.records[whose] = minOf((law.records[whose] and 0xFFFF) + tables.u16(kind), 0xFFFF)
        state.status.offences[whose] = state.status.offences[whose] or (1 shl number)
        if (follows and SAYS != 0 && speaks != null) {
            state.cockpit.speaker = speaks.number
            state.say(if (before != 0) MORE_FINE else FIRST_FINE, values = Values(b = OFFENCES + number, c = credits), sender = speaks.name)
            state.sounds.effect(Effect.CALL)
        }
        if (follows and CALLS_THEM != 0) {
            law.isPoliceCalled = true
            if (state.preferences.hasMusicInFights) state.sounds.tune(Tune.ANY_OF_SIX) else state.sounds.endTune()
        }
        return true
    }

    /**
     * el2m15:0a3f, in the slow part of a pass while they are called: the station that noted the offence sends what it has, four at once from
     * its hangar, or one now and then.
     */
    fun comes() {
        if (law.policeOut != 0) return
        val station = state.policeStation ?: return
        val left = station.u16(LEFT)
        if (station.traits and Trait.INSIDE != 0) {
            if (station.u16(TIME) == 0) law.policeOut = 1
            else if (state.dice.raw() and 0xFFFF < NOW_AND_THEN) {
                station.put16(LEFT, left - 1)
                if (s16(left - 1) < 0) {
                    law.policeOut = COUNTS_DOWN
                    noMore(station)
                } else comesOut(station, state.dice.below(MOST), Order.FOLLOW)
            }
        } else if (s16(left) <= 0) {
            station.put8(Berths.DOOR, Door.SHUTTING)
            noMore(station)
        } else if (station.u8(Berths.DOOR) != Door.SHUT) {
            if (station.u8(Berths.TURN).let { it == 0 || state.isOurs(it) }) berths.door(station, Door.SHUTTING)
        } else {
            for (n in MOST - 1 downTo 0) {
                comesOut(station, n, Order.WAIT_LAUNCH)
                station.put16(LEFT, station.u16(LEFT) - 1)
                if (station.u16(LEFT) == 0) break
            }
            station.put8(Berths.DOOR, Door.OPENING)
            law.policeOut = 1
            station.put16(TIME, 0)
        }
    }

    private fun noMore(station: SpaceObject) {
        law.isPoliceCalled = false
        station.put16(LEFT, 0)
    }

    /**
     * el2m15:0afd. Without room for the ship the station keeps it. ORIGINAL BUG, 0c2d: the third part of the speed is made of the first number
     * again.
     */
    private fun comesOut(station: SpaceObject, n: Int, now: Int) {
        val ship = traffic.beside(Traffic.OF_POLICE, berths.startingPlace(station, n), now)
        if (ship == null) {
            station.put16(LEFT, station.u16(LEFT) + 1)
            return
        }
        val isOnTheGround = station.traits and Trait.ON_THE_GROUND != 0
        if (isOnTheGround) {
            ship.putPlaces(0x2C, ship.place + station.place)
            station.bytes.copyInto(ship.bytes, 0, 0, 0x12)
            ship.space = station.space
            ship.turning = station.turning
        } else {
            ship.space = station.number
            ship.turning = 0xFF
        }
        val turned = ship.axes
        val speed = IntArray(3)
        if (station.traits and Trait.INSIDE != 0 || !isOnTheGround) for ((i, k) in intArrayOf(2, 5, 2).withIndex()) speed[i] = turned[k] shr 5
        if (isOnTheGround) for (i in 0..2) speed[i] += turned[3 * i + 1] shr 6
        ship.speed = IntArray(3) { s16(speed[it]) }
    }

    /** el2m15:0cb2, each pass while they are out: for how long. When that is over the station may send more. */
    fun counts() {
        val station = state.policeStation ?: return
        val step = state.world.step.toUInt().toLong() shr 2
        val isDown = law.policeOut and 0x80 != 0
        val now = station.u16(TIME) + if (isDown) -step else step
        if (if (isDown) now < 0 else now >= 0xFFFF) law.policeOut = 0
        station.put16(TIME, now.coerceIn(0, 0xFFFF).toInt())
    }

    /** DS:5181 to 5188: how far the nearest witness and the nearest station are, and who they are. */
    private class Seen(state: State) {
        var far by state.data.s8(0x5181)
        var stationFar by state.data.s8(0x5182)
        var who by state.data.u8(0x5183)
        var station by state.world.pointer(0x5185)
    }

    private companion object {
        const val KINDS = 0x6C5
        const val CALLS_THEM = 1
        const val SAYS = 2
        const val NEEDS_A_WITNESS = 4
        const val NOWHERE = 0x7F
        const val EVERYWHERE = 0x32
        const val POLICE = 0x0A
        const val FIRST_FINE = 0x9E00
        const val MORE_FINE = 0x9E01
        const val OFFENCES = 0x9E02
        /** How many policemen a station still has, and for how long they have been out. */
        const val LEFT = 0xB2
        const val TIME = 0xB4
        const val MOST = 4
        const val NOW_AND_THEN = 0x4000
        const val COUNTS_DOWN = 0xFF
    }
}
