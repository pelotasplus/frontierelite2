package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.draw.model.BallData.Cap
import dev.pelotasplus.frontier.draw.model.BallData.Land
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.numbers.Num

/** 1f: a ball with a surface, air, rings, day and night. */
internal fun Program3D.planet(w: IntArray) = Ball(this, kit.balls.getOrPut(w) { BallData.read(w) }).draw()

/** Where the record of a planet holds the two seeds of its coasts. */
private const val SEED = 0x76

/** The least distance a planet counts for in the order. */
private const val AFAR = 0x02625A00

private class Ball(private val program: Program3D, private val ball: BallData) {
    private val list = program.list
    private val frame = program.frame
    private val numbers = program.numbers
    private val detail = program.pass.detail
    private val path = Path()
    private val item = Item.Banded(path)
    private lateinit var limb: Limb
    private var behindX = 0
    private var behindY = 0
    private var shade = 0
    private var globe: Globe? = null

    fun draw() {
        val middle = program.point(ball.middle).camera
        limb = Limb.of(numbers, ball.radius, frame.fine, middle) ?: return
        if (list.hasForms) globe = Globe(middle.copyOf(), limb, ball, frame.axes, frame.sky, frame.record.u16(SEED), frame.record.u16(SEED + 2), detail)
        val over = numbers.mul(limb.aside, limb.depth)
        val side = numbers.mul(limb.radius, limb.tangent)
        fun scaled(a: Num) = numbers.toWord(numbers.div(a, limb.before).up(8))
        val near = scaled(numbers.add(over, Num(s16(-side.mantissa), side.exponent)))
        if (near >= 0xB2) {
            if (ball.sky != 0) airColour()
            return
        }
        val far = scaled(numbers.add(over, side))
        val across = s16(near + far)
        when {
            limb.before.mantissa <= 0 || across >= 0x600 -> wide(near, 0x600, middle)
            across >= 0x199 -> wide(near, far, middle)
            else -> whole(near, far, middle)
        }
        item.entries = Ground(program, ball, limb, path, globe).draw()
    }

    private fun put(middle: IntArray) = program.put(program.distance(middle[0], middle[1], maxOf(middle[2], AFAR)), 2, item.also { it.form = globe })

    /** Four points from the middle of the view. */
    private fun curve(vararg p: Int) {
        path.curve(IntArray(8) { if (it and 1 == 0) s16(p[it] + MIDDLE_X) else s16(MIDDLE_Y - p[it]) })
        list.top += 0x14
    }

    private fun line(x1: Int, y1: Int, x2: Int, y2: Int) {
        path.line(x1, y1, x2, y2)
        list.top += 12
    }

    /** 9bfe: all of the outline can be seen: two halves of an ellipse. */
    private fun whole(near: Int, far: Int, middle: IntArray) {
        val across = numbers.div(limb.radius, numbers.root(limb.before))
        val m = numbers.toWord(numbers.mul(across, Num(0x5555, 1)).up(8))
        val ax = high(near, limb.cos)
        val ay = high(near, limb.sin)
        val bx = high(far, limb.cos)
        val by = high(far, limb.sin)
        val sideX = high(m, limb.cos)
        val sideY = high(m, limb.sin)
        val oneX = s16(ax - sideY)
        val oneY = s16(ay + sideX)
        val twoX = s16(bx - sideY)
        val twoY = s16(by + sideX)
        put(middle)
        curve(ax, ay, oneX, oneY, twoX, twoY, bx, by)
        curve(bx, by, s16(2 * bx - twoX), s16(2 * by - twoY), s16(2 * ax - oneX), s16(2 * ay - oneY), ax, ay)
    }

