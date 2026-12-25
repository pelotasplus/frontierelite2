package dev.pelotasplus.frontier.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FolderTest {
    @Test fun dataDir() {
        assertEquals("./game-data", dataDirArg(arrayOf()))
        assertEquals("/x", dataDirArg(arrayOf("--data-dir", "/x")))
        assertEquals("X", dataDirArg(arrayOf("--data-dir=X")))
        for (args in listOf(arrayOf("--data-dir"), arrayOf("--data-dir", " "), arrayOf("--data-dir="))) {
            assertFailsWith<IllegalArgumentException>(args.joinToString()) { dataDirArg(args) }
        }
    }

    private fun load(folder: File): Map<String, ByteArray>? {
        var found: Map<String, ByteArray>? = emptyMap()
        FolderStore(folder).load { found = it }
        return found
    }

    @Test fun handsOverWhatLiesThere() {
        val folder = createTempDirectory().toFile()
        try {
            assertNull(load(File(folder, "missing")))
            assertNull(load(folder))
            File(folder, "sub").mkdir()
            assertNull(load(folder))
            File(folder, "FRONTIER.EXE").writeText("MZ")
            File(folder, "game.zip").writeText("PK")
            assertEquals(setOf("FRONTIER.EXE", "game.zip"), load(folder)?.keys)
        } finally {
            folder.deleteRecursively()
        }
    }
}
