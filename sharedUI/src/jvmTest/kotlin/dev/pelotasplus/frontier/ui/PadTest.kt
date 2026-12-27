package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.TimeWords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The buttons beside the picture, on the whole screen of the game. */
@OptIn(ExperimentalTestApi::class)
class PadTest {
    private lateinit var session: Session
    private var library = 0
    private val state get() = assertIs<Session.Flight>(session.now).screen.game.state
    private val layout get() = if (session.hasPad) layoutOf(WIDTH, HEIGHT, 1f, session.hands) else HandsLayout(stageIn(WIDTH, HEIGHT))

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }
    private fun ComposeUiTest.touch(what: TouchInjectionScope.() -> Unit) = onNodeWithTag("game").performTouchInput(what)
    private fun middle(key: PadKey) = layout.pad.first { it.key == key }.room.let { Offset(it.left + it.width / 2f, it.top + it.height / 2f) }

    private fun ComposeUiTest.press(key: Key) {
        onNodeWithTag("game").performKeyInput { keyDown(key); keyUp(key) }
        pass(2)
    }

    /** From the start [by], with the buttons there. */
    private fun ComposeUiTest.open(by: Int = '1'.code) {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files), MemoryStore())
        session.tap(by)
        session.pass()
        session.touched()
        setContent { Box(Modifier.requiredSize(WIDTH.dp, HEIGHT.dp)) { GameScreen(session) { library++ } } }
        pass(2)
    }

    private fun ComposeUiTest.tap(key: PadKey) {
        touch { down(middle(key)) }
        pass()
        touch { up() }
        pass(2)
    }

    /** Away from the ground, by hand. */
    private fun fly() {
        state.cockpit.isEngineOff = false
        state.world.state = Doing.BY_HAND
    }

    private fun isHeld(key: PadKey) = state.cockpit.isHeld(key.scan!!)

    @Test fun fasterIsHeld() = runComposeUiTest {
        open('2'.code)
        fly()
        val before = state.cockpit.speedSet
        touch { down(middle(PadKey.FASTER)) }
        pass(10)
        assertTrue(isHeld(PadKey.FASTER))
        val after = state.cockpit.speedSet
        assertTrue(after > before)
        touch { up() }
        pass(2)
        val end = state.cockpit.speedSet
        assertFalse(isHeld(PadKey.FASTER))
        pass(10)
        assertEquals(end, state.cockpit.speedSet)
    }

    @Test fun threeThingsAtOnce() = runComposeUiTest {
        open('2'.code)
        fly()
        val speed = state.cockpit.speedSet
        val across = state.cockpit.pointer[0]
        touch {
            down(1, middle(PadKey.FASTER))
            down(2, middle(PadKey.FIRE))
            down(3, layout.stage.at(100, 50))
        }
        repeat(10) {
            touch { moveBy(3, Offset(6f, 0f)) }
            pass()
        }
        assertTrue(state.cockpit.speedSet > speed)
        assertTrue(isHeld(PadKey.FASTER) && isHeld(PadKey.FIRE))
        assertTrue(state.notes.hasFired)
        assertNotEquals(across, state.cockpit.pointer[0])
        touch { up(2) }
        pass(2)
        assertTrue(isHeld(PadKey.FASTER) && !isHeld(PadKey.FIRE) && state.devices.isRightDown)
    }

    @Test fun theTimeStopsAndGoesOn() = runComposeUiTest {
        open()
        tap(PadKey.ESCAPE)
        assertEquals(0, state.time.pace)
        tap(PadKey.FASTER_TIME)
        assertEquals(TimeWords.NORMAL, state.time.pace)
        tap(PadKey.FASTER_TIME)
        assertTrue(state.time.pace > TimeWords.NORMAL)
        tap(PadKey.SLOWER_TIME)
        assertEquals(TimeWords.NORMAL, state.time.pace)
    }

    @Test fun theViewGoesRound() = runComposeUiTest {
        open()
        val seen = List(3) { tap(PadKey.VIEW); state.world.look }
        assertEquals(listOf(Look.REAR, Look.OUTSIDE, Look.AHEAD), seen)
    }

    @Test fun anArrowMovesTheMap() = runComposeUiTest {
        open()
        press(Key.F2)
        session.touched()
        pass()
        val before = state.maps.x
        touch { down(middle(PadKey.RIGHT)) }
        pass(5)
        val after = state.maps.x
        assertTrue(after > before)
        touch { up() }
        pass(2)
        val end = state.maps.x
        pass(5)
        assertEquals(end, state.maps.x)
    }

    @Test fun theMapComesNearer() = runComposeUiTest {
        open()
        press(Key.F2)
        session.touched()
        pass()
        val away = state.maps.away
        tap(PadKey.MAP_NEARER)
        assertEquals(away - 0xFA0, state.maps.away)
        touch { down(middle(PadKey.MAP_NEARER)) }
        pass(8)
        assertEquals(away - 2 * 0xFA0, state.maps.away)
        pass(12)
        assertTrue(state.maps.away < away - 5 * 0xFA0)
        touch { up() }
    }

    /** The first touch brings them when it is lifted, not before, so that the picture stays under the finger; a key or the mouse sends them away. */
    @Test fun theyComeAndGo() = runComposeUiTest {
        open()
        press(Key.DirectionUp)
        assertFalse(session.hasPad)
        onNodeWithTag("pad ESCAPE").assertDoesNotExist()
        touch { down(stageIn(WIDTH, HEIGHT).at(100, 60)) }
        pass(3)
        onNodeWithTag("pad ESCAPE").assertDoesNotExist()
        touch { moveTo(stageIn(WIDTH, HEIGHT).at(110, 60)) }
        pass()
        assertTrue(state.devices.isRightDown)
        touch { up() }
        pass()
        onNodeWithTag("pad ESCAPE").assertExists()
        onNodeWithTag("game").performMouseInput { moveTo(Offset(300f, 100f)) }
        pass()
        onNodeWithTag("game").performMouseInput { moveTo(Offset(320f, 100f)) }
        pass()
        onNodeWithTag("pad ESCAPE").assertDoesNotExist()
        touch { down(layout.stage.at(100, 60)); up() }
        pass()
        assertTrue(session.hasPad)
        onNodeWithTag("game").performMouseInput { press(MouseButton.Primary); release(MouseButton.Primary) }
        pass()
        assertFalse(session.hasPad)
    }

    /** It neither holds the button nor comes to the picture. */
    @Test fun aFingerSlidesOff() = runComposeUiTest {
        open('2'.code)
        fly()
        val across = state.cockpit.pointer[0]
        touch { down(middle(PadKey.FASTER)) }
        pass(2)
        assertTrue(isHeld(PadKey.FASTER))
        touch { moveTo(layout.stage.at(100, 60)); moveTo(layout.stage.at(150, 60)) }
        pass(2)
        assertFalse(isHeld(PadKey.FASTER))
        assertFalse(state.devices.isRightDown)
        touch { up() }
        pass(2)
        assertEquals(across, state.cockpit.pointer[0])
    }

    @Test fun theScreenChangesUnderIt() = runComposeUiTest {
        open('2'.code)
        fly()
        touch { down(middle(PadKey.FASTER)) }
        pass(2)
        session.tap(0xF3)
        pass(3)
        assertFalse(isHeld(PadKey.FASTER))
        touch { up() }
        session.tap(0xF1)
        pass(3)
        touch { down(middle(PadKey.FIRE)) }
        pass(2)
        assertTrue(isHeld(PadKey.FIRE))
        // Lost, with the finger still on it.
        state.ship.flag = 0
        state.world.state = Doing.GONE
        pass(2)
        assertFalse(isHeld(PadKey.FIRE))
        touch { up() }
    }

    @Test fun nothingStaysDown() = runComposeUiTest {
        open('2'.code)
        fly()
        touch { down(1, middle(PadKey.FASTER)); down(2, middle(PadKey.FIRE)) }
        pass(2)
        session.forgetKeys()
        pass(2)
        for (key in listOf(PadKey.FASTER, PadKey.FIRE)) assertFalse(isHeld(key))
        pass(5)
        for (key in listOf(PadKey.FASTER, PadKey.FIRE)) assertFalse(isHeld(key))
    }

    /** `Enter` would save on that page, were it there; and a name takes letters. */
    @Test fun fasterWritesNothing() = runComposeUiTest {
        open('2'.code)
        val waited = ArrayList<Int>()
        touch { down(middle(PadKey.FASTER)) }
        repeat(5) { waited += state.loop.waitingKey; pass() }
        touch { up() }
        assertEquals(setOf(0), waited.toSet())
        assertTrue(state.cockpit.isOpen)
    }

    @Test fun forAScreenReader() = runComposeUiTest {
        open()
        for (one in layout.pad) {
            val node = onNodeWithTag("pad ${one.key}").fetchSemanticsNode()
            assertEquals(listOf(one.key.spoken), node.config[SemanticsProperties.ContentDescription])
        }
        onNodeWithTag("pad VIEW").performSemanticsAction(SemanticsActions.OnClick)
        pass(2)
        assertEquals(Look.REAR, state.world.look)
        // The keyboard is the game's still.
        press(Key.F1)
        assertEquals(Look.OUTSIDE, state.world.look)
    }

    @Test fun soundAndLibraryAreThere() = runComposeUiTest {
        open()
        val corner = layout.corner!!
        val all = listOf("Sound: AdLib", "Original", "Library").map { name ->
            val bounds = onNodeWithText(name).fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.left >= corner.left && bounds.right <= corner.left + corner.width && bounds.bottom <= corner.top + corner.height && bounds.height >= 44f, "$name $bounds")
            bounds
        }
        for ((n, one) in all.withIndex()) for (other in all.drop(n + 1)) assertFalse(one.overlaps(other), "$one $other")
        onNodeWithText("Original").performClick()
        pass()
        assertEquals(Look2D.SHARP, session.look)
        onNodeWithText("Sharp").assertExists()
        onNodeWithText("Library").performClick()
        pass()
        assertEquals(1, library)
        assertTrue(state.cockpit.isOpen)
    }

    /** Each word in one line, whatever the density, and what a phone makes of its letters. */
    @Test fun theWordsFit() {
        for (density in listOf(1f, 1.5f, 2.625f, 3.5f)) for (letters in listOf(1f, 1.3f)) runComposeUiTest {
            mainClock.autoAdvance = false
            session = Session(GameFiles.open(Original.files), MemoryStore())
            session.tap('1'.code)
            session.pass()
            session.touched()
            setContent { CompositionLocalProvider(LocalDensity provides Density(density, letters)) { Box(Modifier.requiredSize(WIDTH.dp, HEIGHT.dp)) { GameScreen(session) {} } } }
            pass(2)
            for (name in listOf("Sound: AdLib", "Original", "Library")) {
                val found = ArrayList<TextLayoutResult>()
                onNodeWithText(name).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(found) }
                assertTrue(found.single().lineCount == 1 && !found.single().hasVisualOverflow, "$name at $density, $letters: ${found.single().lineCount} lines")
            }
        }
    }

    private companion object {
        const val WIDTH = 914
        const val HEIGHT = 411
    }
}
