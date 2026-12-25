package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.State

/** Places by chance at some distance from the middle of a system. */
class Afar(private val state: State, private val orbits: Orbits) {
    /** What the original's stack pointer is there: a part of the places that are very far. */
    internal var stackPointer = STACK

    /** el2math3:258f: it stands still there. ORIGINAL BUG: for an [exponent] above 3dh the low halves of the place are what the registers held. */
    fun put(thing: SpaceObject, axis: Int, exponent: Int) {
        val tilt = state.dice.raw() and 0xFFFF
        val angle = state.dice.second
        val signed = s16(axis)
        val place = orbits.around(tilt, angle, signed, minOf(exponent, MOST)).first
        if (exponent > MOST) {
            val across = state.numbers.direction(tilt, angle ushr 16 and 0xFFF0)
            val low = intArrayOf(across[2] * signed, (across[2] shl 16) or (across[1] and 0xFFFF), (signed shl 16) or stackPointer)
            for (i in 0..2) {
                val high = ((2 * place[i]) shr 32).toInt() shl exponent - MOST - 1
                place[i] = (high.toLong() shl 32) or low[i].toUInt().toLong()
            }
        }
        thing.putPlaces(0x2C, place)
        thing.put16s(0x8A, IntArray(3))
    }

    internal companion object {
        private const val MOST = 0x3D
        const val STACK = 0xF9F2
    }
}