    /** a037: the outline is cut off by lines from its ends to a point behind. */
    private fun wide(from: Int, far: Int, middle: IntArray) {
        val cos = limb.cos
        val sin = limb.sin
        val near = s16(from - 3)
        val low = s16(3 * limb.reach + near)
        val high = s16(near - limb.reach)
        val up = numbers.div(numbers.norm(Num(3 * limb.reach, 10)), limb.tangent)
        val root = numbers.root(numbers.mul(up, limb.radius))
        val flat = numbers.toWord(numbers.mul(numbers.mul(numbers.div(up, limb.radius), root), limb.before).up(3))
        val height = numbers.toWord(root.up(7))
        val end = s16(flat - height)
        val bend = s16(height / 3 + flat)
        val twice = s16(2 * far)
        behindX = s16(high(twice, cos) + MIDDLE_X)
        behindY = s16(MIDDLE_Y - high(twice, sin))
        val four = intArrayOf(
            s16(high(low, cos) - high(end, sin)), s16(high(low, sin) + high(end, cos)),
            s16(high(high, cos) + high(bend, sin)), s16(high(high, sin) - high(bend, cos)),
            s16(high(high, cos) - high(bend, sin)), s16(high(high, sin) + high(bend, cos)),
            s16(high(end, sin) + high(low, cos)), s16(high(low, sin) - high(end, cos)),
        )
        if (ball.sky != 0 && near > -0xB2) air(four)
        put(middle)
        curve(*four)
        line(s16(four[0] + MIDDLE_X), s16(MIDDLE_Y - four[1]), behindX, behindY)
        line(behindX, behindY, s16(four[6] + MIDDLE_X), s16(MIDDLE_Y - four[7]))
    }

    /** b175: by day the air colours all that is behind everything. */
    private fun airColour() {
        val sky = frame.sky
        val light = sky[0] * limb.centre[0] + sky[1] * limb.centre[1] + sky[2] * limb.centre[2]
        val side = (-((light shl 1) shr 24 shr 2) and 1.inv()).coerceIn(-8, 6)
        shade = frame.shades[side + 8 shr 1]
        if (side < 0 && limb.height >= 5) {
            val c = ball.sky + shade
            list.air = (4 * (c shr 8 and 15) + 3 shl 16) or (4 * (c shr 4 and 15) + 3 shl 8) or (4 * (c and 15) + 3)
        }
    }

    private fun air(four: IntArray) {
        airColour()
        var points = IntArray(8) { if (it and 1 == 0) s16(four[it] + MIDDLE_X) else s16(MIDDLE_Y - four[it]) }
        var outer = Air.HORIZON
        var layers = 0
        for (ring in ball.air) {
            if (ring.size <= detail[2]) continue
            val inner = IntArray(8) {
                val c = if (it and 1 == 0) behindX else behindY
                s16(((s16(points[it] - c) * s16(ring.size) shl 2) shr 16) + c)
            }
            val outline = Path()
            outline.curve(points)
            outline.curve(inner)
            outline.line(inner[0], inner[1], points[0], points[1])
            outline.line(points[6], points[7], inner[6], inner[7])
            outline.fill(program.ask(ring.colour + shade))
            val low = outer * s16(ring.size) shr 14
            program.put(-1, 0x3E, Item.Outlined(outline).also { it.form = globe?.let { globe -> Air(globe, outer, low, layers++) } })
            points = inner
            outer = low
        }
    }
}

/** The borders on a ball: coasts, caps, and where the night begins. */
private class Ground(private val program: Program3D, private val ball: BallData, private val limb: Limb, private val path: Path, private val globe: Globe?) {
    private val list = program.list
    private val frame = program.frame
    private val numbers = program.numbers
    private val detail = program.pass.detail

    /** A direction brought to the ball, what is [seen] of it, and its place on the screen. */
    private class Mark(val x: Int, val y: Int, val z: Int, val seen: Int, val column: Int, val row: Int)

    private var touched = false
    private var number = 0
    private var start = 0
    /** The colour in the lowest left corner of the view. */
    private var base = 0
    private var closed = false
    private val big = s16((0x82C0 * (limb.size and 0xFFFF) shl 1) shr 16)
    private var seedA = frame.record.u16(SEED)
    private var seedB = frame.record.u16(SEED + 2)
    private var roughness = 0
    private var inside = false
    private var colour = 0
    private var level = 0
    private var move = IntArray(3)
    private var depth = 0
    private lateinit var first: Mark
    private lateinit var last: Mark
    /** The lowest crossing of the limb on each side: its row, the way it goes and how many there are. */
    private val leftEnd = IntArray(3)
    private val rightEnd = IntArray(3)
    private var lastRight = 0

