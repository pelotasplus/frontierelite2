package dev.pelotasplus.frontier.draw.sharp

import dev.pelotasplus.frontier.draw.model.Air
import dev.pelotasplus.frontier.draw.model.BallData
import dev.pelotasplus.frontier.draw.model.Globe
import dev.pelotasplus.frontier.draw.model.Limb
import dev.pelotasplus.frontier.draw.model.turn
import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.draw.paint.Bands
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Path
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.s16
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Planets: caps, night and coasts of their own, as fine as the window, within the outline that the original gives them. A coast goes on being halved where the
 * original stops, by the same rule and from the same seeds: its bends are the original's, with new ones between.
 */
internal class Globes(private val pen: Pen, private val numbers: Numbers, art: Art) {
    private val border = Border(pen.sweep)
    private lateinit var globe: Globe
    private var middle = Vec(0.0, 0.0, 1.0)
    private var radius = 1.0
    /** The colour of what is to the left of the view. */
    private var base = 0
    private val bands = Bands()
    private val canvas = Canvas(art, ByteArray(Canvas.WIDTH * Canvas.HEIGHT))
    private var seedA = 0
    private var seedB = 0

    private fun nextSeed() {
        val sum = seedA + seedB
        seedA = sum and 0xFFFF
        seedB = sum + (sum shr 16) and 0xFFFF
    }

    /** [shades] are those of the eight colours by day, and of eight by night when there is one; [path] is what the original draws. */
    fun paint(globe: Globe, path: Path, shades: IntArray) {
        this.globe = globe
        val limb = globe.limb
        middle = Vec(globe.middle[0].toDouble(), globe.middle[1].toDouble(), globe.middle[2].toDouble())
        // Who stands in the ball by rounding stands just over it.
        radius = min(limb.radius.real, middle.long * OUTSIDE)
        base = 0
        seedA = globe.seedA
        seedB = globe.seedB
        pen.sweep.reset()
        outline(Outer(numbers, limb))
        for ((i, one) in globe.ball.borders.withIndex()) when (one) {
            is BallData.Cap -> cap(one, 2 * i)
            is BallData.Land -> if (isDrawn(2 * i)) Coast(one).draw() else repeat(one.points.size) { nextSeed() }
        }
        if (globe.ball.hasNight) night()
        base = base xor slip(path)
        pen.sweep.fill(pen.mesh) { if (it and BALL == 0) -1 else shades[(it xor base and 0xFF shr 2) % shades.size] }
    }

    /**
     * ORIGINAL BUG: when only a part of a ball is in view the original now and then takes land for sea or day for night, on all of it. Which side is which is
     * therefore taken from its own picture: what most places of it have in another colour than ours.
     */
    private fun slip(path: Path): Int {
        if (path.size == 0) return 0
        canvas.pixels.fill(0)
        bands.put(path)
        bands.fill(canvas, NUMBERS)
        val votes = IntArray(NUMBERS.size)
        for (at in STEP / 2..<canvas.pixels.size step STEP) {
            val theirs = canvas.pixels[at].toInt()
            if (theirs == 0) continue
            val bits = pen.sweep.bits(at % Canvas.WIDTH + 0.51, at / Canvas.WIDTH + 0.51)
            if (bits and BALL != 0) votes[(bits xor base and 0xFF shr 2) xor theirs - 1]++
        }
        return votes.indices.maxBy { votes[it] } shl 2
    }

    private fun outline(outer: Outer) {
        for (p in outer.curves) edges(p, BALL)
        val behind = outer.behind ?: return
        val p = outer.curves[0]
        pen.sweep.edge(p[0], p[1], behind.x, behind.y, BALL)
        pen.sweep.edge(behind.x, behind.y, p[6], p[7], BALL)
    }

    private fun edges(p: DoubleArray, change: Int) {
        var x = p[0]
        var y = p[1]
        pen.curve(p) { toX, toY ->
            pen.sweep.edge(x, y, toX, toY, change)
            x = toX
            y = toY
        }
    }

