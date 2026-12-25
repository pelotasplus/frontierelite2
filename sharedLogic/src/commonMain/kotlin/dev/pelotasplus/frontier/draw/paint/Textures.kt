package dev.pelotasplus.frontier.draw.paint

import dev.pelotasplus.frontier.draw.Picture

private const val HALF = 0x8000
private const val HALVED = 0xDF

/** Pictures laid on surfaces: made ready in [texels], then drawn row by row between two edges. */
internal class Textures(private val canvas: Canvas, private val art: Art) {
    private val texels = ByteArray(0x10000)
    private var usedRows = 0
    private var inks = IntArray(8)
    private var padded = false
    private var wide = 0
    private var high = 0
    private var row = 0
    private val x = IntArray(2)
    private val dx = IntArray(2)
    /** Where in the picture each edge is, and its step: across and down of the left one, then of the right. */
    private val tex = IntArray(4)
    private val dt = IntArray(4)
    private val corners = IntArray(8)

    /** Slot 0208, 3635: the picture's top left, top right and bottom left corners. */
    fun triangle(given: IntArray, picture: Int, colours: IntArray) {
        given.copyInto(corners, 0, 0, 6)
        if (turnsLeft()) swap(1, 2)
        val (ax, ay) = corners
        val (bx, by) = Two(corners[2], corners[3])
        val (cx, cy) = Two(corners[4], corners[5])
        val order = (if (ay > by) 1 else 0) + (if (ay > cy) 2 else 0) + (if (by > cy) 4 else 0)
        if (order == 2 || order == 5) return
        val number = picture and 0xFFF
        val image = art.picture(number) ?: return
        val size = (far(ax, bx) + far(bx, cx) shr 1) + (far(ay, by) + far(by, cy) shr 1)
        prepare(image, number, colours, shrink(size, image.width, image.height), 0)
        val w = wide
        val h = high
        when (order) {
            0, 4 -> {
                start(ay, 0, 0)
                left(ax, ay, cx, cy, 0, perRow(h, cy - ay))
                right(ax, ay, bx, by, perRow(w, by - ay), 0)
                if (order == 0) {
                    run(by - ay)
                    right(bx, by, cx, cy, perRow(-w, cy - by), perRow(h, cy - by), u = full(w))
                    run(cy - by)
                } else {
                    run(cy - ay)
                    left(cx, cy, bx, by, perRow(w, by - cy), perRow(-h, by - cy), v = full(h))
                    run(by - cy)
                }
            }
            6, 7 -> {
                start(cy, 0, full(h))
                left(cx, cy, bx, by, perRow(w, by - cy), perRow(-h, by - cy))
                right(cx, cy, ax, ay, 0, perRow(-h, ay - cy))
                if (order == 6) {
                    run(ay - cy)
                    right(ax, ay, bx, by, perRow(w, by - ay), 0, v = 0)
                    run(by - ay)
                } else {
                    run(by - cy)
                    left(bx, by, ax, ay, perRow(-w, ay - by), 0, u = full(w), v = 0)
                    run(ay - by)
                }
            }
            else -> {
                start(by, full(w), 0)
                left(bx, by, ax, ay, perRow(-w, ay - by), 0)
                right(bx, by, cx, cy, perRow(-w, cy - by), perRow(h, cy - by))
                if (order == 3) {
                    run(cy - by)
                    right(cx, cy, ax, ay, 0, perRow(-h, ay - cy), u = 0, v = full(h))
                    run(ay - cy)
                } else {
                    run(ay - by)
                    left(ax, ay, cx, cy, 0, perRow(h, cy - ay), u = 0)
                    run(cy - ay)
                }
            }
        }
    }

