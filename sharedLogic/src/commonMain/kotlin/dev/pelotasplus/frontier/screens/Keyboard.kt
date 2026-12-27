package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.Cockpit
import dev.pelotasplus.frontier.rules.State

/**
 * The keyboard as the original knows it: which keys are down, for how long, and one key that waits (INT 9, main:ccff).
 * [meaning] gives a key the code of another one at the time it is taken.
 */
class Keyboard(private val state: State, private val meaning: (Int) -> Int = { it }) {
    private val cockpit = state.cockpit
    private val devices = state.devices
    private val waiting = ArrayDeque<Int>()

    /** Which keys are down now. It comes before the pointer, which some of them move. */
    fun hold(held: Set<Int>, isNew: Boolean = false) {
        if (isNew) devices.lastKey = 0
        for (n in 0..0xFF) if (n !in held && cockpit.isHeld(n)) up(n and 0x7F, n > 0x7F)
        for (n in held) if (!cockpit.isHeld(n)) down(n and 0x7F, n > 0x7F)
    }

    /**
     * What was written since the last pass. The original remembers only the last key; at 25 passes a second that would lose some,
     * so up to four more wait for the next passes.
     */
    fun hear(input: Input) {
        for (key in input.keys) if (waiting.size <= MOST) waiting.addLast(key)
        // A click is not lost either.
        if (state.loop.waitingKey == 0) waiting.removeFirstOrNull()?.let { give(meaning(it)) }
    }

    /**
     * A key by its number on the keyboard; the grey ones have the numbers of others.
     *
     * ORIGINAL BUG: the same key once more is taken for one that repeats, also when it was up meanwhile, and what grows while it is held stays slow.
     */
    fun down(scan: Int, isGrey: Boolean = false) {
        val key = if (isGrey) scan or 0x80 else scan
        cockpit.setHeld(key, true)
        if (key == devices.lastKey) return
        cockpit.heldFor = 1
        devices.lastKey = key
    }

    fun up(scan: Int, isGrey: Boolean = false) = cockpit.setHeld(if (isGrey) scan or 0x80 else scan, false)

    /** What a key means, for the next pass. */
    fun give(code: Int) {
        if (!devices.isKeyRefused) state.loop.waitingKey = code
    }

    /** main:cfe1 to d08c, fifty times a second: the keys that steer, and for how long the last key is held. */
    fun tick(ticks: Int) = repeat(ticks) {
        val (across, up) = cockpit.axes
        cockpit.axes = intArrayOf(steered(across, FULL_STOP, COMMA), steered(up, LETTER_A, LETTER_Z))
        if (cockpit.heldFor != 0) cockpit.heldFor = if (cockpit.isHeld(devices.lastKey)) cockpit.heldFor + 1 else 0
    }

    private fun steered(before: Int, more: Int, less: Int): Int {
        var v = if (before > 0) maxOf(before - FALLS, 0) else minOf(before + FALLS, 0)
        if (cockpit.isHeld(more)) v = minOf(maxOf(v, 0) + RISES, 0x7FFF)
        if (cockpit.isHeld(less)) v = maxOf(minOf(v, 0) - RISES, -0x7FFF)
        return v
    }

    /** el2m03:26a3: the keys that lead the camera around the ship. */
    fun camera() {
        val world = state.world
        if (!cockpit.isOpen || world.look != Look.OUTSIDE || cockpit.isHeld(Cockpit.ALT)) return
        fun step(time: UInt) = minOf(time, 0xFFFFu)
        var step = step(state.time.plainStep.toUInt())
        if (cockpit.heldFor >= LONG) step = step(step * cockpit.heldFor.toUInt() shr 4)
        val turn = (step shr 4).toInt()
        fun both(more: Set<Int>, less: Set<Int>) = (if (more.any(cockpit::isHeld)) turn else 0) - (if (less.any(cockpit::isHeld)) turn else 0)
        world.outsideAcross += both(LEFT, RIGHT)
        world.outsideUp += both(UP, DOWN)
        val way = (step shl 8).toInt()
        if (cockpit.isHeld(FARTHER)) {
            world.outsideAway -= way
            if (world.outsideAway < 0) {
                world.outsideAway = nearer(world.outsideAway)
                return
            }
            // No farther than the number goes.
            world.outsideAway = FARTHEST
        }
        if (cockpit.isHeld(NEARER)) world.outsideAway = nearer(world.outsideAway + way)
    }

    /** No nearer than the ship is long. */
    private fun nearer(to: Int): Int {
        val shape = state.shapes[ModelTable.GAME, state.ship.model]
        val least = -(shape.headWord(0x0E) shl (shape.headWord(0x0A) + 7))
        return if (to < 0 && to.toUInt() < least.toUInt()) to else least
    }

    companion object {
        /** The numbers of the keys for the four ways, those of the number pad and the grey ones. */
        internal val LEFT = setOf(0x2B, 0x4B, 0xAB, 0xCB)
        internal val RIGHT = setOf(0x4D, 0x4E, 0xCD, 0xCE)
        internal val UP = setOf(0x29, 0x48, 0xA9, 0xC8)
        internal val DOWN = setOf(0x4A, 0x50, 0xCA, 0xD0)
        private const val MOST = 4
        private const val FULL_STOP = 0x34
        private const val COMMA = 0x33
        private const val LETTER_A = 0x1E
        private const val LETTER_Z = 0x2C
        private const val FALLS = 300
        private const val RISES = 700
        private const val LONG = 0x10
        private const val NEARER = 0x0C
        private const val FARTHER = 0x0D
        private const val FARTHEST = Int.MIN_VALUE + 1
    }
}
