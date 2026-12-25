package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.model.right
import dev.pelotasplus.frontier.draw.model.share
import dev.pelotasplus.frontier.draw.model.size
import dev.pelotasplus.frontier.draw.paint.NONE
import dev.pelotasplus.frontier.draw.paint.idiv
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers

/**
 * What a ray met: how far, the thing's slot, and the distance once more as [short] shifted by [exponent]. [mark] is the part of
 * the thing, [before] what the ray went through last. [place] and [normal] are along the axes of the space the ray began in,
 * [outerPlace] and [outerNormal] along those of the stars; each only when it was asked for.
 */
class Hit(
    val distance: ULong, val slot: Int, val short: Int, val exponent: Int, val mark: Int, val before: Int,
    val place: LongArray?, val outerPlace: LongArray?, val normal: IntArray?, val outerNormal: IntArray?,
)

/** code2:52f4, slot 0130: the nearest thing in the way. */
class Ray(private val world: World, private val numbers: Numbers, private val shapes: Shapes) {
    private lateinit var ship: SpaceObject
    private lateinit var around: SpaceObject
    private var wants = 0
    private var low = 0u
    private var high = 0u
    private lateinit var start: LongArray
    private lateinit var way: IntArray
    private lateinit var outer: Line
    private var inner: Line? = null
    private var found: Found? = null

    private class Line(val place: LongArray, val way: IntArray)

    /** [inside]: along the axes of the thing around the ship. A hull keeps its [normal], a ball where the ray came nearest. */
    private class Found(val slot: Int, val inside: Boolean, val short: Int, val exponent: Int, val mark: Int, val before: Int, val normal: IntArray?, val place: IntArray?, val twice: Int)

    private val reach get() = high.toULong() shl 32 or low.toULong()

    /** From a thing, [from] mm off its place. The thing [leave] is not looked at. [wants] is a sum of the constants below. */
    fun cast(ship: SpaceObject, way: IntArray, reach: ULong, leave: Int, wants: Int, from: IntArray = IntArray(3)): Hit? {
        this.ship = ship
        this.wants = wants
        this.way = way
        around = world.things[ship.parent]
        low = reach.toUInt()
        high = (reach shr 32).toUInt()
        start = LongArray(3) { ship.place[it] + from[it] }
        found = null
        if (ship.turns) {
            inner = Line(start, way)
            outer = Line(outwards(around, start), spread(around.axes, way))
        } else {
            inner = null
            outer = Line(start, way)
        }
        for (thing in world.things.reversed()) {
            if (thing.flag and 4 == 0 || thing.slot == leave || thing.u8(0x61) != 0) continue
            val line = from(thing) ?: continue
            val inside = line === inner || thing.parent == ship.parent && thing.turns
            if (thing.u8(0x118) and 0x80 != 0 && wants and ROUND == 0) hull(thing, line, inside) else ball(thing, line, inside)
        }
        return found?.let(::told)
    }

    /** The ray from the thing's middle; along the axes of the thing around the ship when it turns with that. */
    private fun from(thing: SpaceObject): Line? {
        fun own() = if (thing.turns) outwards(thing, thing.place) else thing.place
        val (place, way) = outer.place to outer.way
        if (thing.parent == ship.parent) {
            if (!thing.turns) return Line(place - thing.place, way)
            val line = inner ?: Line(inwards(around, place), turn(way, around.axes)).also { inner = it }
            return Line(line.place - thing.place, line.way)
        }
        if (thing.parent == around.parent) {
            if (thing.slot == ship.parent) return if (ship.turns) inner else outer
            return Line(place + around.place - own(), way)
        }
        val holder = world.things[thing.parent]
        return when {
            holder.parent == ship.parent -> if (thing.parent == ship.u8(0x5D)) Line(LongArray(3) - own(), way) else Line(place - holder.place - own(), way)
            thing.slot == around.parent -> Line(place + around.place, way)
            holder.parent == ship.u8(0x5D) -> Line(LongArray(3) - holder.place - own(), way)
            else -> null
        }
    }

