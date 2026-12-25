package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.model.Shape
import dev.pelotasplus.frontier.draw.model.left
import dev.pelotasplus.frontier.draw.paint.s16

/** The solid form of a model: its parts lie behind [program], and are cut out by planes through corners of the model. */
internal class Hull(private val shape: Shape) {
    val data = shape.image
    val exponent = shape.head.fine
    val program = shape.address + (shape.head.hull ?: 0)

    /** A corner in 1/2^[shift]; numbers with bit 1 are the ones on the other side. */
    fun corner(index: Int, shift: Int, mirrored: Boolean = false): IntArray {
        val at = shape.address + shape.head.points + 2 * (index and 1.inv())
        val x = data.s8(at)
        val up = exponent - shift
        fun scaled(v: Int) = if (up >= 0) s16(left(v, up)) else v shr minOf(-up, 16)
        return intArrayOf(scaled(if ((index and 1 != 0) != mirrored) -x else x), scaled(data.s8(at + 3)), scaled(data.s8(at + 2)))
    }

    /** The outward direction of a side. */
    fun normal(side: Int): IntArray {
        val at = plane(side)
        val x = s16(data.u8(at) shl 8)
        return intArrayOf(if (side and 1 != 0) s16(-x) else x, s16(data.u8(at + 3) shl 8), s16(data.u8(at + 2) shl 8))
    }

    /** The corner it goes through. */
    fun cornerOf(side: Int, shift: Int) = corner(data.u8(plane(side) + 1), shift, side and 1 != 0)

    private fun plane(side: Int) = shape.address + shape.head.normals + 2 * (side and 1.inv()) - 4

    companion object {
        private val TURNED = arrayOf(intArrayOf(0, 1, 2), intArrayOf(1, 2, 0), intArrayOf(2, 0, 1), intArrayOf(2, 1, 0), intArrayOf(1, 0, 2), intArrayOf(0, 2, 1))
        private val SIGNS = intArrayOf(0x20, 0x10, 8)

        /** A vector as a part that lies another [way] in the whole sees it. */
        fun laid(v: IntArray, way: Int): IntArray {
            if (way and 0xFF == 0) return v
            val out = IntArray(3)
            for (i in 0..2) out[TURNED[way and 7][i]] = if (way and SIGNS[i] != 0) s16(-v[i]) else v[i]
            return out
        }

        /** The other way round. */
        fun raised(v: IntArray, way: Int): IntArray {
            if (way and 0xFF == 0) return v
            return IntArray(3) { i -> v[TURNED[way and 7][i]].let { if (way and SIGNS[i] != 0) s16(-it) else it } }
        }
    }
}
