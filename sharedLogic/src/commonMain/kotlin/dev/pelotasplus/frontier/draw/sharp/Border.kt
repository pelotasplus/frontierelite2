package dev.pelotasplus.frontier.draw.sharp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One closed border on a ball, from directions onto the screen and into the sweep. It counts which side of it some places of the view are on. */
internal class Border(private val sweep: Sweep) {
    private var change = 0
    private var first: Vec? = null
    private var last = Vec(0.0, 0.0, 1.0)
    /** Where it went out of what lies before the eye, and where it came in for the first time. */
    private var exit: Vec? = null
    private var entry: Vec? = null
    /** For each of the [ASKED]: whether the border lies between it and all that is to the left. */
    private val isParted = BooleanArray(ASKED.size)

    fun begin(change: Int) {
        this.change = change
        first = null
        exit = null
        entry = null
        isParted.fill(false)
    }

    fun to(way: Vec) {
        if (first == null) first = way else side(last, way)
        last = way
    }

    /** Whether it holds what is to the left of the view: [holds] tells it of a direction. Most of them decide: one may lie on the border itself. */
    fun close(holds: (Vec) -> Boolean): Boolean {
        first?.let { side(last, it) }
        val out = exit
        val back = entry
        if (out != null && back != null) around(out, back)
        return ASKED.withIndex().count { (i, at) -> holds(Vec((at.x - Lens.MIDDLE_X) / Lens.WIDE, (Lens.MIDDLE_Y - at.y) / Lens.WIDE, 1.0).unit()) != isParted[i] } * 2 > ASKED.size
    }

    private fun side(a: Vec, b: Vec) {
        val isA = a.z >= NEAR
        val isB = b.z >= NEAR
        if (!isA && !isB) return
        val cut = if (isA && isB) null else (a + (b - a) * ((NEAR - a.z) / (b.z - a.z))).let { Vec(it.x, it.y, NEAR) }
        if (isA) line(a, cut ?: b)
        else {
            val out = exit
            if (out != null) around(out, cut!!) else entry = cut
            exit = null
            line(cut!!, b)
        }
        if (isA && !isB) exit = cut
    }

    /** Beside the eye, far out of view, from one place to another; which way round does not matter. */
    private fun around(a: Vec, b: Vec) {
        val from = atan2(a.y, a.x)
        var turn = atan2(b.y, b.x) - from
        if (turn > PI) turn -= 2 * PI else if (turn < -PI) turn += 2 * PI
        val steps = (abs(turn) / (PI / 4)).toInt() + 1
        var last = a
        for (i in 1..steps) {
            val next = if (i == steps) b else (from + turn * i / steps).let { Vec(cos(it), sin(it), NEAR) }
            line(last, next)
            last = next
        }
    }

    private fun line(a: Vec, b: Vec) {
        val ax = Lens.MIDDLE_X + Lens.WIDE * a.x / a.z
        val ay = Lens.MIDDLE_Y - Lens.WIDE * a.y / a.z
        val bx = Lens.MIDDLE_X + Lens.WIDE * b.x / b.z
        val by = Lens.MIDDLE_Y - Lens.WIDE * b.y / b.z
        sweep.edge(ax, ay, bx, by, change)
        for ((i, at) in ASKED.withIndex()) if (ay <= at.y != by <= at.y && ax + (bx - ax) * (at.y - ay) / (by - ay) < at.x) isParted[i] = !isParted[i]
    }

    private companion object {
        /** The least depth of a direction one long. */
        const val NEAR = 1.0 / 1024
        val ASKED = listOf(Point(80.31, 40.73), Point(161.17, 85.91), Point(250.13, 130.37))
    }
}
