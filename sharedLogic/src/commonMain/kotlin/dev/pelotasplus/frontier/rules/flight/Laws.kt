package dev.pelotasplus.frontier.rules.flight

import dev.pelotasplus.frontier.draw.model.cross
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.model.high
import dev.pelotasplus.frontier.draw.model.right
import dev.pelotasplus.frontier.draw.model.size
import dev.pelotasplus.frontier.draw.view.near
import dev.pelotasplus.frontier.draw.view.partOf
import dev.pelotasplus.frontier.draw.view.place
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.draw.view.minus
import dev.pelotasplus.frontier.draw.view.unit
import dev.pelotasplus.frontier.galaxy.Orbits
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*

/** How everything in space turns and moves. */
class Laws(private val state: State) {
    private val numbers = state.numbers
    private val world = state.world
    private val orbits = Orbits(state.program, numbers)

    /** DS:5713: the way from the middle of the body around a thing, as [gravity] found it last. */
    internal var upwards by state.data.array(0x5713, 3)

    // --------------------------------------------------------------- turning

    /** A turn of one axis goes in steps like these: [angle] is brought about by adding one column to the other, shifted down. */
    private class TurnStep(val angle: Int, val shift: Int, val wear: Int)

    /** code2:0217, slot 01a8: takes up [by] of the turn that is wanted, and turns, each axis [limit] far at most. */
    fun turn(thing: SpaceObject, by: Int, limit: Int, isSteering: Boolean = true) {
        val slower = (if (thing.model >= 0x3A) 1 else 0) + (if (thing.model >= 0x46) 1 else 0)
        if (isSteering) {
            val part = minOf(by.toUInt(), 0x7FFFu).toInt()
            val wanted = thing.turnWanted
            thing.turnLeft = thing.turnLeft.let { left -> IntArray(3) { left[it] + (wanted[it] * part shr 16) } }
        }
        val most = minOf(limit.toUInt() shr slower, 0x7FFFu).toInt()
        turnAxis(thing, 0x86, AHEAD, UP, most)
        turnAxis(thing, 0x88, UP, RIGHT, most)
        turnAxis(thing, 0x8A, RIGHT, AHEAD, most)
    }

    private fun turnAxis(thing: SpaceObject, at: Int, first: Int, second: Int, limit: Int) {
        val angle = thing.s16(at)
        val size = minOf(s16(size(angle)), limit)
        if (size < 0x0F) return
        val step = STEPS.firstOrNull { size >= it.angle } ?: STEPS.last()
        var a = thing.column(first)
        var b = thing.column(second)
        if (step.shift <= 5) {
            fun shorter(v: IntArray) = IntArray(3) { s16(v[it] - (v[it] shr 2 * step.shift + 1)) }
            a = shorter(a)
            b = shorter(b)
        }
        val way = if (angle < 0) -1 else 1
        thing.put16(at, angle - way * step.angle)
        thing.putColumn(second, IntArray(3) { b[it] + way * (a[it] shr step.shift) })
        thing.putColumn(first, IntArray(3) { a[it] - way * (b[it] shr step.shift) })
        val left = thing.wear - step.wear
        thing.wear = left
        if (left < 0) {
            square(thing)
            thing.wear = FRESH
        }
    }

    /** code2:0078: makes the axes square again. */
    internal fun square(thing: SpaceObject) {
        val right = numbers.unit(thing.column(RIGHT))
        val ahead = numbers.unit(thing.column(AHEAD))
        thing.putColumn(AHEAD, ahead)
        val up = numbers.unit(cross(ahead, right))
        thing.putColumn(UP, up)
        thing.putColumn(RIGHT, cross(up, ahead))
    }

    /** code2:0815: a ship leans as its engines push. */
    fun turnByPush(thing: SpaceObject) {
        val (side, up) = thing.push
        thing.put16(0xE8, side shr 3)
        thing.put16(0xE4, -(up shr 2))
    }

