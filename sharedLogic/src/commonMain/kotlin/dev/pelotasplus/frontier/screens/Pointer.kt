package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.audio.Effect
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.Cockpit
import dev.pelotasplus.frontier.rules.State
import kotlin.math.abs

/** The pointer, moved and clicked with the mouse or with keys (slot 004c, main:d252). There is no joystick. */
class Pointer(private val state: State) {
    private val cockpit = state.cockpit
    private val devices = state.devices

    /** [motion] of the mouse since the last pass, and its [buttons]: 1 left, 2 right. A click gives the key of the last of the [areas] there. */
    fun pass(areas: List<Area>, motion: Pair<Int, Int>, buttons: Int) {
        var across = 0
        var down = 0
        var isLeft = false
        var isRight = false
        if (devices.hasMouse) {
            isLeft = buttons and 1 != 0 || cockpit.isHeld(0x7E)
            isRight = buttons and 2 != 0 || cockpit.isHeld(0x7D)
            across = slowed(motion.first, 0)
            down = slowed(motion.second, 1)
        }
        fun any(keys: Set<Int>) = if (keys.any(cockpit::isHeld)) 1 else 0
        if (cockpit.isHeld(Cockpit.ALT) || cockpit.isHeld(Cockpit.ALT or 0x80)) {
            across += KEY_STEP * (any(Keyboard.RIGHT) - any(Keyboard.LEFT))
            down += KEY_STEP * (any(Keyboard.DOWN) - any(Keyboard.UP))
        }
        devices.isLeftDown = isLeft || INSERT.any(cockpit::isHeld)
        devices.isRightDown = isRight || HOME.any(cockpit::isHeld)
        if (!devices.isLeftDown) devices.isLeftTaken = false
        if (!devices.isRightDown) devices.isRightTaken = false
        if (devices.isRightDown) {
            val (one, other) = cockpit.pointer
            cockpit.pointer = intArrayOf(one + across, other + down)
            return
        }
        devices.x = s16(devices.x + across).coerceIn(0, RIGHT_EDGE)
        devices.y = s16(devices.y + down).coerceIn(0, LOWER_EDGE)
        if (devices.isLeftDown) click(areas) else devices.pressedFor = 0
    }

    /** The mouse is counted finer than the points of the screen: what does not make a whole one waits. */
    private fun slowed(motion: Int, way: Int): Int {
        val moved = s16(motion + devices.rest[way])
        val size = abs(moved)
        val rest = size and (1 shl devices.slowness) - 1
        devices.rest[way] = if (moved < 0) -rest else rest
        return (size shr devices.slowness).let { if (moved < 0) -it else it }
    }

    private fun click(areas: List<Area>) {
        val x = devices.x
        val y = devices.y
        devices.clickX = x
        devices.clickY = y
        val code = (areas.lastOrNull { it.holds(x, y) }?.code ?: Key.OTHER) and 0xFF
        if (!devices.isLeftTaken) {
            devices.isLeftTaken = true
            state.loop.waitingKey = code
            devices.clickBefore = devices.click
            devices.click = code
            devices.sinceClickBefore = devices.sinceClick
            devices.sinceClick = 0
            devices.pressedFor = 1
        } else if (devices.pressedFor >= AGAIN) state.loop.waitingKey = code
    }

    /** main:cfcb, fifty times a second. */
    fun tick(ticks: Int) {
        if (devices.pressedFor != 0) devices.pressedFor += ticks
        devices.sinceClick = minOf(devices.sinceClick + ticks, 0xFF)
    }

    /** el2m03:2a41, a click into the view: the first thing within 6 becomes the target, but not the one that is it already; without any there is no target. */
    fun aim() {
        cockpit.isTargetNew = false
        val found = onTheScreen(state.things).firstOrNull {
            (abs(s16(it.screenX - devices.clickX)) + abs(s16(it.screenY - devices.clickY)) and 0xFFFF) <= NEAR && it.u8(NUMBER) != state.world.target
        }
        state.world.target = found?.u8(NUMBER) ?: 0
        if (found != null) {
            cockpit.isTargetNew = true
            state.sounds.effect(Effect.TARGET)
        }
    }

    /** Where a click hits what a finger means that is less sure than a mouse. */
    fun aimedAt(x: Int, y: Int) = onTheScreen(state.things).filter { it.u8(NUMBER) != state.world.target }.nearest(x, y)

    private companion object {
        const val RIGHT_EDGE = 0x13F
        const val LOWER_EDGE = 0xC6
        const val KEY_STEP = 4
        /** Half a second. */
        const val AGAIN = 0x1A
        const val NEAR = 6
        const val NUMBER = 0x5D
        val INSERT = setOf(0x55, 0x52, 0xD5, 0xD2)
        val HOME = setOf(0x58, 0x47, 0xD8, 0xC7)
    }
}
