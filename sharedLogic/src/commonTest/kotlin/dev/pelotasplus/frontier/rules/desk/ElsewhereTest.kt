package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.game.Rules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The system of a contract, where there is nothing in it; on Wasm too. */
class ElsewhereTest {
    private val state = Made.state()
    private val scenery = Scenery(Made.program)
    private val elsewhere = Rules(state, scenery).elsewhere

    @Test fun noStarThere() {
        val before = state.system.kept()
        assertNull(elsewhere.port(NOWHERE, 7))
        assertNull(elsewhere.base(NOWHERE, 7))
        assertNull(elsewhere.target)
        assertEquals(before.toList(), state.system.kept().toList())
    }

    @Test fun nobodyThere() {
        val things = state.things.map { it.bytes.copyOf().toList() to it.flag }
        // Any star of the first squares: of the tables made here none has a port.
        for (star in 0..40) {
            assertNull(elsewhere.port(star, 7))
            assertNull(elsewhere.base(star, 7))
        }
        assertEquals(things, state.things.map { it.bytes.toList() to it.flag })
    }

    private companion object {
        const val NOWHERE = 0x3F
    }
}