    /** code2:60ac. ORIGINAL BUG: only the low 32 bits of the distance are looked at and kept. */
    private fun hull(thing: SpaceObject, line: Line, inside: Boolean) {
        if (!shapes.has(ModelTable.GAME, thing.model)) return
        val shape = shapes[ModelTable.GAME, thing.model]
        // A short head has no hull: the original reads on past it, here the thing is not hit.
        if (shape.head.hull == null) return
        val radius = thing.i32(0x10A)
        val limit = (radius.toUInt() + low).toULong()
        val sizes = LongArray(3) { line.place[it].let { v -> if (v < 0) v.inv() else v } }
        if (sizes.any { it.toULong() >= limit }) return
        val bits = (sizes[0] or sizes[1] or sizes[2]).toInt() shl 1
        var shift = 0
        while ((bits ushr shift).toUInt() shr 1 >= 0x4000u) shift++
        val point = IntArray(3) { s16(line.place[it].toInt() shr shift) }
        val near = raised(radius, 0x0F - shift and 0x3F)
        if (near != null) {
            val (x, y, z) = point
            val (a, b, c) = line.way
            if (maxOf(size(y * c - z * b).toUInt(), size(y * a - x * b).toUInt(), size(x * c - z * a).toUInt()) >= near.toUInt()) return
        }
        val short: Int
        val exponent: Int
        val normal: IntArray
        val mark: Int
        val before: Int
        val far: Int
        if (wants and ROUGH != 0) {
            short = numbers.length(point[0], point[1], point[2])
            exponent = shift
            far = raised(s16(short), shift) ?: return
            normal = line.way
            mark = 0x1D
            before = 0x1D
        } else {
            val hull = Hull(shape)
            val more = shift + 7 - hull.exponent
            exponent = if (more < 0) shift - more else shift
            var at = if (more < 0) IntArray(3) { point[it] shr minOf(-more, 16) } else point
            var way = line.way
            if (!(inside && thing.u8(0x5D) == ship.parent)) {
                val axes = if (inside || !thing.turns) thing.axes else world.turned(thing)
                at = turn(at, axes)
                way = turn(way, axes)
            }
            val met = Stretches().also { through(thing, hull, at, way, exponent, it) }.first()
            short = met.first.at
            normal = met.first.normal
            mark = met.first.mark
            before = met.second
            far = if (s16(short) < 0) -1 else raised(short, exponent) ?: -1
        }
        if (far.toUInt() >= low) return
        low = far.toUInt()
        found = Found(thing.slot, inside, short, exponent, mark, before, normal, null, 0)
    }

    /** code2:6c68. */
    private fun ball(thing: SpaceObject, line: Line, inside: Boolean) {
        val radius = thing.i32(0x10A).toUInt().toLong() or (thing.u16(0x10E).toLong() shl 32)
        if (radius < 0x3E8) return
        val limit = radius.toULong() + reach
        val sizes = LongArray(3) { line.place[it].let { v -> if (v < 0) v.inv() else v } }
        if (sizes.any { it.toULong() >= limit }) return
        val all = radius or sizes[0] or sizes[1] or sizes[2]
        val high = (radius shr 32 or (sizes[0] shr 32 and 0xFFFF) or (sizes[1] shr 32 and 0xFFFF) or (sizes[2] shr 32 and 0xFFFF)).toInt()
        val bits = all.toInt()
        // How far everything goes down, or up when below 0, until it has 30 bits.
        val exponent = when {
            high != 0 -> maxOf(32 - (high shl 2 and 0xFFFF).countLeadingZeroBits(), 1)
            bits <= 0 -> 2
            bits ushr 30 != 0 -> 1
            else -> 2 - bits.countLeadingZeroBits()
        }
        fun scaled(v: Long) = (if (exponent > 0) v shr exponent else v shl -exponent).toInt()
        val place = IntArray(3) { scaled(line.place[it]) }
        val size = scaled(radius)
        var along = 0
        for (k in 0..2) {
            val big = size(place[k])
            val part = size(line.way[k])
            val step = (big ushr 16) * part + ((big and 0xFFFF) * part ushr 16)
            along += if (place[k] < 0 != line.way[k] < 0) -step else step
        }
        if (along >= 0) return
        along = -along
        val left = half(size) - half(place[0]) - half(place[1])
        val last = half(place[2])
        var far = 0uL
        var twice = 0
        if (left <= last) {
            val under = (left - last shr 1) + (half(along) shl 1)
            if (under <= 0) return
            val t = along - root(under)
            if (t >= 0) {
                twice = t shl 1
                far = twice.toUInt().toULong().let { if (exponent > 0) it shl exponent else it shr -exponent }
            }
        }
        if (far >= reach) return
        var short = 0
        var e = 0
        if (far != 0uL) {
            var v = (twice shl 1).toUInt()
            e = exponent
            do {
                e++
                v = v shr 1
            } while (v >= 0x4000u)
            e--
            if (e < 0) {
                v = v shr minOf(-e, 31)
                e = 0
            }
            short = v.toInt()
        }
        low = far.toUInt()
        this.high = (far shr 32).toUInt()
        found = Found(thing.slot, inside, short, e, 0x1C, if (far != 0uL) 0x1F else 0x1E, null, place, twice)
    }

