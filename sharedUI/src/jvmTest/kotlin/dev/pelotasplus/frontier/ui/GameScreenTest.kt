package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GameScreenTest {
    private var size by mutableStateOf(DpSize(640.dp, 480.dp))
    private lateinit var session: Session
    private var library = 0

    private fun ComposeUiTest.open() {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files))
        setContent { Box(Modifier.requiredSize(size)) { GameScreen(session) { library++ } } }
        pass()
    }

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }

    private fun ComposeUiTest.press(key: Key) {
        onNodeWithTag("game").performKeyInput { keyDown(key); keyUp(key) }
        pass()
    }

    private fun ComposeUiTest.picture(): BufferedImage = onNodeWithTag("game").captureToImage().toAwtImage()

    /** Every point of the stage is the point of the picture that stands there. */
    private fun ComposeUiTest.isWhole() {
        val seen = picture()
        val stage = stageIn(seen.width, seen.height)
        val colours = session.shown.palette.argb()
        for (y in 5..<seen.height step 37) for (x in 5..<seen.width step 41) {
            // The buttons stand over the upper right corner.
            if (y < 60 && x > seen.width - 220) continue
            val wanted = stage.place(x, y)?.let { (a, b) -> colours[session.shown.pixels[320 * b + a].toInt() and 0xFF] } ?: (0xFF shl 24)
            assertEquals(wanted.toUInt().toString(16), seen.getRGB(x, y).toUInt().toString(16), "$x, $y of ${seen.width} by ${seen.height}")
        }
    }

    @Test fun theOpeningIsFirst() = runComposeUiTest {
        open()
        assertIs<Session.Opening>(session.now)
        val before = session.clock
        pass(10)
        assertTrue(session.clock > before)
        isWhole()
    }

    @Test fun aKeyStartsAndEscapeEnds() = runComposeUiTest {
        open()
        press(Key.One)
        assertIs<Session.Scene>(session.now)
        pass(3)
        isWhole()
        press(Key.F3)
        press(Key.Escape)
        assertIs<Session.Opening>(session.now)
        assertTrue(session.clock < 0x10000)
        press(Key.NumPad3)
        assertIs<Session.Scene>(session.now)
    }

    /** A keyboard sends a held key again and again. */
    @Test fun aRepeatedKeyIsOneKey() {
        val session = Session(GameFiles.open(Original.files))
        session.down('x'.code)
        session.pass()
        repeat(3) { session.down('x'.code) }
        session.pass()
        assertIs<Session.Opening>(session.now)
        session.up('x'.code)
        session.down('x'.code)
        session.pass()
        assertIs<Session.Scene>(session.now)
    }

    /** Shift goes up between the key's way down and up, so it writes something else then. */
    @Test fun aKeyThatChangesWhatItWrites() {
        val session = Session(GameFiles.open(Original.files))
        session.down(':'.code, by = 1)
        session.up(by = 1)
        session.pass()
        assertIs<Session.Opening>(session.now)
        session.down(':'.code, by = 1)
        session.pass()
        assertIs<Session.Scene>(session.now)
    }

    @Test fun aHeldKeyIsOneKey() = runComposeUiTest {
        open()
        onNodeWithTag("game").performKeyInput { keyDown(Key.X) }
        pass(20)
        assertIs<Session.Opening>(session.now)
        assertTrue(session.clock >= 0x9C2334)
        onNodeWithTag("game").performKeyInput { keyUp(Key.X); keyDown(Key.X) }
        pass()
        assertIs<Session.Scene>(session.now)
    }

    @Test fun aClickInTheThirdBox() = runComposeUiTest {
        open()
        for ((width, height) in listOf(640 to 480, 900 to 300, 300 to 700)) {
            size = DpSize(width.dp, height.dp)
            pass(2)
            press(Key.Escape)
            val stage = stageIn(width, height)
            onNodeWithTag("game").performTouchInput { click(Offset(stage.left + 94.5f * stage.width / 320, stage.top + 84.5f * stage.height / 200)) }
            pass()
            assertEquals(3, assertIs<Session.Scene>(session.now).start, "$width by $height")
            press(Key.Escape)
        }
    }

    /** In the black around the picture nothing is touched. */
    @Test fun aClickBesideThePicture() = runComposeUiTest {
        size = DpSize(900.dp, 300.dp)
        open()
        onNodeWithTag("game").performTouchInput { click(Offset(20f, 150f)) }
        pass(2)
        assertTrue(session.clock < 0x10000)
    }

    @Test fun tabAndTheButtonGoToTheLibrary() = runComposeUiTest {
        open()
        press(Key.Tab)
        assertEquals(1, library)
        onNodeWithText("Library").performClick()
        pass()
        assertEquals(2, library)
        assertTrue(session.clock < 0x10000, "the click went through to the game")
    }

    /** For who has no keyboard. */
    @Test fun theButtonBackIsOnlyInAScene() = runComposeUiTest {
        open()
        onNodeWithText("Back").assertDoesNotExist()
        press(Key.Two)
        onNodeWithText("Back").performClick()
        pass(2)
        assertIs<Session.Opening>(session.now)
    }

    @Test fun afterTenMinutesTwoTicks() = runComposeUiTest {
        open()
        val before = session.clock
        val pace = Pace()
        assertTrue(pace.isDue(0))
        // The test's clock makes every frame it passes, so the stop is one of the frame's own time.
        assertTrue(pace.isDue(600_000_000_000))
        session.pass()
        assertEquals(before + 1988, session.clock)
    }

    @Test fun anotherSizeBetweenTwoPasses() = runComposeUiTest {
        open()
        press(Key.One)
        pass(2)
        // Not 300 high: there the middle of some pixels lies between two points, and either is right.
        for ((width, height) in listOf(900 to 310, 300 to 700, 641 to 479, 320 to 200)) {
            size = DpSize(width.dp, height.dp)
            mainClock.advanceTimeByFrame()
            isWhole()
        }
    }

    @Test fun keysThatWereDownWhenTheGameLostThem() = runComposeUiTest {
        open()
        press(Key.One)
        press(Key.F3)
        onNodeWithTag("game").performKeyInput { keyDown(Key.DirectionLeft) }
        pass(2)
        val turned = assertIs<Session.Scene>(session.now).screen.world.outsideAcross
        assertNotEquals(0, turned)
        session.forgetKeys()
        pass(5)
        assertEquals(turned, assertIs<Session.Scene>(session.now).screen.world.outsideAcross)
    }

    /** They change the tab of the browser or the window. */
    @Test fun tabWithAnotherKeyIsNotOurs() = runComposeUiTest {
        mainClock.autoAdvance = false
        var backs = 0
        val library = Original.library
        setContent { LibraryScreen(library) { backs++ } }
        pass()
        for (more in listOf(Key.CtrlLeft, Key.AltLeft, Key.MetaLeft)) {
            onRoot().performKeyInput { keyDown(more); keyDown(Key.Tab); keyUp(Key.Tab); keyUp(more) }
            pass()
            assertEquals(0, backs)
        }
        onRoot().performKeyInput { keyDown(Key.Tab); keyUp(Key.Tab) }
        pass()
        assertEquals(1, backs)
    }

    @Test fun theLibraryAndBack() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            App(object : GameStore {
                override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(Original.files)
                override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)
            }, null)
        }
        pass(3)
        press(Key.Two)
        press(Key.Tab)
        pass(3)
        onNodeWithText("Pictures").assertExists()
        onRoot().performKeyInput { keyDown(Key.Tab); keyUp(Key.Tab) }
        pass(3)
        // The start is still there.
        onNodeWithText("Back").assertExists()
        onNodeWithText("Library").performClick()
        pass(3)
        onNodeWithText("Back to the game").performClick()
        pass(3)
        onNodeWithTag("game").assertExists()
    }
}
