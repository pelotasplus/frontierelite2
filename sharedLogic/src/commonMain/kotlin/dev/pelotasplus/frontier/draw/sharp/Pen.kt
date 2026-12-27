package dev.pelotasplus.frontier.draw.sharp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Draws on the screen, in points: whatever has a place there already. [fine] is how many rows of the window make a point. */
internal class Pen(val mesh: Weaver) {
    val lens = Lens()
    val sweep = Sweep()
    private val flat = Flat()
    var fine = 1.0
    var lineWidth = 0.5

    /** A curve is never farther than a quarter of a pixel from its lines. */
    private val play get() = 0.25 / fine

    /** How wide a pixel of the window is, across a line that goes so far to the right and down. Seen in points it is wider than high, for a window is 4 wide and 3 high. */
    private fun pixel(dx: Double, dy: Double) = (if (abs(dy) > abs(dx)) 1.2 else 1.0) / fine

    /** A surface that is still to be cut to the view. With a dent, or sides that cross, it is filled between its sides. */
    fun surface(shape: Flat, shade: Int) {
        if (!isRound(shape)) {
            sweep.reset()
            for (i in 0..<shape.count) (if (i + 1 == shape.count) 0 else i + 1).let { sweep.edge(shape.x[i], shape.y[i], shape.x[it], shape.y[it]) }
            return fill(shade)
        }
        lens.toView(shape)
        mesh.plain(shape, shade)
    }

    /**
     * An upright surface that is nowhere as wide as a pixel of the window becomes a line that is: the original gives it one point at least in each row it crosses, and
     * what is thinner here is seen in one window and not in the next. No: it is wide enough, or lies, and nothing was drawn.
     */
    fun sliver(shape: Flat, shade: Int): Boolean {
        val n = shape.count
        if (n == 0 || !isRound(shape)) return false
        var one = 0
        var other = 0
        var long = -1.0
        for (i in 0..<n) for (j in i + 1..<n) hypot(shape.x[j] - shape.x[i], shape.y[j] - shape.y[i]).let {
            if (it > long) {
                long = it
                one = i
                other = j
            }
        }
        val pixel = pixel(0.0, 1.0)
        var x = shape.x[one]
        var y = shape.y[one]
        // One that lies is seen in the rows it crosses, there as here.
        if (long < pixel || abs(shape.y[other] - y) < abs(shape.x[other] - x)) return false
        val dx = (shape.x[other] - x) / long
        val dy = (shape.y[other] - y) / long
        var least = 0.0
        var most = 0.0
        for (i in 0..<n) ((shape.y[i] - y) * dx - (shape.x[i] - x) * dy).let {
            least = min(least, it)
            most = max(most, it)
        }
        if (most - least >= pixel) return false
        val aside = (least + most) / 2
        x -= aside * dy
        y += aside * dx
        line(x, y, x + long * dx, y + long * dy, shade, pixel)
        return true
    }

    fun fill(shade: Int) = sweep.fill(mesh) { if (it != 0) shade else -1 }

    /** Whether it always turns the same way, and only once round. */
    fun isRound(shape: Flat): Boolean {
        val n = shape.count
        if (n <= 3) return true
        var way = 0.0
        var turns = 0
        var last = 0.0
        for (i in 0..<n) {
            val j = (i + 1) % n
            val k = (i + 2) % n
            val turn = (shape.x[j] - shape.x[i]) * (shape.y[k] - shape.y[j]) - (shape.y[j] - shape.y[i]) * (shape.x[k] - shape.x[j])
            if (turn * way < 0 && (turn > FLAT || turn < -FLAT)) return false
            if (way == 0.0 && (turn > FLAT || turn < -FLAT)) way = turn
            val side = shape.x[j] - shape.x[i]
            if (side == 0.0) continue
            if (side * last < 0) turns++
            last = side
        }
        return turns <= 2
    }

