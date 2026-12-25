package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Laws

/** Guns and missiles. */
interface Weapons {
    fun fire(ship: SpaceObject, mounting: Int)
    /** Yes when one left its pylon, counted from 1. */
    fun launch(ship: SpaceObject, pylon: Int, at: Int): Boolean
    fun disturb(ship: SpaceObject)
    fun bomb(ship: SpaceObject)
}

// UNTIL STEP 5: nobody has any.
object NoWeapons : Weapons {
    override fun fire(ship: SpaceObject, mounting: Int) = Unit
    override fun launch(ship: SpaceObject, pylon: Int, at: Int) = false
    override fun disturb(ship: SpaceObject) = Unit
    override fun bomb(ship: SpaceObject) = Unit
}

/** The ways of a ship in a fight. */
class Fights(private val state: State, private val laws: Laws, private val courses: Courses, private val upkeep: Upkeep) {
    var weapons: Weapons = NoWeapons

    private fun goal(ship: SpaceObject) = state.things[ship.goal]

    internal fun think(ship: SpaceObject, units: Int) {
        when (ship.order) {
            Order.FOLLOW, Order.CHASE -> {
                upkeep.common(ship, units)
                attack(ship, units)
            }
            Order.CLOSE -> {
                upkeep.common(ship, units)
                breakOff(ship)
            }
            Order.PASS_BY -> passBy(ship, units)
            Order.NEW_AIM -> newAim(ship, units)
            Order.SHAKE_OFF -> shakeOff(ship, units)
        }
    }

    /** el2m11:1bb7: a point beside its target, as far ahead as it is to the right: both are one number. */
    private fun newAim(ship: SpaceObject, units: Int) {
        val a = state.dice.raw().toShort().toInt()
        val b = state.dice.second.toShort().toInt()
        ship.aim = intArrayOf(a shr 3, b shr 3, a shr 3)
        ship.order = Order.PASS_BY
        passBy(ship, units)
    }

    private fun passBy(ship: SpaceObject, units: Int) {
        upkeep.common(ship, units)
        val other = goal(ship)
        if (other.order == Order.DOCKED) {
            ship.push = IntArray(3)
            return
        }
        val course = courses.approach(ship, other, 1)
        if (course.exponent >= 0x0A) {
            laws.limited(ship, course.push)
            return courses.turnTowards(ship)
        }
        ship.order = Order.FOLLOW
        if (state.isOurs(ship.goal) && state.world.state != Doing.JUMPING && state.normalSpeed()) state.say(UNDER_ATTACK)
        ship.aim = IntArray(3)
        attack(ship, units)
    }

    /** el2m11:1cae. */
    private fun attack(ship: SpaceObject, units: Int) {
        state.notes.isInAFight = true
        val course = courses.flyTo(ship, goal(ship), 1)
        if (course.exponent > 0x0B) return newAim(ship, units)
        if (course.exponent <= 6) return faceToFace(ship, course.exponent)
        ship.order = if (course.exponent <= 8) Order.CHASE else Order.FOLLOW
        laws.limited(ship, course.push)
        courses.turnTowards(ship)
    }

    /**
     * el2m11:1cff. ORIGINAL BUG, 1d45: it should go on shooting while its nose is on the target, but the sum of the way and the
     * nose is 1c000000h at most, never above 60000000h, so from here on it never does.
     */
    private fun faceToFace(ship: SpaceObject, exponent: Int) {
        if (exponent <= 4) {
            ship.order = Order.CLOSE
            return breakOff(ship)
        }
        ship.push = IntArray(3)
        ship.order = Order.CHASE
        courses.turnTowards(ship)
        if (dot(ship.way, ship.column(AHEAD)) <= 0x60000000) ship.order = Order.FOLLOW
        val dice = state.dice.raw() and 0xFFFF
        if (dice < 0x2000 && !weapons.launch(ship, (dice and 7) + 1, ship.goal)) weapons.bomb(ship)
    }

    /** el2m11:1d8f. */
    private fun breakOff(ship: SpaceObject) {
        val (way, exponent) = laws.distance(ship, goal(ship))
        ship.way = way
        ship.wayExponent = exponent
        if (exponent > 5) {
            ship.order = Order.FOLLOW
            return faceToFace(ship, exponent)
        }
        if (exponent == 5) ship.push = IntArray(3) else laws.limited(ship, FULL_AHEAD)
        courses.turnAway(ship)
    }

    /** el2m11:1e04: from a missile. */
    private fun shakeOff(ship: SpaceObject, units: Int) {
        upkeep.common(ship, units)
        laws.limited(ship, FULL_AHEAD)
        courses.turnAway(ship)
        val dice = state.dice.raw()
        if (dice < 0) weapons.disturb(ship)
        ship.put16(0x88, ship.u16(0x88) + (dice and 0xFF))
        ship.put16(0x86, ship.u16(0x86) + (state.dice.raw() and 0xFF))
    }

    private companion object {
        const val UNDER_ATTACK = 0x98AC
        val FULL_AHEAD = intArrayOf(0, 0, 0x7FFF)
    }
}
