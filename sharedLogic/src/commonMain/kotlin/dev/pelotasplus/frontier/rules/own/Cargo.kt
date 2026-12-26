package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.ships.Loose
import dev.pelotasplus.frontier.texts.Values

/** What the player does with the cargo by hand (el2m14). */
class Cargo(private val state: State) {
    private val tables = state.program["el2m14"]
    private val hold = state.hold

    /**
     * el2m14:1aaa: a tonne goes overboard, in free flight only. The text that is said; null when there is none of it, which the pages
     * do not offer. ORIGINAL BUG: without room among the things the tonne is gone all the same.
     */
    fun jettison(good: Int): Int? {
        if (state.world.state != Doing.BY_HAND) return NOT_HERE.also { state.say(it) }
        if (hold.goods[good] == 0) return null
        hold.add(good, -1)
        hold.used--
        state.say(OVERBOARD, values = Values(a = Damage.GOODS + good))
        val ship = state.ourShip ?: state.ship
        state.add(0x0F, ship, Loose.CARGO)?.let { piece ->
            val what = tables.u8(AS_CARGO + good)
            piece.put16(0x74, what)
            (state.texts.raw(Damage.GOODS + what) + 0).copyInto(piece.bytes, NAME)
            piece.mover = ANOTHERS
            piece.order = Order.DRIFTING
            val up = ship.column(UP)
            piece.speed = sum(piece.speed, IntArray(3) { (up[it] shl 15) + (state.dice.raw() shr 1) shr 0x17 })
            val size = -ship.s16(RADIUS)
            piece.putPlaces(0x2C, piece.place + LongArray(3) { 2L * s16(up[it] * size shl 1 shr 16) })
            state.sounds.effect(Effect.LEAVES)
        }
        state.events(THROWN_OUT, state.ship)
        return OVERBOARD
    }

    /** el2m14:17b9: a tonne out of the hold into the tank; a military drive burns another fuel and leaves rubbish. The text that is said, or null. */
    fun refuel(): Int? {
        val ship = state.ourShip ?: state.ship
        val drive = ship.drive
        if (drive >= FIRST_MILITARY) {
            if (hold.goods[Hold.MILITARY_FUEL] == 0) return null
            hold.add(Hold.MILITARY_FUEL, -1)
            hold.add(Hold.RADIOACTIVE, 1)
        } else {
            if (hold.goods[Hold.HYDROGEN] == 0) return null
            hold.add(Hold.HYDROGEN, -1)
            hold.used--
        }
        state.notes.isTankEmpty = false
        ship.pushes = state.cockpit.pushes.toArray()
        val most = tables.u8(TANKS + drive) shl 24
        val fuel = ship.tank + A_TONNE
        val isFull = fuel ushr 16 >= most ushr 16
        ship.tank = if (isFull) most else fuel
        return if (isFull) TANK_FULL.also { state.say(it) } else null
    }

    private companion object {
        const val AS_CARGO = 0x1196
        const val TANKS = 0x1187
        const val NAME = 0xF6
        const val RADIUS = 0x110
        const val FIRST_MILITARY = 0x0A
        const val A_TONNE = 0x20000000
        const val THROWN_OUT = 0x11
        const val NOT_HERE = 0x9C2D
        const val OVERBOARD = 0x9C2C
        const val TANK_FULL = 0x99CC
    }
}
