package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.Rules
import dev.pelotasplus.frontier.rules.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Who flies with us and what we agreed to, where a list ends or nothing is there; worked out by hand, on Wasm too. */
class RosterTest {
    private val state = Made.state().also { state ->
        state.world.ship = 3
        state.things[3].flag = 0x4F
        state.things[3].mover = 3
        state.here.star = HERE
        state.world.day = TODAY
    }
    private val rules = Rules(state, Scenery(Made.program))
    private val roster = rules.roster
    private val missions = rules.missions
    private val careers = rules.careers
    private val texts get() = state.said.map { it.text }.also { state.said.clear() }

    private fun parcel(star: Int = HERE, date: Int = TODAY + 9, pay: Int = 100, seed: Int = 77) = roster.take(star, date, pay, A_PARCEL, seed)
    private fun full() { for (thing in state.things) if (thing.flag == 0) thing.flag = 0x4F }

    @Test fun theFiftyNinthIsTheLast() {
        repeat(58) { parcel(star = it) }
        assertFalse(roster.isFull)
        parcel(star = 58)
        assertTrue(roster.isFull)
        assertEquals(List(59) { it }, List(59) { state.status.client(it).i32(4) })
        // The byte behind the list is the page that is open.
        assertEquals(0, state.status.page)
        roster.remove(0)
        assertEquals(List(58) { it + 1 }, List(58) { state.status.client(it).i32(4) })
    }

    @Test fun tenCallsBetweenTwo() {
        repeat(2) { parcel() }
        careers.event(DOCKED)
        assertTrue(state.status.isSettling)
        repeat(10) { careers.settle() }
        assertEquals(2, state.status.clients)
        careers.settle()
        assertEquals(1, state.status.clients)
        assertEquals(1000, state.career.money)
        repeat(10) { careers.settle() }
        assertEquals(1, state.status.clients)
        careers.settle()
        assertEquals(0, state.status.clients)
        assertTrue(state.status.isSettling)
        repeat(11) { careers.settle() }
        assertFalse(state.status.isSettling)
        assertEquals(2000, state.career.money)
        assertEquals(listOf(0x9C31, 0x9C31), texts)
    }

    /** The list has 16 bits for it. */
    @Test fun morePayThanThereIsRoomFor() {
        parcel(pay = 65536 + 5)
        careers.settle()
        assertEquals(50, state.career.money)
    }

    @Test fun oneReminderADay() {
        repeat(3) { parcel(star = 1, date = TODAY - 1) }
        careers.event(A_DAY)
        assertEquals(listOf(0x9C33), texts)
        assertEquals(-2, state.career.reputation)
        repeat(4) { careers.event(A_DAY) }
        assertEquals(listOf(0x9C33, 0x9C33), texts)
        assertEquals(-6, state.career.reputation)
    }

    /** ORIGINAL BUG: any money pays all of the debt. */
    @Test fun theDebt() {
        rules.crew.hire(5, 100)
        rules.crew.payDay()
        assertEquals(0 to 100, state.career.money to state.status.wagesOwed)
        state.career.money = 130
        rules.crew.payDay()
        assertEquals(0 to 0, state.career.money to state.status.wagesOwed)
    }

    @Test fun withoutRoom() {
        full()
        val before = state.things.map { it.flag to it.mover }
        val port = state.things[9].also { it.traits = Trait.STATION }
        rules.traffic.pursuer(1, 5)
        rules.traffic.victim(port, Made.MODEL, 5, TODAY)
        (NAME + 0).copyInto(port.bytes, 0xF6)
        missions.take(0x13, HERE, TODAY + 5, 0, 10, null, NAME)
        missions.appear()
        port.farness = 0
        repeat(200) { missions.leavesBase(9) }
        assertEquals(before, state.things.map { it.flag to it.mover })
        assertEquals(0, state.contracts[0].u8(0x0E))
    }

    @Test fun aPlaceThatIsNotHere() {
        missions.take(0x13, HERE, TODAY + 5, 0, 10, null, NAME)
        missions.take(0x00, HERE, TODAY + 5, 0, 10, Made.MODEL, NAME)
        missions.appear()
        assertEquals(1, state.things.count { it.flag != 0 })
        // And in another system nothing is looked for at all.
        (NAME + 0).copyInto(state.things[9].bytes, 0xF6)
        state.things[9].flag = 0x0F
        state.here.star = HERE + 1
        missions.appear()
        assertEquals(2, state.things.count { it.flag != 0 })
    }

    @Test fun sixContracts() {
        repeat(5) { missions.take(1, 1, TODAY, 0, 10, 2, NAME) }
        assertFalse(missions.isFull)
        missions.take(1, 1, TODAY, 0, 70000, 2, ByteArray(30) { 65 })
        assertTrue(missions.isFull)
        val last = state.contracts[5]
        assertEquals(listOf(70000 and 0xFFFF, HERE), listOf(last.u16(0x10), last.i32(0x26)))
        // Behind the list is how many hands the ship can take.
        assertEquals(0, state.cockpit.handsWanted)
    }

    private companion object {
        const val HERE = 0x1234
        const val TODAY = 1_170_000
        const val A_PARCEL = 0x1C
        const val DOCKED = 5
        const val A_DAY = 0x0F
        val NAME = "Somewhere".encodeToByteArray()
    }
}
