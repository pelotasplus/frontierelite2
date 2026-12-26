package dev.pelotasplus.frontier.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SaveFolderStoreTest {
    private val root = createTempDirectory().toFile()
    private val folder = File(root, "saves")
    private val store = SaveFolderStore(folder)

    @AfterTest fun clean() {
        folder.setWritable(true)
        root.deleteRecursively()
    }

    private fun load() = assertNotNull(run { var found: Map<String, ByteArray>? = null; store.load { found = it }; found })
    private fun add(name: String, data: ByteArray): Boolean = run { var isKept: Boolean? = null; store.add(name, data) { isKept = it }; isKept!! }
    private fun delete(name: String): Boolean = run { var isGone: Boolean? = null; store.delete(name) { isGone = it }; isGone!! }

    /** Long enough for a save and with its first bytes. */
    private fun save(more: Int) = ByteArray(700) { if (it == 0) 0x11 else if (it == 1) 0 else more.toByte() }

    @Test fun theFolderComesWithTheFirstSave() {
        assertEquals(emptyMap(), load())
        assertFalse(folder.exists())
        assertTrue(add("KATE._01", save(1)))
        assertEquals(listOf("KATE._01"), folder.list()!!.toList())
        assertContentEquals(save(1), File(folder, "KATE._01").readBytes())
        assertContentEquals(save(1), SaveFolderStore(folder).run { var data: ByteArray? = null; load { data = it!!.getValue("KATE._01") }; data })
        assertTrue(delete("KATE._01"))
        assertEquals(emptyMap(), load())
        assertFalse(delete("KATE._01"))
    }

    /** A commander without a name: the original saves him too. */
    @Test fun aSaveWithoutAName() {
        assertTrue(add("._01", save(1)))
        assertEquals(setOf("._01"), load().keys)
        assertTrue(delete("._01"))
    }

    @Test fun aFolderThatTakesNothing() {
        folder.mkdir()
        assertTrue(add("KATE._01", save(1)))
        assertTrue(folder.setWritable(false))
        assertFalse(add("KATE._02", save(2)))
        assertFalse(delete("KATE._01"))
        assertEquals(setOf("KATE._01"), load().keys)
        folder.setWritable(true)
        assertEquals(listOf("KATE._01"), folder.list()!!.toList())
        // Or there can be none at all.
        File(root, "file").writeText("x")
        SaveFolderStore(File(root, "file/saves")).add("KATE._01", save(1)) { assertFalse(it) }
        SaveFolderStore(File(root, "file")).load { assertEquals(null, it) }
    }

    /** Also when it was written since the start by somebody else, and in small letters. */
    @Test fun aNameThatIsThere() {
        assertEquals(emptyMap(), load())
        folder.mkdir()
        for (name in listOf("KATE._01", "kate._02")) File(folder, name).writeBytes(save(1))
        for (name in listOf("KATE._01", "KATE._02")) assertFalse(add(name, save(2)), name)
        assertEquals(listOf("KATE._01", "kate._02"), folder.list()!!.sorted())
        for (name in folder.list()!!) assertContentEquals(save(1), File(folder, name).readBytes())
    }

    /** What is no save, by its name, its length or its beginning, is not shown and not touched. */
    @Test fun otherFiles() {
        folder.mkdir()
        val others = mapOf(
            "notes.txt" to ByteArray(700), "short._01" to save(1).copyOf(20), "large._01" to save(1).copyOf(60_000), "a much too long name._01" to save(1),
            "NO.DOTS._01" to save(1), ".hidden" to save(1), "half.tmp" to ByteArray(700),
        )
        for ((name, data) in others) File(folder, name).writeBytes(data)
        File(folder, "SUB").mkdir()
        File(folder, "kate._07").writeBytes(save(7))
        File(folder, "BEST.SAV").writeBytes(save(8))
        assertEquals(setOf("KATE._07", "BEST.SAV"), load().keys)
        assertTrue(add("KATE._08", save(8)))
        assertTrue(delete("KATE._07"))
        assertEquals((others.keys + "SUB" + "KATE._08" + "BEST.SAV").sorted(), folder.list()!!.sorted())
    }
}