    // ------------------------------------------------------------------ push

    /** A step as 15 bits; [shift] is how far the push must still go down, null when the step is short. */
    private class Step(val size: Int, val shift: Int?)

    private fun stepOf(step: Int): Step {
        var size = step ushr 3
        if (size <= 0x7FFF) return Step(size, null)
        var shift = 0x0F
        while (true) {
            size = size shr 1
            if (size <= 0x7FFF) return Step(size, shift)
            shift--
        }
    }

    private fun pushed(thing: SpaceObject, step: Int): IntArray {
        val out = IntArray(3)
        thing.push.forEachIndexed { n, force ->
            if (force != 0) thing.column(n).forEachIndexed { k, v -> out[k] += high(v, step) * force }
        }
        return IntArray(3) { out[it] shl 1 }
    }

    /** code2:1ab1: a change with 16 bits below those of the speed. */
    private fun addFine(thing: SpaceObject, change: IntArray) {
        for (n in 0..2) {
            val whole = (thing.i32(SPEED + 4 * n).toLong() shl 16 or thing.u16(FINE + 2 * n).toLong()) + change[n]
            thing.put16(FINE + 2 * n, whole.toInt())
            thing.put32(SPEED + 4 * n, (whole shr 16).toInt())
        }
    }

    private fun addWhole(thing: SpaceObject, change: IntArray) { thing.speed = sum(thing.speed, change) }

    /** code2:13da, slot 0174: the engines push for a time, but not past the speed that is wanted. */
    fun push(thing: SpaceObject, step: Int) {
        val by = stepOf(step)
        val change = pushed(thing, by.size)
        val wanted = thing.speedWanted
        if (by.shift == null && by.size <= ENOUGH) return addFine(thing, change)
        val before = thing.speed
        for (n in 0..2) {
            val limit = wanted[n]
            var carry = 0
            val part: Int
            if (by.shift == null) {
                val high = change[n] shr 16
                val keeps = if (high < 0) high.toUInt() > limit.toUInt() else high.toUInt() < limit.toUInt()
                val low = thing.u16(FINE + 2 * n) + (change[n] and 0xFFFF)
                thing.put16(FINE + 2 * n, low)
                carry = low shr 16
                part = if (keeps) high else limit
            } else {
                val v = change[n] shr by.shift
                // They are compared without their signs.
                val isNearer = if (limit >= 0) v.toUInt() < limit.toUInt() else v.toUInt() > limit.toUInt()
                part = if (isNearer) v else if (v xor limit < 0) 0 else limit
            }
            val total = thing.i32(SPEED + 4 * n).toLong() + part + carry
            thing.put32(SPEED + 4 * n, total.toInt())
            if (total != total.toInt().toLong()) {
                thing.speed = before
                return
            }
        }
    }

    /** code2:16ac, slot 0178: the same with no speed to reach. */
    fun pushFreely(thing: SpaceObject, step: Int) {
        val by = stepOf(step)
        val change = pushed(thing, by.size)
        if (by.shift == null) addFine(thing, change) else addWhole(thing, IntArray(3) { change[it] shr by.shift })
    }

    /** code2:180a, slot 0190: the pull of the one it is in the space of. */
    fun gravity(thing: SpaceObject, step: Int) {
        if (thing.space == 0) return
        val around = state.things[thing.space]
        val (vector, exponent) = short(thing.place)
        if (around.u16(0x7A) == 0) return
        upwards = vector
        val size = numbers.norm(Num(numbers.length(vector[0], vector[1], vector[2]), exponent))
        val m = size.mantissa
        if (m == 0) return
        val cube = numbers.norm(Num((m * m shr 15) * m shr 15, 2 * size.exponent))
        val pull = numbers.div(Num(around.s16(0x7A), around.s16(0x7C)), cube)
        var time = step
        var up = 0
        if (time < 0) do {
            time = time shr 1
            up++
        } while (time < -0x7FFF) else while (time > 0x7FFF) {
            time = time shr 1
            up++
        }
        val force = s16(-high(pull.mantissa, time))
        val out = s16(pull.exponent + up)
        if (out > 0) addWhole(thing, IntArray(3) { vector[it] * force shr maxOf(0, 0x10 - out) })
        else addFine(thing, IntArray(3) { right(vector[it] * force, -out) })
    }

