package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.sharp.Mesh
import kotlin.math.ceil

/**
 * Paints a mesh without a graphics card, [fine] samples to a point each way, in the numbers of the colours, and compares it with the 320 x 168 points of the original.
 */
class Agreement(private val before: ByteArray, mesh: Mesh, private val fine: Int = 3) {
    private val wide = 320 * fine
    private val high = 168 * fine
    val samples = ByteArray(wide * high) { before[it / wide / fine * 320 + it % wide / fine] }

    init {
        for (n in 0..<mesh.count step 3) triangle(mesh, n)
    }

    private fun triangle(mesh: Mesh, n: Int) {
        val p = mesh.places
        val ax = p[2 * n] * fine - 0.5; val ay = p[2 * n + 1] * fine - 0.5
        val bx = p[2 * n + 2] * fine - 0.5; val by = p[2 * n + 3] * fine - 0.5
        val cx = p[2 * n + 4] * fine - 0.5; val cy = p[2 * n + 5] * fine - 0.5
        val all = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay)
        if (all == 0.0) return
        val isPlain = mesh.isPlain(n)
        val shade = mesh.shades[n]
        for (y in maxOf(ceil(minOf(ay, by, cy)).toInt(), 0)..minOf(maxOf(ay, by, cy).toInt(), high - 1)) {
            // Where the row enters and leaves the triangle.
            var from = Double.MAX_VALUE
            var to = -Double.MAX_VALUE
            fun side(x1: Double, y1: Double, x2: Double, y2: Double) {
                if (y1 == y2 || y < minOf(y1, y2) || y > maxOf(y1, y2)) return
                val x = x1 + (x2 - x1) * (y - y1) / (y2 - y1)
                from = minOf(from, x)
                to = maxOf(to, x)
            }
            side(ax, ay, bx, by)
            side(bx, by, cx, cy)
            side(cx, cy, ax, ay)
            if (from > to) continue
            for (x in maxOf(ceil(from).toInt(), 0)..minOf(kotlin.math.floor(to).toInt(), wide - 1)) {
                samples[y * wide + x] = if (isPlain) shade else {
                    val one = ((x - ax) * (cy - ay) - (cx - ax) * (y - ay)) / all
                    val two = ((bx - ax) * (y - ay) - (x - ax) * (by - ay)) / all
                    fun at(k: Int) = mesh.sheetPlaces[2 * n + k].let { it + one * (mesh.sheetPlaces[2 * n + 2 + k] - it) + two * (mesh.sheetPlaces[2 * n + 4 + k] - it) }
                    mesh.sheet.shades[at(1).toInt().coerceIn(0, mesh.sheet.high - 1) * mesh.sheet.wide + at(0).toInt().coerceIn(0, mesh.sheet.wide - 1)]
                }
            }
        }
    }

    /** How many of the points of [theirs] do not agree: a number that is not to be found one point around it here, or a middle here that is not to be found one point around there. */
    fun wrong(theirs: ByteArray): Int = (0..<320 * 168).count { !agrees(theirs, it % 320, it / 320) }

    fun agrees(theirs: ByteArray, x: Int, y: Int): Boolean {
        val own = theirs[320 * y + x]
        val middleX = fine * x + fine / 2
        val middleY = fine * y + fine / 2
        val middle = samples[wide * middleY + middleX]
        if (middle == own) return true
        val reach = fine
        var isHere = false
        look@ for (j in maxOf(middleY - reach, 0)..minOf(middleY + reach, high - 1)) for (i in maxOf(middleX - reach, 0)..minOf(middleX + reach, wide - 1)) if (samples[wide * j + i] == own) {
            isHere = true
            break@look
        }
        if (!isHere) return false
        for (j in maxOf(y - 1, 0)..minOf(y + 1, 167)) for (i in maxOf(x - 1, 0)..minOf(x + 1, 319)) if (theirs[320 * j + i] == middle) return true
        return false
    }
}
