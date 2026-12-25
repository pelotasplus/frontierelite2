package dev.pelotasplus.frontier.draw

import dev.pelotasplus.frontier.data.Program

/** Up to 256 colours of three bytes, 6 bits each. */
class Palette(val rgb: ByteArray) {
    /** 256 colours for a screen of today, black where there is none. */
    fun argb(): IntArray = IntArray(256) { i ->
        (0..2).fold(0xFF) { colour, part -> (colour shl 8) or (rgb.getOrElse(3 * i + part) { 0 } * 255 / 63) }
    }
}

/** The colours stored in the program. */
class Palettes(private val program: Program) {
    /** Colours 0 to 7fh, the same everywhere. */
    val fixed: ByteArray = program["el2mcga3"].copy(0x5DE7, HALF)

    /** Colours 80h to ffh of the galaxy map, by their address. */
    val screens: Map<String, ByteArray> = listOf(0x1D52, 0x1ED2).associate { "el2m02:${it.toString(16)}" to program["el2m02"].copy(it, HALF) }

    /** Pieces of a face's colours, by their place in el2m13. */
    val faces: Map<Int, ByteArray> = PIECES.flatMap { (table, count, size) ->
        (0..<count).map { program["el2m13"].u16(table + 2 * it) to size }
    }.associate { (at, size) -> at to program["el2m13"].copy(at, size) }

    /** Which colours a picture is seen in, by the names of exports/palettes.json. */
    fun nameForPicture(number: Int): String = when (number) {
        in 12..43 -> "el2m02:1d52"
        in 109..111, in 120..207 -> "face"
        in 208..223 -> "surface"
        else -> "fixed"
    }

    fun forPicture(number: Int): Palette = when (val name = nameForPicture(number)) {
        "fixed" -> Palette(fixed)
        "face" -> Palette(FIRST_FACE.fold(fixed) { all, table -> all + faces.getValue(program["el2m13"].u16(table)) })
        // The marks on the ground take the ground's colours; seven greys stand for them.
        "surface" -> Palette(ByteArray(21) { (it / 3 * 9).toByte() })
        else -> Palette(fixed + screens.getValue(name))
    }

    private companion object {
        const val HALF = 384
        /** Tables in el2m13, how many places each holds, and how long the piece there is. */
        val PIECES = listOf(Triple(0x680, 8, 264), Triple(0x690, 16, 24), Triple(0x6B0, 32, 24), Triple(0x6F2, 8, 24), Triple(0x702, 8, 24))
        val FIRST_FACE = listOf(0x680, 0x690, 0x6B0, 0x6F2, 0x690, 0x690)
    }
}
