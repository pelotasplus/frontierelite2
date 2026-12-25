package dev.pelotasplus.frontier.rules.flight

import dev.pelotasplus.frontier.draw.model.right
import dev.pelotasplus.frontier.draw.model.share
import dev.pelotasplus.frontier.draw.model.size
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.draw.view.unit
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*

/** The push that is wanted, along a ship's axes, and the power of two of the distance that is left. */
class Course(val push: IntArray, val exponent: Int)

/** Where to push and where to turn to get somewhere. */
class Courses(private val state: State, private val laws: Laws, private val ray: Ray) {
    private val numbers = state.numbers

    // ------------------------------------------------------------- the push

    /** code2:0eaa, slot 0180: straight to a point near another thing; [limit] is how soon it brakes. */
    fun approach(ship: SpaceObject, other: SpaceObject, limit: Int): Course {
        val (speed, shift) = short(laws.relativeSpeed(ship, other))
        val (vector, exponent) = aimAt(ship, other)
        ship.way = vector
        ship.wayExponent = exponent
        return pushFor(ship, other, limit, speed, shift, vector, exponent)
    }

    /** code2:2148, slot 0184: the same, but around what lies in the way. */
    fun flyTo(ship: SpaceObject, other: SpaceObject, limit: Int): Course {
        val (speed, shift) = short(laws.relativeSpeed(ship, other))
        val (vector, exponent) = aimAt(ship, other)
        ship.way = vector
        ship.wayExponent = exponent
        val pace = state.time.paceShift
        val left = ship.lookAheadIn - (pace + 1 and 0xFF)
        ship.lookAheadIn = left
        if (left < 0) {
            ship.lookAheadIn = pace + 1 shl 4
            lookAhead(ship, numbers.unit(vector), maxOf(pace + 0x0B, 0x0F))
        }
        return pushFor(ship, other, limit, speed, shift, ship.way, ship.wayExponent)
    }

    /** code2:0bf7: the way to a point near another thing. */
    private fun aimAt(ship: SpaceObject, other: SpaceObject): Pair<IntArray, Int> {
        val (vector, exponent) = laws.short(laws.between(ship, other, isAimed = true))
        return (if (ship.turns && !other.turns) state.things[ship.space].inward(vector) else vector) to exponent
    }

    /**
     * Three speeds as 14 bits, and the power of two. ORIGINAL BUG: when all their bits together are 2100h to 3fffh, the numbers
     * taken are those bits, the size of the last, and 0.
     */
    private fun short(speed: IntArray): Pair<IntArray, Int> {
        var bits = size(speed[0]) or size(speed[1]) or size(speed[2])
        var shift = 0
        if (bits ushr 14 != 0) {
            while (bits ushr 14 != 0) {
                bits = bits ushr 1
                shift++
            }
            return IntArray(3) { s16(speed[it] shr shift) } to shift
        }
        if (bits >= 0x2100) return intArrayOf(bits, size(speed[2]), 0) to 0
        if (bits == 0) return IntArray(3) to 0
        do {
            bits = bits shl 1
            shift++
        } while (bits < 0x2000)
        return IntArray(3) { s16(speed[it] shl shift) } to -shift
    }

    /** What lies in the way within some seconds of flight; then the aim goes along its surface. */
    private fun lookAhead(ship: SpaceObject, direction: IntArray, up: Int) {
        val fastest = ship.speed.maxOf { size(it).toUInt() } shr 1
        val reach = fastest.toULong() shl minOf(up, 63)
        val hit = ray.cast(ship, direction, reach, ship.number, Ray.SIDE or Ray.NORMAL or if (reach shr 32 != 0uL) Ray.ROUND else 0) ?: return
        val aim = ship.way
        if (hit.distance.toLong() - (numbers.length(aim[0], aim[1], aim[2]).toLong() shl minOf(ship.wayExponent and 0xFFFF, 63)) >= 0) return
        val side = state.world.ownSide
        ship.way = IntArray(3) { (side[it] shr 1) + (direction[it] shr 2) }
        ship.lookAheadIn = 0
    }

