package dev.pelotasplus.frontier.rules.flight

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.view.half
import dev.pelotasplus.frontier.draw.view.inwards
import dev.pelotasplus.frontier.draw.view.minus
import dev.pelotasplus.frontier.draw.view.outwards
import dev.pelotasplus.frontier.draw.view.place
import dev.pelotasplus.frontier.draw.view.root
import dev.pelotasplus.frontier.draw.view.spread
import dev.pelotasplus.frontier.draw.view.turned
import dev.pelotasplus.frontier.draw.view.unit
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.divided
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import kotlin.math.abs

/** What a thing touches: a sum of the constants of [Contact], the thing, how far away it is (32 bits), and which part of it. */
class Touch(val bits: Int, val other: SpaceObject?, val distance: Int, val point: Int)

/** Slot 0010: a thing is hurt with a force of 16 bits [by] the thing in that slot, or by none, 0. */
fun interface Hurts {
    fun hurt(thing: SpaceObject, force: Int, by: Int)
}

/** code2:241d and 2424: one thing against all that share its space. */
class Contact(private val state: State, private val laws: Laws) {
    private val numbers = state.numbers
    private val world = state.world
    private val sides = Sides(state.shapes)

    /** Who takes the damage; the rules of damage come later than these. */
    var hurts = Hurts { _, _, _ -> }

    /** DS:5723: what was met last. */
    private var last by world.pointer(0x5723)

    /** Slots 0060, with [isHard], and 0064: without it nothing is hurt. */
    fun touching(thing: SpaceObject, isHard: Boolean): Touch = Search(thing, isHard).look()

