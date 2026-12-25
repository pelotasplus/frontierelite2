package dev.pelotasplus.frontier.draw.paint

private const val HALF = 0x8000

/**
 * Two edges and the rows between them. A flat edge gets no place of its own: it keeps the one the original's memory still
 * holds in [held], and that can come from the last surface.
 */
internal class Edges(private val canvas: Canvas) {
    private val held get() = canvas.edges
    private val step = IntArray(2)
    private val at = IntArray(2)
    private var row = 0
    private var colour = 0
    private var checked = false
    private var fresh = 0

    fun start(row: Int, colour: Int, checked: Boolean) {
        this.row = row
        this.colour = colour
        this.checked = checked
        step.fill(0)
    }

    fun set(side: Int, ax: Int, ay: Int, bx: Int, by: Int) {
        step[side] = slope(bx - ax, by - ay)
        if (s16(by - ay) != 0) held[side] = (ax shl 16) + HALF - (step[side] shr 1)
        fresh = side
    }

    /** Where the edge lies decides which side it is; half a pixel is added on each. The places of the sides in [keep] stay for later. */
    fun run(rows: Int, first: Boolean = false, keep: Int = BOTH) {
        at[0] = held[0]
        at[1] = held[1]
        val left = if (first) (if (step[1] > step[0]) 0 else 1) else if (at[1] > at[0]) 0 else 1
        for (side in 0..1) if (first || side == fresh) at[side] += if (side == left) -HALF else HALF
        repeat(s16(rows)) {
            at[0] += step[0]
            at[1] += step[1]
            val x = at[left] shr 16
            val length = s16((at[1 - left] shr 16) - x)
            if (checked) canvas.run(x, row, length, colour) else canvas.runAnywhere(x, row, length, colour)
            row = s16(row + 1)
        }
        for (side in 0..1) if (keep shr side and 1 != 0) held[side] = at[side]
    }

    companion object {
        const val BOTH = 3
        const val NEITHER = 0

        /**
         * The step of an edge for one row, in 1/65536, or how far it is when it is flat.
         * ORIGINAL BUG: a step of 128 columns or more in one row loses 256 of them.
         */
        private fun slope(over: Int, rows: Int): Int {
            val across = s16(over)
            val down = s16(rows)
            if (down == 0) return (across shl 16) or (if (across < 0) 0xFFFF else 0)
            var q = idiv(across shl 8, down)
            if (q == NONE) {
                q = idiv(across shl 6, down)
                q = (if (q == NONE) s16(across shl 6) else q) shl 2
            }
            return (if (q < 0) -0x1000000 else 0) or ((q and 0xFFFF) shl 8)
        }
    }
}
