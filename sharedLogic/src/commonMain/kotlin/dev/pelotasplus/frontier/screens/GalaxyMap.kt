package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.MapWords
import dev.pelotasplus.frontier.texts.Values

/** The whole galaxy, painted in three passes from coarse to fine. */
class GalaxyMap(private val side: MapSide) : Page {
    private val state = side.state
    private val maps = state.maps
    private val code = state.program["el2m02"]

    /** The last picture and what it was made for: to make one anew takes long. */
    private var picture = ByteArray(0)
    private var made = emptyList<Int>()

    override fun open() {
        state.panel.openMap = MapWords.GALAXY
        maps.coarseness = COARSEST
    }

    override fun close() {}

    /** No: back to the stars, and the key is for them. */
    override fun key(code: Int): Boolean {
        when (code) {
            0 -> if (maps.coarseness != 0) maps.coarseness--
            StarMap.NEARER, StarMap.FARTHER -> {
                val zoom = maps.zoom + if (code == StarMap.FARTHER) 1 else -1
                if (zoom in 1..<0xFF) {
                    maps.zoom = zoom
                    maps.coarseness = COARSEST
                }
            }
            StarMap.SWITCH -> {}
            else -> return false
        }
        return true
    }

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        val x = maps.x ushr 16
        val y = maps.y ushr 16
        val zoom = maps.zoom
        val wanted = listOf(x, y, zoom, 1 shl maps.coarseness)
        if (wanted != made) {
            picture = side.scenery.galaxy.picture(x, y, zoom, wanted[3])
            made = wanted
        }
        on.clear(0)
        picture.copyInto(on.pixels)
        for (label in side.scenery.galaxy.labels) {
            if (s16(label.zoom) < s16(zoom)) break
            val down = 0x51 - s16(label.y - y) / zoom
            if (down <= 0x9F) side.write.text(label.text, Values(), 0xA2 + s16(label.x - x) / zoom, down, on, colour(2))
        }
        Canvas(side.scenery.art, on.pixels).discChecked(0xA0, 0x54, 0, colour(3))
        val scale = colour(4)
        side.write.text(0x849F, Values(500 * zoom), 0x13, 0x8D, on, scale)
        on.line(0x14, 0x99, 0x52, 0x99, scale)
        on.line(0x14, 0x97, 0x14, 0x9C, scale)
        on.line(0x52, 0x97, 0x52, 0x9C, scale)
    }

    private fun colour(n: Int) = code.u8(COLOURS + 2 * n)

    override fun areas() = side.areas
    override val colours: ByteArray = side.palettes.screens.getValue("el2m02:1ed2")

    private companion object {
        const val COARSEST = 2
        const val COLOURS = 0x2170
    }
}
