package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.audio.loudness
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.model.Frame.Companion.UNSEEN
import dev.pelotasplus.frontier.draw.model.Paints.Companion.deep
import dev.pelotasplus.frontier.draw.model.Paints.Companion.lit
import dev.pelotasplus.frontier.draw.model.Paints.Companion.unlit
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Form
import dev.pelotasplus.frontier.draw.paint.Item
import dev.pelotasplus.frontier.draw.paint.Origin
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.FrameLeftovers
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Texts
import dev.pelotasplus.frontier.texts.Values

/**
 * Where an item comes from: the model, the number of the [step] in its program, and the [points] that the step asked for:
 * x, y and z before the camera of each, in the order it asked.
 */
class Source(val table: ModelTable, val model: Int, val step: Int, val points: IntArray) : Origin

/** What all models of one pass share. */
internal class Pass(
    val kit: Kit, val paints: Paints, val shapes: Shapes, val texts: Texts, val list: DrawList, val colours: Colours, val day: Int, val detail: IntArray,
    val frames: Iterator<FrameLeftovers>?,
) {
    fun left(): FrameLeftovers? = if (frames != null && frames.hasNext()) frames.next() else null
}

/** main:b207: the program of one model for one frame. [stack] is where the original's stack would stand. */
internal class Program3D(val pass: Pass, val frame: Frame, private val stack: Int) {
    val list get() = pass.list
    val kit get() = pass.kit
    val paints get() = pass.paints
    val numbers get() = pass.kit.numbers
    val projection get() = pass.kit.projection
    private var step = 0
    private val asked = ArrayList<Spot>()

    /** Gives the last word it read. */
    fun run(steps: List<Step>): Int {
        var i = 0
        while (true) {
            if (list.top + ROOM >= stack) {
                list.stop()
                return 0
            }
            val now = steps[i]
            step = i
            asked.clear()
            val w = now.words
            if (now.op == 0) return w[0]
            if (does(now.op, w)) {
                if (w[0] shr 4 and 0xFFE == 0) return w.last()
                i = now.next
            } else i++
        }
    }

    /** One step; true when the next ones are to be skipped. */
    private fun does(op: Int, w: IntArray): Boolean {
        when (op) {
            0x01 -> ball(w[0] shr 4, w[1], w[2])
            0x02 -> line(paints.flat(lit(deep(w[0] shr 4), frame.shades[3], frame.bits)), point(w[1]), point(w[1] shr 8))
            0x03 -> triangle(w[0] shr 4, w[1], w[2])
            0x04 -> quad(w[0] shr 4, w[1], w[2], w[3])
            0x05 -> outline(w)
            0x06 -> depth(w)
            0x07 -> {
                triangle(w[0] shr 4, w[1] xor 0x101, w[2] xor 0x101)
                asked.clear()
                triangle(w[0] shr 4, w[1], w[2])
            }
            0x08 -> {
                quad(w[0] shr 4, w[1] xor 0x101, w[2] xor 0x101, w[3] xor 1)
                asked.clear()
                quad(w[0] shr 4, w[1], w[2], w[3])
            }
            0x09 -> spike(w)
            0x0A -> text(w)
            0x0B -> return nearer(w)
            0x0C -> return !nearer(w)
            0x0D, 0x1D -> compute(w)
            0x0E -> model(w, frame.bits, 0, 2)
            0x0F -> frame.place.let { (x, y, z) -> loudness(x, y, z) }?.let { list.heard(w[0] shr 5, it) }
            0x10, 0x11 -> tube(w)
            0x12 -> label(w[0] shr 5, w[1])
            0x13 -> return !tested(w)
            0x14 -> return tested(w)
            0x15 -> if (w[0] and 0x8000 != 0) list.unbranch() else list.branch(distance(spot(w[0] shr 5).camera))
            0x16 -> curve(w)
            0x18 -> row(w)
            0x19 -> faceTheLight(w)
            0x1A -> tint(w)
            0x1B -> {
                val size = s16(w[2] and 0xF7FF) shr 12
                model(w, unlit(deep(w[2] shl 1), frame.bits), if (w[2] and 0x800 != 0) frame.values[size and 7] else size, 3)
            }
            0x1C -> turnRound(w)
            0x1E -> aside(w)
            0x1F -> planet(w)
            else -> throw Damaged("step ${op.toString(16)}")
        }
        return false
    }

    // ------------------------------------------------------------- helpers

    /** The low byte of [n] is the number, with its sign. */
    fun point(n: Int): Spot = frame.point(n.toByte().toInt()).also { asked += it }

