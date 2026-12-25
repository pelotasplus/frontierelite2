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
internal fun divided(value: UInt, by: UInt): UInt = ((value.toULong() shl 32) / by.toULong()).toUInt() shr 1
