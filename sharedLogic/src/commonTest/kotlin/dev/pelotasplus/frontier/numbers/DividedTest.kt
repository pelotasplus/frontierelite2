package dev.pelotasplus.frontier.numbers

import kotlin.test.Test
import kotlin.test.assertEquals

class DividedTest {
    @Test
    fun aPartOfTheWhole() = assertEquals(0x4000_0000u, divided(1u, 2u))

    /** The original's loop fills up with ones where the result does not fit; it does not start again from nothing. */
    @Test
    fun moreThanTheWhole() {
        assertEquals(0x7FFF_FFFCu, divided(0x636E_92D9u, 0x636E_92D8u))
        assertEquals(0x7FFF_FFFFu, divided(0x26_AB8Au, 0x26_A6FCu))
        assertEquals(0x7FFF_FFFFu, divided(5u, 0u))
    }
}
