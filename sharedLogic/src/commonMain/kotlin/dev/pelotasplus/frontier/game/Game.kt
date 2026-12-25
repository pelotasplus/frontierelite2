package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.TimeWords
import dev.pelotasplus.frontier.screens.Input

/** A game that is played: its state, its rules, and one [pass] after the other. */
class Game internal constructor(internal val rules: Rules, private val screens: Screens) {
    /** A new game from the [start] 1, 2 or 3. Nobody hunts who is [isPeaceful]. */
    constructor(program: Program, scenery: Scenery, start: Int, isPeaceful: Boolean, screens: (Rules) -> Screens = ::ViewAlone) :
        this(Rules(State.of(program), scenery).also { it.isPeaceful = isPeaceful }, screens) {
        NewGame(rules).run {
            first()
            start(start)
        }
    }

    private constructor(rules: Rules, screens: (Rules) -> Screens) : this(rules, screens(rules))

    val state: State = rules.state
    private val loop = MainLoop(rules, screens)

    /** The wreck was looked at, or somebody was taken to prison. */
    var isOver = false
        private set

    /** One pass of THE MAIN LOOP (main:02bb), the picture included. The timer has gone on by [ticks] of 1/50 s since the last. */
    fun pass(input: Input, ticks: Int) {
        if (isOver) return
        loop.move()
        input.keys.lastOrNull()?.let { state.loop.waitingKey = it }
        val key = state.loop.waitingKey
        state.loop.waitingKey = 0
        isOver = loop.react(key, screens::isHidden, screens::build)
        if (isOver) return
        loop.slow()
        screens.paint()
        isOver = loop.after()
        if (isOver) return
        loop.showSpeed()
        with(state.time) {
            gathered = rules.timeControl.gather(ticks)
            plainGathered = stepOf(ticks, TimeWords.NORMAL)
        }
        loop.tick()
    }
}
