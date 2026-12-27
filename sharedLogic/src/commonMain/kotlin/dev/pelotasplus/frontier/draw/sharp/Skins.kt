package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.paint.Art
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Pictures on surfaces, in true perspective: a graphics card lays them on flat triangles, so a surface is cut until nobody sees that. */
internal class Skins(private val art: Art, private val pen: Pen) {
    val sheet = SheetMaker()
    private val flat = Flat()
    private val seen = Flat()

    /** Of each corner: across, up and deep, and its place in the picture. No depth is less than what the original can show. */
    private class Corner(val x: Double, val y: Double, val z: Double, val u: Double, val v: Double)

    private fun Corner.towards(o: Corner, t: Double) = Corner(x + t * (o.x - x), y + t * (o.y - y), z + t * (o.z - z), u + t * (o.u - u), v + t * (o.v - v))

    /** The surface with these [places] that has the picture [word], in the colours [inks]. */
    fun surface(places: LongArray, word: Int, inks: IntArray) {
        val picture = art.picture(word and 0xFFF) ?: return
        seen.clear()
        for (i in places.indices step 3) pen.lens.screen(places[i] / Lens.PARTS, places[i + 1] / Lens.PARTS, places[i + 2] / Lens.PARTS).let { seen.add(it.x, it.y) }
        // One without a surface, or with a dent: no picture lies on that.
        val slot = if (!pen.isRound(seen) || abs(area()) < LEAST) null else sheet.place(picture, inks)
        if (slot == null) return pen.surface(seen, inks[0])
        left = (0..<seen.count).minOf { seen.x[it] }
        right = (0..<seen.count).maxOf { seen.x[it] }
        fun corner(i: Int, n: Int): Corner {
            val z = max(places[3 * i + 2] / Lens.PARTS, NEAR)
            val isRight = n == 1 || n == 2
            // A little inside, so that no rounding takes a texel of the neighbour.
            return Corner(places[3 * i] / Lens.PARTS, places[3 * i + 1] / Lens.PARTS, z,
                slot.x + if (isRight) slot.wide - INSIDE else INSIDE, slot.y + if (n >= 2) slot.high - INSIDE else INSIDE)
        }
        if (places.size == 9) {
            // The top left, top right and bottom left corners, as they are seen.
            val isTurned = area() < 0
            return triangle(corner(0, 0), corner(if (isTurned) 2 else 1, 1), corner(if (isTurned) 1 else 2, 3))
        }
        val turned = word shr 12 and 3
        val isMirrored = word and 0x4000 != 0
        val c = List(4) { corner(it, (if (isMirrored) -turned - it else turned + it) and 3) }
        quad(c[0], c[1], c[2], c[3])
    }

    /** Twice the area on the screen, above 0 when the corners go round as the hands of a clock. */
    private fun area(): Double {
        var sum = 0.0
        for (i in 0..<seen.count) (if (i + 1 == seen.count) 0 else i + 1).let { sum += seen.x[i] * seen.y[it] - seen.x[it] * seen.y[i] }
        return sum
    }

    private fun ratio(a: Corner, b: Corner) = max(a.z, b.z) / min(a.z, b.z)

    /** How long the way is on the screen. */
    private fun long(a: Corner, b: Corner) = hypot(Lens.WIDE * (a.x / a.z - b.x / b.z), Lens.WIDE * (a.y / a.z - b.y / b.z))

    /** The nearest of [n] parts, each as much deeper than the one before as the others, is the longest: what share of the whole. */
    private fun longest(ratio: Double, n: Int) = if (ratio < 1.0001) 1.0 / n else (1 - ratio.pow(-1.0 / n)) / (1 - 1 / ratio)

    /** Into how many parts, all as long in space, the way from [a] to [b] is cut: the nearest is the longest then. */
    private fun even(a: Corner, b: Corner): Int {
        val ratio = ratio(a, b)
        return ceil(sqrt(long(a, b) * ratio * (ratio - 1) / (4 * PLAY))).toInt().coerceIn(1, MOST / 2)
    }

    /** How far along the way the parts end. */
    private fun ends(a: Double, b: Double, n: Int) = DoubleArray(n + 1) { i ->
        if (i == 0) 0.0 else if (i == n) 1.0 else if (abs(b / a - 1) < 1e-3) i.toDouble() / n else ((b / a).pow(i.toDouble() / n) - 1) / (b / a - 1)
    }

    private fun quad(a: Corner, b: Corner, c: Corner, d: Corner) {
        val wide = max(long(a, b), long(d, c))
        val high = max(long(a, d), long(b, c))
        val rightwards = max(ratio(a, b), ratio(d, c))
        val downwards = max(ratio(a, d), ratio(b, c))
        var m = 1
        var n = 1
        // One part is wrong by a quarter of its length times what its farther end is deeper, and its length is also that from corner to corner.
        while (m * n < CELLS) {
            val wider = wide * longest(rightwards, m)
            val higher = high * longest(downwards, n)
            if (hypot(wider, higher) * (rightwards.pow(1.0 / m) * downwards.pow(1.0 / n) - 1) / 4 <= PLAY) break
            if (n >= MOST || m < MOST && wider > higher) m++ else n++
        }
        val across = ends((a.z + d.z) / 2, (b.z + c.z) / 2, m)
        val down = ends((a.z + b.z) / 2, (d.z + c.z) / 2, n)
        fun row(t: Double): List<Corner> {
            val left = a.towards(d, t)
            val right = b.towards(c, t)
            return across.map { left.towards(right, it) }
        }
        var above = row(0.0)
        for (j in 1..<down.size) {
            val below = row(down[j])
            for (i in 1..<across.size) four(above[i - 1], above[i], below[i], below[i - 1])
            above = below
        }
    }

    private fun triangle(a: Corner, b: Corner, c: Corner) {
        val n = max(even(a, b), max(even(b, c), even(a, c)))
        fun at(i: Int, j: Int) = a.towards(b, i.toDouble() / n).let { p ->
            val t = j.toDouble() / n
            Corner(p.x + t * (c.x - a.x), p.y + t * (c.y - a.y), p.z + t * (c.z - a.z), p.u + t * (c.u - a.u), p.v + t * (c.v - a.v))
        }
        for (j in 0..<n) for (i in 0..<n - j) {
            if (i + j == n - 1) three(at(i, j), at(i + 1, j), at(i, j + 1)) else four(at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1))
        }
    }

    /** Between which columns the surface is. */
    private var left = 0.0
    private var right = 0.0

    /** Half a pixel of the window wider on both sides, as the original makes such a surface half of its own wider, so that nothing shines through between two. */
    private fun wider(x: Double) = if (right - left < LEAST) x else x + (2 * (x - left) / (right - left) - 1) / 2 / pen.fine

    private fun add(c: Corner) = pen.lens.exact(c.x, c.y, c.z).let { flat.add(wider(it.x), it.y, c.u, c.v) }

    private fun three(a: Corner, b: Corner, c: Corner) {
        flat.clear()
        add(a)
        add(b)
        add(c)
        done()
    }

    private fun four(a: Corner, b: Corner, c: Corner, d: Corner) {
        flat.clear()
        add(a)
        add(b)
        add(c)
        add(d)
        done()
    }

    private fun done() {
        pen.lens.toView(flat)
        pen.mesh.textured(flat)
    }

    private companion object {
        const val MOST = 64
        const val CELLS = 1024
        /** So many points a texel may lie beside its place. */
        const val PLAY = 0.125
        const val INSIDE = 1.0 / 64
        const val NEAR = 256.0
        const val LEAST = 1e-6
    }
}
