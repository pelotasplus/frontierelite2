package dev.pelotasplus.frontier.draw.model

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.paint.Form
import dev.pelotasplus.frontier.draw.paint.half
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.FrameLeftovers
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.numbers.Numbers

/** How the camera is turned, the direction the light comes from before it, and eight steps of light. */
class Sight(val axes: IntArray, val light: IntArray, val shades: IntArray)

/**
 * Where a thing stands before the camera is turned, how it lies itself, and its [record]. [turned] is how it lies before the
 * camera, when that is known already. How it lies is only asked for when its model is drawn.
 */
class Stand(val x: Long, val y: Long, val z: Long, val record: Bytes, val turned: IntArray? = null, val axes: () -> IntArray)

/** For tests: told of every point and light that is made. */
interface Watch {
    fun shown(x: Int, y: Int, camera: IntArray) {}
    fun between(x: Int, y: Int, depth: Int) {}
    fun placed(camera: IntArray, turned: IntArray) {}
    fun lit(light: Int) {}
}

/** The program or the model is damaged: nothing more of it is drawn. */
internal class Damaged(what: String) : Exception(what)

internal class Spot {
    var x = 0
    var y = 0
    /** From before the camera, and from the model's middle. */
    val camera = IntArray(3)
    val turned = IntArray(3)
    var mark = 0
    /** Its place in finer parts, where [camera] does not tell it: half way between two others on the screen. */
    var finer: LongArray? = null
    val depth get() = camera[2]

    fun copyExact(to: LongArray, at: Int) {
        val finer = finer
        for (k in 0..2) to[at + k] = if (finer != null) finer[k] else camera[k].toLong() shl Form.FINER
    }

    fun exact() = LongArray(3).also { copyExact(it, 0) }
}

/** What all frames share. */
internal class Kit(program: Program, val numbers: Numbers, val projection: Projection) {
    val main = program["main"]
    val data = program["data"]
    /** Balls by the words of their step, each read once. */
    val balls = HashMap<IntArray, BallData>()
    /** DS:5749: for each order of the axes a mirror flag and the places of the three rows. */
    val orders = List(8) { i -> IntArray(4) { data.u16(0x5749 + 8 * i + 2 * it) } }
}

/** The 224 bytes at BP while one model is drawn: from its own units to the screen, and its light. */
internal class Frame private constructor(private val kit: Kit, val shape: Shape, val record: Bytes, private val dice: Dice, private val watch: Watch?) {
    var shift = 0
    var fine = 0
    var coarse = 0
    lateinit var place: IntArray
    lateinit var sky: IntArray
    lateinit var shades: IntArray
    lateinit var axes: IntArray
    var mirrored = 0
    /** The second turn, which steps 19 and 1c make. */
    var second = IntArray(9)
    var secondMirrored = 0
    /** The colour of the object itself. */
    var bits = 0x111
    val values = IntArray(8)
    /** The eye and the light as the model sees them; no [eye] when nobody looked. */
    var eye: IntArray? = null
    var light = IntArray(3)
    private var scale = 0
    /** The points of the model around this one that it may use, by the numbers -1, -2 and so on. */
    var outer: List<Spot> = emptyList()
    var pointBase = 0
    var base = 0
    var mark = 2
    private var spots = arrayOfNulls<Spot>(256)
    /** The step of light of each normal, [UNSEEN] when it looks away. Word 0 is a light of its own. */
    val shaded = IntArray(256) { UNASKED }
    private var endOne = 0
    private var endOther = 0

    /** How much of it is to be seen. */
    var what = What.MODEL
        private set

    private fun begin(looks: Boolean) {
        shaded[0] = shades[3]
        shaded[1] = shades[4]
        if (looks) look()
        if (eye != null) toPoints()
    }

    /** A vector of the view in the model's own space. */
    private fun across(x: Int, y: Int, z: Int) = IntArray(3) { k -> (x * axes[3 * k] + y * axes[3 * k + 1] + z * axes[3 * k + 2] shl 1) shr 16 }

    /** 3f9b. */
    private fun look() {
        scale = fit(place[0], place[1], place[2])
        val eye = IntArray(3) { s16(right(place[it], scale)) }
        val lift = scale + 7 - fine
        if (lift < 0) {
            scale -= lift
            for (i in 0..2) eye[i] = right(eye[i], -lift)
        }
        this.eye = across(s16(-eye[0]), s16(-eye[1]), s16(-eye[2]))
        light = across(sky[0], sky[1], sky[2])
    }

