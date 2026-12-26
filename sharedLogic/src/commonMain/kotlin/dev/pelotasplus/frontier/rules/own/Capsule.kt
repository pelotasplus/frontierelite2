package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.draw.view.plus
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.trade.Machines

/** The way out of a ship that breaks up. */
class Capsule(private val state: State, private val middle: Middle, private val machines: Machines) {
    private val world = state.world

    /** DS:07dc: the thing that moved last. */
    var moved = 0

    /**
     * el2m03:31a6. No: there is none, or no room among the things. ORIGINAL BUG: the capsule is a copy of the thing that moved last.
     * That is our ship, but not in a dock in space: there it is a station or a planet, and the capsule starts at its place.
     */
    fun escape(): Boolean {
        val old = state.ship
        if (old.fitted ushr FITTED and 1 == 0) return false
        val like = if (world.state == Doing.BERTHED && moved != 0) state.things[moved] else old
        val new = state.add(0x4F, like, MODEL) ?: return false
        old.owner = ABANDONED
        old.push = IntArray(3)
        new.owner = 0xFF
        state.ourShip = new
        world.ship = new.number
        old.mover = ANOTHERS
        old.order = Order.DRIFTING
        world.state = Doing.LIFTING
        world.look = 0
        state.hold.empty((state.ourShip ?: new).room)
        new.fitted = AUTOPILOT_AND_AIR
        new.broken = 0
        new.put32(0xA8, 0)
        new.put32(0xAC, 0)
        new.put32(0xB0, 0)
        new.shield = 0
        new.shieldMost = 0
        state.cockpit.handsWanted = 0
        state.cockpit.hands = 0
        state.status.clients = 0
        state.status.wagesOwed = 0
        state.status.next = 0
        new.tank = A_TONNE
        new.putPlaces(0x2C, new.place + new.column(UP).let { up -> LongArray(3) { up[it].toLong() } })
        machines.noneLeft()
        middle.weapons()
        state.law.policeOut = 0
        state.law.isPoliceCalled = false
        return true
    }

    companion object {
        const val MODEL = 0x12
        private const val FITTED = 0x1B
        private const val AUTOPILOT_AND_AIR = 0x40200000
        private const val A_TONNE = 0x20000000
        private const val ABANDONED = 1
    }
}