    /** Gives the entries of the colours: eight by day, and eight by night when there is one. */
    fun draw(): IntArray {
        val rows = colours()
        for ((i, border) in ball.borders.withIndex()) {
            number = 2 * i
            when (border) {
                is Cap -> cap(border)
                is Land -> land(border)
            }
        }
        number = -3
        roughness = 0
        closed = true
        if (ball.hasNight) {
            val sun = frame.sky
            half(sun, limb.size, 0, 0x20)
            val whole = limb.size and 0xFFFF
            if (ball.hasFour && ball.hasCaps) {
                half(sun, high(limb.size, 0x7BEF), whole shr 2, 0x20)
                half(sun, high(limb.size, 0x7EFE), whole shr 3, 0x30)
            } else if (ball.hasFour) half(sun, high(limb.size, 0x7BEF), whole shr 2, 0x30)
        }
        if (base != 0) {
            path.left(BOTTOM, base)
            list.top += 6
        }
        list.top += 2
        return IntArray(if (ball.hasNight) 16 else 8).also { entries ->
            for (i in entries.indices step 8) {
                list.top += 16
                if (touched) for (k in i..<i + 8) entries[k] = program.ask(rows[k])
                else entries.fill(program.ask(rows[base shr 2 and 15]), i, i + 8)
            }
        }
    }

    /** main:989d to 9b24: eight colours by day and eight by night. */
    private fun colours(): IntArray {
        var four = ball.colours
        if (ball.chooser >= 0) {
            val choice = frame.value(ball.chooser) and 7
            if (choice != 0) four = ball.choices[choice - 1]
        }
        four = four.copyOf()
        four[0] = four[0] and 0xFFF
        fun lighter(row: IntArray, k: Int) = IntArray(row.size) { row[it] + frame.shades[k] and 0xFFFF }
        if (!ball.hasFour) {
            val day = four + (ball.more ?: four)
            return day + lighter(day, 4)
        }
        val wide = s16((limb.size and 0xFFFF) shr 2 - detail[1])
        val dark = lighter(four, 4)
        return when {
            wide <= 0x30 -> four + dark + dark + dark
            ball.hasCaps && wide >= 0x60 -> four + lighter(four, 5) + lighter(four, 7) + dark
            else -> four + dark + lighter(four, 6) + dark
        }
    }

    // ------------------------------------------------------------- borders

    private fun turned(point: IntArray, way: Int = 1) = turn(s16(way * point[0] shl 8), s16(way * point[1] shl 8), s16(way * point[2] shl 8), frame.axes)

    private fun reaches(x: Int, y: Int, z: Int, near: Int, size: Int): Boolean {
        val away = size(s16(limb.centre[0] + x)) + size(s16(limb.centre[1] + y)) + size(s16(s16(limb.centre[2] + z) - near))
        return away and 0xFFFF <= size and 0xFFFF
    }

    /** 9da7: a coast of points, halved until its lines are short, with random bends. */
    private fun land(land: Land) {
        inside = false
        colour = land.colour
        level = limb.size
        move = IntArray(3)
        roughness = if (land.level != 0) 2 * (land.level + limb.shift + 1) and 0xFFFF else 0
        for (hint in land.hints) {
            val at = mark(turned(hint))
            if (limb.size >= OPEN && reaches(at.x, at.y, at.z, 0x80, high(s16(hint[3] shl 8), big))) inside = true
        }
        begin(turned(land.points[0]))
        for (i in 1..<land.points.size) go(turned(land.points[i]))
        finish()
    }

    /** a50a: a circle on the ball, or the two around opposite points. */
    private fun cap(cap: Cap) {
        roughness = 0
        val middle = turned(cap.point, -1)
        val angle = cap.angle shl 6
        val size = high(big, numbers.sin(angle))
        if (size < 0x64) return
        val height = high(big, numbers.cos(angle))
        if (cap.flags and 0x40 != 0) circle(IntArray(3) { s16(-middle[it]) }, size, height, cap.flags and 0x1C)
        circle(middle, size, height, cap.flags and 0x1C)
    }