    // ------------------------------------------------------------ the answer

    /** code2:5ab6: the side that was hit and the place, where the caller wants them. */
    private fun told(hit: Found): Hit {
        var normal: IntArray? = null
        var outerNormal: IntArray? = null
        if (wants and NORMAL != 0 && hit.before != 0x1E) {
            val thing = world.things[hit.slot]
            var inside = hit.inside
            val side = if (hit.place != null) {
                val way = if (inside) way else outer.way
                unit(IntArray(3) { s16((hit.place[it] shr 1) + times(way[it], hit.twice) shr 16) })
            } else if (thing.turns && !inside) spread(thing.s16s(0x46, 9), hit.normal!!)
            else spread(thing.axes, hit.normal!!).also { inside = inside && thing.turns }
            if (inside) {
                normal = side
                if (wants and BACK_SIDE != 0) outerNormal = spread(around.axes, side)
            } else {
                outerNormal = side
                if (wants and SIDE != 0) normal = if (ship.turns) turn(side, around.axes) else side
            }
        }
        val shift = 0x0F - hit.exponent and 0x3F
        fun gone(way: IntArray) = LongArray(3) { right(way[it] * s16(hit.short), shift).toLong() }
        val place = if (wants and PLACE != 0) start + gone(way) else null
        val outerPlace = if (wants and OWN_PLACE != 0) gone(outer.way).let { by -> LongArray(3) { sumByItsSign(outer.place[it], by[it]) } } else null
        return Hit(reach, hit.slot, hit.short, hit.exponent, hit.mark, hit.before, place, outerPlace, normal, outerNormal)
    }

    /** ORIGINAL BUG at code2:5ed3: the step's upper half follows the sign of the sum. */
    private fun sumByItsSign(place: Long, step: Long): Long {
        val low = (place and 0xFFFFFFFF) + (step and 0xFFFFFFFF)
        return (place shr 32) + (low shr 32) + (if (low.toInt() < 0) -1 else 0) shl 32 or (low and 0xFFFFFFFF)
    }

    /** code2:0007: at a length of 4000h. */
    private fun unit(v: IntArray): IntArray {
        val size = numbers.length(v[0], v[1], v[2]) * 0x8101 ushr 16
        return if (size == 0) v else IntArray(3) { share(v[it] shl 14, size) }
    }

    // ----------------------------------------------------------------- hulls