    fun spot(n: Int): Spot = frame.spot(n.toByte().toInt()).also { asked += it }

    fun ask(colour: Int): Int = pass.colours.ask(colour)

    /** How far a thing counts for the order. The top bit is set when only depth counts. */
    fun distance(x: Int, y: Int, z: Int): Int {
        var down = 3 - s16(frame.coarse)
        if (down <= 0) {
            down += 0x18
            if (z >= 0) return right(z, down and 63) or Int.MIN_VALUE
        }
        val near = ((size(x) + size(y)) ushr 3) + z
        return if (near < 0) 1 else maxOf(right(near, down), 1)
    }

    fun distance(camera: IntArray): Int = distance(camera[0], camera[1], camera[2])

    fun put(camera: IntArray, size: Int, item: Item?) = put(distance(camera), size, item)

    fun put(key: Int, size: Int, item: Item?) {
        item?.source = source()
        list.put(key, size, item)
    }

    /** What it was made from, for a list that wants to know. */
    inline fun <T : Item> T.of(form: () -> Form): T {
        if (list.hasForms) this.form = form()
        return this
    }

    fun places(vararg spots: Spot) = LongArray(3 * spots.size).also { for (i in spots.indices) spots[i].copyExact(it, 3 * i) }

    private fun source(): Source {
        val points = IntArray(3 * asked.size)
        for (i in asked.indices) asked[i].camera.copyInto(points, 3 * i)
        return Source(frame.shape.table, frame.shape.number, step, points)
    }

    /** A word that holds a number of 15 bits, a word of the object or a variable. */
    fun wide(w: Int): Int = when {
        w and 0x80 == 0 -> w shl 9 or (w shr 7) and 0xFFFF
        w and 0x40 == 0 -> frame.record.u16(0x72 + (w shl 1 and 0xFE7F))
        else -> frame.values[w and 7] and 0xFFFF
    }

    /** A length in the model's units, [less] shifts smaller. */
    fun scaled(v: Int, less: Int): Int {
        val n = s16(frame.fine) - less
        return if (n > 0) left(v, n and 63) else right(v, -n)
    }

    /** The light of a normal, or [UNSEEN] when it looks away. */
    fun light(n: Int): Int = frame.lit(n).let { if (it and 0x8000 != 0) UNSEEN else it }

    // -------------------------------------------------------------- values

    /** 0b: whether to skip what is meant for a nearer view, or a side turned away. */
    private fun nearer(w: IntArray): Boolean {
        if (w[1] and 0x8000 != 0) return light(w[1] and 0xFF) == UNSEEN
        val z = frame.place[2]
        var limit = w[1]
        repeat(maxOf(s16(pass.detail[w[1] and 1] + frame.fine), 0)) {
            if (limit shl 1 shr 1 != limit) return false
            limit = limit shl 1
        }
        return z >= 0 && limit < z
    }

    private fun tested(w: IntArray): Boolean {
        val value = frame.value(w[1])
        val bit = w[1] shr 8
        return value != 0 && (bit == 0 || value and (1 shl bit - 1) != 0)
    }

    private fun compute(w: IntArray) {
        val a = frame.value(w[1])
        val b = frame.value(w[1] shr 8)
        frame.values[w[0] shr 8 and 7] = s16(when (w[0] shr 4 and 15) {
            0 -> a + b
            1 -> a - b
            2, 8 -> a * b
            3 -> if (b != 0) a / b else a
            4 -> a shr b
            5 -> a shl b
            6 -> maxOf(a, b)
            7 -> if (b > a) a else b - 1
            9 -> s16(a) shr b
            10 -> frame.record.u16(0x72 + 2 * (a + b))
            11 -> if (b <= a) a else 0
            12 -> if (b >= a) a else 0
            13 -> s16(a) * numbers.sin(b) shr 15
            14 -> s16(a) * numbers.cos(b) shr 15
            else -> a and b
        })
    }

    // --------------------------------------------------------------- order

    /** 06: what follows is drawn in this order, as one thing. */
    private fun depth(w: IntArray) {
        val what = w[0] shr 5
        list.close()
        if (what == 0) {
            list.top += 2
            return
        }
        list.open(when {
            what == 0x7FE -> -1
            what > 0x7FE -> distance(frame.place)
            what == 0x7FD -> distance(0, 0, left(s16(w[1]), frame.fine and 63))
            else -> {
                val p = spot(what)
                val (x, y, z) = p.camera
                var key = distance(x, y, z)
                if (what and 0x700 == 0x700) key = distance(x, y, z + left(s16(w[1]), frame.fine and 63))
                else if (what and 0x100 != 0) for (i in 1..<w.size) {
                    val other = distance(spot(w[i]).camera)
                    key = if (what and 0x200 != 0) minOf(key, other) else maxOf(key, other)
                }
                key
            }
        })
    }

