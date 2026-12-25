package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.galaxy.PlacedText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceTextTest {
    @Test fun readsPlaces() {
        assertEquals(listOf(0, 0), readPlace("0,0"))
        assertEquals(listOf(-3, 4, 2), readPlace(" -3, 4, 2 "))
    }

    @Test fun whatIsNoPlace() {
        for (text in listOf("", " ", "1", "1,2,3,4", "99999999999,0", "a,b", "1,", ",", "1.5,2")) assertNull(readPlace(text), text)
    }

    @Test fun textsBesideEachOtherMakeALine() {
        val left = PlacedText(10, 0x69, "Mass".encodeToByteArray() + byteArrayOf(0x1E, 0x29) + "3 Earths".encodeToByteArray() + 0x0D + "Ports".encodeToByteArray())
        val right = PlacedText(0x52, 0x73, "None".encodeToByteArray())
        val name = PlacedText(10, 0x5F, "Io".encodeToByteArray())
        assertEquals(listOf("Io", "Mass 3 Earths", "Ports None"), asLines(listOf(right, left, name)))
    }
}
