package dev.pelotasplus.frontier.draw.sharp

/**
 * Turns shapes of any form into triangles. Going down the view, each edge that is passed from left to right changes what is there: [edge] says by which bits,
 * and an exclusive or of all of them tells the colour. So one bit is inside and outside of one shape, and several bits are the borders on a planet.
 *
 * It goes from one height to the next at which an edge begins, ends or crosses its neighbour. What lies between two edges goes on as one piece for as long as both do.
 */
internal class Sweep {
    private var top = DoubleArray(256)
    private var bottom = DoubleArray(256)
    private var start = DoubleArray(256)
    private var slope = DoubleArray(256)
    private var changes = IntArray(256)
    private var count = 0

    /** The edges that the present height passes, from left to right. */
    private var active = IntArray(64)
    private var many = 0

    /** What is not finished: the edges on both sides, the colour, and where it began. Those of the last height, and those of this one. */
    private class Pieces {
        var left = IntArray(64)
        var right = IntArray(64)
        var shade = IntArray(64)
        var from = DoubleArray(64)
        var count = 0

        fun add(l: Int, r: Int, colour: Int, y: Double) {
            if (count == left.size) {
                left = left.copyOf(2 * count)
                right = right.copyOf(2 * count)
                shade = shade.copyOf(2 * count)
                from = from.copyOf(2 * count)
            }
            left[count] = l
            right[count] = r
            shade[count] = colour
            from[count++] = y
        }
    }

    private var open = Pieces()
    private var next = Pieces()

    fun reset() { count = 0 }

    /** One side of a shape. What lies above, below or beside the view is laid onto its edge or left out, and so is what is nowhere. */
    fun edge(x1: Double, y1: Double, x2: Double, y2: Double, change: Int = 1) {
        if (y1 == y2 || !(x1.isFinite() && y1.isFinite() && x2.isFinite() && y2.isFinite())) return
        if (y1 > y2) return edge(x2, y2, x1, y1, change)
        if (y2 <= 0 || y1 >= Lens.BOTTOM) return
        val slope = (x2 - x1) / (y2 - y1)
        val low = maxOf(y1, 0.0)
        val high = minOf(y2, Lens.BOTTOM)
        // Where it passes the left and the right edge of the view; beside it a side runs straight down along that edge.
        val one = if (slope == 0.0) low else (y1 - x1 / slope).coerceIn(low, high)
        val two = if (slope == 0.0) low else (y1 + (Lens.RIGHT - x1) / slope).coerceIn(low, high)
        val first = minOf(one, two)
        val second = maxOf(one, two)
        fun at(y: Double) = side(x1 + slope * (y - y1))
        add(at(low), low, at(first), first, change)
        add(at(first), first, at(second), second, change)
        add(at(second), second, at(high), high, change)
    }

    private fun side(x: Double) = x.coerceIn(0.0, Lens.RIGHT)

    private fun add(x1: Double, y1: Double, x2: Double, y2: Double, change: Int) {
        if (y2 <= y1) return
        if (count == top.size) {
            top = top.copyOf(2 * count)
            bottom = bottom.copyOf(2 * count)
            start = start.copyOf(2 * count)
            slope = slope.copyOf(2 * count)
            changes = changes.copyOf(2 * count)
        }
        top[count] = y1
        bottom[count] = y2
        start[count] = x1
        slope[count] = (x2 - x1) / (y2 - y1)
        changes[count++] = change
    }

    /** Rounding must not leave a hair of it out of the view. */
    private fun at(e: Int, y: Double) = (start[e] + slope[e] * (y - top[e])).coerceIn(0.0, Lens.RIGHT)

    /** What the changes of all sides to the left of a place come to. */
    fun bits(x: Double, y: Double): Int {
        var bits = 0
        for (e in 0..<count) if (top[e] <= y && y < bottom[e] && at(e, y) <= x) bits = bits xor changes[e]
        return bits
    }

