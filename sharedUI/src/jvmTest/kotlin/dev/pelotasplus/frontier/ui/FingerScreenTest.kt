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
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.own.Middle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Fingers on the whole screen of the game. */
@OptIn(ExperimentalTestApi::class)
class FingerScreenTest {
    private lateinit var session: Session
    private val state get() = assertIs<Session.Flight>(session.now).screen.game.state
    /** Where the picture is now: the buttons make it smaller once a finger was there. */
    private val stage get() = if (session.hasPad) layoutOf(640, 480, 1f, session.hands).stage else stageIn(640, 480)
    private var isThere by mutableStateOf(true)

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }

    private fun ComposeUiTest.open(start: Key? = null) {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files), MemoryStore())
        setContent { Box(Modifier.requiredSize(640.dp, 480.dp)) { if (isThere) GameScreen(session) {} } }
        pass()
        if (start == null) return
        onNodeWithTag("game").performKeyInput { keyDown(start); keyUp(start) }
        pass(2)
    }

    private fun ComposeUiTest.touch(what: TouchInjectionScope.() -> Unit) = onNodeWithTag("game").performTouchInput(what)

    private fun ComposeUiTest.tap(x: Int, y: Int) {
        touch { down(stage.at(x, y)) }
        pass(2)
        touch { up() }
        pass(2)
    }

    @Test fun startAndLaunchByTapsAlone() = runComposeUiTest {
        open()
        tap(94, 60)
        assertIs<Session.Flight>(session.now)
        assertEquals(Doing.IN_BERTH, state.world.state)
        tap(56, 192)
        assertEquals(Desk.MODULE, state.panel.screen)
        // Four points beside its row.
        tap(120, 24)
        assertEquals(Middle.VIEW, state.panel.screen)
        assertEquals(1, state.cockpit.mayGo)
    }

    /** A finger that rests on a row opens its page, and presses nothing there. */
    @Test fun aRestOpensOnePage() = runComposeUiTest {
        open(Key.One)
        tap(56, 192)
        val pages = ArrayList<Pair<Int, Int>>()
        touch { down(stage.at(178, 54)) }
        repeat(200) {
            pass()
            (state.desk.page to state.desk.title).let { if (pages.lastOrNull() != it) pages += it }
        }
        assertEquals(2, pages.size, "$pages")
        touch { up() }
        pass(5)
        assertEquals(pages.last(), state.desk.page to state.desk.title)
    }

    /** Whoever takes the mouse has nothing more under a finger. The finger is told to the session: the tests' own would be called off by their mouse. */
    @Test fun theMouseTakesOver() = runComposeUiTest {
        open(Key.One)
        session.fingers.down(1, 56f, 192f)
        pass(2)
        assertNotNull(session.fingers.shown)
        onNodeWithTag("game").performMouseInput { moveTo(Offset(300f, 100f)); moveTo(Offset(310f, 110f)) }
        pass(2)
        assertNull(session.fingers.shown)
        session.fingers.up(1)
        pass(2)
        assertTrue(state.cockpit.isOpen)
        // One that steers does not go on, and the click of the mouse is no shot.
        session.fingers.down(2, 100f, 50f)
        session.fingers.move(2, 120f, 50f)
        pass(2)
        val before = state.cockpit.pointer.toList()
        onNodeWithTag("game").performMouseInput { moveTo(Offset(300f, 120f)); press() }
        session.fingers.move(2, 150f, 50f)
        pass(2)
        assertFalse(state.devices.isRightDown)
        assertTrue(state.devices.isLeftDown)
        assertEquals(before, state.cockpit.pointer.toList())
        onNodeWithTag("game").performMouseInput { release() }
    }

    /** It is chosen when it is lifted, not before. */
    @Test fun aSlidingFinger() = runComposeUiTest {
        open(Key.One)
        touch { down(stage.at(40, 192)) }
        pass(3)
        assertTrue(state.cockpit.isOpen)
        touch { moveTo(stage.at(56, 192)) }
        pass(2)
        touch { up() }
        pass(2)
        assertEquals(Desk.MODULE, state.panel.screen)
    }

    @Test fun aDragTurnsTheShip() = runComposeUiTest {
        open(Key.Two)
        val (across, down) = state.cockpit.pointer
        val target = state.world.target
        touch { down(stage.at(100, 50)) }
        repeat(25) {
            touch { moveBy(Offset(stage.width / 320f, 0f)) }
            pass()
        }
        touch { up() }
        pass(2)
        // 25 points less the five that make it a drag, a step for each.
        assertEquals(20 to 0, state.cockpit.pointer[0] - across to state.cockpit.pointer[1] - down)
        assertEquals(target, state.world.target)
        assertFalse(state.devices.isRightDown)
    }

    /** On the ground the gun may be fired at once, and left with right is the gun. */
    @Test fun aSecondFingerFiresNothing() = runComposeUiTest {
        open(Key.Two)
        val before = state.cockpit.pointer[0]
        touch { down(1, stage.at(100, 50)); moveTo(1, stage.at(120, 50)) }
        pass(2)
        assertTrue(state.devices.isRightDown)
        val areNamed = state.cockpit.areNamesShown
        touch { down(2, stage.at(312, 193)) }
        repeat(20) {
            touch { moveBy(1, Offset(2f, 0f)) }
            pass()
        }
        touch { moveBy(1, Offset(2f, 0f)); up(2) }
        pass()
        assertNotEquals(areNamed, state.cockpit.areNamesShown)
        touch { moveBy(1, Offset(2f, 0f)) }
        pass(2)
        assertTrue(state.devices.isRightDown)
        assertFalse(state.notes.hasFired)
        // None of the way was lost: 20 points less 5, and 22 more.
        assertEquals(37, state.cockpit.pointer[0] - before)
        touch { up(1) }
        pass()
        assertFalse(state.devices.isRightDown)
    }

    /** What rests on Buy goes on buying, as the mouse does. */
    @Test fun restingBuys() = runComposeUiTest {
        open(Key.One)
        tap(56, 192)
        tap(128, 124)
        assertEquals(Desk.MARKET, state.desk.page)
        val money = state.career.money
        touch { down(stage.at(128, 19)) }
        // The test's clock makes six passes of five.
        pass(10)
        assertEquals(money, state.career.money)
        pass(4)
        val once = money - state.career.money
        assertTrue(once > 0)
        pass(20)
        assertTrue(money - state.career.money > 2 * once)
        touch { up() }
        pass()
        val left = state.career.money
        pass(20)
        assertEquals(left, state.career.money)
    }

    @Test fun theLoupeShows() = runComposeUiTest {
        open(Key.One)
        fun seen() = onNodeWithTag("game").captureToImage().toAwtImage()
        touch { down(stage.at(56, 192)) }
        pass()
        val loupe = loupeAt(stage, 56, 192)
        val with = seen()
        val colours = session.shown.palette.argb()
        // The middle of a point in it: three times as large as in the picture.
        var same = 0
        for (y in 4..<28 step 3) for (x in 4..<45 step 3) {
            val wanted = colours[session.shown.pixels[320 * (loupe.fromY + y) + loupe.fromX + x].toInt() and 0xFF]
            if (with.getRGB(loupe.left + (2 * x + 1) * loupe.width / (2 * Loupe.WIDE), loupe.top + (2 * y + 1) * loupe.height / (2 * Loupe.HIGH)) == wanted) same++
        }
        assertTrue(same > 8 * 14 * 3 / 4, "$same")
        touch { up() }
        assertEquals(null, session.fingers.shown)
    }

    @Test fun whereTheLoupeStands() {
        val stage = stageIn(640, 480)
        for (x in listOf(0, 40, 160, 280, 319)) for (y in 0..199) {
            val loupe = loupeAt(stage, x, y)
            assertTrue(loupe.left >= stage.left && loupe.top >= stage.top && loupe.left + loupe.width <= stage.left + stage.width, "$x, $y")
            assertTrue(loupe.fromX in 0..272 && loupe.fromY in 0..170)
            val finger = stage.at(x, y)
            val isUnder = finger.x.toInt() in loupe.left..loupe.left + loupe.width && finger.y.toInt() in loupe.top..loupe.top + loupe.height
            assertFalse(isUnder, "$x, $y is under it")
        }
    }

    /** The system takes all fingers away: a call comes, or, as here, what they were on is gone. */
    @Test fun calledOff() = runComposeUiTest {
        open(Key.One)
        touch { down(1, stage.at(100, 50)); moveTo(1, stage.at(130, 50)); down(2, stage.at(56, 192)) }
        pass(2)
        assertTrue(state.devices.isRightDown)
        isThere = false
        pass(3)
        assertEquals(null, session.fingers.shown)
        isThere = true
        pass(3)
        assertFalse(state.devices.isRightDown)
        assertTrue(state.cockpit.isOpen)
        tap(56, 192)
        assertEquals(Desk.MODULE, state.panel.screen)
    }

    /** So does the window when it loses the keyboard. */
    @Test fun forgotten() = runComposeUiTest {
        open(Key.One)
        touch { down(1, stage.at(100, 50)); moveTo(1, stage.at(130, 50)) }
        pass(2)
        session.forgetKeys()
        touch { moveTo(1, stage.at(160, 50)) }
        pass(2)
        assertFalse(state.devices.isRightDown)
        touch { up(1) }
        pass(2)
        assertEquals(null, session.fingers.shown)
    }
}
