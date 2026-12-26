package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.Switchboard
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.TimeWords
import dev.pelotasplus.frontier.rules.files.Switches

/** What the sound asks of a game that is played. */
internal class GameBoard(private val state: State) : Switchboard {
    private val switches = Switches(state)
    private val preferences = state.preferences

    override val hasEffects get() = preferences.hasEffects
    override val hasBeeps get() = preferences.hasBeeps
    override val hasMusic get() = preferences.hasMusic
    override val isEndless get() = preferences.isMusicEndless
    override fun isAllowed(tune: Int) = switches.isAllowed(tune)
    override val doesTimeRun get() = state.time.pace != 0
    override var tune
        get() = state.files.tune
        set(value) { state.files.tune = value }
    override fun below(n: Int) = state.world.dice.below(n)
}

/** The same before a game and after it: the switches as the last one left them. */
class OpeningBoard private constructor(private val state: State) : Switchboard by GameBoard(state) {
    constructor(program: Program, lasting: Lasting) : this(State.of(program).apply {
        Switches(this).first()
        lasting.into(this)
        time.pace = TimeWords.NORMAL
        with(Dice()) {
            world.dice.a = a
            world.dice.b = b
        }
    })

    /** Those of the opening's picture. */
    val dice get() = state.world.dice
}