    /** A layer of air: between the outline and the same nearer to the point behind it, or farther. The lowest begins right where the ball ends, so that nothing is seen between them. */
    fun air(form: Air, shade: Int) {
        val outer = Outer(numbers, form.globe.limb)
        val behind = outer.behind ?: return
        fun at(size: Long, rounds: Int): DoubleArray {
            val n = size.toDouble() / Air.HORIZON
            return DoubleArray(8) { i -> (if (i and 1 == 0) behind.x else behind.y).let { it + (outer.curves[0][i] - it) * n - LOST * (if (rounds == 0) 0 else rounds + (i and 1)) } }
        }
        val a = at(form.outer, form.layers)
        val b = at(form.inner, form.layers + 1)
        pen.sweep.reset()
        edges(a, 1)
        edges(b, 1)
        for (i in intArrayOf(0, 6)) pen.sweep.edge(a[i], a[i + 1], b[i], b[i + 1])
        pen.fill(shade)
    }

    // ------------------------------------------------------ caps and night

    private fun axis(given: IntArray) = Vec(given[0] / ONE, given[1] / ONE, given[2] / ONE)

    /** ORIGINAL BUG: a border that runs only through a corner of the view may not be drawn at all. A ball without a picture of the original has all of them. */
    private fun isDrawn(number: Int) = globe.drawn.isEmpty() || number in globe.drawn

    private fun cap(cap: BallData.Cap, number: Int) {
        val limb = globe.limb
        val point = turn(s16(-cap.point[0] shl 8), s16(-cap.point[1] shl 8), s16(-cap.point[2] shl 8), globe.axes)
        val angle = cap.angle shl 6
        val sin = numbers.sin(angle) / ONE
        val cos = numbers.cos(angle) / ONE
        if ((limb.size and 0xFFFF) * LARGER * sin < LEAST) return
        val colour = cap.flags and 0x1C
        // The original goes round a circle in four steps, and at each takes a seed that the next coast would have got.
        repeat(if (cap.flags and 0x40 != 0) 8 else 4) { nextSeed() }
        if (cap.flags and 0x40 != 0) circle(axis(point) * -1.0, LARGER * sin, LARGER * cos, colour, number)
        circle(axis(point), LARGER * sin, LARGER * cos, colour, if (cap.flags and 0x40 != 0) number + 1 else number)
    }

    private fun night() {
        val ball = globe.ball
        val sun = axis(globe.sun)
        circle(sun, 1.0, 0.0, 0x20, -3)
        if (!ball.hasFour) return
        circle(sun, 0x7BEF / ONE, 1 / 4.0, if (ball.hasCaps) 0x20 else 0x30, -2)
        if (ball.hasCaps) circle(sun, 0x7EFE / ONE, 1 / 8.0, 0x30, -1)
    }

    /**
     * A circle as wide as [size], [height] away from the middle against its [axis], both in radii: beyond it is the other colour. ORIGINAL BUG: the caps are
     * on a ball of their own, 1/47 larger; from below that nothing of their edges is seen.
     */
    private fun circle(axis: Vec, size: Double, height: Double, colour: Int, number: Int) {
        if (!isDrawn(number)) return
        val high = height * axis.long
        val whole = hypot(size, high) * radius
        val centre = axis * (-height * radius)
        if (whole >= middle.long * OUTSIDE) {
            if (isBelow(axis, size, height)) base = base xor colour
            return
        }
        val sight = Sight(middle, whole)
        val across = (if (abs(axis.z) < 0.9 * axis.long) Vec(-axis.y, axis.x, 0.0) else Vec(0.0, -axis.z, axis.y)).unit() * (size * radius)
        val up = axis.unit().cross(across)
        fun at(turn: Double) = sight.spot(centre + across * cos(turn) + up * sin(turn))
        fun go(a: Spot3D, from: Double, b: Spot3D, to: Double, left: Int) {
            val half = (to - from) / 2
            val out = size * radius * (1 - cos(half))
            if (left == 0 || isDone(sight, a, b, out, 4 * CURVE / pen.fine / max(half, 1e-3))) return emit(sight, a, b)
            val middle = at(from + half)
            go(a, from, middle, from + half, left - 1)
            go(middle, from + half, b, to, left - 1)
        }
        border.begin(colour)
        val places = List(8) { at(it * PI / 4) }
        border.to(places[0].way)
        for (i in 0..7) go(places[i], i * PI / 4, places[(i + 1) % 8], (i + 1) * PI / 4, 10)
        val n = axis.unit()
        if (border.close { sight.place(it).dot(n) < -high * radius }) base = base xor colour
    }

