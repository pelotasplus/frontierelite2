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
        assertEquals('q'.code, codeOf(Button.A, 'Q'.code))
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
        assertNull(codeOf(Button.F5, 0))
    }
}
