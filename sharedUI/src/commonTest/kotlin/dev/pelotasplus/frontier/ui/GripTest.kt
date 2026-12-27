package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.screens.Hands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Fingers on the buttons, without a window. */
class GripTest {
    private val said = ArrayList<String>()
    private val grip = Grip({ said += "$it down" }, { said += "$it up" }, { said += it.toString(16) })
    private fun all() = said.toList().also { said.clear() }
    private fun placed(key: PadKey) = Placed(key, Room(100, 100, 50, 40))

    @Test fun aButton() {
        grip.down(1, placed(PadKey.FASTER))
        repeat(50) { grip.pass(Hands.FLIGHT) }
        assertEquals(setOf(PadKey.FASTER), grip.pressed)
        grip.up(1)
        assertEquals(listOf("FASTER down", "FASTER up"), all())
        assertTrue(grip.pressed.isEmpty())
    }

    @Test fun theRepeatComesAtTheThirteenthPass() {
        grip.down(1, placed(PadKey.MAP_NEARER))
        repeat(12) { grip.pass(Hands.STARS) }
        assertEquals(listOf("MAP_NEARER down"), all())
        grip.pass(Hands.STARS)
        assertEquals(listOf("f7"), all())
        repeat(6) { grip.pass(Hands.STARS) }
        assertEquals(listOf("f7", "f7", "f7"), all())
    }

    /** Twelve pixels beside it are still on it, and one that slid off does not come back. */
    @Test fun aThumbRollsAndSlides() {
        grip.down(1, placed(PadKey.FIRE))
        grip.move(1, 88f, 151f, 12f)
        assertEquals(listOf("FIRE down"), all())
        grip.move(1, 87.5f, 120f, 12f)
        assertEquals(listOf("FIRE up"), all())
        grip.move(1, 120f, 120f, 12f)
        assertTrue(grip.has(1))
        grip.up(1)
        assertEquals(emptyList(), all())
        assertTrue(!grip.has(1))
    }

    @Test fun twoFingersOnOneButton() {
        grip.down(1, placed(PadKey.FIRE))
        grip.down(2, placed(PadKey.FIRE))
        grip.up(1)
        assertEquals(listOf("FIRE down"), all())
        grip.up(2)
        assertEquals(listOf("FIRE up"), all())
    }

    @Test fun anotherScreenHasOthers() {
        grip.down(1, placed(PadKey.FASTER))
        grip.down(2, placed(PadKey.VIEW))
        grip.pass(Hands.PAGE)
        assertEquals(listOf("FASTER down", "VIEW down", "FASTER up"), all())
        grip.pass(Hands.NONE)
        assertEquals(listOf("VIEW up"), all())
        grip.pass(Hands.FLIGHT)
        grip.cancel()
        assertEquals(emptyList(), all())
    }

    /** Their numbers may come again, for fingers on the picture. */
    @Test fun whoIsCalledOffIsForgotten() {
        grip.down(1, placed(PadKey.FASTER))
        grip.down(2, placed(PadKey.FASTER))
        grip.cancel()
        assertEquals(listOf("FASTER down", "FASTER up"), all())
        assertFalse(grip.has(1) || grip.has(2))
        grip.up(1)
        assertEquals(emptyList(), all())
    }
}