    /** Slot 0204, 44d1: a, b, c, d go around. Bits 12 and 13 of the picture turn it, bit 14 mirrors it. */
    fun quad(given: IntArray, picture: Int, colours: IntArray) {
        given.copyInto(corners, 0, 0, 8)
        var turned = picture shr 12 and 0xF
        var mirrored = picture shr 12 and 4
        if (turnsLeft()) {
            swap(1, 3)
            mirrored = mirrored xor 4
            turned = -turned
        }
        if ((corners[1] - corners[7]) * (corners[2] - corners[0]) - (corners[0] - corners[6]) * (corners[3] - corners[1]) >= 0) return flat(colours[0])
        while (corners[1] > minOf(corners[3], corners[5], corners[7])) {
            val x = corners[0]
            val y = corners[1]
            corners.copyInto(corners, 0, 2, 8)
            corners[6] = x
            corners[7] = y
            turned++
        }
        val number = picture and 0xFFF
        val image = art.picture(number) ?: return
        var acrossAll = 0
        var downAll = 0
        for (i in 0..3) {
            acrossAll += far(corners[2 * i], corners[2 * i + 2 and 7])
            downAll += far(corners[2 * i + 1], corners[2 * i + 3 and 7])
        }
        prepare(image, number, colours, shrink((acrossAll shr 2) + (downAll shr 2), image.width, image.height, number == HALVED), turned and 3 or mirrored)
        val (ax, ay) = corners
        val (bx, by) = Two(corners[2], corners[3])
        val (cx, cy) = Two(corners[4], corners[5])
        val (dx, dy) = Two(corners[6], corners[7])
        val w = wide
        val h = high
        // A side without height has no step; where it is needed the rest is left out, or the whole surface is one colour.
        val ad = if (dy != ay) perRow(h, dy - ay) else 0
        val ab = if (by != ay) perRow(w, by - ay) else 0
        val bc = if (cy != by) perRow(h, cy - by) else 0
        val dc = if (cy != dy) perRow(w, cy - dy) else 0
        start(ay, 0, 0)
        if (dy <= cy && by <= cy) {
            if (ay == cy) return flat(colours[0])
            left(ax, ay, dx, dy, 0, ad)
            right(ax, ay, bx, by, ab, 0)
            if (by <= dy) {
                if (dy == ay) return flat(colours[0])
                run(by - ay)
                if (cy == by) return
                right(bx, by, cx, cy, 0, bc, u = full(w), swapped = true)
                run(dy - by)
                if (cy == dy) return
                left(dx, dy, cx, cy, dc, 0, v = full(h))
                run(cy - dy)
            } else {
                if (by == ay) return flat(colours[0])
                run(dy - ay)
                if (cy == dy) return
                left(dx, dy, cx, cy, dc, 0, v = full(h))
                run(by - dy)
                if (cy == by) return
                right(bx, by, cx, cy, 0, bc, u = full(w))
                run(cy - by)
            }
        } else if (dy > cy) {
            if (by > cy || dy == ay) return flat(colours[0])
            left(ax, ay, dx, dy, 0, ad)
            right(ax, ay, bx, by, ab, 0)
            run(by - ay)
            right(bx, by, cx, cy, 0, bc, u = full(w))
            run(cy - by)
            right(cx, cy, dx, dy, dc, 0, v = full(h))
            run(dy - cy)
        } else {
            if (by == ay) return flat(colours[0])
            right(ax, ay, bx, by, ab, 0)
            left(ax, ay, dx, dy, 0, ad)
            run(dy - ay)
            left(dx, dy, cx, cy, dc, 0, v = full(h))
            run(cy - dy)
            left(cx, cy, bx, by, 0, bc, u = full(w))
            run(by - cy)
        }
    }

    private fun flat(colour: Int) {
        swap(2, 3)
        canvas.quadChecked(corners, colour)
    }

    private fun turnsLeft() =
        (corners[5] - corners[3]) * (corners[2] - corners[0]) - (corners[4] - corners[2]) * (corners[3] - corners[1]) < 0

    private fun swap(one: Int, other: Int) {
        for (i in 0..1) {
            val v = corners[2 * one + i]
            corners[2 * one + i] = corners[2 * other + i]
            corners[2 * other + i] = v
        }
    }

    private fun prepare(image: Picture, number: Int, colours: IntArray, times: Int, turned: Int) {
        inks = colours
        padded = number != 0xD0 && number !in 0xD3..0xD8
        var w = image.width
        var h = image.height
        val across: Int
        val down: Int
        when (turned) {
            0 -> { across = 1; down = w }
            1 -> { across = w; down = -1 }
            2 -> { across = -1; down = -w }
            3 -> { across = -w; down = 1 }
            4 -> { across = w; down = 1 }
            5 -> { across = 1; down = -w }
            6 -> { across = -w; down = -1 }
            else -> { across = -1; down = w }
        }
        var at = (if (across == -1 || down == -1) w - 1 else 0) + (if (across == -w || down == -w) w * (h - 1) else 0)
        if (turned and 1 != 0) {
            w = h
            h = image.width
        }
        wide = maxOf(w shr times, 1)
        high = maxOf(h shr times, 1)
        texels.fill(0, 0, usedRows shl 8)
        usedRows = minOf(high, 256)
        val columns = wide + if (turned == 0 && times == 0) 1 else 0
        for (row in 0..<usedRows) {
            for (i in 0..<columns) {
                val p = at + (i * across shl times)
                if (p in image.pixels.indices) texels[(row shl 8 or i) and 0xFFFF] = inks[image.pixels[p].toInt() and 7].toByte()
            }
            at += down shl times
        }
        if (columns > 256) usedRows = 256
    }