    private fun dot(a: IntArray, b: IntArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    /** code2:66b7: what a ray meets in a hull, part by part. */
    private fun through(thing: SpaceObject, hull: Hull, point: IntArray, way: IntArray, shift: Int, out: Stretches) {
        val data = hull.data
        var at = hull.program
        while (true) {
            val kind = data.u8(at)
            if (kind == 0) return
            at += 2
            var holds = true
            if (kind and 0x20 != 0) {
                val test = data.u8(at + 1)
                holds = (thing.u16(0x72 + 2 * data.u8(at)) shr (test and 0x1F) and 1 != 0) == (test and 0x80 != 0)
                at += 2
            }
            val sides = at
            if (kind and 0xC0 == 0x80) at += 4 else {
                while (data.u8(at) != 0) at++
                at++
            }
            if (!holds) continue
            if (kind and 0xC0 == 0x80) {
                val number = (data.u8(sides) shl 8 or data.u8(sides + 1)) shl 1 and 0xFFFF
                val lies = data.u8(sides + 2)
                val corner = hull.corner(data.u8(sides + 3), shift)
                if (!shapes.has(ModelTable.GAME, number)) continue
                val part = Stretches()
                through(thing, Hull(shapes[ModelTable.GAME, number]), Hull.laid(IntArray(3) { s16(point[it] - corner[it]) }, lies), Hull.laid(way, lies), shift, part)
                joined(part, lies, out)
                continue
            }
            val found = bounds(hull, sides, point, way, shift, kind and 0xC0 == 0x40)
            if (found == null) {
                if (kind and 0xC0 == 0) return
                continue
            }
            val low = when {
                kind and 0xC0 == 0xC0 -> maxOf(found.low, 0)
                kind and 0x40 != 0 -> maxOf(found.low - 2, 0)
                else -> if (found.low >= 0) found.low else 1
            }
            if (low == found.high) continue
            val from = low and 0xFFFF
            val to = found.high and 0xFFFF
            when {
                kind and 0xC0 == 0xC0 -> out.shut(from, to, found.normal, kind)
                kind and 0x40 != 0 -> out.hole(from, to, found.normal, kind)
                else -> out.solid(from, to, found.normal, kind)
            }
        }
    }

    private class Bounds(val low: Int, val high: Int, val normal: IntArray)

    /**
     * code2:6a5c, and 6ad6 for a hole: from where to where the ray is behind all the sides. ORIGINAL BUG: where the ray starts
     * behind them all, the side told is the one the part before it had.
     */
    private fun bounds(hull: Hull, sides: Int, point: IntArray, way: IntArray, shift: Int, insideOut: Boolean): Bounds? {
        var low = -0x8000
        var high = 0x7FFF
        var at = sides
        while (true) {
            val side = hull.data.u8(at++)
            if (side == 0) return Bounds(low, high, world.lastSide)
            val normal = hull.normal(side)
            val corner = hull.cornerOf(side, shift)
            // code2:6b44: how far along the ray the side is, and whether the ray goes out there.
            val away = dot(IntArray(3) { s16(corner[it] - point[it]) }, normal)
            val speed = (dot(way, normal) shl 1) shr 16
            val goesOut = speed >= 0
            var t = if (speed != 0) idiv(away, speed) else NONE
            if (t == NONE) t = if ((away shr 16) xor speed >= 0) 0x7FFF else -0x8000
            if (goesOut != insideOut) {
                if (t < low) return null
                if (t > high) continue
                high = t
                if (insideOut) world.lastSide = normal
                if (t < 0) return null
            } else {
                if (t > high) return null
                if (t < low) continue
                low = t
                if (!insideOut) world.lastSide = normal
            }
        }
    }

    /** code2:69c8: what the ray met in a part, put into the whole. */
    private fun joined(part: Stretches, lies: Int, out: Stretches) {
        var a = part.start
        while (true) {
            val b = a.next ?: return
            when (a.kind) {
                Stretches.HOLE -> if (a.at != b.at) out.hole(a.at, b.at, Hull.raised(b.normal, lies), a.mark)
                Stretches.SOLID, Stretches.SHUT -> {
                    if (a.at != b.at) out.shut(a.at, b.at, Hull.raised(a.normal, lies), a.mark)
                    return
                }
            }
            a = b
        }
    }

    // --------------------------------------------------------------- numbers

    /** Doubled so many times, or null when the sign changes on the way. */
    private fun raised(value: Int, count: Int): Int? {
        var v = value
        repeat(count and 0x3F) {
            if ((v shl 1 < 0) != (v < 0)) return null
            v = v shl 1
        }
        return v
    }

    /** A part of a direction times a number of 32 bits without sign. */
    private fun times(part: Int, size: Int): Int {
        val a = size(part)
        val out = a * (size ushr 16) + (a * (size and 0xFFFF) ushr 16) shl 1
        return if (part < 0) -out else out
    }

    /** Half the square of a number, 32 bits of it. */
    private fun half(value: Int): Int {
        val size = size(value)
        val high = size ushr 16
        return high * high + ((high * (size and 0xFFFF) shl 1) ushr 16)
    }

    /** code2:3959: the square root of a sum of such squares, given twice. */
    private fun root(twice: Int): Int {
        var out = (twice ushr 1) + 0x40000000
        while (true) {
            val part = ((twice.toUInt().toULong() shl 32) / out.toUInt().toULong() shr 1).toInt()
            out = (out + part) ushr 1
            if (part - out >= -0x8000) return out
        }
    }

    companion object {
        /** The nearest place of the thing will do, not of its sides. */
        const val ROUGH = 1
        const val PLACE = 2
        const val OWN_PLACE = 4
        const val NORMAL = 8
        const val SIDE = 0x10
        const val BACK_SIDE = 0x20
        /** Everything is a ball. */
        const val ROUND = 0x40
    }
}
