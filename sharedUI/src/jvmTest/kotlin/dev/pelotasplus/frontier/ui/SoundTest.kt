package dev.pelotasplus.frontier.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.audio.Played
import dev.pelotasplus.frontier.audio.Renderer
import dev.pelotasplus.frontier.data.GameFiles
import kotlin.math.abs
import kotlin.test.*

/** What goes from the game to the loudspeaker, and the choice of the card. */
@OptIn(ExperimentalTestApi::class)
class SoundTest {
    private class Written : SoundOutput {
        val all = ArrayList<Played>()
        var tries = 0
        override var isResting = false
        override fun post(played: Played) { all += played }
        override fun tryAgain() { tries++ }

        /** How loud it gets, as if the chip had been switched on then. */
        fun peak(from: Int = 0): Float = Renderer(RATE).let { renderer ->
            all.drop(from).maxOf { played ->
                renderer.post(played)
                (0..<RATE / 25).maxOf { abs(renderer.next()) }
            }
        }
    }

    private class Word(var word: String? = null) : Settings {
        override fun load(onDone: (String?) -> Unit) = onDone(word)
        override fun keep(words: String) { word = words }
    }

    private val out = Written()
    private val kept = Kept(out)
    private val store = object : GameStore {
        override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(Original.files)
        override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)
    }
    private val session get() = kept.session!!

    private fun ComposeUiTest.open(settings: Settings = NoSettings) {
        mainClock.autoAdvance = false
        setContent { App(store, MemoryStore(), null, kept = kept, settings = settings) }
        pass(3)
    }

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }
    private fun ComposeUiTest.press(key: Key) {
        onRoot().performKeyInput { keyDown(key); keyUp(key) }
        pass()
    }

    @Test fun eachPassIsPosted() {
        val session = Session(GameFiles.open(Original.files), MemoryStore(), out)
        repeat(50) { session.pass() }
        assertEquals(50, out.all.size)
        assertEquals(404, out.all.sumOf { it.ticks })
        // Its tune begins softly.
        repeat(550) { session.pass() }
        assertTrue(out.peak() > 0.02f, "The opening is silent: ${out.peak()}")
        // The pass that begins a game has a second one in it, but takes no longer.
        session.down('1'.code)
        session.pass()
        assertIs<Session.Flight>(session.now)
        assertEquals(601, out.all.size)
        repeat(200) { session.pass() }
        assertEquals(801, out.all.size)
    }

    @Test fun theLibraryIsQuiet() = runComposeUiTest {
        open()
        press(Key.Tab)
        pass()
        val before = out.all.size
        pass(20)
        assertEquals(before, out.all.size)
        press(Key.Tab)
        pass(5)
        assertTrue(out.all.size in before + 4..before + 7)
    }

    @Test fun startAnew() {
        val session = Session(GameFiles.open(Original.files), MemoryStore(), out)
        session.down('1'.code)
        repeat(50) { session.pass() }
        val before = out.all.size
        session.startAnew()
        repeat(600) { session.pass() }
        assertEquals(before + 601, out.all.size)
        assertTrue(out.peak(before + 400) > 0.02f, "The opening is silent the second time.")
    }

    @Test fun theButton() = runComposeUiTest {
        val settings = Word()
        open(settings)
        press(Key.One)
        for ((shown, next) in listOf("AdLib" to "Speaker", "Speaker" to "Off", "Off" to "AdLib")) {
            val tries = out.tries
            onNodeWithText("Sound: $shown").performClick()
            pass(2)
            onNodeWithText("Sound: $next").assertExists()
            assertEquals("$next Original", settings.word)
            assertEquals(cardOf(next), out.all.last().card)
            assertEquals(tries + 1, out.tries)
        }
        // The keyboard is still the game's.
        val before = session.clock
        press(Key.Escape)
        val stopped = session.clock
        pass(5)
        assertEquals(stopped, session.clock)
        assertTrue(stopped >= before)
        onNodeWithTag("game").assertExists()
    }

    @Test fun theChoiceIsKept() = runComposeUiTest {
        open(Word("Speaker"))
        assertEquals(Card.SPEAKER, session.card)
        assertEquals(Card.SPEAKER, out.all.last().card)
        onNodeWithText("Sound: Speaker").assertExists()
    }

    /** Nothing was kept, or something that is no card. */
    @Test fun aStoreThatFails() {
        for (word in listOf(null, "", "Roland", "\u0000")) assertEquals(Card.ADLIB, cardOf(word))
        for (card in Card.entries) assertEquals(card, cardOf(card.word))
        assertEquals(Card.NONE, cardOf(" off \n"))
    }

    /** The settings may come late: who has chosen by then keeps the choice. */
    @Test fun settingsThatComeLate() = runComposeUiTest {
        lateinit var answer: (String?) -> Unit
        open(object : Settings {
            override fun load(onDone: (String?) -> Unit) { answer = onDone }
            override fun keep(words: String) = Unit
        })
        onNodeWithText("Sound: AdLib").performClick()
        pass(2)
        answer("Off")
        pass(2)
        assertEquals(Card.SPEAKER, session.card)
    }

    @Test fun outOfSight() {
        kept.isResting = true
        assertTrue(out.isResting)
        kept.isResting = false
        assertFalse(out.isResting)
    }
}
