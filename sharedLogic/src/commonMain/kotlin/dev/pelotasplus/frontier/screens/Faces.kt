package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.rules.PanelWords
import dev.pelotasplus.frontier.texts.Values

/** The people of the game (el2m13:0746): each is made of nine pictures, chosen by a seed. Its [kind] tells what they wear. */
class Faces(program: Program) {
    private val code = program["el2m13"]
    private val pieces = Palettes(program).faces

    private class Part(val table: Int, val bits: Int, val goesOn: Int)

    /** The first picture, where the places of all stand, and which tables choose. */
    private class Look(val first: Int, val places: Int, val parts: List<Part>)

    private fun chosen(part: Part, seed: Int) = code.u16(part.table + (seed and (2 shl part.bits) - 2))

    /** Over a black box; [write] puts the pictures. */
    fun draw(seed: Int, kind: Int, on: Framebuffer, write: Writer) {
        on.box(LEFT, RIGHT, TOP, BOTTOM, 0)
        fun put(look: Look, entry: Int) = write.picture(
            look.first + entry / 4, X + code.s8(look.places + entry / 2), Y + code.s8(look.places + entry / 2 + 1), on,
        )
        val look = if (seed and 1 != 0) WOMAN else MAN
        val hat = kind and 6
        var left = seed.rotateLeft(16)
        for ((n, part) in look.parts.withIndex()) {
            if (n < FOREHEAD || hat == 0) put(look, chosen(part, left))
            left = left ushr part.goesOn
        }
        if (hat != 0) put(HATS, code.u16(HAT_TABLE + hat))
    }

    /** el2m12:4bbc: who speaks with us at the desk; until the picture comes a line that says so. */
    internal fun at(side: MapSide, on: Framebuffer) {
        val desk = side.state.desk
        if (desk.faceIn == 0) return draw(desk.face, desk.faceKind, on, side.write)
        on.box(LEFT, RIGHT, TOP, BOTTOM, 0)
        side.write.text(CONNECTING, Values(), 0x1E, 0x4E, on, side.ink(PanelWords.RED), hasShadow = false)
    }

    /** Colours 80h to ffh. */
    fun colours(seed: Int, kind: Int): ByteArray {
        val out = ByteArray(SIZE)
        var at = 0
        var left = seed
        for ((n, part) in COLOURS.withIndex()) {
            val place = if (n in CLOTHES && kind != 0) code.u16(CLOTHES_TABLE + (kind and 0x38 shr 2)) else chosen(part, left)
            val piece = pieces.getValue(place)
            piece.copyInto(out, at)
            at += piece.size
            left = left ushr part.goesOn
        }
        return out
    }

    companion object {
        /** The box of the picture, also when there is none yet. */
        const val LEFT = 1
        const val RIGHT = 0x76
        const val TOP = 0x16
        const val BOTTOM = 0x88

        private const val CONNECTING = 0x98C2
        private const val X = 0x3B
        private const val Y = 0x88
        private const val SIZE = 384
        /** The last part; whoever wears something on the head has none. */
        private const val FOREHEAD = 7
        private val MAN = Look(0x78, 0x889, parts(0x939, 0x911, 0x919, 0x929, 0x921, 0x8F1, 0x931, 0x8E1))
        private val WOMAN = Look(0xA4, 0xA10, parts(0xAC0, 0xA98, 0xAA0, 0xAB0, 0xAA8, 0xA78, 0xAB8, 0xA68))
        private val HATS = Look(0x6D, 0xA3, emptyList())
        private const val HAT_TABLE = 0xA7
        private val COLOURS = listOf(Part(0x680, 3, 3), Part(0x690, 4, 4), Part(0x6B0, 5, 5), Part(0x6F2, 3, 3), Part(0x690, 4, 4), Part(0x690, 4, 0))
        private val CLOTHES = setOf(1, 5)
        private const val CLOTHES_TABLE = 0x702

        /** Neck, both sides (by the same bits), mouth, nose, eyes, chin, forehead. */
        private fun parts(vararg tables: Int): List<Part> {
            val bits = intArrayOf(2, 2, 2, 2, 2, 4, 2, 3)
            val goesOn = intArrayOf(2, 0, 2, 2, 2, 4, 2, 0)
            return tables.mapIndexed { n, table -> Part(table, bits[n], goesOn[n]) }
        }
    }
}
