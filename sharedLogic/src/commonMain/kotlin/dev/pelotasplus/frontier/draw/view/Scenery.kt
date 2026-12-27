package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Models
import dev.pelotasplus.frontier.draw.model.Shapes
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.paint.Painter
import dev.pelotasplus.frontier.draw.sharp.SharpPainter
import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Font
import dev.pelotasplus.frontier.texts.Names
import dev.pelotasplus.frontier.texts.Texts

/** All that draws in three dimensions, made once from the player's files. */
class Scenery(program: Program) {
    val numbers = Numbers(program)
    val names = Names(program)
    val texts = Texts(program, names)
    val galaxy = Galaxy(program, numbers, texts, names)
    val font = Font(program)
    val shapes = Shapes(program)
    val art by lazy { Art(program) }
    val models = Models(program, shapes, numbers, texts)
    val painter = Painter(program, font)
    val easel = Easel(painter) { SharpPainter(program, art, font) }
    val views = Views(program, numbers, shapes, models, easel)

    /** One model alone that stands ready before the camera, as its [record] says, and nothing else: [stack] is where that of the original stands, [behind] the colour around it. */
    internal fun alone(
        world: World, record: SpaceObject, table: ModelTable, stack: Int, sight: Sight, canvas: Canvas, on: Framebuffer, leftovers: Leftovers,
        behind: Int,
    ) {
        val list = world.newList(stack - SCRATCH)
        models.putReady(list, world.colours, shapes[table, record.model], record.data, sight, world.dice, world.day, world.detail, leftovers)
        on.pixels.fill(0)
        easel.paint(world, list, canvas, behind, on)
    }

    private companion object {
        const val SCRATCH = 0xC0
    }
}
