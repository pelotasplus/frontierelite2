package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.rules.files.Filing
import dev.pelotasplus.frontier.screens.Hands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Names, answers and letters with fingers alone. */
@OptIn(ExperimentalTestApi::class)
class WritingTest {
    private val store = MemoryStore()
    private lateinit var session: Session
    private var width = 914
    private var height = 411
    private val flight get() = assertIs<Session.Flight>(session.now).screen
    private val state get() = flight.game.state

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }

    private fun ComposeUiTest.open() {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files), store)
        session.tap('1'.code)
        session.pass()
        session.touched()
        setContent { Box(Modifier.requiredSize(width.dp, height.dp)) { GameScreen(session) {} } }
        pass(2)
    }

    /** A finger on a point of the picture, where the picture is now. */
    private fun ComposeUiTest.tap(x: Int, y: Int) {
        val under = when (session.hands) {
            Hands.WRITING -> ROWS
            Hands.ASKED -> ONE_ROW
            else -> 0
        }
        val stage = layoutOf(width, height - under, 1f, session.hands).stage
        onNodeWithTag("game").performTouchInput { down(stage.at(x, y)); up() }
        pass(2)
    }

    private fun ComposeUiTest.key(name: String) {
        onNodeWithTag(name).performClick()
        pass(2)
    }

    private fun ComposeUiTest.pad(key: PadKey) {
        val room = layoutOf(width, height, 1f, session.hands).pad.first { it.key == key }.room
        onNodeWithTag("game").performTouchInput { down(androidx.compose.ui.geometry.Offset(room.left + 20f, room.top + 20f)); up() }
        pass(2)
    }

    private fun ComposeUiTest.toThePage(key: Int) {
        repeat(2) { pad(PadKey.ESCAPE) }
        tap(16 * (key - 0xF1) + if (key > 0xF5) 168 else 8, 193)
    }

    @Test fun aNameByFingers() = runComposeUiTest {
        open()
        onNodeWithTag("letter K").assertDoesNotExist()
        toThePage(0xF8)
        assertEquals(Filing.SAVE, state.files.mode)
        tap(165, 10)
        assertEquals(Hands.WRITING, session.hands)
        onNodeWithTag("pad ESCAPE").assertDoesNotExist()
        repeat(7) { key("Delete") }
        for (letter in "KAT_12345") key("letter $letter")
        // Eight are the most.
        assertEquals("KAT_1234", state.career.name.decodeToString())
        repeat(5) { key("Delete") }
        key("OK")
        assertEquals(Hands.PAGE, session.hands)
        onNodeWithTag("letter K").assertDoesNotExist()
        tap(245, 9)
        assertEquals(setOf("KAT._01"), store.kept.keys)
        // The next one has the next ending, as in the original.
        tap(245, 9)
        assertEquals(setOf("KAT._01", "KAT._02"), store.kept.keys)
    }

    @Test fun aMessageGoesAway() = runComposeUiTest {
        open()
        store.kept["BAD._01"] = ByteArray(5000)
        session.saves.folder.put("BAD._01", ByteArray(5000))
        toThePage(0xF7)
        val row = 30 + 10 * 2 + 4
        tap(30, row)
        assertTrue(flight.isAnyTap)
        tap(200, 100)
        assertFalse(flight.isAnyTap)
        assertEquals(Filing.LOAD, state.files.mode)
    }

    @Test fun aDeletionByFingers() = runComposeUiTest {
        open()
        for (name in listOf("A._01", "B._01")) {
            store.kept[name] = ByteArray(5000)
            session.saves.folder.put(name, ByteArray(5000))
        }
        onNodeWithTag("Yes").assertDoesNotExist()
        toThePage(0xF9)
        assertEquals(Filing.DELETE, state.files.mode)
        fun ask() { tap(30, 30 + 10 * 2 + 4); assertTrue(flight.isAsked) }
        ask()
        key("No")
        assertEquals(2, store.kept.size)
        ask()
        tap(200, 100)
        assertEquals(2, store.kept.size)
        assertFalse(flight.isAsked)
        ask()
        key("Yes")
        assertEquals(1, store.kept.size)
        onNodeWithTag("Yes").assertDoesNotExist()
    }

    @Test fun thePoliceman() {
        for (isRight in listOf(true, false)) runComposeUiTest {
            open()
            state.time.sinceStart = state.law.trust
            // What another module keeps to itself.
            val rules = flight.game.javaClass.methods.first { it.name.startsWith("getRules") }.invoke(flight.game)
            val events = rules.javaClass.methods.first { it.name.startsWith("getEvents") }.invoke(rules)
            events.javaClass.methods.first { it.name.substringBefore('$') == "send" && it.parameterCount == 2 }.invoke(events, 5, state.ship)
            tap(56, 193)
            val wanted = assertNotNull(flight.wanted)
            val trust = state.law.trust
            val marked = ('A'..'Z').filter { onNodeWithTag("letter $it").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true }
            assertEquals(listOf('A' + wanted), marked)
            assertTrue(onNodeWithTag("letter Z").fetchSemanticsNode().boundsInRoot.run { width >= 44 && height >= 44 })
            key("letter ${'A' + if (isRight) wanted else (wanted + 1) % 26}")
            pass()
            assertNull(flight.wanted)
            assertEquals(isRight, state.law.trust == 4 * trust)
        }
    }

    /** With a keyboard there are no letters to touch. */
    @Test fun withAKeyboard() = runComposeUiTest {
        open()
        toThePage(0xF8)
        tap(165, 10)
        onNodeWithTag("letter K").assertExists()
        session.untouched()
        pass()
        onNodeWithTag("letter K").assertDoesNotExist()
        assertEquals(Hands.WRITING, session.hands)
    }

    @Test fun onASmallPhone() {
        for ((wide, high) in listOf(640 to 360, 411 to 914)) runComposeUiTest {
            width = wide
            height = high
            open()
            session.tap(7); session.tap(7); session.tap(0xF8); session.tap(0xE0)
            pass(6)
            val all = (('A'..'Z') + ('0'..'9') + '_').map { "letter $it" } + listOf("Delete", "OK")
            for (name in all) onNodeWithTag(name).fetchSemanticsNode().boundsInRoot.let {
                assertTrue(it.width >= 44 && it.height >= 44 && it.right <= width && it.bottom <= height, "$name $it")
            }
            val top = onNodeWithTag("letter A").fetchSemanticsNode().boundsInRoot.top
            assertTrue(stageIn(width, top.toInt()).height >= 150)
        }
    }

    private companion object {
        /** Under the picture: three rows with two between them and one above, and one row alone. */
        const val ROWS = 3 * 44 + 2 * 2 + 4
        const val ONE_ROW = 44 + 4
    }
}
