package dev.pelotasplus.frontier.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key as Button
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.Hold
import dev.pelotasplus.frontier.rules.TimeWords
import dev.pelotasplus.frontier.screens.Key
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** How to play: that a player finds it, and that who does what it says comes home with more money. */
@OptIn(ExperimentalTestApi::class)
class GuideTest {
    private class OnlyThese(private val files: Map<String, ByteArray>) : GameStore {
        override fun load(onDone: (Map<String, ByteArray>?) -> Unit) = onDone(files)
        override fun save(files: Map<String, ByteArray>, onDone: (Boolean) -> Unit) = onDone(true)
    }

    private fun ComposeUiTest.pass() = mainClock.advanceTimeBy(100)
    private fun ComposeUiTest.open(kept: Kept = Kept()) {
        mainClock.autoAdvance = false
        setContent { Box(Modifier.requiredSize(900.dp, 700.dp)) { App(OnlyThese(Original.files), MemoryStore(), null, kept = kept) } }
        pass()
    }

    private fun ComposeUiTest.click(name: String) {
        onNodeWithText(name).performClick()
        pass()
    }

    @Test fun theOpeningLeadsToIt() = runComposeUiTest {
        open()
        click(HOW_TO_PLAY)
        onNodeWithText("Your first flight").assertExists()
        onNodeWithText("8 x 13", substring = true).assertDoesNotExist()
        click("Back to the game")
        onNodeWithTag("game").assertExists()
        // The other way still opens where it did.
        click("Library")
        onNodeWithText("8 x 13", substring = true).assertExists()
        onNodeWithText("Your first flight").assertDoesNotExist()
        click(HOW_TO_PLAY)
        onNodeWithText("Your first flight").assertExists()
    }

    /** In a flight it is a page of the library, and no button more over the picture. */
    @Test fun inAFlightTheLibraryHasIt() = runComposeUiTest {
        open()
        onNodeWithTag("game").performKeyInput { keyDown(Button.One); keyUp(Button.One) }
        repeat(3) { pass() }
        onNodeWithText(HOW_TO_PLAY).assertDoesNotExist()
        click("Library")
        click(HOW_TO_PLAY)
        onNodeWithText("Your first flight").assertExists()
    }

    @Test fun itSpeaksOfWhatIsInTheHand() = runComposeUiTest {
        val kept = Kept()
        open(kept)
        click(HOW_TO_PLAY)
        onNodeWithText("press F9 to", substring = true).assertExists()
        click("Back to the game")
        // Beside every box of the opening: a finger, and no start.
        onNodeWithTag("game").performTouchInput { down(center.copy(y = 690f)); up() }
        pass()
        assertTrue(kept.session!!.hasPad)
        click(HOW_TO_PLAY)
        onNodeWithText("press F9 to", substring = true).assertDoesNotExist()
        onNodeWithText("hold Faster", substring = true, ignoreCase = true).assertExists()
    }

    @Test fun itIsShort() {
        for (isTouch in listOf(false, true)) {
            val all = guide(isTouch)
            assertEquals(listOf("What this game is", "Your first flight", "Your first jump", "When somebody shoots", "What costs people their first ship"), all.map { it.title })
            assertEquals(3, all[0].lines.single().split(". ", "? ", "! ").size)
            for (steps in all.slice(1..2)) assertTrue(steps.isInOrder && steps.lines.size <= 12, "${steps.title}: ${steps.lines.size}")
            // Every key stands between two marks.
            for (line in all.flatMap { it.lines }) assertEquals(0, line.count { it == '`' } % 2, line)
        }
        assertTrue(guide(true).flatMap { it.lines }.none { "`F[0-9]".toRegex() in it || "press `" in it }, "there are no such keys under a finger")
    }

