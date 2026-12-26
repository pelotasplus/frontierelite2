package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.*
import dev.pelotasplus.frontier.data.Program

/** The sound of one run of the program: games come and go, and the card may be changed at any time. */
class SoundBox(private val program: Program) : Sound {
    private var game: Switchboard? = null

    /** The driver keeps asking the same one, whichever game there is. */
    private val board = object : Switchboard {
        override val hasEffects get() = game?.hasEffects ?: false
        override val hasBeeps get() = game?.hasBeeps ?: false
        override val hasMusic get() = game?.hasMusic ?: false
        override val isEndless get() = game?.isEndless ?: false
        override fun isAllowed(tune: Int) = game?.isAllowed(tune) ?: false
        override val doesTimeRun get() = game?.doesTimeRun ?: false
        override var tune
            get() = game?.tune ?: NO_TUNE
            set(value) { game?.tune = value }
        override fun below(n: Int) = game?.below(n) ?: 0
    }

    private val writes = Writes()
    private var driver: Driver? = driver(Card.ADLIB)

    /** What sounds ends with a change; endless music goes on with another tune. */
    var card = Card.ADLIB
        set(value) {
            if (value == field) return
            field = value
            writes.clear()
            board.tune = NO_TUNE
            driver = driver(value)
            if (board.isEndless) driver?.tune(Tune.ANY)
        }

    /** Its first tick is at once: until then it takes the hum for one that ends, and would not begin it. */
    private fun driver(card: Card) = when (card) {
        Card.ADLIB -> Adlib(program, board)
        Card.SPEAKER -> Speaker(program, board)
        Card.NONE -> null
    }?.also {
        it.start(writes)
        it.tick(writes)
    }

    /** Always the same, whatever the card. */
    val slots: Slots = object : Slots {
        private val now: Slots get() = driver ?: Silent
        override fun effect(n: Int) = now.effect(n)
        override fun near(n: Int, distance: Int) = now.near(n, distance)
        override fun loud(n: Int, loudness: Int) = now.loud(n, loudness)
        override fun hum(thrust: Int, height: Int) = now.hum(thrust, height)
        override fun tune(n: Int) = now.tune(n)
        override fun endTune() = now.endTune()
        override fun cutTune() = now.cutTune()
        override fun endEffects() = now.endEffects()
    }

    /** From now on this [game] is heard. The tune that plays goes on in it; without a card nobody ever writes that word. */
    override fun plays(game: Switchboard): Slots {
        if (card != Card.NONE) game.tune = board.tune
        this.game = game
        return slots
    }

    /** What is left of a tick of the driver, in 1/50 of the timer's own. */
    private var rest = 0

    /** What the card hears after a pass; the timer has gone on by [ticks] of 1/50 s. */
    fun pass(ticks: Int): Played {
        val passed = TIMER * ticks + rest
        rest = passed % (50 * EACH)
        val ends = IntArray(passed / (50 * EACH)) {
            driver?.tick(writes)
            writes.size
        }
        // A pass without a tick leaves what a new driver wrote for the next one.
        val all = if (ends.isEmpty()) IntArray(0) else IntArray(writes.size) { writes.port(it) shl 8 or writes.value(it) }.also { writes.clear() }
        return Played(card, all, ends)
    }

    private companion object {
        const val NO_TUNE = -1
        const val TIMER = 1_193_182
        const val EACH = 5899
    }
}
