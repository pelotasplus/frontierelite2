package dev.pelotasplus.frontier.rules.ships

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.view.Ray
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.flight.Contact
import dev.pelotasplus.frontier.rules.flight.Laws
import kotlin.test.Test
import kotlin.test.assertEquals

/** The limits of the guns, worked out by hand; on Wasm too. */
class GunsLimitsTest {
    private val state = Made.state()
    private val laws = Laws(state)
    private val contact = Contact(state, laws)
    private val upkeep = Upkeep(state, laws)
    private val endings = Endings(state, Berths(state))
    private val loose = Loose(state, laws, contact, upkeep, endings)
    private val guns = Guns(state, Ray(state.world, state.numbers, state.shapes), contact, loose, upkeep, Damage(state, loose, endings))
    private val ship: SpaceObject = state.things[9].also {
        it.flag = 0x4F
        it.kind = Made.MODEL
        it.tank = 0x20000000
        state.world.ship = 3
    }

    private fun shot(gun: Int, heat: Int = 0, step: Int = 100): Int {
        state.world.step = step
        ship.put8(0xA8, gun)
        ship.heat = heat
        ship.reload = 0
        guns.fire(ship, 0)
        return ship.reload
    }

    @Test fun tooHot() {
        assertEquals(0xFFFF, shot(MINING, heat = 0xF000))
        assertEquals(0, shot(MINING, heat = 0xF001))
    }

    @Test fun anEmptyTank() {
        ship.tank = 0
        assertEquals(0, shot(MINING))
    }

    @Test fun shotsOfAStep() {
        fun force(step: Int): Int {
            state.world.step = step
            return guns.force(ship, MINING)
        }
        assertEquals(listOf(1500, 1500, 1500, 3000), listOf(1, 0xFFFE, 0xFFFF, 2 * 0xFFFF).map(::force))
        // ORIGINAL BUG: 44 shots in one step are 66,000 and count as 464.
        assertEquals(464, force(44 * 0xFFFF))
    }

    @Test fun aBurningGun() {
        state.world.step = 0x7F
        assertEquals(0, guns.force(ship, BEAM))
        state.world.step = 0x80
        assertEquals(1, guns.force(ship, BEAM))
        ship.heat = 0xFFFE
        guns.force(ship, BEAM)
        assertEquals(0xFFFF, ship.heat)
    }

    private companion object {
        const val MINING = 0x9A
        const val BEAM = 0xA1
    }
}
