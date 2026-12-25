package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.trade.Ports

/** Ships of others with drive, fuel, guns and load, as their kind has them (el2m11:2085). */
class Shipyard(private val state: State, private val ports: Ports) {
    private val dice = state.dice
    private val tables = state.program["el2m11"]
    private val template = SpaceObject(tables.copy(TEMPLATE, SpaceObject.SIZE), 0, 0)

    private fun callIt(ship: SpaceObject, kind: Int) {
        val seed = dice.raw()
        ship.seed = seed.rotateLeft(16)
        (state.names.of(kind, seed) + 0).copyInto(ship.bytes, 0xF6)
    }

    /** A new ship, or with [model] a copy of [source]; null when there is no room. */
    fun make(kind: Int, source: SpaceObject = template, model: Int? = null): SpaceObject? {
        val ship = state.add(0x4F, source, model ?: ports.chosen(kind)) ?: return null
        ship.mover = ANOTHERS
        ship.owner = kind
        callIt(ship, tables.u8(0x35F + kind))
        equip(ship, kind)
        return ship
    }

    /** What is left of the room, in tonnes, and what is fitted, its halves the other way round. */
    private var free = 0
    private var fitted = 0

    /** el2m11:20e8. A rank decides how good it all is. */
    private fun equip(ship: SpaceObject, kind: Int) {
        var rank = dice.raw() and 0xFFFF
        if (kind == POLICE) {
            ship.seed = 0
            rank = state.here.population shl 8 and 0xFFFF
        }
        if (kind == Ports.A_TARGET) rank = 0xFFFF
        free = ship.room
        fitted = 0
        chooseDrive(ship, kind, rank)
        ship.put16(0xF2, 0)
        ship.put16(0xF4, tables.u8(0x350 + ship.drive) shl 8)
        val fuel = minOf(tables.u8(0x2FD + ship.drive), free)
        ship.fuelTonnes = fuel
        free -= fuel
        ship.put8(0xA8, hull(kind))
        val load = (minOf(s16(free), 0x12C) and 0xFFFF).let { if (kind == Ports.TRADER) it shr 2 else it } shr 2
        val shields = dice.below(dice.below((load.toUInt() * rank.toUInt() shr 16).toInt())) shl 2
        free = free - shields and 0xFFFF
        ship.shieldMost = shields shl 4
        if (free >= 2) {
            val chance = dice.below(rank)
            if (chance >= 0x4000) {
                fitted = fitted or if (chance >= 0xC000) MILITARY else SHIELDS
                free -= 2
            }
        }
        if (free != 0) {
            guns(ship, kind, rank)
            fitted = fitted or 0x4000
            val more = minOf((tables.u16(0x30C + 2 * kind).toUInt() * free.toUInt() shr 16).toInt(), 0xAF)
            ship.fuelTonnes += more
            free -= more
        }
        ship.room = free
        ship.fitted = fitted.rotateLeft(16)
    }

    private fun chooseDrive(ship: SpaceObject, kind: Int, rank: Int) {
        val both = state.flightWord(ship.model, 0x14)
        if (both and 0x8000 == 0) {
            var drive = both and 0xFF
            if (kind == FOLLOWS || rank >= 0xF000) {
                drive = both shr 8
                if (kind != Ports.TRADER) {
                    free--
                    fitted = SAFE
                }
            } else if (rank >= 0xC000) drive = both shr 8
            ship.drive = drive
            free -= tables.u16(0x2E1 + 2 * drive)
        }
        free = free and 0xFFFF
    }

    /** el2m11:22d0: the hull's thickness: its number. */
    private fun hull(kind: Int): Int {
        val share = dice.below(0x33) + tables.u8(0x326 + kind) and 0xFF shl 8
        val wanted = (share.toUInt() * free.toUInt() shr 16).toInt()
        var n = 1
        while (wanted > tables.u16(0x33C + 2 * n)) n++
        free = free - tables.u16(0x33A + 2 * n) and 0xFFFF
        return tables.u8(0x332 + n)
    }

    private fun guns(ship: SpaceObject, kind: Int, rank: Int) {
        for (n in dice.below(state.flightWord(ship.model, 0x12) + 1) - 1 downTo 0) {
            ship.put8(0xAC + n, tables.u8(0x2D1 + (rank shr 12)))
            free--
            if (free == 0) return
        }
        if (dice.below(rank) >= 0x800) {
            free--
            fitted = fitted or 4
        }
        if (rank >= 0xFC00 && free >= 4 && kind != POLICE) {
            free -= 4
            fitted = fitted or 0x400
        }
    }

    private companion object {
        const val TEMPLATE = 0x1B3
        const val FOLLOWS = 8
        const val POLICE = 0x0A
        const val SAFE = 0x100
        const val MILITARY = 0x80
        const val SHIELDS = 8
    }
}
