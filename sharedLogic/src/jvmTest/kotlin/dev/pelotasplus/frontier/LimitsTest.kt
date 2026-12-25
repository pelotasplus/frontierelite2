package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Berths
import dev.pelotasplus.frontier.rules.ships.Reach
import kotlin.test.Test
import kotlin.test.assertEquals

/** Limits that no recorded case lies on, worked out by hand from the original's instructions. */
class LimitsTest {
    private val state = State.of(Original.program)

    /** el2m16:01c4: the division is rounded down and one more tonne is taken, also where it comes out even. */
    @Test fun aJumpWhoseFuelIsAWholeNumber() {
        val ship = state.things[5]
        // 30 tonnes with a drive of class 7: 30 * 6667 is 10 * 4e21h.
        ship.put16(0x5A, 120)
        ship.drive = 7
        val reach = Reach(state, Recorded.scenery.galaxy)
        assertEquals(30, state.mass(ship.model))
        assertEquals(listOf(10, 11, 11), listOf(6666, 6667, 6668).map { reach.measure(ship, it).fuel })
    }

    /** el2m07:15c3: from the highest down, the first that is free or its own. */
    @Test fun theLowestBerthIsItsOwnToo() {
        val station = SpaceObject(ByteArray(SpaceObject.SIZE), 9, 0x4F)
        station.put16(LAST, 3)
        for (berth in 1..3) station.put8(WHO + berth, 20 + berth)
        val berths = Berths(state)
        station.put8(WHO, 5)
        assertEquals(listOf(0, null, 2), listOf(5, 6, 22).map { berths.take(station, it) })
        station.put8(WHO + 1, 0)
        assertEquals(1, berths.take(station, 5))
        assertEquals(5, station.u8(WHO + 1))
    }

    private companion object {
        const val LAST = 0xA4
        const val WHO = 0xA6
    }
}
