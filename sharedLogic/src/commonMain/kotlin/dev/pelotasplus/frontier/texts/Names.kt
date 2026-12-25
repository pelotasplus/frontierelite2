package dev.pelotasplus.frontier.texts

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.numbers.Dice

/** The names the original makes up: stars (el2m02:23f2), people, firms and number plates (el2m09:11d1). */
class Names(program: Program) {
    private val map = program["el2m02"]
    private val book = program["el2m09"]
    private val words = readTable(book, 0xA3, WORDS)
    private val stars = readTable(map, 0x504, STARS)

    /** Which entries of the list of known stars are the square's own, or null for a square without. */
    internal fun listed(x: Int, y: Int): IntRange? {
        // The game counts down, so of two entries for one square the last is found.
        val i = (SQUARES - 1 downTo 0).firstOrNull { map.u16(0xA2 + 4 * it) == x && map.u16(0xA4 + 4 * it) == y } ?: return null
        return map.u16(0x162 + 2 * i) / 2..<map.u16(0x164 + 2 * i) / 2
    }

    /** Star [n] of the square [x], [y]: from the list near Sol, else three syllables. */
    fun star(x: Int, y: Int, n: Int): ByteArray {
        listed(x and 0xFFFF, y and 0xFFFF)?.let { return stars.getOrElse(it.first + n) { ByteArray(0) } }
        fun turn(value: Int, by: Int) = (value shl (by and 15) or (value ushr (16 - (by and 15)))) and 0xFFFF
        var c = x + n and 0xFFFF
        var d = y + c and 0xFFFF
        c = turn(c, 3) + d and 0xFFFF
        d = turn(d, 5) + c and 0xFFFF
        var b = turn(c, n and 31) + turn(d, 4) and 0xFFFF
        var out = ByteArray(0)
        repeat(3) {
            out += map.untilZero(0x1C6 + (b and 0x7C))
            b = turn(b, 11)
        }
        out[0] = (out[0] - 0x20).toByte()
        return out
    }

    private fun surname(dice: Dice): ByteArray {
        if (dice.a and 0xFF >= 0x19) return words[0x59 + dice.below(0x8A)]
        val word = words[0x4F + dice.below(10)]
        return word + (if (dice.a and 0x800 != 0) "s" else "son").encodeToByteArray()
    }

    /** [kind] 0 to 5 a person, 6 to 14 a firm, 15 and on a number plate. The same [seed] gives the same name. */
    fun of(kind: Int, seed: Int): ByteArray {
        if (kind < 6) return person(kind, seed)
        var b = seed.rotateLeft(16)
        var a = seed + b
        b = b.rotateLeft(7)
        a += b
        b = b.rotateLeft(4)
        val dice = Dice(a + b, b)
        if (kind < 15) return firm(kind, dice)
        val form = when (kind) {
            15 -> "AA-999"
            16 -> "999A"
            else -> "AA * 9"
        }
        return form.map { if (it == 'A') 'A' + dice.below(26) else if (it == '9') '0' + dice.below(10) else it }.joinToString("").encodeToByteArray()
    }

    private fun person(kind: Int, seed: Int): ByteArray {
        val dice = Dice(seed, (seed.rotateLeft(16) + seed).rotateLeft(7))
        if (kind == 4) {
            dice.below(4)
            return words[0x59 + dice.below(0x8A)]
        }
        val second = kind == 2 || kind != 1 && seed and 1 != 0
        val first = if (second) 0xE0 + dice.below(0x3C) else dice.below(0x69)
        return words[first] + SPACE + surname(dice)
    }

    private fun firm(kind: Int, dice: Dice): ByteArray {
        val owner = surname(dice)
        val form = words[book.u16(0xF61 + 2 * kind) + dice.below(book.u16(0xF73 + 2 * kind))]
        // In a firm's name the owner stands as text 3016h.
        val at = (0..form.size - 3).firstOrNull { form[it].toInt() == -1 } ?: return form
        return form.copyOf(at) + owner + form.copyOfRange(at + 3, form.size)
    }

    internal companion object {
        /** Squares with known stars. ORIGINAL BUG: the list holds 48, the game looks at 47. */
        const val SQUARES = 47
        private const val WORDS = 394
        private const val STARS = 261
        private val SPACE = byteArrayOf(0x20)
    }
}
