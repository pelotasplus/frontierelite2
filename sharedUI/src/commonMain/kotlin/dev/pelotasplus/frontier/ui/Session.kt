package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.view.Opening as Story
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.rules.Starts
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.Shown
import dev.pelotasplus.frontier.screens.StartScene
import dev.pelotasplus.frontier.screens.StartScreen

/** One game from the files on: which screen is there, and what the player did since its last pass. */
class Session(private val program: Program) {
    sealed interface Now
    class Opening internal constructor(internal val screen: StartScreen) : Now
    class Scene internal constructor(val start: Int, internal val screen: StartScene) : Now

    private val scenery = Scenery(program)
    private val story = Story(program, scenery)
    private val starts by lazy { Starts(program, scenery) }

    /** Made when it is first asked for. */
    val library by lazy { Library(program) }

    var now: Now = opening()
        private set
    private val keys = ArrayList<Int>()
    
    /** What is down, by the key itself: what it writes may change with Shift until it goes up. */
    private val held = HashMap<Any, Int>()
    private val clicks = ArrayList<Pair<Int, Int>>()

    val shown: Shown get() = when (val now = now) {
        is Opening -> now.screen.shown
        is Scene -> now.screen.shown
    }
    val clock: Int get() = when (val now = now) {
        is Opening -> now.screen.clock
        is Scene -> now.screen.world.clock
    }

    /** A new one each time: nothing of the last run is left. */
    private fun opening() = Opening(StartScreen(program, scenery, story))

    /** The keyboard repeats a key that is held; the game hears of it once. */
    fun down(code: Int, by: Any = code) {
        if (held.put(by, code) == null) keys += code
    }

    fun up(by: Any) {
        held -= by
    }

    /** A key without a keyboard. */
    fun press(code: Int) {
        keys += code
    }

    fun click(place: Pair<Int, Int>) {
        clicks += place
    }

    /** The window lost the keyboard, and with it what goes up now. */
    fun forgetKeys() {
        held.clear()
        keys.clear()
        clicks.clear()
    }

    fun pass() {
        val input = Input(keys.toList(), held.values.toSet(), clicks.toList())
        keys.clear()
        clicks.clear()
        val next = when (val now = now) {
            is Opening -> now.screen.pass(input, TICKS)
            is Scene -> now.screen.pass(input, TICKS)
        }
        now = when (next) {
            Next.Stay -> return
            Next.Leave -> opening()
            is Next.Start -> Scene((next.how shr 8) + 1, StartScene(program, scenery, starts, next.how))
        }
        // The new screen has its first picture before anything is shown of it.
        when (val now = now) {
            is Opening -> now.screen.pass(Input(), TICKS)
            is Scene -> now.screen.pass(Input(), TICKS)
        }
    }

    private companion object {
        const val TICKS = 2
    }
}
