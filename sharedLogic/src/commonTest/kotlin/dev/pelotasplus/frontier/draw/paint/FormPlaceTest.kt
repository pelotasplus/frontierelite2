package dev.pelotasplus.frontier.draw.paint

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

/** The place in space of what is half way between two points on the screen. */
class FormPlaceTest {
    private fun place(x: Int, y: Int, z: Int) = longArrayOf(x.toLong() shl Form.FINER, y.toLong() shl Form.FINER, z.toLong() shl Form.FINER)
    private fun seen(p: LongArray, k: Int) = 256.0 * p[k] / p[2]

    private fun check(a: LongArray, b: LongArray) {
        val half = half(a, b, 0x40)
        for (k in 0..1) {
            val wanted = (seen(a, k) + seen(b, k)) / 2
            assertTrue(abs(seen(half, k) - wanted) < maxOf(1.0 / 64, abs(wanted) / 0x4000), "${a.toList()} and ${b.toList()}: ${seen(half, k)}, not $wanted")
        }
        assertTrue(half[2] in minOf(a[2], b[2])..maxOf(a[2], b[2]))
    }

    @Test fun itIsHalfWayOnTheScreen() {
        val depths = listOf(0x40, 0x43, 0x100, 0x7FFF, 0x12345, 0x10000000, 0x7FFFFFFF)
        for (p in depths) for (q in depths) for ((x, y) in listOf(0 to 0, 1 to -1, p / 2 to (q / 3 and 0xFFFF), -p / 3 to p)) check(place(x, y, p), place(-q / 2, q / 5, q))
    }

    @Test fun halvesOfHalves() {
        var a = place(-30, 11, 0x40)
        val b = place(0x3000000, -0x1000000, 0x10000000)
        repeat(6) {
            check(a, b)
            a = half(a, b, 0x40)
        }
    }

    @Test fun withAnEndBehindTheEyeItIsThere() {
        val near = place(5, 6, 0x3F)
        val far = place(7, 8, 0x4000)
        assertContentEquals(near, half(near, far, 0x40))
        assertContentEquals(near, half(far, near, 0x40))
        assertContentEquals(place(1, 2, -9), half(place(1, 2, -9), near, 0x40))
    }
}