    // --------------------------------------------------------------- turns

    /** 1e: other points under the same numbers, or the turn put back. */
    private fun aside(w: IntArray) {
        if (w[0] == 0x801E) return stars()
        if (w[0] and 0x8000 != 0) {
            frame.axes = frame.second
            return
        }
        val more = frame.value(w[0] shr 4)
        frame.pointBase += more
        frame.base += 2 * more
    }

    /** 1c: the second turn from the own axes, then round one of them. */
    private fun turnRound(w: IntArray) {
        if (w[0] and 0x8000 == 0) {
            frame.swapped(w[0] shl 1 and 0xFFFF) { axes, mirrored ->
                frame.second = axes
                frame.secondMirrored = mirrored
            }
            if (w[1] == 0) return
        }
        val angle = wide(w[1])
        turnRound(w[0] shr 4 and 6, numbers.cos(angle), numbers.sin(angle))
    }

    private fun turnRound(axis: Int, cos: Int, sin: Int) {
        val rows = frame.second.copyOf()
        val i = FIRST[axis shr 1]
        val j = SECOND[axis shr 1]
        for (k in 0..2) {
            val p = frame.second[i + k]
            val q = frame.second[j + k]
            rows[i + k] = (p * cos + q * sin shl 1) shr 16
            rows[j + k] = (q * cos - p * sin shl 1) shr 16
        }
        frame.second = rows
    }

    /** 19: the second turn round one axis until the light lies along the next. */
    private fun faceTheLight(w: IntArray) {
        if (w[0] and 0x8000 != 0) {
            frame.second = intArrayOf(0x7FFF, 0, 0, 0, 0x7FFF, 0, 0, 0, 0x7FFF)
            return
        }
        val axis = w[0] shr 4 and 6
        if (axis == 6) throw Damaged("step 19 round axis 3")
        val a = frame.light[((axis shr 1) + 1) % 3]
        val b = frame.light[((axis shr 1) + 2) % 3]
        val n = s16(numbers.squareRoot(a * a + b * b) * 0x8101 ushr 16)
        if (n == 0) turnRound(axis, numbers.cos(a and 0xFFFF), numbers.sin(b and 0xFFFF)) else turnRound(axis, share(a shl 14, n), share(b shl 14, n))
    }

    /** 1a: a colour for what follows: the object's own, or the light of normal 0. */
    private fun tint(w: IntArray) {
        var colour = w[0] shr 4 and 0xFFE
        val choice = w[1] shr 8
        if (choice != 0) {
            val n = frame.value(choice) and 7
            if (n != 0) colour = w[1 + n]
        }
        colour = deep(colour)
        if (colour ushr 16 != 0) colour = colour or 0x100
        val light = frame.lit(w[1] and 0x7F)
        colour = lit(colour, if (light == UNSEEN) 0x8000 else light, frame.bits)
        if (w[1] and 0x80 != 0) frame.shaded[0] = paints.flat(colour) else frame.bits = colour
    }

    // -------------------------------------------------------- other models

    /** 0e and 1b: a model in this one, [more] shifts larger. The points it may use are named from word [after] on. */
    private fun model(w: IntArray, bits: Int, more: Int, after: Int) {
        val held = point(w[1])
        list.inner = true
        val table = if (frame.shape.table == ModelTable.INTRO) ModelTable.INTRO else ModelTable.GAME
        val number = w[0] shr 4 and 0xFFE
        if (!pass.shapes.has(table, number)) throw Damaged("model ${number.toString(16)}")
        val shape = pass.shapes[table, number]
        val fine = s16(more + shape.head.fine + shape.head.coarse - frame.coarse)
        if (!frame.inside(held.camera, shape.head.view, fine)) return
        val outer = arrayListOf(held)
        if (w[1] and 0x8000 != 0) {
            val one = w[after]
            val two = w[after + 1]
            outer += point(two)
            for (n in intArrayOf(one, one shr 8, two shr 8)) {
                if (n and 0xFF == 0x7F) break
                outer += point(n)
            }
        }
        val inner = frame.within(shape, held.camera, fine, w[1], pass.left())
        inner.outer = outer
        inner.bits = bits
        Program3D(pass, inner, stack - FRAME - SCRATCH - 12 - shape.head.pairs - shape.head.marks).run(shape.programs[0])
    }