    @Test fun theReadmeSaysTheSame() {
        val readme = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "README.md") }.first { it.exists() && "Playing by touch" in it.readText() }
        val text = readme.readText().replace("\\s+".toRegex(), " ")
        for (isTouch in listOf(false, true)) for (chapter in guide(isTouch).slice(1..2)) for (line in chapter.lines) assertTrue(line in text, "not in the README: $line")
    }

    // ---------------------------------------------------------------- who does what it says

    /** Does what the guide says, by keys and the mouse or by fingers, through what the window tells the session. */
    private class Hand(val isTouch: Boolean, wait: Int) {
        val saves = MemoryStore()
        val session = Session(GameFiles.open(Original.files), saves).also { if (isTouch) it.touched() }
        val flight get() = assertIs<Session.Flight>(session.now, "the game is over").screen
        val state get() = flight.game.state
        val doing get() = state.world.state
        val target get() = state.things[state.world.target].name.decodeToString()

        init { go(wait) }

        fun go(passes: Int = 1) = repeat(passes) { session.pass() }

        fun key(vararg codes: Int) = codes.forEach {
            session.down(it, it)
            go(2)
            session.up(it)
            go(3)
        }

        fun click(x: Int, y: Int) {
            if (isTouch) session.fingers.down(1, x + 0.5f, y + 0.5f) else {
                session.point(x to y)
                session.buttons(true, false)
                session.click(x to y)
            }
            go(2)
            if (isTouch) session.fingers.up(1) else session.buttons(false, false)
            go(3)
        }

        /** Holds what steers: a key by its number and what it writes, or the button for the thumb. */
        fun hold(passes: Int, scan: Int, code: Int?, button: PadKey?) {
            if (isTouch) session.grip.down(2, Placed(button!!, Room(0, 0, 1, 1))) else session.down(code, scan, scan)
            go(passes)
            if (isTouch) session.grip.up(2) else session.up(scan)
            go(2)
        }

        fun press(button: PadKey, key: Int = button.code!!) = if (isTouch) hold(2, 0, null, button) else key(key)

        /** One of the four at the right below: its key, or the finger on it. */
        fun panel(n: Int) = if (isTouch) click(265 + 16 * (n - 7), 192) else key(0xF0 + n)

        /** The four at the left below. */
        fun page(n: Int) = if (isTouch) click(8 + 16 * (n - 1), 192) else key(0xF0 + n)

        fun until(what: String, most: Int = 3000, isDone: () -> Boolean) {
            var n = 0
            while (!isDone()) {
                check(n++ < most) { "$what never came: doing ${doing.toString(16)}, height ${state.cockpit.height}, speed ${state.cockpit.speed} of ${state.cockpit.speedSet}, pace ${state.time.pace}, target ${state.world.target}" }
                go()
            }
        }

        /** Whatever in the picture could be meant. A player reads the names. */
        fun aim(first: () -> Unit = {}, isMeant: (String) -> Boolean) = aimAt(first) { state.world.target != 0 && isMeant(target) }

        fun aimAt(first: () -> Unit = {}, isMeant: () -> Boolean) {
            first()
            val all = buildSet { for (y in 5..155 step 3) for (x in 2..316 step 3) flight.aimedAt(x, y).let { if (it != (x to y)) add(it) } }
            // From the middle outwards, where one already is.
            for ((x, y) in all.filter { it != 160 to 84 }.sortedBy { (x, y) -> abs(x - 160) + abs(y - 84) } + (160 to 84)) {
                first()
                click(x, y)
                if (isMeant()) return
            }
            error("not to be seen among $all")
        }

        val isInPort get() = doing == Doing.IN_BERTH || doing == Doing.BERTHED

        fun isFlownIn(faster: Int) {
            repeat(3) { if (doing != Doing.AUTOPILOT) panel(7) }
            assertEquals(Doing.AUTOPILOT, doing)
            // The guide: again whenever the time has become slow by itself.
            until("the berth", 9000) {
                if (state.time.pace == TimeWords.NORMAL && !isInPort) repeat(faster) { press(PadKey.FASTER_TIME, ']'.code) }
                isInPort
            }
        }
    }

    /** What the hand does for each line, and what must stand in it. */
    private class Step(val word: String, val touchWord: String = word, val act: Hand.() -> Unit)

    private val launch = Step("`F4`", "telephone") {
        page(4)
        if (isTouch) click(150, 24) else key('1'.code)
        assertEquals(1, state.cockpit.mayGo)
    }
    private val lift = Step("`F7`", "above 7") {
        panel(7)
        until("the height") { state.cockpit.height > 300_000 }
        panel(9)
    }
    private val nose = Step("`Z`", "drag") {
        if (isTouch) {
            session.fingers.down(1, 160f, 80f)
            for (n in 1..20) {
                session.fingers.move(1, 160f, 80f + 3 * n)
                go()
            }
            session.fingers.up(1)
            go(10)
        } else hold(25, 0x2C, 'z'.code, null)
    }
    private val climb = Step("`Enter`", "`Faster`") { hold(75, 0x1C, null, PadKey.FASTER) }
    private val high = Step("`]`", "`»`") {
        press(PadKey.FASTER_TIME, ']'.code)
        until("the speed") { state.cockpit.speed * 0.34375 > 25_000 }
        press(PadKey.SLOWER_TIME, '['.code)
        assertEquals(TimeWords.NORMAL, state.time.pace)
    }
    private val out = listOf(launch, lift, nose, climb, high)

    private val flight = listOf(
        Step("`1`", "tap") {
            if (isTouch) {
                click(160, 10)
                click(94, 44)
            } else key('1'.code)
            until("the port") { session.now is Session.Flight }
            go(5)
            assertEquals(1, (session.now as Session.Flight).start)
        },
    ) + out + listOf(
        Step("`F1`", "`View`") {
            press(PadKey.VIEW)
            aim { it.startsWith("Sirocco") }
        },
        Step("Autopilot") { isFlownIn(1) },
        Step("`Esc`") {
            press(PadKey.ESCAPE)
            press(PadKey.ESCAPE)
            panel(8)
            click(245, 8)
            assertEquals(1, saves.kept.size)
            press(PadKey.VIEW)
        },
    )

    private val jump = listOf(
        Step("*Buy*") {
            page(4)
            if (isTouch) click(150, 126) else key('4'.code)
            click(129, 59)
            assertEquals(1, state.hold.goods[MEAT])
            press(PadKey.VIEW)
        },
        Step("as before") {
            var n = 0
            while (state.world.look != Look.AHEAD) {
                check(n++ < 4)
                press(PadKey.VIEW)
            }
            out.forEach { it.act(this) }
        },
        Step("`F2`", "stars") {
            page(2)
            val star = session.library.galaxy.find("Barnards Star")!!.bits
            var n = 0
            while (state.goal.star != star) {
                check(n++ < 60) { "the star never came" }
                hold(1, 0xCD, Key.RIGHT, PadKey.RIGHT)
                hold(1, 0xC8, Key.UP, PadKey.UP)
            }
        },
        Step("`F8`", "above 8") {
            press(PadKey.VIEW)
            panel(8)
            assertEquals(Doing.JUMPING, doing)
            until("the other star") { doing != Doing.JUMPING }
            go(30)
        },
        Step("twice") {
            page(2)
            page(2)
            // The mouse stays down on the lens, or a thumb on the button.
            if (isTouch) hold(90, 0, null, PadKey.MAP_NEARER) else {
                session.point(265 to 192)
                session.buttons(true, false)
                session.click(265 to 192)
                go(60)
                session.buttons(false, false)
                go(3)
            }
            aimAt { state.things[state.orbitMap.middle].name.decodeToString().startsWith("Cooke") }
            click(265, 192)
            click(265, 192)
        },
        Step("`F10`", "above 10") {
            aim({ panel(10) }) { it.startsWith("Griffiths") || it.startsWith("Miller") }
            press(PadKey.VIEW)
        },
        Step("Autopilot") { isFlownIn(4) },
        Step("*Sell*") {
            page(4)
            if (isTouch) click(150, 126) else key('4'.code)
            click(142, 59)
            assertEquals(0, state.hold.goods[MEAT])
        },
        Step("Hydrogen") {
            // One row for each click.
            click(129, 161)
            click(129, 161)
            click(129, 149)
            assertEquals(1, state.hold.goods[Hold.HYDROGEN])
        },
    )

    private fun play(isTouch: Boolean, wait: Int) {
        val hand = Hand(isTouch, wait)
        val before = 1000
        for ((steps, chapter) in listOf(flight to guide(isTouch)[1], jump to guide(isTouch)[2])) {
            assertEquals(steps.size, chapter.lines.size, chapter.title)
            for ((n, step) in steps.withIndex()) {
                val word = if (isTouch) step.touchWord else step.word
                assertTrue(word in chapter.lines[n], "$word is not in ${n + 1}: ${chapter.lines[n]}")
                try { step.act(hand) } catch (e: Throwable) { throw AssertionError("${chapter.title}, ${n + 1}, ${if (isTouch) "touch" else "keys"} after $wait: ${chapter.lines[n]}: ${e.message}", e) }
            }
        }
        assertTrue(hand.isTouch == isTouch && hand.isInPort)
        assertTrue(hand.state.career.money > before + 500, "${hand.state.career.money} of $before")
    }

    /** Whoever reads slowly starts later: other dice, other ships about, the port on another side. */
    @Test fun theGuideWorks() = listOf(5, 100, 777, 2500).forEach { play(false, it) }
    @Test fun theGuideWorksByTouch() = listOf(5, 100, 777, 2500).forEach { play(true, it) }

    private companion object {
        const val MEAT = 4
    }
}
