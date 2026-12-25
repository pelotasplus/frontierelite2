package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.Colours
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Dice
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlacesTest {
    private val quarter = intArrayOf(0, 0, 0x7FFF, 0, 0x7FFF, 0, -0x7FFF, 0, 0)
    private val upright = intArrayOf(0x7FFF, 0, 0, 0, 0x7FFF, 0, 0, 0, 0x7FFF)

    private fun world() = World(Array(115) { SpaceObject(ByteArray(SpaceObject.SIZE), it, 0) }, Colours(), Dice()).apply { stamp = 7 }

    private fun World.thing(slot: Int, parent: Int, turns: Boolean, x: Long, y: Long, z: Long, axes: IntArray = upright) = things[slot].apply {
        put8(0x44, parent)
        put8(0x45, if (turns) 0xFF else 0)
        put16s(0, axes)
        this.x = x
        this.y = y
        this.z = z
    }

    /** What is seen from a turning space that itself is in a turning space: each turns what is in it. */
    @Test fun aSpaceThatTurnsInOneThatTurns() {
        val world = world()
        world.thing(3, 0, false, 1000, 0, 0, quarter)
        world.thing(4, 3, true, 0, 0, 0x100000, quarter)
        val thing = world.thing(5, 4, true, 0x200000, 0, 0)
        val place = world.place(thing)
        // Each place is turned by its own space only: z becomes x, x becomes -z. 14 bits of it are left.
        for ((ours, wanted) in place.zip(listOf(0x100000L + 1000, 0L, -0x200000L))) assertTrue(ours - wanted in -0x200..0x200, "${place.toList()}")
        assertContentEquals(place, world.place(thing))
    }

    @Test fun aPlaceIsKeptForAPass() {
        val world = world()
        val thing = world.thing(3, 0, false, 5, 6, 7)
        assertEquals(listOf(5L, 6L, 7L), world.place(thing).toList())
        world.thing(4, 3, false, 1, 1, 1)
        assertEquals(listOf(6L, 7L, 8L), world.place(world.things[4]).toList())
        world.things[3].x = 100
        world.stamp = 8
        assertEquals(listOf(101L, 7L, 8L), world.place(world.things[4]).toList())
    }

    @Test fun placesComeRoundAtTheEndOf64Bits() {
        val world = world()
        world.thing(3, 0, false, Long.MAX_VALUE, Long.MIN_VALUE, 0)
        val thing = world.thing(4, 3, false, 2, -1, 0)
        assertEquals(listOf(Long.MIN_VALUE + 1, Long.MAX_VALUE, 0L), world.place(thing).toList())
        val eye = world.thing(5, 3, false, Long.MIN_VALUE, 0, 0)
        assertEquals(listOf(Long.MIN_VALUE + 2, -1L, 0L), world.near(thing, eye).toList())
    }
}
