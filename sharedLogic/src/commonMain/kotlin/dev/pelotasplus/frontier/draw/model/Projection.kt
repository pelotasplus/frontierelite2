package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.paint.Clip
import dev.pelotasplus.frontier.draw.paint.NONE
import dev.pelotasplus.frontier.draw.paint.idiv
import dev.pelotasplus.frontier.draw.paint.s16

/** Nearer than this a point has no place on the screen: it is [BEHIND]. */
internal const val NEAREST = 0x40
internal const val BEHIND = -0x7FFE
internal const val MIDDLE_X = 0xA0
internal const val MIDDLE_Y = 0x54

/** The upper word of twice the product of two words. */
internal fun high(a: Int, b: Int): Int = (a * b shl 1) shr 16

/** Shifts that go on past 31. */
internal fun left(v: Int, n: Int): Int = if (n > 31) 0 else v shl n
internal fun right(v: Int, n: Int): Int = v shr minOf(n, 31)

internal fun size(v: Int): Int = if (v < 0) -v else v

/** A vector of words through a matrix whose rows are the axes: words again. */
internal fun turn(x: Int, y: Int, z: Int, m: IntArray): IntArray = IntArray(3) { k -> (x * m[k] + y * m[k + 3] + z * m[k + 6] shl 1) shr 16 }

/** The rows of one matrix through another (main:3b83). */
internal fun combine(axes: IntArray, camera: IntArray): IntArray {
    val out = IntArray(9)
    for (k in 0..2) turn(axes[k], axes[k + 3], axes[k + 6], camera).copyInto(out, 3 * k)
    return out
}

/** el2math3: a cross product, each part the upper word of twice it. */
internal fun cross(a: IntArray, b: IntArray): IntArray = intArrayOf(
    (a[1] * b[2] - a[2] * b[1] shl 1) shr 16, (a[2] * b[0] - a[0] * b[2] shl 1) shr 16, (a[0] * b[1] - a[1] * b[0] shl 1) shr 16,
)

/** main:3fb4: by how much three numbers go down until each is below 3f00h. */
internal fun fit(x: Int, y: Int, z: Int): Int {
    var shift = 0
    while (size(z) ushr shift >= FITS || size(z) ushr shift < 0) shift++
    while (size(x) ushr shift >= FITS || size(x) ushr shift < 0) shift++
    while (size(y) ushr shift >= FITS || size(y) ushr shift < 0) shift++
    return shift
}

/** main:3831: the same for three numbers of 64 bits, until they have 14 bits and a sign. */
internal fun fit(x: Long, y: Long, z: Long): Int {
    val bits = (if (x < 0) x.inv() else x) or (if (y < 0) y.inv() else y) or (if (z < 0) z.inv() else z)
    var shift = 0
    if (bits shr 31 != 0L) {
        shift = 17
        while (bits shr 14 + shift != 0L) shift++
    } else while (bits shl 1 shr shift >= 0x4000) shift++
    return shift
}

private const val FITS = 0x3F00

/** From before the camera to the screen. The answers of [of], [cut] and [ring] are in [x] and [y]. */
class Projection(program: Program) {
    private val reciprocals = program["el2math3"].let { image -> IntArray(1025) { image.s16(0x122 + 2 * it) } }
    var x = 0
        private set
    var y = 0
        private set

    private fun shrink(limitOnX: Boolean) {
        while (true) {
            val v = if (limitOnX) x else y
            if (v > -SMALL && v < SMALL) return
            x = x shr 1
            y = y shr 1
        }
    }

    /** el2math3:1763 and 19c2: x and y over z, for a view 256 wide at 45 degrees. [z] is above nought. */
    fun of(fromX: Int, fromY: Int, fromZ: Int) {
        x = fromX
        y = fromY
        var z = fromZ
        for (turned in 0..1) {
            var size = if (turned == 1) y else x
            if (z.toUInt() >= size.toUInt() || size.toUInt() > (-z).toUInt()) continue
            val low = size < 0
            while (if (low) size < -0x8000 else size >= 0x8000) {
                x = x shr 2
                y = y shr 2
                size = size shr 2
                z = if (turned == 1) z shr 2 else -(-z shr 2)
            }
        }
        val rows: Int
        val down: Int
        when {
            z >= 0x4000 -> {
                while (z >= 0x8000) {
                    x = x shr 1
                    y = y shr 1
                    z = z shr 1
                }
                rows = z shr 6
                down = 5
            }
            z >= 0x1000 -> { rows = z shr 4; down = 3 }
            z >= 0x400 -> { rows = z shr 2; down = 1 }
            else -> { rows = z and 0x3FF; down = -1 }
        }
        val factor = reciprocals[rows]
        x = s16(x) * factor shr 16 + down
        y = s16(y) * factor shr 16 + down
        if (down < 0) {
            x = s16(x)
            y = s16(y)
        }
        if (z < 0x1000) {
            shrink(limitOnX = true)
            shrink(limitOnX = false)
        }
    }

    /** main:c8e4: where the line from [a], behind the view, to [b] comes into it. */
    internal fun cut(a: IntArray, b: IntArray) {
        x = a[0]
        y = a[1]
        var z = a[2]
        var dx = b[0] - x
        var dy = b[1] - y
        var dz = b[2] - z
        var ahead = true
        while (true) {
            dx = dx shr 1
            dy = dy shr 1
            dz = dz ushr 1
            if (dz == 0) break
            if (ahead) { x += dx; y += dy; z += dz } else { x -= dx; y -= dy; z -= dz }
            ahead = z <= NEAREST
        }
        if (4 * x shr 2 == x && 4 * y shr 2 == y) {
            x *= 4
            y *= 4
        }
        shrink(limitOnX = true)
        shrink(limitOnX = false)
        x = s16(x + MIDDLE_X)
        y = s16(MIDDLE_Y - y)
    }

    /**
     * main:c2c8: false when it is behind the view. ORIGINAL BUG: when only y is too large, x is halved with it, the middle of
     * the view included.
     */
    internal fun ring(fromX: Int, fromY: Int, fromZ: Int): Boolean {
        if (fromZ < NEAREST) return false
        x = fromX
        y = fromY
        var z = fromZ
        while (z >= 0x8000) {
            x = x shr 1
            y = y shr 1
            z = z shr 1
        }
        x = x shl 8
        var q: Int
        while (true) {
            q = idiv(x, z)
            if (q != NONE) break
            x = x shr 1
            y = y shr 1
        }
        x = s16(q + MIDDLE_X)
        y = y shl 8
        while (true) {
            q = idiv(y, z)
            if (q != NONE) break
            x = x shr 1
            y = y shr 1
        }
        y = s16(MIDDLE_Y - q)
        return true
    }

    private companion object {
        const val SMALL = 0x1F00
    }
}

/** A size over a depth, both brought down until the depth has 15 bits. [value] has no sign. */
internal fun over(value: Int, depth: Int): Int {
    var v = value
    var z = depth
    while (z > 0x7FFF) {
        v = v ushr 1
        z = z shr 1
    }
    val q = idiv(v shl 8, z)
    return if (q == NONE) s16(v shl 8) else q
}

/** The quotient, or the low word of the dividend when it does not fit. */
internal fun share(value: Int, over: Int): Int {
    val q = idiv(value, over)
    return if (q == NONE) s16(value) else q
}
