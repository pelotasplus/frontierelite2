package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.audio.Silent
import dev.pelotasplus.frontier.audio.Slots
import dev.pelotasplus.frontier.audio.Tune
import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.Cockpit

/** The opening with the choice of a start, main:00a3, from its beginning. With [isEndless] music a tune plays already, and goes on. */
class StartScreen(
    program: Program, scenery: Scenery, private val opening: Opening, private val sounds: Slots = Silent, isEndless: Boolean = false, dice: Dice = Dice(),
) {
    private val fixed = Palettes(program).fixed
    private val areas = program["loader_data"].let { data -> List(BOXES) { i -> IntArray(5) { data.u16(AREAS + 10 * i + 2 * it) } } }
    private val world = World(Array(SLOTS) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, Colours(), dice).apply {
        clock = Opening.BEGINS
        listTop = LIST_TOP
    }
    private val canvas = Canvas(scenery.art)
    private val on = Framebuffer()

    /** What was chosen while the space bar is down. */
    private var waiting: Next.Start? = null

    init { if (!isEndless) sounds.tune(Tune.OPENING) }

    val clock: Int get() = world.clock
    /** How many rows of the window stand for the 200 of the original's screen, for the sharp picture; null for the original's alone. */
    var rows: Int? by world::rows

    var shown = Shown(on.pixels, world.colours.palette(fixed))
        private set

    fun pass(input: Input, ticks: Int): Next {
        waiting?.let { return if (Cockpit.SPACE in input.held) Next.Stay else it }
        world.colours.free()
        world.clock += stepOf(minOf(ticks, TICKS), PACE)
        // After the last scene all begins again.
        if (opening.at(world.clock) == null) sounds.tune(Tune.OPENING)
        opening.scene(world, canvas, on)
        val chosen = (input.keys + input.clicks.map(::keyAt)).firstOrNull()?.let(::key)
        // Each picture that shows the choice ends it.
        if (world.titled && world.clock >= Opening.CHOICE) sounds.endTune()
        opening.words(world, on)
        shown = on.shown(world.colours.palette(fixed), isSharp = rows != null)
        if (chosen == null) return Next.Stay
        if (Cockpit.SPACE in input.held) {
            waiting = chosen
            return Next.Stay
        }
        return chosen
    }

    /** A key shows the choice, and one more starts like 1. */
    private fun key(code: Int): Next.Start? = when (code) {
        '1'.code -> Next.Start(0x001)
        '2'.code -> Next.Start(0x101)
        '3'.code -> Next.Start(0x201)
        // From the file that was used last, and from the list.
        '4'.code -> Next.Start(0x501)
        '5'.code -> Next.Start(0x401)
        else -> if (world.clock >= Opening.CHOICE) Next.Start(0x001) else {
            world.clock = Opening.CHOICE
            null
        }
    }

    /**
     * The key of a box, borders included. The original does nothing for a click elsewhere; here the line beside a box that is seen counts as the box, for a finger
     * goes for the words, and the rest is any other key, for who has none.
     */
    private fun keyAt(place: Pair<Int, Int>): Int {
        val (x, y) = place
        val box = areas.lastOrNull { (left, top, right, bottom) -> x in left..right && y in top..bottom }
            ?: if (world.clock < Opening.CHOICE) null else areas.lastOrNull { (left, top, _, bottom) -> x >= left - BESIDE && y in top - BESIDE..bottom + BESIDE }
        return box?.get(4) ?: Key.OTHER
    }

    private companion object {
        const val AREAS = 0x43
        const val BOXES = 5
        const val SLOTS = 115
        /** Half of what is between two boxes. */
        const val BESIDE = 6
        const val LIST_TOP = 0x0E
    }
}
