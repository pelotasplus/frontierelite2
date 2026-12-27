package dev.pelotasplus.frontier.draw.sharp

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal class Vec(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(n: Double) = Vec(x * n, y * n, z * n)
    fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val long get() = sqrt(dot(this))
    fun unit() = this * (1 / long)
}

/** A place on a ball, from its middle, with the direction in which it is shown. */
internal class Spot3D(val at: Vec, val way: Vec, val isNear: Boolean)

/**
 * How the eye sees a ball of a [radius] whose [middle] is before it. Every place of the ball gets a direction of its own: the near side the one in which it is
 * seen, and the far side, which is not seen, all the others, farther and farther from the ball up to the one straight away from it. So a border that goes behind
 * the horizon goes on straight over it (the original draws its horizon some rows too high), and whatever a closed border holds on the ball it holds among
 * the directions too.
 */
internal class Sight(val middle: Vec, val radius: Double) {
    private val away = middle.long
    private val axis = middle * (1 / away)
    /** How far the horizon is from the [axis]: at the eye, and round the ball from the place right below the eye. */
    private val edge = asin(min(radius / away, 1.0))
    private val round = acos(min(radius / away, 1.0))

    /** Below nought where the ball turns to the eye. */
    fun hidden(at: Vec) = radius * radius + at.dot(middle)

    private fun beside(v: Vec): Vec {
        val out = v - axis * v.dot(axis)
        val n = out.long
        if (n > 1e-12 * v.long) return out * (1 / n)
        return (if (axis.x * axis.x < 0.5) Vec(1.0, 0.0, 0.0) else Vec(0.0, 1.0, 0.0)).let { it - axis * it.dot(axis) }.unit()
    }

    private fun way(angle: Double, beside: Vec) = axis * cos(angle) + beside * sin(angle)

    fun spot(at: Vec): Spot3D {
        if (hidden(at) < 0) return Spot3D(at, (at + middle).unit(), true)
        val far = (acos((-at.dot(axis) / radius).coerceIn(-1.0, 1.0)) - round) / (PI - round)
        return Spot3D(at, way(edge + OVER + (PI - edge - OVER) * far.coerceIn(0.0, 1.0), beside(at)), false)
    }

    /** Where the way between a near and a far place crosses the horizon: its direction, and the one from which it goes on. */
    fun horizon(a: Vec, b: Vec): Pair<Vec, Vec> {
        val one = hidden(a)
        val other = hidden(b)
        val beside = beside(a + (b - a) * (if (one == other) 0.5 else (one / (one - other)).coerceIn(0.0, 1.0)))
        return way(edge, beside) to way(edge + OVER, beside)
    }

    /** The place on the ball that has this direction. */
    fun place(way: Vec): Vec {
        val angle = acos(way.dot(axis).coerceIn(-1.0, 1.0))
        if (angle < edge) {
            val s = sin(angle) * away
            return way * (away * cos(angle) - sqrt(max(radius * radius - s * s, 0.0))) - middle
        }
        val far = round + (PI - round) * max(angle - edge - OVER, 0.0) / (PI - edge - OVER)
        return axis * (-radius * cos(far)) + beside(way) * (radius * sin(far))
    }

    /** Whether the shortest way from one direction to another, both beside the ball, stays beside it. */
    fun isBeside(a: Vec, b: Vec): Boolean {
        val n = a.cross(b)
        val long = n.long
        if (long < 1e-9) return a.dot(b) > 0
        // Where it comes nearest to the middle of the ball, if that is on the way.
        val nearest = axis - n * (n.dot(axis) / (long * long))
        if (a.cross(nearest).dot(n) <= 0 || nearest.cross(b).dot(n) <= 0) return true
        return asin((n.dot(axis) / long).coerceIn(-1.0, 1.0)).let { if (it < 0) -it else it } >= edge + OVER / 2
    }

    private companion object {
        /** So far over the horizon the far side begins: some 21 points in the middle of the view. */
        const val OVER = 1.0 / 12
    }
}