    /** main:a50a: whether we stand in it, from below the ball it is on. */
    private fun isBelow(axis: Vec, size: Double, height: Double): Boolean {
        val eye = middle * (1 / radius)
        if (size > height) return eye.dot(axis) > height
        val away = eye - axis * height
        return abs(away.x) + abs(away.y) + abs(away.z - 0x200.toDouble() / globe.limb.size) <= size
    }

    // ----------------------------------------------------------- borders

    /**
     * Whether what lies between two places needs no more parts, when it is nowhere farther than [out] beside the straight way: because nobody sees it, or since it
     * is no longer than [short] on the screen. Nor may what is not seen lead across the ball.
     */
    private fun isDone(sight: Sight, a: Spot3D, b: Spot3D, out: Double, short: Double): Boolean {
        val far = middle.long
        if (!a.isNear && !b.isNear) {
            return min(sight.hidden(a.at), sight.hidden(b.at)) > out * far && sight.isBeside(a.way, b.way)
        }
        val centre = middle + (a.at + b.at) * 0.5
        val reach = (a.at - b.at).long / 2 + out
        val isOut = centre.z + reach <= 0 || (abs(centre.x) - centre.z * SIDE) > reach * SIDE_LONG || (abs(centre.y) - centre.z * TOP) > reach * TOP_LONG
        if (a.isNear && b.isNear) {
            if (isOut) return true
            if (centre.z <= reach) return false
            return Lens.WIDE * hypot(a.way.x / a.way.z - b.way.x / b.way.z, a.way.y / a.way.z - b.way.y / b.way.z) <= short
        }
        val (_, over) = sight.horizon(a.at, b.at)
        return (isOut || Lens.WIDE * 2 * reach <= short * centre.long) && sight.isBeside(over, if (a.isNear) b.way else a.way)
    }

    /** From the place that was the last to the next. */
    private fun emit(sight: Sight, a: Spot3D, b: Spot3D) {
        if (a.isNear != b.isNear) {
            val (at, over) = sight.horizon(a.at, b.at)
            border.to(if (a.isNear) at else over)
            border.to(if (a.isNear) over else at)
        }
        border.to(b.way)
    }

