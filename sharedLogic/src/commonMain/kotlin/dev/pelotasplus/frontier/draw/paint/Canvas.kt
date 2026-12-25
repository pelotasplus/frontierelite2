package dev.pelotasplus.frontier.draw.paint

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Picture
import dev.pelotasplus.frontier.draw.readPictures

/** What the fillers take from the player's files: the shapes of the beacons and the pictures. */
class Art internal constructor(internal val beacons: ByteArray, private val pictures: List<Picture>) {
    constructor(program: Program, pictures: List<Picture> = readPictures(program.pictures)) : this(program["el2mcga3"].copy(BEACONS, 0x2A0), pictures)

    fun picture(number: Int): Picture? = pictures.getOrNull(number)

    private companion object {
        const val BEACONS = 0x2C11 - 0xE0
    }
}

/** The view, 168 rows of 320 colour numbers, and everything that el2mcga3 can fill in it. Corners are x and y in turn. */
class Canvas(private val art: Art, val pixels: ByteArray = ByteArray(WIDTH * HEIGHT) { 0x7F }) {
    /** DS:57c7: where the two edges of the last surface ended; a flat edge of the next one starts there. */
    val edges = IntArray(2)

    private val between = Edges(this)
    private val textures = Textures(this, art)
    private val clip = Clip()

    init {
        require(pixels.size >= WIDTH * HEIGHT)
    }

    fun clear(colour: Int) = pixels.fill(colour.toByte(), 0, WIDTH * HEIGHT)

    /**
     * el2mcga3:1a86: a length of nought draws one pixel. ORIGINAL BUG: 16 bits are too few for the widest rows: one comes round
     * and is filled, another passes the edge uncut.
     */
    internal fun run(from: Int, y: Int, many: Int, colour: Int) {
        if (y !in 0..<HEIGHT) return
        var x = from
        var length = many
        if (x < 0) {
            length = s16(length + x)
            x = 0
            if (length <= 0) return
        }
        val room = s16(WIDTH - x - length)
        if (room < 0) {
            length = s16(length + room)
            if (length <= 0) return
        }
        runAnywhere(x, y, length, colour)
    }

    /** 1a99: no look at the left and right edge; a place has 16 bits and comes round. */
    internal fun runAnywhere(x: Int, y: Int, many: Int, colour: Int) {
        if (y !in 0..<HEIGHT || many < 0 || many == 0 && x !in 0..<WIDTH) return
        val at = y * WIDTH + x and 0xFFFF
        val end = at + maxOf(many, 1)
        if (at < WIDTH * HEIGHT) pixels.fill(colour.toByte(), at, minOf(end, WIDTH * HEIGHT))
        if (end > 0x10000) pixels.fill(colour.toByte(), 0, minOf(end - 0x10000, WIDTH * HEIGHT))
    }

    /** Slot 0210. The end point is left out. */
    fun line(x1: Int, y1: Int, x2: Int, y2: Int, colour: Int) {
        val wide = if (x2 < x1) x1 - x2 else x2 - x1
        val high = if (y2 < y1) y1 - y2 else y2 - y1
        val down = if (y2 >= y1) 1 else -1
        val back = x2 < x1
        var x = x1
        var y = y1
        var run = 0
        if (high <= wide) {
            var error = -(wide shr 1)
            for (left in wide - 1 downTo 0) {
                run++
                if (back) x--
                error += high
                if (error > 0) {
                    error -= wide
                    run(x, y, run, colour)
                    if (!back) x += run
                    y += down
                    run = 0
                } else if (left == 0) run(x, y, run, colour)
            }
            return
        }
        var error = -(high shr 1)
        repeat(high) {
            error += wide
            run = 0
            if (error > 0) {
                error -= high
                run = 1
                if (back) x--
            }
            run(x, y, run, colour)
            if (!back) x += run
            y += down
        }
    }

    /** Slot 0264, 1b62. */
    fun triangle(corners: IntArray, colour: Int) = triangle(corners, colour, false)

    private fun triangle(p: IntArray, colour: Int, checked: Boolean) {
        var ax = p[0]; var ay = p[1]; var bx = p[2]; var by = p[3]; var cx = p[4]; var cy = p[5]
        var v: Int
        if (ay > by) { v = ax; ax = bx; bx = v; v = ay; ay = by; by = v }
        if (ay > cy) { v = ax; ax = cx; cx = v; v = ay; ay = cy; cy = v }
        if (by > cy) { v = bx; bx = cx; cx = v; v = by; by = cy; cy = v }
        between.start(ay, colour, checked)
        between.set(0, ax, ay, bx, by)
        between.set(1, ax, ay, cx, cy)
        val one = edges[0]
        val other = edges[1]
        between.run(by - ay, first = true)
        edges[0] = one
        between.set(0, bx, by, cx, cy)
        between.run(cy - by, keep = Edges.NEITHER)
        edges[1] = other
    }

    /** Slot 022c, 1e74. The corners are two and two: a, b, d, c goes around. */
    fun quad(corners: IntArray, colour: Int) = quad(corners, colour, false)

