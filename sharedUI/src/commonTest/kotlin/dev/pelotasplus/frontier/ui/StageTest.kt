package dev.pelotasplus.frontier.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StageTest {
    private fun sizes(width: Int, height: Int) = stageIn(width, height).let { listOf(it.left, it.top, it.width, it.height) }

    @Test fun theLargestThatFits() {
        assertEquals(listOf(0, 0, 1024, 768), sizes(1024, 768))
        assertEquals(listOf(240, 0, 1440, 1080), sizes(1920, 1080))
        assertEquals(listOf(0, 887, 300, 225), sizes(300, 2000))
        assertEquals(listOf(33, 0, 133, 100), sizes(200, 100))
    }

    @Test fun nothingInNothing() {
        for ((width, height) in listOf(0 to 0, 0 to 10, 10 to 0, 1 to 1, -5 to 7)) {
            val stage = stageIn(width, height)
            for (x in -1..2) for (y in -1..2) stage.place(x, y)?.let { (a, b) -> assertEquals(true, a in 0..319 && b in 0..199) }
        }
        assertNull(stageIn(0, 0).place(0, 0))
        assertEquals(listOf(0, 0, 1, 0), sizes(1, 1))
    }

    @Test fun theCornersOfThePicture() {
        for ((width, height) in listOf(1024 to 768, 1920 to 1080, 300 to 2000, 320 to 240, 2561 to 1441)) {
            val stage = stageIn(width, height)
            val right = stage.left + stage.width - 1
            val bottom = stage.top + stage.height - 1
            assertEquals(0 to 0, stage.place(stage.left, stage.top))
            assertEquals(319 to 0, stage.place(right, stage.top))
            assertEquals(0 to 199, stage.place(stage.left, bottom))
            assertEquals(319 to 199, stage.place(right, bottom))
            for ((x, y) in listOf(stage.left - 1 to stage.top, right + 1 to bottom, stage.left to stage.top - 1, right to bottom + 1)) assertNull(stage.place(x, y))
        }
    }
}