    // ----------------------------------------------------- where things are

    /** Three long numbers as 14 bits and a sign, and the power of two they are to be taken with. */
    internal fun short(place: LongArray): Pair<IntArray, Int> {
        val shift = fit(place[0], place[1], place[2])
        return IntArray(3) { s16((place[it] shr shift).toInt()) } to shift
    }

    /** From one thing to another, or with [isAimed] to the point beside it: along the axes of the stars, or of what turns around both. */
    internal fun between(thing: SpaceObject, other: SpaceObject, isAimed: Boolean = false): LongArray {
        world.place(thing)
        val place = world.near(other, thing)
        if (isAimed) thing.aim.forEachIndexed { n, v -> place[n] += v.toLong() shl 10 }
        return place
    }

    /** code2:0a65. */
    internal fun distance(thing: SpaceObject, other: SpaceObject) = short(between(thing, other))

    /** Entry 5 of module 1: a sun, a planet, a station or a settlement. */
    private fun moveBody(body: SpaceObject, now: Long) = orbits.move(body, Moment((now shr 32).toInt(), now.toInt()))

    /** The same for one pass. A door in space moves only when the station turns by a step. */
    fun moveBody(slot: Int) {
        val body = state.things[slot]
        val before = body.i32(0x7E)
        moveBody(body, state.now)
        if (body.traits and Trait.ON_THE_GROUND != 0 || body.traits and Trait.STATION != 0 && orbits.turns(before, body.i32(0x7E), body.u8(0x9E))) moveDoor(body)
    }

    /** el2m01:020b: a door opens or shuts in 65535 half units of time. */
    private fun moveDoor(body: SpaceObject) {
        val way = body.u8(0x9F)
        if (way == 0) return
        val by = (world.step ushr 1).toLong()
        if (way and 0x80 != 0) {
            val left = body.door - by
            body.door = maxOf(left, 0).toInt()
            if (left < 0) body.put8(0x9F, 0xFE)
        } else {
            val now = body.door + by
            body.door = minOf(now, 0xFFFF).toInt()
            if (now >= 0xFFFF) body.put8(0x9F, way and 0xFE)
        }
    }

    /** code2:0d75: the speed of a body is how far it goes in the next 82c00h of the clock. */
    private fun speedOf(other: SpaceObject): IntArray {
        if (other.mover != A_BODY) return other.speed
        if (other.traits and Trait.ON_THE_GROUND != 0) return IntArray(3)
        val later = other.copy()
        moveBody(later, other.time + MOMENT)
        val way = later.place - other.place
        return IntArray(3) { way[it].toInt() shr 10 }
    }

    /** code2:0d0c: how fast the other goes away. */
    internal fun relativeSpeed(thing: SpaceObject, other: SpaceObject): IntArray {
        val own = thing.speed
        return if (thing.space != other.number && thing.space == other.space) difference(speedOf(other), own) else IntArray(3) { -own[it] }
    }

    /** code2:1b33: out of the space it is in. */
    private fun leaveSpace(thing: SpaceObject) {
        val around = state.things[thing.space]
        thing.space = around.space
        thing.putPlaces(PLACE, thing.place + around.place)
        thing.speed = sum(thing.speed, speedOf(around))
        state.events(NEW_SPACE, thing)
    }

