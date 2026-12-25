package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.model.share
import dev.pelotasplus.frontier.draw.model.size
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.divided

/** code2:0007: a direction at a length of 4000h. */
internal fun Numbers.unit(v: IntArray): IntArray {
    val size = length(v[0], v[1], v[2]) * 0x8101 ushr 16
    return if (size == 0) v else IntArray(3) { share(v[it] shl 14, size) }
}

/** Half the square of a number, 32 bits of it. */
internal fun half(value: Int): Int {
    val size = size(value)
    val high = size ushr 16
    return high * high + ((high * (size and 0xFFFF) shl 1) ushr 16)
}

/** code2:3959: the square root of a sum of such squares, given twice. */
internal fun root(twice: Int): Int {
    var out = (twice ushr 1) + 0x40000000
    while (true) {
        val part = divided(twice.toUInt(), out.toUInt()).toInt()
        out = (out + part) ushr 1
        if (part - out >= -0x8000) return out
    }
}

/** A [part] of a direction times a number of 32 bits without sign. */
internal fun partOf(part: Int, size: Int): Int {
    val a = size(part)
    val out = a * (size ushr 16) + (a * (size and 0xFFFF) ushr 16) shl 1
    return if (part < 0) -out else out
}
