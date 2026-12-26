package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.data.GameFiles
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Space and the two buttons between the keyboard and the gun. Each game here begins on the ground, where the gun may be fired at once. */
class TriggerTest {
    private val session = Session(GameFiles.open(Original.files), MemoryStore()).apply { pass() }
    private val state get() = assertIs<Session.Flight>(session.now).screen.game.state

    private fun Session.start(by: Int = '2'.code, scan: Int = 3) {
        down(by, scan = scan)
        pass()
    }

    private fun Session.started() {
        start()
        up('2'.code)
        pass()
        assertFalse(state.notes.hasFired)
    }

    /** Down and up again before the next pass. */
    @Test fun aShortPress() {
        session.started()
        session.down(SPACE, scan = SPACE_BAR)
        session.up(SPACE)
        session.pass()
        assertTrue(state.notes.hasFired)
        assertTrue(state.cockpit.isHeld(SPACE_BAR))
        session.pass()
        assertFalse(state.cockpit.isHeld(SPACE_BAR), "it stays down")
    }

    @Test fun aShortClickWhileTheRightOneIsHeld() {
        session.started()
        session.buttons(isLeft = false, isRight = true)
        session.pass()
        assertFalse(state.notes.hasFired)
        assertTrue(session.buttons(isLeft = true, isRight = true))
        session.click(100 to 50)
        session.buttons(isLeft = false, isRight = true)
        session.pass()
        assertTrue(state.notes.hasFired)
        session.pass()
        assertFalse(state.devices.isLeftDown)
    }

    @Test fun theWindowLosesTheKeyboard() {
        session.started()
        session.down(SPACE, scan = SPACE_BAR)
        session.pass()
        assertTrue(state.cockpit.isHeld(SPACE_BAR))
        session.down('x'.code, scan = 0x2D)
        session.up('x'.code)
        session.forgetKeys()
        session.pass()
        assertFalse(state.cockpit.isHeld(SPACE_BAR))
        assertFalse(state.cockpit.isHeld(0x2D), "a short press outlives the window's keyboard")
    }

    /** Any key begins the game; the opening waits until Space is up again, so that it is no shot. */
    @Test fun spaceFromTheOpening() {
        // The first one only ends the story.
        session.start(SPACE, SPACE_BAR)
        session.up(SPACE)
        session.down('2'.code, scan = 3)
        session.start(SPACE, SPACE_BAR)
        repeat(5) { session.pass() }
        assertIs<Session.Opening>(session.now)
        session.up(SPACE)
        repeat(5) { session.pass() }
        assertFalse(state.notes.hasFired)
        session.down(SPACE, scan = SPACE_BAR)
        session.pass()
        assertTrue(state.notes.hasFired)
    }

    private companion object {
        const val SPACE = 32
        const val SPACE_BAR = 0x39
    }
}
