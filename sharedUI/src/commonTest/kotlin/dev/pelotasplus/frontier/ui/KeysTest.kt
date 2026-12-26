package dev.pelotasplus.frontier.ui

import androidx.compose.ui.input.key.Key as Button
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeysTest {
    @Test fun digitsByTheirPlace() {
        assertEquals('1'.code, codeOf(Button.One, '&'.code))
        assertEquals('5'.code, codeOf(Button.NumPad5, 0))
        for ((i, c) in "&é\"'(".withIndex()) assertEquals('1'.code + i, codeOf(Button.Unknown, c.code))
    }

    /** Elsewhere these signs are no digits: written with Shift, or by a key of their own. */
    @Test fun signsAreNoDigits() {
        for ((key, c) in listOf(Button.Seven to '&', Button.Nine to '(', Button.Apostrophe to '"')) assertEquals(c.code, codeOf(key, c.code, isShifted = true))
        assertEquals('\''.code, codeOf(Button.Apostrophe, '\''.code))
    }

    @Test fun lettersByWhatTheyWrite() {
        assertEquals('q'.code, codeOf(Button.A, 'q'.code))
        // As typed: in a name they are large and small.
        assertEquals('Q'.code, codeOf(Button.A, 'Q'.code, isShifted = true))
        assertEquals('_'.code, codeOf(Button.Minus, '_'.code, isShifted = true))
        assertEquals(Key.NEARER, codeOf(Button.Minus, '-'.code))
        assertEquals(Key.OTHER, codeOf(Button.Unknown, 'ß'.code))
    }

    @Test fun nearerAndFarther() {
        assertEquals(Key.FARTHER, codeOf(Button.Equals, '+'.code))
        assertEquals(Key.FARTHER, codeOf(Button.Unknown, '+'.code))
        assertEquals(Key.NEARER, codeOf(Button.NumPadSubtract, 0))
    }

    /** Shift, a dead key and the window's own keys start no game. */
    @Test fun keysOfTheWindow() {
        for (letter in listOf(0, -1, 0xFFFF, 9)) assertNull(codeOf(Button.ShiftLeft, letter))
        assertNull(codeOf(Button.F11, 0))
    }

    @Test fun functionKeys() {
        val all = listOf(Button.F1, Button.F2, Button.F3, Button.F4, Button.F5, Button.F6, Button.F7, Button.F8, Button.F9, Button.F10)
        assertEquals((0xF1..0xFA).toList(), all.map { codeOf(it, 0) })
        // With Shift the first five are the paces of time.
        assertEquals((0xC1..0xC5) + (0xF6..0xFA), all.map { codeOf(it, 0, isShifted = true) })
    }

    @Test fun numbersOnTheKeyboard() {
        val wanted = mapOf(
            Button.Escape to 0x01, Button.One to 0x02, Button.Zero to 0x0B, Button.Minus to 0x0C, Button.Equals to 0x0D, Button.Q to 0x10, Button.P to 0x19,
            Button.Enter to 0x1C, Button.NumPadEnter to 0x1C, Button.A to 0x1E, Button.L to 0x26, Button.ShiftLeft to 0x2A, Button.Z to 0x2C,
            Button.M to 0x32, Button.Comma to 0x33, Button.Period to 0x34, Button.Slash to 0x35, Button.ShiftRight to 0x36, Button.AltLeft to 0x38,
            Button.AltRight to 0xB8, Button.Spacebar to 0x39, Button.F1 to 0x3B, Button.F10 to 0x44, Button.NumPad8 to 0x48, Button.NumPad4 to 0x4B,
            Button.NumPad6 to 0x4D, Button.NumPad2 to 0x50, Button.DirectionUp to 0xC8, Button.DirectionLeft to 0xCB, Button.DirectionRight to 0xCD,
            Button.DirectionDown to 0xD0, Button.Insert to 0xD2, Button.MoveHome to 0xC7, Button.NumPadAdd to 0x0D, Button.NumPadSubtract to 0x0C,
        )
        assertEquals(wanted, wanted.mapValues { scanOf(it.key) })
        assertNull(scanOf(Button.Tab))
        assertNull(scanOf(Button.CtrlLeft))
    }

    /** What only changes others or the pointer writes nothing. */
    @Test fun keysThatAreOnlyHeld() {
        for (key in listOf(Button.ShiftLeft, Button.ShiftRight, Button.AltLeft, Button.Insert, Button.MoveHome)) assertNull(codeOf(key, 0))
    }
}
