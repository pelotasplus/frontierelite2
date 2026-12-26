package dev.pelotasplus.frontier.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import dev.pelotasplus.frontier.ui.App
import dev.pelotasplus.frontier.ui.Kept
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Assume.assumeTrue

/** The app as it starts, but without its window. */
@OptIn(InternalComposeUiApi::class)
class AppTest {
    private val game = File(System.getProperty("frontier.game.dir") ?: "missing")

    private inner class Run(folder: File) {
        val kept = Kept()
        private val scene = ImageComposeScene(640, 480) { App(FolderStore(game), SaveFolderStore(folder), null, kept = kept) }
        private var time = 0L

        init { pass(5) }

        fun pass(times: Int = 1) = repeat(times) {
            time += 48_000_000
            scene.render(time)
        }

        fun press(vararg names: Long) = names.forEach { name ->
            for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) scene.sendKeyEvent(KeyEvent(Key(name), type))
            pass()
        }

        fun end() {
            System.getenv("FRONTIER_SHOTS")?.let { File(it, "desktop-${time}.png").writeBytes(scene.render(time).encodeToData()!!.bytes) }
            scene.close()
        }
    }

    @Test fun saveEndStartLoad() {
        assumeTrue("no folder $game", game.isDirectory)
        val root = createTempDirectory().toFile()
        try {
            val folder = File(root, "saves")
            val first = Run(folder)
            first.press(Key.Two.keyCode)
            first.pass(20)
            first.press(Key.Escape.keyCode, Key.Escape.keyCode, Key.F8.keyCode, Key.Enter.keyCode)
            assertNull(first.kept.session!!.saves.line)
            assertEquals(listOf("JAMESON._01"), folder.list()!!.toList())
            first.press(Key.F1.keyCode)
            val clock = first.kept.session!!.clock
            first.end()

            val second = Run(folder)
            assertEquals(listOf("JAMESON._01"), second.kept.session!!.saves.names)
            second.press(Key.Five.keyCode)
            second.pass(2)
            second.kept.session!!.click(FIRST_FILE)
            second.pass(2)
            // The same moment, and the passes since.
            assertEquals(0, (second.kept.session!!.clock - clock) / 20_000)
            second.pass(10)
            assertContentEquals(arrayOf("JAMESON._01"), folder.list())
            second.end()
        } finally {
            root.deleteRecursively()
        }
    }

    private companion object {
        /** Its row in the list, in the picture's points. */
        val FIRST_FILE = 40 to 53
    }
}