    private inner class Search(private val ship: SpaceObject, private val isHard: Boolean) {
        private var bits = 0
        private var below = 0
        private var other: SpaceObject? = null
        private var distance = -1

        fun look(): Touch {
            sides.seen = 0
            if (ship.space != 0) aroundIt(state.things[ship.space])
            for (thing in state.things.reversed()) {
                if (thing.flag and 4 == 0 || thing.flag and 0x10 != 0 || thing.slot == ship.number || thing.restsLeft != 0) continue
                if (thing.space != ship.space || thing.model == CARGO && ship.model != CARGO) continue
                against(thing, if (thing.turning == ship.turning) ship.place - thing.place else world.place(ship))
            }
            other?.let { last = it }
            return Touch(bits or below, last, distance, sides.seen and 0x1F)
        }

        /** The one it is in the space of: near it, what flies goes along the axes that turn with it. */
        private fun aroundIt(around: SpaceObject) {
            last = around
            val isNear = against(around, ship.place) and NEAR != 0
            val waits = ship.turningWait
            if (waits != 0) {
                val left = waits - (world.step ushr 1 and 0xFFFF)
                ship.turningWait = maxOf(left, 0)
                if (left >= 0) return
            }
            if (isNear == ship.turns) return
            if (isNear) enterTurning(ship, around) else leaveTurning(ship, around)
            ship.turningWait = 0xFFFF
        }

        /** code2:3275. */
        private fun against(thing: SpaceObject, place: LongArray): Int {
            val far = (place.sumOf { abs(it) } ushr 1) - ship.i32(RADIUS).toUInt().toLong()
            if (far >= 0 && far - radius(thing) >= 0) return 0
            return if (thing.traits and Trait.HULL != 0) hull(thing, place) else ball(thing, place)
        }

        private fun ball(thing: SpaceObject, place: LongArray): Int {
            val radius = radius(thing)
            val reach = radius + shortRadius(ship)
            val all = place.fold(radius) { sum, v -> sum or abs(v) }
            val high = (all shr 32).toInt()
            // Everything goes down, or up, until the largest has 31 bits; and as often, and once more, the distance comes back.
            val isLarge = high != 0 || all.toInt() <= 0
            val down = if (isLarge) maxOf(32 - (high shl 1).countLeadingZeroBits(), 1) else 1 - all.toInt().countLeadingZeroBits()
            fun fitted(v: Long) = (if (isLarge) v shr down else v shl -down).toInt()
            val near = IntArray(3) { fitted(place[it]) }
            val size = fitted(reach)
            val total = near.sumOf(::half)
            if (total.toUInt() < half(size).toUInt() + 1u) return if (thing.number != ship.space) knock(thing) else ground(thing, near, total)
            below = below or NEAR
            farFrom(maxOf(root(total shl 1) - size, 0), if (isLarge) down else 2 + down and 0xFFFF)
            if (isGivingFuel(thing)) below = below or SPACE
            return below
        }

        /** The distance goes [count] times up; one that does not fit is not kept. */
        private fun farFrom(away: Int, count: Int) {
            var v = away
            repeat(minOf(count, 40)) {
                if (v shl 1 xor v < 0) return
                v = v shl 1
            }
            distance = v
        }

        /** code2:35b3: on the surface of the one it is in the space of. */
        private fun ground(thing: SpaceObject, place: IntArray, total: Int): Int {
            below = NEAR
            var up = IntArray(3) { place[it] shr 16 }
            var hits = isHard
            if (ship.speed.sumOf { abs(it) }.toUInt() <= GENTLE && ship.door == 0xFFFF) {
                val shift = fit(place[0], place[1], place[2])
                val level = numbers.unit(IntArray(3) { s16(place[it] shr shift) })
                if ((dot(ship.column(UP), level) shl 1) ushr 16 >= UPRIGHT) {
                    up = level
                    hits = false
                    below = below or LANDED
                }
            }
            ship.putColumn(UP, up)
            swap()
            laws.square(ship)
            swap()
            ship.putPlaces(0x2C, raised(thing, place, root(total shl 1)))
            ship.speed = IntArray(3)
            if (hits) {
                below = below or HARD
                if (ship.model > MISSILE) hurts.hurt(ship, 0xFFFF, 0)
            }
            if (isGivingFuel(thing)) below = below or SPACE
            if (other == null) other = thing
            return below
        }

        /** The place on the surface, by the sizes in the heads of the two models. */
        private fun raised(on: SpaceObject, near: IntArray, length: Int): LongArray {
            val theirs = state.shapes[ModelTable.GAME, on.model].head
            val own = state.shapes[ModelTable.GAME, ship.model].head
            var exponent = s16(theirs.fine + theirs.coarse)
            val finer = exponent - own.fine - own.coarse and 0x3F
            var size = (if (finer > 31) 0u else (own.hullRadius ?: 0).toUInt() shl 16 shr finer) + ((theirs.radius ?: 0).toUInt() shl 16)
            if (size shr 31 != 0u) {
                size = size shr 1
                exponent++
            }
            return LongArray(3) { i ->
                val part = divided(abs(near[i]).toUInt(), length.toUInt())
                val high = size shr 16
                val low = size and 0xFFFFu
                val out = ((part shr 16) * high + ((part shr 16) * low + (part and 0xFFFFu) * high shr 16) shl 1).toInt()
                (if (near[i] < 0) -out else out).toLong() shl 32 shr minOf(maxOf(0x37 - exponent, 0) + 1, 63)
            }
        }

        /** code2:2624: up and ahead change places, so that up is the one which stays when the axes are made square. */
        private fun swap() {
            val up = ship.column(UP)
            ship.putColumn(UP, ship.column(AHEAD))
            ship.putColumn(AHEAD, up)
            ship.putColumn(RIGHT, ship.column(RIGHT).let { r -> IntArray(3) { -r[it] } })
        }

        /** code2:3a08: against sides and corners. A thing with a hull of its own is looked at from each of its corners. */
        private fun hull(thing: SpaceObject, place: LongArray): Int {
            val own = sides.hull(ship.model)
            var point = IntArray(3) { place[it].toInt() }
            var size = shortRadius(ship)
            var marks = 0
            var at = own.program - 2
            while (true) {
                val met = sides.against(thing, ship, point, size)
                marks = marks or met.marks
                if (met.where != Where.OUTSIDE) {
                    if (met.where == Where.INSIDE) marks = marks or HARD
                    found(thing, marks, met.last)
                    if (marks == 0 || marks and HARD != 0) return knock(thing)
                } else if (marks != 0) found(thing, marks, met.last)
                if (ship.traits and Trait.HULL == 0) return bits
                val along = own.data.u16(at)
                if (along == 0) return bits
                val way = own.data.u16(at - 2)
                at -= 4
                val shift = 0x17 - own.exponent and 0x3F
                point = IntArray(3) { k ->
                    val axis = ship.s16((way and 6) + 6 * k)
                    (place[k] + (s16(if (way and 1 != 0) -axis else axis) * s16(along) shr minOf(shift, 31))).toInt()
                }
                size = way.toLong() shl 16 shr minOf(shift + 1, 63)
            }
        }

        private fun found(thing: SpaceObject, marks: Int, part: Int) {
            other = thing
            bits = marks
            sides.seen = part
        }

        /** code2:3aa1: two things in the same place. */
        private fun knock(thing: SpaceObject): Int {
            bits = bits or HARD
            val mine = ship.speed
            if (ship.space == thing.number || thing.mover == A_BODY) {
                val back = IntArray(3) { -(mine[it] shr 2) }
                ship.speed = back
                if (ship.model > MISSILE) hurts.hurt(ship, back.sumOf { abs(it) } + 0x0A and 0xFFFF, 0)
                return bits
            }
            val theirs = thing.speed
            val given = IntArray(3) { (mine[it] - theirs[it]).let { v -> v + (v shr 1) } }
            thing.speed = sum(theirs, given)
            ship.speed = difference(mine, given)
            if (isHard && thing.model > MISSILE) {
                val force = minOf(ship.hull, thing.hull) shl 1 and 0xFFFF
                hurts.hurt(thing, force, ship.number)
                hurts.hurt(ship, force, thing.number)
            }
            return bits
        }
    }

