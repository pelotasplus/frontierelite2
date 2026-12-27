package dev.pelotasplus.frontier.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.screens.Key
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.test.*

/** The game goes on in the next run of an app that was ended while nobody saw it. */
@OptIn(ExperimentalTestApi::class)
class KeptFileTest {
    private val folder = createTempDirectory().toFile()
    private val file = File(folder, "game.kept")
    private val beside = File(folder, "game.kept.new")

    /** What is to be done on the thread of the screen. */
    private val answers = LinkedBlockingQueue<() -> Unit>()
    private fun keeper() = KeptFile(folder) { answers.add(it) }

    @AfterTest fun away() { folder.deleteRecursively() }

    private fun answer() = assertNotNull(answers.poll(5, TimeUnit.SECONDS), "no answer")()

    private fun read(keeper: KeptFile = keeper()): ByteArray? {
        var found: ByteArray? = null
        keeper.load { found = it }
        answer()
        return found
    }

    // ------------------------------------------------------------ the file

    @Test fun thereAndBackOnce() {
        assertNull(read())
        keeper().keep(byteArrayOf(1, 2, 3))
        assertContentEquals(arrayOf("game.kept"), folder.list())
        val next = keeper()
        assertContentEquals(byteArrayOf(1, 2, 3), read(next))
        // Whoever ends the app now does it once.
        assertFalse(file.exists())
        assertNull(read(next))
    }

    @Test fun theLaterOneCounts() {
        val keeper = keeper()
        keeper.keep(byteArrayOf(1))
        keeper.keep(byteArrayOf(2, 2))
        assertContentEquals(byteArrayOf(2, 2), read())
        keeper.keep(byteArrayOf(3))
        keeper.keep(null)
        // At once: the app may be ended now, and the lost ship would fly again.
        assertFalse(file.exists())
        assertNull(read(keeper))
    }

    /** The app was ended while it wrote: the half one stands beside. */
    @Test fun endedWhileItWrites() {
        keeper().keep(byteArrayOf(1, 2, 3))
        beside.writeBytes(byteArrayOf(9))
        assertContentEquals(byteArrayOf(1, 2, 3), read())
        assertFalse(beside.exists())
        beside.writeBytes(byteArrayOf(9))
        assertNull(read())
    }

    @Test fun aDiskThatTakesNothing() {
        val keeper = keeper()
        keeper.keep(byteArrayOf(1, 2, 3))
        // Nothing can be written there.
        File(beside, "full").mkdirs()
        keeper.keep(byteArrayOf(4))
        assertContentEquals(byteArrayOf(1, 2, 3), file.readBytes())
        // A folder that is none.
        val none = File(folder, "none").apply { writeText("") }
        KeptFile(none) { answers.add(it) }.run {
            keep(byteArrayOf(1))
            assertNull(read(this))
        }
    }

    // ------------------------------------------------------------- the app

    private val store = object : GameStore {
        override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(Original.files)
        override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)
    }

    private class Quiet(override var isResting: Boolean = false) : SoundOutput by NoOutput

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }

    /** A run of the app, as far as the answer about the kept game. */
    private var run by mutableStateOf<Kept?>(null)
    private var keeper = keeper()

    private fun ComposeUiTest.begin(isAnswered: Boolean = true): Kept {
        mainClock.autoAdvance = false
        keeper = keeper()
        run = Kept(Quiet())
        pass(3)
        if (isAnswered) {
            answer()
            pass(3)
        }
        return run!!
    }

    private fun ComposeUiTest.screen() = setContent {
        val now = run
        if (now != null) key(now) { App(store, MemoryStore(), null, kept = now, keeper = keeper) }
    }

    private fun ComposeUiTest.press(vararg codes: Int) = codes.forEach {
        run!!.session!!.tap(it)
        pass(2)
    }

    private fun Kept.flight() = assertIs<Session.Flight>(assertNotNull(session).now).screen.game.state

    private fun ComposeUiTest.flown(): Kept = begin().also {
        press('2'.code)
        pass(30)
    }

    @Test fun theNextRunGoesOn() = runComposeUiTest {
        screen()
        val first = flown()
        assertFalse(file.exists())
        first.keep()
        assertTrue(file.exists())
        val then = first.flight().now
        val next = begin()
        assertNotSame(first, next)
        // Its first picture is that of the game, and the time stands.
        assertEquals(then, next.flight().now)
        pass(30)
        assertEquals(then, next.flight().now)
        assertTrue(next.flight().time.isPaused)
        press(0xC1)
        pass(10)
        assertTrue(next.flight().now > then)
        assertFalse(file.exists())
        // And that is kept again.
        next.keep()
        assertEquals(next.flight().now, begin().flight().now)
    }

    /** Android may start a second window of the app before the first one is gone. */
    @Test fun twoWindows() = runComposeUiTest {
        screen()
        val run = flown()
        run.comes()
        assertFalse(run.isResting)
        run.comes()
        run.goes()
        assertFalse(run.isResting)
        assertFalse(file.exists())
        run.goes()
        assertTrue(run.isResting)
        assertTrue(file.exists())
        run.comes()
        assertFalse(run.isResting)
    }

    /** The app was only out of sight. */
    @Test fun theSameRunGoesOn() = runComposeUiTest {
        screen()
        val run = flown()
        val session = run.session
        val flight = session!!.now
        run.keep()
        pass(10)
        assertSame(session, run.session)
        assertSame(flight, session.now)
        assertFalse(run.flight().time.isPaused)
    }

    @Test fun whatEndsAGame() = runComposeUiTest {
        screen()
        // New game, in the library.
        flown().apply {
            keep()
            session!!.startAnew()
        }
        settled()
        assertFalse(file.exists())
        assertIs<Session.Opening>(begin().session!!.now)
        // F10 in the preferences.
        flown().keep()
        press(Key.ESCAPE, Key.ESCAPE, 0xFA)
        assertIs<Session.Opening>(run!!.session!!.now)
        settled()
        assertFalse(file.exists())
        // The ship is lost.
        val lost = flown()
        lost.keep()
        lost.flight().world.state = Doing.GONE
        lost.keep()
        settled()
        assertFalse(file.exists())
    }

    /** Whatever was asked of the disk is done. */
    private fun settled() { read(keeper) }

    @Test fun inTheOpeningThereIsNoGame() = runComposeUiTest {
        screen()
        begin().keep()
        assertFalse(file.exists())
        assertIs<Session.Opening>(begin().session!!.now)
    }

    @Test fun aBadOneIsTheOpening() = runComposeUiTest {
        screen()
        for (data in listOf(ByteArray(0), ByteArray(5000) { it.toByte() })) {
            file.writeBytes(data)
            assertIs<Session.Opening>(begin().session!!.now)
            assertFalse(file.exists())
        }
    }

    /** Android stops the app before anybody has read what is kept. */
    @Test fun stoppedBeforeItIsRead() = runComposeUiTest {
        screen()
        flown().keep()
        val data = file.readBytes()
        Kept().keep()
        assertContentEquals(data, file.readBytes())
        // Or while it is read: it is out of sight already when the game comes.
        val next = begin(isAnswered = false)
        next.isResting = true
        next.keep()
        answer()
        assertNotNull(next.session)
        assertTrue(file.exists())
    }

    /** The activity is made anew while the first still waits for its answer. */
    @Test fun twoThatRead() = runComposeUiTest {
        screen()
        flown().keep()
        val kept = begin(isAnswered = false)
        run = null
        pass(2)
        run = kept
        pass(2)
        repeat(2) { answer() }
        pass(2)
        assertIs<Session.Flight>(kept.session!!.now)
    }
}
