package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*

/** el2m03:396f, entry 11: our ship, and the one we aim at, hear that something was hit or is gone. */
interface Lost {
    fun told(slot: Int, isGone: Boolean)
}

/** el2m17:0b17, entry 11: a mining machine is gone. */
fun interface Wrecked {
    fun isGone(thing: SpaceObject)
}

/** What follows when something is hit or gone, for all that had to do with it. */
class Endings(private val state: State, private val berths: Berths) {
    /** Our ship; its rules come later than these. */
    lateinit var lost: Lost
    var wrecked = Wrecked { }

    /** main:08ba and 08d2: it is gone, [by] the ship in that slot, and the others are told. */
    fun vanish(thing: SpaceObject, by: Int = 0) {
        // For one that may be dropped for another the original leaves four bytes too many on the stack and goes astray.
        if (thing.flag and State.PASSING != 0) return state.remove(thing)
        lost.told(thing.number, true)
        val told = if (thing.owner == A_TARGET) targetIsGone(thing, by) else thing.number
        for (other in state.things.reversed()) {
            if (other.flag != 0 && other.flag and State.PASSING == 0 && other.mover == ANOTHERS) isGone(other, thing, told)
        }
        wrecked.isGone(thing)
        state.remove(thing)
    }

    /**
     * el2m11:151d: what a contract wants dead. ORIGINAL BUG: it loses the number of what is gone. The ships then hear of another:
     * of the one who did it, or, when that is the player with contracts, a byte of the registration or of + 0eeh.
     */
    private fun targetIsGone(thing: SpaceObject, by: Int): Int {
        val contracts = state.contracts
        if (!state.isOurs(by) || contracts.count <= 0) return by
        for (n in 0..<contracts.count) if (contracts.plate(n) == thing.i32(0x76).rotateLeft(16)) {
            contracts.end(n, thing.u8(0xEE))
            return thing.u8(0xEE)
        }
        return thing.u8(0x78)
    }

    /** el2m11:2448, by what the ship was about to do. */
    private fun isGone(ship: SpaceObject, gone: SpaceObject, slot: Int) {
        when (ship.order) {
            Order.FOLLOW, Order.CHASE, Order.CLOSE, Order.PASS_BY, Order.NEW_AIM -> if (ship.goal == slot) {
                if (ship.owner == POLICE) {
                    state.law.policeOut = 0
                    state.law.isPoliceCalled = false
                }
                goesHome(ship)
            }
            Order.SHAKE_OFF -> if (ship.goal == slot) {
                ship.goal = gone.goalInTheEnd
                if (ship.goal != 0) ship.order = Order.NEW_AIM else goesHome(ship)
            }
            Order.MISSILE, Order.MINE -> {
                if (ship.goal == slot) ship.put16(0x74, LAST_MOMENT)
                if (ship.goalInTheEnd == slot) ship.goalInTheEnd = 0
            }
        }
    }

    /** el2m11:1eb8: to some port, or away. */
    internal fun goesHome(ship: SpaceObject) {
        val port = anyPort() ?: return vanish(ship)
        ship.goalInTheEnd = port.number
        ship.order = Order.START
    }

    /** el2m11:0d89: one of the places to dock at. */
    internal fun anyPort(): SpaceObject? = state.ports.count.let { if (it == 0) null else state.things[state.ports.slot(state.dice.below(it))] }

    /**
     * Something was hit [by] the ship in that slot. Another ship dodges when it fights (el2m11:2431), else it turns on the one
     * who did it, or, when it rests in a dock, gets ready to leave.
     */
    fun shot(thing: SpaceObject, by: Int) {
        lost.told(thing.number, false)
        if (thing.mover != ANOTHERS) return
        val now = thing.order
        when (now) {
            Order.FOLLOW, Order.CHASE, Order.CLOSE, Order.PASS_BY, Order.NEW_AIM, Order.DELIVER -> {
                thing.put16(0x88, thing.u16(0x88) + (state.dice.raw().toShort().toInt() shr 6))
                thing.order = Order.CLOSE
            }
            Order.ASK_OUT -> {
                thing.flag = 0x4F
                thing.order = Order.WAIT_DOOR
            }
            in SCARED -> {
                when (now) {
                    Order.DOCKED -> {
                        if (thing.owner == A_TARGET) thing.put8(0xEE, 0x40)
                        thing.order = Order.ASK_OUT
                        thing.time = state.now
                    }
                    Order.FLY, Order.LEAVE, Order.START -> {
                        if (now == Order.LEAVE) berths.leave(state.things[thing.goal], thing.number)
                        thing.goal = by
                        thing.order = Order.FOLLOW
                    }
                }
                if (state.isOurs(by) && !state.notes.hasAttacked) {
                    state.notes.hasAttacked = true
                    state.offences(ATTACK, null)
                }
            }
        }
    }

    private companion object {
        const val A_TARGET = 0x0C
        const val POLICE = 0x0A
        const val LAST_MOMENT = 0x3C
        const val ATTACK = 0x0A
        val SCARED = setOf(Order.FLY, Order.WAIT_BESIDE, Order.LEAVE, Order.START, Order.STILL_1, Order.STILL_2, Order.STILL_3, Order.LAST_WAY, Order.DOCKED)
    }
}
