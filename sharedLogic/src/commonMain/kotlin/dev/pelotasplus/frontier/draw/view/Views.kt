package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.model.Models
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.draw.paint.Painter
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.numbers.Numbers

/** The whole 3D view, entry 3 of el2m03 and main:02fb. */
class Views(program: Program, private val numbers: Numbers, private val shapes: Shapes, models: Models, private val painter: Painter) {
    internal val tools = Tools(program, numbers, shapes, models)

    /**
     * What is to be drawn for the [world] in this [state], which may have changed already in this pass. Asks its dice and its
     * colours, and moves on what belongs to the view.
     */
    fun build(world: World, leftovers: Leftovers = Leftovers.NONE, state: Int = world.state): DrawList {
        val pass = ViewPass(tools, world, leftovers)
        when (state) {
            CLOUDS -> pass.clouds(world, leftovers.filling)
            in OUTDOORS -> {
                if (state in LANDED) world.keepsAboveTheGround()
                outdoors(pass, world)
            }
            else -> pass.docking(world, state, numbers, leftovers.filling)
        }
        if (state != CLOUDS && world.target != 0) world.targetEntry = world.colours.ask(TARGET)
        return pass.list
    }

    private fun outdoors(pass: ViewPass, world: World) {
        val eye = world.camera(numbers, shapes)
        if (world.look == Look.OUTSIDE && blocked(world, eye)) return
        if (world.sky && s16(world.haze) >= 0) pass.sky(eye.thing)
        pass.things(eye)
    }

    /** The same for the view as it is now, asked by who moves the camera. */
    fun isHidden(world: World): Boolean = blocked(world, world.camera(numbers, shapes))

    /** el2m03:23f2: is the camera of the outside view inside something? Then nothing is drawn. */
    private fun blocked(world: World, eye: Eye): Boolean {
        val back = eye.thing.axes.let { intArrayOf(s16(-it[2]), s16(-it[5]), s16(-it[8])) }
        val hit = Ray(world, numbers, shapes).cast(eye.thing, back, IN_FRONT, 0, Ray.PLACE or Ray.NORMAL or Ray.SIDE)
        return hit != null && hit.distance.toInt() == 0
    }

    /**
     * Gives the colours that [build] asked for their numbers, and paints. The [canvas] keeps what is on it when the world says
     * so, and always under the scenes of a docking. Colours are freed elsewhere: once in a pass, before the next one is built.
     */
    fun paint(world: World, list: DrawList, canvas: Canvas) {
        if (!world.keepsView && (world.state == CLOUDS || world.state in OUTDOORS)) canvas.clear(BEHIND_ALL)
        world.colours.settle()
        painter.paint(list, world.colours, canvas)
        world.colours.air = list.air ?: world.air
    }

    private companion object {
        const val BEHIND_ALL = 0x7F
        const val CLOUDS = 0x08
        val LANDED = setOf(0x5C, 0x60, 0x64, 0x68)
        val OUTDOORS = setOf(0x00, 0x04, 0x0C, 0x10, 0x14, 0x48, 0x4C, 0x58, 0x6C, 0x70) + LANDED
        const val TARGET = 0x292
        const val IN_FRONT = 0x0AUL
    }
}