    private fun circle(axis: IntArray, size: Int, height: Int, colour: Int) {
        if (size > height) return half(axis, size, height, colour)
        val move = IntArray(3) { high(axis[it], s16(-height)) }
        ring(axis, size, move, limb.size >= OPEN && reaches(move[0], move[1], move[2], 0x200, size), colour)
    }

    /** a725: a circle so large that the eye's side is asked by its plane. */
    private fun half(axis: IntArray, size: Int, height: Int, colour: Int) {
        val c = limb.centre
        val total = (c[0] * axis[0] + c[1] * axis[1] + c[2] * axis[2] shl 1) shr 16
        ring(axis, size, IntArray(3) { high(axis[it], s16(-height)) }, total > s16(height), colour)
    }

    /** a795: four points, halved without bends. */
    private fun ring(axis: IntArray, size: Int, move: IntArray, inside: Boolean, colour: Int) {
        this.colour = colour
        this.inside = inside
        level = size
        this.move = move
        val (x, y, z) = axis
        val back = s16(-y)
        val downX = high(x, z)
        val downY = s16(-high(back, z))
        val downZ = s16(-(high(x, x) + high(y, y)))
        begin(intArrayOf(back, x, 0))
        go(intArrayOf(s16(-downX), s16(-downY), s16(-downZ)))
        go(intArrayOf(s16(-back), s16(-x), 0))
        go(intArrayOf(downX, downY, downZ))
        finish()
    }

    /**
     * a9e9. What is seen is negative where the ball faces the eye; else 8 and 10h are behind the view, 2 and 4 say which side,
     * 20h is on the far side, 40h is beyond the edges.
     */
    private fun mark(v: IntArray): Mark {
        val n = numbers.length(v[0], v[1], v[2])
        if (n == 0) return Mark(v[0], v[1], v[2], 0x11, v[0], v[1])
        val up = n.countLeadingZeroBits() - 16
        val whole = n shl up
        val level = level and 0xFFFF
        val q = if (level < whole) s16(((level shl 16).toUInt() / whole.toUInt()).toInt()) else 0
        val x = s16((v[0] * q shl up) shr 16)
        val y = s16((v[1] * q shl up) shr 16)
        val z = s16((v[2] * q shl up) shr 16)
        val wx = s16(x + move[0])
        val wy = s16(y + move[1])
        val wz = s16(z + move[2])
        val ux = s16(wx + limb.centre[0])
        val uy = s16(wy + limb.centre[1])
        val uz = s16(wz + limb.centre[2])
        var seen = if (ux * wx + uy * wy + uz * wz < 0) -127 else if (z < 0) 0x27 else return Mark(x, y, z, 9, x, y)
        if (uz <= 0) return Mark(x, y, z, 0x11, x, y)
        program.projection.of(ux shl 16, uy shl 16, uz shl 16)
        val column = s16(program.projection.x + MIDDLE_X)
        val row = s16(MIDDLE_Y - program.projection.y)
        val inRow = row + 0x50 and 0xFFFF <= 0x148
        if (column + 0x50 and 0xFFFF > 0x1E0) seen = seen and 0x21 or 0x40 or (if (inRow) 4 else 0)
        else if (!inRow) seen = seen and 0x21 or 0x42
        return Mark(x, y, z, seen, column, row)
    }

    private fun begin(v: IntArray) {
        depth = detail[1] + 0x10
        start = path.size
        for (end in arrayOf(leftEnd, rightEnd)) {
            end[0] = -40
            end[1] = 0
            end[2] = 0
        }
        lastRight = 0
        first = mark(v)
        last = first
    }

    private fun go(v: IntArray) = to(mark(v))

    private fun nextSeed() {
        val a = seedA
        val b = seedB
        seedA = a + b and 0xFFFF
        seedB = a + b + (a + b shr 16) and 0xFFFF
    }

