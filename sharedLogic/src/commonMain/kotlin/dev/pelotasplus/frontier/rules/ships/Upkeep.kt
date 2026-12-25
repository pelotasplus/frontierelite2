package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Laws
import kotlin.math.abs

/** Fuel, shields and clocks of a ship (main:1f0d). */
class Upkeep(private val state: State, private val laws: Laws) {
    /** main:2048: the next tonne out of the hold, or the engines stop. */
    private fun tankIsEmpty(ship: SpaceObject) {
        ship.tank = 0
        if (ship === state.ship) {
            if (ship.fitted and AUTOMATIC_PUMP != 0) {
                val hold = state.hold
                val isMilitary = ship.drive >= FIRST_MILITARY
                val fuel = if (isMilitary) Hold.MILITARY_FUEL else Hold.HYDROGEN
                if (hold.goods[fuel] != 0) {
                    hold.add(fuel, -1)
                    if (isMilitary) hold.add(Hold.RADIOACTIVE, 1) else hold.used--
                    ship.tank = A_TONNE
                    return
                }
            }
            if (!state.notes.isTankEmpty) {
                state.notes.isTankEmpty = true
                state.say(EMPTY)
            }
        } else if (ship.fuelTonnes != 0) {
            ship.fuelTonnes--
            ship.tank = A_TONNE
            return
        }
        ship.pushes = IntArray(6)
    }

    /** main:2032: [amount] is counted so that a tonne has 20000000h. */
    fun burn(ship: SpaceObject, amount: Long) {
        val left = ship.tank.toUInt().toLong() - amount
        ship.tank = left.toInt()
        if (left <= 0) tankIsEmpty(ship)
    }

    /** What the engines burn in this time. */
    private fun used(ship: SpaceObject, units: Int): Long {
        val total = ship.push.sumOf { abs(it) } and 0xFFFF
        return (total * state.mass(ship.model) ushr 9 and 0xFFFF).toLong() * units
    }

    /** main:1f0d, slot 01d4: shields and hull grow back, clocks run down, fuel burns. What it burnt. */
    fun upkeep(ship: SpaceObject, time: Int): Long {
        val units = time and 0xFFFF
        val fitted = ship.fitted
        val most = ship.shieldMost
        if (ship.shield != most) {
            val more = (units * most and 0xFFFF) shr 5
            ship.shield = minOf(ship.shield + (if (fitted and SHIELD_BOOSTER != 0) more else more shr 1) and 0xFFFF, most)
        }
        if (fitted and HULL_REPAIR != 0) {
            val whole = state.mass(ship.model) shl 2 and 0xFFFF
            if (whole != ship.hull) ship.hull = minOf(ship.hull + units and 0xFFFF, whole)
        }
        if (ship.smokes != 0) ship.smokes = maxOf(ship.smokes - (units and 0xFF), 0)
        if (ship.shinesFor != 0) {
            val left = ship.shinesFor - (units and 0xFF)
            ship.shinesFor = maxOf(left, 0)
            if (left <= 0) ship.shows = ship.shows and 0x9F
        }
        if (ship.heat != 0) {
            val fall = units shl 10 and 0xFFFF
            ship.heat = maxOf(ship.heat - if (fitted and COOLER != 0) fall shl 2 and 0xFFFF else fall, 0)
        }
        return used(ship, units).also { burn(ship, it) }
    }

    /**
     * el2m11:1557: the same for all that fly. ORIGINAL BUG: the clock to the next look for a nearer body goes down by the low
     * byte of the fuel that was burnt, not by the time.
     */
    internal fun common(ship: SpaceObject, units: Int) {
        val left = upkeep(ship, units).toInt() and 0xFF
        val look = ship.lookIn - left
        ship.lookIn = look
        if (look >= 0) return
        laws.changeParent(ship)
        ship.lookIn = 0x13
    }

    private companion object {
        const val COOLER = 1
        const val AUTOMATIC_PUMP = 2
        const val SHIELD_BOOSTER = 1 shl 28
        const val HULL_REPAIR = 1 shl 31
        const val FIRST_MILITARY = 0x0A
        const val A_TONNE = 0x20000000
        const val EMPTY = 0x98F0
    }
}
