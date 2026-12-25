package dev.pelotasplus.frontier.data

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalStdlibApi::class)
class ZipTest {
    /** Made with Python's zipfile: a.txt stored, dir/B.TXT with fixed codes, c.bin with codes of its own. */
    private val zip = (
        "504b03041400000000000000411bcf622019050000000500000005000000612e747874706c61696e504b03041400000008000000411b97bf0ac40800" +
        "00000c000000090000006469722f422e5458544b4c4a4e84a21400504b03041400000008000000411b68941fda630000008813000005000000632e62" +
        "696eedccd10d80200c05c0d95a0b8d456a51815d9cdeb884f1e3dd004744bc48d2b5d4380767f36326dbbb584cf59e7d6870b9b48973a58d2abb34bd" +
        "0a870ecfdd758649df2dcdc32df338a39655932c4c2fdcb871e3c68d1bf707f70d0000000000bff700504b010214031400000000000000411bcf6220" +
        "190500000005000000050000000000000000000000800100000000612e747874504b010214031400000008000000411b97bf0ac4080000000c000000" +
        "0900000000000000000000008001280000006469722f422e545854504b010214031400000008000000411b68941fda63000000881300000500000000" +
        "00000000000000800157000000632e62696e504b050600000000030003009d000000dd0000000000"
    ).hexToByteArray()

    private val c = ByteArray(5000) { if (it < 2000) ((it * it shr 3) % 23 + 65).toByte() else 'z'.code.toByte() }

    @Test fun readsStoredAndDeflated() {
        val files = Zip.read(zip)
        assertEquals(setOf("a.txt", "dir/B.TXT", "c.bin"), files.keys)
        assertEquals("plain", files.getValue("a.txt").decodeToString())
        assertEquals("abcabcabcabd", files.getValue("dir/B.TXT").decodeToString())
        assertContentEquals(c, files.getValue("c.bin"))
    }

    /** Whatever is broken: refused, or the content is still right. */
    private fun survives(broken: ByteArray, what: String): Boolean {
        val files = try {
            Zip.read(broken)
        } catch (_: ImportException) {
            return false
        }
        val right = Zip.read(zip).values.map { it.toHexString() }
        assertEquals(right, files.values.map { it.toHexString() }, what)
        return true
    }

    @Test fun aDamagedZipIsRefused() {
        for (end in 0 until zip.size) assertTrue(!survives(zip.copyOf(end), "cut at $end"), "cut at $end")
        for (at in zip.indices) for (bit in 0..7) {
            survives(zip.copyOf().also { it[at] = (it[at].toInt() xor (1 shl bit)).toByte() }, "bit $bit of byte $at")
        }
    }

    @Test fun aZipThatClaimsTooMuchIsRefused() {
        val at = (0..zip.size - 4).last { zip[it] == 0x50.toByte() && zip[it + 1] == 0x4B.toByte() && zip[it + 2] == 1.toByte() }
        val claims = zip.copyOf().also { it[at + 24 + 3] = 2 }
        assertTrue("too large" in assertFailsWith<ImportException> { Zip.read(claims) }.message!!)
    }
}
