package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Courses
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.flight.Touch
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.ships.Door
import dev.pelotasplus.frontier.rules.ships.Loose
import dev.pelotasplus.frontier.rules.ships.Ships
import dev.pelotasplus.frontier.rules.ships.Upkeep
import kotlin.math.abs

/** The player's ship. [pass] is entry 5 of module 3, once for each picture; [slowly] its entry 6, some times a second. */
class OurShip(
    private val state: State, private val laws: Laws, private val courses: Courses, private val contact: Contact, private val ray: Ray,
    private val berths: Berths, private val loose: Loose, private val upkeep: Upkeep, private val ships: Ships, private val damage: Damage,
    private val helm: Helm, private val around: Around,
) {
    private val world = state.world
    private val cockpit = state.cockpit
    private val notes = state.notes

    private fun enter(now: Int) { world.state = now }

    /** el2m03:0f52. */
    fun pass(slot: Int) {
        val ship = state.things[slot]
        cockpit.step = state.since(ship)
        ship.time = state.now
        ship.rests = 0
        ship.restsLeft = 0
        clocks(ship)
        when (world.state) {
            Doing.BY_HAND -> byHand(ship)
            Doing.AUTOPILOT -> autopilot(ship)
            Doing.CLEARED -> cleared(ship)
            Doing.TO_PAD, Doing.TO_GATE -> drawnIn(ship)
            Doing.LIFTING -> liftsOff(ship)
            Doing.BESIDE -> beside(ship)
            Doing.IN_BERTH -> inBerth(ship)
            Doing.LANDED -> landed(ship)
            Doing.GONE -> laws.move(ship, cockpit.step)
            in DOOR_HEARD -> door(Effect.STOPS)
            in DOOR_SILENT -> cockpit.isDoorHeard = false
            Doing.LAST_STAGE -> if (world.stageLeft < 0) door(Effect.LAST_STAGE) else cockpit.isDoorHeard = false
        }
    }

    /** Once for each stage. */
    private fun door(effect: Int) {
        if (cockpit.isDoorHeard) return
        cockpit.isDoorHeard = true
        state.sounds.effect(effect)
    }

    /**
     * el2m03:0ead: the wheels, and how long until the guns fire again. ORIGINAL BUG: when the autopilot puts the wheels in or
     * out, the buttons are drawn again and the way the wheels go is then half of what four points of the picture under the pointer
     * hold. With anything but black there the wheels jump.
     */
    private fun clocks(ship: SpaceObject) {
        val step = world.step.toUInt().toLong()
        val now = world.state
        var half = (step shr 1).toInt()
        if (ship.reload != 0) ship.reload = maxOf(ship.reload - step, 0).toInt()
        if (now == Doing.AUTOPILOT) {
            notes.isWarnedOfWheels = false
            val were = cockpit.areWheelsUp
            cockpit.areWheelsUp = ship.order <= Order.CLOUD_IN
            if (were != cockpit.areWheelsUp && cockpit.isOpen) half = 0xFFFF
        }
        if (cockpit.areWheelsUp) {
            ship.door = maxOf(ship.door - half, 0)
            return
        }
        if (now != Doing.AUTOPILOT && cockpit.speed >= FAST_FOR_WHEELS && !notes.isWarnedOfWheels) {
            notes.isWarnedOfWheels = true
            state.say(WHEELS)
        }
        ship.door = minOf(ship.door + half, 0xFFFF)
    }

    // ------------------------------------------------------------- flying

    /** What the engines push: by hand, by the speed that is set, or as they lift off. */
    private fun engines(ship: SpaceObject) {
        if (world.state == Doing.LIFTING) laws.limited(ship, intArrayOf(0, START_PUSH, 0))
        else if (cockpit.isEngineOff) {
            ship.push = IntArray(3)
            if (cockpit.isHeld(Cockpit.FASTER)) laws.limited(ship, intArrayOf(0, 0, 0x7FFF))
            else if (cockpit.isHeld(Cockpit.SLOWER)) laws.limited(ship, intArrayOf(0, 0, -0x8000))
            else falls()
        } else laws.limited(ship, laws.missingSpeed(ship, cockpit.speedSet))
    }

    /** el2m03:2024. It turns twice by half, so that a turn is the same for one long step or two. */
    private fun fly(ship: SpaceObject) {
        val half = world.step ushr 1
        repeat(2) { laws.turn(ship, half, half, isSteering = false) }
        laws.gravity(ship, world.step)
        if (cockpit.height.toUInt() <= Helm.LOW) {
            courses.rollLevel(ship)
            ship.put16(Helm.ROLL_LEFT, ship.turnWanted[1])
        }
        ship.lookIn--
        if (ship.lookIn and 0x80 != 0) {
            laws.changeParent(ship)
            ship.lookIn = 0x0D
        }
        engines(ship)
    }

    /** el2m03:215d. */
    private fun move(ship: SpaceObject) {
        laws.move(ship, cockpit.step)
        if (ship.smokes != 0) loose.smoke(ship, ship.place)
        hums(ship)
    }

    /** el2m03:21a8: for as long as they push so much, unless a tune plays. */
    internal fun hums(ship: SpaceObject) {
        if (!state.preferences.hasEngineSound || state.files.tune >= 0) return
        val more = ship.push.maxOf { abs(it) } - LOUD
        if (more < 0) return
        state.sounds.hum(more shr 6, HIGHEST_HUM - (more shr 6) and 0xFFFF)
        notes.isPushing = true
    }

    /** el2m03:210d: once, when the engines have been heard. */
    internal fun falls() {
        if (!notes.isPushing) return
        notes.isPushing = false
        state.sounds.hum(1, LOWEST_HUM)
    }

    /** el2m03:339e, entry 4, after the picture. The next pass scoops, heats and brakes by this speed, so it is always one pass old, and stays as it is while a map is shown. */
    fun showSpeed() {
        if (!cockpit.isLive) return
        val speed = (state.ourShip ?: state.ship).speed
        val shift = fit(speed[0], speed[1], speed[2])
        cockpit.speedShift = shift
        val length = state.numbers.length(s16(speed[0] shr shift), s16(speed[1] shr shift), s16(speed[2] shr shift))
        cockpit.speed = minOf(length.toLong() shl shift, Int.MAX_VALUE.toLong()).toInt()
    }

    /** el2m03:20c3. */
    internal fun stop(ship: SpaceObject) {
        ship.speed = IntArray(3)
        ship.turnLeft = IntArray(3)
        ship.push = IntArray(3)
        cockpit.speedSet = 0
        falls()
    }

    /** el2m03:1427. */
    private fun byHand(ship: SpaceObject) {
        helm.read(ship)
        fly(ship)
        if (cockpit.isEngineOff) laws.pushFreely(ship, cockpit.step.toInt()) else laws.push(ship, cockpit.step.toInt())
        move(ship)
        val touch = around.look(ship)
        if (touch.isIn(Contact.IN_DOCK)) return atDoor(ship, touch)
        if (touch.isIn(Contact.LANDED)) {
            touch.other?.let(::isAt)
            stop(ship)
            cockpit.hasNoBerth = true
            return enter(Doing.TOUCHED_DOWN)
        }
        cockpit.warning = 0
        around.pass(ship, touch)
    }

    private fun Touch.isIn(what: Int) = bits and what != 0

    internal fun isAt(port: SpaceObject) {
        world.station = port
        cockpit.portSlot = port.number
    }

    /** Where our ship is or was last; there is always one. */
    private val port get() = checkNotNull(world.station)

    // ------------------------------------------------------------- docking

    private fun atDoor(ship: SpaceObject, touch: Touch) {
        if (touch.isIn(Contact.LANDED)) enter(Doing.LIFTING)
        val other = touch.other ?: return
        if (other.traits and Trait.STATION == 0) return
        if (other.u8(Berths.TURN) == ship.number) return enter(Doing.CLEARED)
        isNotCleared(other)
    }

    /** el2m03:14e4: the word before the fine. */
    private fun isNotCleared(station: SpaceObject) {
        if (cockpit.warning != 0) return
        cockpit.warning = 6
        isAt(station)
        state.sayFrom(station, CLEAR_FIRST)
    }

    /** el2m03:153b, entry 10, each second or so: it counts from 6, and long after the last word there is a fine. */
    fun warning() {
        if (cockpit.warning == 0 || world.state == Doing.AUTOPILOT) return
        cockpit.warning--
        if (cockpit.warning == 0) {
            cockpit.warning = 0xFF
            state.sayFrom(port, BE_SEATED)
        } else if (cockpit.warning == 0xF8) state.offences(IN_THE_WAY, port)
    }

    /** el2m03:1588: through the door to the berth that was given. */
    private fun cleared(ship: SpaceObject) {
        helm.read(ship)
        fly(ship)
        laws.push(ship, cockpit.step.toInt())
        move(ship)
        val touch = around.look(ship)
        val other = touch.other
        if (!touch.isIn(Contact.IN_DOCK) || other == null) return enter(Doing.BY_HAND)
        val berth = (touch.point and 0xFF) - 1
        if (berth in 0..7 && berth != world.pad) isNotCleared(other)
        else {
            cockpit.warning = 0
            if (touch.isIn(Contact.LANDED)) return docks(ship, touch, other)
        }
        courses.levelWith(ship, other, isWhole = false)
        ship.put16(Helm.ROLL_LEFT, ship.turnWanted[1])
    }

    /** el2m03:15ef. */
    private fun docks(ship: SpaceObject, touch: Touch, other: SpaceObject) {
        if (touch.isIn(Contact.HARD)) return
        isAt(other)
        cockpit.hasNoBerth = false
        stop(ship)
        berths.dock(other, ship.number)
        if (other.traits and Trait.INSIDE != 0) return enter(Doing.AT_REST)
        world.stageLeft = DRAWN_IN_FOR
        state.sounds.effect(Effect.STOPS)
        cockpit.areNamesShown = false
        cockpit.isDoorHeard = false
        toPort(other)
    }

    private fun toPort(other: SpaceObject) {
        if (other.traits and Trait.ON_THE_GROUND != 0) {
            enter(Doing.TO_PAD)
            cockpit.height = 0
        } else enter(Doing.TO_GATE)
    }

    /** el2m03:13ce. */
    private fun autopilot(ship: SpaceObject) {
        helm.turretOnly(ship)
        val touch = around.look(ship)
        val other = touch.other
        if (touch.isIn(Contact.IN_DOCK) && touch.isIn(Contact.LANDED) && other != null) return docks(ship, touch, other)
        around.pass(ship, touch)
        move(ship)
        val step = cockpit.step.toInt()
        laws.gravity(ship, step)
        laws.push(ship, step)
        laws.turn(ship, step, step)
    }

    /** el2m03:168a: the last way to the pad or the gate, by the clock of the stages. */
    private fun drawnIn(ship: SpaceObject) {
        cockpit.speedSet = 0
        world.target = 0
        ship.order = Order.DOCKED
        val other = port
        if (other.u8(Berths.DOOR) == Door.MOVING) door(Effect.GATE)
        courses.levelWith(ship, other, isWhole = true)
        val way = laws.between(ship, other).let { v -> IntArray(3) { v[it].toInt() } }
        if (world.state == Doing.TO_GATE) way[2] += OPEN_SPACE
        ship.speed = IntArray(3) { way[it] shr 6 }
        laws.turn(ship, world.step, world.step)
        move(ship)
        ship.speed = IntArray(3)
        contact.touching(ship, isHard = false)
        world.stageLeft -= world.step
        if (world.stageLeft >= 0) return
        cockpit.isDoorHeard = false
        enter(Doing.FIRST_STAGE)
        world.stageLeft = 0x1FFFF
        berths.door(other, Door.SHUT)
        world.look = 0
    }

    // ------------------------------------------------------------- beside a port and on the ground

    /** el2m03:0fee. */
    private fun liftsOff(ship: SpaceObject) {
        helm.read(ship)
        if (cockpit.height > HIGH || cockpit.speedSet != 0) enter(Doing.BESIDE)
        fly(ship)
        laws.pushFreely(ship, cockpit.step.toInt())
        move(ship)
        if (ship.tank != 0) {
            val down = ship.column(UP).let { up -> IntArray(3) { s16(-up[it]) } }
            ray.cast(ship, down, 0x7FFFuL, ship.slot, Around.SEEN_SIDE)?.place?.let { loose.smoke(ship, it, larger = 2) }
        }
        if (around.look(ship).isIn(Contact.SPACE)) around.nearGround(ship) else around.overGround(ship)
    }

    /** el2m03:17c6. */
    private fun beside(ship: SpaceObject) {
        helm.read(ship)
        fly(ship)
        laws.push(ship, cockpit.step.toInt())
        move(ship)
        val touch = around.look(ship)
        if (touch.isIn(Contact.IN_DOCK)) {
            if (touch.isIn(Contact.LANDED) && port.traits and Trait.ON_THE_GROUND != 0) {
                cockpit.speedSet = 0
                enter(Doing.LIFTING)
            }
            return
        }
        enter(Doing.BY_HAND)
        leaves(ship)
    }

    /** el2m03:1814. */
    internal fun leaves(ship: SpaceObject) { if (!cockpit.hasNoBerth) berths.leave(port, ship.number) }

    private fun inBerth(ship: SpaceObject) {
        cockpit.height = 0
        helm.turretOnly(ship)
        if (port.traits and Trait.INSIDE != 0) around.nearGround(ship)
    }

    private fun landed(ship: SpaceObject) {
        cockpit.height = 0
        helm.turretOnly(ship)
        if (cockpit.touched and Contact.SPACE != 0) around.nearGround(ship) else around.overGround(ship)
    }

    // ------------------------------------------------------------- now and then

    /** el2m03:0dbf, entry 6. */
    fun slowly(slot: Int, units: Int) {
        val ship = state.things[slot]
        cockpit.hullShownFor = maxOf(cockpit.hullShownFor - (units and 0xFFFF), 0)
        if (cockpit.heat != 0) cockpit.heat = maxOf(cockpit.heat - (units shl 7 and 0xFFFF), 0)
        damage.breaks(ship, units)
        if (world.state != Doing.AUTOPILOT) {
            upkeep.upkeep(ship, units)
            return
        }
        ships.think(slot, units)
        val other = state.things[ship.goal]
        if (ship.order == Order.DOCK) {
            isAt(other)
            if (other.traits and Trait.INSIDE != 0) {
                enter(Doing.AT_REST)
                contact.touching(ship, isHard = false)
            } else {
                cockpit.areNamesShown = false
                toPort(other)
            }
        } else if (other.traits and Trait.STATION == 0 && ship.goal == ship.space && ship.wayExponent <= NEAR_A_BODY) {
            enter(Doing.BY_HAND)
            state.say(ARRIVED)
            cockpit.speedSet = 0
        }
    }

    internal companion object {
        const val OPEN_SPACE = 0x10000
        private val DOOR_HEARD = setOf(0x18, 0x24, 0x2C, 0x38, 0x40)
        private val DOOR_SILENT = setOf(0x20, 0x28, 0x34, 0x3C)
        private const val FAST_FOR_WHEELS = 0x186A0
        private const val START_PUSH = 0x884
        private const val LOUD = 0x221
        private const val HIGHEST_HUM = 0x1AE
        private const val LOWEST_HUM = 0x12C
        private const val HIGH = 0x30D40
        private const val DRAWN_IN_FOR = 7 shl 16
        private const val NEAR_A_BODY = 0x17
        private const val IN_THE_WAY = 0
        private const val CLEAR_FIRST = 0x98A7
        private const val BE_SEATED = 0x98A8
        private const val WHEELS = 0x98B7
        private const val ARRIVED = 0x8637
    }
}
