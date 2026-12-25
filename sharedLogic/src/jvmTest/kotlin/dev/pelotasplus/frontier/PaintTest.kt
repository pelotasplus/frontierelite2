package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Outline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaintTest {
    private val art by lazy { Art(Original.program) }

    @Test fun everyFill() {
        val used = HashMap<String, Int>()
        for (case in Reference.stream("fills")) {
            val canvas = Canvas(art, case.bytes("empty"))
            case.ints("edges").copyInto(canvas.edges)
            val outline = Outline()
            for (call in case.list("calls").map { it.list }) {
                val name = call[0].text
                val n = call[1].numbers()
                val colour = call[2].int
                val more = call[3].numbers()
                used[name] = (used[name] ?: 0) + 1
                fun inks() = more.copyOfRange(1, 9)
                when (name) {
                    "line" -> canvas.line(n[0], n[1], n[2], n[3], colour)
                    "triangle" -> canvas.triangle(n, colour)
                    "quad" -> canvas.quad(n, colour)
                    "quad_checked" -> canvas.quadChecked(n, colour)
                    "disc" -> canvas.disc(n[0], n[1], n[2], colour)
                    "disc_checked" -> canvas.discChecked(n[0], n[1], n[2], colour)
                    "beacon" -> canvas.beacon(n[0], n[1], n[2], colour)
                    "textured_triangle" -> canvas.texturedTriangle(n, more[0], inks())
                    "textured_quad" -> canvas.texturedQuad(n, more[0], inks())
                    "add_line" -> outline.line(n[0], n[1], n[2], n[3])
                    "add_curve" -> outline.curve(n)
                    "thin_curve" -> canvas.thinCurve(n, colour)
                    "fill" -> { outline.fill(canvas, colour); outline.reset() }
                    else -> error("filler $name")
                }
            }
            same(case.name, case.bytes("pixels"), canvas.pixels)
        }
        assertEquals(13, used.size, "$used")
        assertTrue(used.values.all { it >= 4 }, "$used")
    }

    @Test fun everyBeacon() {
        for (case in Reference.stream("beacons-alone")) {
            val canvas = Canvas(art, ByteArray(320 * 168))
            canvas.beacon(case.int("x"), case.int("y"), case.int("size"), 9)
            same("${case.json["x"]}, ${case.json["y"]}, ${case.json["size"]}", case.bytes("pixels"), canvas.pixels)
        }
    }
}

/** Fails with the first pixel that differs. */
fun same(name: String, theirs: ByteArray, ours: ByteArray) {
    val said = difference(theirs, ours) ?: return
    throw AssertionError("$name: $said")
}

fun difference(theirs: ByteArray, ours: ByteArray): String? {
    val wrong = theirs.indices.filter { theirs[it] != ours[it] }
    if (wrong.isEmpty()) return null
    val at = wrong[0]
    fun hex(v: Byte) = (v.toInt() and 0xFF).toString(16)
    return "${wrong.size} pixels differ, the first at ${at % 320}, ${at / 320}: ${hex(ours[at])}, not ${hex(theirs[at])}"
}
