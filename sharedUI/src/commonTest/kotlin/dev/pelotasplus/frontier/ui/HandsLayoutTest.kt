package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.screens.Hands
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where picture and buttons stand on each screen there may be. */
class HandsLayoutTest {
    private val sizes = listOf(568 to 320, 640 to 360, 880 to 411, 914 to 411, 952 to 427, 1024 to 768, 800 to 600, 411 to 914, 360 to 640, 768 to 1024, 700 to 700)
    private val densities = listOf(1f, 1.3f, 2.3f, 2.6f, 2.625f, 2.8f, 3f)
    private val withPad = Hands.entries - listOf(Hands.NONE, Hands.WRITING, Hands.ASKED, Hands.LETTERS)

    private fun all(what: (width: Int, height: Int, density: Float, name: String) -> Unit) {
        for ((wide, high) in sizes) for (density in densities) what((wide * density).toInt(), (high * density).toInt(), density, "$wide by $high, $density")
    }

    private fun Stage.room() = Room(left, top, width, height)
    private fun Room.isBeside(other: Room) = left + width <= other.left || other.left + other.width <= left || top + height <= other.top || other.top + other.height <= top

    @Test fun nothingOverlapsAndAllIsInside() = all { width, height, density, name ->
        for (hands in withPad) {
            val layout = layoutOf(width, height, density, hands)
            assertEquals(keysOf(hands).toSet(), layout.pad.map { it.key }.toSet(), "$name, $hands")
            val rooms = layout.pad.map { it.key.name to it.room } + ("the corner" to assertNotNull(layout.corner)) + ("the picture" to layout.stage.room())
            for ((i, one) in rooms.withIndex()) {
                val room = one.second
                assertTrue(room.left >= 0 && room.top >= 0 && room.left + room.width <= width && room.top + room.height <= height, "$name, $hands: ${one.first} is cut off")
                for (other in rooms.drop(i + 1)) assertTrue(room.isBeside(other.second), "$name, $hands: ${one.first} on ${other.first}")
            }
        }
    }

    @Test fun aThumbHitsThem() = all { width, height, density, name ->
        for (hands in withPad) for (one in layoutOf(width, height, density, hands).pad) {
            assertTrue(one.room.width >= 44 * density && one.room.height >= 44 * density, "$name: ${one.key}")
        }
    }

    @Test fun thePictureIsLarge() = all { width, height, density, name ->
        val stage = layoutOf(width, height, density, Hands.FLIGHT).stage
        assertTrue(abs(stage.width * 3 - stage.height * 4) <= 4, name)
        assertTrue(stage.height * 5 >= minOf(width, height) * 2, "$name: ${stage.height}")
        // On a long phone nothing is lost.
        if (width >= 880 * density && height == (411 * density).toInt()) assertEquals(height, stage.height, name)
    }

    /** What a thumb rests on does not move, and nothing moves under a finger. */
    @Test fun nothingMoves() = all { width, height, density, name ->
        val flight = layoutOf(width, height, density, Hands.FLIGHT)
        fun HandsLayout.at(key: PadKey) = pad.first { it.key == key }.room.run { left to top }
        for (hands in withPad) {
            val layout = layoutOf(width, height, density, hands)
            assertEquals(flight.stage.run { listOf(left, top, width, this.height) }, layout.stage.run { listOf(left, top, width, this.height) }, "$name, $hands")
            for (key in keysOf(Hands.FLIGHT)) if (key in keysOf(hands)) assertEquals(flight.at(key), layout.at(key), "$name, $hands, $key")
        }
    }

    /** The steering hand is the right one: fire is there, the speed on the other side. */
    @Test fun eachThumbHasItsOwn() {
        val layout = layoutOf(914, 411, 1f, Hands.FLIGHT)
        fun at(key: PadKey) = layout.pad.first { it.key == key }.room
        assertTrue(at(PadKey.FIRE).left > layout.stage.left + layout.stage.width)
        for (key in listOf(PadKey.FASTER, PadKey.SLOWER)) assertTrue(at(key).left + at(key).width < layout.stage.left)
        assertEquals(148, at(PadKey.FASTER).width)
        assertEquals(411, at(PadKey.SLOWER).run { top + height })
    }

    @Test fun withoutHandsThePictureIsAlone() = all { width, height, density, name ->
        val layout = layoutOf(width, height, density, Hands.NONE)
        assertEquals(stageIn(width, height).width, layout.stage.width, name)
        assertTrue(layout.pad.isEmpty() && layout.corner == null)
    }

    @Test fun aTinyWindow() {
        for ((width, height) in listOf(200 to 150, 0 to 0, 1 to 1000, 1000 to 1, 297 to 900, 900 to 100)) for (hands in Hands.entries) {
            val layout = layoutOf(width, height, 1f, hands)
            assertTrue(layout.pad.isEmpty(), "$width by $height")
            assertNull(layout.corner)
            assertEquals(stageIn(width, height).width, layout.stage.width)
        }
    }

    /** `Enter` would save a game on the page of the files. */
    @Test fun whatWritesNothing() {
        for (key in listOf(PadKey.FASTER, PadKey.SLOWER)) assertNull(key.code)
        assertEquals(0x1C to 0x36, PadKey.FASTER.scan to PadKey.SLOWER.scan)
        assertEquals(PadKey.entries.size, PadKey.entries.count { it.spoken.isNotEmpty() && (it.scan != null || it.code != null) })
    }
}
