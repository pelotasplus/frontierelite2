package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.MapWords
import dev.pelotasplus.frontier.rules.desk.StatusBook
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Shown
import dev.pelotasplus.frontier.screens.StartScreen
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What lies under the sharp picture and what over it: put together, it is the original's. */
class SharpScreensTest {
    /** The original bends the pictures on surfaces, and `SharpTest.pictures` looks at them: here each has one colour, in both pictures. */
    @BeforeTest fun begin() {
        Recorded.scenery.easel.seen = { list, colours, before, canvas -> Listed("", list, colours, before, ByteArray(0), emptyList()).plain().copyInto(canvas.pixels, 0, 0, VIEW) }
    }

    @AfterTest fun end() {
        Recorded.scenery.easel.seen = null
    }

    /** How many of the points of the view are not the original's, once all is laid together. */
    private fun wrong(shown: Shown, what: String): Double {
        val sharp = assertNotNull(shown.sharp, what)
        val under = sharp.under ?: ByteArray(VIEW) { sharp.behind.toByte() }
        assertEquals(VIEW, under.size)
        assertEquals(VIEW, sharp.over.size)
        val all = Agreement(under, sharp.mesh)
        for (at in 0..<VIEW) if (sharp.over[at]) for (j in 0..2) for (i in 0..2) all.samples[960 * (at / 320 * 3 + j) + at % 320 * 3 + i] = shown.pixels[at]
        return all.wrong(shown.pixels).toDouble() / VIEW
    }

    private fun assertRight(shown: Shown, what: String, most: Double = 0.01) = wrong(shown, what).let { assertTrue(it <= most, "$what: ${100 * it}% wrong") }

    private fun sharp(how: Int = 1) = Player(how).also { it.screen.rows = 200 }.go(2)

    @Test fun theViews() {
        val player = sharp(0x201)
        assertRight(player.screen.shown, "in the hall", 0.02)
        for (look in 1..4) assertRight(player.press(Key.F1).screen.shown, "in the hall, look ${player.state.world.look}", 0.02)
        val out = Player.out().also { it.screen.rows = 200 }
        for (look in 0..4) assertRight(out.press(Key.F1).go().screen.shown, "in flight, look ${out.state.world.look}")
        out.hunter(300)
        repeat(20) { assertRight(out.go().screen.shown, "a fight, pass $it") }
        val ground = sharp()
        for (look in 0..4) assertRight(ground.press(Key.F1).go().screen.shown, "on the ground, look ${ground.state.world.look}")
    }

    /** The scenes of a start and a docking are drawn over the view before them. */
    @Test fun theWayOut() {
        val player = sharp(0x201).launch()
        var kept = 0
        var n = 0
        while (player.doing != Doing.BY_HAND && n++ < 400) {
            player.go()
            val sharp = assertNotNull(player.screen.shown.sharp)
            if (sharp.under != null) kept++
            if (n % 5 == 0) assertRight(player.screen.shown, "pass $n, state ${player.doing.toString(16)}", 0.02)
        }
        assertTrue(kept > 10, "$kept")
    }

    @Test fun theMaps() {
        val player = Player.out().also { it.screen.rows = 200 }
        player.press(Key.F2).go()
        assertEquals(MapWords.STARS, player.state.panel.openMap)
        assertRight(player.screen.shown, "the stars")
        player.press(Key.F2).go()
        assertRight(player.screen.shown, "the orbits")
        player.press(Key.F2, 0xFA).go()
        assertEquals(MapWords.GALAXY, player.state.panel.openMap)
        assertNull(player.screen.shown.sharp, "the galaxy is flat")
        player.press(0xF6).go()
        assertNull(player.screen.shown.sharp, "the system is flat")
        player.press(Key.F1).go()
        assertRight(player.screen.shown, "the view again")
    }

