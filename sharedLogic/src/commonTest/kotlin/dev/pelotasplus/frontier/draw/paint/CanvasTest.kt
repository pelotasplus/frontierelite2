package dev.pelotasplus.frontier.draw.paint

import dev.pelotasplus.frontier.draw.Picture
import dev.pelotasplus.frontier.numbers.Dice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CanvasTest {
    private val dice = Dice()
    private val art = Art(ByteArray(0x2A0) { if (it % 32 < 13) (it % 7 + 1).toByte() else -1 }, listOf(picture(0, 16, 16), picture(1, 250, 40), picture(2, 1, 1)))

    private fun picture(number: Int, width: Int, height: Int) =
        Picture(number, seeThrough = false, staysPacked = false, width = width, height = height, dx = 0, dy = 0, pixels = ByteArray(width * height) { (it % 7).toByte() })

    /** Most of them near the view, some as far away as 16 bits can say. */
    private fun place(): Int = when (dice.below(4)) {
        0 -> dice.raw().toShort().toInt()
        1 -> dice.below(1000) - 340
        else -> dice.below(330) - 5
    }

    private fun places(n: Int) = IntArray(n) { place() }

    @Test fun nothingIsWrittenOutside() {
        val size = 320 * 168
        val canvas = Canvas(art, ByteArray(size + 1000) { 77 })
        val outline = Outline()
        val bands = Bands()
        repeat(4_400) { i ->
            when (i % 11) {
                0 -> places(4).let { canvas.line(it[0] / 8, it[1] / 8, it[2] / 8, it[3] / 8, 1) }
                1 -> canvas.triangle(places(6), 2)
                2 -> canvas.quad(places(8), 3)
                3 -> canvas.quadChecked(places(8), 3)
                4 -> canvas.discChecked(place(), place(), dice.below(0x500), 4)
                5 -> canvas.disc(place(), place(), dice.below(0x100), 4)
                6 -> canvas.beacon(place(), place(), place() / 32, 5)
                7 -> canvas.texturedTriangle(places(6), i % 3, IntArray(8) { it })
                8 -> canvas.texturedQuad(places(8), i % 3 or (dice.below(8) shl 12), IntArray(8) { it })
                9 -> canvas.thinCurve(places(8), 6)
                else -> {
                    outline.reset()
                    bands.reset()
                    repeat(dice.below(30)) {
                        val p = places(8)
                        if (it % 2 == 0) outline.line(p[0], p[1], p[2], p[3]) else outline.curve(p)
                        if (it % 2 == 0) bands.line(p[0], p[1], p[2], p[3], 4 * (it % 3)) else bands.curve(p, 4 * (it % 3))
                        bands.left(dice.below(169), 4)
                    }
                    outline.fill(canvas, 7)
                    bands.fill(canvas, IntArray(64) { it })
                }
            }
        }
        assertEquals(emptyList(), (size..<size + 1000).filter { canvas.pixels[it] != 77.toByte() })
        assertTrue((0..<size).count { canvas.pixels[it] != 77.toByte() } > size / 2)
    }

    @Test fun aDiscOfEverySize() {
        val canvas = Canvas(art, ByteArray(320 * 168))
        val seen = (0..0x400).map { size ->
            canvas.clear(0)
            canvas.disc(160, 84, size, 1)
            canvas.pixels.count { it == 1.toByte() }
        }
        assertEquals(listOf(1, 4, 5, 9), seen.take(4))
        assertTrue((10..<100).all { seen[it + 2] > seen[it] })
        assertEquals(0, seen[0x3F0])
    }

    @Test fun aShapeWithoutHeight() {
        val canvas = Canvas(art)
        for (p in listOf(intArrayOf(5, 9, 90, 9, 40, 9, 60, 9), IntArray(8) { 50 }, IntArray(8) { if (it % 2 == 0) 50 else it * 9 })) {
            canvas.triangle(p.copyOf(6), 1)
            canvas.quad(p, 1)
            canvas.texturedTriangle(p.copyOf(6), 0, IntArray(8))
            canvas.texturedQuad(p, 0, IntArray(8))
            canvas.line(p[0], p[1], p[2], p[3], 1)
            canvas.thinCurve(p, 1)
            Outline().apply { line(p[0], p[1], p[2], p[3]); fill(canvas, 1) }
        }
    }

    @Test fun moreCrossingsThanRoom() {
        val canvas = Canvas(art, ByteArray(320 * 168))
        val outline = Outline()
        for (i in 0..<400) {
            val x = i % 300
            if (i % 2 == 0) outline.line(x, 2, x + 1, 90) else outline.line(x, 90, x + 1, 2)
        }
        outline.fill(canvas, 9)
        assertTrue((91 * 320..<168 * 320).all { canvas.pixels[it] == 0.toByte() })
    }

    /** Ten in a row are kept apart; the eleventh of row 2 lies on what says where the shape ends. */
    @Test fun theEleventhCrossing() {
        for (more in 7..9) {
            val canvas = Canvas(art, ByteArray(320 * 168))
            val outline = Outline()
            outline.line(100, 0, 100, 100)
            outline.line(200, 0, 200, 100)
            repeat(more) { outline.line(20, 2, 20, 3) }
            outline.fill(canvas, 9)
            assertEquals(if (more + 2 > 10) 0 else 9, canvas.pixels[320 * 50 + 150].toInt(), "$more more")
        }
    }
}
