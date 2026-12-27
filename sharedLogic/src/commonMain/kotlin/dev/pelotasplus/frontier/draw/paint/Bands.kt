package dev.pelotasplus.frontier.draw.paint

/** The crossings of a planet's borders, each with the change of colour there: an exclusive or, four to each colour (main:2b52). */
class Bands {
    private val counts = IntArray(ROWS)
    private val places = IntArray(ROWS * MOST)
    private val changes = IntArray(ROWS * MOST)
    private val atLeft = IntArray(ROWS)
    private val rows = Rows()
    private val points = IntArray(8)
    private var bottom = -1

    fun reset() {
        counts.fill(0)
        atLeft.fill(0)
        bottom = -1
    }

    /** All the borders of a ball. */
    fun put(path: Path) {
        val p = path.parts
        reset()
        var i = 0
        while (i < path.size) when (p[i]) {
            Path.LINE -> {
                line(p[i + 2], p[i + 3], p[i + 4], p[i + 5], p[i + 1])
                i += 6
            }
            Path.CURVE -> {
                p.copyInto(points, 0, i + 2, i + 10)
                curve(points, p[i + 1])
                i += 10
            }
            else -> {
                left(p[i + 2], p[i + 1])
                i += 3
            }
        }
    }

    /** main:c99b: from this row up the left edge has another colour. */
    fun left(row: Int, colour: Int) {
        if (row in 0..<ROWS) atLeft[row] = atLeft[row] xor colour
    }

    /** main:c9b5. */
    fun line(fromX: Int, fromY: Int, toX: Int, toY: Int, colour: Int) {
        if (!rows.cut(fromX, fromY, toX, toY)) return
        if (rows.y2 < rows.y1) rows.swap()
        bottom = maxOf(bottom, rows.y2)
        rows.each { row, column ->
            val n = counts[row]
            if (n < MOST) {
                val x = s16(column)
                val first = row * MOST
                var k = first + n
                while (k > first && places[k - 1] > x) {
                    places[k] = places[k - 1]
                    changes[k] = changes[k - 1]
                    k--
                }
                places[k] = x
                changes[k] = colour
                counts[row] = n + 1
            }
        }
    }

    /** main:cc3f, four points. */
    fun curve(points: IntArray, colour: Int) = curveLines(points) { x1, y1, x2, y2 -> line(x1, y1, x2, y2, colour) }

    /** el2mcga3:3399: between the first two crossings of colour 0, the ball's own outline. */
    fun fill(canvas: Canvas, shades: IntArray) {
        var colour = if (bottom < Canvas.HEIGHT) atLeft[Canvas.HEIGHT - 1] else 0
        for (row in bottom - 1 downTo 0) {
            colour = colour xor atLeft[row]
            var now = colour
            var i = row * MOST
            val end = i + counts[row]
            while (i < end && changes[i] != 0) now = now xor changes[i++]
            while (i + 1 < end) {
                val x = maxOf(places[i], 0)
                i++
                if (x >= Canvas.WIDTH) break
                if (places[i] >= 0) canvas.runAnywhere(x, row, minOf(places[i], Canvas.WIDTH) - x, shades[now shr 2 and 63])
                if (changes[i] == 0) break
                now = now xor changes[i]
            }
        }
    }

    private companion object {
        const val ROWS = Canvas.HEIGHT + 1
        const val MOST = 31
    }
}
