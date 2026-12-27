package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.model.NEAREST
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Corners
import dev.pelotasplus.frontier.draw.paint.Form
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Outline3D
import dev.pelotasplus.frontier.draw.paint.Part
import dev.pelotasplus.frontier.draw.paint.Round
import dev.pelotasplus.frontier.draw.paint.Rounds
import dev.pelotasplus.frontier.draw.paint.Spike
import dev.pelotasplus.frontier.draw.paint.Tube
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything a model is made of but its pictures, from space onto the screen. */
internal class Solids(private val pen: Pen) {
    private val lens = pen.lens
    private val flat = Flat()

    private fun LongArray.x(n: Int) = this[3 * n] / Lens.PARTS
    private fun LongArray.y(n: Int) = this[3 * n + 1] / Lens.PARTS
    private fun LongArray.z(n: Int) = this[3 * n + 2] / Lens.PARTS
    private fun LongArray.isSeen(n: Int) = this[3 * n + 2] >= NEAREST.toLong() shl Form.FINER
    private fun LongArray.seen(n: Int) = lens.screen(x(n), y(n), z(n))

    fun surface(form: Corners, shade: Int) {
        lens.polygon(form.places, null, flat)
        if (!pen.sliver(flat, shade)) pen.surface(flat, shade)
    }

    /** Where the line from a place behind the view to one in it comes into it. */
    private fun entry(p: LongArray, behind: Int, seen: Int): Point {
        val way = (NEAREST - p.z(behind)) / (p.z(seen) - p.z(behind))
        return lens.near(p.x(behind) + way * (p.x(seen) - p.x(behind)), p.y(behind) + way * (p.y(seen) - p.y(behind)), NEAREST.toDouble())
    }

    fun line(form: Corners, shade: Int) {
        val p = form.places
        val isFirst = p.isSeen(0)
        val isSecond = p.isSeen(1)
        if (!isFirst && !isSecond) return
        val a = if (isFirst) p.seen(0) else entry(p, 0, 1)
        val b = if (isSecond) p.seen(1) else entry(p, 1, 0)
        pen.line(a.x, a.y, b.x, b.y, shade)
    }

    /** ORIGINAL BUG: of a curve whose third point is behind the view that point has the number that means so for a place. */
    fun curve(form: Corners, item: Item.Curve, shade: Int) {
        val at = DoubleArray(8)
        for (n in 0..3) {
            val p = if (form.places.isSeen(n)) form.places.seen(n) else Point(item.points[2 * n].toDouble(), item.points[2 * n + 1].toDouble())
            at[2 * n] = p.x
            at[2 * n + 1] = p.y
        }
        var x = at[0]
        var y = at[1]
        pen.curve(at) { toX, toY ->
            pen.line(x, y, toX, toY, shade)
            x = toX
            y = toY
        }
    }

    // ------------------------------------------------------------ outlines

    /** Sides that follow one another; [close] leads back to where they began. */
    private var first: Point? = null
    private var last = Point(0.0, 0.0)

    private fun to(p: Point) {
        if (first == null) first = p else pen.sweep.edge(last.x, last.y, p.x, p.y)
        last = p
    }

    private fun close() {
        first?.let(::to)
        first = null
    }

    fun outline(form: Outline3D, shade: Int) {
        pen.sweep.reset()
        first = null
        var before: LongArray? = null
        for (part in form.parts) {
            val p = part.places
            val isNew = before == null || (0..2).any { p[it] != before[before.size - 3 + it] }
            if (isNew) close()
            before = p
            when (part.kind) {
                Part.LINE -> {
                    if (!p.isSeen(0) && !p.isSeen(1)) continue
                    to(if (p.isSeen(0)) p.seen(0) else entry(p, 0, 1))
                    to(if (p.isSeen(1)) p.seen(1) else entry(p, 1, 0))
                }
                Part.BEND -> {
                    val at = DoubleArray(8)
                    for (n in 0..3) p.seen(n).let {
                        at[2 * n] = it.x
                        at[2 * n + 1] = it.y
                    }
                    to(Point(at[0], at[1]))
                    pen.curve(at) { x, y -> to(Point(x, y)) }
                }
                else -> {
                    circle(p, checkNotNull(part.direction), part.radius.toDouble()).let { ring ->
                        for (i in 0..<ring.corners) to(ring.at(2 * PI * i / ring.corners))
                    }
                    close()
                    before = null
                }
            }
        }
        close()
        pen.fill(shade)
    }

