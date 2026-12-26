package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.modelHead
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.divided

/** Makes the bodies of a system into objects, and moves them. */
class Orbits(private val program: Program, private val numbers: Numbers) {
    private val template = program["el2m00"].copy(0x3B1B, SpaceObject.SIZE)

    /**
     * The objects for the bodies of a [system] on a [date], in their order (el2m00:4275). They take the [free] slots,
     * and where these end the rest is left out. [now] is the date of the game, which a body that does not move gets.
     */
    fun objects(system: StarSystem, date: Moment, free: List<Int> = (114 downTo 1).toList(), now: Moment = date): List<SpaceObject> {
        val bodies = system.bodies
        val out = ArrayList<SpaceObject>()
        for ((i, body) in bodies.withIndex()) {
            val slot = free.getOrNull(i) ?: break
            val above = if (body.parent == 0) null else out[body.parent - 1]
            // Each begins as a copy of its parent and keeps from it what is not written.
            val it = SpaceObject((above?.bytes ?: template).copyOf(), slot, 0)
            takeModel(program, it, body.model)
            it.put8(0x5D, slot)
            val near = above != null && bodies[body.parent - 1].type == 0 && i + 1 - body.parent <= 2
            it.flag = install(it, body, near, now)
            if (above != null) {
                it.put8(0x44, above.slot)
                if (body.type == Body.SETTLEMENT) stand(it, body, above) else orbit(it, body, date)
            }
            (body.name + 0).copyInto(it.bytes, 0xF6)
            out.add(it)
        }
        return out
    }

    /** el2m00:42df to 4517. Returns the object's flag. */
    private fun install(it: SpaceObject, body: Body, near: Boolean, now: Moment): Int {
        it.put32(0x76, body.seed.rotateLeft(16))
        it.put8(0x9E, body.spin)
        it.put8(0xA1, body.bytes[0x3B].toInt())
        it.put16(0xB6, body.temperature)
        it.put16(0xA2, body.lean)
        val mass = numbers.norm(numbers.mul(body.mass, KILOGRAMS))
        it.put16(0x7A, mass.mantissa)
        it.put16(0x7C, mass.exponent)
        var flag = 0x1D
        // How far away it is still seen.
        var reach = mass.exponent
        if (body.type == 0) {
            flag = 0x11
            reach += 16
        }
        if (near) reach -= 10
        it.put16(0x86, body.axis.mantissa)
        it.put16(0x88, body.axis.exponent)
        it.put8(0x5E, 1)
        if (body.type >= 0x40) {
            reach += 4
            flag = 0x1F
            it.put8(0x118, it.u8(0x118) or 0x10)
            var kind = if (body.type == 0x44) 7 else 3
            it.put16(0x9F, 0)
            it.put16(0xAE, 0)
            if (body.type == Body.SETTLEMENT) {
                flag = 0x0F
                it.put8(0x118, it.u8(0x118) or 0x20)
                if (body.model in GROUND_PORTS) {
                    it.put8(0x118, it.u8(0x118) or 0x40)
                    if (body.model !in DOMES) kind = if (body.model == 0x62) 1 else 5
                }
            }
            it.put16(0xA4, kind)
            it.put16(0xB2, 8 * kind + 8)
        }
        it.put16(0xB0, reach)
        date(it, now)
        return flag
    }

    private fun date(it: SpaceObject, date: Moment) {
        it.put32(0x7E, date.fraction)
        it.put32(0x82, date.day)
    }

    /** el2m00:43fd to 4507. */
    private fun orbit(it: SpaceObject, body: Body, date: Moment) {
        date(it, date)
        val part = numbers.div(PER_PERIOD, numbers.norm(body.period))
        val rate = numbers.wholeUnsigned(Num(part.mantissa, part.exponent + 0x40))
        it.put32(0x98, rate)
        val time = (date.day.toLong() shl 32) or date.fraction.toUInt().toLong()
        it.angle = time * rate.toUInt().toLong() * 8 + (body.phase.toLong() shl 48)
        it.put16(0x9C, body.tilt)
        toOrbit(it)
        val turn = if (body.spin == 0) 0 else turned(date.fraction, body.spin - 1)
        // ORIGINAL BUG: stations of the models 54h and 58h have the two angles the wrong way round until their first turn.
        it.put16s(0, if (body.model == 0x56) numbers.spun(turn, body.lean) else numbers.spun(body.lean, turn))
    }

    /** The angle of the spin: the fraction of the day, doubled [times] times. */
    private fun turned(fraction: Int, times: Int) = if (times > 31) 0 else (fraction shl times) ushr 16

    private fun times(p: Int, q: Int) = p * q shr 15

    /** Nine words like those of `Numbers.spun` for a settlement, with up along its place (el2math3:09e9). */
    private fun standing(phase: Int, tilt: Int): IntArray {
        val a = numbers.sin(phase)
        val c = numbers.cos(phase)
        val b = numbers.sin(tilt)
        val d = numbers.cos(tilt)
        return intArrayOf(-times(b, c), times(c, d), -a, d, b, 0, times(a, b), -times(a, d), -c)
    }

