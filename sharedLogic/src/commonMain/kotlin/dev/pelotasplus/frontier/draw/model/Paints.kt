package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.data.Bytes

/** The words for colours in a model's program: four bits each of red, green and blue, or a group of pictures in the upper word. */
internal class Paints(private val main: Bytes) {
    private fun word(at: Int) = main.u16(at and 0xFFFF)

    /** A colour with a group in its upper word: the group's first colours by number. */
    fun flat(colour: Int): Int =
        if (colour ushr 16 == 0) colour and 0xFFFF else (colour and 0xFFF) + word(GROUPS + 2 + (colour ushr 12)) and 0xFFFF

    /** The number of a group's picture, and its colours. */
    fun picture(colour: Int): Int = word(GROUPS + (colour ushr 16 shl 4))

    fun inks(colour: Int): List<Int> = (0..<7).map { word(GROUPS + (colour ushr 16 shl 4) + 2 + 2 * it) }.takeWhile { it != 0xFFFF }

    companion object {
        private const val GROUPS = 0x25C4

        /** Twelve bits of a step: 0exx is a picture's group and its shade. */
        fun deep(word: Int): Int {
            val colour = word and 0xFFF
            return if (colour and 0xF00 == 0xE00) (colour and 0xE shl 15) or (colour and 0xE0 shl 14) or (colour and 0x10) else colour
        }

        /** Bit 4: add the object's own colour. Bit 8 clear: add the light. */
        fun lit(given: Int, light: Int, own: Int): Int {
            var colour = given and if (given and 0x10 != 0) 0x110.inv() else 0x100.inv()
            if (given and 0x100 == 0) colour = (colour and -0x10000) or (colour + light and 0xFFFF)
            return if (given and 0x10 != 0) colour + own else colour
        }

        fun unlit(given: Int, own: Int): Int = tint(given and 0xFFFFFEFE.toInt(), own)

        fun tint(colour: Int, own: Int): Int = if (colour and 0x10 != 0) (colour and 0x10.inv()) + own else colour

        fun brighter(a: Int, b: Int): Int =
            minOf((a and 15) + (b and 15), 15) or (minOf((a shr 4 and 15) + (b shr 4 and 15), 15) shl 4) or (minOf((a shr 8 and 15) + (b shr 8 and 15), 15) shl 8)
    }
}
