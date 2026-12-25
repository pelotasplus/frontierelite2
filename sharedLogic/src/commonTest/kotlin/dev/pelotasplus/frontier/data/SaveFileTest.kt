package dev.pelotasplus.frontier.data

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SaveFileTest {
    /** Parts of the right lengths that hold a number at each place, but for the [zeros] before the last byte of the objects. */
    private fun made(zeros: Int = 0, last: Byte = 1) = SaveFile(
        filled(0x80EE).also {
            it.fill(0, it.size - 1 - zeros, it.size - 1)
            it[it.size - 1] = last
        },
        filled(0x100), filled(0x100), filled(0x360A), filled(0x51),
    )

    private fun filled(size: Int) = ByteArray(size) { (it % 7 + 1).toByte() }

    private fun assertSame(expected: SaveFile, found: SaveFile?) {
        assertNotNull(found)
        for ((a, b) in expected.parts zip found.parts) assertContentEquals(a, b)
    }

    // Without zeros a save would be too long to be read, so the globals have one long run.
    private fun short(save: SaveFile) = save.also { it.globals.fill(0, 0x100, 0x3000) }

    @Test fun runsOfZeros() {
        for (zeros in listOf(1, 255, 256, 257, 513)) {
            val save = short(made(zeros))
            assertSame(save, SaveFile.read(save.write()))
        }
    }

    @Test fun oneMoreByteMakesItEven() {
        val even = short(made(1)).write()
        val odd = short(made(1).also { it.globals[0x20] = 0 })
        assertEquals(0, even.size % 2)
        assertEquals(0, odd.write().size % 2)
        val (one, other) = listOf(even to short(made(1)).write(9), odd.write() to odd.write(9)).map { (a, b) -> a.contentEquals(b) }
        assertEquals(setOf(true, false), setOf(one, other), "one of the two has a byte to fill in")
        assertSame(odd, SaveFile.read(odd.write(9)))
    }

    /** ORIGINAL BUG: it writes such a file, and can not read it. */
    @Test fun aLoneZeroAtTheEndIsNotWritten() {
        for (zeros in listOf(0, 256, 512)) assertFails { short(made(zeros, last = 0)).write() }
        for (zeros in listOf(1, 255, 257)) {
            val save = short(made(zeros, last = 0))
            assertSame(save, SaveFile.read(save.write()))
        }
    }

    @Test fun whatIsRefused() {
        val good = short(made(3)).write()
        assertNotNull(SaveFile.read(good))
        assertNull(SaveFile.read(ByteArray(0)))
        assertNull(SaveFile.read(good.copyOf(0x256)))
        assertNull(SaveFile.read(good.copyOf(good.size - 1)))
        assertNull(SaveFile.read(good.copyOf(good.size + 2)))
        assertNull(SaveFile.read(good.copyOf(0xB850)))
        assertNull(SaveFile.read(good.copyOf().also { it[0] = 0x10 }))
        // The key itself. The check is a weak one: more than a quarter of all changed bytes before it are not noticed.
        for (at in good.size - 4..<good.size) assertNull(SaveFile.read(good.copyOf().also { it[at] = (it[at] + 1).toByte() }))
        assertFails { SaveFile(ByteArray(3), ByteArray(0x100), ByteArray(0x100), ByteArray(0x360A), ByteArray(0x51)) }
    }
}
