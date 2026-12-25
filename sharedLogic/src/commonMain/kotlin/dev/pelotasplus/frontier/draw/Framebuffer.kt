package dev.pelotasplus.frontier.draw

import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.letters

/** 320 by 200 numbers of colours. */
class Framebuffer(val pixels: ByteArray = ByteArray(WIDTH * HEIGHT)) {
    init {
        require(pixels.size == WIDTH * HEIGHT)
    }

    private fun put(at: Int, colour: Int) {
        val place = at and 0xFFFF
        if (place < pixels.size) pixels[place] = colour.toByte()
    }

    /** [p] at [x], [y], only what lies in the box from [left], [top] on (slot 0220). */
    fun picture(p: Picture, x: Int, y: Int, left: Int = 0, top: Int = 0, width: Int = WIDTH, height: Int = HEIGHT) {
        val atX = x + p.dx
        val atY = y + p.dy
        for (j in maxOf(0, top - atY)..<minOf(p.height, top + height - atY)) {
            for (i in maxOf(0, left - atX)..<minOf(p.width, left + width - atX)) {
                val colour = p.pixels[p.width * j + i]
                if (!p.seeThrough || colour.toInt() != 0) pixels[WIDTH * (atY + j) + atX + i] = colour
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

    companion object {
        const val WIDTH = 320
        const val HEIGHT = 200
    }
}
