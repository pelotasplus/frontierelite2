package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.rules.files.Filing
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The player's saves between the game, the page in the library and the place where they are kept. */
@OptIn(ExperimentalTestApi::class)
class SavesPageTest {
    private val store = MemoryStore()
    private lateinit var session: Session
    private val flight get() = assertIs<Session.Flight>(session.now).screen
    private val state get() = flight.game.state

    /** What another module keeps to itself. */
    private fun Any.at(name: String, vararg with: Any): Any? =
        javaClass.methods.first { it.name.substringBefore('$') == name && it.parameterCount == with.size }.invoke(this, *with)

    private val rules get() = flight.game.at("getRules")!!
    private val rows get() = (rules.at("getFiling") as Filing).rows.filter { it.size > 0 }.map { it.name }

    private fun start(store: MemoryStore = this.store) = Session(GameFiles.open(Original.files), store).also { session = it }
    private fun type(vararg codes: Int) = codes.forEach { session.down(it); session.up(it); session.pass() }
    private fun preferences() { type(ESCAPE); if (state.files.mode == 0) type(ESCAPE) }
    private fun save() { preferences(); type(F8, ENTER, F1) }

    /** One of our own, as another game wrote it. */
    private val good: ByteArray by lazy {
        val other = MemoryStore()
        start(other)
        type('2'.code)
        save()
        other.kept.values.single()
    }

    @Test fun aSaveGoesToTheStoreAndADeletedOneGoes() {
        start()
        type('1'.code)
        save()
        assertEquals(setOf("JAMESON._01"), store.kept.keys)
        assertNull(session.saves.line)
        type(ESCAPE, ESCAPE, F9, 0x82, 'y'.code)
        assertEquals(emptySet(), store.kept.keys)
        assertNull(session.saves.line)
        // It is there in the next run.
        type(F1)
        save()
        val before = state.career.money
        start()
        type('5'.code)
        assertEquals(listOf("JAMESON._02"), rows)
        type(0x82)
        assertEquals(0, state.files.mode)
        assertEquals(before, state.career.money)
    }

    /** Until the next one that is kept it is said, and the game goes on; what is not kept can be loaded for as long as it runs. */
    @Test fun aSaveThatIsNotKept() {
        start()
        type('1'.code)
        store.isFull = true
        save()
        assertTrue("JAMESON._01" in assertNotNull(session.saves.line))
        assertTrue(state.cockpit.isOpen)
        val clock = session.clock
        type(PACE)
        repeat(3) { session.pass() }
        assertTrue(session.clock > clock)
        type(ESCAPE, ESCAPE, F7)
        assertEquals(listOf("JAMESON._01"), rows)
        type(F1)
        store.isFull = false
        save()
        assertNull(session.saves.line)
        assertEquals(setOf("JAMESON._02"), store.kept.keys)
    }

    /** Another page has written the same name since: its save stays, whatever is done here with ours. */
    @Test fun theSameNameFromASecondPage() {
        start()
        type('1'.code)
        val theirs = byteArrayOf(1, 2, 3)
        store.kept["JAMESON._01"] = theirs
        save()
        assertNotNull(session.saves.line)
        type(ESCAPE, ESCAPE, F9, 0x82, 'y'.code)
        assertEquals(emptyList(), rows)
        assertContentEquals(theirs, store.kept["JAMESON._01"])
    }

    @Test fun aDeletedOneThatStays() {
        start(MemoryStore("KATE._01" to good).also { it.isFull = true })
        type('5'.code, F9, 0x82, 'y'.code)
        assertTrue("KATE._01" in assertNotNull(session.saves.line))
    }

    /** What was said of another save goes away with the next thing that goes well. */
    @Test fun aDeletedOneTakesTheLineAway() {
        val store = MemoryStore("KATE._01" to good)
        start(store)
        type('1'.code)
        store.isFull = true
        save()
        assertNotNull(session.saves.line)
        store.isFull = false
        type(ESCAPE, ESCAPE, F9, 0x80 + 2 + rows.indexOf("KATE._01"), 'y'.code)
        assertEquals(emptySet(), store.kept.keys)
        assertNull(session.saves.line)
    }

    /** What a store has left of a save that was cut short. */
    @Test fun aRestIsNoSave() {
        start(MemoryStore("KATE._01" to good, "KATE._02" to ByteArray(0)))
        type('5'.code)
        assertEquals(listOf("KATE._01"), rows)
        assertEquals(listOf("KATE._01"), session.saves.names)
    }

