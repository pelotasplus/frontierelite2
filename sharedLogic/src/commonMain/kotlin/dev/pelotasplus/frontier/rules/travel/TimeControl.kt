package dev.pelotasplus.frontier.rules.travel

import dev.pelotasplus.frontier.rules.*

/** The five paces of time (el2m10:0ecd). */
class TimeControl(private val state: State) {
    /** The keys c1h to c5h. No: the key is another. */
    fun take(key: Int): Boolean {
        val pace = PACES.getOrNull(key - FIRST) ?: return false
        if (state.world.state == Doing.JUMPING) state.time.set(IN_CLOUDS, IN_CLOUDS_SHIFT)
        else if (state.notes.isInAFight) {
            if (state.panel.messageText != UNDER_ATTACK) state.say(UNDER_ATTACK)
        } else {
            state.time.set(pace.first, pace.second)
            if (key != FIRST) state.time.thoughtAt -= THINKS_EACH
        }
        return true
    }

    /** At the normal pace again; [always] also when it is so already. */
    fun normal(always: Boolean = false) { if (always) state.time.set(TimeWords.NORMAL, 0) else state.normalSpeed() }

    /** el2m10:0fbe. */
    fun pause() {
        state.time.set(0, 0)
        state.world.step = 0
    }

    /** main:cfb0: what so many [ticks] of the timer, 1/50 s each, add up to. */
    fun gather(ticks: Int): Int = ticks * state.time.pace

    companion object {
        const val FIRST = 0xC1
        /** Which of the five paces that is, from 0; -1 for a pause and the clouds'. */
        fun number(pace: Int) = PACES.indexOfFirst { it.first == pace }
        /** The number of the fastest. */
        const val MOST = 4
        const val IN_CLOUDS = 0x0F880000
        const val IN_CLOUDS_SHIFT = 0x12
        /** After so much of the clock all things think again: a second at the normal pace. */
        const val THINKS_EACH = 0xC22E
        private const val UNDER_ATTACK = 0x98AC
        private val PACES = listOf(TimeWords.NORMAL to 0, 0x26D6 to 3, 0x1845C to 7, 0xF2B98 to 0x0A, 0x97B3F0 to 0x0C)
    }
}
