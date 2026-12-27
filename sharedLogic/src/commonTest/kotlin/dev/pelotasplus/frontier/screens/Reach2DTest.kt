package dev.pelotasplus.frontier.screens

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What a finger means that is thicker than what it points at. */
class Reach2DTest {
    private val rows = listOf(Area(20, 20, 30, 30, 1), Area(20, 40, 30, 50, 2))
    private fun List<Area>.at(x: Int, y: Int) = nearest(x, y)?.code

    /** As a click of the mouse: of two that hold the point the last. */
    @Test fun inside() {
        val both = rows + Area(25, 25, 60, 60, 3)
        assertEquals(1, both.at(20, 20))
        assertEquals(3, both.at(25, 25))
        assertEquals(3, both.at(30, 45))
    }

    @Test fun between() {
        assertEquals(1, rows.at(25, 34))
        assertEquals(2, rows.at(25, 36))
    }

    @Test fun equalsAreTheLast() = assertEquals(2, rows.at(25, 35))

    @Test fun eightPointsBeside() {
        assertEquals(1, rows.at(12, 25))
        assertNull(rows.at(11, 25))
        assertEquals(1, rows.at(38, 25))
        assertNull(rows.at(39, 25))
        assertEquals(1, rows.at(25, 12))
        assertNull(rows.at(25, 11))
        assertEquals(2, rows.at(38, 58))
        assertNull(rows.at(38, 59))
        assertNull(emptyList<Area>().nearest(0, 0))
    }

    /** What is clicked for a place is that place's, also when others lie over its middle. */
    @Test fun aPointOfItsOwn() {
        assertEquals(25 to 25, rows.pointIn(rows[0]))
        val covered = rows + Area(22, 22, 40, 40, 3)
        val (x, y) = covered.pointIn(rows[0])
        assertEquals(1, assertNotNull(covered.nearest(x, y, 0)).code)
    }
}