    /** One after the other: what is deleted at once is not kept after that. */
    @Test fun aSlowStore() {
        store.isSlow = true
        start()
        type('1'.code)
        save()
        type(ESCAPE, ESCAPE, F9, 0x82, 'y'.code)
        while (store.waiting.isNotEmpty()) { assertEquals(1, store.waiting.size); store.waiting.removeFirst()() }
        assertEquals(emptySet(), store.kept.keys)
        assertNull(session.saves.line)
    }

    /** The start screen is there at once, and only what needs the saves waits for them. */
    @Test fun theStartBeforeTheSavesAreRead() {
        val slow = MemoryStore("KATE._01" to good)
        for (key in listOf('4', '5')) {
            slow.isSlow = true
            start(slow)
            type(key.code)
            val clock = session.clock
            repeat(3) { session.pass() }
            assertIs<Session.Opening>(session.now)
            assertTrue(session.clock > clock)
            slow.waiting.removeFirst()()
            session.pass()
            assertEquals(listOf("KATE._01"), rows)
        }
        start(slow)
        type('5'.code, '1'.code)
        assertEquals(1, assertIs<Session.Flight>(session.now).start)
        type(ESCAPE, ESCAPE, F7)
        assertEquals(emptyList(), rows)
        slow.waiting.removeFirst()()
        assertEquals(listOf("KATE._01"), rows)
    }

    @Test fun withoutAPlaceForThem() {
        store.isThere = false
        start()
        type('5'.code)
        assertEquals(emptyList(), rows)
        type(F1)
        save()
        assertNotNull(session.saves.line)
    }

    // ------------------------------------------------------ the page

    private fun ComposeUiTest.page(store: MemoryStore) {
        start(store)
        setContent { SavesPage(session.saves) }
    }

    @Test fun aFileIsTakenIn() = runComposeUiTest {
        page(MemoryStore("KATE._07" to good).also { it.picked = "kate._07" to good })
        onNodeWithText("KATE._07").assertExists()
        onNodeWithText("Take in a file").performClick()
        onNodeWithText("KATE._01").assertExists()
        assertEquals(setOf("KATE._07", "KATE._01"), session.saves.names.toSet())
        type('5'.code)
        assertEquals(listOf("KATE._01", "KATE._07"), rows)
    }

    @Test fun aFileThatIsNoSave() {
        val damaged = good.copyOf().also { it[1000] = (it[1000] + 1).toByte() }
        for (data in listOf(ByteArray(0), ByteArray(3000), damaged, good.copyOf(good.size / 2 * 2 - 100))) runComposeUiTest {
            val store = MemoryStore().also { it.picked = "Notes.txt" to data }
            page(store)
            onNodeWithText("Take in a file").performClick()
            onNodeWithText("Notes.txt is no saved game of Frontier: Elite II.").assertExists()
            assertEquals(emptySet(), store.kept.keys)
            assertEquals(emptyList(), session.saves.names)
            // The next one that is good takes the line away.
            store.picked = "a" to good
            onNodeWithText("Take in a file").performClick()
            onNodeWithText("Notes.txt is no saved game of Frontier: Elite II.").assertDoesNotExist()
            assertEquals(setOf("A._01"), store.kept.keys)
        }
    }

    /** Android may throw the page away while the player chooses: what is said then is on the next one. */
    @Test fun thePageIsMadeAnew() = runComposeUiTest {
        val store = MemoryStore().also { it.picked = "Notes.txt" to ByteArray(0) }
        var n by mutableStateOf(0)
        start(store)
        setContent { key(n) { SavesPage(session.saves) } }
        onNodeWithText("Take in a file").performClick()
        n++
        onNodeWithText("Notes.txt is no saved game of Frontier: Elite II.").assertExists()
    }

    @Test fun aFileIsGiven() = runComposeUiTest {
        val store = MemoryStore("KATE._07" to good)
        page(store)
        onNodeWithText("Give as a file").performClick()
        assertEquals("KATE._07", store.given.single().first)
        assertContentEquals(good, store.given.single().second)
    }

    /** On the desktop they are files already. */
    @Test fun whereTheyAre() = runComposeUiTest {
        val store = MemoryStore("KATE._07" to good, takesFiles = false)
        page(store)
        onNodeWithText("KATE._07").assertExists()
        onNodeWithText("Take in a file").assertDoesNotExist()
        onNodeWithText("Give as a file").assertDoesNotExist()
        onNodeWithText("/somewhere/saves", substring = true).assertExists()
    }

