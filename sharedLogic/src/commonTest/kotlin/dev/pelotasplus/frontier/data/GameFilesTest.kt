package dev.pelotasplus.frontier.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalStdlibApi::class)
class GameFilesTest {
    private fun problem(files: Map<String, ByteArray>) = assertFailsWith<ImportException> { GameFiles.open(files) }.message!!

    @Test fun namesTheFirstMissingFile() = assertEquals("frontier.exe is missing.", problem(emptyMap()))

    @Test fun namesTheUnknownFile() {
        val message = problem(GameFiles.needed.associateWith { ByteArray(10) } - "frontier.exe" + ("game/FRONTIER.EXE" to "MZ".encodeToByteArray()))
        assertTrue("frontier.exe" in message && "another release" in message, message)
    }

    /** A zip that holds only an empty readme.txt. */
    private val zip = (
        "504b0304140000000000000021000000000000000000000000000a000000726561646d652e747874504b010214031400000000000000210000000000" +
        "00000000000000000a0000000000000000000000800100000000726561646d652e747874504b0506000000000100010038000000280000000000"
    ).hexToByteArray()

    @Test fun aZipAmongTheFilesIsOpened() {
        assertEquals("frontier.exe is missing.", problem(mapOf("game.ZIP" to zip)))
        assertTrue("game.zip" in problem(mapOf("game.zip" to ByteArray(30))))
    }

    @Test fun aLargeZipIsNamed() = assertEquals("film.zip: The zip is too large to be the game.", problem(mapOf("a/film.zip" to ByteArray(GameFiles.MOST + 1))))

    @Test fun whatIsWorthReading() {
        val names = listOf("frontier.exe", "C:\\X\\EL2G.GRF", "a/Game.Zip", "film.avi", "zip", "frontier.exe.txt", "", "el2setup.ovl")
        assertEquals(names.take(3), names.filter { GameFiles.mayHold(it) })
    }

    @Test fun aShortEl2m12IsRefused() {
        for (size in listOf(0, 1, 0x200, 0x4E6F)) assertTrue(!GameFiles.isKnown("el2m12.ovl", ByteArray(size)))
    }

    @Test fun readingPastTheEndIsAnError() {
        val bytes = Bytes(byteArrayOf(1, 2, 3))
        assertEquals(0x0302, bytes.u16(1))
        for (read in listOf<() -> Any>({ bytes.u8(3) }, { bytes.u8(-1) }, { bytes.u16(2) }, { bytes.i32(0) }, { bytes.copy(2, 2) }, { bytes.untilZero(0) })) {
            assertFailsWith<ImportException> { read() }
        }
    }
}
