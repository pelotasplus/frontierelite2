package dev.pelotasplus.frontier.draw.sharp

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The area and the triangles of a mesh, for tests that need no screen. */
internal class Areas(val mesh: Mesh) {
    val triangles get() = mesh.count / 3
    private fun x(i: Int) = mesh.places[2 * i].toDouble()
    private fun y(i: Int) = mesh.places[2 * i + 1].toDouble()
    private fun shade(i: Int) = mesh.shades[i].toInt() and 0xFF

    fun of(shade: Int): Double = (0..<triangles).filter { shade(3 * it) == shade }.sumOf { n ->
        val a = 3 * n
        abs((x(a + 1) - x(a)) * (y(a + 2) - y(a)) - (x(a + 2) - x(a)) * (y(a + 1) - y(a))) / 2
    }

    /** The number of the last triangle over a place, or -1. */
    fun at(px: Double, py: Double): Int = (triangles - 1 downTo 0).firstOrNull { n ->
        val a = 3 * n
        fun side(i: Int, j: Int) = (x(j) - x(i)) * (py - y(i)) - (y(j) - y(i)) * (px - x(i))
        val one = side(a, a + 1)
        val two = side(a + 1, a + 2)
        val three = side(a + 2, a)
        one >= 0 && two >= 0 && three >= 0 || one <= 0 && two <= 0 && three <= 0
    }?.let { shade(3 * it) } ?: -1

    val corners get() = (0..<mesh.count).map { x(it) to y(it) }.toSet()
}

class SweepTest {
    private val sweep = Sweep()

    private fun Sweep.shape(vararg p: Double, change: Int = 1) {
        for (i in p.indices step 2) edge(p[i], p[i + 1], p[(i + 2) % p.size], p[(i + 3) % p.size], change)
    }

    private fun filled(shades: (Int) -> Int = { if (it != 0) 7 else -1 }) = Weaver().let { sweep.fill(it, shades); Areas(it.done(Sheet.EMPTY)) }

    @Test fun aSquareIsTwoTriangles() {
        sweep.reset()
        sweep.shape(10.25, 20.5, 50.75, 20.5, 50.75, 60.125, 10.25, 60.125)
        val got = filled()
        assertEquals(2, got.triangles)
        assertEquals(setOf(10.25 to 20.5, 50.75 to 20.5, 50.75 to 60.125, 10.25 to 60.125), got.corners)
    }

    /** A side without a place is none: whatever a planet out of an odd saved game comes to, no such number may reach the graphics card. */
    @Test fun aSideThatIsNowhereIsLeftOut() {
        for (odd in doubleArrayOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) for (k in 0..3) {
            sweep.reset()
            sweep.shape(10.0, 10.0, 50.0, 10.0, 50.0, 60.0, 10.0, 60.0)
            val p = doubleArrayOf(20.0, 20.0, 30.0, 90.0).also { it[k] = odd }
            sweep.edge(p[0], p[1], p[2], p[3])
            val got = filled()
            assertEquals(2000.0, got.of(7), 0.01, "$odd $k")
            assertTrue(got.corners.all { (x, y) -> x.isFinite() && y.isFinite() }, "$odd $k")
        }
    }

    @Test fun aHoleStays() {
        sweep.reset()
        sweep.shape(10.0, 10.0, 110.0, 10.0, 110.0, 110.0, 10.0, 110.0)
        sweep.shape(40.0, 40.0, 80.0, 40.0, 80.0, 80.0, 40.0, 80.0)
        val got = filled()
        assertEquals(10_000.0 - 1600, got.of(7), 0.01)
        assertEquals(-1, got.at(60.0, 60.0))
        assertEquals(7, got.at(20.0, 60.0))
        assertTrue(got.triangles <= 8, "${got.triangles}")
    }

    @Test fun aBowTie() {
        sweep.reset()
        sweep.shape(20.0, 20.0, 100.0, 100.0, 100.0, 20.0, 20.0, 100.0)
        val got = filled()
        assertEquals(3200.0, got.of(7), 0.01)
        assertEquals(listOf(7, 7, -1, -1), listOf(got.at(25.0, 60.0), got.at(95.0, 60.0), got.at(60.0, 30.0), got.at(60.0, 90.0)))
        assertTrue(got.corners.any { abs(it.first - 60) < 1e-4 && abs(it.second - 60) < 1e-4 })
    }

