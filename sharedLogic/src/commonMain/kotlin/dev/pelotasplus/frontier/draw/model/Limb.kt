package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.numbers.LongNum
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers

internal fun Num.up(n: Int) = Num(mantissa, exponent + n)

/** What is known of a ball before anything is drawn: its [centre] and [size] in 14 bits, [shift] smaller, and its outline. */
internal class Limb private constructor(val centre: IntArray, var size: Int, var shift: Int, var radius: Num) {
    /** How high the eye stands: 2ah far away, 0ah near, 5 so near that the ball is made smaller to keep the eye outside. */
    var reach = 0x2A
    var height = 0
    var before = Num(0)
    var tangent = Num(0)
    var aside = Num(0)
    var depth = Num(0)
    /** The direction on the screen from the middle of the view to the ball. */
    var cos = 0x7FFF
    var sin = 0

    private fun measure(numbers: Numbers, aside: LongNum, z: LongNum, r: LongNum): LongNum {
        val long = numbers.longSub(z, r)
        before = Num(long.mantissa shr 16, long.exponent)
        return numbers.longAdd(aside, long)
    }

    companion object {
        /** main:93d5 to 988f, or null when nothing at all is done. */
        fun of(numbers: Numbers, radius: Int, fine: Int, camera: IntArray): Limb? {
            val size = numbers.norm(Num(s16(radius), 7 + fine))
            val shift = fit(camera[0], camera[1], camera[2])
            val n = 31 - (size.exponent - shift)
            val whole = if (n < 0) 0 else right(size.mantissa shl 16, n)
            if (whole == 0) return null
            val limb = Limb(IntArray(3) { s16(right(camera[it], shift)) }, s16(whole), n, size)
            if (limb.size > 0x4000) {
                limb.size = limb.size shr 1
                for (k in 0..2) limb.centre[k] = limb.centre[k] shr 1
                limb.shift++
            }
            if (s16(-limb.size) >= limb.centre[2]) return null
            val x = numbers.makeSigned(camera[0])
            val y = numbers.makeSigned(camera[1])
            limb.depth = numbers.makeSigned(camera[2])
            val aside = numbers.longAdd(numbers.longMul(x, x), numbers.longMul(y, y))
            val z = numbers.longMul(limb.depth, limb.depth)
            var r = numbers.longMul(size, size)
            var flat = limb.measure(numbers, aside, z, r)
            val outside = flat.mantissa > 0
            if (outside) {
                limb.height = s16(r.exponent - flat.exponent)
                if (limb.height >= 7) limb.reach = 0x0A
            }
            if (!outside || limb.height >= 8) {
                limb.height = 0x10
                limb.reach = 5
                val sum = numbers.longAdd(r, flat)
                r = LongNum(sum.mantissa - (sum.mantissa ushr 12), sum.exponent)
                limb.radius = numbers.longRoot(r)
                limb.size = if (limb.shift != 0) s16(right(limb.radius.mantissa shl 16, limb.shift)) else 0
                flat = limb.measure(numbers, aside, z, r)
            }
            limb.tangent = numbers.longRoot(flat)
            limb.aside = numbers.longRoot(aside)
            if (limb.aside.mantissa != 0) {
                limb.cos = numbers.toWord(numbers.div(x, limb.aside).up(15))
                limb.sin = numbers.toWord(numbers.div(y, limb.aside).up(15))
            }
            return limb
        }
    }
}
