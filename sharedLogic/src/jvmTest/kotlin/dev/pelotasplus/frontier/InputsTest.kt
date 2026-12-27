package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.own.Middle
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.OrbitMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What the player does with the mouse and with more than one key at once. */
class InputsTest {
    @Test fun theMouseMovesThePointer() {
        val player = Player()
        player.pass(Input(place = 100 to 50))
        val with = player.screen.shown.pixels
        assertEquals(100 to 50, player.state.devices.x to player.state.devices.y)
        player.press(Key.ESCAPE).go()
        val here = player.screen.shown.pixels.copyOf()
        player.pass(Input(place = 200 to 90)).go()
        val there = player.screen.shown.pixels
        val changed = here.indices.filter { here[it] != there[it] }
        assertTrue(changed.isNotEmpty() && changed.all { at -> val x = at % 320; val y = at / 320; x in 100..107 && y in 50..62 || x in 200..207 && y in 90..102 }, "$changed")
        assertEquals(64_000, with.size)
    }

    /** Held, the right button turns the ship; the pointer stays. */
    @Test fun theRightButtonTurnsTheShip() {
        val player = Player(0x201).launch()
        val state = player.state
        player.until("the flight") { player.doing == Doing.BY_HAND }
        player.pass(Input(place = 100 to 50)).go(3)
        val axes = state.ship.axes.toList()
        repeat(10) { player.pass(Input(place = 120 + it to 60, motion = 20 to 0, buttons = 2)) }
        assertEquals(100 to 50, state.devices.x to state.devices.y)
        player.go(3)
        assertNotEquals(axes, state.ship.axes.toList())
    }

    /** While the right button steers, the left one chooses nothing, and the turn goes on. */
    @Test fun aClickWhileTheRightButtonSteers() {
        val player = Player(0x201)
        val state = player.state
        player.pass(Input(place = 0x19 to 0xC0)).go()
        val (across, _) = state.cockpit.pointer
        repeat(3) { player.pass(Input(motion = 20 to 0, buttons = 2)) }
        val step = (state.cockpit.pointer[0] - across) / 3
        assertTrue(step > 0)
        player.pass(Input(clicks = listOf(0x19 to 0xC0), motion = 20 to 0, buttons = 3))
        assertEquals(across + 4 * step, state.cockpit.pointer[0])
        assertTrue(state.devices.isRightDown && state.devices.isLeftDown)
        player.pass(Input(motion = 20 to 0, buttons = 2)).go(4)
        assertTrue(state.cockpit.isOpen, "the click came later")
    }

    /** A key held counts in the pass that hears of it. */
    @Test fun keysMoveThePointerAtOnce() {
        val player = Player()
        val devices = player.state.devices
        player.pass(Input(place = 100 to 50)).go()
        player.hold(1, 0x38, 0xCD)
        assertEquals(104 to 50, devices.x to devices.y)
        player.go()
        assertEquals(104 to 50, devices.x to devices.y)
        player.hold(1, 0x38, 0xD2)
        assertTrue(devices.isLeftDown)
    }

    @Test fun aClickOnThePanelIsItsKey() {
        val player = Player()
        val state = player.state
        for (open in listOf(Middle.MAPS, OrbitMap.MODULE)) {
            player.click(0x19, 0xC0).go()
            assertEquals(open, state.panel.screen)
        }
        player.click(5, 0xC0).go()
        assertEquals(Middle.VIEW, state.panel.screen)
        player.click(3, 0xB4).go()
        assertEquals(0, state.time.pace)
        player.click(0x18, 0xB4).go()
        assertEquals(0x26D6, state.time.pace)
    }

    /** The weapons in the middle of the panel have places of their own, and only while they are there. */
    @Test fun aClickOnAWeaponsButton() {
        val player = Player()
        val state = player.state
        player.press(0xF5).go()
        assertTrue(state.cockpit.areWeaponsShown)
        val was = state.cockpit.isTargetScanned
        val r = WEAPONS_BUTTON
        player.click(r.first, r.second).go()
        assertNotEquals(was, state.cockpit.isTargetScanned)
        player.press(0xF5).go().click(r.first, r.second).go()
        assertNotEquals(was, state.cockpit.isTargetScanned)
    }

    /** The same key once more goes on slowly, as in the original, where another one mostly came between. A thumb has no others: each time it is a new one. */
    @Test fun fasterTwiceInARow() {
        val faster = 0x1C
        fun sped(isNew: Boolean): List<Int> {
            val player = Player.out()
            return List(3) {
                player.state.cockpit.speedSet = 0
                player.pass(Input(held = setOf(faster), isNew = isNew)).hold(39, faster)
                player.state.cockpit.speedSet.also { player.go(3) }
            }
        }
        sped(isNew = false).let { assertTrue(it[1] < it[0] / 2 && it[2] == it[1], "$it") }
        sped(isNew = true).let { assertEquals(1, it.toSet().size, "$it") }
    }

    /** A click that was short, and two in a row, are not lost. */
    @Test fun twoClicksInTwoPasses() {
        val player = Player()
        val state = player.state
        val names = state.cockpit.areNamesShown
        player.click(0x135, 0xC0).click(0x135, 0xC0).go(3)
        assertEquals(names, state.cockpit.areNamesShown)
        player.click(0x135, 0xC0).go()
        assertEquals(!names, state.cockpit.areNamesShown)
        player.pass(Input(clicks = listOf(0x135 to 0xC0, 0x125 to 0xC0))).go(3)
        assertEquals(names, state.cockpit.areNamesShown)
    }

    @Test fun fourKeysAtOnce() {
        val player = Player()
        val state = player.state
        val names = state.cockpit.areNamesShown
        player.pass(Input(keys = listOf(Key.F1, Key.F1, NAMES, Key.F2))).go(4)
        assertEquals(Look.OUTSIDE, state.world.look)
        assertEquals(!names, state.cockpit.areNamesShown)
        assertEquals(Middle.MAPS, state.panel.screen)
    }

    private companion object {
        const val NAMES = 0xFA
        /** What the target is. */
        val WEAPONS_BUTTON = 0xB8 to 0xC0
    }
}
