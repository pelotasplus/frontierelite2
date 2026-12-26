package dev.pelotasplus.frontier.rules.files

import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.rules.State

/** The page of the preferences: 31 switches of a byte each from DS:4629 on (el2m10:107d). */
class Switches(private val state: State) {
    private val data = state.world.data
    private val code = state.program["el2m10"]
    /** DS:53a3: the tune that plays, below 0 none. */
    private val tune get() = state.files.tune

    fun isOn(n: Int) = data[FIRST + n] != 0.toByte()

    /** Whether the page lets a tune play; no for a number that is none. The last one has no switch there. */
    fun isAllowed(tune: Int) = tune in 0..Tune.LAST && isOn(TUNES + tune)

    /** As they are before anybody changes them. */
    fun first() {
        code.copy(DEFAULTS, ALL).copyInto(data, FIRST)
        detail()
    }

    /** True when it is on now. */
    private fun turn(n: Int): Boolean {
        data[FIRST + n] = (data[FIRST + n].toInt() xor 0xFF).toByte()
        return isOn(n)
    }

    /** el2m10:0dab: the first of three that is on, or the finest. */
    private fun detail() {
        state.world.detail = DETAILS[(0..<FINEST).firstOrNull(::isOn) ?: FINEST]
    }

    /** A key on that page. No: it is none of a switch. */
    fun key(key: Int): Boolean {
        when (key) {
            in ROUGHEST_KEY..ROUGHEST_KEY + FINEST -> code.copy(LEVELS + 4 * (key - ROUGHEST_KEY), 4).copyInto(data, FIRST)
            DUST_KEY -> if (!turn(DUST)) noDust()
            in PLAIN -> turn(PLAIN.getValue(key))
            ENDINGS_KEY -> {
                turn(ENDINGS)
                state.files.turnEnding()
            }
            EFFECTS_KEY -> if (!turn(EFFECTS)) {
                state.sounds.endEffects()
                state.loop.isWindy = false
            }
            WIND_KEY -> if (!turn(WIND)) state.loop.isWindy = false
            MUSIC_KEY -> if (!turn(MUSIC) && !isOn(ALWAYS)) state.sounds.endTune()
            ALWAYS_KEY -> if (turn(ALWAYS)) state.sounds.tune(Tune.ANY) else state.sounds.endTune()
            in FIRST_TUNE_KEY..<FIRST_TUNE_KEY + MANY_TUNES -> turnTune(key - FIRST_TUNE_KEY)
            else -> return false
        }
        detail()
        return true
    }

    private fun turnTune(n: Int) {
        val isOn = turn(TUNES + n)
        // Which one plays is asked before it is cut.
        val isMeant = if (isOn) tune < 0 else tune == n
        if (isMeant && !isOn) state.sounds.cutTune()
        if (isMeant && isOn(ALWAYS)) state.sounds.tune(Tune.ANY)
    }

    /** What may be dropped goes at once. */
    private fun noDust() {
        state.time.passing = 0
        for (thing in state.things) if (thing.flag and State.PASSING != 0) thing.flag = 0
    }

    internal companion object {
        const val FIRST = 0x4629
        /** With the two that belong to none. */
        private const val ALL = 33
        private const val DEFAULTS = 0x917
        private const val LEVELS = 0xA70

        /** DS:1fd1 for the four switches of the detail: how much nearer a thing has to be, its sides, and how round a planet is. */
        val DETAILS = listOf(intArrayOf(-2, -4, 0x4200), intArrayOf(-1, -2, 0x4100), intArrayOf(0, 0, 0x4030), intArrayOf(1, 2, 0))
        private const val FINEST = 3

        private const val DUST = 4
        private const val ENDINGS = 0x0C
        private const val EFFECTS = 0x0D
        private const val WIND = 0x10
        private const val MUSIC = 0x12
        private const val ALWAYS = 0x16
        private const val TUNES = 0x17
        private const val MANY_TUNES = 8
        private const val ROUGHEST_KEY = 0x81
        private const val DUST_KEY = 0x85
        private const val ENDINGS_KEY = 0x9C
        private const val EFFECTS_KEY = 0x8A
        private const val WIND_KEY = 0xA4
        private const val MUSIC_KEY = 0x8B
        private const val ALWAYS_KEY = 0x8C
        private const val FIRST_TUNE_KEY = 0x91

        /** Those that somebody else reads: the sky, the camera that turns with the ship, the two ways turned round, turning without rolling, the
         *  squares about a target and about ships, engine and station, after a jump, docking, in a fight, and the beeps. */
        private val PLAIN = mapOf(
            0x86 to 5, 0x87 to 6, 0x88 to 7, 0x89 to 8, 0xA9 to 9, 0x9A to 0x0A, 0x9B to 0x0B, 0x8D to 0x0E, 0xA8 to 0x0F, 0xA5 to 0x13, 0xA6 to 0x14, 0xA7 to 0x15,
            0x8E to 0x11,
        )
    }
}
