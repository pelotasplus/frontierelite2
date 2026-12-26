package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Door
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Who sees an offence and what comes of it, worked out by hand; on Wasm too. */
class WitnessTest {
    private val state = Made.state().also { state ->
        state.world.ship = 3
        state.things[3].flag = 0x4F
        state.things[3].mover = 3
    }
    private val law = state.law
    private val police = Rules(state, Scenery(Made.program)).police

    private fun thing(slot: Int, mover: Int, far: Int): SpaceObject = state.things[slot].also {
        it.flag = 0x4F
        it.mover = mover
        it.farness = far
    }

    private fun station(far: Int, slot: Int = 9) = thing(slot, A_BODY, far).also { it.traits = Trait.STATION }
    private fun policeman(far: Int) = thing(20, ANOTHERS, far).also { it.owner = 0x0A }
    private fun seen(times: Int = 200) = (1..times).count { police.note(SHOT) }

    @Test fun nobodyNear() {
        assertEquals(0, seen())
        station(NEAR + 7)
        assertEquals(0, seen())
        assertEquals(0 to 0, law.fine to state.said.size)
        assertFalse(law.isPoliceCalled)
    }

    @Test fun nearEnough() {
        val port = station(NEAR)
        assertEquals(200, seen())
        assertEquals(200 * 700, law.fine)
        assertEquals(port.slot, state.cockpit.speaker)
        assertEquals(port.slot, state.policeStation?.slot)
        assertEquals(listOf(0x9E00, 0x9E01), state.said.take(2).map { it.text })
        assertEquals(0x9E05 to 70, state.said.first().values.let { it.b to it.c })
        assertTrue(law.isPoliceCalled)
    }

    /** A little further away it is a matter of luck: two of eight, or all but one. */
    @Test fun nowAndThen() {
        station(NEAR + 5)
        assertTrue(seen(800) in 140..260)
        state.things[9].farness = NEAR + 1
        assertTrue(seen(800) in 540..660)
    }

    /** With a reach above 32h always, and a thing at -1 is nearer than one at 0. */
    @Test fun fromEverywhere() {
        station(0x7E)
        assertTrue((1..100).all { police.note(PERMIT) })
        station(-1, 10)
        police.note(PERMIT)
        assertEquals(10, state.policeStation?.slot)
    }

    /** The police see it, but only a station writes it down, however far away it is. */
    @Test fun aPoliceShipAlone() {
        policeman(0)
        assertEquals(0, seen())
        station(NEAR + 60)
        assertEquals(200, seen())
        state.things[20].owner = 5
        assertEquals(0, seen())
    }

    @Test fun aSystemWithMorePolice() {
        station(NEAR + 7)
        state.here.police = 7
        assertEquals(200, seen())
    }

    @Test fun theLargestFine() {
        station(0)
        law.fine = Int.MAX_VALUE - 700
        seen(1)
        assertEquals(Int.MAX_VALUE, law.fine)
        // It would pass 31 bits, and is left out.
        seen(1)
        assertEquals(Int.MAX_VALUE, law.fine)
        law.fine = Int.MAX_VALUE - 699
        seen(1)
        assertEquals(Int.MAX_VALUE - 699, law.fine)
    }

    @Test fun points() {
        station(0)
        law.allegiance = 2
        law.records[2] = 0xFFFF - 10
        val points = (1..3).map { seen(1); law.records[2] and 0xFFFF }
        assertEquals(listOf(0xFFFE, 0xFFFF, 0xFFFF), points)
        assertEquals(1 shl SHOT, state.status.offences[2])
        assertEquals(0, law.records[0])
    }

    /** What the station speaks of itself needs no witness, and calls nobody. */
    @Test fun withoutAWitness() {
        assertTrue(police.note(UNCLEARED, station(0x7F)))
        assertEquals(500, law.fine)
        assertFalse(law.isPoliceCalled)
    }

    private fun called(left: Int) = station(0).also {
        it.put16(LEFT, left)
        state.policeStation = it
        law.isPoliceCalled = true
    }

    /** There are only so many places for things: then nobody comes, and the station keeps him in its count. */
    @Test fun aPolicemanWithoutRoom() {
        val port = called(2)
        for (thing in state.things) if (thing.flag == 0) thing.flag = 0x4F
        val before = state.things.map { it.mover }
        police.comes()
        assertEquals(before, state.things.map { it.mover })
        assertEquals(2, port.u16(LEFT))
        assertEquals(1 to Door.OPENING, law.policeOut to port.u8(Berths.DOOR))
    }

    /** A saved game may hold anything there. */
    @Test fun aStationThatIsNowhere() {
        called(4)
        state.policeStation = null
        police.comes()
        law.policeOut = 1
        police.counts()
        assertEquals(1, law.policeOut)
    }

    @Test fun nobodyIsLeft() {
        val port = called(0)
        police.comes()
        assertFalse(law.isPoliceCalled)
        assertEquals(Door.SHUTTING, port.u8(Berths.DOOR))
    }

    private companion object {
        const val SHOT = 3
        const val UNCLEARED = 1
        const val PERMIT = 9
        /** The reach of [SHOT] in the tables that are made here. */
        const val NEAR = 11
        const val LEFT = 0xB2
    }
}
