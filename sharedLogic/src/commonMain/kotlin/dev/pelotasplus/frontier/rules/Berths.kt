package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.spread
import dev.pelotasplus.frontier.galaxy.SpaceObject

/** The berths of a station (el2m07:15c3). */
internal class Berths(program: Program) {
    private val code = program["el2m07"]

    /** The berth the ship has, or the highest free one, which is its own from now on; null when all are taken. */
    fun take(station: SpaceObject, ship: Int): Int? {
        val berth = (station.u16(LAST) downTo 0).firstOrNull { station.u8(WHO + it).let { who -> who == ship || who == 0 } } ?: return null
        station.put8(WHO + berth, ship)
        return berth
    }

    /** Where a berth is, from the middle of the station; in space all are its middle. */
    fun place(station: SpaceObject, berth: Int): LongArray {
        if (station.u8(FLAGS) and ON_THE_GROUND == 0) return longArrayOf(0, 0, -1)
        val list = when (station.u16(LAST)) {
            1 -> TWO
            3 -> FOUR
            else -> SIX
        } + 8 * berth
        val out = spread(station.axes, code.s16(list), code.s16(list + 2), code.s16(list + 4))
        return LongArray(3) { (out[it] shr 6).toLong() }
    }

    private companion object {
        const val LAST = 0xA4
        const val WHO = 0xA6
        const val FLAGS = 0x118
        const val ON_THE_GROUND = 0x40
        const val TWO = 0x443
        const val FOUR = 0x451
        const val SIX = 0x46F
    }
}