    fun line(ax: Double, ay: Double, bx: Double, by: Double, shade: Int, width: Double = max(lineWidth, pixel(bx - ax, by - ay))) {
        val long = hypot(bx - ax, by - ay)
        // A line without length is a dot.
        val dx = if (long == 0.0) width / 2 else (bx - ax) / long * width / 2
        val dy = if (long == 0.0) 0.0 else (by - ay) / long * width / 2
        val first = if (long == 0.0) 1.0 else 0.0
        flat.clear()
        flat.add(ax - dy - first * dx, ay + dx - first * dy)
        flat.add(bx - dy + first * dx, by + dx + first * dy)
        flat.add(bx + dy + first * dx, by - dx + first * dy)
        flat.add(ax + dy - first * dx, ay - dx - first * dy)
        lens.toView(flat)
        mesh.plain(flat, shade)
    }

    /** The ends of the lines that stand for a curve of four points, after its first. */
    inline fun curve(p: DoubleArray, to: (Double, Double) -> Unit) {
        val bend = max(hypot(p[0] - 2 * p[2] + p[4], p[1] - 2 * p[3] + p[5]), hypot(p[2] - 2 * p[4] + p[6], p[3] - 2 * p[5] + p[7]))
        val n = parts(bend)
        for (i in 1..n) {
            val t = i.toDouble() / n
            val s = 1 - t
            val a = s * s * s
            val b = 3 * s * s * t
            val c = 3 * s * t * t
            val d = t * t * t
            to(a * p[0] + b * p[2] + c * p[4] + d * p[6], a * p[1] + b * p[3] + c * p[5] + d * p[7])
        }
    }

    fun parts(bend: Double) = if (bend.isFinite()) ceil(sqrt(0.75 * bend / play)).toInt().coerceIn(1, 128) else 1

    /** Into how many parts a whole circle is to be cut. */
    fun corners(radius: Double): Int = if (radius <= 2 * play) 8 else ceil(PI / acos(1 - play / radius)).toInt().let { it + 3 and -4 }.coerceIn(8, 720)

    fun disc(x: Double, y: Double, across: Double, shade: Int) {
        val r = across / 2
        if (!(x + r > 0 && x - r < Lens.RIGHT && y + r > 0 && y - r < Lens.BOTTOM)) return
        // One that holds the whole view.
        if (max(hypot(x, y), hypot(x - Lens.RIGHT, y)).let { max(it, max(hypot(x, y - Lens.BOTTOM), hypot(x - Lens.RIGHT, y - Lens.BOTTOM))) } < r * 0.999) {
            return mesh.plain(0.0, 0.0, Lens.RIGHT, 0.0, Lens.RIGHT, Lens.BOTTOM, 0.0, Lens.BOTTOM, shade)
        }
        val n = corners(r)
        flat.clear()
        for (i in 0..<n) flat.add(x + r * cos(2 * PI * i / n), y + r * sin(2 * PI * i / n))
        lens.toView(flat)
        mesh.plain(flat, shade)
    }

    /** What lies between two curves, each given by its place at [n] + 1 steps. */
    inline fun between(n: Int, shade: Int, one: (Int) -> Point, other: (Int) -> Point) {
        var a = one(0)
        var b = other(0)
        for (i in 1..n) {
            val c = one(i)
            val d = other(i)
            four(a, c, d, b, shade)
            a = c
            b = d
        }
    }

    fun four(a: Point, b: Point, c: Point, d: Point, shade: Int) {
        flat.clear()
        flat.add(a.x, a.y)
        flat.add(b.x, b.y)
        flat.add(c.x, c.y)
        flat.add(d.x, d.y)
        surface(flat, shade)
    }

    companion object {
        private const val FLAT = 1e-9

        /** How wide the original draws a disc of a [size]: the smallest are a little wider than their number. */
        fun widthOf(size: Double) = if (size >= 5) size else if (size >= 2) 3 + (size - 2) * 2 / 3 else size + 1
    }
}
