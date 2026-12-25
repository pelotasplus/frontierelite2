package dev.pelotasplus.frontier.draw

/** Slot 0210: a line as pieces of rows, each with its left end, its row and how many points; the end point is left out. A steep line gives pieces of 0 or 1, both of which are one point. */
internal inline fun runsOf(x1: Int, y1: Int, x2: Int, y2: Int, run: (x: Int, y: Int, many: Int) -> Unit) {
    val wide = if (x2 < x1) x1 - x2 else x2 - x1
    val high = if (y2 < y1) y1 - y2 else y2 - y1
    val down = if (y2 >= y1) 1 else -1
    val back = x2 < x1
    var x = x1
    var y = y1
    var many = 0
    if (high <= wide) {
        var error = -(wide shr 1)
        for (left in wide - 1 downTo 0) {
            many++
            if (back) x--
            error += high
            if (error > 0) {
                error -= wide
                run(x, y, many)
                if (!back) x += many
                y += down
                many = 0
            } else if (left == 0) run(x, y, many)
        }
        return
    }
    var error = -(high shr 1)
    repeat(high) {
        error += wide
        many = 0
        if (error > 0) {
            error -= high
            many = 1
            if (back) x--
        }
        run(x, y, many)
        if (!back) x += many
        y += down
    }
}