    /** 0a: letters are models of an alphabet, one after another. */
    private fun text(w: IntArray) {
        val light = light(w[1] and 0xFF)
        if (light == UNSEEN) return
        val colour = paints.flat(lit(deep(w[0] shr 4), light, frame.bits))
        val style = w[1] shr 8
        val held = spot(w[2])
        val number = style shr 4 shl 1
        if (!pass.shapes.has(ModelTable.SMALL, number)) throw Damaged("alphabet $number")
        val shape = pass.shapes[ModelTable.SMALL, number]
        val g = frame.within(shape, held.camera, style and 15, w[2], pass.left(), looks = false)
        g.bits = colour
        g.shaded[0] = 0
        g.shaded[1] = 0
        g.shaded[2] = light
        g.shaded[3] = light
        if (s16(g.mirrored) < 0) g.axes = IntArray(9) { if (it < 3) s16(-g.axes[it]) else g.axes[it] }
        val values = Values(d = Argument(0, frame.record.untilZero(NAME)), today = pass.day, opening = frame.shape.table == ModelTable.INTRO)
        val room = stack - FRAME - TEXT_ROOM - 10 - shape.head.pairs
        var start = g.place
        fun next() { g.mark = g.mark + 1 and 0xFF }
        for (byte in pass.texts.expand(w[3], values)) {
            val code = byte.toInt() and 0xFF
            if (code == 0) break
            if (code < 32) {
                g.place = start
                next()
                start = g.spot(shape.headWord(0x1E).toByte().toInt()).camera.copyOf()
                g.place = start
                next()
                continue
            }
            val program = shape.programs.getOrNull(code - 32) ?: throw Damaged("letter $code")
            val last = if (g.inside()) {
                Program3D(pass, g, room).run(program).also { if (list.stopped) return }
            } else shape.headWord(shape.headWord(0x22 + 2 * (code - 32)) - 2)
            if (last != 0) {
                g.place = g.spot((last shr 6).toByte().toInt()).camera.copyOf()
                next()
            }
        }
    }

    // --------------------------------------------------------------- words

    /** 12: a text of the screen's own letters beside a point. */
    fun label(n: Int, number: Int) {
        val p = point(n)
        val x = p.x + 2
        val y = p.y - 4
        if (y !in 0..0x9F || s16(x) > 0x13B) return
        val values = Values(c = frame.record.u16(0x76), starY = frame.record.u16(0x78), starN = frame.values[4] and 0xFFFF, today = pass.day,
            opening = frame.shape.table == ModelTable.INTRO)
        put(p.camera, 0xE, Item.Label(pass.texts.expand(number, values), x, y))
    }

    /** main:924a: the stars of a system on the map, each with its size and name. */
    private fun stars() {
        val f = frame
        val count = f.record.u16(0x7A) - 1 and 0xFFFF
        f.values[1] = f.record.s16(0x74)
        for (i in 0..<if (count == 0) 0x10000 else count) {
            val kind = f.record.u8(0x7D + 2 * i) and 0x7F
            f.values[2] = kind
            f.values[3] = s16(count - i)
            f.values[4] = i
            f.pointBase++
            f.base += 2
            asked.clear()
            if (f.values[1] and 0x20 != 0) line(paints.flat(lit(deep(kit.main.u16(0x2910 + kind) shr 4), f.shades[3], f.bits)), point(1), point(0))
            val size = kit.main.u16(0x2948 + kind)
            ball(kit.main.u16(0x292C + kind) shr 4, size shr 8 or (size shl 8) and 0xFFFF, 0)
            val limit = kit.main.i32(0x2964 + 2 * kind)
            val z = point(0).depth
            // ORIGINAL BUG: the lower halves are compared with a sign.
            if (z shr 16 < limit shr 16 || z shr 16 == limit shr 16 && s16(z) <= s16(limit)) label(0, STAR)
        }
    }

    private companion object {
        /** What the original wants to be free between its list and its stack before each step. */
        const val ROOM = 0x5D68
        const val FRAME = 0xE0
        const val SCRATCH = 0xC0
        const val TEXT_ROOM = 0x108
        const val NAME = 0xF6
        const val STAR = 0x8400
        val FIRST = intArrayOf(3, 6, 0, 3)
        val SECOND = intArrayOf(6, 0, 3, 0)
    }
}
