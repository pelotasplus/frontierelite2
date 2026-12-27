package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Picture
import dev.pelotasplus.frontier.draw.model.Air
import dev.pelotasplus.frontier.draw.model.BallData
import dev.pelotasplus.frontier.draw.model.Globe
import dev.pelotasplus.frontier.draw.model.Limb
import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Font
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Balls that were made up, in places worked out by hand. */
class GlobeTest {
    private val painter = SharpPainter(Made.program, Art(ByteArray(0x2A0), List(3) { Picture(it, false, false, 64, 64, 0, 0, ByteArray(4096)) }), Font(Made.program))
    private val numbers = Numbers(Made.program)
    private val colours = Colours()

    /** The eye over a point of the ball: how [high], in radii from its middle, and how far [up] it looks from level, in degrees; straight down is -90. */
    private class Eye(val high: Double, up: Double) {
        private val c = cos(up * PI / 180)
        private val s = sin(up * PI / 180)
        /** From the world, where y is up and z is ahead. */
        fun turned(x: Double, y: Double, z: Double) = doubleArrayOf(x, y * c - z * s, y * s + z * c)
        /** The point of the ball so many degrees ahead of the one below us. */
        fun ahead(degrees: Double) = turned(0.0, cos(degrees * PI / 180), sin(degrees * PI / 180))
        fun middle() = turned(0.0, -high * R, 0.0)
        /** Where a point of the ball is on the screen. */
        fun shown(v: DoubleArray, radius: Double = R) = middle().let { m -> List(3) { m[it] + radius * v[it] } }.let { (x, y, z) -> Point(159.5 + 256 * x / z, 84.5 - 256 * y / z) }
    }

    private fun DoubleArray.bytes() = IntArray(3) { (this[it] * 127).roundToInt() }
    private fun cap(at: DoubleArray, degrees: Double, flags: Int = 4) = BallData.Cap(flags, at.bytes(), (degrees / 180 * 512).roundToInt())

    private fun limb(eye: Eye) = Limb.of(numbers, 0x5000, 20, eye.middle().let { m -> IntArray(3) { m[it].roundToInt() } })

    private fun globe(eye: Eye, vararg borders: BallData.Border, sun: DoubleArray? = null, axes: IntArray = SQUARE): Globe {
        val middle = eye.middle().let { m -> IntArray(3) { m[it].roundToInt() } }
        val limb = assertNotNull(limb(eye))
        val rows = IntArray(4).also { if (sun != null) it[0] = 0x8000 }
        val ball = BallData(0x5000, 0, rows, -1, emptyList(), null, 0, emptyList(), borders.toList())
        return Globe(middle, limb, ball, axes, IntArray(3) { ((sun?.get(it) ?: 0.0) * 0x7FFF).toInt() }, 0x1234, 0x5678, intArrayOf(1, 0, 0))
    }

    private fun paint(globe: Globe, rows: Int = 1200): Areas {
        val item = Item.Banded(Path())
        item.entries = IntArray(16) { it }
        item.form = globe
        return Areas(painter.paint(DrawList().also { it.put(9, 1, item) }, colours, rows))
    }

    private fun assertNear(wanted: Double, got: Double, part: Double = 0.01) = assertTrue(got in wanted * (1 - part)..wanted * (1 + part), "$got, not $wanted")

    /** From above, 4 radii from the middle: a circle seen in its true size. */
    @Test fun aCapFromAbove() {
        val eye = Eye(4.0, -90.0)
        val got = paint(globe(eye, cap(eye.ahead(0.0), 30.0)))
        val angle = 85 * PI / 512
        val across = 256 * CAPS * sin(angle) / (4 - CAPS * cos(angle))
        assertNear(PI * across * across, got.of(colours.shade(1)))
        val ball = 256 / sqrt(15.0)
        assertNear(PI * (ball * ball - across * across), got.of(colours.shade(0)), 0.04)
        assertEquals(got.of(colours.shade(1)), paint(globe(eye, cap(eye.ahead(0.0), 30.0, 0x44))).of(colours.shade(1)), 1.0, "with the one on the far side")
        assertEquals(0.0, paint(globe(eye, cap(eye.ahead(180.0), 30.0))).of(colours.shade(1)))
    }

    @Test fun aCapThatHoldsTheWholeView() {
        val eye = Eye(1.001, -90.0)
        for ((ahead, is1) in listOf(0.0 to true, 180.0 to false, 90.0 to false)) {
            val got = paint(globe(eye, cap(eye.ahead(ahead), 30.0)))
            assertNear(320.0 * 168, got.of(colours.shade(if (is1) 1 else 0)), 1e-6)
        }
        // A little higher the caps have a border that could be seen.
        val higher = Eye(1.05, -90.0)
        assertNear(320.0 * 168, paint(globe(higher, cap(higher.ahead(0.0), 30.0))).of(colours.shade(1)), 1e-6)
        assertNear(320.0 * 168, paint(globe(higher, cap(higher.ahead(180.0), 100.0))).of(colours.shade(0)), 1e-6)
    }

