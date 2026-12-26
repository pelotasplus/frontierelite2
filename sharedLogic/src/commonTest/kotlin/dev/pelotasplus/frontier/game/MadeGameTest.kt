package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.Made.standAt
import dev.pelotasplus.frontier.data.sha1
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.screens.Input
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Without the game's files, so on every platform: the same keys make the same flight, bit for bit. */
class MadeGameTest {
    private object Nothing : Screens {
        override fun opens(key: Int) = false
        override fun key(key: Int) = false
    }

    private fun flown(seed: Int): String {
        val dice = Random(seed)
        val rules = Rules(Made.state(), Scenery(Made.program))
        val state = rules.state
        val sun = state.things[114]
        sun.flag = 0x11
        sun.mover = 1
        sun.put16(0x5A, Made.MODEL)
        sun.put16(0x7A, 0x5000)
        sun.put16(0x7C, 40)
        val ship = state.things[100]
        ship.flag = 0x4F
        ship.mover = 3
        ship.put16(0x5A, Made.MODEL)
        ship.space = 114
        ship.standAt(dice.nextLong(1L shl 40), 1L shl 41, -(1L shl 39))
        state.world.ship = 100
        state.ourShip = ship
        state.world.station = sun
        state.cockpit.isLive = true
        state.time.set(TimeWords.NORMAL, 0)
        state.time.due = Long.MAX_VALUE
        for (key in 0..0xFF) state.world.data[0x8708 + key] = 0x80.toByte()
        val game = Game(rules, Nothing)
        repeat(1000) {
            val keys = if (dice.nextInt(8) == 0) listOf(KEYS.random(dice)) else emptyList()
            if (dice.nextInt(10) == 0) state.world.data[0x8708 + dice.nextInt(0x100)] = if (dice.nextBoolean()) 0 else 0x80.toByte()
            if (dice.nextInt(10) == 0) for (at in 0x5BFB..0x5BFE) state.world.data[at] = dice.nextInt(0x100).toByte()
            game.pass(Input(keys = keys), 1 + dice.nextInt(4))
        }
        assertEquals(Doing.BY_HAND, state.world.state)
        assertTrue(ship.speed.any { it != 0 }, "It never flew")
        return sha1(state.snapshot())
    }

    @Test fun keysByChance() {
        assertEquals(listOf("c6f6851140de784d46430dbb07a60b9719ae60a6", "70e7f6227502cd5cb62203e6c2f7841300ee6083"), listOf(flown(1), flown(2)))
    }

    private companion object {
        /** The engines, the wheels, the names, the five paces of time, and some that mean nothing here. */
        val KEYS = listOf(0xF7, 0xF9, 0xFA, 0xC1, 0xC2, 0xC3, 0xC4, 0x20, 0x41)
    }
}