    /** code2:1bbe. */
    private fun enterSpace(thing: SpaceObject, slot: Int) {
        val around = state.things[slot]
        thing.space = slot
        thing.putPlaces(PLACE, thing.place - around.place)
        thing.speed = difference(thing.speed, speedOf(around))
        state.events(NEW_SPACE, thing)
    }

    /** code2:1c90, slot 01a0: into the space of the body that is nearest by its size. */
    fun changeParent(thing: SpaceObject) {
        if (thing.turns) return
        fun far(other: SpaceObject) = distance(thing, other).second - other.reachExponent
        var least = 0x32
        var best = thing.space
        var outer = 0
        if (thing.space != 0) {
            val around = state.things[thing.space]
            least = s16((far(around) shl 2) + 0x20)
            outer = around.space
            if (outer != 0 && s16(far(state.things[outer]) + 0x28) <= least) return leaveSpace(thing)
        }
        for (n in state.things.indices.reversed()) {
            val other = state.things[n]
            if (other.flag and 0x10 == 0) continue
            if (other.space == thing.space) {
                val size = s16(far(other) shl 4)
                if (size < least) {
                    best = n
                    least = size
                }
            } else if (other.space == outer && s16((far(other) shl 2) + 0x20) < least) return leaveSpace(thing)
        }
        if (best != thing.space) enterSpace(thing, best)
    }

    // ------------------------------------------------------ speed and place

    /** code2:1dd1, slot 017c: what is missing from this speed straight ahead, along the thing's axes. */
    fun missingSpeed(thing: SpaceObject, speed: Int): IntArray {
        val size = size(speed)
        val now = thing.speed
        val ahead = thing.column(AHEAD)
        val missing = IntArray(3) { partOf(ahead[it], size).let { v -> if (speed < 0) -v else v } - now[it] }
        thing.speedWanted = missing
        return stretched(thing, missing)
    }

    /** code2:1eab. */
    private fun stretched(thing: SpaceObject, missing: IntArray): IntArray {
        val shift = fit(missing[0], missing[1], missing[2])
        val out = thing.inward(IntArray(3) { s16(missing[it] shr shift) })
        return IntArray(3) { out[it] shl minOf(shift + 2, 4) }
    }

    /** code2:133a, slot 01a4: the push that the engines can give of what is [wanted]. */
    fun limited(thing: SpaceObject, wanted: IntArray) {
        val limits = thing.pushes
        thing.push = IntArray(3) { n -> wanted[n].let { if (it >= 0) minOf(it, limits[2 * n]) else maxOf(it, limits[2 * n + 1]) } }
    }

    /** el2math3:2a0e, slot 02f0. */
    fun move(thing: SpaceObject, step: Long) = thing.putPlaces(PLACE, thing.place + way(thing.speed, step))

    /** el2math3:2857: a speed for a time of 64 bits; what it has below 48 bits is lost. */
    private fun way(speed: IntArray, step: Long): LongArray {
        var time = (if (step < 0) -step else step).toULong()
        var up = 64 - minOf(time.countLeadingZeroBits(), 32) - 32
        time = time shr up + 7
        while (time > 0x7FFFu) {
            time = time shr 1
            up++
        }
        return LongArray(3) { (speed[it] * time.toLong() shr 2 shl up).let { v -> if (step < 0) -v else v } }
    }

    companion object {
        private const val PLACE = 0x2C
        private const val SPEED = 0x62
        private const val FINE = 0xC0
        private const val ENOUGH = 0x4014
        private const val FRESH = 0x3C
        private const val MOMENT = 0x82C00
        private const val NEW_SPACE = 0x0B
        private val STEPS = listOf(
            TurnStep(0x9FB, 2, 0x12), TurnStep(0x511, 3, 3), TurnStep(0x28B, 4, 3), TurnStep(0x146, 5, 3),
            TurnStep(0xA3, 6, 5), TurnStep(0x52, 7, 2), TurnStep(0x29, 8, 1), TurnStep(0x14, 9, 1),
        )
    }
}
