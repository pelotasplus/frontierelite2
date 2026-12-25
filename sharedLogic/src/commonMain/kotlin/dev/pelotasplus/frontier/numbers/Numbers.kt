package dev.pelotasplus.frontier.numbers

import dev.pelotasplus.frontier.data.Program

/** The original's arithmetic (el2math3). It has no other: every rounding of it shows in the game. */
class Numbers(program: Program) {
    private val sines = program["data"].let { data -> IntArray(SIZE) { data.u16(0x5BFF + 2 * it) } }
    private val roots = program["data"].let { data -> IntArray(SIZE) { data.u16(0x6DFF + 2 * it) } }

    /** What the processor leaves of a division that does not fit: the low word of the dividend. */
    private fun cut(a: Int, b: Int): Int {
        if (b == 0) return s16(a)
        val q = a / b
        return if (q == s16(q)) q else s16(a)
    }

    /** el2math3:1db6, [value] without sign. */
    fun make(value: Int): Num {
        if (value == 0) return Num(0, -7)
        val up = value.countLeadingZeroBits()
        return Num((value shl up) ushr 17, 32 - up)
    }

    /** el2math3:1dd2. */
    fun makeSigned(value: Int): Num {
        if (value == 0) return Num(0, -7)
        val up = signBits(value)
        return Num((value shl up) shr 16, 31 - up)
    }

    /** By how much a number can go up before it runs into its sign. */
    private fun signBits(value: Int) = (if (value < 0) value.inv() else value).countLeadingZeroBits() - 1

    /** el2math3:1cf5. */
    fun mul(a: Num, b: Num) = Num((a.mantissa * b.mantissa) shr 15, a.exponent + b.exponent)

    /** el2math3:1d07. */
    fun div(a: Num, b: Num): Num {
        if (b.mantissa == 0) return Num(b.exponent, a.exponent + 1)
        val q = cut(a.mantissa shl 14, b.mantissa)
        val e = a.exponent - b.exponent + 1
        return if ((q shr 8) in -63..63) Num(q shl 1, e - 1) else Num(q, e)
    }

    /** el2math3:1d2e. ORIGINAL BUG: the low bits of the dividend still hold the divisor's exponent. */
    fun rawDiv(a: Num, b: Num) = Num(cut(((a.mantissa shl 16) or (b.exponent and 0xFFFF)) shr 2, b.mantissa), a.exponent - b.exponent)

    /** el2math3:1d43. */
    fun add(a: Num, b: Num): Num {
        if (b.exponent > a.exponent) return sum(b, a)
        return sum(a, b)
    }

    private fun sum(a: Num, b: Num): Num {
        var m = a.mantissa + (b.mantissa shr (a.exponent - b.exponent and 31))
        var e = a.exponent
        if (m != s16(m)) return Num(m shr 1, e + 1)
        while (m != 0 && m in -0x4000..<0x4000) {
            m = m shl 1
            e--
        }
        return Num(m, e)
    }

    private fun raised(a: Num, limit: Int): Num {
        var m = a.mantissa
        var e = a.exponent
        while (m in 1..<limit) {
            m = m shl 1
            e--
        }
        return Num(m, e)
    }

    /** el2math3:1e80, for mantissas that are not negative. */
    fun norm(a: Num) = raised(a, 0x4000)

    /** el2math3:1eaf: the top bit is used too, so the mantissa of the answer has no sign. */
    fun normUp(a: Num) = raised(a, 0x8000)

    /** el2math3:0967: of 32 bits without sign, 16 bits. */
    fun squareRoot(value: Int): Int {
        val top = value ushr 16
        return when {
            top >= 0x4000 -> rooted(value, 12, 0)
            top >= 0x1000 -> rooted(value, 14, 1)
            top >= 0x400 -> rooted(value, 16, 2)
            top >= 0x40 -> rooted(value, 18, 3)
            top >= 4 -> rooted(value, 22, 5)
            else -> rooted(value, 26, 7)
        }
    }

    private fun rooted(value: Int, up: Int, down: Int) = roots[((value.toUInt().toLong() shl up) shr 33).toInt() and SIZE - 1] shr down

