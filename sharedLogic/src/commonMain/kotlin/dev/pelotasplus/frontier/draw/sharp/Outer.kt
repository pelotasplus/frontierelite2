package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.model.Limb
import dev.pelotasplus.frontier.draw.model.up
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.s16
import kotlin.math.floor
import kotlin.math.pow

internal val Num.real get() = mantissa * 2.0.pow(exponent - 15)

/** The outline of a ball as the original finds it (main:9bfe and a037), with its corrections, but not rounded to points: that of [limb], in points. */
internal class Outer(private val numbers: Numbers, private val limb: Limb) {
    /** One curve of four points, or two. */
    val curves = ArrayList<DoubleArray>()
    /** Where lines from the ends of the one curve meet. */
    var behind: Point? = null
        private set
    private val cos = limb.cos / 32768.0
    private val sin = limb.sin / 32768.0

    init {
        val over = numbers.mul(limb.aside, limb.depth)
        val side = numbers.mul(limb.radius, limb.tangent)
        fun scaled(a: Num) = numbers.div(a, limb.before).up(8).real.coerceIn(-32768.0, 32767.0)
        val near = scaled(numbers.add(over, Num(s16(-side.mantissa), side.exponent)))
        val far = scaled(numbers.add(over, side))
        val across = s16(floor(near).toInt() + floor(far).toInt())
        when {
            limb.before.mantissa <= 0 || across >= FLAT -> wide(near, FLAT.toDouble())
            across >= LARGE -> wide(near, far)
            else -> whole(near, far)
        }
    }

    /**
     * Places along the way from the middle of the view to the ball, and across it. The original loses what is after the point several times on the way, always
     * downwards, and not as often in every number: [lost] says how many halves on average, to the right and up for each place;
     * and the lines that it makes of a curve lose one half more.
     */
    private fun curve(lost: IntArray, vararg p: Double) {
        curves += DoubleArray(8) {
            val along = p[it and -2]
            val across = p[it or 1]
            if (it and 1 == 0) Lens.MIDDLE_X - lost[it] / 2.0 + along * cos - across * sin else Lens.MIDDLE_Y - 1 + lost[it] / 2.0 - along * sin - across * cos
        }
    }

    private fun whole(near: Double, far: Double) {
        val m = numbers.mul(numbers.div(limb.radius, numbers.root(limb.before)), Num(0x5555, 1)).up(8).real - 0.5
        val a = near - 0.5
        val b = far - 0.5
        curve(intArrayOf(1, 1, 0, 2, 0, 2, 1, 1), a, 0.0, a, m, b, m, b, 0.0)
        curve(intArrayOf(1, 1, 2, 0, 2, 0, 1, 1), b, 0.0, b, -m, a, -m, a, 0.0)
    }

    private fun wide(from: Double, far: Double) {
        val near = from - 3.5
        val up = numbers.div(numbers.norm(Num(3 * limb.reach, 10)), limb.tangent)
        val root = numbers.root(numbers.mul(up, limb.radius))
        val flat = numbers.mul(numbers.mul(numbers.div(up, limb.radius), root), limb.before).up(3).real
        val height = root.up(7).real
        val low = near + 3 * limb.reach
        val high = near - limb.reach
        val end = flat - height
        val bend = flat + height / 3 - 1
        curve(intArrayOf(0, 2, 2, 0, 0, 2, 2, 0), low, end, high, -bend, high, bend, low, -end)
        behind = Point(Lens.MIDDLE_X + 2 * far * cos, Lens.MIDDLE_Y - 2 * far * sin)
    }

    private companion object {
        const val FLAT = 0x600
        const val LARGE = 0x199
    }
}