    /**
     * A circle in space: around a middle, with the ways to its right and to its top. The original makes each half one curve of four points and sees only those
     * in perspective, so close by it is no circle any more; this is that curve.
     */
    private inner class Circle(val middle: DoubleArray, val right: DoubleArray, val up: DoubleArray) {
        val corners = pen.corners(Lens.WIDE * sqrt(max(square(right), square(up))) / max(middle[2], NEAREST.toDouble()))

        private val upper = half(1)
        private val lower = half(-1)

        private fun half(side: Int): DoubleArray {
            val out = DoubleArray(8)
            for (n in 0..3) {
                val r = if (n < 2) 1 else -1
                val u = if (n == 0 || n == 3) 0.0 else side * 4 / 3.0
                fun part(k: Int) = middle[k] + r * right[k] + u * up[k]
                lens.exact(part(0), part(1), max(part(2), NEAREST.toDouble())).let {
                    out[2 * n] = it.x
                    out[2 * n + 1] = it.y
                }
            }
            return out
        }

        fun at(angle: Double): Point {
            val p = if (angle <= PI) upper else lower
            // Where on the curve this angle is: across it goes as 1 - 6tt + 4ttt, which is a cosine.
            val t = 0.5 - sin((PI / 2 - (if (angle <= PI) angle else 2 * PI - angle)) / 3)
            val s = 1 - t
            fun part(k: Int) = s * s * s * p[k] + 3 * s * s * t * p[2 + k] + 3 * s * t * t * p[4 + k] + t * t * t * p[6 + k]
            return Point(part(0), part(1))
        }
    }

    private fun square(v: DoubleArray) = v[0] * v[0] + v[1] * v[1] + v[2] * v[2]
    private fun LongArray.place() = doubleArrayOf(x(0), y(0), z(0))

    /** main:c092. ORIGINAL BUG: the direction of a circle in an outline is wrong in one byte, so it is not always one long and the circle not quite round. */
    private fun circle(middle: LongArray, direction: IntArray, radius: Double): Circle {
        val dx = direction[0] / ONE
        val dy = direction[1] / ONE
        val dz = direction[2] / ONE
        val n = hypot(dx, dy)
        if (n * n * ONE * ONE < FACES_US) return Circle(middle.place(), doubleArrayOf(radius, 0.0, 0.0), doubleArrayOf(0.0, radius, 0.0))
        return Circle(middle.place(), doubleArrayOf(-dy / n * radius, dx / n * radius, 0.0), doubleArrayOf(dx * dz / n * radius, dy * dz / n * radius, -n * radius))
    }

    // --------------------------------------------------------------- balls

    /** The middle of a ball or a dot on the screen, and how wide it is. */
    private inner class Ball2D(form: Round) {
        val x: Double
        val y: Double
        val across: Double

        init {
            val px = form.middle.x(0)
            val py = form.middle.y(0)
            val pz = form.middle.z(0)
            if (form.isNear) {
                // main:4a4e: its outline is where our eye just touches it, and is taken for a circle.
                val r = form.across / 2.0
                val clear = max(pz * pz - r * r, 1.0)
                x = Lens.MIDDLE_X + Lens.WIDE * px * pz / clear + BESIDE
                y = Lens.MIDDLE_Y - Lens.WIDE * py * pz / clear + ABOVE
                across = 2 * Lens.WIDE * r * sqrt(max(clear + px * px + py * py, 0.0)) / clear
            } else {
                val at = lens.screen(px, py, pz)
                x = at.x + BESIDE
                y = at.y + ABOVE
                across = Lens.WIDE * form.across / form.depth
            }
        }
    }

    fun disc(form: Round, item: Item.Disc, shade: Int) {
        if (item.size and 0xFFFF < Canvas.LARGEST) Ball2D(form).let { pen.disc(it.x, it.y, Pen.widthOf(if (it.across > NO_ROOM) item.size.toDouble() else it.across), shade) }
    }

    /** Two halves: [bright] and [dark]. The light comes from the side, and the border is half an ellipse. */
    fun halves(form: Round, bright: Int, dark: Int) {
        val ball = Ball2D(form)
        val light = checkNotNull(form.light)
        val r = ball.across / 2
        val n = hypot(light[0].toDouble(), light[1].toDouble()) + 8
        val outX = light[0] / n * r
        val outY = -light[1] / n * r
        val deep = light[2] / ONE
        val steps = pen.corners(r) / 2
        fun edge(i: Int, wide: Double): Point {
            val c = cos(PI * i / steps)
            val s = sin(PI * i / steps) * wide
            return Point(ball.x + c * outY + s * outX, ball.y - c * outX + s * outY)
        }
        pen.between(steps, bright, { edge(it, 1.0) }, { edge(it, deep) })
        pen.between(steps, dark, { edge(it, deep) }, { edge(it, -1.0) })
    }

