package dev.pelotasplus.frontier.ui

import androidx.compose.ui.input.key.Key as Button
import dev.pelotasplus.frontier.screens.Key

private val PLACES = mapOf(
    Button.One to '1', Button.Two to '2', Button.Three to '3', Button.Four to '4', Button.Five to '5',
    Button.NumPad1 to '1', Button.NumPad2 to '2', Button.NumPad3 to '3', Button.NumPad4 to '4', Button.NumPad5 to '5',
).mapValues { it.value.code } + mapOf(
    Button.DirectionLeft to Key.LEFT, Button.DirectionRight to Key.RIGHT, Button.DirectionUp to Key.UP, Button.DirectionDown to Key.DOWN,
    Button.Escape to Key.ESCAPE, Button.Spacebar to Key.SPACE, Button.F1 to Key.F1, Button.F2 to Key.F2, Button.F3 to Key.F3,
    Button.Minus to Key.NEARER, Button.NumPadSubtract to Key.NEARER, Button.Equals to Key.FARTHER, Button.Plus to Key.FARTHER,
    Button.NumPadAdd to Key.FARTHER, Button.Backspace to 8, Button.Enter to 0x0D, Button.NumPadEnter to 0x0D,
)

/** What a French keyboard writes with the keys of the digits. The fourth may be the English apostrophe as well, and is none then. */
private const val WITHOUT_SHIFT = "&é\"'("

/** The original's code of a key: digits by their place on the keyboard, letters by what they write. Null for one the game leaves alone. */
fun codeOf(key: Button, letter: Int, isShifted: Boolean = false): Int? = PLACES[key] ?: when (val c = if (letter in 0x21..0xFFFD) letter.toChar() else return null) {
    in WITHOUT_SHIFT -> if (isShifted || key == Button.Apostrophe && c == '\'') c.code else '1'.code + WITHOUT_SHIFT.indexOf(c)
    '+' -> Key.FARTHER
    '-' -> Key.NEARER
    in 'A'..'Z' -> c.lowercaseChar().code
    in '!'..'~' -> c.code
    else -> Key.OTHER
}