    /** code2:0f94: the push that takes it there and stops it there. */
    private fun pushFor(ship: SpaceObject, other: SpaceObject, limit: Int, speedOf: IntArray, shift: Int, way: IntArray, exponent: Int): Course {
        val snap = state.time.chosenShift
        if (snap != 0) {
            val near = s16(s16(exponent - maxOf(shift, 2) - snap) - (snap shr 2))
            if (near <= 8) {
                ship.lookIn = 0
                other.restsLeft = 0
                if (near < 2 && ship.aim.any { it != 0 }) return arrive(ship, other)
            }
        }
        var speed = speedOf
        var vector = way
        var e = s16(exponent + limit - 8)
        if (e >= 0) {
            val odd = e and 1
            if (odd != 0) vector = IntArray(3) { vector[it] shr 1 }
            e = (e shr 1) + odd
            val size = numbers.squareRoot(numbers.length(vector[0], vector[1], vector[2]) shl 16) shr 1
            if (size != 0) vector = IntArray(3) { share(vector[it] shl 14, size) }
        }
        e = s16(e - 2)
        val more = s16(shift - e)
        if (more < 0) speed = IntArray(3) { lower(speed[it], -more) } else {
            vector = IntArray(3) { lower(vector[it], more) }
            e = s16(e + more)
        }
        val total = IntArray(3) { s16(vector[it] + speed[it]) }
        e = minOf(e, 0x0C)
        ship.speedWanted = IntArray(3) { total[it] shl maxOf(e, 0) }
        val out = ship.inward(total)
        e = minOf(s16(e + 2), 2)
        return Course(IntArray(3) { if (e > 0) out[it] shl e else right(out[it], -e) }, exponent)
    }

    /** The shifts of the processor count to 31 only. */
    private fun lower(v: Int, by: Int) = s16(v) shr (by and 31)

    /** code2:1184: so near that it is put there. */
    private fun arrive(ship: SpaceObject, other: SpaceObject): Course {
        laws.changeParent(ship)
        if (other.traits and Trait.ON_THE_GROUND != 0) {
            ship.space = other.space
            ship.turning = other.turning
        } else if (other.traits and Trait.STATION != 0) {
            ship.space = other.number
            ship.turning = 0
        }
        ship.speed = sum(ship.speed, laws.relativeSpeed(ship, other))
        ship.putPlaces(0x2C, ship.place + laws.between(ship, other, isAimed = true))
        ship.placedAt = 0
        other.rests = 0
        other.restsLeft = 0
        ship.speedWanted = IntArray(3)
        ship.fine = IntArray(3)
        ship.push = IntArray(3)
        return Course(IntArray(3), 0)
    }

    // ------------------------------------------------------------- the turn

    /** How far to the right and up its nose, or its tail, has to go. What the way has of the nose's direction. */
    private fun turnBy(ship: SpaceObject, sign: Int): Int {
        val way = ship.way
        val parts = IntArray(3) { dot(way, ship.column(it)) }
        ship.turnWanted = intArrayOf(-sign * (parts[UP] shl 1 shr 16), 0, sign * (parts[RIGHT] shl 1 shr 16))
        return parts[AHEAD]
    }

    /**
     * code2:0836, slot 01ac. ORIGINAL BUG: with the aim behind, the sides are chosen by two bytes at a fixed place, 0dh and 11h
     * of thing 1, instead of the ship's own.
     */
    fun turnTowards(ship: SpaceObject) {
        if (turnBy(ship, 1) >= 0) return
        fun side(at: Int) = if (state.things[1].u8(at) and 0x80 != 0) -0x4000 else 0x4000
        ship.put16(0xE4, side(0x0D))
        ship.put16(0xE8, side(0x11))
    }

    /** code2:08ec, slot 01b0: the same with the tail. */
    fun turnAway(ship: SpaceObject) {
        if (turnBy(ship, -1) >= 0) for (at in intArrayOf(0xE4, 0xE8)) ship.put16(at, ship.s16(at) shr 8 xor 0x3FFF)
    }

    /** code2:211a, slot 0194: rolls until up is away from the ground. */
    fun rollLevel(ship: SpaceObject) = ship.put16(0xE6, -(dot(ship.column(RIGHT), laws.upwards) shr 18))

    /** code2:099a, slot 019c: rolls as the other lies, and with [isWhole] turns that way too. */
    fun levelWith(ship: SpaceObject, other: SpaceObject, isWhole: Boolean) {
        if (ship.space == other.number && ship.turns) {
            ship.put16(0xE6, -(ship.s16(6) shr 1))
            if (!isWhole) return
            ship.put16(0xE4, ship.s16(0x0E) shr 1)
            ship.put16(0xE8, ship.s16(4) shr 1)
        } else if (ship.space == other.number || ship.space == other.space) {
            fun part(own: Int, theirs: Int) = dot(ship.column(own), other.column(theirs)) shr 16
            ship.put16(0xE6, -part(RIGHT, UP))
            if (!isWhole) return
            ship.put16(0xE4, part(UP, AHEAD))
            ship.put16(0xE8, part(AHEAD, RIGHT))
        }
    }
}