    @Test fun shipsOnPages() {
        val player = sharp(0x201)
        player.press(Key.F3).go()
        val own = player.screen.shown
        assertNotNull(assertNotNull(own.sharp, "our own ship").under)
        assertRight(own, "our own ship")
        player.state.status.next = StatusBook.CONTRACTS
        player.press(Key.F3).go()
        assertEquals(StatusBook.CONTRACTS, player.state.status.page)
        assertNull(player.screen.shown.sharp, "the one page without a ship")
        player.press(Key.ESCAPE, Key.ESCAPE).go()
        assertNull(player.screen.shown.sharp, "the preferences")
    }

    @Test fun theOpeningAndTheStone() {
        val opening = StartScreen(Original.program, Recorded.scenery, Opening(Original.program, Recorded.scenery)).also { it.rows = 200 }
        var n = 0
        while (opening.clock < Opening.CHOICE + 40 * 1988) {
            opening.pass(Input(), 2)
            if (n++ % 50 == 0) assertRight(opening.shown, "the opening at ${opening.clock.toString(16)}", 0.02)
        }
        opening.pass(Input(), 2)
        assertTrue(assertNotNull(opening.shown.sharp).over.count { it } > 500, "the words are over it")

        val player = sharp(0x201)
        player.crash()
        player.until("the stone", 600) { player.state.world.stageLeft in 0..2 * 994 }.go(150)
        assertEquals(0, assertNotNull(player.screen.shown.sharp).behind)
        assertTrue(player.screen.shown.pixels.count { it.toInt() != 0 } > 2000)
        assertRight(player.screen.shown, "the stone")
    }

    /** The pointer is over all, and known as such. */
    @Test fun thePointer() {
        val player = Player.out().also { it.screen.rows = 200 }
        player.pass(Input(place = 100 to 60))
        val there = player.screen.shown
        assertTrue(there.hasPointer)
        player.pass(Input(place = 200 to 60))
        val over = assertNotNull(there.sharp).over
        val later = assertNotNull(player.screen.shown.sharp).over
        fun near(all: BooleanArray, x: Int) = (0..<VIEW).count { all[it] && it % 320 in x - 3..x + 16 && it / 320 in 57..76 }
        assertTrue(near(over, 100) > near(later, 100) && near(later, 200) > near(over, 200))
    }

    /** What one pass showed is still so after the next. */
    @Test fun nothingShownIsWrittenAgain() {
        val player = Player.out().also { it.screen.rows = 200 }
        player.press(Key.F1).go()
        val shown = player.screen.shown
        val sharp = assertNotNull(shown.sharp)
        val held = listOf(shown.pixels.copyOf(), ByteArray(VIEW) { if (sharp.over[it]) 1 else 0 }, sharp.mesh.shades.copyOf())
        val places = sharp.mesh.places.copyOf()
        player.hold(5, 0xCB)
        assertContentEquals(held[0], shown.pixels)
        assertContentEquals(held[1], ByteArray(VIEW) { if (sharp.over[it]) 1 else 0 })
        assertContentEquals(held[2], sharp.mesh.shades)
        assertContentEquals(places, sharp.mesh.places)
        assertNotSame(sharp.mesh, player.screen.shown.sharp?.mesh)
    }

    /** From one pass to the next, and back; the number of rows too. */
    @Test fun switchedInTheMiddle() {
        val player = sharp(0x201)
        val before = player.screen.shown.sharp?.mesh
        val state = player.state
        assertNotNull(before)
        player.screen.rows = null
        assertNull(player.go().screen.shown.sharp)
        assertEquals(Look.AHEAD, state.world.look)
        player.screen.rows = 1080
        val finer = assertNotNull(player.go(2).screen.shown.sharp).mesh
        assertTrue(finer.count > 0)
    }

    /** Whoever makes a list by himself would forget the forms. */
    @Test fun everyListHasForms() {
        val root = File("sharedLogic/src/commonMain/kotlin")
        val makers = root.walk().filter { it.extension == "kt" }.filter { "[^\\w]DrawList\\(".toRegex().containsMatchIn(it.readText().replace("class DrawList(", "")) }.map { it.name }.toList()
        assertEquals(listOf("World.kt"), makers)
        val painters = root.walk().filter { it.extension == "kt" && "painter.paint(" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("Easel.kt"), painters)
    }

    private companion object {
        const val VIEW = 320 * 168
    }
}
