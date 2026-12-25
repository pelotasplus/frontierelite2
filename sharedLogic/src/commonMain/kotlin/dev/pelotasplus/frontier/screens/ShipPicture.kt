package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.paint.DrawList
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject

/** A ship on a page, turning before the camera. */
class ShipPicture(private val side: MapSide) {
    private val state = side.state
    private val world = state.world

    /** Over what is there: the ship of this [record], once for each of [stacks], where that of the original stands. */
    fun draw(record: SpaceObject, on: Framebuffer, leftovers: Leftovers, vararg stacks: Int) {
        val desk = state.desk
        record.put16s(0, state.numbers.spun(desk.shipAcross, desk.shipUp))
        for (n in 0..2) record.put32(PLACE + 4 * n, desk.shipPlace[n])
        record.put16(HOUR, world.clock ushr 10)
        val scenery = side.scenery
        val list = DrawList(world.listTop, stacks[0])
        val sight = Sight(IntArray(9), world.light, world.shades)
        for (stack in stacks) {
            list.stack = stack
            if (scenery.shapes.has(ModelTable.GAME, record.model)) scenery.models.putReady(
                list, world.colours, scenery.shapes[ModelTable.GAME, record.model], Bytes(record.bytes), sight, world.dice, world.day, world.detail, leftovers,
            )
        }
        val canvas = side.canvas
        on.pixels.copyInto(canvas.pixels, 0, 0, MapSide.SIZE)
        world.colours.settle()
        scenery.painter.paint(list, world.colours, canvas)
        world.colours.air = list.air ?: world.air
        canvas.pixels.copyInto(on.pixels, 0, 0, MapSide.SIZE)
    }

    private companion object {
        const val PLACE = 0x14
        const val HOUR = 0x72
    }
}
