package dev.pelotasplus.frontier.draw.paint

/** The low 16 bits with their sign. */
internal fun s16(v: Int): Int = v.toShort().toInt()

/** What [idiv] gives when the quotient does not fit, where the original's processor would stop. */
internal const val NONE = Int.MIN_VALUE

/** The quotient cut towards nought, or [NONE] when it does not fit in 16 bits. */
internal fun idiv(a: Int, b: Int): Int {
    if (b == 0) return NONE
    val q = a.toLong() / b
    return if (q in -0x8000..0x7FFF) q.toInt() else NONE
}

/** A long that may have left 32 bits, cut back to them. */
internal fun s32(v: Long): Int = v.toInt()
