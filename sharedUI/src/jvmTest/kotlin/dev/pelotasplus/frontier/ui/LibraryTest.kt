package dev.pelotasplus.frontier.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.graphics.toAwtImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Store(private val files: Map<String, ByteArray>?, private val keeps: Boolean = true) : GameStore {
    var saved: Map<String, ByteArray>? = null
    override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(files)
    override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) {
        saved = files
        onDone(keeps)
    }
}

@OptIn(ExperimentalTestApi::class)
class LibraryTest {
    /** Pictures of the pages go to the folder in FRONTIER_SHOTS, when it is set. They hold the game's own, so never into the repository. */
    private fun ComposeUiTest.shoot(name: String) {
        val folder = System.getenv("FRONTIER_SHOTS") ?: return
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }

    /** The game never stands still, so the test moves its clock itself until the library is open. */
    private fun ComposeUiTest.isGame() {
        onNodeWithTag("game").assertExists()
        onNodeWithText("Library").performClick()
        mainClock.advanceTimeBy(100)
        onNodeWithText("Systems").assertExists()
        mainClock.autoAdvance = true
    }

    private fun ComposeUiTest.show(content: @Composable () -> Unit) {
        mainClock.autoAdvance = false
        setContent(content)
        mainClock.advanceTimeBy(100)
    }

    /** A click, and the time to see what it did. */
    private fun ComposeUiTest.tap(name: String) {
        onNodeWithText(name).performClick()
        mainClock.advanceTimeBy(100)
    }

    @Test fun everyPage() = runComposeUiTest {
        show { App(Store(Original.files), MemoryStore(), null) }
        isGame()
        onNodeWithText("8 x 13", substring = true).assertExists()
        onNodeWithTag("number").performTextClearance()
        onNodeWithTag("number").performTextInput("81")
        onNodeWithText("palette", substring = true).assertExists()
        shoot("pictures")
        onNodeWithText("Texts").performClick()
        onNodeWithTag("search").performTextInput("autopilot")
        assertTrue(onAllNodesWithText("utopilot", substring = true).fetchSemanticsNodes().isNotEmpty())
        shoot("texts")
        onNodeWithTag("search").performTextClearance()
        onNodeWithTag("search").performTextInput("8A01")
        onNodeWithText("8a01").assertExists()
        onNodeWithText("Systems").performClick()
        onNode(hasSetTextAction()).performTextClearance()
        onNode(hasSetTextAction()).performTextInput("Sol")
        waitForIdle()
        assertTrue(onAllNodes(hasText("Mercury", substring = true)).fetchSemanticsNodes().isNotEmpty())
        shoot("systems")
        onNode(hasSetTextAction()).performTextClearance()
        onNode(hasSetTextAction()).performTextInput("nowhere")
        onNodeWithText("is called nowhere", substring = true).assertExists()
    }

    @Test fun withoutFilesItAsks() = runComposeUiTest {
        show { App(Store(null), MemoryStore(), null, "Looked in /x.") }
        onNodeWithText("You need your own copy of Frontier: Elite II for DOS (1993).").assertExists()
        onNodeWithText("Looked in /x.").assertExists()
        onNodeWithText("Choose the files or a zip").assertDoesNotExist()
    }

    @Test fun wrongFilesAreNamed() = runComposeUiTest {
        var picks = 0
        show { App(Store(null), MemoryStore(), { onFiles -> onFiles(if (picks++ == 0) mapOf("a.txt" to ByteArray(3)) else null) }) }
        tap("Choose the files or a zip")
        onNodeWithText("frontier.exe is missing.").assertExists()
        tap("Choose the files or a zip")
        onNodeWithText("The files could not be read.").assertExists()
    }

    @Test fun aStoreThatKeepsNothingIsNoHindrance() = runComposeUiTest {
        val store = Store(null, keeps = false)
        show { App(store, MemoryStore(), { it(Original.files) }) }
        tap("Choose the files or a zip")
        isGame()
        assertEquals(Original.files.keys, store.saved?.keys)
    }

    /** As on Android, where the app may be started anew while the player chooses. */
    @Test fun filesThatComeWithoutBeingAskedFor() = runComposeUiTest {
        val store = Store(null)
        var picked by mutableStateOf<Picked?>(null)
        show { App(store, MemoryStore(), {}, picked = picked) }
        onNodeWithText("Choose the files or a zip").assertExists()
        picked = Picked(null)
        mainClock.advanceTimeBy(100)
        onNodeWithText("The files could not be read.").assertExists()
        picked = Picked(mapOf("a.txt" to ByteArray(3)))
        mainClock.advanceTimeBy(100)
        onNodeWithText("frontier.exe is missing.").assertExists()
        assertEquals(null, store.saved)
        picked = Picked(Original.files)
        mainClock.advanceTimeBy(100)
        isGame()
        assertEquals(Original.files.keys, store.saved?.keys)
    }

    @Test fun everyPictureAndTextCanBeShown() {
        val library = Original.library
        for (picture in library.pictures) assertEquals(picture.width * picture.height, library.argb(picture).size)
        assertEquals(library.texts.numbers.size, library.texts.numbers.map { library.drawText(it) }.count { it.pixels.size == 64000 })
        val blank = library.texts.numbers.count { number -> library.drawText(number).pixels.all { it.toInt() == 0 } }
        assertTrue(blank < 60, "$blank texts are drawn as nothing")
        assertEquals("Autopilot", library.texts.numbers.map { library.line(it) }.first { it == "Autopilot" })
    }

    @Test fun solAsAPageSaysIt() {
        val library = Original.library
        val rows = library.system(library.galaxy.find("Sol")!!).bodies
        val earth = rows.single { it.name == "Earth" }
        assertEquals(1, earth.depth)
        assertTrue(earth.kind.startsWith("World with"), earth.kind)
        assertTrue("Orbital period 365 days" in earth.facts, "${earth.facts}")
        assertTrue(earth.facts.any { it.startsWith("Major Starports London,Paris") })
        assertEquals(2, rows.first { it.name == "London" }.depth)
        assertEquals("0.00", library.lightYears(library.galaxy.find("Sol")!!))
    }
}
