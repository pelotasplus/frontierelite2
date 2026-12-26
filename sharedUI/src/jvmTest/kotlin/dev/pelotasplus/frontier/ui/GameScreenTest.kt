package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.MapWords
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GameScreenTest {
    private var size by mutableStateOf(DpSize(640.dp, 480.dp))
    private lateinit var session: Session
    private var library = 0

    private fun ComposeUiTest.open() {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files), MemoryStore())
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
            if (y < 60 && x > seen.width - 300) continue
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

    /** Escape stops the time and ends nothing. */
    @Test fun aKeyStartsAndEscapeStopsTheTime() = runComposeUiTest {
        open()
        press(Key.One)
        assertIs<Session.Flight>(session.now)
        pass(3)
        isWhole()
        val before = session.clock
        pass()
        assertNotEquals(before, session.clock)
        press(Key.Escape)
        val stopped = session.clock
        pass(5)
        assertIs<Session.Flight>(session.now)
        assertEquals(stopped, session.clock)
        onNodeWithTag("game").performKeyInput { keyDown(Key.ShiftLeft); keyDown(Key.F1); keyUp(Key.F1); keyUp(Key.ShiftLeft) }
        pass(3)
        assertNotEquals(stopped, session.clock)
    }

    /** A keyboard sends a held key again and again. */
    @Test fun aRepeatedKeyIsOneKey() {
        val session = Session(GameFiles.open(Original.files), MemoryStore())
        session.down('x'.code)
        session.pass()
        repeat(3) { session.down('x'.code) }
        session.pass()
        assertIs<Session.Opening>(session.now)
        session.up('x'.code)
        session.down('x'.code)
        session.pass()
        assertIs<Session.Flight>(session.now)
    }

    /** Shift goes up between the key's way down and up, so it writes something else then. */
    @Test fun aKeyThatChangesWhatItWrites() {
        val session = Session(GameFiles.open(Original.files), MemoryStore())
        session.down(':'.code, by = 1)
        session.up(by = 1)
        session.pass()
        assertIs<Session.Opening>(session.now)
        session.down(':'.code, by = 1)
        session.pass()
        assertIs<Session.Flight>(session.now)
    }

    @Test fun aHeldKeyIsOneKey() = runComposeUiTest {
        open()
        onNodeWithTag("game").performKeyInput { keyDown(Key.X) }
        pass(20)
        assertIs<Session.Opening>(session.now)
        assertTrue(session.clock >= 0x9C2334)
        onNodeWithTag("game").performKeyInput { keyUp(Key.X); keyDown(Key.X) }
        pass()
        assertIs<Session.Flight>(session.now)
    }

    @Test fun aClickInTheThirdBox() = runComposeUiTest {
        open()
        for ((width, height) in listOf(640 to 480, 900 to 300, 300 to 700)) {
            size = DpSize(width.dp, height.dp)
            pass(2)
            press(Key.Escape)
            onNodeWithTag("game").performTouchInput { click(stageIn(width, height).at(94, 84)) }
            pass()
            assertEquals(3, assertIs<Session.Flight>(session.now).start, "$width by $height")
            session.startAnew()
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

    // --------------------------------------------------------------- mouse

    private val state get() = assertIs<Session.Flight>(session.now).screen.game.state

    @Test fun thePointerFollowsTheMouse() = runComposeUiTest {
        open()
        assertTrue(!session.shown.hasPointer)
        press(Key.Three)
        val stage = stageIn(640, 480)
        for ((x, y) in listOf(100 to 50, 0 to 0, 250 to 130)) {
            onNodeWithTag("game").performMouseInput { moveTo(stage.at(x, y)) }
            pass()
            assertEquals(x to y, state.devices.x to state.devices.y)
        }
        // It is in the picture, so the window's own is not wanted.
        assertTrue(session.shown.hasPointer)
        // At rest it leaves the pointer to the keys.
        val before = state.devices.x
        onNodeWithTag("game").performKeyInput { keyDown(Key.AltLeft); keyDown(Key.DirectionRight) }
        pass(3)
        onNodeWithTag("game").performKeyInput { keyUp(Key.DirectionRight); keyUp(Key.AltLeft) }
        assertTrue(state.devices.x > before)
    }

    /** Where the mouse was in the opening, the pointer is at the start. */
    @Test fun thePointerIsWhereTheMouseIs() = runComposeUiTest {
        open()
        onNodeWithTag("game").performMouseInput { moveTo(stageIn(640, 480).at(77, 33)) }
        pass()
        press(Key.One)
        assertEquals(77 to 33, state.devices.x to state.devices.y)
    }

    @Test fun theRightButtonTurnsAndThePointerStays() = runComposeUiTest {
        open()
        press(Key.Three)
        val stage = stageIn(640, 480)
        onNodeWithTag("game").performMouseInput { moveTo(stage.at(100, 50)) }
        pass()
        val (across, down) = state.cockpit.pointer
        onNodeWithTag("game").performMouseInput { press(MouseButton.Secondary) }
        // Steps of half a point each: none of them is lost.
        repeat(20) {
            onNodeWithTag("game").performMouseInput { moveBy(Offset(1f, -1.26f)) }
            pass()
        }
        assertEquals(100 to 50, state.devices.x to state.devices.y)
        assertEquals(10 to -10, state.cockpit.pointer[0] - across to state.cockpit.pointer[1] - down)
        onNodeWithTag("game").performMouseInput { release(MouseButton.Secondary); moveBy(Offset(2f, 0f)) }
        pass()
        assertEquals(10, state.cockpit.pointer[0] - across)
        assertEquals(111, state.devices.x)
    }

    /** The bar's second button opens the map; the right button and a press in the black open nothing. */
    @Test fun aClickOnThePanel() = runComposeUiTest {
        size = DpSize(900.dp, 480.dp)
        open()
        press(Key.One)
        val stage = stageIn(900, 480)
        for (button in listOf(MouseButton.Secondary, MouseButton.Primary)) {
            assertTrue(state.cockpit.isOpen)
            onNodeWithTag("game").performMouseInput { moveTo(stage.at(24, 192)); press(button); release(button) }
            pass(2)
        }
        assertEquals(MapWords.STARS, state.panel.openMap)
    }

    // ---------------------------------------------------------------- keys

    /** With Alt only the pointer's keys and the forced jump are the game's: the others change the window. */
    @Test fun altWithAnotherKey() = runComposeUiTest {
        open()
        press(Key.One)
        onNodeWithTag("game").performKeyInput { keyDown(Key.AltLeft); keyDown(Key.F2); keyUp(Key.F2) }
        pass(2)
        assertTrue(state.cockpit.isOpen)
        assertTrue(state.cockpit.isHeld(0x38))
        onNodeWithTag("game").performKeyInput { keyDown(Key.Tab); keyUp(Key.Tab); keyUp(Key.AltLeft) }
        pass(2)
        assertEquals(0, library)
        assertTrue(!state.cockpit.isHeld(0x38))
        onNodeWithTag("game").performKeyInput { keyDown(Key.CtrlLeft); keyDown(Key.F2); keyUp(Key.F2); keyUp(Key.CtrlLeft) }
        pass(2)
        assertTrue(state.cockpit.isOpen)
    }

    @OptIn(InternalComposeUiApi::class)
    private fun ComposeUiTest.isTaken(key: Key, type: KeyEventType, writes: Int = 0, isCtrl: Boolean = false, isShift: Boolean = false) =
        onNodeWithTag("game").performKeyPress(KeyEvent(key, type, writes, isCtrlPressed = isCtrl, isShiftPressed = isShift))

    /** A key without a name is known by what it writes, and that may be another thing, or nothing, when it goes up. */
    @Test fun aKeyWithoutANameGoesUp() = runComposeUiTest {
        open()
        press(Key.One)
        for (key in listOf(Key.Unknown, Key.LeftBracket)) for (up in listOf('{'.code, 0)) {
            press(Key.Escape)
            onNodeWithTag("game").performKeyInput { keyDown(Key.ShiftLeft); keyDown(Key.F1); keyUp(Key.F1); keyUp(Key.ShiftLeft) }
            pass()
            val paces = List(2) {
                assertTrue(isTaken(key, KeyEventType.KeyDown, ']'.code))
                pass()
                isTaken(key, KeyEventType.KeyUp, up)
                pass()
                state.time.pace
            }
            assertEquals(listOf(0x26D6, 0x1845C), paces, "$key, $up")
        }
    }

    /** Whose way down was left to the window, its way up is too. */
    @Test fun theWindowsKeysGoUpForTheWindow() = runComposeUiTest {
        open()
        press(Key.One)
        assertTrue(!isTaken(Key.R, KeyEventType.KeyDown, 'r'.code, isCtrl = true))
        assertTrue(!isTaken(Key.R, KeyEventType.KeyUp, 'r'.code, isCtrl = true))
        assertTrue(isTaken(Key.R, KeyEventType.KeyDown, 'r'.code))
        assertTrue(isTaken(Key.R, KeyEventType.KeyUp, 'r'.code))
    }

    /** What a key means is settled when it goes down. */
    @Test fun shiftGoesUpFirst() {
        val session = Session(GameFiles.open(Original.files), MemoryStore())
        session.down('1'.code)
        session.pass()
        session.up('1'.code)
        session.pass()
        session.down(null, by = "shift", scan = 0x2A)
        session.down(0xC1, by = "F1", scan = 0x3B)
        session.pass()
        session.up("shift")
        // The keyboard repeats it, now as another.
        session.down(0xF1, by = "F1", scan = 0x3B)
        session.pass()
        session.up("F1")
        session.pass()
        assertEquals(Look.AHEAD, assertIs<Session.Flight>(session.now).screen.game.state.world.look)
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

    @Test fun whatWasDownWhenTheGameLostIt() = runComposeUiTest {
        open()
        press(Key.One)
        repeat(2) { press(Key.F1) }
        val world = state.world
        assertEquals(Look.OUTSIDE, world.look)
        val before = world.outsideAcross
        onNodeWithTag("game").performKeyInput { keyDown(Key.DirectionLeft) }
        onNodeWithTag("game").performMouseInput { moveTo(stageIn(640, 480).at(100, 50)); press(MouseButton.Secondary) }
        pass(2)
        val turned = world.outsideAcross
        assertNotEquals(before, turned)
        assertTrue(state.devices.isRightDown)
        session.forgetKeys()
        pass(5)
        assertEquals(turned, world.outsideAcross)
        assertTrue(!state.devices.isRightDown)
    }

    /** They change the tab of the browser or the window. */
    @Test fun tabWithAnotherKeyIsNotOurs() = runComposeUiTest {
        mainClock.autoAdvance = false
        var backs = 0
        val library = Original.library
        setContent { LibraryScreen(library, Saves(MemoryStore()) { true }) { backs++ } }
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

    // ------------------------------------------------------------- the app

    private val store = object : GameStore {
        override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(Original.files)
        override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)
    }

    private fun ComposeUiTest.tab() {
        onRoot().performKeyInput { keyDown(Key.Tab); keyUp(Key.Tab) }
        pass(3)
    }

    @Test fun theLibraryStopsTheFlight() = runComposeUiTest {
        mainClock.autoAdvance = false
        val kept = Kept()
        setContent { App(store, MemoryStore(), null, kept = kept) }
        pass(3)
        session = kept.session!!
        press(Key.Two)
        pass(3)
        press(Key.Tab)
        pass(3)
        val flight = session.now
        val stopped = session.clock
        onNodeWithText("Pictures").assertExists()
        pass(20)
        assertEquals(stopped, session.clock)
        tab()
        assertSame(flight, session.now)
        assertTrue(session.clock > stopped)
        onNodeWithText("Library").performClick()
        pass(3)
        onNodeWithText("Back to the game").performClick()
        pass(3)
        onNodeWithTag("game").assertExists()
        assertSame(flight, session.now)
    }

    @Test fun aNewGameIsAskedFor() = runComposeUiTest {
        mainClock.autoAdvance = false
        val kept = Kept()
        setContent { App(store, MemoryStore(), null, kept = kept) }
        pass(3)
        session = kept.session!!
        press(Key.Tab)
        pass(3)
        // Nothing to end yet.
        onNodeWithText("New game").assertDoesNotExist()
        tab()
        press(Key.One)
        press(Key.Tab)
        pass(3)
        onNodeWithText("New game").performClick()
        pass(3)
        assertIs<Session.Flight>(session.now)
        onNodeWithText("No").performClick()
        pass(3)
        assertIs<Session.Flight>(session.now)
        onNodeWithText("New game").performClick()
        pass(3)
        onNodeWithText("Yes").performClick()
        pass(3)
        assertIs<Session.Opening>(session.now)
        onNodeWithTag("game").assertExists()
        assertTrue(session.clock < 0x10000)
    }

    /** The browser may take the graphics away, and Android the activity: the flight is not theirs. */
    @Test fun aWindowMadeAnewShowsTheSameFlight() = runComposeUiTest {
        mainClock.autoAdvance = false
        val kept = Kept()
        var isThere by mutableStateOf(true)
        setContent { if (isThere) App(store, MemoryStore(), null, kept = kept) }
        pass(3)
        session = kept.session!!
        press(Key.Two)
        repeat(2) {
            pass(3)
            val flight = session.now
            isThere = false
            pass(3)
            val clock = session.clock
            isThere = true
            pass(3)
            assertSame(session, kept.session)
            assertSame(flight, session.now)
            assertTrue(session.clock in clock + 1..clock + 5 * 1988)
        }
    }

    /** Android ends the activity while the player chooses a file for the library. */
    @Test fun aWindowMadeAnewShowsTheLibraryStill() = runComposeUiTest {
        mainClock.autoAdvance = false
        val kept = Kept()
        var isThere by mutableStateOf(true)
        setContent { if (isThere) App(store, MemoryStore(), null, kept = kept) }
        pass(3)
        session = kept.session!!
        press(Key.Two)
        press(Key.Tab)
        pass(3)
        isThere = false
        pass(3)
        isThere = true
        pass(3)
        onNodeWithText("Pictures").assertExists()
        onNodeWithText("Back to the game").performClick()
        pass(3)
        onNodeWithTag("game").assertExists()
    }

    /** Other files are another game. */
    @Test fun filesChosenLaterAreANewGame() = runComposeUiTest {
        mainClock.autoAdvance = false
        val kept = Kept()
        var picked by mutableStateOf<Picked?>(null)
        setContent { App(store, MemoryStore(), null, picked = picked, kept = kept) }
        pass(3)
        val first = kept.session
        picked = Picked(Original.files)
        pass(3)
        assertNotEquals(first, kept.session)
    }
}

/** Where a point of the picture stands. */
internal fun Stage.at(x: Int, y: Int) = Offset(left + (x + 0.5f) * width / 320, top + (y + 0.5f) * height / 200)
