package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.audio.Slots
import dev.pelotasplus.frontier.audio.Sound
import dev.pelotasplus.frontier.audio.Switchboard

/** Writes down what the game asks of its sound: the slot of the original, and what is handed over. */
class Heard : Slots, Sound {
    override fun plays(game: Switchboard) = this

    data class Call(val slot: Int, val given: List<Int>) {
        override fun toString() = "${slot.toString(16)}$given"
    }

    val calls = ArrayList<Call>()

    /** What was asked up to each [mark]. */
    val moments = ArrayList<List<Call>>()

    fun mark() {
        moments += calls.toList()
        calls.clear()
    }

    /** What was asked since it was last looked at. */
    fun take() = calls.toList().also { calls.clear() }

    private fun hear(slot: Int, vararg given: Int) { calls += Call(slot, given.toList()) }

    override fun effect(n: Int) = hear(EFFECT, n)
    override fun near(n: Int, distance: Int) = hear(NEAR, n, distance)
    override fun loud(n: Int, loudness: Int) = hear(LOUD, n, loudness)
    override fun hum(thrust: Int, height: Int) = hear(HUM, thrust, height)
    override fun tune(n: Int) = hear(TUNE, n)
    override fun endTune() = hear(END_TUNE)
    override fun cutTune() = hear(CUT_TUNE)
    override fun endEffects() = hear(END_EFFECTS)

    companion object {
        const val HUM = 0x32C
        const val END_TUNE = 0x330
        const val TUNE = 0x338
        const val EFFECT = 0x340
        const val NEAR = 0x344
        const val LOUD = 0x348
        const val END_EFFECTS = 0x350
        const val CUT_TUNE = 0x354

        /** A recorded call, by what the slot takes of the registers. */
        fun recorded(slot: Int, ax: Int, bx: Int, cx: Int) = Call(slot, when (slot) {
            HUM -> listOf(bx, cx)
            TUNE -> listOf(ax.toShort().toInt())
            EFFECT -> listOf(ax)
            NEAR -> listOf(ax and 0xFF, bx and 0xFF)
            LOUD -> listOf(ax and 0xFF, bx)
            else -> emptyList()
        })
    }
}