    /** main:b2b6: the eye in the scale of the points; its x is variable 7. */
    private fun toPoints() {
        val eye = eye ?: return
        val extra = s16(fine - 8 - scale)
        if (extra > 0) {
            scale = s16(scale + extra)
            for (i in 0..2) eye[i] = eye[i] shr extra
        }
        values[7] = eye[0]
    }

    /**
     * main:75fb: the frame of a model or a text that this one holds. Bits 8 to 10 of the [turn] choose the axes, 11 to 13 turn
     * them round, 14 is for one that needs no light.
     */
    fun within(shape: Shape, place: IntArray, fine: Int, turn: Int, left: FrameLeftovers?, looks: Boolean = true): Frame {
        val f = Frame(kit, shape, record, dice, watch)
        f.shift = shift
        f.coarse = coarse
        f.fine = fine
        f.place = place.copyOf()
        f.sky = sky
        f.shades = shades
        f.bits = bits
        f.values[0] = s16(values[0] + 1)
        f.values[1] = values[1]
        f.values[2] = values[2]
        if (left != null) {
            left.values.copyInto(f.values, 3, 0, 4)
            f.second = left.secondAxes
            f.secondMirrored = left.mirrored
            f.eye = left.eye?.copyOf()
            f.scale = left.scale
            left.light?.let { f.light = it }
        }
        if (turn shr 8 and 7 == 6) {
            f.axes = second
            f.mirrored = secondMirrored
        } else swapped(turn) { axes, mirrored ->
            f.axes = axes
            f.mirrored = mirrored
        }
        f.begin(looks && turn and 0x4000 == 0)
        return f
    }

    /** The own axes in another order and other directions. */
    inline fun swapped(turn: Int, take: (axes: IntArray, mirrored: Int) -> Unit) {
        val order = kit.orders[turn shr 8 and 7]
        var mirror = order[0] xor mirrored
        val rows = IntArray(9)
        for (i in 0..2) {
            val at = order[1 + i] shr 1
            val back = turn shr 13 - i and 1 != 0
            if (back) mirror = mirror.inv()
            for (k in 0..2) rows[at + k] = if (back) s16(-axes[3 * i + k]) else axes[3 * i + k]
        }
        take(rows, mirror and 0xFFFF)
    }

    // ---------------------------------------------------------------- seen

    /** main:4186: does a ball of the model's radius touch the view? */
    fun inside(at: IntArray = place, radius: Int = shape.head.view, fine: Int = this.fine): Boolean {
        val size = radius shl fine
        val z = at[2] + size
        return z >= 0 && maxOf(size(at[0]) - size, 0) <= z && maxOf(size(at[1]) - size, 0) <= z
    }

    // -------------------------------------------------------------- points

    private fun slot(n: Int): Spot {
        val key = base + n + 128
        if (key < 0) throw Damaged("point $n")
        if (key >= spots.size) {
            if (key > MOST) throw Damaged("point $n")
            spots = spots.copyOf(maxOf(2 * spots.size, key + 1))
        }
        return spots[key] ?: Spot().also { spots[key] = it }
    }

    private fun place(p: Spot) {
        for (i in 0..2) p.camera[i] = place[i] + p.turned[i]
        p.finer = null
        watch?.placed(p.camera, p.turned)
    }

    fun show(p: Spot) {
        if (p.depth < NEAREST) {
            p.x = BEHIND
            p.y = BEHIND
        } else {
            val projection = kit.projection
            projection.of(p.camera[0], p.camera[1], p.camera[2])
            p.x = s16(projection.x + MIDDLE_X)
            p.y = s16(MIDDLE_Y - projection.y)
        }
        shown(p)
        watch?.shown(p.x, p.y, p.camera)
    }

    private fun shown(p: Spot) { p.mark = p.mark and 0xFF00 or mark }

    /** Slot 02fc: a point with its place on the screen. */
    fun point(n: Int): Spot {
        val p = slot(n)
        if (p.mark and 0xFF == mark) return p
        if (p.mark == 0) return make(n, 1)
        place(p)
        show(p)
        return p
    }

    /** Slot 0304: a point with its place before the camera. */
    fun spot(n: Int): Spot {
        val p = slot(n)
        if (p.mark == 0) return make(n, 0xFFFF)
        place(p)
        return p
    }

    private fun turned(n: Int): IntArray = slot(n).let { if (it.mark != 0) it else make(n, 0xFFFF) }.turned