    @Test fun nightIsAwayFromTheSun() {
        val eye = Eye(4.0, -90.0)
        val whole = PI * 256 * 256 / 15
        fun dark(sun: DoubleArray) = paint(globe(eye, sun = sun)).of(colours.shade(8))
        assertNear(whole / 2, dark(doubleArrayOf(1.0, 0.0, 0.0)), 0.04)
        assertNear(whole / 2, dark(doubleArrayOf(0.0, -1.0, 0.0)), 0.04)
        assertEquals(0.0, dark(doubleArrayOf(0.0, 0.0, -1.0)))
        assertNear(whole, dark(doubleArrayOf(0.0, 0.0, 1.0)), 0.04)
        val got = paint(globe(eye, sun = doubleArrayOf(1.0, 0.0, 0.0)))
        assertEquals(listOf(colours.shade(8), colours.shade(0)), listOf(got.at(130.0, 84.0), got.at(190.0, 84.0)))
    }

    @Test fun twoBordersGiveFourColours() {
        val eye = Eye(4.0, -90.0)
        val got = paint(globe(eye, cap(eye.ahead(0.0), 30.0), sun = doubleArrayOf(1.0, 0.0, 0.0)))
        assertEquals(listOf(8, 9, 1, 0).map { colours.shade(it) }, listOf(100.0, 145.0, 175.0, 220.0).map { got.at(it, 84.0) })
    }

    /** In a port the eye stands in the ball, by rounding. */
    @Test fun groundBelowAndSkyAbove() {
        for (high in listOf(0.99999, 1.0, 1.00001)) {
            val got = paint(globe(Eye(high, 0.0)))
            assertEquals(listOf(colours.shade(0), -1), listOf(got.at(160.0, 100.0), got.at(160.0, 60.0)), "$high")
            assertEquals(listOf(colours.shade(0), -1), listOf(got.at(3.0, 160.0), got.at(317.0, 5.0)), "$high")
        }
    }

    /** From one twentieth of a radius up the horizon is 17.8 degrees round the ball. */
    @Test fun capsAheadOfUsAndBehind() {
        for (up in listOf(0.0, 30.0, -30.0, -60.0)) {
            val eye = Eye(1.05, up)
            val got = paint(globe(eye, cap(eye.ahead(9.0), 4.0)))
            val horizon = eye.shown(eye.ahead(17.75)).y
            for ((degrees, wanted) in listOf(9.0 to 1, 6.5 to 1, 11.5 to 1, 3.0 to 0)) {
                val at = eye.shown(eye.ahead(degrees), if (wanted == 1) CAPS * R else R)
                if (at.y in maxOf(horizon, 0.0) + 1..167.0) assertEquals(colours.shade(wanted), got.at(at.x, at.y), "$up, $degrees: ${at.x}, ${at.y}")
            }
            val behind = paint(globe(eye, cap(eye.ahead(-12.0), 4.0)))
            assertEquals(0.0, behind.of(colours.shade(1)), "$up")
            assertEquals(got.of(colours.shade(1)) + got.of(colours.shade(0)), behind.of(colours.shade(0)), 1.0)
        }
    }

    /** The horizon is drawn some rows too high: night that goes over it goes on up to there. */
    @Test fun noGapBelowTheHorizon() {
        val eye = Eye(1.05, -20.0)
        val got = paint(globe(eye, sun = eye.ahead(-80.0)))
        var row = eye.shown(eye.ahead(14.0)).y
        var n = 0
        while (got.at(159.7, row) != -1) {
            assertEquals(colours.shade(8), got.at(159.7, row), "row $row")
            row -= 0.25
            n++
        }
        assertTrue(n > 20 && row > 0, "$n, $row")
    }

