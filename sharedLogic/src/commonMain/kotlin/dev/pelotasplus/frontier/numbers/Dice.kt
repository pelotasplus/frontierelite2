package dev.pelotasplus.frontier.numbers

/** The original's one source of chance: 64 bits, mixed in three ways. It starts the same each time. */
class Dice(var a: Int = 0x12345678, var b: Int = 0x89ABCDEF.toInt()) {
    /** main:0645: 32 bits. */
    fun raw(): Int {
        val result = a.rotateRight(19)
        a += (b xor 0x1234567F).rotateRight(7)
        b = result
        return result
    }

    /** main:069b: 0 to [n] - 1, or 0 when [n] is 0; [n] has 16 bits. */
    fun below(n: Int): Int {
        val sum = a + b
        b = b.rotateRight(27)
        a = (sum + b).rotateRight(16)
        return (a and 0xFFFF) * (n and 0xFFFF) ushr 16
    }

    /** el2math3:109d: an offset with sign, the smaller the larger [shift]. */
    fun jitter(shift: Int): Int {
        val sum = a + b
        b = a.rotateRight(16)
        a = sum
        return b shr shift
    }
}
