package dev.pelotasplus.frontier.draw.paint

/** Brings points into the view by halving the line they lie on; the answer is in [x] and [y]. */
internal class Clip {
    var x = 0
    var y = 0
    private var along = 0
    private var beside = 0

    /** main:c56e, and c7f9 with 0a9h for the [bottom]: the first point moved along the line into the view. */
    fun move(fromX: Int, fromY: Int, toX: Int, toY: Int, bottom: Int = Canvas.HEIGHT) {
        x = fromX
        y = fromY
        if (bottom == Canvas.HEIGHT && x !in 0..<Canvas.WIDTH) {
            halve(x, y, toX, toY, Canvas.WIDTH, false)
            x = along
            y = beside
        }
        if (y !in 0..<bottom) {
            halve(y, x, toY, toX, bottom, bottom != Canvas.HEIGHT)
            y = along
            x = beside
        }
    }

    private fun halve(fromA: Int, fromB: Int, toA: Int, toB: Int, limit: Int, over: Boolean) {
        var far = (toA - fromA) shl 8
        var side = (toB - fromB) shl 8
        var a = (fromA shl 8) + 0x80
        var b = (fromB shl 8) + 0x80
        val back = far < 0
        if (back) far = -far
        val last = (limit shl 8) - 0x40
        var ahead = true
        while (true) {
            side = side shr 1
            far = far shr 1
            val step = if (back) -far else far
            if (ahead) { a += step; b += side } else { a -= step; b -= side }
            if (far < 0x40) break
            ahead = if (back) (if (over) a > last else a >= last) else a < 0x40
        }
        along = s16(a shr 8)
        beside = s16(b shr 8)
    }
}

/** A curve of four points ([p]: x and y in turn) in 4, 8, 16 or 32 lines, main:b893. */
internal inline fun curveLines(p: IntArray, line: (Int, Int, Int, Int) -> Unit) {
    var size = 0
    for (i in 0..1) {
        val v = s16((s16(p[i] + p[2 + i] + p[4 + i] + p[6 + i]) shr 2) - p[i])
        size += if (v < 0) -v else v
    }
    size = size and 0xFFFF
    val bits = if (size < 4) 2 else if (size < 0x1E) 3 else if (size < 0x61A8) 4 else 5
    var x = p[0] shl 16
    var y = p[1] shl 16
    val x1 = one(p, 0) shr bits
    val y1 = one(p, 1) shr bits
    val x2 = two(p, 0) shr 2 * bits
    val y2 = two(p, 1) shr 2 * bits
    val x3 = three(p, 0) shr 3 * bits
    val y3 = three(p, 1) shr 3 * bits
    var stepX = x1 + x2 + x3
    var stepY = y1 + y2 + y3
    var secondX = 6 * x3 + 2 * x2
    var secondY = 6 * y3 + 2 * y2
    var oldX = p[0]
    var oldY = p[1]
    repeat(1 shl bits) {
        x += stepX
        y += stepY
        stepX += secondX
        stepY += secondY
        secondX += 6 * x3
        secondY += 6 * y3
        line(oldX, oldY, x shr 16, y shr 16)
        oldX = x shr 16
        oldY = y shr 16
    }
}

@PublishedApi internal fun one(p: IntArray, i: Int) = 3 * (p[2 + i] - p[i]) shl 16
@PublishedApi internal fun two(p: IntArray, i: Int) = 3 * (p[i] - 2 * p[2 + i] + p[4 + i]) shl 16
@PublishedApi internal fun three(p: IntArray, i: Int) = p[6 + i] - p[i] + 3 * (p[2 + i] - p[4 + i]) shl 16

/** Lines cut to the rows of the view, for shapes that are filled row by row. */
internal class Rows {
    private val clip = Clip()
    var x1 = 0
    var y1 = 0
    var x2 = 0
    var y2 = 0

    /** main:c35f and c9a3: the line cut to rows 0 to 168, going down; false when it has none of them. */
    fun cut(fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        x1 = fromX; y1 = fromY; x2 = toX; y2 = toY
        while (y1 !in 0..Canvas.HEIGHT || y2 !in 0..Canvas.HEIGHT) {
            if (y2 !in 0..Canvas.HEIGHT) {
                if (y1 !in 0..Canvas.HEIGHT && (y1 < 0) == (y2 < 0)) return false
                swap()
            }
            clip.move(x1, y1, x2, y2, Canvas.HEIGHT + 1)
            x1 = clip.x
            y1 = clip.y
        }
        return true
    }

    fun swap() {
        val x = x1
        val y = y1
        x1 = x2; y1 = y2; x2 = x; y2 = y
    }

    /** A line going down: a column for each row but the last. */
    inline fun each(put: (row: Int, x: Int) -> Unit) {
        val rows = y2 - y1
        var wide = s16(x2 - x1)
        val way = if (wide < 0) -1 else 1
        wide = s16(if (wide < 0) -wide else wide)
        if (rows <= 0) return
        var x = x1
        if (rows > wide) {
            var error = wide - (rows shr 1)
            for (row in y1..<y2) {
                if (error > 0) {
                    error -= rows
                    x += way
                }
                put(row, x)
                error += wide
            }
            return
        }
        val half = wide shr 1
        var jump = 0
        var error = -half
        if (rows < half) {
            val q = wide / rows
            x -= way * (q shr 1)
            jump = q - 1
            error = -(half + (s16(rows * jump) shr 1))
        }
        for (row in y1..<y2) {
            error = s16(error + rows * jump)
            x += way * jump
            do {
                x += way
                error = s16(error + rows)
            } while (error <= 0)
            error = s16(error - wide)
            put(row, x)
        }
    }
}
