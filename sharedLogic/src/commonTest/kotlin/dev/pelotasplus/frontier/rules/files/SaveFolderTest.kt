package dev.pelotasplus.frontier.rules.files

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaveFolderTest {
    private val changed = ArrayList<Pair<String, Int?>>()
    private fun folder(vararg files: Pair<String, ByteArray>) = SaveFolder(mapOf(*files)) { name, data -> changed += name to data?.size }
    private fun code(what: () -> Unit) = assertFailsWith<DiskError> { what() }.code

    @Test fun whatIsOnIt() {
        val disk = folder("B" to ByteArray(3), "A._01" to ByteArray(700))
        assertEquals("C", disk.drives)
        assertEquals('C', disk.drive)
        assertEquals("", disk.current())
        assertTrue(disk.isThere("COMMANDR"))
        assertFalse(disk.isThere("A._01"))
        assertEquals(listOf("COMMANDR" to true), disk.find("C:\\", true).map { it.name to it.isFolder })
        assertEquals(0x12, code { disk.find("C:\\", false) })
        assertEquals(listOf("A._01" to 700, "B" to 3), disk.find("C:\\COMMANDR\\", false).map { it.name to it.size })
        assertEquals(3, code { disk.find("C:\\GAMES\\", true) })
    }

    @Test fun readsAndWrites() {
        val disk = folder()
        disk.create("C:\\COMMANDR\\X")
        assertTrue(changed.isEmpty(), "not before it is whole")
        assertEquals(4, disk.write("C:\\COMMANDR\\X", byteArrayOf(1, 2, 3, 4)))
        assertTrue(changed.isEmpty(), "not before it is whole")
        disk.close("C:\\COMMANDR\\X")
        assertEquals(listOf<Pair<String, Int?>>("X" to 4), changed)
        assertEquals(4, disk.open("C:\\COMMANDR\\X"))
        assertContentEquals(byteArrayOf(1, 2, 3), disk.read("C:\\COMMANDR\\X", 3))
        disk.close("C:\\COMMANDR\\X")
        assertEquals(1, changed.size, "reading changes nothing")
        disk.delete("C:\\COMMANDR\\X")
        assertEquals("X" to null, changed.last())
        assertEquals(2, code { disk.open("C:\\COMMANDR\\X") })
        assertEquals(2, code { disk.delete("C:\\COMMANDR\\X") })
    }

    @Test fun onlyTheFolderTakesFiles() {
        val disk = folder()
        assertEquals(0x13, code { disk.create("C:\\X") })
        assertEquals(2, code { disk.open("C:\\X") })
        assertEquals(3, code { disk.open("C:\\GAMES\\X") })
        assertEquals(3, code { disk.create("C:\\GAMES\\X") })
        // The folder itself is no file: neither a name nor an ending.
        assertEquals(3, code { disk.create("C:\\COMMANDR\\") })
        assertTrue(changed.isEmpty())
    }

    /** From outside, by whoever keeps the files: it hears nothing of it. */
    @Test fun filesFromOutside() {
        val heard = ArrayList<String>()
        val folder = SaveFolder(mapOf("A._01" to byteArrayOf(1))) { name, _ -> heard += name }
        folder.put("B._02", byteArrayOf(2, 3))
        assertEquals(listOf("A._01", "B._02"), folder.files.keys.sorted())
        assertEquals(listOf(1, 2), folder.find("C:\\COMMANDR\\", false).map { it.size })
        assertEquals(emptyList(), heard)
    }

    /** What DOS can call it, with the endings of the game; a name that is there gets the next one that is free. */
    @Test fun aNameForAFileFromOutside() {
        val folder = SaveFolder(mapOf("JAMESON._01" to byteArrayOf(1), "JAMESON._02" to byteArrayOf(1), "OLD._99" to byteArrayOf(1)))
        val wanted = mapOf(
            "KATE._07" to "KATE._07", "kate._07" to "KATE._07", "/a/b/kate._07" to "KATE._07", "C:\\X\\kate._07" to "KATE._07",
            "JAMESON._01" to "JAMESON._03", "jameson._02" to "JAMESON._03", "OLD._99" to "OLD._01",
            "My best commander.sav" to "MYBESTCO._01", "JAMESON._05 (1)" to "JAMESON._05", "JAMESON (1)._05" to "JAMESON1._05", "JAMESON._05.bin" to "JAMESON._05",
            "éß" to "GAME._01", "" to "GAME._01", "._03" to "GAME._03", "a_b._xx" to "A_B._01",
        )
        assertEquals(wanted, wanted.mapValues { folder.nameFor(it.key) })
        assertNull(SaveFolder((1..99).associate { "A._" + it.toString().padStart(2, '0') to ByteArray(1) }).nameFor("a._07"))
    }
}