    /** Both edges begin in one corner of the picture. */
    private fun start(row: Int, u: Int, v: Int) {
        this.row = row
        tex[0] = u; tex[1] = v; tex[2] = u; tex[3] = v
        x.fill(0)
        dx.fill(0)
        dt.fill(0)
    }

    private fun left(ax: Int, ay: Int, bx: Int, by: Int, du: Int, dv: Int, u: Int = KEEP, v: Int = KEEP) = edge(0, ax, ay, bx, by, du, dv, u, v, false)

    private fun right(ax: Int, ay: Int, bx: Int, by: Int, du: Int, dv: Int, u: Int = KEEP, v: Int = KEEP, swapped: Boolean = false) =
        edge(1, ax, ay, bx, by, du, dv, u, v, swapped)

    private fun edge(side: Int, ax: Int, ay: Int, bx: Int, by: Int, du: Int, dv: Int, u: Int, v: Int, swapped: Boolean) {
        x[side] = ax shl 16
        dx[side] = if (swapped) perRow(ax - bx, ay - by) else perRow(bx - ax, by - ay)
        dt[2 * side] = du
        dt[2 * side + 1] = dv
        if (u != KEEP) tex[2 * side] = u
        if (v != KEEP) tex[2 * side + 1] = v
    }

    /** 5448. */
    private fun run(rows: Int) {
        if (rows <= 0) return
        x[1] += HALF
        x[0] -= HALF
        val padLeft = if (padded && dx[0] < 0) (-dx[0].toLong() + 0x17FFF shr 17).toInt() else 0
        val padRight = if (padded && dx[1] >= 0) (dx[1].toLong() + 0x17FFF shr 17).toInt() else 0
        repeat(rows) {
            if (row in 0..<Canvas.HEIGHT) draw(x[0] shr 16, x[1] shr 16, padLeft, padRight)
            x[0] += dx[0]
            x[1] += dx[1]
            for (i in 0..3) tex[i] += dt[i]
            row++
        }
        x[1] -= HALF
        x[0] += HALF
    }

    private fun draw(left: Int, right: Int, padLeft: Int, padRight: Int) {
        val pixels = canvas.pixels
        val start = row * Canvas.WIDTH
        val plain = inks[0].toByte()
        if (padLeft != 0 && left in 0x10..Canvas.WIDTH) pixels.fill(plain, start + left - minOf(padLeft, left), start + left)
        if (padRight != 0 && right in 0..0x12F) {
            val n = if (padRight >= 16) minOf(padRight, Canvas.WIDTH - 1 - right) else padRight
            pixels.fill(plain, start + right + 1, start + right + 1 + n)
        }
        if (right < 0 || left >= Canvas.WIDTH || right <= left) return
        val across = step(tex[2] - tex[0], right - left)
        val down = step(tex[3] - tex[1], right - left)
        var u = tex[0] shr 8
        var v = tex[1] shr 8
        val first = maxOf(left, 0)
        if (left < 0) {
            u -= left * across
            v -= left * down
        }
        for (at in start + first..start + minOf(right, Canvas.WIDTH - 1)) {
            pixels[at] = texels[(v and 0xFF00) or (u shr 8 and 0xFF)]
            u += across
            v += down
        }
    }

    private fun step(over: Int, wide: Int): Int {
        var far = over shr 8
        if (far != 0) {
            far++
            if (far >= 0) far -= 2
        }
        val q = idiv(far, s16(wide))
        return if (q == NONE) s16(far) else q
    }

    private class Two(val x: Int, val y: Int) {
        operator fun component1() = x
        operator fun component2() = y
    }

    private companion object {
        /** An edge goes on in the picture where the one before it ended. */
        const val KEEP = Int.MIN_VALUE

        fun full(v: Int) = (v shl 16) - 1

        fun far(a: Int, b: Int): Int {
            val v = s16(a - b)
            return (if (v < 0) -v else v) and 0xFFFF
        }

        /** 466c: how often the picture is halved. */
        fun shrink(size: Int, width: Int, height: Int, halved: Boolean = false): Int {
            var whole = width + height
            whole -= whole shr 2
            if (halved) whole = whole shr 1
            var times = 0
            while (true) {
                whole = whole shr 1
                if (size >= whole) return times
                times++
            }
        }

        /** 35cf: a quotient in 1/65536, rounded a little towards nought. */
        fun perRow(across: Int, down: Int): Int {
            val over = s16(across)
            val rows = s16(down)
            if (rows != 0) {
                var q = idiv((over shl 8) + (if (over < 0) 1 else if (over == 0) 0xFF else -1), rows)
                if (q != NONE) return q shl 8
                q = idiv(over shl 6, rows)
                if (q != NONE) return q shl 10
            }
            return if (over < 0) -0x7FFFFFFF else 0x7FFFFFFF
        }
    }
}
