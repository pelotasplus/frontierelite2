package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Missiles
import dev.pelotasplus.frontier.rules.trade.Days

/** Key D: what is at hand, a mining machine or the camera; their rules come later than these. */
fun interface AtHand {
    fun use()
}

/** What the player orders. */
class Orders(
    private val state: State, private val berths: Berths, private val ourShip: OurShip, private val middle: Middle, private val messages: Messages, private val days: Days,
    private val missiles: Missiles, private val capsule: Capsule,
) {
    private val world = state.world
    private val cockpit = state.cockpit
    private val port get() = checkNotNull(world.station)

    lateinit var jumps: Jumps
    var atHand = AtHand { }
    private val isCrewMissing get() = cockpit.hands != cockpit.handsWanted

    /** The view comes instead of the desk. */
    var opensView: () -> Unit = {}

    /** el2m03:27e8. No: the key is for somebody else. */
    fun take(key: Int): Boolean {
        when (key) {
            MIDDLE -> {
                messages.left = 0
                if (state.ship.fitted ushr SCANNER and 1 != 0 && cockpit.areWeaponsShown) middle.scanner() else middle.weapons()
            }
            MISSILE -> launch()
            DISTURB -> missiles.disturb(state.ship)
            ESCAPE -> capsule.escape()
            BOMB -> missiles.bomb(state.ship)
            in FIRST_PYLON..LAST_PYLON -> {
                val pylon = key - FIRST_PYLON + 1
                cockpit.armed = if (cockpit.armed == pylon) 0 else pylon
                middle.weapons()
            }
            AT_HAND -> atHand.use()
            SCAN -> cockpit.isTargetScanned = !cockpit.isTargetScanned
            CLOUD -> cockpit.isCloudRead = !cockpit.isCloudRead
            else -> return cockpit.isOpen && takeInView(key)
        }
        if (key != MIDDLE) button()
        return true
    }

    private fun button() = state.sounds.effect(Effect.BUTTON)

    /** el2m03:315e: what hangs on the chosen pylon; then none is chosen. Without a target the choice stays. */
    private fun launch() {
        val pylon = cockpit.armed
        if (pylon == 0) return
        if (world.target == 0) return state.say(NO_TARGET)
        cockpit.armed = 0
        missiles.launch(state.ship, pylon, world.target)
    }

    private fun takeInView(key: Int): Boolean {
        when (key) {
            NAMES -> {
                cockpit.areNamesShown = !cockpit.areNamesShown
                button()
            }
            WHEELS -> {
                if (state.ship.order != Order.DOCKED) {
                    cockpit.areWheelsUp = !cockpit.areWheelsUp
                    state.notes.isWarnedOfWheels = false
                    state.sounds.effect(Effect.WHEELS)
                }
                button()
            }
            JUMP -> jumps.start(isForced = cockpit.isHeld(Cockpit.ALT))
            ENGINE -> if (engine(state.ship)) button()
            else -> return false
        }
        return true
    }

    /** Engines on and off, the start from a berth or the ground, and the autopilot. No: the key does nothing now. */
    private fun engine(ship: SpaceObject): Boolean {
        when (val now = world.state) {
            in Doing.IN_DOCK..<Doing.AT_REST -> return false
            in Doing.AT_REST..0xFF -> {
                if (now == Doing.IN_BERTH) {
                    if (isCrewMissing) return false.also { state.say(NO_CREW) }
                    if (cockpit.mayGo == 0) {
                        state.offences(WITHOUT_LEAVE, port)
                        if (state.law.fine.toUInt() > A_LARGE_FINE) state.offences(FLED, port)
                    }
                }
                world.state = Doing.LIFTING
                state.notes.isMachineNear = false
                ship.order = 0
            }
            Doing.LIFTING -> {
                world.state = Doing.BESIDE
                ship.order = 0
            }
            Doing.AUTOPILOT -> byHandAgain()
            else -> {
                cockpit.isEngineOff = !cockpit.isEngineOff
                if (cockpit.isEngineOff) return true
                ship.goalInTheEnd = world.target
                if (world.target == 0 || ship.fitted ushr AUTOPILOT and 1 == 0) return true.also { byHandAgain() }
                if (now == Doing.BESIDE) ourShip.leaves(ship)
                world.state = Doing.AUTOPILOT
                ship.order = Order.START
            }
        }
        return true
    }

    private fun byHandAgain() {
        cockpit.speedSet = cockpit.speed
        world.state = Doing.BY_HAND
    }

    /** el2m12:1763: the start is asked for. Who has a fine to pay goes to prison instead: yes. */
    fun mayStart(): Boolean {
        if (state.law.fine != 0) return days.prison()
        val ship = state.ship
        val station = port
        fun no(text: Int): Boolean = false.also { state.sayFrom(station, text, isSlowing = false) }
        if (ship.drive == 0) return no(NO_DRIVE)
        if (isCrewMissing) return no(NO_CREW)
        if (!berths.openDoor(station, ship.number)) return no(WAIT)
        if (station.traits and Trait.INSIDE == 0) {
            world.state = Doing.WAY_OUT
            world.stageLeft = START_TIME
        }
        cockpit.mayGo = 1
        cockpit.hasNoBerth = false
        state.events(STARTS, ship)
        station.flag = 0x4F
        opensView()
        return no(GO)
    }

    /** el2m12:14ec: a [station] is asked for a berth; the old one is given back first. */
    fun askToDock(station: SpaceObject) {
        if ((world.state == Doing.BESIDE || world.state == Doing.LIFTING) && !cockpit.hasNoBerth) berths.leave(port, world.ship)
        if (berths.clearance(state.ourShip ?: state.ship, station) == null) return
        ourShip.isAt(station)
        cockpit.warning = 0
    }

    private companion object {
        const val MIDDLE = 0xF5
        const val MISSILE = 0x6D
        const val DISTURB = 0x65
        const val ESCAPE = 0x78
        const val BOMB = 0x62
        const val FIRST_PYLON = 0x10
        const val LAST_PYLON = 0x17
        const val AT_HAND = 0x64
        const val SCAN = 0x72
        const val CLOUD = 0x2F
        const val NAMES = 0xFA
        const val WHEELS = 0xF9
        const val JUMP = 0xF8
        const val ENGINE = 0xF7

        const val SCANNER = 0x12
        const val AUTOPILOT = 0x15
        const val WITHOUT_LEAVE = 1
        const val FLED = 2
        const val A_LARGE_FINE = 0x1388u
        const val STARTS = 7
        const val START_TIME = 0x17530
        const val NO_TARGET = 0x98AA
        const val NO_DRIVE = 0x98A9
        const val NO_CREW = 0x9921
        const val GO = 0x98A4
        const val WAIT = 0x98A0
    }
}
