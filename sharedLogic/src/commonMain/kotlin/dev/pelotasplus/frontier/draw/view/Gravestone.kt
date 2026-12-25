package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.ModelTable
import dev.pelotasplus.frontier.draw.model.Sight
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject

/**
 * The end of a commander, main:0310: a stone with the name and the date comes from far away, turning. ORIGINAL BUG, and the only
 * one that is mended: the game switches the pointer off first, which destroys the address of the stone, and the screen stays black.
 */
class Gravestone(private val scenery: Scenery) {
    /** [passed] is the time since it began, 994 for a tick; the date is the world's. */
    fun paint(world: World, name: ByteArray, passed: Int, canvas: Canvas, on: Framebuffer, leftovers: Leftovers = Leftovers.NONE) {
        val away = FROM - passed
        val record = SpaceObject(ByteArray(SpaceObject.SIZE), 0, 0)
        record.put16s(0, scenery.numbers.spun(0, away shr 1))
        record.put32(PLACE_Z, maxOf(away, NEAREST))
        record.put16(MODEL, STONE)
        name.copyInto(record.bytes, NAME, 0, minOf(name.size, SpaceObject.SIZE - NAME - 1))
        scenery.alone(world, record, ModelTable.SMALL, STACK, Sight(IntArray(9), intArrayOf(LIGHT, 0, LIGHT), world.shades), canvas, on, leftovers, BLACK)
    }

    /** After 19 seconds. */
    fun over(passed: Int): Boolean = FROM - passed <= GONE

    private companion object {
        const val FROM = 0x3D090
        const val NEAREST = 0x88B8
        const val GONE = -0xAAE60
        const val BLACK = 0
        const val STONE = 6
        const val LIGHT = 0x5A82
        const val STACK = 0xF8D8
        const val PLACE_Z = 0x1C
        const val MODEL = 0x5A
        const val NAME = 0xF6
    }
}
