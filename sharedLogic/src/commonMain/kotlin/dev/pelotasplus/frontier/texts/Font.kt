package dev.pelotasplus.frontier.texts

import dev.pelotasplus.frontier.data.Program

/** The original's one font, characters 20h to 92h (el2mcga3:5f64). */
class Font(program: Program) {
    private val characters = program["el2mcga3"].copy(0x5F64, SIZE * CHARACTERS)
    private val breaks = program["main"].copy(0xE80F, BREAKS)

    /** A code without a character is a blank; the original draws what lies behind them. */
    private fun at(code: Int): Int = if (code - FIRST in 0..<CHARACTERS) SIZE * (code - FIRST) else 0

    /** Nine rows of eight pixels, the left one in the top bit. */
    fun rows(code: Int): ByteArray = characters.copyOfRange(at(code), at(code) + 9)

    /** How far it is to the next character. */
    fun step(code: Int): Int = characters[at(code) + 9].toInt() and 0xFF

    /** The width that line breaking counts for a character; the table ends at 8dh. */
    fun breakWidth(code: Int): Int? = if (code in breaks.indices) breaks[code].toInt() and 0xFF else null

    companion object {
        const val FIRST = 0x20
        const val CHARACTERS = 115
        private const val SIZE = 10
        private const val BREAKS = 142
    }
}