    @Test fun twoShapesGiveFourColours() {
        sweep.reset()
        sweep.shape(0.0, 0.0, 320.0, 0.0, 320.0, 168.0, 0.0, 168.0, change = 0x100)
        sweep.shape(50.0, 50.0, 150.0, 50.0, 150.0, 120.0, 50.0, 120.0, change = 4)
        sweep.shape(100.0, 30.0, 200.0, 30.0, 200.0, 90.0, 100.0, 90.0, change = 8)
        val got = filled { if (it and 0x100 == 0) -1 else 40 + (it and 0xFF) / 4 }
        assertEquals(listOf(40, 41, 42, 43), listOf(got.at(10.0, 10.0), got.at(60.0, 60.0), got.at(190.0, 40.0), got.at(120.0, 70.0)))
        assertEquals(listOf(7000.0 - 2000, 6000.0 - 2000, 2000.0), listOf(41, 42, 43).map { got.of(it) }.map { kotlin.math.round(it) })
        assertEquals(320.0 * 168, listOf(40, 41, 42, 43).sumOf { got.of(it) }, 0.5)
    }

    /** What lies beside the view counts for what is in it, and nothing is painted there. */
    @Test fun beyondTheEdges() {
        sweep.reset()
        sweep.shape(-1000.0, -50.0, 1000.0, -50.0, 1000.0, 84.0, -1000.0, 84.0)
        assertEquals(320.0 * 84, filled().of(7), 0.01)
        sweep.reset()
        sweep.shape(-100.0, 0.0, 100.0, 200.0, -100.0, 200.0)
        val got = filled()
        assertTrue(got.corners.all { it.first in 0.0..320.0 && it.second in 0.0..168.0 }, "${got.corners}")
        assertEquals(68.0 * 68 / 2, got.of(7), 0.01)
    }

    @Test fun aPlainShapeBesideACoastStaysWhole() {
        sweep.reset()
        sweep.shape(200.0, 10.0, 300.0, 10.0, 300.0, 160.0, 200.0, 160.0)
        val coast = DoubleArray(1000) { i -> if (i % 2 == 0) 50 + 20.0 * (i / 2 % 2) + i / 100.0 else 10 + 150.0 * (i / 2) / 499 }
        sweep.shape(*coast, 10.0, 160.0, 10.0, 10.0)
        val mesh = Weaver().also { w -> sweep.fill(w) { if (it != 0) 7 else -1 } }.done(Sheet.EMPTY)
        val right = (0..<mesh.count step 3).count { n -> (0..2).all { mesh.places[2 * (n + it)] >= 200f } }
        assertEquals(2, right)
    }

    @Test fun manyEdges() {
        val dice = Random(5)
        sweep.reset()
        val p = DoubleArray(4000) { i -> kotlin.math.PI * 2 * (i / 2) / 2000 + 0 * i }
        for (i in 0..<2000) {
            val a = p[2 * i]
            val r = 60 + 15 * dice.nextDouble()
            p[2 * i] = 160 + r * kotlin.math.cos(a)
            p[2 * i + 1] = 84 + r * kotlin.math.sin(a)
        }
        sweep.shape(*p)
        assertTrue(filled().triangles <= 8000, "${filled().triangles}")
    }

    /** Against a count of points, even and odd. */
    @Test fun randomShapes() {
        val dice = Random(1993)
        repeat(50) { round ->
            sweep.reset()
            val n = dice.nextInt(3, 12)
            val p = DoubleArray(2 * n) { if (it % 2 == 0) dice.nextDouble(-40.0, 360.0) else dice.nextDouble(-20.0, 190.0) }
            sweep.shape(*p)
            val got = filled()
            var inside = 0
            var same = 0
            for (py in 0..<168) for (px in 0..<320) {
                val x = px + 0.5
                val y = py + 0.5
                var isIn = false
                for (i in 0..<n) {
                    val j = (i + 1) % n
                    val ay = p[2 * i + 1]
                    val by = p[2 * j + 1]
                    if (ay > y != by > y && x < p[2 * i] + (p[2 * j] - p[2 * i]) * (y - ay) / (by - ay)) isIn = !isIn
                }
                if (isIn) inside++
                if (px % 16 == 0 && py % 12 == 0) if ((got.at(x, y) == 7) == isIn) same++
            }
            assertEquals(20 * 14, same, "shape $round")
            assertTrue(abs(got.of(7) - inside) <= 0.01 * inside + 40, "shape $round: ${got.of(7)}, not $inside")
        }
    }
}
