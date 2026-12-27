package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.audio.Sound
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.TimeWords
import dev.pelotasplus.frontier.rules.files.After
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.screens.Input

/** A game that is played: its state, its rules, and one [pass] after the other. */
class Game internal constructor(internal val rules: Rules, private val screens: Screens) {
    /** A new game from the [start] 1, 2 or 3, or with 5 and 6 from a file. What is [lasting] is as the last game left it. */
    constructor(
        program: Program, scenery: Scenery, start: Int, lasting: Lasting = Lasting(SaveFolder()), sound: Sound = Silent,
        screens: (Rules) -> Screens = ::ViewAlone,
    ) : this(State.of(program).let { Rules(it, scenery, lasting.disk, sound.plays(GameBoard(it))) }, screens) {
        NewGame(rules).run {
            first()
            lasting.into(state)
            rules.state.sounds.endTune()
            if (start != LISTED && start != LAST) start(start) else if (load(listed = start == LISTED) == After.LOADED) rules.goOn()
        }
    }

    private constructor(rules: Rules, screens: (Rules) -> Screens) : this(rules, screens(rules))

    val state: State = rules.state
    private val loop = MainLoop(rules, screens)

    private companion object {
        /** el2m10:0ba7: 401h is the list, 501h the file that was used last. */
        const val LISTED = 5
        const val LAST = 6
    }

    /** Why it is over; null while it goes on. */
    val end: End? get() = loop.end
    val isOver get() = end != null

    /** In the last pass a saved game was loaded. */
    internal val isLoaded get() = loop.isLoaded

    /** Whether the player could save it now. Not in a scene, where nobody takes orders. */
    internal val mayBeSaved get() = !state.loop.hasNoKeys && state.world.state !in MainLoop.SCENES

    /** One pass of THE MAIN LOOP (main:02bb), the picture included. The timer has gone on by [ticks] of 1/50 s since the last. */
    fun pass(input: Input, ticks: Int) {
        if (isOver) return
        loop.move()
        input.keys.lastOrNull()?.let { state.loop.waitingKey = it }
        val key = state.loop.waitingKey
        state.loop.waitingKey = 0
        if (loop.react(key, screens::isHidden, screens::build) || loop.isLoaded) return
        loop.slow()
        loop.forgetPlaces()
        screens.paint()
        if (loop.after()) return
        screens.over()
        loop.showSpeed()
        with(state.time) {
            gathered = rules.timeControl.gather(ticks)
            plainGathered = stepOf(ticks, TimeWords.NORMAL)
        }
        loop.tick()
    }
}
