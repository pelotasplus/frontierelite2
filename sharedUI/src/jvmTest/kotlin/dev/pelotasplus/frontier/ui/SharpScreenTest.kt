package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.draw.sharp.Mesh
import dev.pelotasplus.frontier.screens.Shown
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The second picture in the window: how it comes, that it is right, and that it is gone again. */
@OptIn(ExperimentalTestApi::class)
class SharpScreenTest {
    private var size by mutableStateOf(DpSize(640.dp, 480.dp))
    private lateinit var session: Session
    private var library = 0
    private val flight get() = assertIs<Session.Flight>(session.now).screen
    private val state get() = flight.game.state

    /** What another module keeps to itself. */
    private fun Any.at(name: String, vararg with: Any): Any? =
        javaClass.methods.first { it.name.substringBefore('$') == name && it.parameterCount == with.size }.invoke(this, *with)

    private val rules get() = flight.game.at("getRules")!!

    private fun ComposeUiTest.pass(times: Int = 1) = repeat(times) { mainClock.advanceTimeBy(48) }
    private fun ComposeUiTest.press(keys: List<Key>) = keys.forEach { key ->
        onNodeWithTag("game").performKeyInput { keyDown(key); keyUp(key) }
        pass()
    }

    private fun ComposeUiTest.open(keys: List<Key> = emptyList(), canSharpen: Boolean = true) {
        mainClock.autoAdvance = false
        session = Session(GameFiles.open(Original.files), MemoryStore(), canSharpen = canSharpen)
        setContent { Box(Modifier.requiredSize(size)) { GameScreen(session) { library++ } } }
        pass()
        press(keys)
    }

    private fun ComposeUiTest.picture(): BufferedImage = onNodeWithTag("game").captureToImage().toAwtImage()

    /** What should be seen in a window that is all picture, painted without a graphics card. */
    private fun painted(shown: Shown, wide: Int, high: Int): IntArray {
        val colours = shown.palette.argb()
        fun colour(n: Byte) = colours[n.toInt() and 0xFF]
        fun point(x: Int, y: Int) = (2 * y + 1) * 200 / (2 * high) * 320 + (2 * x + 1) * 320 / (2 * wide)
        val sharp = shown.sharp ?: return IntArray(wide * high) { colour(shown.pixels[point(it % wide, it / wide)]) }
        val all = IntArray(wide * high) { n -> point(n % wide, n / wide).let { if (it >= VIEW) 0 else sharp.under?.let { under -> colour(under[it]) } ?: colours[sharp.behind] } }
        paint(sharp.mesh, colours, all, wide, high)
        for (n in all.indices) point(n % wide, n / wide).let { if (it >= VIEW || sharp.over[it]) all[n] = colour(shown.pixels[it]) }
        return all
    }

