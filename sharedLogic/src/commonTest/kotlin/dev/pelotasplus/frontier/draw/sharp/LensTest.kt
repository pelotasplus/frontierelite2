package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.paint.Form
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** From before the camera to the screen, worked out by hand. */
class LensTest {
    private val lens = Lens()
    private val flat = Flat()

    private fun places(vararg p: Long) = LongArray(p.size) { p[it] shl Form.FINER }

    private fun cut(places: LongArray, sheet: DoubleArray? = null): List<Pair<Double, Double>> {
        lens.polygon(places, sheet, flat)
        return List(flat.count) { flat.x[it] to flat.y[it] }
    }

    private fun assertPlaces(wanted: List<Pair<Double, Double>>, got: List<Pair<Double, Double>>) {
        assertEquals(wanted.size, got.size, "$got")
        val start = got.indices.firstOrNull { abs(got[it].first - wanted[0].first) < 1e-6 && abs(got[it].second - wanted[0].second) < 1e-6 }
        assertTrue(start != null, "$got")
        for ((i, one) in wanted.withIndex()) got[(start + i) % got.size].let {
            assertTrue(abs(it.first - one.first) < 1e-6 && abs(it.second - one.second) < 1e-6, "$it, not $one, in $got")
        }
    }

    /** The original's rows are rounded up from below, so the middle of the view is the middle of its row 84; and to the left, half a point on average. */
    @Test fun straightAheadIsTheMiddle() {
        assertEquals(159.5 to 84.5, lens.screen(0.0, 0.0, 1000.0).let { it.x to it.y })
        assertEquals(415.5 to 84.5, lens.screen(1000.0, 0.0, 1000.0).let { it.x to it.y })
        assertEquals(159.5 to 84.5 - 128, lens.screen(0.0, 500.0, 1000.0).let { it.x to it.y })
    }

    @Test fun nearerThan100hIsAsAt100h() = assertEquals(259.5 to 84.5, lens.screen(100.0, 0.0, 0x80.toDouble()).let { it.x to it.y })

    /** 256 * 3000 / 256 is 3000, but 40 times that is brought down by halves below 1f00h: 120,000 to 7,500, and 40 up with it to 2.5. */
    @Test fun farOutComesBackByHalves() {
        assertEquals(3159.5 to 84.5, lens.near(3000.0, 0.0, 256.0).let { it.x to it.y })
        assertEquals(159.5 + 7500 to 84.5 - 2.5, lens.near(120_000.0, 40.0, 256.0).let { it.x to it.y })
        assertEquals(159.5 + 2.5 to 84.5 + 7500, lens.near(40.0, -120_000.0, 256.0).let { it.x to it.y })
        // So is a corner, but only one nearer than 1000h, by a depth that was brought down with the rest: 160,000 is a quarter of a quarter before it fits.
        assertEquals(159.5 + 5000, lens.screen(160_000.0, 0.0, 0x1000.toDouble()).x, 1e-6)
        assertEquals(159.5 + 160_000.0 / 64, lens.screen(160_000.0, 0.0, 0x4000.toDouble()).x, 1e-6)
        assertEquals(159.5 + 30_000 / 16.0, lens.screen(30_000.0, 0.0, 0x1000.toDouble()).x, 1e-6)
    }

    @Test fun insideNothingIsCut() = assertPlaces(
        listOf(159.5 to 84.5, 223.5 to 84.5, 159.5 to 20.5), cut(places(0, 0, 1024, 256, 0, 1024, 0, 256, 1024)),
    )

    /** One corner behind the eye: two new corners where the sides are 40h deep, each four times as large there. */
    @Test fun cutBeforeTheEye() = assertPlaces(
        listOf(119.5 to 74.5, 199.5 to 74.5, 159.5 + 4 * 10 to 84.5 + 4 * 12.5, 159.5 - 4 * 10 to 84.5 + 4 * 12.5),
        cut(places(-40, 10, 256, 40, 10, 256, 0, -20, 0)).let { got -> if (got.size == 4) got else error("$got") },
    )

    @Test fun allBehindIsNothing() {
        assertEquals(0, cut(places(0, 0, 63, 5, 5, -10, 9, 0, 0)).size)
        assertEquals(0, cut(places(0, 0, -5000, 5, 5, -10, 9, 0, 0)).size)
    }

    @Test fun beyondAnEdgeIsNothing() = assertEquals(0, cut(places(2000, 0, 1024, 3000, 0, 1024, 3000, 900, 1024)).size)

    @Test fun theLargestNumbers() {
        val most = 0x7FFFFFFFL
        for (p in listOf(places(most, most, 0x40, -most, most, 0x40, 0, -most, most), places(-most, 0, 0x40, most, 5, most, most, -most, 0x41), places(0, most, -most, 9, -most, most, most, 0, 0x40))) {
            for ((x, y) in cut(p)) assertTrue(x in 0.0..320.0 && y in 0.0..168.0, "$x, $y")
        }
    }

    /** The place in the picture goes with every cut: before the eye and at two edges. */
    @Test fun thePictureIsCutToo() {
        // A wall that comes towards us and past us on the right: x is always 200, so 256 * 200 / z is where it is seen.
        lens.polygon(places(200, 100, 2560, 200, 100, -512, 200, -100, -512, 200, -100, 2560), doubleArrayOf(0.0, 0.0, 64.0, 0.0, 64.0, 32.0, 0.0, 32.0), flat)
        assertTrue(flat.count >= 4)
        for (i in 0..<flat.count) {
            // A column tells the depth only as the depth's reciprocal: at the edge of the view it is 320.
            if (abs(flat.x[i] - 179.5) < 1e-6) assertEquals(0.0, flat.u[i], 1e-6)
            assertTrue(flat.u[i] in 0.0..64.0 && flat.v[i] in 0.0..32.0)
        }
        val edge = (0..<flat.count).filter { abs(flat.x[it] - 320) < 1e-6 }
        assertEquals(2, edge.size)
    }
}
