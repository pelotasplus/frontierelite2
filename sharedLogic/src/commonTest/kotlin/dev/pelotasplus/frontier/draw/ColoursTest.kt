package dev.pelotasplus.frontier.draw

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ColoursTest {
    @Test fun moreColoursThanShades() {
        val colours = Colours()
        repeat(5) { pass ->
            colours.free()
            val entries = List(300) { colours.ask(0x123 * pass + 13 * it) }
            colours.settle()
            assertTrue(entries.all { colours.shade(it) in 0..255 }, "pass $pass")
            assertTrue(entries.toSet().size > 100)
        }
    }

    @Test fun aColourKeepsItsShadeWhileItIsAskedFor() {
        val colours = Colours()
        val shades = List(4) {
            colours.free()
            val entry = colours.ask(0x7A3)
            colours.settle()
            colours.shade(entry)
        }
        assertEquals(1, shades.toSet().size)
        assertTrue(shades[0] >= 0x80)
    }

    @Test fun theGreysAreFixed() {
        val colours = Colours()
        assertEquals(listOf(0x10, 0x1F), listOf(0xFFF, 0).map { colours.shade(colours.ask(it)) })
    }
}
