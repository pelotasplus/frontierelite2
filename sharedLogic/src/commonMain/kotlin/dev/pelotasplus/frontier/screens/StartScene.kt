package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.numbers.Clock
import dev.pelotasplus.frontier.numbers.Moment
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.Starts

/** The view from our ship in its first port, [how] being what the choice of the start says. Nothing but the time goes on yet. */
class StartScene(program: Program, private val scenery: Scenery, private val starts: Starts, how: Int) {
    private val fixed = Palettes(program).fixed
    private val canvas = Canvas(scenery.art)
    private val on = Framebuffer()
    val world: World = starts.world((how shr 8) + 1)

    /** DS:20a3: how far away the outside view is, below 0. */
    private var away = 0xFF400000.toInt()

    /** DS:1f7b: for how many ticks a key is held. */
    private var heldFor = 0
    private var held = emptySet<Int>()

    var shown = Shown(on.pixels, world.colours.palette(fixed))
        private set

    fun pass(input: Input, ticks: Int): Next {
        if (Key.ESCAPE in input.keys) return Next.Leave
        val passed = minOf(ticks, TICKS)
        world.colours.free()
        goOn(stepOf(passed, PACE))
        for (key in input.keys) when (key) {
            Key.F1 -> world.look = Look.AHEAD
            Key.F2 -> world.look = Look.REAR
            Key.F3 -> world.look = Look.OUTSIDE
        }
        heldFor = if ((input.held - held).isEmpty()) minOf(heldFor + passed, 0x7FFF) else 1
        held = input.held
        if (world.look == Look.OUTSIDE) camera(stepOf(passed, PACE))
        val views = scenery.views
        views.paint(world, views.build(world), canvas)
        canvas.pixels.copyInto(on.pixels, 0, 0, Canvas.WIDTH * Canvas.HEIGHT)
        shown = Shown(on.pixels, world.colours.palette(fixed))
        return Next.Stay
    }

    private fun goOn(step: Int) {
        world.stamp = world.stamp % 0xFF + 1
        val clock = Clock(world.day, world.clock)
        clock.advance(step)
        world.day = clock.day
        world.clock = clock.fraction
        world.step = step
        val now = Moment(clock.day, clock.fraction)
        for (thing in world.things) if (thing.flag != 0 && thing.slot != world.ship) starts.orbits.move(thing, now)
    }

    /** el2m03:26a3: the keys that lead the camera around the ship. */
    private fun camera(time: Int) {
        val step = minOf(if (heldFor >= LONG) time * heldFor shr 4 else time, 0xFFFF)
        fun both(more: Int, less: Int) = (if (more in held) step shr 4 else 0) - (if (less in held) step shr 4 else 0)
        world.outsideAcross = world.outsideAcross + both(Key.LEFT, Key.RIGHT) and 0xFFFF
        world.outsideUp = world.outsideUp + both(Key.UP, Key.DOWN) and 0xFFFF
        if (Key.FARTHER in held) {
            away -= step shl 8
            if (away >= 0) away = FARTHEST
        }
        if (Key.NEARER in held) away = nearer(away + (step shl 8))
        world.outsideDistance = away ushr 16
    }

    /** No nearer than the ship is long. */
    private fun nearer(to: Int): Int {
        val shape = scenery.shapes[ModelTable.GAME, world.self.model]
        return minOf(to, -(shape.headWord(0x0E) shl shape.headWord(0x0A) + 7))
    }

    private companion object {
        const val LONG = 0x10
        const val FARTHEST = Int.MIN_VALUE + 1
    }
}
