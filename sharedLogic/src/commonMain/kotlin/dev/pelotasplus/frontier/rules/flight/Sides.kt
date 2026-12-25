package dev.pelotasplus.frontier.rules.flight

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.view.Hull
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.dot
import dev.pelotasplus.frontier.rules.inward
import dev.pelotasplus.frontier.rules.number
import dev.pelotasplus.frontier.rules.space

/** Where a point is from the sides of a hull. */
internal enum class Where { OUTSIDE, IN_A_PART_THAT_DECIDES, INSIDE }

/** The answer: [marks] of the parts it is in, and the kind of the [last] one. */
internal class Met(val where: Where, val marks: Int, val last: Int)

/** A ball against a hull with sides (code2:3d38). */
internal class Sides(private val shapes: Shapes) {
    /** The kinds of the parts within parts that the point was in. */
    var seen = 0

    fun hull(model: Int) = Hull(shapes[ModelTable.GAME, model])

    /** [point] is the ship's, from the middle of the [other], and [size] its radius. */
    fun against(other: SpaceObject, ship: SpaceObject, point: IntArray, size: Long): Met {
        val hull = hull(other.model)
        var shift = fit(point[0], point[1], point[2])
        var vector = IntArray(3) { s16(point[it] shr shift) }
        val more = shift + 7 - hull.exponent
        if (more < 0) {
            vector = IntArray(3) { vector[it] shr minOf(-more, 16) }
            shift -= more
        }
        val radius = if (shift <= 0x10) size shl 0x10 - shift else size shr shift - 0x10
        if (!(ship.turns && ship.space == other.number)) vector = other.inward(vector)
        return inPart(other, hull, vector, shift, radius.toInt())
    }

    private fun inPart(other: SpaceObject, hull: Hull, point: IntArray, shift: Int, size: Int): Met {
        val data = hull.data
        var at = hull.program
        var marks = 0

        fun isOutside(side: Int): Boolean {
            val corner = hull.cornerOf(side, shift)
            return -(dot(IntArray(3) { s16(corner[it] - point[it]) }, hull.normal(side)) shl 1) > size
        }
        while (true) {
            val kind = data.u8(at)
            if (kind == 0) return Met(Where.INSIDE, marks, 0)
            val mark = data.u8(at + 1)
            at += 2
            var holds = true
            if (kind and 0x20 != 0) {
                val test = data.u8(at + 1)
                holds = (other.u16(0x72 + 2 * data.u8(at)) shr (test and 0x1F) and 1 != 0) == (test and 0x80 != 0)
                at += 2
            }
            val start = at
            val isPart = kind and 0xC0 == 0x80
            if (isPart) at += 4 else {
                while (data.u8(at) != 0) at++
                at++
            }
            if (!holds) continue
            val isIn = if (isPart) {
                val number = (data.u8(start) shl 8 or data.u8(start + 1)) shl 1 and 0xFFFF
                if (!shapes.has(ModelTable.GAME, number)) continue
                val corner = hull.corner(data.u8(start + 3), shift)
                val place = Hull.laid(IntArray(3) { s16(point[it] - corner[it]) }, data.u8(start + 2))
                val inner = inPart(other, hull(number), place, shift, size)
                marks = marks or inner.marks
                seen = seen or inner.last
                when (inner.where) {
                    Where.OUTSIDE -> return Met(Where.OUTSIDE, marks or (mark and 0x7F), kind)
                    Where.INSIDE -> false
                    Where.IN_A_PART_THAT_DECIDES -> true
                }
            } else {
                val sides = (start..<at - 1).map { data.u8(it) }
                val isHole = kind and 0xC0 == 0x40
                when {
                    kind and 0xC0 == 0xC0 -> sides.none(::isOutside)
                    if (isHole) sides.all(::isOutside) else sides.any(::isOutside) -> return Met(Where.OUTSIDE, marks or (mark and 0x7F), kind)
                    else -> false
                }
            }
            if (isIn) {
                marks = marks or mark
                if (mark and 0x80 != 0) return Met(Where.IN_A_PART_THAT_DECIDES, marks, kind)
            }
        }
    }
}
