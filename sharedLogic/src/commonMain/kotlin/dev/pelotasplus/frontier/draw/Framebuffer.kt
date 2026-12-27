package dev.pelotasplus.frontier.draw

import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.letters

/** 320 by 200 numbers of colours, of which the first [VIEW] are the view and the rest the panel. */
class Framebuffer(val pixels: ByteArray = ByteArray(WIDTH * HEIGHT)) {
    init {
        require(pixels.size == WIDTH * HEIGHT)
    }

    /** Something finer than these points that the view is a picture of. */
    interface Layer

    /** What the view was made from, if it has the finer picture at all; a flat page has none. */
    var layer: Layer? = null
        private set
    /** The points that were written since the view was laid: they lie over it. */
    val written = BooleanArray(WIDTH * HEIGHT)

    /** The view was painted anew, all of it. */
    fun lay(layer: Layer?) {
        this.layer = layer
        written.fill(false, 0, VIEW)
    }

    /** An empty page in the place of the view. */
    fun clear(colour: Int) {
        pixels.fill(colour.toByte(), 0, VIEW)
        lay(null)
    }

    fun copy() = Framebuffer(pixels.copyOf()).also {
        it.layer = layer
        written.copyInto(it.written)
    }

    private fun put(at: Int, colour: Int) {
        val place = at and 0xFFFF
        if (place >= pixels.size) return
        pixels[place] = colour.toByte()
        written[place] = true
    }

    /** [p] at [x], [y], only what lies in the box from [left], [top] on (slot 0220). */
    fun picture(p: Picture, x: Int, y: Int, left: Int = 0, top: Int = 0, width: Int = WIDTH, height: Int = HEIGHT) {
        val atX = x + p.dx
        val atY = y + p.dy
        for (j in maxOf(0, top - atY)..<minOf(p.height, top + height - atY)) {
            for (i in maxOf(0, left - atX)..<minOf(p.width, left + width - atX)) {
                val colour = p.pixels[p.width * j + i]
                if (p.seeThrough && colour.toInt() == 0) continue
                val at = WIDTH * (atY + j) + atX + i
                pixels[at] = colour
                written[at] = true
            }
        }
    }

    /** One character; returns how far it is to the next (slot 0218). */
    fun letter(code: Int, x: Int, y: Int, colour: Int, font: Font): Int {
        if (y and 0xFFFF >= 0xBF) return 0
        for ((j, row) in font.rows(code).withIndex()) {
            for (i in 0..7) if (row.toInt() and (0x80 shr i) != 0) put(WIDTH * (y + j) + x + i, colour)
        }
        return font.step(code)
    }

    /** A text with its codes; [inks] are the colours its code 1 names. */
    fun text(data: ByteArray, x: Int, y: Int, colour: Int, inks: ByteArray, font: Font, shadow: Boolean = false) {
        for (one in letters(data, x, y, colour, inks, font, shadow)) letter(one.code, one.x, one.y, one.colour, font)
    }

    /** Slots 01ec and 01f0: right and bottom are drawn too, and one row at least. With [sparing] colours 28h to 2bh, the lines of the scanner, stay. */
    fun box(left: Int, right: Int, top: Int, bottom: Int, colour: Int, sparing: Boolean = false) {
        for (y in top..maxOf(bottom, top)) for (at in WIDTH * y + left..WIDTH * y + right) {
            if (!sparing || at in pixels.indices && pixels[at].toInt() and 0xFC != 0x28) put(at, colour)
        }
    }

    /** Slot 0210. The end point is left out. */
    fun line(x1: Int, y1: Int, x2: Int, y2: Int, colour: Int) = runsOf(x1, y1, x2, y2) { x, y, many ->
        val from = maxOf(x, 0)
        val room = minOf(if (x < 0) many + x else many, WIDTH - from)
        if (if (x < 0 || x + many > WIDTH) room > 0 else x < WIDTH) for (i in 0..<maxOf(room, 1)) put(WIDTH * y + from + i, colour)
    }

    companion object {
        const val WIDTH = 320
        const val HEIGHT = 200
        const val VIEW = WIDTH * 168
    }
}
