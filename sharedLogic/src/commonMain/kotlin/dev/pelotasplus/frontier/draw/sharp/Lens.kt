package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.model.NEAREST
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Form
import kotlin.math.abs

/** A surface on the screen, in points, with the place of each corner in a picture. */
internal class Flat {
    var count = 0
        private set
    var x = DoubleArray(24)
        private set
    var y = DoubleArray(24)
        private set
    var u = DoubleArray(24)
        private set
    var v = DoubleArray(24)
        private set

    fun clear() { count = 0 }

    fun add(px: Double, py: Double, pu: Double = 0.0, pv: Double = 0.0) {
        if (count == x.size) {
            x = x.copyOf(2 * count)
            y = y.copyOf(2 * count)
            u = u.copyOf(2 * count)
            v = v.copyOf(2 * count)
        }
        x[count] = px
        y[count] = py
        u[count] = pu
        v[count++] = pv
    }
}

internal class Point(val x: Double, val y: Double)

/** From before the camera to the screen, as the original does it but without rounding. */
internal class Lens {
    private var held = Flat()
    private var next = Flat()

    /**
     * A corner at least [NEAREST] deep. ORIGINAL BUG: its table of reciprocals ends early, so whatever is nearer than 100h is shown as large as if it
     * were 100h away; what stands beside it fits only when that is so here too.
     */
    fun screen(x: Double, y: Double, z: Double): Point {
        // It has 16 bits for each number, and brings all three down together.
        var across = x
        var up = y
        var deep = z
        if (abs(across) > deep) while (abs(across) >= ROOM) {
            across /= 4
            up /= 4
            deep /= 4
        }
        if (abs(up) > deep) while (abs(up) >= ROOM) {
            across /= 4
            up /= 4
            deep /= 4
        }
        return if (deep < SHORT) near(across, up, if (deep == z) maxOf(z, SATURATED) else deep) else exact(across, up, deep)
    }

    /**
     * Where a line comes from behind the view, or a corner near the eye. ORIGINAL BUG: a place too far out for a number of 16 bits is brought half the way to
     * the middle, again and again until it fits: a side that ends there leans, and of the ground under a low ship a strip is missing.
     */
    fun near(x: Double, y: Double, z: Double): Point {
        var outX = WIDE * x / z
        var outY = WIDE * y / z
        while (abs(outX) >= FAR_OUT || abs(outY) >= FAR_OUT) {
            outX /= 2
            outY /= 2
        }
        return Point(MIDDLE_X + outX, MIDDLE_Y - outY)
    }

    /** Balls and circles have no such table and no such limit. */
    fun exact(x: Double, y: Double, z: Double) = Point(MIDDLE_X + WIDE * x / z, MIDDLE_Y - WIDE * y / z)

    /**
     * The surface with these [places] for corners, cut where it comes nearer than 40h and at the edges of the view. [sheet] holds a place in a picture for each
     * corner, across and down. Nothing is left when [out] is empty.
     */
    fun polygon(places: LongArray, sheet: DoubleArray?, out: Flat) {
        out.clear()
        val n = places.size / 3
        for (i in 0..<n) {
            val j = (i + 1) % n
            val z = places[3 * i + 2] / PARTS
            val nextZ = places[3 * j + 2] / PARTS
            val u = if (sheet != null) sheet[2 * i] else 0.0
            val v = if (sheet != null) sheet[2 * i + 1] else 0.0
            if (z >= NEAREST) screen(places[3 * i] / PARTS, places[3 * i + 1] / PARTS, z).let { out.add(it.x, it.y, u, v) }
            if (z >= NEAREST == nextZ >= NEAREST) continue
            val way = (NEAREST - z) / (nextZ - z)
            fun between(k: Int) = (places[3 * i + k] + way * (places[3 * j + k] - places[3 * i + k])) / PARTS
            near(between(0), between(1), NEAREST.toDouble()).let {
                if (sheet == null) out.add(it.x, it.y) else out.add(it.x, it.y, u + way * (sheet[2 * j] - u), v + way * (sheet[2 * j + 1] - v))
            }
        }
        toView(out)
    }

    /** Cuts what is on the screen at the four edges of the view. */
    fun toView(flat: Flat) {
        if ((0..<flat.count).all { flat.x[it] in 0.0..RIGHT && flat.y[it] in 0.0..BOTTOM }) return
        copy(flat, held)
        for (edge in 0..3) {
            cut(edge)
            val v = held
            held = next
            next = v
        }
        copy(held, flat)
    }

    private fun copy(from: Flat, to: Flat) {
        to.clear()
        for (i in 0..<from.count) to.add(from.x[i], from.y[i], from.u[i], from.v[i])
    }

    /** From [held] to [next], what is on the inner side of one edge. */
    private fun cut(edge: Int) {
        val p = held
        next.clear()
        val isAcross = edge < 2
        val limit = if (edge == 1) RIGHT else if (edge == 3) BOTTOM else 0.0
        fun inside(i: Int): Double = (if (isAcross) p.x[i] else p.y[i]).let { if (edge and 1 == 0) it - limit else limit - it }
        for (i in 0..<p.count) {
            val j = if (i + 1 == p.count) 0 else i + 1
            val here = inside(i)
            val there = inside(j)
            if (here >= 0) next.add(p.x[i], p.y[i], p.u[i], p.v[i])
            if (here >= 0 == there >= 0) continue
            val way = here / (here - there)
            next.add(
                if (isAcross) limit else (p.x[i] + way * (p.x[j] - p.x[i])).coerceIn(0.0, RIGHT), if (isAcross) p.y[i] + way * (p.y[j] - p.y[i]) else limit,
                p.u[i] + way * (p.u[j] - p.u[i]), p.v[i] + way * (p.v[j] - p.v[i]),
            )
        }
    }

    companion object {
        /** The original rounds to the left and downwards from a middle of 160 and 84: in the middle of what that can mean are these. */
        const val MIDDLE_X = 159.5
        const val MIDDLE_Y = 84.5
        const val WIDE = 256.0
        const val RIGHT = Canvas.WIDTH.toDouble()
        const val BOTTOM = Canvas.HEIGHT.toDouble()
        const val PARTS = (1 shl Form.FINER).toDouble()
        private const val SATURATED = 256.0
        private const val ROOM = 0x8000
        private const val SHORT = 0x1000
        private const val FAR_OUT = 0x1F00
    }
}