    /** main:9da7, ac01 and acde: a coast, halved again and again with random bends. */
    private inner class Coast(private val land: BallData.Land) {
        private val limb = globe.limb
        private val axes = List(3) { Vec(globe.axes[3 * it].toDouble(), globe.axes[3 * it + 1].toDouble(), globe.axes[3 * it + 2].toDouble()) }
        private val sight = Sight(middle, radius)
        private val roughness = if (land.level != 0) 2 * (land.level + limb.shift + 1) and 0xFFFF else 0
        private val short = SHORT / pen.fine
        private val size = (limb.size and 0xFFFF).toDouble()
        private var depth = globe.detail[1] + 0x10
        private lateinit var last: Spot3D
        private val shore = Shore()

        fun draw() {
            border.begin(land.colour)
            val first = spot(turned(land.points[0]))
            last = first
            border.to(first.way)
            shore.add(first.at)
            for (i in 1..<land.points.size) to(spot(turned(land.points[i])))
            to(first)
            if (border.close { shore.isRight(sight.place(it)) != isTurned() }) base = base xor land.colour
        }

        /** Whether it goes round the other way: one ball of the game has three such lands. Every land is smaller than what is around it. */
        private fun isTurned(): Boolean {
            val at = land.points.map { p -> Vec(p[0].toByte().toDouble(), p[1].toByte().toDouble(), p[2].toByte().toDouble()).unit() }
            val a = at[0]
            return (1..<at.size - 1).sumOf { val b = at[it]; val c = at[it + 1]; 2 * atan2(a.dot(b.cross(c)), 1 + a.dot(b) + b.dot(c) + c.dot(a)) } > 0
        }

        private fun turned(p: IntArray) = turn(s16(p[0] shl 8), s16(p[1] shl 8), s16(p[2] shl 8), globe.axes).let { Vec(it[0].toDouble(), it[1].toDouble(), it[2].toDouble()) }
        private fun spot(v: Vec) = sight.spot(v * (radius / v.long))

        private fun to(new: Spot3D) {
            nextSeed()
            val old = last
            if (depth <= DEEPEST || isDone(sight, old, new, out(old, new), short)) {
                emit(sight, old, new)
                last = new
                shore.add(new.at)
                return
            }
            depth -= 2
            val heldA = seedA
            val heldB = seedB
            var between = (old.at + new.at) * (size / radius)
            if (roughness != 0) between += bend()
            to(if (between.long > 0) spot(between) else new)
            to(new)
            seedA = heldA
            seedB = heldB
            depth += 2
        }

        private fun given() = s16(roughness - depth) and 0xFFFF shr 1

        /** How far beside the straight way the coast can go. */
        private fun out(a: Spot3D, b: Spot3D): Double {
            val half = (a.at - b.at).long / 2
            val round = half * half / radius
            if (roughness == 0) return round
            // The next bend is at most so large, and each after it half of the one before.
            depth -= 2
            val shift = given() and 31
            depth += 2
            val inner = max((a.at + b.at).long / radius * size, 1.0)
            return round + min(2 * 1.8 * ONE / 2.0.pow(shift) / inner, 1.0) * radius
        }

        private fun bend(): Vec {
            val shift = given() + (seedA shr 15) and 31
            var bits = seedB
            nextSeed()
            var out = Vec(0.0, 0.0, 0.0)
            for (axis in axes) {
                bits = bits shl 1
                if (bits and 0x8000 == 0) continue
                bits = bits shl 1
                out += axis * ((if (bits and 0x8000 != 0) -1 else 1) / 2.0.pow(shift))
            }
            return out
        }
    }

    private companion object {
        /** Over the colours of the borders. */
        const val BALL = 0x100
        const val ONE = 32768.0
        /** The colours of the original's picture, one more than what the borders come to; and how many of its points are one apart that is looked at. */
        val NUMBERS = IntArray(64) { it + 1 }
        const val STEP = 331
        /** Each layer of air is rounded down from the one below it, and the original fills it half a row higher than the ball. */
        const val LOST = 0.5
        const val LARGER = 0x82C0 / ONE
        const val LEAST = 0x64
        const val OUTSIDE = 1 - 1.0 / 16384
        /** A piece of a coast is no longer than so many pixels, and there are at most six halvings more than in the original. */
        const val SHORT = 3.0
        const val DEEPEST = -12
        /** Circles are never farther than so many pixels from their lines. */
        const val CURVE = 0.25
        /** The edges of the view, with some room, as parts of the depth. */
        const val SIDE = 0.7
        const val TOP = 0.4
        val SIDE_LONG = sqrt(1 + SIDE * SIDE)
        val TOP_LONG = sqrt(1 + TOP * TOP)
    }
}