    fun discs(form: Rounds, shade: Int) {
        val across = Pen.widthOf(if (form.isFixed) form.size.toDouble() else Lens.WIDE * form.size / form.depth)
        for (n in 0..<form.middles.size / 3) form.middles.seen(n).let { pen.disc(it.x + BESIDE, it.y + ABOVE, across, shade) }
    }

    /** The same place for a dot, or a star that shines. */
    fun middle(form: Round): Point = Ball2D(form).let { Point(it.x, it.y) }

    /** main:44: thick at one end, with a curve of its own. */
    fun spike(form: Spike, shade: Int) {
        val a = form.thick.seen(0)
        val b = form.thin.seen(0)
        val size = Lens.WIDE * form.size / form.thick.z(0)
        val long = hypot(a.x - b.x, a.y - b.y)
        if (long == 0.0) return
        val u = (a.x - b.x) / long
        val v = (a.y - b.y) / long
        val reach = long / 3 + size / 16
        val outX = a.x + reach * u
        val outY = a.y + reach * v
        pen.sweep.reset()
        first = null
        to(b)
        pen.curve(doubleArrayOf(b.x, b.y, outX - v * size / 2, outY + u * size / 2, outX + v * size / 2, outY - u * size / 2, b.x, b.y)) { x, y -> to(Point(x, y)) }
        close()
        pen.fill(shade)
    }

    // --------------------------------------------------------------- tubes

    /** The end of a tube: from its widest place to the right, over the side that looks to us, to the widest place on the left. */
    private fun end(middle: LongArray, axis: DoubleArray, radius: Double, isFlat: Boolean): Circle {
        val c = middle.place()
        val far = sqrt(square(c))
        val right = cross(DoubleArray(3) { c[it] / far }, axis)
        val n = sqrt(square(right))
        if (isFlat || n < ALONG) return Circle(c, doubleArrayOf(radius, 0.0, 0.0), doubleArrayOf(0.0, radius, 0.0))
        for (k in 0..2) right[k] *= radius / n
        val up = cross(axis, right)
        for (k in 0..2) up[k] = -up[k]
        return Circle(c, right, up)
    }

    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    /** [shades] has the colour of the side, or two when the light parts it, and one for each lid that is seen. */
    fun tube(form: Tube, shades: List<Int>) {
        val axis = DoubleArray(3) { form.axis[it] / ONE }
        val one = end(form.one, axis, form.oneRadius.toDouble(), form.flat and 1 != 0)
        val two = end(form.two, axis, form.twoRadius.toDouble(), form.flat and 2 != 0)
        val light = form.light
        var next = 0
        val steps = max(one.corners, two.corners) / 2
        fun side(from: Double, to: Double, shade: Int) {
            // Round one end and back round the other: seen nearly from its end a tube is twisted, and then its sides cross.
            fun angle(i: Int) = from + (to - from) * i / steps
            pen.sweep.reset()
            first = null
            for (i in 0..steps) to(one.at(angle(i)))
            for (i in steps downTo 0) to(two.at(angle(i)))
            close()
            pen.fill(shade)
        }
        if (light == null) side(0.0, PI, shades[next++]) else {
            // Where the side looks along the light.
            fun towards(v: DoubleArray) = v[0] * light[0] + v[1] * light[1] + v[2] * light[2]
            val a = towards(one.right)
            val border = if (a >= 0) atan2(a, -towards(one.up)) else atan2(-a, towards(one.up))
            // Bright and dark change at the border, or are one.
            side(0.0, if (form.isWhole) PI else border, shades[next++])
            if (!form.isWhole) side(border, PI, shades[next])
            next++
        }
        for (k in 0..1) if (form.lids shr k and 1 != 0) lid(if (k == 0) one else two, shades[next++])
    }

    private fun lid(ring: Circle, shade: Int) {
        flat.clear()
        for (i in 0..<ring.corners) ring.at(2 * PI * i / ring.corners).let { flat.add(it.x, it.y) }
        lens.toView(flat)
        pen.mesh.plain(flat, shade)
    }

    private companion object {
        const val ONE = 32768.0
        const val FACES_US = 0x9C40
        /** The original's discs stand a point to the left and above; here it is a half, as they have no rounding of their own. */
        const val BESIDE = -0.5
        const val ABOVE = -0.5
        /** What is wider has a number of its own in the original, not its size. */
        const val NO_ROOM = 0x7FFF
        const val ALONG = 1e-4
    }
}
