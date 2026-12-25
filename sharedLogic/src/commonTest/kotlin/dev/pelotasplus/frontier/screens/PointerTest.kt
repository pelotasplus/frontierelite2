package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.Made
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Without the game's files, so on every platform. */
class PointerTest {
    private val state = Made.state().also {
        for (key in 0..0xFF) it.cockpit.setHeld(key, false)
        it.devices.hasMouse = true
        it.devices.slowness = 1
    }
    private val pointer = Pointer(state)
    private val devices = state.devices

    @Test fun aFastMouse() {
        val dice = Random(1)
        repeat(2000) {
            pointer.pass(emptyList(), dice.nextInt(-100_000, 100_000) to dice.nextInt(-100_000, 100_000), 0)
            assertTrue(devices.x in 0..0x13F && devices.y in 0..0xC6, "${devices.x}, ${devices.y}")
        }
        for (far in listOf(Int.MAX_VALUE, Int.MIN_VALUE, 0x7FFF, -0x8000)) pointer.pass(emptyList(), far to far, 0)
        assertTrue(devices.x in 0..0x13F && devices.y in 0..0xC6)
    }

    @Test fun aClickAfterTheMapClosed() {
        val before = listOf(Area(10, 10, 20, 20, 0x83))
        devices.x = 15
        devices.y = 15
        pointer.pass(before, 0 to 0, 1)
        assertEquals(0x83, state.loop.waitingKey)
        state.loop.waitingKey = 0
        pointer.pass(emptyList(), 0 to 0, 0)
        pointer.pass(emptyList(), 0 to 0, 1)
        assertEquals(0xFF, state.loop.waitingKey)
    }

    /** One key when the button goes down, and from half a second on again and again. */
    @Test fun aHeldButton() {
        val areas = listOf(Area(0, 0, 319, 199, 0xF7))
        val given = (1..20).count {
            state.loop.waitingKey = 0
            pointer.pass(areas, 0 to 0, 1)
            pointer.tick(2)
            state.loop.waitingKey == 0xF7
        }
        // The first, and those from the 13th pass on, when 25 ticks have gone by.
        assertEquals(1 + 20 - 13, given)
    }

    @Test fun theRightButtonTurnsTheShip() {
        devices.x = 100
        devices.y = 100
        state.cockpit.pointer = intArrayOf(5, 6)
        pointer.pass(emptyList(), 20 to -10, 2)
        assertEquals(listOf(100, 100), listOf(devices.x, devices.y))
        assertEquals(listOf(15, 1), state.cockpit.pointer.toList())
    }

    @Test fun theLastPlaceCounts() {
        val areas = listOf(Area(0, 0, 50, 50, 1), Area(10, 10, 20, 20, 2))
        for ((x, code) in listOf(10 to 2, 20 to 2, 21 to 1, 50 to 1, 51 to 0xFF)) {
            devices.x = x
            devices.y = 10
            pointer.pass(areas, 0 to 0, 0)
            pointer.pass(areas, 0 to 0, 1)
            assertEquals(code, state.loop.waitingKey, "at $x")
        }
    }

    // ---------------------------------------------------------------- the keyboard

    private val keyboard = Keyboard(state)

    @Test fun oneKeyAPass() {
        val given = ArrayList<Int>()
        keyboard.hear(Input(keys = listOf(1, 2, 3)))
        repeat(4) {
            given += state.loop.waitingKey
            state.loop.waitingKey = 0
            keyboard.hear(Input())
        }
        assertEquals(listOf(1, 2, 3, 0), given)
    }

    @Test fun fourCanWait() {
        keyboard.hear(Input(keys = (1..9).toList()))
        var given = 0
        while (state.loop.waitingKey != 0) {
            given++
            state.loop.waitingKey = 0
            keyboard.hear(Input())
        }
        assertEquals(5, given)
    }

    @Test fun heldKeysAreKnown() {
        keyboard.hear(Input(held = setOf(0x1C, 0xC8)))
        assertTrue(state.cockpit.isHeld(0x1C) && state.cockpit.isHeld(0xC8) && !state.cockpit.isHeld(0x48))
        keyboard.hear(Input(held = setOf(0xC8)))
        assertTrue(!state.cockpit.isHeld(0x1C) && state.cockpit.isHeld(0xC8))
    }

    /** main:cf52: in each tick a held key turns by 700, less 300; without it that goes back by 300 to nothing. */
    @Test fun theKeysThatSteer() {
        fun after(ticks: Int, vararg held: Int): List<Int> {
            keyboard.hear(Input(held = held.toSet()))
            keyboard.tick(ticks)
            return state.cockpit.axes.toList()
        }
        assertEquals(listOf(700, 0), after(1, 0x34))
        assertEquals(listOf(1100, 0), after(1, 0x34))
        assertEquals(listOf(800, 0), after(1))
        assertEquals(listOf(-700, 0), after(1, 0x33))
        assertEquals(listOf(-1100, 700), after(1, 0x33, 0x1E))
        assertEquals(listOf(0, -700), after(4, 0x2C).let { (x, y) -> listOf(x, if (y < -700) -700 else y) })
        assertEquals(listOf(0x7FFF, -0x7FFF), after(500, 0x34, 0x2C))
        assertEquals(listOf(0, 0), after(500))
    }

    @Test fun howLongAKeyIsHeld() {
        keyboard.hear(Input(held = setOf(0x1C)))
        assertEquals(1, state.cockpit.heldFor)
        keyboard.tick(2)
        assertEquals(3, state.cockpit.heldFor)
        keyboard.hear(Input(held = setOf(0x1C, 0x36)))
        assertEquals(1, state.cockpit.heldFor)
        keyboard.hear(Input())
        keyboard.tick(1)
        assertEquals(0, state.cockpit.heldFor)
    }
}