    /** el2math3:0d31: makes a point and mostly its twin, which lies on the other side of the model. */
    private fun make(n: Int, mark: Int): Spot {
        if (n < 0) return borrow(n)
        val wanted = slot(n)
        val first = slot(n and -2)
        val twin = slot(n or 1)
        val raw = shape.points.getOrNull(pointBase + (n shr 1)) ?: throw Damaged("point $n")
        val kind = raw.kind
        val other = n and 1
        if (kind <= 10 && kind !in 3..4) {
            first.mark = mark
            twin.mark = mark
        }
        when (kind) {
            0, 1, 2, 9, 10 -> {
                val down = 0x17 - fine
                val both = if (kind <= 2) 2 else 1
                for (k in 0..2) {
                    val along = (raw.x * axes[k] shl 8) shr down
                    first.turned[k] = (raw.x * axes[k] + raw.y * axes[3 + k] + raw.z * axes[6 + k] shl 8) shr down
                    twin.turned[k] = first.turned[k] - both * along
                }
            }
            3, 4 -> {
                shown(first)
                shown(twin)
                endOne = raw.y
                endOther = raw.z
                between(first, endOne, endOther)
                // Not always raw.y and raw.z: a point that was made on the way has left its own ends here.
                between(twin, endOne xor 1, endOther xor 1)
                return wanted
            }
            5, 6 -> {
                opposite(first, turned(raw.z))
                opposite(twin, turned(raw.z xor 1))
            }
            7, 8 -> {
                val a = turned(raw.z)
                val mx = dice.jitter(raw.x)
                val my = dice.jitter(raw.x)
                val mz = dice.jitter(raw.x)
                set(first, a[0] + mx, a[1] + my, a[2] + mz)
                val b = turned(raw.z xor 1)
                set(twin, b[0] + mz, b[1] + mx, b[2] + my)
            }
            else -> {
                val y = raw.y xor other
                val z = raw.z xor other
                endOne = y
                endOther = z
                wanted.mark = mark
                when (kind) {
                    11, 12 -> {
                        val a = turned(y)
                        val b = turned(z)
                        for (k in 0..2) wanted.turned[k] = a[k] + b[k] shr 1
                    }
                    13, 14 -> {
                        between(wanted, y, z)
                        val from = slot(z).camera
                        wanted.camera[0] = from[0]
                        wanted.camera[1] = from[1]
                        shown(wanted)
                        return wanted
                    }
                    15, 16 -> {
                        val c = turned(z)
                        val a = turned(y)
                        val b = turned(raw.x xor other)
                        for (k in 0..2) wanted.turned[k] = a[k] - c[k] + b[k]
                    }
                    17, 18 -> {
                        val a = turned(z)
                        val b = turned(y)
                        for (k in 0..2) wanted.turned[k] = a[k] + b[k]
                    }
                    19, 20 -> {
                        val a = point(y).turned
                        val b = point(z).turned
                        part(a, b, value(raw.x) shr 1, wanted.turned)
                    }
                    else -> throw Damaged("a point of kind $kind")
                }
            }
        }
        place(wanted)
        if (wanted.mark and 0x8000 == 0) show(wanted)
        return wanted
    }

    private fun set(p: Spot, x: Int, y: Int, z: Int) {
        p.turned[0] = x
        p.turned[1] = y
        p.turned[2] = z
    }

    private fun opposite(p: Spot, of: IntArray) = set(p, -of[0], -of[1], -of[2])

    /** Half way between two points of the screen. */
    private fun between(p: Spot, a: Int, b: Int) {
        val first = point(a)
        val second = point(b)
        p.x = first.x + second.x shr 1
        p.y = first.y + second.y shr 1
        p.camera[2] = minOf(first.depth, second.depth)
        p.finer = half(first.exact(), second.exact(), NEAREST)
        watch?.between(p.x, p.y, p.depth)
    }

    /** 0c72: a point of the model around this one. */
    private fun borrow(n: Int): Spot {
        val theirs = outer.getOrNull(-1 - n) ?: throw Damaged("a point of the model around this one")
        val p = slot(n)
        p.x = theirs.x
        p.y = theirs.y
        p.mark = theirs.mark
        p.finer = theirs.finer
        for (k in 0..2) {
            p.camera[k] = theirs.camera[k]
            p.turned[k] = p.camera[k] - place[k]
        }
        watch?.shown(p.x, p.y, p.camera)
        return p
    }

    /** el2math3:1515: from [a] towards [b] by [share] / 8000h. */
    private fun part(a: IntArray, b: IntArray, share: Int, out: IntArray) {
        val x = b[0] - a[0]
        val y = b[1] - a[1]
        val z = b[2] - a[2]
        val shift = fit(x, y, z)
        for (k in 0..2) {
            val v = s16(right(if (k == 0) x else if (k == 1) y else z, shift)) * s16(share)
            out[k] = a[k] + if (shift > 15) v shl shift - 15 else v shr 15 - shift
        }
    }