    /** ac01: a border goes on. Where it is seen it is halved until it is short. */
    private fun to(new: Mark) {
        nextSeed()
        val old = last
        if (new.seen < 0 != old.seen < 0) return halve(new)
        if (new.seen < 0) {
            val size = size(s16(old.column - new.column)) + size(s16(old.row - new.row))
            return if (s16(size) <= program.kit.main.s16(SIZES + depth)) line(new) else halve(new)
        }
        val seen = old.seen or new.seen
        val halves = when {
            old.seen == new.seen && seen and 0x40 == 0 -> false
            seen and 0x10 != 0 -> true
            seen and 0x20 != 0 && (depth < 0x0A || seen and 8 != 0) -> false
            seen and 2 == 0 && old.column xor new.column >= 0 -> false
            else -> seen and 4 != 0 || old.row xor new.row < 0
        }
        if (halves) halve(new) else last = new
    }

    private fun line(new: Mark) {
        path.line(last.column, last.row, new.column, new.row, colour)
        list.top += 12
        last = new
        inside = false
    }

    /** acde and af2d. */
    private fun halve(new: Mark) {
        depth -= 2
        val old = last
        val heldA = seedA
        val heldB = seedB
        val middle = intArrayOf(s16(new.x + old.x), s16(new.y + old.y), s16(new.z + old.z))
        val bent = s16(roughness - depth)
        val seen = old.seen or new.seen
        if (depth >= 0 && (roughness == 0 || bent < 0x16)) {
            if (roughness != 0) bend(middle, bent and 0xFFFF shr 1)
        } else if (seen and 0x70 != 0 && depth > -20 && seen and 0x20 == 0) nextSeed()
        else {
            depth += 2
            if (new.seen < 0 && old.seen < 0) return line(new)
            if (new.seen >= 0 && old.seen >= 0) {
                last = new
                return
            }
            if (new.seen < 0) {
                last = new
                cross(1, new.x, new.row, new.column)
            } else {
                last = Mark(old.x, old.y, old.z, new.seen, old.column, old.row)
                cross(-1, old.x, old.row, old.column)
            }
            return
        }
        go(middle)
        to(new)
        seedA = heldA
        seedB = heldB
        depth += 2
    }

    private fun bend(middle: IntArray, given: Int) {
        val shift = given + (seedA shr 15) and 31
        var bits = seedB
        nextSeed()
        for (i in 0..6 step 3) {
            bits = bits shl 1
            if (bits and 0x8000 == 0) continue
            bits = bits shl 1
            val way = if (bits and 0x8000 != 0) -1 else 1
            for (k in 0..2) middle[k] = s16(middle[k] + (s16(way * frame.axes[i + k]) shr shift))
        }
    }

    /** afba: the border goes behind the limb, or comes back: on which side of the ball? */
    private fun cross(way: Int, x: Int, at: Int, column: Int) {
        if (at > BOTTOM) {
            if (rightEnd[0] < BOTTOM + 1) rightEnd[0] = BOTTOM + 1
            else if (!(column < lastRight || column == lastRight && way < 0)) return
            rightEnd[1] = way
            rightEnd[2]++
            lastRight = column
            return
        }
        val right = if (column in 0..<0x140) s16(x + move[0]) >= 0 else s16(column - 0x140) >= 0
        if (right) {
            if (at > rightEnd[0] || at == rightEnd[0] && way < 0) lowest(rightEnd, at, way)
            return
        }
        val row = s16(at - 1)
        if (row < 0) return
        path.left(row, colour)
        list.top += 6
        if (row > leftEnd[0] || row == leftEnd[0] && way > 0) lowest(leftEnd, row, way)
    }

    private fun lowest(end: IntArray, row: Int, way: Int) {
        end[0] = row
        end[1] = way
        end[2]++
    }

    /** b082: back to the first point; then, is the lowest corner of the view inside? */
    private fun finish() {
        to(first)
        if (path.size > start) globe?.drawn?.add(number)
        number++
        val turns = when {
            leftEnd[1] != 0 -> leftEnd[1] < 0 && (leftEnd[2] and 1 != 0 || closed)
            rightEnd[1] != 0 -> rightEnd[1] > 0 && (rightEnd[2] and 1 != 0 || closed)
            else -> {
                if (inside) base = base xor colour
                return
            }
        }
        touched = true
        if (turns) base = base xor colour
    }

    private companion object {
        const val SIZES = 0x299D
        const val BOTTOM = 0xA7
        /** From this size on the whole view can lie inside a border. */
        const val OPEN = 0x1000
    }
}
