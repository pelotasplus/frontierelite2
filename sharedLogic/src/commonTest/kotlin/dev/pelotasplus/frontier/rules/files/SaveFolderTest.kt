package dev.pelotasplus.frontier.rules.files

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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
        assertTrue(changed.isEmpty())
    }
}
