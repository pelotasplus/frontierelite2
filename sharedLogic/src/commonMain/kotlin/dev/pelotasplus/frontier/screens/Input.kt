package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Palette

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

    /** Any key that nothing asks for. */
    const val OTHER = 0xFF
}

/**
 * What the player did since the last pass: [keys] that went down, those that are [held], and [clicks] on the 320 by 200 points.
 * The [motion] of the mouse and its [buttons], 1 left and 2 right, are for the [Pointer].
 */
class Input(
    val keys: List<Int> = emptyList(), val held: Set<Int> = emptySet(), val clicks: List<Pair<Int, Int>> = emptyList(),
    val motion: Pair<Int, Int> = 0 to 0, val buttons: Int = 0,
)

/** The whole picture, 320 by 200, each point the number of a colour. */
class Shown(val pixels: ByteArray, val palette: Palette)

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