    /** A value of the program: small, large, a word of the object, or a variable. 16 bits without sign. */
    fun value(v: Int): Int = when (v and 0xC0) {
        0 -> v and 0x3F
        0x40 -> v and 0x3F shl 10
        0x80 -> record.u16(0x72 + 2 * (v and 0x3F))
        else -> values[v and 7] and 0xFFFF
    }

    // --------------------------------------------------------------- light

    /** Slot 0308: [UNSEEN] when the normal looks away, else its step of light. */
    fun lit(n: Int): Int {
        if (n !in shaded.indices) throw Damaged("normal $n")
        if (shaded[n] != UNASKED) return shaded[n]
        val eye = eye ?: return UNSEEN
        val normal = shape.normals.getOrNull((n shr 1) - 1) ?: throw Damaged("normal $n")
        val at = shape.points.getOrNull(pointBase + (normal.point shr 1)) ?: throw Damaged("normal $n")
        val side = if (n and 1 != 0) other(normal.x) else normal.x
        val x = if ((n xor normal.point) and 1 != 0) other(at.x) else at.x
        val up = fine - scale
        fun scaled(v: Int) = s16(if (up < 0) v shr minOf(-up and 31, 15) else v shl up)
        // A program that sets variable 7 moves the eye.
        val total = s16(scaled(x) - values[7]) * (side shl 8) + s16(scaled(at.y) - eye[1]) * (normal.y shl 8) + s16(scaled(at.z) - eye[2]) * (normal.z shl 8)
        shaded[n] = if (total >= 0) UNSEEN else {
            val towards = light[0] * (side shl 8) + light[1] * (normal.y shl 8) + light[2] * (normal.z shl 8)
            if (towards >= 0) 0 else shades[towards shr 27 and 7]
        }
        watch?.lit(if (shaded[n] == UNSEEN) 0x8000 else shaded[n])
        return shaded[n]
    }

    /** ORIGINAL BUG: a byte of -128 has no opposite and stays. */
    private fun other(x: Int) = if (x == -128) x else -x

    companion object {
        const val UNSEEN = -1
        const val UNASKED = -2
        private const val MOST = 0x4000

        /** main:3831: a thing in space. */
        fun of(kit: Kit, shape: Shape, stand: Stand, sight: Sight, dice: Dice, left: FrameLeftovers?, watch: Watch?): Frame {
            val f = Frame(kit, shape, stand.record, dice, watch)
            val shift = fit(stand.x, stand.y, stand.z)
            val x = s16((stand.x shr shift).toInt())
            val y = s16((stand.y shr shift).toInt())
            val z = s16((stand.z shr shift).toInt())
            f.shift = s16(shift - stand.record.u16(0x58))
            f.fine = shape.head.fine
            f.coarse = shape.head.coarse
            f.place = IntArray(3) { k -> x * sight.axes[k] + y * sight.axes[k + 3] + z * sight.axes[k + 6] shl 1 }
            val down = 0x10 - f.shift + s16(f.coarse)
            if (down < 0) {
                f.coarse -= down
                f.fine += down
            } else for (k in 0..2) f.place[k] = f.place[k] shr down
            f.sky = sight.light
            f.shades = sight.shades
            f.what = when {
                f.shift >= s16(shape.headWord(0x10)) || !f.inside() -> What.NOTHING
                f.shift >= s16(shape.headWord(0x14)) && f.place[2] >= NEAREST -> What.BALL
                else -> What.MODEL
            }
            f.axes = stand.turned ?: if (f.what == What.MODEL) combine(stand.axes(), sight.axes) else NOT_ASKED
            f.take(left)
            f.begin(looks = true)
            return f
        }

        private val NOT_ASKED = IntArray(9)

        /** main:3e25, the maps' way in: the record begins with the turn and the place as they are before the camera. */
        fun ready(kit: Kit, shape: Shape, record: Bytes, sight: Sight, dice: Dice, left: FrameLeftovers?, watch: Watch?): Frame {
            val f = Frame(kit, shape, record, dice, watch)
            f.fine = shape.head.fine
            f.axes = IntArray(9) { record.s16(2 * it) }
            f.place = IntArray(3) { record.i32(0x14 + 4 * it) }
            f.sky = sight.light
            f.shades = sight.shades
            f.take(left)
            f.begin(looks = true)
            return f
        }
    }

    private fun take(left: FrameLeftovers?) {
        if (left == null) return
        left.values.copyInto(values, 1, 0, 7)
        second = left.secondAxes
        secondMirrored = left.mirrored
    }
}
