package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.Values

/** Pictures and texts by their numbers, as every page of the game puts them on the screen. */
class Writer(private val state: State, private val art: Art, private val font: Font) {
    /** Only what lies above the line [height] is drawn. */
    fun picture(number: Int, x: Int, y: Int, on: Framebuffer, height: Int = Framebuffer.HEIGHT) {
        art.picture(number)?.let { on.picture(it, x, y, height = height) }
    }

    fun text(number: Int, values: Values, x: Int, y: Int, on: Framebuffer, colour: Int = WHITE, hasShadow: Boolean = true, width: Int = 0) =
        text(state.texts.wrap(state.texts.expandOrNone(number, values), width), x, y, on, colour, hasShadow)

    fun text(data: ByteArray, x: Int, y: Int, on: Framebuffer, colour: Int = WHITE, hasShadow: Boolean = false) =
        on.text(data, x, y, colour, state.panel.textInks, font, hasShadow)

    companion object {
        const val WHITE = 0x0F

        /** 16 bits of a part without sign; when they are too few, those of the whole. */
        internal fun part(whole: Int, of: Int): Int = if (of == 0 || whole / of > 0xFFFF) s16(whole) else s16(whole / of)
    }
}