    private fun quad(p: IntArray, colour: Int, checked: Boolean) {
        var ax = p[0]; var ay = p[1]; var bx = p[2]; var by = p[3]; var cx = p[4]; var cy = p[5]; var dx = p[6]; var dy = p[7]
        while (ay > minOf(by, cy, dy)) {
            val x = ax
            val y = ay
            ax = bx; ay = by; bx = dx; by = dy; dx = cx; dy = cy; cx = x; cy = y
        }
        between.start(ay, colour, checked)
        between.set(0, ax, ay, bx, by)
        between.set(1, ax, ay, cx, cy)
        val side = if (s16(cy - ay) > s16(by - ay)) 0 else 1
        val nearX = if (side == 0) bx else cx
        val nearY = if (side == 0) by else cy
        val farX = if (side == 0) cx else bx
        val farY = if (side == 0) cy else by
        between.run(nearY - ay, first = true)
        between.set(side, nearX, nearY, dx, dy)
        if (s16(dy - nearY) > s16(farY - nearY)) {
            between.run(farY - nearY, keep = 1 shl side)
            between.set(1 - side, farX, farY, dx, dy)
            between.run(dy - farY, keep = Edges.NEITHER)
        } else {
            between.run(dy - nearY, keep = 2 shr side)
            between.set(side, dx, dy, farX, farY)
            between.run(farY - dy, keep = Edges.NEITHER)
        }
    }

    /** 1e41: nothing when every corner is outside. */
    fun quadChecked(corners: IntArray, colour: Int) {
        var inside = 0
        for (i in 0..3) if (corners[2 * i] in 0..<WIDTH && corners[2 * i + 1] in 0..<HEIGHT) inside++
        if (inside > 0) quad(corners, colour, inside < 4)
    }

    /** Slot 01d4, 2f4e: nothing when the whole disc is outside. */
    fun discChecked(x: Int, y: Int, size: Int, colour: Int) {
        val half = size shr 1
        if (x < 0 && x + half <= 0 || x >= WIDTH && x - half >= WIDTH || y < 0 && y + half <= 0 || y >= HEIGHT && y - half >= HEIGHT) return
        disc(x, y, size, colour)
    }

    /** Slot 01d8, 2f5a. */
    fun disc(x: Int, y: Int, size: Int, colour: Int) {
        val across = size and 0xFFFF
        if (across >= LARGEST) return
        if (across < SMALL.size) {
            if (x in 2..<0x13E && y in 2..<0xA6) SMALL[across].let { for (i in it.indices step 3) run(x + it[i], y + it[i + 1], it[i + 2], colour) }
            return
        }
        val rows = circle(across)
        for (i in rows.indices) {
            val row = y - (across shr 1) + i
            if (row >= HEIGHT) break
            if (row >= 0) run(x - rows[i], row, 2 * rows[i], colour)
        }
    }

    /** Slot 0214, 2dd1: one of the shapes at 2c11, a half width for each row. */
    fun beacon(x: Int, y: Int, size: Int, colour: Int) {
        for (i in 0..<0x20) {
            val wide = art.beacons.getOrElse(0xE0 + size + i) { return }.toInt()
            if (wide < 0) return
            val row = y - 6 + i
            if (wide == 0 || row !in 0..<HEIGHT) continue
            val left = maxOf(x + 2 - wide, 0)
            var length = 2 * wide - 1
            if (left + length >= WIDTH) length = WIDTH - 1 - left
            if (left < WIDTH) run(left, row, length, colour)
        }
    }

    fun texturedTriangle(corners: IntArray, picture: Int, inks: IntArray) = textures.triangle(corners, picture, inks)

    fun texturedQuad(corners: IntArray, picture: Int, inks: IntArray) = textures.quad(corners, picture, inks)

    /** main:b77c: a curve in lines. */
    fun thinCurve(points: IntArray, colour: Int) = curveLines(points) { x1, y1, x2, y2 ->
        val starts = x1 in 0..<WIDTH && y1 in 0..<HEIGHT
        if (x2 in 0..<WIDTH && y2 in 0..<HEIGHT) {
            if (starts) line(x1, y1, x2, y2, colour) else {
                clip.move(x1, y1, x2, y2)
                line(clip.x, clip.y, x2, y2, colour)
            }
        } else if (starts) {
            clip.move(x2, y2, x1, y1)
            line(x1, y1, clip.x, clip.y, colour)
        }
    }

    companion object {
        const val WIDTH = 320
        const val HEIGHT = 168
        private const val LARGEST = 0x3F0

        /** Discs below six pixels: across, down and length of each row. */
        private val SMALL = arrayOf(
            intArrayOf(0, 0, 1), intArrayOf(-1, -1, 2, -1, 0, 2), intArrayOf(0, -1, 1, -1, 0, 3, 0, 1, 1), intArrayOf(-1, -1, 3, -1, 0, 3, -1, 1, 3),
            intArrayOf(-1, -2, 2, -2, -1, 4, -2, 0, 4, -1, 1, 2), intArrayOf(0, -2, 1, -1, -1, 3, -2, 0, 5, -1, 1, 3, 0, 2, 1),
        )
        private val circles = arrayOfNulls<IntArray>(LARGEST)

        private fun circle(size: Int): IntArray = circles[size] ?: halfWidths(size).also { circles[size] = it }

        /** 2f5a: half the width of each row, from the top. */
        private fun halfWidths(size: Int): IntArray {
            val half = size shr 1
            val rows = IntArray(2 * half)
            var top = 0
            var up = half - 1
            var down = half
            var bottom = 2 * half - 1
            var end = 4 * half
            var at = 0
            var near = 0
            var far = half
            var error = size - 2
            if (error == 5) error += 3
            error = -error + 6
            while (true) {
                at += 4
                near++
                if (end < at) return rows
                rows[up--] = far
                rows[down++] = far
                if (end == at) return rows
                if (error < 0) {
                    error += at + 6
                    continue
                }
                rows[top++] = near
                rows[bottom--] = near
                error += at - end + 10
                end -= 4
                far--
            }
        }
    }
}
