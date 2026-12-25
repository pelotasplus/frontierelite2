package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.modelHead
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers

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
            takeModel(it, body.model)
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

    /** What every new object gets from its model (main:0a79). */
    internal fun takeModel(it: SpaceObject, model: Int) {
        val head = program.modelHead(model)
        it.put16(0x5A, model)
        for ((at, size) in listOf(0x10A to head.radius, 0x110 to head.secondRadius)) {
            val value = (size.toLong() shl 48) shr (0x3F - (head.exponent + 7))
            it.put32(at, value.toInt())
            it.put16(at + 4, (value shr 32).toInt())
        }
        for (at in intArrayOf(0x11D, 0x13, 0xF6)) it.put8(at, 0)
        it.put8(0x118, head.flags)
        it.put8(0x5F, 0xFF)
        head.controls?.let { c -> takeControls(it, c) }
    }

    /** For the models that can be flown, and one asteroid (main:0b48). */
    private fun takeControls(it: SpaceObject, c: IntArray) {
        val back = signed(-c[1])
        it.put16s(0x92, intArrayOf(back, c[1], back, c[1], c[0], c[1]))
        it.put8(0xD5, if (back >= 0x1329) 2 else if (back >= 0xAA5) 1 else 0)
        it.put8(0xA7, c[2])
        it.put16(0xB8, c[3] shl 2)
        var value = c[4]
        val kind = c[10]
        if (kind and 0x8000 != 0) {
            it.put8(0xA6, kind)
            value -= program["main"].u16(low(kind shl 1))
        }
        it.put16(0xEA, value)
        it.put32(0xB4, 0)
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
        it.put16s(0, if (body.model == 0x56) spun(turn, body.lean) else spun(body.lean, turn))
    }

    /** The angle of the spin: the fraction of the day, doubled [times] times. */
    private fun turned(fraction: Int, times: Int) = if (times > 31) 0 else (fraction shl times) ushr 16

    private fun times(p: Int, q: Int) = p * q shr 15

    /** Nine words, a turn by [across] after one by [up] (el2math3:0ac9). */
    private fun spun(across: Int, up: Int): IntArray {
        val a = numbers.sin(across)
        val c = numbers.cos(across)
        val b = numbers.sin(up)
        val d = numbers.cos(up)
        return intArrayOf(times(c, d), a, -times(b, c), -times(a, d), c, times(a, b), b, 0, d)
    }

    /** The same for a settlement, with up along its place (el2math3:09e9). */
    private fun standing(phase: Int, tilt: Int): IntArray {
        val a = numbers.sin(phase)
        val c = numbers.cos(phase)
        val b = numbers.sin(tilt)
        val d = numbers.cos(tilt)
        return intArrayOf(-times(b, c), times(c, d), -a, d, b, 0, times(a, b), -times(a, d), -c)
    }

    /** A settlement on the ground of [above] (el2m00:4599). */
    private fun stand(it: SpaceObject, body: Body, above: SpaceObject) {
        it.put8(0x45, 0xFF)
        it.put32(0x98, 0)
        val turned = standing(low(body.phase - 0x4000), body.tilt)
        it.put16s(0, turned)
        val head = program.modelHead(above.model)
        val up = scaled(intArrayOf(turned[1], turned[4], turned[7]), head.radius shl 16)
        it.x = shifted(up[0], head.exponent + 6)
        it.y = shifted(up[1], head.exponent + 6)
        it.z = shifted(up[2], head.exponent + 6)
    }

    /** 31 bits of a division, as the game's own long division gives them (el2math3:20a5). */
    private fun divided(value: UInt, by: UInt): UInt = ((value.toULong() shl 32) / by.toULong()).toUInt() shr 1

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

    /** Puts the object on its orbit: a circle of 4,096 straight lines (el2math3:258f). */
    private fun toOrbit(it: SpaceObject) {
        val angle = (it.angle shr 32).toInt()
        val point = angle ushr 16 and 0xFFF0
        val here = numbers.direction(it.u16(0x9C), point)
        val next = numbers.direction(it.u16(0x9C), point + 16)
        val axis = it.s16(0x86)
        val exponent = it.s16(0x88)
        val step = IntArray(3) { i -> signed(next[i] - here[i]) }
        val part = low(angle ushr 4) * axis shr 16
        it.put16s(0x8A, step)
        it.x = shifted(step[0] * part + here[0] * axis, exponent)
        it.y = shifted(step[1] * part + here[1] * axis, exponent)
        it.z = shifted(step[2] * part + here[2] * axis, exponent)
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
        // ORIGINAL BUG: the halves of the old date stand the wrong way round, so nearly every step counts as a turn.
        val turn = turned(to.fraction, spin - 1)
        if (turned(oldFraction.rotateLeft(16), spin - 1) shr 4 == turn shr 4) return
        val lean = it.u16(0xA2)
        it.put16s(0, if (it.u8(0x118) and 0x10 != 0) spun(turn, lean) else spun(lean, turn))
    }

    private companion object {
        val PER_PERIOD = Num(0x5460, -18)
        val KILOGRAMS = Num(0x4082, -43)
        val DOMES = setOf(0x5A, 0x5C)
        val GROUND_PORTS = 0x5A..0x64
    }
}