    /** A settlement on the ground of [above] (el2m00:4599). */
    private fun stand(it: SpaceObject, body: Body, above: SpaceObject) {
        it.put32(0x98, 0)
        stand(it, low(body.phase - 0x4000), body.tilt, above)
    }

    /** Anything that is built on the ground of [above], with up along its place (el2m00:4599, el2m14:2044). */
    fun stand(it: SpaceObject, phase: Int, tilt: Int, above: SpaceObject) {
        it.put8(0x45, 0xFF)
        val turned = standing(phase, tilt)
        it.put16s(0, turned)
        val head = program.modelHead(above.model)
        val up = scaled(intArrayOf(turned[1], turned[4], turned[7]), head.radius shl 16)
        it.x = shifted(up[0], head.exponent + 6)
        it.y = shifted(up[1], head.exponent + 6)
        it.z = shifted(up[2], head.exponent + 6)
    }

    /** A vector of 16-bit parts stretched to the length [size] (el2math3:1f93). */
    private fun scaled(vector: IntArray, size: Int): IntArray {
        val twice = (vector.sumOf { it * it } shl 1).toUInt()
        var root = (twice shr 1) + 0x40000000u
        while (true) {
            val part = divided(twice, root)
            root = (root + part) shr 1
            if ((part - root).toInt() >= -0x8000) break
        }
        return IntArray(3) { i ->
            val f = divided((if (vector[i] < 0) -vector[i] else vector[i]).toUInt() shl 16, root)
            val high = size.toUInt() shr 16
            val low = size.toUInt() and 0xFFFFu
            val product = (((f shr 16) * high + (((f shr 16) * low + (f and 0xFFFFu) * high) shr 16)) shl 1).toInt()
            if (vector[i] < 0) -product else product
        }
    }

    private fun shifted(value: Int, exponent: Int): Long = (value.toLong() shl 32) shr (0x3E - exponent).coerceIn(0, 63)

    /** A place on a circle of 4,096 straight lines around the middle, and the step to the next of them (el2math3:258f). */
    internal fun around(tilt: Int, angle: Int, axis: Int, exponent: Int): Pair<LongArray, IntArray> {
        val point = angle ushr 16 and 0xFFF0
        val here = numbers.direction(tilt, point)
        val next = numbers.direction(tilt, point + 16)
        val step = IntArray(3) { i -> signed(next[i] - here[i]) }
        val part = low(angle ushr 4) * axis shr 16
        return LongArray(3) { i -> shifted(step[i] * part + here[i] * axis, exponent) } to step
    }

    /** Puts the object on its orbit. */
    private fun toOrbit(it: SpaceObject) {
        val (place, step) = around(it.u16(0x9C), (it.angle shr 32).toInt(), it.s16(0x86), it.s16(0x88))
        it.put16s(0x8A, step)
        it.putPlaces(0x2C, place)
    }

    /** Goes [by] points of 2 to the power 28 along the straight line, without looking where that began (el2math3:26be). */
    private fun creep(it: SpaceObject, by: Int) {
        val part = signed(by * it.u16(0x86) ushr 16)
        val exponent = it.s16(0x88)
        it.x += shifted(it.s16(0x8A) * part, exponent)
        it.y += shifted(it.s16(0x8C) * part, exponent)
        it.z += shifted(it.s16(0x8E) * part, exponent)
    }

    /** An object at a new date (el2m01:00a4). */
    fun move(it: SpaceObject, to: Moment) {
        val oldFraction = it.i32(0x7E)
        val oldDay = it.i32(0x82)
        date(it, to)
        if (it.u8(0x118) and 0x20 != 0) return
        val time = ((to.day - oldDay).toLong() shl 32) + to.fraction.toUInt().toLong() - oldFraction.toUInt().toLong()
        val was = it.angle ushr 36
        it.angle += time * it.rate.toUInt().toLong() * 8
        val now = it.angle ushr 36
        if (was != now) if (was shr 16 == now shr 16 && now > was) creep(it, (now - was).toInt()) else toOrbit(it)
        val spin = it.u8(0x9E)
        if (spin == 0) return
        if (!turns(oldFraction, to.fraction, spin)) return
        val turn = turned(to.fraction, spin - 1)
        val lean = it.u16(0xA2)
        it.put16s(0, if (it.u8(0x118) and 0x10 != 0) numbers.spun(turn, lean) else numbers.spun(lean, turn))
    }

    /** Whether a body with this [spin] turns by a step between two fractions of the day. */
    fun turns(old: Int, new: Int, spin: Int): Boolean =
        // ORIGINAL BUG: the halves of the old date stand the wrong way round, so nearly every step counts as a turn.
        spin != 0 && turned(old.rotateLeft(16), spin - 1) shr 4 != turned(new, spin - 1) shr 4

    private companion object {
        val PER_PERIOD = Num(0x5460, -18)
        val KILOGRAMS = Num(0x4082, -43)
        val DOMES = setOf(0x5A, 0x5C)
        val GROUND_PORTS = 0x5A..0x64
    }
}
