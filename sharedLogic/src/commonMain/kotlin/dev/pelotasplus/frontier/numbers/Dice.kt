package dev.pelotasplus.frontier.numbers

import dev.pelotasplus.frontier.data.Fields

/** The original's one source of chance: 64 bits, mixed in three ways. It starts the same each time. They lie in [bytes] at a place. */
class Dice(bytes: ByteArray, at: Int) {
    private val fields = Fields(bytes)
    var a by fields.i32(at)
    var b by fields.i32(at + 4)

    constructor(a: Int = 0x12345678, b: Int = 0x89ABCDEF.toInt()) : this(ByteArray(8), 0) {
        this.a = a
        this.b = b
    }

    /** What [raw] leaves in EDX, beside its answer: the game takes that for a second number. */
    var second = 0
        private set

    /** main:0645: 32 bits. */
    fun raw(): Int {
        val result = a.rotateRight(19)
        second = (b xor 0x1234567F).rotateRight(7)
        a += second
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