    /** A square of land right below us; its corners go round as the original's do. */
    @Test fun landIsInsideItsCoast() {
        fun land(x: Int, y: Int, size: Int, z: Int) = BallData.Land(4, 0, emptyList(), listOf(intArrayOf(x - size, y - size, z, 0), intArrayOf(x - size, y + size, z, 0), intArrayOf(x + size, y + size, z, 0), intArrayOf(x + size, y - size, z, 0)).let { if (z > 0) it else it.reversed() })
        val eye = Eye(4.0, -90.0)
        val got = paint(globe(eye, land(0, 0, 40, -120)))
        assertEquals(listOf(1, 0).map { colours.shade(it) }, listOf(got.at(160.0, 84.0), got.at(160.0, 30.0)))
        val side = 256 * 2 * 40 / 132.7 / (4 - 120 / 132.7)
        assertNear(side * side, got.of(colours.shade(1)), 0.1)
        assertEquals(0.0, paint(globe(eye, land(0, 0, 40, 120))).of(colours.shade(1)))
        // So low that its coast is out of view.
        assertNear(320.0 * 168, paint(globe(Eye(1.01, -90.0), land(0, 0, 40, -120))).of(colours.shade(1)), 1e-6)
        assertNear(320.0 * 168, paint(globe(Eye(1.01, -90.0), land(0, 0, 40, 120))).of(colours.shade(0)), 1e-6)
    }

    @Test fun nothingButNumbersInTheView() {
        val sun = doubleArrayOf(0.6, 0.0, 0.8)
        var seen = 0
        for (high in listOf(1.0, 1.0001, 1.02, 1.0215, 1.1, 40.0)) for (up in -90..90 step 15) {
            val eye = Eye(high, up.toDouble())
            if (limb(eye) == null) continue
            seen++
            val mesh = paint(globe(eye, cap(eye.ahead(10.0), 20.0), cap(eye.ahead(200.0), 80.0, 0x48), sun = sun)).mesh
            mesh.places.withIndex().firstOrNull { (i, v) -> v !in 0f..(if (i % 2 == 0) 320f else 168f) }?.let { println("$high $up ${it.index} ${it.value} of ${mesh.places.size}") }
            assertTrue(mesh.places.withIndex().all { (i, v) -> v in 0f..(if (i % 2 == 0) 320f else 168f) }, "$high, $up")
        }
        assertTrue(seen > 40, "$seen")
    }

    /** A saved game may hold any numbers: no light, a ball that is turned nowhere, or one with us in its very middle. */
    @Test fun nothingButNumbersWhateverASaveHolds() {
        val eye = Eye(1.1, -30.0)
        val land = BallData.Land(4, 0, emptyList(), listOf(intArrayOf(-40, -40, -120, 0), intArrayOf(-40, 40, -120, 0), intArrayOf(40, 40, -120, 0), intArrayOf(40, -40, -120, 0)))
        val dark = doubleArrayOf(0.0, 0.0, 0.0)
        val all = arrayOf(cap(eye.ahead(10.0), 20.0), cap(dark, 80.0, 0x48), land)
        val odd = hashMapOf("no light" to globe(eye, *all, sun = dark), "no axes" to globe(eye, *all, sun = eye.ahead(20.0), axes = IntArray(9)), "nothing" to globe(eye, *all, sun = dark, axes = IntArray(9)))
        val any = odd.getValue("no light").let { it.ball to eye.ahead(20.0).bytes() }
        for (size in intArrayOf(1, 0x4000, 0x5000, 0x7FFF)) for (fine in -7..24) for (z in 0..2) {
            val at = intArrayOf(0, 0, z)
            Limb.of(numbers, size, fine, at)?.let { odd["$size $fine $z"] = Globe(at, it, any.first, SQUARE, any.second, 1, 2, intArrayOf(1, 0, 0)) }
        }
        val bad = odd.filterValues { globe -> !paint(globe).mesh.places.withIndex().all { (i, v) -> v in 0f..(if (i % 2 == 0) 320f else 168f) } }.keys
        assertTrue(odd.size > 200 && bad.isEmpty(), "${bad.size} ${bad.take(8)}")
    }

    /** A layer that reaches from the horizon a hundredth farther from the point behind the ball. */
    @Test fun airLiesOverTheHorizon() {
        val eye = Eye(1.05, -15.0)
        val globe = globe(eye)
        val path = Path().also { it.fill(5) }
        val item = Item.Outlined(path).also { it.form = Air(globe, Air.HORIZON, Air.HORIZON / 100 * 101, 0) }
        val got = Areas(painter.paint(DrawList().also { it.put(9, 1, item) }, colours, 1200))
        val ground = paint(globe)
        var row = 0.0
        while (row < 168 && ground.at(160.0, row) == -1) row += 0.25
        assertEquals(colours.shade(5), got.at(160.0, row - 1))
        assertEquals(-1, got.at(160.0, row + 1))
        assertEquals(-1, got.at(160.0, 1.0))
    }

    private companion object {
        /** The radius that 5000h and 20 make. A power of two would not do: the original's numbers run over just below one. */
        const val R = 83886080.0
        const val CAPS = 0x82C0 / 32768.0
        val SQUARE = intArrayOf(0x7FFF, 0, 0, 0, 0x7FFF, 0, 0, 0, 0x7FFF)
    }
}
