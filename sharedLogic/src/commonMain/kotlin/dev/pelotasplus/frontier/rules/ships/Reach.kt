package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.Place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*

/** What a drive can do: hundredths of a light year in [farthest] and [reach], tonnes of [fuel]. [reach] is told of our ship only. */
class Range(val isPossible: Boolean, val farthest: Int, val time: Int, val reach: Int?, val fuel: Int)

/** Hyperspace: how far (el2m16). */
class Reach(private val state: State, private val galaxy: Galaxy) {
    private val code = state.program["el2m16"]

    /** A division of the 386: when the result does not fit, the game goes on with the low word as it was. */
    private fun longDiv(value: Int, by: Int) = if (value ushr 16 < by) (value.toUInt() / by.toUInt()).toInt() else value and 0xFFFF

    /** el2m16:0134: can this ship jump [away] hundredths of a light year; [isTaken] burns the fuel. */
    fun measure(ship: SpaceObject, away: Int, isTaken: Boolean = false): Range {
        val mass = state.mass(ship.model)
        val drive = ship.drive
        val farthest = s16(longDiv(code.i32(0xA3 + 8 * drive), mass))
        if (away == 0 || farthest.toUInt() < away.toUInt()) return Range(false, farthest, away, 0, 0xFFFF)
        val weight = mass * (away and 0xFFFF)
        // Here the original divides by nought: no ship is so heavy.
        if (weight ushr 16 >= PER_FUEL) return Range(false, farthest, away, 0, 0xFFFF)
        val fuel = (weight.toUInt() / PER_FUEL.toUInt()).toInt() + 1
        val time = 7 * longDiv((away shl 16 or if (away and 0x8000 != 0) 0xFFFF else 0) - 1, farthest and 0xFFFF)
        if (!state.isOurs(ship.number)) {
            if (fuel and 0xFF > ship.fuelTonnes) return Range(false, farthest, time, 0, fuel)
            if (isTaken) ship.fuelTonnes -= fuel and 0xFF
            return Range(true, farthest, time, null, fuel)
        }
        val hold = state.hold
        val isMilitary = drive >= FIRST_MILITARY
        val tank = if (isMilitary) Hold.MILITARY_FUEL else Hold.HYDROGEN
        var left = hold.goods[tank] and 0xFFFF
        if (fuel > left) return Range(false, farthest, time, 0, fuel)
        if (isTaken) {
            left -= fuel
            hold.add(tank, -fuel)
            if (isMilitary) hold.add(Hold.RADIOACTIVE, fuel) else hold.used -= fuel
        }
        return Range(true, farthest, time, minOf(longDiv(PER_FUEL * left, mass), farthest and 0xFFFF), fuel)
    }

    /** el2m11:2307: four tries for an inhabited star in reach, two next door and two in this square. Then the ship knows where to and how long. */
    fun pick(ship: SpaceObject): Boolean {
        val here = StarNumber(state.here.star)
        for (way in intArrayOf(1, 1, 0, 0)) {
            val star = galaxy.near(here, way, state.dice) ?: continue
            ship.nextStar = star.bits
            if (galaxy.knownFor(star).people <= FEW) continue
            val place = galaxy.facts(star)?.place ?: continue
            val found = measure(ship, galaxy.distance(place, with(state.here) { Place(x, y, z) }), true)
            if (!found.isPossible) continue
            ship.farthest = found.farthest
            ship.jumpTime = found.time
            return true
        }
        return false
    }

    /** DS:20e5: how far the ship can jump, as the panel and the maps show it. */
    var shown by state.data.u16(0x20E5)

    /** el2m03:3b8e: it is worked out again when the load has changed. */
    fun lookAgain() { shown = checkNotNull(measure(state.ship, 1).reach) }

    private companion object {
        const val PER_FUEL = 0x4E21
        const val FIRST_MILITARY = 0x0A
        const val FEW = 3
    }
}