    /** el2math3:0922. */
    fun root(a: Num): Num {
        val m = a.mantissa shl 1 and 0xFFFF
        val odd = a.exponent and 1
        return Num(squareRoot((m shr odd) shl 16) shr 1, a.exponent + odd shr 1)
    }

    /** el2math3:1e03: a signed number of 32 bits. */
    fun whole(a: Num): Int {
        val down = 31 - a.exponent
        if (down < 0) return if (a.mantissa < 0) Int.MIN_VALUE else Int.MAX_VALUE
        return (a.mantissa shl 16) shr minOf(down, 31)
    }

    /** el2math3:1e4a: 32 bits without sign. */
    fun wholeUnsigned(a: Num): Int {
        val down = 32 - a.exponent
        return if (down < 0) -1 else if (down > 31) 0 else (a.mantissa shl 17) ushr down
    }

    /** el2math3:1e34: held at the largest number of its sign; the shift counts to 31 only. */
    fun toWord(a: Num): Int {
        val down = 15 - a.exponent
        if (down < 0) return if (a.mantissa < 0) -0x8000 else 0x7FFF
        return a.mantissa shr (down and 31)
    }

    /** el2math3:0952. */
    fun length(x: Int, y: Int, z: Int): Int = squareRoot(x * x + y * y + z * z)

    /** A whole turn is 10000h. */
    fun sin(angle: Int): Int {
        val value = sines[(angle and 0x7FFF) shr 4]
        return if (angle and 0x8000 != 0) -value else value
    }

    fun cos(angle: Int): Int = sin(angle + 0x4000)

    /** el2math3:24f2. */
    fun direction(phase: Int, tilt: Int): IntArray {
        val s = sin(tilt)
        return intArrayOf(s16(-(s * cos(phase) shr 15)), s16(s * sin(phase) shr 15), cos(tilt))
    }

    /** Three axes of three words, a turn by [across] after one by [up] (el2math3:0ac9). */
    fun spun(across: Int, up: Int): IntArray {
        fun times(p: Int, q: Int) = p * q shr 15
        val a = sin(across)
        val c = cos(across)
        val b = sin(up)
        val d = cos(up)
        return intArrayOf(times(c, d), a, -times(b, c), -times(a, d), c, times(a, b), b, 0, d)
    }

    /** el2math3:1ebb: quotient and rest. */
    fun ratio(a: UInt, b: UInt): Pair<UInt, UInt> {
        val q = a / b
        val rest = a % b
        // ORIGINAL BUG: a quotient of 2, 4, 8... with no rest comes out one less, with the divisor as the rest.
        if (a < 0x80000000u && q > 1u && rest == 0u && q and (q - 1u) == 0u) return q - 1u to b
        return q to rest
    }

    /** el2math3:1cfe: a product at full size. */
    fun longMul(a: Num, b: Num): LongNum = full(a.mantissa * b.mantissa shl 1, a.exponent + b.exponent)

    /** el2math3:1e9a. */
    fun longFull(a: LongNum): LongNum = full(a.mantissa, a.exponent)

    private fun full(m: Int, e: Int): LongNum {
        if (m == 0) return LongNum(0, e)
        val up = signBits(m)
        return LongNum(m shl up, e - up)
    }

    /** el2math3:1d6d. */
    fun longAdd(a: LongNum, b: LongNum): LongNum {
        if (b.exponent > a.exponent) return longSum(b, a)
        return longSum(a, b)
    }

    private fun longSum(a: LongNum, b: LongNum): LongNum {
        val m = a.mantissa.toLong() + (b.mantissa shr minOf(a.exponent - b.exponent, 31))
        return if (m != m.toInt().toLong()) LongNum((m shr 1).toInt(), a.exponent + 1) else full(m.toInt(), a.exponent)
    }

    /** el2math3:1d63. */
    fun longSub(a: LongNum, b: LongNum): LongNum = longAdd(a, LongNum(-b.mantissa, b.exponent))

    /** el2math3:0938. */
    fun longRoot(a: LongNum): Num {
        val odd = a.exponent and 1
        return norm(Num(squareRoot((a.mantissa shl 1) ushr odd) shr 1, a.exponent + odd shr 1))
    }

    private companion object {
        const val SIZE = 2048
    }
}
