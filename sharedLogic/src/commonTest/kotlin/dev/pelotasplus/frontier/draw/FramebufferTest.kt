package dev.pelotasplus.frontier.draw

import dev.pelotasplus.frontier.data.ImportException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FramebufferTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    /** One solid picture of [width] by 1 and the end mark. */
    private fun file(width: Int, vararg packed: Int) = bytes(8 + width, 0, 0, 1, width, 0, 0, 0, 0, 0, *packed, 0, 0)

    @Test fun aRunCopiesOverItself() {
        val picture = readPictures(file(6, 2, 1, 2, 0xE0, 2)).single()
        assertContentEquals(bytes(1, 2, 1, 2, 1, 2), picture.pixels)
    }

    @Test fun damagedPicturesAreRefused() {
        val bad = listOf(
            file(6, 0), file(6, 2, 1, 2, 0xE0, 3), file(6, 7, 1, 2, 3, 4, 5, 6, 7), file(6, 2, 1, 2), file(6, 2, 1, 2, 0xE0), ByteArray(0), bytes(1),
            file(6, 2, 1, 2, 0xE0, 2) + 1, file(6, 2, 1, 2, 0xE0, 0), bytes(8, 0, 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        )
        for ((i, data) in bad.withIndex()) assertFailsWith<ImportException>("$i") { readPictures(data) }
    }

    @Test fun picturesStayInsideTheirBox() {
        val picture = Picture(0, true, false, 3, 2, 0, 0, bytes(1, 0, 2, 3, 4, 5))
        val screen = Framebuffer()
        screen.pixels.fill(9)
        screen.picture(picture, 319, 199)
        screen.picture(picture, -1, -1)
        screen.picture(picture, 400, 0)
        screen.picture(picture, 0, -5)
        screen.picture(picture, 10, 10, 11, 10, 1, 1)
        assertEquals(mapOf(63999 to 1, 0 to 4, 1 to 5), screen.pixels.withIndex().filter { it.value.toInt() != 9 }.associate { it.index to it.value.toInt() })
        assertTrue(picture.seeThrough)
    }

    @Test fun aPictureStandsAwayFromItsPlace() {
        val screen = Framebuffer()
        screen.picture(Picture(0, false, false, 1, 1, 2, -4, bytes(7)), 10, 20)
        assertEquals(listOf(320 * 16 + 12), screen.pixels.indices.filter { screen.pixels[it].toInt() == 7 })
    }
}