    // ------------------------------------------------------- axes that turn

    /** code2:2654: into the axes that turn with the one it is in the space of. */
    private fun enterTurning(ship: SpaceObject, around: SpaceObject) {
        ship.putPlaces(0x2C, inwards(around, ship.place))
        for (n in 0..2) ship.putColumn(n, around.own(ship.column(n)))
        ship.turnedAt = 0
        ship.turning = 0xFF
        turnSpeed(ship) { around.own(it) }
    }

    /** code2:2d25. */
    private fun leaveTurning(ship: SpaceObject, around: SpaceObject) {
        ship.putPlaces(0x2C, outwards(around, ship.place))
        ship.put16s(0, world.turned(ship))
        ship.turning = 0
        turnSpeed(ship) { spread(around.axes, it) }
    }

    private fun turnSpeed(ship: SpaceObject, turned: (IntArray) -> IntArray) {
        val speed = ship.speed
        val shift = fit(speed[0], speed[1], speed[2])
        val out = turned(IntArray(3) { s16(speed[it] shr shift) })
        ship.speed = IntArray(3) { out[it] shl shift }
    }

    private fun radius(thing: SpaceObject) = thing.i32(RADIUS).toUInt().toLong() or (thing.u16(RADIUS + 4).toLong() shl 32)
    private fun shortRadius(thing: SpaceObject) = thing.i32(HULL_RADIUS).toUInt().toLong()

    /** Its air or its flames reach further than it does itself. */
    private fun isGivingFuel(thing: SpaceObject) = thing.i32(HULL_RADIUS) != thing.i32(RADIUS)

    companion object {
        /** Bits of a [Touch]: what surrounds the other, near it, in a dock, on its ground, and hit. */
        const val SPACE = 1
        const val NEAR = 2
        const val IN_DOCK = 0x20
        const val LANDED = 0x40
        const val HARD = 0x80

        const val MISSILE = 0x10
        private const val CARGO = 0xB8
        private const val RADIUS = 0x10A
        private const val HULL_RADIUS = 0x110
        private const val GENTLE = 0x258u
        private const val UPRIGHT = 0x7800
    }
}
