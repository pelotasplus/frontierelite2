package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.Made.standAt
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.trade.Machines
import kotlin.test.Test
import kotlin.test.assertEquals

/** Machines that dig, where there is no room for them or for what they dug; worked out by hand, on Wasm too. */
class MiningTest {
    private val state = Made.state().also { state ->
        state.world.ship = 3
        state.ourShip = state.things[3]
        state.things[3].let {
            it.flag = 0x4F
            it.mover = 3
            it.space = PLANET
            it.kind = Made.MODEL
            it.standAt(A_LITTLE_ABOVE, A_LITTLE_ABOVE, A_LITTLE_ABOVE)
        }
        state.things[PLANET].let {
            it.flag = 0x1F
            it.kind = Made.MODEL
            it.put32(0x10A, RADIUS)
            it.put16(0xB6, 0x200)
            (NAME + 0).copyInto(it.bytes, 0xF6)
        }
        state.here.star = HERE
        state.world.state = Doing.LANDED
        state.hold.room = 100
    }
    private val rules = Rules(state, Scenery(Made.program))
    private val mining = rules.mining
    private val machines = rules.machines
    private val texts get() = state.said.map { it.text }.also { state.said.clear() }

    private fun standing(): Listed {
        machines.buy()
        mining.setDown()
        state.said.clear()
        state.world.step = 0
        val one = machines[machines.count - 1]
        mining.beside(state.things[one.u8(Machines.OBJECT)])
        return one
    }

    @Test fun withoutRoomForTheMachine() {
        machines.buy()
        for (thing in state.things) if (thing.flag == 0) thing.flag = 0x4F
        mining.setDown()
        assertEquals(listOf(1, 1, 100, 0), listOf(machines.count, state.notes.machinesAboard, state.hold.room, state.said.size))
    }

    @Test fun aFullHopper() {
        val one = standing()
        one.put8(Machines.LEFT, 12)
        repeat(15) { mining.event(A_WEEK) }
        assertEquals(10 to 2, one.u8(Machines.HELD) to one.u8(Machines.LEFT))
        mining.load()
        repeat(5) { mining.event(A_WEEK) }
        assertEquals(2 to 0, one.u8(Machines.HELD) to one.u8(Machines.LEFT))
        assertEquals(10, state.hold.used)
    }

    @Test fun aHoldTooSmall() {
        val one = standing()
        one.put8(Machines.HELD, 8)
        state.hold.used = state.hold.room - 3
        mining.load()
        assertEquals(listOf(0xA210), texts)
        assertEquals(5 to state.hold.room, one.u8(Machines.HELD) to state.hold.used)
    }

    @Test fun theMachineItselfNeedsThirtyTonnes() {
        val one = standing()
        val thing = state.things[one.u8(Machines.OBJECT)]
        state.hold.used = state.hold.room - 29
        mining.load()
        assertEquals(listOf(0x98CC), texts)
        assertEquals(0, thing.order)
        state.hold.used--
        mining.load()
        assertEquals(listOf(0xA20D), texts)
        assertEquals(0xFF, thing.order)
        state.world.step = 4
        val room = state.hold.room
        mining.moves(thing.slot)
        assertEquals(listOf(0xA20E), texts)
        assertEquals(listOf(room - 30, 1, 0), listOf(state.hold.room, state.notes.machinesAboard, thing.flag))
    }

    @Test fun noCamera() {
        state.ship.fitted = 0
        rules.orders.take('d'.code)
        assertEquals(emptyList(), texts)
        state.ship.fitted = 4
        rules.orders.take('d'.code)
        assertEquals(listOf(0x8633), texts)
    }

    @Test fun twoOnOnePlace() {
        standing()
        val other = standing()
        other.put8(Machines.HELD, 4)
        mining.load()
        assertEquals(listOf(0, 0), List(2) { machines[it].u8(Machines.HELD) })
        assertEquals(4, state.hold.used)
    }

    @Test fun anotherStar() {
        val one = standing()
        val slot = one.u8(Machines.OBJECT)
        state.world.target = 0
        mining.aimAt(0)
        assertEquals(slot, state.world.target)
        texts
        state.here.star = HERE + 1
        state.world.target = 0
        mining.event(A_NEW_SYSTEM)
        mining.aimAt(0)
        mining.aimAt(1)
        assertEquals(listOf(0, 0, 0), listOf(one.u8(Machines.OBJECT), state.world.target, texts.size))
    }

    @Test fun backAgain() {
        val one = standing()
        val slot = one.u8(Machines.OBJECT)
        val place = state.things[slot].place.toList()
        for (star in listOf(HERE + 1, HERE)) {
            state.remove(state.things[slot])
            state.things[3].standAt(5, 6, 7)
            state.here.star = star
            mining.event(A_NEW_SYSTEM)
        }
        val thing = state.things[one.u8(Machines.OBJECT)]
        assertEquals(place, thing.place.toList())
        assertEquals(PLANET, thing.space)
        assertEquals(0, state.notes.machinesAboard)
    }

    private companion object {
        const val PLANET = 90
        /** The planet's, and a place outside it that still belongs to it. */
        const val RADIUS = 1_000_000
        const val A_LITTLE_ABOVE = 630_000L
        const val HERE = 0x4321
        const val A_NEW_SYSTEM = 2
        const val A_WEEK = 0x10
        val NAME = "Somewhere".encodeToByteArray()
    }
}
