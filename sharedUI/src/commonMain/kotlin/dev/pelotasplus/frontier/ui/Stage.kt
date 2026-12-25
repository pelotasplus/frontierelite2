package dev.pelotasplus.frontier.ui

private const val WIDE = 320
private const val HIGH = 200

/** Where the picture of the game stands in the window, in its pixels. The rest is black. */
class Stage(val left: Int, val top: Int, val width: Int, val height: Int) {
    /** Which of the 320 by 200 points stands at a pixel of the window; null beside the picture. */
    fun place(x: Int, y: Int): Pair<Int, Int>? =
        if (x - left !in 0..<width || y - top !in 0..<height) null
        else at(x - left, WIDE, width) to at(y - top, HIGH, height)

    /** By the middle of the pixel, as the picture is stretched. */
    private fun at(pixel: Int, points: Int, pixels: Int) = ((2L * pixel + 1) * points / (2L * pixels)).toInt()
}

/** The largest 4:3 that fits, in the middle: the game's points were higher than wide on the screens of its time. */
fun stageIn(width: Int, height: Int): Stage {
    if (width <= 0 || height <= 0) return Stage(0, 0, 0, 0)
    val isWide = width.toLong() * 3 > height.toLong() * 4
    val across = if (isWide) (height.toLong() * 4 / 3).toInt() else width
    val down = if (isWide) height else (width.toLong() * 3 / 4).toInt()
    return Stage((width - across) / 2, (height - down) / 2, across, down)
}

/** When a pass is due: 25 a second as in the original, whatever the screen's own rate. */
class Pace {
    private var next = Long.MIN_VALUE
    private var last = Long.MIN_VALUE

    /** For each frame of the screen. What came late is not made up for. */
    fun isDue(nanos: Long): Boolean {
        if (nanos < last) next = nanos
        last = nanos
        if (nanos < next) return false
        next = if (next == Long.MIN_VALUE || nanos - next >= PASS) nanos + PASS else next + PASS
        return true
    }

    private companion object {
        const val PASS = 40_000_000L
    }
}
