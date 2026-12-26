package dev.pelotasplus.frontier.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Opl2Test {
    /** A plain sine on channel 0. */
    private fun chip() = Opl2().apply {
        set(0x20, 0x21)
        set(0x23, 0x21)
        set(0x40, 0x3F)
        set(0x43, 0)
        set(0x60, 0xF0)
        set(0x63, 0xF0)
        set(0x80, 0x0F)
        set(0x83, 0x0F)
        set(0xA0, 0x44)
    }

    private fun Opl2.loudest(many: Int) = (1..many).maxOf { next() }

    /** The two tables come from sines and powers: no platform may round one of them otherwise. */
    @Test fun theSameTables() {
        assertEquals(listOf(65_406 to 2137, 755_374 to 4084), Opl2.tables().map { it.sum() to it.max() })
    }

    @Test fun aNoteStartsAndEnds() {
        val chip = chip()
        assertEquals(0, chip.loudest(500))
        chip.set(0xB0, 0x32)
        assertTrue(chip.loudest(500) > 4000)
        chip.set(0xB0, 0x12)
        chip.loudest(5000)
        assertEquals(0, chip.loudest(500))
    }

    /** Let go and struck again within one tick: two samples are enough for the chip to see it, and the note begins anew. */
    @Test fun lettingGoAndStriking() {
        fun after(samples: Int): List<Int> {
            val chip = chip()
            chip.set(0xB0, 0x32)
            chip.loudest(1000 + 17)
            chip.set(0xB0, 0x12)
            repeat(samples) { chip.next() }
            chip.set(0xB0, 0x32)
            return List(200) { chip.next() }
        }
        val fresh = chip().run { set(0xB0, 0x32); List(200) { next() } }
        assertEquals(fresh.drop(8), after(2).drop(8))
        assertTrue(fresh.drop(8) != after(0).drop(8), "In one moment nobody sees it.")
    }

    @Test fun aRegisterThatIsNone() {
        val chip = Opl2()
        for (register in 0..0xFF) for (value in intArrayOf(0xFF, 0)) chip.set(register, value)
        chip.write(0x388, 0x20)
        chip.write(0x42, 9)
        repeat(100) { chip.next() }
    }
}
