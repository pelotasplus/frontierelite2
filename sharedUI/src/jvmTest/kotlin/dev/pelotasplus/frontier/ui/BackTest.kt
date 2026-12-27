package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.*

/** The button Back of a phone, and how long its screen stays on. */
class BackTest {
    private val kept = Kept()
    private fun session() = Session(GameFiles.open(Original.files), MemoryStore()).also {
        kept.session = it
        it.pass()
    }

    private fun Session.go(vararg codes: Int) = codes.forEach {
        tap(it)
        pass()
        pass()
    }

    private fun Session.flown() = also { go('2'.code) }
    private val Session.screen get() = assertIs<Session.Flight>(now).screen
    private val Session.mode get() = screen.game.state.files.mode

    /** It is asked for before, so that the system can show where its own way leads. */
    private fun back(): Boolean = kept.canGoBack.also { assertEquals(it, kept.back()) }

    @Test fun beforeAGame() {
        assertFalse(back())
        val session = session()
        assertFalse(back())
        assertIs<Session.Opening>(session.now)
        session.isLibrary = true
        assertTrue(back())
        assertFalse(session.isLibrary)
    }

    @Test fun inAGameItIsEscape() {
        val session = session().flown()
        val state = session.screen.game.state
        assertFalse(state.time.isPaused)
        assertTrue(back())
        session.pass()
        assertTrue(state.time.isPaused)
        assertEquals(0, session.mode)
        assertTrue(back())
        session.pass()
        assertEquals(1, session.mode)
        assertTrue(back())
        session.pass()
        assertEquals(0, session.mode)
        session.isLibrary = true
        assertTrue(back())
        assertFalse(session.isLibrary)
        session.pass()
        assertEquals(0, session.mode)
    }

    @Test fun inANameAndAQuestion() {
        val session = session().flown()
        session.go(Key.ESCAPE, Key.ESCAPE, F8, NAME)
        assertTrue(session.screen.isTyping)
        assertTrue(back())
        session.pass()
        assertFalse(session.screen.isTyping)
        assertEquals(3, session.mode)
        session.go(ENTER, F9)
        // Behind the drives and the folder above.
        for (row in 0..5) if (!session.screen.isAsked) session.go(0x80 + row)
        assertTrue(session.screen.isAsked)
        assertTrue(back())
        session.pass()
        assertFalse(session.screen.isAsked)
        assertEquals(1, session.saves.names.size)
    }

    @Test fun theScreenStaysOn() {
        assertFalse(kept.isAwake)
        assertFalse(kept.isPlayed)
        val session = session()
        assertFalse(kept.isAwake)
        assertTrue(kept.isPlayed)
        session.flown()
        assertTrue(kept.isAwake)
        session.isLibrary = true
        assertFalse(kept.isAwake)
        assertFalse(kept.isPlayed)
        session.isLibrary = false
        assertTrue(kept.isAwake)
        session.go(Key.ESCAPE)
        assertFalse(kept.isAwake)
        assertTrue(kept.isPlayed)
        session.go(0xC1)
        assertTrue(kept.isAwake)
        session.startAnew()
        assertFalse(kept.isAwake)
    }

    private companion object {
        const val F8 = 0xF8
        const val F9 = 0xF9
        const val NAME = 0xE0
        const val ENTER = 0x0D
    }
}
