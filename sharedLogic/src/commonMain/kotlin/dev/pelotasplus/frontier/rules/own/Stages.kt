package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Laws
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Damage
import dev.pelotasplus.frontier.rules.ships.Door
import dev.pelotasplus.frontier.rules.ships.Lost

/** Hyperspace, whose rules come later than these. */
interface Jumps {
    /** [isForced]: without waiting for the drive to be ready, to wherever. */
    fun start(isForced: Boolean)
    fun arrive()
}

/** What goes by the clock with our ship: the ways in and out of a station, the clouds of a jump, and what follows its end. */
class Stages(
    private val state: State, private val laws: Laws, private val contact: Contact, private val berths: Berths, private val ourShip: OurShip,
    private val capsule: Capsule,
) : Lost {
    private val world = state.world
    private val cockpit = state.cockpit
    private val port get() = checkNotNull(world.station)

    lateinit var jumps: Jumps

    /** The view comes instead of the page that is open. */
    var opensView: () -> Unit = {
        cockpit.scene = 0xFF
        cockpit.isLive = true
    }

    /**
     * What entry 3 of module 3 does besides drawing. [isHidden]: whether something is in the way of the camera outside. Yes: the
     * game is over.
     */
    fun pass(isHidden: () -> Boolean): Boolean {
        val ship = state.ship
        when (val now = world.state) {
            Doing.JUMPING -> clouds()
            Doing.LAST_STAGE -> if (runsOut() <= -OurShip.OPEN_SPACE) outside(ship) else isDrawn()
            in NEXT -> {
                if (runsOut() < 0) NEXT.getValue(now).let { (then, time) ->
                    world.state = then
                    world.stageLeft = time
                }
                isDrawn()
            }
            // Only the lower half of the door's word is looked at.
            Doing.OUT -> if (port.door and 0xFF == 0) world.state = Doing.BESIDE
            Doing.UP -> if (port.door and 0xFF == 0) world.state = Doing.LIFTING
            Doing.IN_DOCK, Doing.BERTHED -> {
                if (now == Doing.IN_DOCK) {
                    state.events(DOCKED, ship)
                    state.sounds.endTune()
                    // Who came in a capsule has another ship now.
                    state.ship.flag = 0x4B
                    world.target = 0
                    world.state = Doing.BERTHED
                }
                if (state.preferences.hasBerthSound) state.sounds.loud(Effect.IN_BERTH, QUIET)
                state.ship.order = Order.DOCKED
                isDrawn()
            }
            Doing.AT_REST, Doing.IN_BERTH, Doing.TOUCHED_DOWN, Doing.LANDED -> comesToRest(ship, now)
            Doing.GONE -> return !remains(isHidden)
        }
        return false
    }

    private fun runsOut(): Int {
        world.stageLeft -= world.step
        return world.stageLeft
    }

    /** Drawing a stage takes away the wish for a clean background. */
    private fun isDrawn() { if (cockpit.isOpen) world.keepsView = true }

    private fun clouds() {
        val left = world.stageLeft.toUInt().toLong() - world.stepGone
        if (left < 0) return jumps.arrive()
        world.stageLeft = left.toInt()
        if (cockpit.isOpen && world.look != Look.AHEAD && world.look != Look.REAR) world.look = Look.AHEAD
    }

    /** el2m03:2219 and 21fe: once in the berth, or on the ground away from any port. */
    private fun comesToRest(ship: SpaceObject, now: Int) {
        if (now == Doing.AT_REST) {
            state.events(DOCKED, ship)
            world.state = Doing.IN_BERTH
            cockpit.mayGo = 0
            berths.door(port, Door.SHUT)
            state.sounds.endTune()
        } else if (now == Doing.TOUCHED_DOWN) {
            state.events(LANDED, ship)
            world.state = Doing.LANDED
            cockpit.hasNoBerth = true
            cockpit.mayGo = 1
        }
        if (now == Doing.AT_REST || now == Doing.TOUCHED_DOWN) {
            ourShip.stop(state.ship)
            cockpit.isEngineOff = false
        }
        state.ship.order = Order.DOCKED
        if (cockpit.isOpen && world.outsideUp and 0x8000 != 0) world.outsideUp = 0
    }

    /** el2m03:2dc8: out of the station; the last picture of the way still follows. ORIGINAL BUG: on the ground only the low halves of the place are taken from the port. */
    private fun outside(ship: SpaceObject) {
        val station = port
        state.sounds.effect(Effect.GATE)
        state.sounds.effect(Effect.STOPS)
        ship.order = 0
        if (station.traits and Trait.ON_THE_GROUND != 0) {
            world.state = Doing.UP
            station.bytes.copyInto(ship.bytes, 0x2C, 0x2C, 0x38)
            station.bytes.copyInto(ship.bytes, 0, 0, 0x12)
            laws.square(ship)
            ourShip.stop(ship)
        } else {
            world.state = Doing.OUT
            ship.time = state.now
            ship.putPlaces(0x2C, longArrayOf(0, 0, OurShip.OPEN_SPACE.toLong()))
            ship.placedAt = 0
            ourShip.stop(ship)
            ship.put16s(0, intArrayOf(0x7F00, 0, 0, 0, 0x7F00, 0, 0, 0, 0x7F00))
            cockpit.speedSet = SPEED_OUTSIDE
        }
        ship.turning = 0xFF
        cockpit.pointerBefore = cockpit.pointer
        station.put8(Berths.DOOR, Door.OPENING)
        station.door = 0xFFFF
        contact.touching(ship, isHard = false)
        world.keepsView = false
    }

    // ------------------------------------------------------------- the end

    /** el2m03:396f, entry 11: something was hit, or is gone: the target, or we. */
    override fun told(slot: Int, isGone: Boolean) {
        val isOurs = state.isOurs(slot)
        if (!isGone) {
            if (isOurs) cockpit.hullShownFor = 0x1E
        } else if (slot == world.target) {
            world.target = 0
            if (isOurs) return isLost()
            if (world.state == Doing.AUTOPILOT) world.state = Doing.BY_HAND
            state.say(TARGET_LOST)
        } else if (isOurs) isLost()
    }

    /** el2m03:39b4: the view turns to what is left of the ship, or from the capsule. */
    private fun isLost() {
        if (world.state == Doing.GONE) return
        if (!cockpit.isOpen) opensView()
        state.sounds.effect(Effect.WRECK)
        if (capsule.escape()) return
        world.state = Doing.GONE
        for (thing in state.things) if (isOurCloud(thing)) {
            state.ourShip = thing
            break
        }
        (state.ourShip ?: state.ship).let { remains -> remains.put16s(0, remains.axes.map { 0x7F00 * it shl 1 shr 16 }.toIntArray()) }
        world.look = Look.OUTSIDE
        world.outsideAway = 0xF9000000.toInt()
        state.normalSpeed()
        world.titled = false
        world.stageLeft = AFTER_THE_END
        cockpit.isLive = false
        state.loop.hasNoKeys = true
        state.loop.hasNoPointer = true
        state.sounds.effect(Effect.WRECK)
    }

    private fun isOurCloud(thing: SpaceObject) = thing.flag != 0 && thing.flag and State.PASSING == 0 && thing.mover == ANOTHERS &&
        thing.owner == Damage.PLAYERS && thing.model == Damage.CLOUD

    /** el2m03:3a8f: the camera goes round what is left, and jumps on where something is in its way. No: that was all. */
    internal fun remains(isHidden: () -> Boolean): Boolean {
        val left = world.stageLeft.toUInt().toLong() - world.step.toUInt().toLong()
        if (left < 0) return false
        world.stageLeft = left.toInt()
        world.outsideAcross += world.step ushr 2
        for (more in intArrayOf(0x2000, 0x6000, 0x1000)) {
            if (!isHidden()) break
            world.outsideAcross += more
        }
        return true
    }

    private companion object {
        const val DOCKED = 5
        const val LANDED = 0x0E
        const val TARGET_LOST = 0x98AB
        const val AFTER_THE_END = 0x3CAE6
        const val QUIET = 8
        const val SPEED_OUTSIDE = 0x0B5D

        /** What follows each stage, and for how long. */
        val NEXT = mapOf(
            0x18 to (0x1C to 0x18000), 0x1C to (0x20 to 0x1FFFF), 0x20 to (0x24 to 0x1FFFF), 0x24 to (0x28 to 0x1FFFF), 0x28 to (0x2C to 0x1FFFF),
            0x2C to (0x30 to 0x17530), 0x30 to (Doing.IN_DOCK to 0x1FFFF),
            Doing.WAY_OUT to (0x38 to 0x1FFFF), 0x38 to (0x3C to 0x1FFFF), 0x3C to (0x40 to 0x1FFFF), 0x40 to (Doing.LAST_STAGE to 0x18000),
        )
    }
}
