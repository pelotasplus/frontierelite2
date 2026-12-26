package dev.pelotasplus.frontier.ui

import androidx.compose.ui.input.key.Key as Button
import dev.pelotasplus.frontier.screens.Key

private val PLACES = mapOf(
    Button.One to '1', Button.Two to '2', Button.Three to '3', Button.Four to '4', Button.Five to '5',
    Button.NumPad1 to '1', Button.NumPad2 to '2', Button.NumPad3 to '3', Button.NumPad4 to '4', Button.NumPad5 to '5',
).mapValues { it.value.code } + mapOf(
    Button.DirectionLeft to Key.LEFT, Button.DirectionRight to Key.RIGHT, Button.DirectionUp to Key.UP, Button.DirectionDown to Key.DOWN,
    Button.Escape to Key.ESCAPE, Button.Spacebar to Key.SPACE, 
    Button.Minus to Key.NEARER, Button.NumPadSubtract to Key.NEARER, Button.Equals to Key.FARTHER, Button.Plus to Key.FARTHER,
    Button.NumPadAdd to Key.FARTHER, Button.Backspace to 8, Button.Enter to 0x0D, Button.NumPadEnter to 0x0D,
)

private val FUNCTIONS = listOf(Button.F1, Button.F2, Button.F3, Button.F4, Button.F5, Button.F6, Button.F7, Button.F8, Button.F9, Button.F10)

/** With Shift these are the five paces of time. */
private const val WITH_SHIFT = 0xC1
private const val PACES = 5

/** The numbers of the keys on the keyboard of the original's time; the grey ones have 80h more. */
private val SCANS = buildMap {
    fun row(first: Int, keys: List<Button>) = keys.forEachIndexed { i, key -> put(key, first + i) }
    row(0x01, listOf(Button.Escape, Button.One, Button.Two, Button.Three, Button.Four, Button.Five, Button.Six, Button.Seven, Button.Eight, Button.Nine, Button.Zero, Button.Minus, Button.Equals))
    row(0x10, listOf(Button.Q, Button.W, Button.E, Button.R, Button.T, Button.Y, Button.U, Button.I, Button.O, Button.P))
    row(0x1E, listOf(Button.A, Button.S, Button.D, Button.F, Button.G, Button.H, Button.J, Button.K, Button.L))
    row(0x2C, listOf(Button.Z, Button.X, Button.C, Button.V, Button.B, Button.N, Button.M, Button.Comma, Button.Period, Button.Slash))
    FUNCTIONS.forEachIndexed { i, key -> put(key, 0x3B + i) }
    putAll(
        mapOf(
            Button.Enter to 0x1C, Button.NumPadEnter to 0x1C, Button.ShiftLeft to 0x2A, Button.ShiftRight to 0x36, Button.AltLeft to 0x38,
            Button.AltRight to 0xB8, Button.Spacebar to 0x39, Button.NumPad8 to 0x48, Button.NumPad4 to 0x4B, Button.NumPad6 to 0x4D,
            Button.NumPad2 to 0x50, Button.DirectionUp to 0xC8, Button.DirectionLeft to 0xCB, Button.DirectionRight to 0xCD,
            Button.DirectionDown to 0xD0, Button.Insert to 0xD2, Button.MoveHome to 0xC7,
            // There they would be ways of the arrows: here they do what stands on them.
            Button.NumPadSubtract to 0x0C, Button.NumPadAdd to 0x0D, Button.Plus to 0x0D,
        )
    )
}

fun scanOf(key: Button): Int? = SCANS[key]

/** What a French keyboard writes with the keys of the digits. The fourth may be the English apostrophe as well, and is none then. */
private const val WITHOUT_SHIFT = "&é\"'("

/** The original's code of a key: digits by their place on the keyboard, letters by what they write, large and small. Null for one the game leaves alone. */
fun codeOf(key: Button, letter: Int, isShifted: Boolean = false): Int? = letter.takeIf { it == '_'.code } ?: PLACES[key] ?: functionOf(key, isShifted) ?: when (val c = if (letter in 0x21..0xFFFD) letter.toChar() else return null) {
    in WITHOUT_SHIFT -> if (isShifted || key == Button.Apostrophe && c == '\'') c.code else '1'.code + WITHOUT_SHIFT.indexOf(c)
    '+' -> Key.FARTHER
    '-' -> Key.NEARER
    in '!'..'~' -> c.code
    else -> Key.OTHER
}

private fun functionOf(key: Button, isShifted: Boolean): Int? {
    val n = FUNCTIONS.indexOf(key)
    return if (n < 0) null else if (isShifted && n < PACES) WITH_SHIFT + n else Key.F1 + n
}
