package dev.pelotasplus.frontier.draw.paint

/**
 * The crossings of every row, for a shape of any form. The original has room for ten in a row: what comes after lies on other
 * things. The eleventh in row 0 decides whether rows are cut to the view, in row 1 the first row, in row 2 the last. The rows
 * after that would destroy what the walk through the list needs, `held` words of it, and the original never came back: here
 * such a crossing is only left out.
 */
class Outline {
    private val counts = IntArray(Canvas.HEIGHT + 1)
    private val found = IntArray((Canvas.HEIGHT + 1) * USED)
    private val rows = Rows()
    private var top = Canvas.HEIGHT
    private var bottom = -1
    private var within = true

    fun reset() {
        counts.fill(0)
        top = Canvas.HEIGHT
        bottom = -1
        within = true
    }

    private fun add(row: Int, x: Int) {
        val n = counts[row]++
        if (n < USED) found[USED * row + n] = s16(x)
        if (n == MOST) when (row) {
            0 -> within = x != 0
            1 -> top = s16(x)
            2 -> bottom = s16(x)
        }
    }

    /** main:c371. */
    fun line(fromX: Int, fromY: Int, toX: Int, toY: Int) {
        if (!rows.cut(fromX, fromY, toX, toY)) return
        if (rows.x1 !in 0..<Canvas.WIDTH || rows.x2 !in 0..<Canvas.WIDTH) within = false
        if (rows.y2 < rows.y1) rows.swap()
        bottom = maxOf(bottom, rows.y2)
        top = minOf(top, rows.y1)
        rows.each(::add)
    }

    /** main:b831, four points. */
    fun curve(points: IntArray) = curveLines(points) { x1, y1, x2, y2 -> line(x1, y1, x2, y2) }

    /** Slot 01fc, 3108: between the first and second crossing, the third and fourth, the fifth and sixth. */
    fun fill(canvas: Canvas, colour: Int) {
        for (row in minOf(bottom, Canvas.HEIGHT) - 1 downTo 0) {
            val n = counts[row]
            if (n == 0) {
                if (row > top) continue
                break
            }
            val at = USED * row
            val many = if (n <= 2) 2 else if (n <= 4) 4 else USED
            for (i in n..<many) found[at + i] = 0
            sort(at, many)
            for (i in at..<at + many step 2) {
                val left = found[i]
                val right = found[i + 1]
                if (within) {
                    canvas.runAnywhere(left, row, s16(right - left), colour)
                    continue
                }
                if (left >= Canvas.WIDTH || right < 0) continue
                val from = maxOf(left, 0)
                canvas.run(from, row, minOf(right, Canvas.WIDTH) - from, colour)
            }
        }
    }

    private fun sort(at: Int, many: Int) {
        for (i in at + 1..<at + many) {
            val x = found[i]
            var k = i
            while (k > at && found[k - 1] > x) {
                found[k] = found[k - 1]
                k--
            }
            found[k] = x
        }
    }

    private companion object {
        const val USED = 6
        const val MOST = 10
    }
}
