package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.texts.Values

/** el2m12:4596: the end of a career by the police, or by the inspector for who has lost all trust. Any key goes on to the stone. */
class PrisonPage(private val side: MapSide, private val faces: Faces) : Page {
    private val state = side.state

    override fun open() {}
    override fun close() {}
    override fun key(code: Int) = false
    override val colours: ByteArray get() = faces.colours(state.desk.face, state.desk.faceKind)

    /** In the original those of the desk stay. In the app a click anywhere is the key that ends it. */
    override fun areas() = emptyList<Area>()

    override fun draw(on: Framebuffer, leftovers: Leftovers) {
        on.pixels.fill(0)
        on.clear(0)
        val here = side.here()
        write(if (state.law.isTrustLost) GUILTY else ARRESTED, Values(d = here, e = here), on)
        faces.at(side, on)
    }

    private fun write(text: Int, values: Values, on: Framebuffer) =
        side.write.text(text, values, 0x8C, 0x3C, on, DeskPages.ROW_INK, hasShadow = false, width = 0xA0)

    private companion object {
        const val ARRESTED = 0x993B
        const val GUILTY = 0x99CB
    }
}
