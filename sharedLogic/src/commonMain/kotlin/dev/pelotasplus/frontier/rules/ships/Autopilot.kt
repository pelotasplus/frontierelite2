package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Course
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Laws

/** The ways of a ship in peace: out of a dock, to a port, into it, and off to another star. Our autopilot thinks the same. */
class Autopilot(
    private val state: State, private val laws: Laws, private val courses: Courses, private val contact: Contact, private val upkeep: Upkeep,
    private val berths: Berths, private val reach: Reach, private val endings: Endings,
) {
    private fun goal(ship: SpaceObject) = state.things[ship.goal]

    /** Its middle stands still, it only looks. */
    private fun lookAt(ship: SpaceObject, x: Int, y: Int, z: Int) { ship.aim = intArrayOf(x, y, z) }

    /** Beside a station, turned as that lies. */
    private fun aimBeside(ship: SpaceObject, station: SpaceObject, x: Int, y: Int, z: Int) =
        station.outwards(x, y, z).let { lookAt(ship, it[0] shr 16, it[1] shr 16, it[2] shr 16) }

    internal fun think(ship: SpaceObject, units: Int) {
        when (ship.order) {
            Order.FLY -> fly(ship, units)
            Order.START -> start(ship, units)
            Order.DELIVER -> deliver(ship, units)
            Order.LEAVE -> leave(ship, units)
            Order.WAIT_BESIDE -> upkeep.common(ship, units)
            Order.LAST_WAY -> lastWay(ship, units)
            Order.WAIT_LAUNCH -> {
                upkeep.common(ship, units)
                if (state.policeStation?.u8(Berths.DOOR).let { it == Door.OPEN || it == Door.SHUT }) ship.order = Order.FOLLOW
            }
            Order.DOCK -> dock(ship)
            Order.DOCKED -> if (state.since(ship) > 0) {
                ship.time = state.now
                ship.order = Order.ASK_OUT
                askOut(ship)
            }
            Order.ASK_OUT -> askOut(ship)
            Order.WAIT_DOOR -> waitForDoor(ship, units)
            Order.GO -> {
                ship.put32(0x2C, ship.i32(0x2C) + FAR_ENOUGH)
                goesAway(ship)
            }
            Order.JUMP -> if (state.since(ship) >= 0) {
                ship.order = Order.ARRIVE
                ship.put16(0x74, 0)
                intoCloud(ship)
            }
            Order.ARRIVE -> arrive(ship)
            Order.CLOUD_IN -> if (!isStillCloud(ship, up = 8, isGrowing = true)) endings.vanish(ship)
            Order.CLOUD_OUT -> if (!isStillCloud(ship, up = -3, isGrowing = true)) endings.vanish(ship)
        }
    }

    // ---------------------------------------------------------- on the way

    private fun start(ship: SpaceObject, units: Int) {
        ship.goal = ship.goalInTheEnd
        val other = goal(ship)
        lookAt(ship, 0, 0, 0)
        ship.order = Order.FLY
        if (other.traits and Trait.STATION != 0) {
            if (other.traits and Trait.ON_THE_GROUND != 0) aimBeside(ship, other, 0, 0x1770, 0) else ship.put16(0xDA, 0xFA0)
        }
        fly(ship, units)
    }

    private fun fly(ship: SpaceObject, units: Int) {
        upkeep.common(ship, units)
        val course = courses.flyTo(ship, goal(ship), ship.agility)
        if (course.exponent <= 5) return isThere(ship, units)
        laws.limited(ship, course.push)
        courses.turnTowards(ship)
    }

    private fun isThere(ship: SpaceObject, units: Int) {
        if (ship.goalInTheEnd == 0) return goesAway(ship)
        if (ship.goalInTheEnd != ship.goal) return start(ship, units)
        askIn(ship, goal(ship))
    }

    private fun askIn(ship: SpaceObject, station: SpaceObject) {
        if (station.traits and Trait.STATION == 0) return
        val berth = berths.clearance(ship, station) ?: return
        lookAt(ship, berth.place[0] shr 10, berth.place[1] shr 10, berth.place[2] shr 10)
        state.sounds.near(Effect.WHEELS, ship.u8(Damage.FAR))
        ship.order = Order.LAST_WAY
    }

    /** To a place near another ship, and a word to it. */
    private fun deliver(ship: SpaceObject, units: Int) {
        upkeep.common(ship, units)
        val course = courses.approach(ship, goal(ship), ship.agility)
        if (course.exponent > 0x0A) {
            laws.limited(ship, course.push)
            return courses.turnTowards(ship)
        }
        if (state.isOurs(ship.goal)) {
            state.sayFrom(ship, HERE_IT_IS, e = ship.bounty)
            state.sounds.endTune()
        }
        ship.order = Order.FOLLOW
    }

    // ------------------------------------------------------------- docking

    private fun lastWay(ship: SpaceObject, units: Int) {
        upkeep.common(ship, units)
        val station = goal(ship)
        val course: Course = courses.approach(ship, station, -2)
        if (course.exponent > 0 || state.time.pace == TimeWords.NORMAL) {
            courses.levelWith(ship, station, isWhole = true)
            return laws.limited(ship, course.push)
        }
        through(ship, station)
        ship.put16s(0, if (station.traits and Trait.ON_THE_GROUND != 0) station.axes else UPRIGHT)
        contact.touching(ship, isHard = false)
    }

    /** el2m11:1474: docked, if it is still its turn; if not, it asks again. */
    internal fun through(ship: SpaceObject, station: SpaceObject) {
        if (berths.dock(station, ship.number)) ship.order = Order.DOCK else askIn(ship, station)
    }

    private fun dock(ship: SpaceObject) {
        val station = goal(ship)
        if (station.u8(Berths.DOOR) == Door.IN_USE) return
        berths.door(station, Door.SHUT)
        ship.flag = if (station.traits and Trait.INSIDE != 0) 0x4E else 2
        ship.order = Order.DOCKED
        ship.goalInTheEnd = 0
        ship.time = state.dice.raw().toUInt().toLong() + state.now + (2L shl 32)
    }

    private fun askOut(ship: SpaceObject) {
        if (!berths.openDoor(goal(ship), ship.number)) return
        ship.flag = 0x4F
        ship.order = Order.WAIT_DOOR
    }

    private fun waitForDoor(ship: SpaceObject, units: Int) {
        val station = goal(ship)
        if (station.u8(Berths.DOOR) != Door.OPEN && station.u8(Berths.DOOR) != Door.SHUT) return
        ship.order = Order.LEAVE
        if (station.traits and Trait.ON_THE_GROUND != 0) aimBeside(ship, station, 0x1388, 0x3A98, state.dice.raw() and 0xFFF)
        else lookAt(ship, 0, 0, 0x1388 + (state.dice.raw() and 0x1FF))
        ship.speed = IntArray(3)
        leave(ship, units)
    }

    private fun leave(ship: SpaceObject, units: Int) {
        upkeep.common(ship, units)
        val station = goal(ship)
        val course = courses.flyTo(ship, station, ship.agility)
        if (course.exponent <= 6) {
            berths.leave(station, ship.number)
            return isThere(ship, units)
        }
        laws.limited(ship, course.push)
        laws.turnByPush(ship)
    }

    // ------------------------------------------------------ to other stars

    /** el2m11:1e99: out of this system, or to another station. */
    private fun goesAway(ship: SpaceObject) {
        repeat(2) {
            if (reach.pick(ship)) {
                ship.order = Order.CLOUD_OUT
                ship.put16(0x74, 0xFFFF)
                ship.put16(0x7A, 0xFFFF)
                return intoCloud(ship)
            }
        }
        endings.goesHome(ship)
    }

    /**
     * el2m11:1785. ORIGINAL BUG: the length of the way goes into the clock as three words, so its upper half is the lowest word
     * too.
     */
    private fun intoCloud(ship: SpaceObject) {
        ship.push = IntArray(3)
        ship.kindBefore = ship.kind
        ship.kind = CLOUD
        ship.flag = 0x0A
        ship.larger = 8
        val days = ship.jumpTime
        ship.time += (days.toLong() shl 16) + (days shr 16 and 0xFFFF)
    }

    /** What is left of its time is its size, [up] doublings of it. No when nothing is left. */
    private fun isStillCloud(ship: SpaceObject, up: Int, isGrowing: Boolean): Boolean {
        var left = state.since(ship)
        if (left >= 0) return false
        left = if (up < 0) left shr -up else left shl up
        ship.fading = (if (isGrowing) left.inv() else left).toInt()
        return true
    }

    private fun arrive(ship: SpaceObject) {
        if (isStillCloud(ship, up = -3, isGrowing = false)) return
        state.add(0x0A, ship)?.let { cloud ->
            cloud.order = Order.CLOUD_IN
            cloud.owner = NOBODY
            cloud.time += CLOUD_LASTS
            cloud.put16(0x74, 1)
        }
        ship.flag = 0x4F
        ship.larger = 0
        ship.kind = ship.kindBefore
        ship.order = ship.orderThen
        ship.speed = intArrayOf(0, 0, OUT_OF_THE_CLOUD)
        ship.speedWanted = IntArray(3)
    }

    internal companion object {
        const val CLOUD = 0xBA
        const val NOBODY = 0xFE
        const val CLOUD_LASTS = 0xFF9E8EL
        const val OUT_OF_THE_CLOUD = 0x71B7
        val UPRIGHT = intArrayOf(0x7F00, 0, 0, 0, 0x7F00, 0, 0, 0, 0x7F00)
        private const val FAR_ENOUGH = 0x1312D00
        private const val HERE_IT_IS = 0x98B9
    }
}