    @Test fun theLibraryHasThePage() = runComposeUiTest {
        mainClock.autoAdvance = false
        start(MemoryStore("KATE._07" to good))
        setContent { LibraryScreen(session.library, session.saves) {} }
        mainClock.advanceTimeBy(100)
        onNodeWithText("Saved games").performClick()
        mainClock.advanceTimeBy(100)
        onNodeWithText("KATE._07").assertExists()
    }

    // ------------------------------------------- beside the picture

    private fun ComposeUiTest.game(width: Int = 640, height: Int = 480) {
        mainClock.autoAdvance = false
        start()
        setContent { Box(Modifier.requiredSize(width.dp, height.dp)) { GameScreen(session) {} } }
        pass()
    }

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }
    private fun ComposeUiTest.press(keys: List<Key>) = keys.forEach { key ->
        onNodeWithTag("game").performKeyInput { keyDown(key); keyUp(key) }
        pass()
    }

    @Test fun theLineUnderThePicture() = runComposeUiTest {
        game()
        store.isFull = true
        press(listOf(Key.One, Key.Escape, Key.Escape, Key.F8, Key.Enter, Key.F1))
        pass()
        onNodeWithText("JAMESON._01 could not be kept", substring = true).assertExists()
        store.isFull = false
        press(listOf(Key.Escape, Key.Escape, Key.F8, Key.Enter, Key.F1))
        pass()
        onNodeWithText("could not be kept", substring = true).assertDoesNotExist()
    }

    @Test fun theLettersOfTheManual() {
        for ((width, height) in listOf(640 to 480, 360 to 700)) for (isRight in listOf(true, false)) runComposeUiTest {
            game(width, height)
            press(listOf(Key.One, Key.F4))
            onNodeWithTag("letter A").assertDoesNotExist()
            state.time.sinceStart = state.law.trust
            rules.at("getEvents")!!.at("send", 5, state.ship)
            press(listOf(Key.F4))
            pass()
            val wanted = assertNotNull(flight.wanted)
            val trust = state.law.trust
            for (letter in 'A'..'Z') onNodeWithTag("letter $letter").assertExists()
            val marked = ('A'..'Z').filter { onNodeWithTag("letter $it").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true }
            assertEquals(listOf('A' + wanted), marked)
            onNodeWithTag("letter ${'A' + if (isRight) wanted else (wanted + 1) % 26}").performClick()
            pass(3)
            assertNull(flight.wanted)
            assertEquals(isRight, state.law.trust == 4 * trust)
            onNodeWithTag("letter A").assertDoesNotExist()
            // The keyboard is still the game's.
            press(listOf(Key.F2))
            assertFalse(state.cockpit.isOpen)
        }
    }

    /** Letters, the way back and Enter are for the name. Under way none of them steers. */
    @Test fun aNameIsTyped() = runComposeUiTest {
        game()
        press(listOf(Key.One, Key.F4, Key.One, Key.F7))
        pass(40)
        press(listOf(Key.Escape, Key.Escape, Key.F8))
        session.down(0xE0); session.up(0xE0)
        pass()
        assertTrue(flight.isTyping)
        repeat(7) { press(listOf(Key.Backspace)) }
        fun ship() = state.ship.bytes.copyOf(TURNED)
        val before = ship()
        press(listOf(Key.Z, Key.A, Key.Z))
        onNodeWithTag("game").performKeyInput { keyDown(Key.ShiftLeft); keyDown(Key.Z); keyUp(Key.Z); keyUp(Key.ShiftLeft) }
        pass()
        assertEquals("zazz", state.career.name.decodeToString().lowercase())
        press(listOf(Key.Enter))
        assertFalse(flight.isTyping)
        press(listOf(Key.Enter))
        assertEquals(setOf("ZAZZ._01"), store.kept.keys)
        pass(20)
        assertContentEquals(before, ship())
        assertEquals(listOf(0, 0), state.cockpit.axes.toList())
    }

    private companion object {
        const val ENTER = 0x0D
        const val ESCAPE = dev.pelotasplus.frontier.screens.Key.ESCAPE
        const val F1 = 0xF1
        const val F7 = 0xF7
        const val F8 = 0xF8
        const val F9 = 0xF9
        const val PACE = 0xC1

        /** How the ship lies: its nine numbers. */
        const val TURNED = 18
    }
}