    /** All that was given since [reset], in the colours that [shadeOf] makes of the bits; none where it is below 0. */
    fun fill(mesh: Weaver, shadeOf: (Int) -> Int) {
        if (count == 0) return
        val order = (0..<count).sortedBy { top[it] }
        val heights = DoubleArray(2 * count) { if (it < count) top[it] else bottom[it - count] }.also { it.sort() }
        many = 0
        open.count = 0
        var given = 0
        for (i in 0..<heights.size - 1) {
            val from = heights[i]
            val to = heights[i + 1]
            if (to <= from) continue
            many = active.keep(many) { bottom[it] > from }
            while (given < count && top[order[given]] <= from) {
                if (many == active.size) active = active.copyOf(2 * many)
                active[many++] = order[given++]
            }
            sort(from, to)
            band(from, to, mesh, shadeOf)
        }
        for (n in 0..<open.count) piece(open, n, heights.last(), mesh)
    }

    private inline fun IntArray.keep(size: Int, isKept: (Int) -> Boolean): Int {
        var n = 0
        for (i in 0..<size) if (isKept(this[i])) this[n++] = this[i]
        return n
    }

    /** By where they are at [from]; of those that meet there, by where they go. */
    private fun sort(from: Double, to: Double) {
        for (i in 1..<many) {
            val e = active[i]
            var k = i
            while (k > 0 && isAfter(active[k - 1], e, from, to)) {
                active[k] = active[k - 1]
                k--
            }
            active[k] = e
        }
    }

    private fun isAfter(a: Int, b: Int, from: Double, to: Double): Boolean {
        val here = at(a, from) - at(b, from)
        return if (here > SAME || here < -SAME) here > 0 else at(a, to) > at(b, to)
    }

    /** From one height to the next, with a stop at each crossing on the way. */
    private fun band(from: Double, to: Double, mesh: Weaver, shadeOf: (Int) -> Int) {
        var y = from
        // Each stop puts two edges in their order for good, so there can be no more than this.
        var left = many * many / 2 + 1
        while (left-- > 0) {
            var crossing = to
            for (i in 1..<many) {
                val a = active[i - 1]
                val b = active[i]
                val here = at(b, y) - at(a, y)
                val there = at(b, to) - at(a, to)
                if (there >= -SAME) continue
                crossing = minOf(crossing, if (here <= 0) y else y + (to - y) * here / (here - there))
            }
            if (crossing > y) spans(y, mesh, shadeOf)
            if (crossing >= to) return
            y = crossing
            // All that meet here change places.
            for (i in 1..<many) {
                val e = active[i]
                var k = i
                while (k > 0 && at(active[k - 1], y) >= at(e, y) - SAME && at(active[k - 1], to) > at(e, to) + SAME) {
                    active[k] = active[k - 1]
                    k--
                }
                active[k] = e
            }
        }
        spans(y, mesh, shadeOf)
    }

    /** What lies between the edges from [y] on: the same as before goes on, all else ends and begins here. */
    private fun spans(y: Double, mesh: Weaver, shadeOf: (Int) -> Int) {
        next.count = 0
        var bits = 0
        var left = -1
        var shade = -1
        fun end(right: Int) {
            if (shade < 0) return
            var from = y
            for (n in 0..<open.count) if (open.left[n] == left && open.right[n] == right && open.shade[n] == shade) {
                from = open.from[n]
                open.shade[n] = -1
                break
            }
            next.add(left, right, shade, from)
        }
        for (i in 0..<many) {
            bits = bits xor changes[active[i]]
            val now = shadeOf(bits)
            if (now == shade) continue
            end(active[i])
            left = active[i]
            shade = now
        }
        for (n in 0..<open.count) piece(open, n, y, mesh)
        val v = open
        open = next
        next = v
    }

    private fun piece(of: Pieces, n: Int, to: Double, mesh: Weaver) {
        if (of.shade[n] < 0) return
        val from = of.from[n]
        val l = of.left[n]
        val r = of.right[n]
        val ax = at(l, from)
        val bx = at(r, from)
        val cx = at(r, to)
        val dx = at(l, to)
        if (bx - ax > SAME) mesh.plain(ax, from, bx, from, cx, to, of.shade[n])
        if (cx - dx > SAME) mesh.plain(ax, from, cx, to, dx, to, of.shade[n])
    }

    private companion object {
        /** Nearer than this two edges are in one place. */
        const val SAME = 1e-7
    }
}
