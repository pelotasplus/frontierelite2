package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palette
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Gravestone
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.TimeWords
import dev.pelotasplus.frontier.rules.travel.TimeControl
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Keyboard
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.Pointer
import dev.pelotasplus.frontier.screens.Shown

/** A game as the player sees it, from the first port to the stone at its end. [how] is what the choice of the start says. */
class FlightScreen(program: Program, private val scenery: Scenery, how: Int) {
    private lateinit var pages: Pages

    // UNTIL STEP 5: nobody hunts the player, who has nothing to fight with.
    val game = Game(program, scenery, (how shr 8) + 1, isPeaceful = true) { rules -> Pages(rules).also { pages = it } }
    private val state = game.state
    private val fixed = Palettes(program).fixed
    private val keyboard = Keyboard(state, ::meaning)
    private val pointer = Pointer(state)
    private val clicks = ArrayDeque<Pair<Int, Int>>()

    /** Since when the stone comes nearer; below 0 the game goes on. */
    private var stone = -1

    var shown = Shown(pages.on.pixels, palette())
        private set

    init {
        state.devices.hasMouse = true
    }

    /** One pass; the timer has gone on by [ticks]. */
    fun pass(input: Input, ticks: Int): Next {
        if (stone >= 0) return stone(input, ticks)
        hear(input)
        // A pause of the browser or the machine is no time of the game.
        val passed = minOf(ticks, MOST_TICKS)
        game.pass(Input(), passed)
        keyboard.tick(passed)
        pointer.tick(passed)
        if (game.isOver) {
            stone = 0
            return stone(Input(), ticks = 0)
        }
        shown = state.loop.hasNoPointer.let { Shown(if (it) pages.on.pixels.copyOf() else pages.withPointer(), palette(), hasPointer = !it) }
        return Next.Stay
    }

    private fun hear(input: Input) {
        keyboard.hold(input)
        input.clicks.forEach { if (clicks.size < MOST_CLICKS) clicks.addLast(it) }
        if (input.buttons and RIGHT != 0) {
            // It steers. The left one is down as well then, but chooses nothing.
            pointer.pass(pages.areas(), input.motion, input.buttons or if (clicks.isEmpty()) 0 else LEFT)
            clicks.clear()
            return keyboard.hear(input)
        }
        input.place?.let(::pointTo)
        val click = clicks.removeFirstOrNull()
        if (click != null) {
            // Up and down between two passes, which the button's state at a pass does not tell.
            pointer.pass(emptyList(), NOWHERE, 0)
            pointTo(click)
            pointer.pass(pages.areas(), NOWHERE, LEFT)
        } else pointer.pass(pages.areas(), NOWHERE, input.buttons)
        keyboard.hear(input)
    }

    /** Second keys, for what a browser or the machine keeps to itself: 5 is F5, and the brackets are the next slower and faster pace. */
    private fun meaning(key: Int): Int {
        val pace = TimeControl.number(state.time.pace)
        return when (key) {
            '5'.code -> Key.F5
            '['.code -> if (pace > 0) TimeControl.FIRST + pace - 1 else key
            ']'.code -> TimeControl.FIRST + minOf(pace + 1, TimeControl.MOST)
            else -> key
        }
    }

    private fun pointTo(place: Pair<Int, Int>) {
        state.devices.x = place.first
        state.devices.y = place.second
    }

    private fun palette(): Palette = state.world.colours.palette(fixed).let { made ->
        val flat = pages.colours ?: return@let made
        Palette(made.rgb.copyOf().also { flat.copyInto(it, 3 * OF_THE_VIEW) })
    }

    // ------------------------------------------------------------- the end

    private val gravestone by lazy { Gravestone(scenery) }
    private val canvas by lazy { Canvas(scenery.art) }

    /** main:0310. Any key ends it. */
    private fun stone(input: Input, ticks: Int): Next {
        if (input.keys.isNotEmpty() || input.clicks.isNotEmpty()) return Next.Leave
        stone += stepOf(minOf(ticks, MOST_TICKS), TimeWords.NORMAL)
        if (gravestone.over(stone)) return Next.Leave
        val world = state.world
        world.colours.free()
        world.detail = world.detail.also { it[0] = maxOf(it[0], 0) }
        gravestone.paint(world, state.career.name, stone, canvas, pages.on)
        shown = Shown(pages.on.pixels.copyOf(), world.colours.palette(fixed))
        return Next.Stay
    }

    private companion object {
        const val MOST_TICKS = 2
        const val MOST_CLICKS = 4
        const val LEFT = 1
        const val RIGHT = 2
        val NOWHERE = 0 to 0
        /** From this colour on a page has its own. */
        const val OF_THE_VIEW = 0x80
    }
}
