package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.model.cross
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.draw.view.half
import dev.pelotasplus.frontier.draw.view.root
import dev.pelotasplus.frontier.draw.view.unit
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.divided
import kotlin.math.abs

/** What a ship does on the round thing it is in the space of (code2:35b3). */
internal class Ground(private val numbers: Numbers, private val shapes: Shapes) {
    /** Lifts a ship that is in the ground onto it, and sets it upright. Whether it touched the ground. */
    fun settle(ship: SpaceObject, on: SpaceObject): Boolean {
        val place = ship.place
        val radius = on.i32(RADIUS).toUInt().toLong() or (on.u16(RADIUS + 4).toLong() shl 32)
        val reach = radius + ship.i32(HULL_RADIUS).toUInt().toLong()
        // As many bits of 31 as the largest of the numbers leaves.
        val bits = 64 - (radius or abs(place[0]) or abs(place[1]) or abs(place[2])).countLeadingZeroBits()
        fun fitted(v: Long) = (if (bits > 31) v shr bits - 31 else v shl 31 - bits).toInt()
        val near = IntArray(3) { fitted(place[it]) }
        val away = near.sumOf(::half)
        if (away.toUInt() >= half(fitted(reach)).toUInt() + 1u) return false
        upright(ship, place, near)
        ship.putPlaces(PLACE, raised(ship, on, near, root(away shl 1)))
        for (at in SPEED..SPEED + 8 step 4) ship.put32(at, 0)
        return true
    }

    private fun upright(ship: SpaceObject, place: LongArray, near: IntArray) {
        var up = IntArray(3) { near[it] shr 16 }
        if (ship.u16(WHEELS) == 0xFFFF && (SPEED..SPEED + 8 step 4).sumOf { abs(ship.i32(it)) } <= GENTLE) {
            val shift = fit(place[0], place[1], place[2])
            val level = numbers.unit(IntArray(3) { s16((place[it] shr shift).toInt()) })
            val own = ship.column(UP)
            if ((own[0] * level[0] + own[1] * level[1] + own[2] * level[2] shl 1) ushr 16 >= UPRIGHT) up = level
        }
        // The axes are made square (code2:0078) with up as the one that stays.
        val left = ship.column(RIGHT).let { r -> numbers.unit(IntArray(3) { s16(-r[it]) }) }
        val top = numbers.unit(up)
        val ahead = numbers.unit(cross(top, left))
        ship.column(UP, top)
        ship.column(AHEAD, ahead)
        ship.column(RIGHT, cross(ahead, top).let { r -> IntArray(3) { -r[it] } })
    }

    /** The place on the surface, by the sizes in the heads of the two models. */
    private fun raised(ship: SpaceObject, on: SpaceObject, near: IntArray, length: Int): LongArray {
        val theirs = shapes[ModelTable.GAME, on.model].head
        val own = shapes[ModelTable.GAME, ship.model].head
        var exponent = s16(theirs.fine + theirs.coarse)
        val finer = exponent - own.fine - own.coarse and 0x3F
        var size = (if (finer > 31) 0u else (own.hullRadius ?: 0).toUInt() shl 16 shr finer) + ((theirs.radius ?: 0).toUInt() shl 16)
        if (size shr 31 != 0u) {
            size = size shr 1
            exponent++
        }
        return LongArray(3) { i ->
            val part = divided(abs(near[i]).toUInt(), length.toUInt())
            val high = size shr 16
            val low = size and 0xFFFFu
            val out = ((part shr 16) * high + ((part shr 16) * low + (part and 0xFFFFu) * high shr 16) shl 1).toInt()
            (if (near[i] < 0) -out else out).toLong() shl 32 shr minOf(maxOf(0x37 - exponent, 0) + 1, 63)
        }
    }

    private fun SpaceObject.column(n: Int) = IntArray(3) { s16(2 * n + 6 * it) }
    private fun SpaceObject.column(n: Int, v: IntArray) = v.forEachIndexed { i, part -> put16(2 * n + 6 * i, part) }

    private companion object {
        const val RIGHT = 0
        const val UP = 1
        const val AHEAD = 2
        const val PLACE = 0x2C
        const val SPEED = 0x62
        const val WHEELS = 0x74
        const val RADIUS = 0x10A
        const val HULL_RADIUS = 0x110
        const val GENTLE = 0x258
        const val UPRIGHT = 0x7800
    }
}