    private fun paint(mesh: Mesh, colours: IntArray, all: IntArray, wide: Int, high: Int) {
        for (n in 0..<mesh.count step 3) {
            val x = DoubleArray(3) { mesh.places[2 * (n + it)] * wide / 320.0 - 0.5 }
            val y = DoubleArray(3) { mesh.places[2 * (n + it) + 1] * high / 200.0 - 0.5 }
            val area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0])
            if (area == 0.0) continue
            for (j in maxOf(ceil(y.min()).toInt(), 0)..minOf(y.max().toInt(), high - 1)) for (i in maxOf(ceil(x.min()).toInt(), 0)..minOf(x.max().toInt(), wide - 1)) {
                val one = ((i - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (j - y[0])) / area
                val two = ((x[1] - x[0]) * (j - y[0]) - (i - x[0]) * (y[1] - y[0])) / area
                if (one < 0 || two < 0 || one + two > 1) continue
                fun sheet(k: Int) = mesh.sheetPlaces[2 * n + k].let { it + one * (mesh.sheetPlaces[2 * n + 2 + k] - it) + two * (mesh.sheetPlaces[2 * n + 4 + k] - it) }.toInt()
                all[j * wide + i] = colours[(if (mesh.isPlain(n)) mesh.shades[n] else mesh.sheet.shades[sheet(1).coerceIn(0, mesh.sheet.high - 1) * mesh.sheet.wide + sheet(0).coerceIn(0, mesh.sheet.wide - 1)]).toInt() and 0xFF]
            }
        }
    }

    /** The share of the pixels that are as they should be, without the corner where the buttons stand. */
    private fun agree(seen: BufferedImage, shown: Shown): Double {
        val wanted = painted(shown, seen.width, seen.height)
        var all = 0
        var same = 0
        for (y in 0..<seen.height) for (x in 0..<seen.width) {
            if (y < 40 && x > seen.width - 340) continue
            all++
            if (seen.getRGB(x, y) == wanted[y * seen.width + x]) same++
        }
        return same.toDouble() / all
    }

    private fun ComposeUiTest.assertRight(what: String = "") = agree(picture(), session.shown).let { assertTrue(it > 0.995, "$what: $it") }

    /** How many pixels have another colour than the one beside them within the same point of the original's. */
    private fun fine(seen: BufferedImage) = (0..<seen.height * 168 / 200).sumOf { y -> (0..<seen.width - 340).count { x -> x * 320 / seen.width == (x + 1) * 320 / seen.width && seen.getRGB(x, y) != seen.getRGB(x + 1, y) } }

    @Test fun vSwitches() = runComposeUiTest {
        open(listOf(Key.One))
        assertNull(session.shown.sharp)
        press(listOf(Key.V))
        assertEquals(Look2D.SHARP, session.look)
        assertNotNull(session.shown.sharp)
        onNodeWithTag("game").performKeyInput { keyDown(Key.ShiftLeft); keyDown(Key.V); keyUp(Key.V); keyUp(Key.ShiftLeft) }
        pass()
        assertEquals(Look2D.ORIGINAL, session.look)
        assertNull(session.shown.sharp)
        // One that is held switches once, and with Alt it is the window's.
        onNodeWithTag("game").performKeyInput { keyDown(Key.V); advanceEventTime(1500) }
        pass(3)
        assertEquals(Look2D.SHARP, session.look)
        onNodeWithTag("game").performKeyInput { keyUp(Key.V); keyDown(Key.AltLeft); keyDown(Key.V); keyUp(Key.V); keyUp(Key.AltLeft) }
        pass()
        assertEquals(Look2D.SHARP, session.look)
    }

    /** There every other key leads to the choice of a start. */
    @Test fun vInTheOpening() = runComposeUiTest {
        open()
        pass(5)
        press(listOf(Key.V))
        pass(5)
        assertTrue(session.clock < CHOICE)
        assertEquals(Look2D.SHARP, session.look)
        assertNotNull(session.shown.sharp)
        press(listOf(Key.X))
        pass()
        assertTrue(session.clock >= CHOICE)
    }

    @Test fun vIsALetter() = runComposeUiTest {
        open(listOf(Key.One, Key.Escape, Key.Escape, Key.F8))
        session.down(0xE0); session.up(0xE0)
        pass()
        assertTrue(flight.isTyping)
        repeat(7) { press(listOf(Key.Backspace)) }
        press(listOf(Key.V, Key.A, Key.V))
        assertEquals("vav", state.career.name.decodeToString().lowercase())
        assertEquals(Look2D.ORIGINAL, session.look)
        press(listOf(Key.Enter, Key.F1))
        press(listOf(Key.Escape, Key.F4))
        state.time.sinceStart = state.law.trust
        rules.at("getEvents")!!.at("send", 5, state.ship)
        press(listOf(Key.F4))
        pass()
        assertNotNull(session.wanted)
        press(listOf(Key.V))
        pass(3)
        assertNull(session.wanted)
        assertEquals(Look2D.ORIGINAL, session.look)
    }

    @Test fun theButtonSwitches() = runComposeUiTest {
        open(listOf(Key.One))
        onNodeWithText("Picture: Original").performClick()
        pass()
        assertEquals(Look2D.SHARP, session.look)
        onNodeWithText("Picture: Sharp").assertExists()
        // The keyboard is still the game's, and the click was none on the picture.
        press(listOf(Key.F1))
        assertEquals(1, state.world.look and 0xFF)
        press(listOf(Key.V))
        onNodeWithText("Picture: Original").assertExists()
        assertEquals(0, library)
    }

    @Test fun itIsKept() {
        class Word(var words: String?) : Settings {
            override fun load(onDone: (String?) -> Unit) = onDone(words)
            override fun keep(words: String) { this.words = words }
        }
        val settings = Word("Speaker")
        val store = object : GameStore {
            override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(Original.files)
            override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(false)
        }
        for (look in listOf("Original", "Sharp", "Original")) runComposeUiTest {
            mainClock.autoAdvance = false
            setContent { App(store, MemoryStore(), null, settings = settings) }
            pass(3)
            onNodeWithText("Sound: Speaker").assertExists()
            onNodeWithText("Picture: $look").performClick()
            pass()
            assertEquals(if (look == "Sharp") "Speaker Original" else "Speaker Sharp", settings.words)
        }
        runComposeUiTest {
            mainClock.autoAdvance = false
            setContent { App(store, MemoryStore(), null, settings = settings) }
            pass(3)
            onNodeWithText("Sound: Speaker").performClick()
            pass()
            assertEquals("Off Sharp", settings.words)
        }
    }

    @Test fun itIsSharp() = runDesktopComposeUiTest(1280, 960) {
        size = DpSize(1280.dp, 960.dp)
        open(listOf(Key.Two, Key.F1, Key.F1, Key.F1))
        pass(3)
        assertRight("the original's")
        assertEquals(0, fine(picture()))
        press(listOf(Key.V))
        pass(2)
        val seen = picture()
        assertRight("outside")
        assertTrue(fine(seen) > 1500, "${fine(seen)}")
        // The panel is the original's, point for point.
        val wanted = painted(session.shown, 1280, 960)
        for (y in 807..<960) for (x in 0..<1280) assertEquals(wanted[1280 * y + x], seen.getRGB(x, y), "$x, $y")
        press(listOf(Key.F1))
        pass()
        assertRight("ahead")
    }

    /** The game's own pointer lies on all of it. */
    @Test fun thePointer() = runComposeUiTest {
        open(listOf(Key.Two, Key.V))
        onNodeWithTag("game").performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(300f, 200f)) }
        pass(2)
        val sharp = assertNotNull(session.shown.sharp)
        assertTrue((0..<VIEW).count { sharp.over[it] && it % 320 in 147..166 && it / 320 in 80..100 } > 20)
        assertRight()
    }

    @Test fun anotherSize() = runComposeUiTest {
        open(listOf(Key.Two, Key.V))
        for (it in listOf(DpSize(960.dp, 720.dp), DpSize(320.dp, 240.dp), DpSize(1000.dp, 750.dp))) {
            size = it
            pass(2)
            assertEquals(it.height.value.toInt(), flight.rows, "as fine as the window")
            assertRight("$it")
        }
        for (it in listOf(DpSize(200.dp, 150.dp), DpSize(700.dp, 3.dp), DpSize(0.dp, 0.dp), DpSize(300.dp, 900.dp))) {
            size = it
            pass(2)
        }
        size = DpSize(640.dp, 480.dp)
        pass(2)
        assertRight("again")
    }

    @Test fun anyMoment() = runComposeUiTest {
        open(listOf(Key.Two))
        fun both(what: String) = repeat(3) {
            press(listOf(Key.V))
            assertRight("$what, ${session.look}")
        }
        both("in the port")
        press(listOf(Key.F2))
        both("the stars")
        press(listOf(Key.F2))
        both("the orbits")
        press(listOf(Key.F3))
        both("our ship")
        press(listOf(Key.F4))
        both("the desk")
        press(listOf(Key.One))
        repeat(12) {
            pass(9)
            press(listOf(Key.V))
            assertRight("the way out, state ${state.world.state}, ${session.look}")
        }
        press(listOf(Key.Escape, Key.Escape))
        both("the preferences")
        press(listOf(Key.F1))
        rules.at("getDamage")!!.at("hurt", state.ship, 0x100_0000, state.world.ship)
        repeat(20) {
            pass(20)
            press(listOf(Key.V))
            assertRight("dead, $it")
        }
    }

    /** An older phone can not draw them. What was chosen elsewhere stays. */
    @Test fun withoutMeshes() = runComposeUiTest {
        open(canSharpen = false)
        session.look = Look2D.SHARP
        press(listOf(Key.V))
        pass(2)
        assertTrue(session.clock < CHOICE)
        press(listOf(Key.One))
        pass(2)
        onNodeWithText("Picture", substring = true).assertDoesNotExist()
        assertNull(session.shown.sharp)
        assertRight()
        assertEquals(Look2D.SHARP, session.look)
    }

    /** It shows the points that a finger chooses from, so it shows the original's, and the places are the same. */
    @Test fun theLoupe() = runComposeUiTest {
        open(listOf(Key.One, Key.V))
        val stage = stageIn(640, 480)
        onNodeWithTag("game").performTouchInput { down(stage.at(56, 192)) }
        pass()
        val loupe = loupeAt(stage, 56, 192)
        val seen = picture()
        val colours = session.shown.palette.argb()
        var same = 0
        for (y in 4..<28 step 3) for (x in 4..<45 step 3) {
            val wanted = colours[session.shown.pixels[320 * (loupe.fromY + y) + loupe.fromX + x].toInt() and 0xFF]
            if (seen.getRGB(loupe.left + (2 * x + 1) * loupe.width / (2 * Loupe.WIDE), loupe.top + (2 * y + 1) * loupe.height / (2 * Loupe.HIGH)) == wanted) same++
        }
        assertTrue(same > 8 * 14 * 3 / 4, "$same")
        onNodeWithTag("game").performTouchInput { up() }
        pass(2)
        assertTrue(!state.cockpit.isOpen, "the desk is open")
    }

    private companion object {
        const val VIEW = 320 * 168
        const val CHOICE = 0x9C2334
    }
}
