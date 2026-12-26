package dev.pelotasplus.frontier.desktop

import dev.pelotasplus.frontier.ui.FileSettings
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*

class ChoiceTest {
    private val root = createTempDirectory().toFile()

    @AfterTest fun clean() { root.deleteRecursively() }

    private fun File.choice(): String? {
        var found: String? = "?"
        FileSettings(this).load { found = it }
        return found
    }

    @Test fun settingsAreNoSavedGame() {
        val folder = File(root, "saves")
        assertNull(folder.choice())
        FileSettings(folder).keep("Speaker")
        FileSettings(folder).keep("Off")
        assertEquals("Off", folder.choice())
        assertEquals(listOf("settings.txt"), folder.list()!!.toList())
        SaveFolderStore(folder).load { assertEquals(emptySet(), it?.keys.orEmpty()) }
    }

    @Test fun aFolderThatIsNone() {
        File(root, "file").writeText("x")
        val folder = File(root, "file/saves")
        FileSettings(folder).keep("Off")
        assertNull(folder.choice())
        File(root, "settings.txt").mkdirs()
        FileSettings(root).keep("Off")
        assertNull(root.choice())
    }
}
