package dev.pelotasplus.frontier.numbers

import kotlin.jvm.JvmInline

/** The original's floating number: [mantissa] / 32768 * 2 to the power [exponent], both signed 16 bits. */
@JvmInline
value class Num(val bits: Int) {
    constructor(mantissa: Int, exponent: Int) : this((mantissa shl 16) or (exponent and 0xFFFF))

    val mantissa: Int get() = bits shr 16
    val exponent: Int get() = bits.toShort().toInt()

    override fun toString() = "$mantissa^$exponent"
}

/** The same with a mantissa of 32 bits. */
@JvmInline
value class LongNum(val bits: Long) {
    constructor(mantissa: Int, exponent: Int) : this((mantissa.toLong() shl 16) or (exponent and 0xFFFF).toLong())

    val mantissa: Int get() = (bits shr 16).toInt()
    val exponent: Int get() = bits.toShort().toInt()

    override fun toString() = "$mantissa^$exponent"
}

internal fun s16(value: Int): Int = value.toShort().toInt()

/** 31 bits of a division, as the game's own long division gives them (el2math3:20a5). */
internal fun divided(value: UInt, by: UInt): UInt {
    if (value < by && by <= 0x8000_0000u) return ((value.toULong() shl 32) / by.toULong()).toUInt() shr 1
    // No part of the whole: the game's loop loses the top bit of what is left, and mostly gives ones.
    var out = 0u
    var left = value
    repeat(32) {
        left = left shl 1
        val fits = left >= by
        if (fits) left -= by
        out = out shl 1 or if (fits) 1u else 0u
    }
    return out shr 1
}
