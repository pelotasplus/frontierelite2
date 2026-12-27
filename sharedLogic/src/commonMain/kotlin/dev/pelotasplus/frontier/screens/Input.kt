package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palette
import dev.pelotasplus.frontier.draw.sharp.Mesh
import dev.pelotasplus.frontier.draw.view.Laid

/** The original's codes of keys: a letter or a digit is its own, small. */
object Key {
    const val LEFT = 3
    const val RIGHT = 4
    const val UP = 5
    const val DOWN = 6
    const val ESCAPE = 7
    const val SPACE = 0x20
    const val NEARER = 0x2D
    const val FARTHER = 0x3D
    const val F1 = 0xF1
    const val F2 = 0xF2
    const val F3 = 0xF3

    const val F4 = 0xF4
    const val F5 = 0xF5

    /** Any key that nothing asks for: a click beside all places to click. */
    const val OTHER = 0xFF
}

/**
 * What the player did since the last pass: [keys] that went down, those that are [held], and [clicks] on the 320 by 200 points.
 * Held are keys by their number on the keyboard, 80h more for the grey ones. The mouse is at [place], if it is there at all; its
 * [motion], two for each point of the screen, and its [buttons], 1 left and 2 right, are for the [Pointer].
 * It [isNew] when a finger went down on a button that is held: that counts as another key than the last one, whatever that was.
 */
class Input(
    val keys: List<Int> = emptyList(), val held: Set<Int> = emptySet(), val clicks: List<Pair<Int, Int>> = emptyList(),
    val motion: Pair<Int, Int> = 0 to 0, val buttons: Int = 0, val place: Pair<Int, Int>? = null,
    val isNew: Boolean = false,
)

/** The whole picture, 320 by 200, each point the number of a colour; the pointer is in it if it [hasPointer]. */
class Shown(val pixels: ByteArray, val palette: Palette, val hasPointer: Boolean = false, val sharp: Sharp? = null)

/**
 * The upper 168 rows once more, for as many points as a window has: the [mesh] on the picture [under] it, or on the colour [behind] where there is none; and over it
 * those points of [Shown.pixels] that are marked in [over]. The rows below are only there.
 */
class Sharp(val under: ByteArray?, val behind: Int, val mesh: Mesh, val over: BooleanArray)

/** What this screen shows now; nothing of it changes any more. With [isSharp] the view has the finer picture, if there is one. */
internal fun Framebuffer.shown(palette: Palette, isSharp: Boolean, hasPointer: Boolean = false): Shown {
    val laid = if (isSharp) layer as? Laid else null
    return Shown(pixels.copyOf(), palette, hasPointer, laid?.let { Sharp(it.under, it.behind, it.mesh, written.copyOf(Framebuffer.VIEW)) })
}

/** What comes after a pass. */
sealed interface Next {
    object Stay : Next

    /** A game starts, [how] as main:0c63 is told. */
    class Start(val how: Int) : Next

    /** Back to the opening. */
    object Leave : Next
}

/** One pass of the original takes two ticks of a fiftieth of a second. What comes late is not made up for. */
internal const val TICKS = 2

/** DS:5709: how far the clock goes in a tick, at the normal pace. */
internal const val PACE = 0x3E2
