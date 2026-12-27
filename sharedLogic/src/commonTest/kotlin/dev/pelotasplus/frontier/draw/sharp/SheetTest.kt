package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.Picture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SheetTest {
    private fun picture(n: Int, wide: Int = 64, high: Int = 64) = Picture(n, false, false, wide, high, 0, 0, ByteArray(wide * high) { ((it / wide + it) % 8).toByte() })
    private fun inks(from: Int) = IntArray(8) { from + it }

    @Test fun eachOnceForItsColours() {
        val maker = SheetMaker()
        val one = assertNotNull(maker.place(picture(1), inks(0x80)))
        assertSame(one, maker.place(picture(1), inks(0x80)))
        val other = assertNotNull(maker.place(picture(1), inks(0xF0)))
        assertTrue(one.x != other.x || one.y != other.y)
        val sheet = maker.done()
        for (slot in listOf(one to 0x80, other to 0xF0)) for (row in 0..63) for (i in 0..63) {
            assertEquals(slot.second + (row + 64 * row + i) % 8 and 0xFF, sheet.shades[sheet.wide * (slot.first.y + row) + slot.first.x + i].toInt() and 0xFF)
        }
    }

    @Test fun theyDoNotOverlap() {
        val maker = SheetMaker()
        val sizes = listOf(64 to 64, 32 to 16, 64 to 32, 128 to 64, 8 to 8, 320 to 100)
        val slots = List(30) { n -> assertNotNull(maker.place(sizes[n % 6].let { picture(n, it.first, it.second) }, inks(1))) }
        for ((i, a) in slots.withIndex()) {
            assertTrue(a.x >= Sheet.WHITE || a.y >= Sheet.WHITE, "on the white")
            for (b in slots.drop(i + 1)) assertTrue(a.x + a.wide <= b.x || b.x + b.wide <= a.x || a.y + a.high <= b.y || b.y + b.high <= a.y)
        }
        val sheet = maker.done()
        assertTrue(slots.all { it.x + it.wide <= sheet.wide && it.y + it.high <= sheet.high })
    }

    @Test fun aFullOneSaysSoAndIsEmptyAgain() {
        val maker = SheetMaker()
        var n = 0
        while (maker.place(picture(n), inks(n)) != null) n++
        assertTrue(n in 120..128, "$n")
        assertNull(maker.place(picture(500), inks(3)))
        maker.done()
        assertNotNull(maker.place(picture(500), inks(3)))
    }
}
