package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.rules.Starts
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.StartScene
import dev.pelotasplus.frontier.screens.StartScreen
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What the two screens do pass by pass with the player's keys and clicks. */
class ScreensTest {
    private val opening = Opening(Original.program, Recorded.scenery)
    private val starts = Starts(Original.program, Recorded.scenery)

    private fun screen() = StartScreen(Original.program, Recorded.scenery, opening)
    private fun scene(how: Int = 1) = StartScene(Original.program, Recorded.scenery, starts, how)
    private fun keys(vararg code: Int) = Input(keys = code.toList())
    private fun held(vararg code: Int) = Input(held = code.toSet())
    private fun StartScreen.passes(n: Int) = repeat(n) { assertSame(Next.Stay, pass(Input(), 2)) }

    /** Two ticks a pass; the second scene begins with the pass that crosses 05d340h. */
    @Test fun theOpeningRunsByTicks() {
        val screen = screen()
        screen.passes(10)
        assertEquals(0x400 + 10 * stepOf(2, 994), screen.clock)
        val crossing = (0x5D340 - 0x400 + 1987) / 1988
        screen.passes(crossing - 11)
        assertEquals(0, opening.at(screen.clock)!!.number)
        screen.passes(1)
        assertEquals(1, opening.at(screen.clock)!!.number)
    }

    @Test fun aLongPauseIsNoJump() {
        val screen = screen()
        for (ticks in listOf(3, 500, 30_000, Int.MAX_VALUE)) {
            val before = screen.clock
            screen.pass(Input(), ticks)
            assertEquals(before + 1988, screen.clock)
        }
        val scene = scene()
        val before = scene.world.clock
        scene.pass(Input(), 30_000)
        assertEquals(before + 1988, scene.world.clock)
    }

    @Test fun anyKeyShowsTheChoice() {
        for (input in listOf(keys('x'.code), keys(Key.ESCAPE), Input(clicks = listOf(300 to 5)))) {
            val screen = screen()
            screen.passes(3)
            assertSame(Next.Stay, screen.pass(input, 2))
            assertEquals(0x9C2334, screen.clock)
            screen.passes(1)
            // From now on any key starts like 1.
            assertEquals(1, assertIs<Next.Start>(screen.pass(keys('x'.code), 2)).how)
        }
    }

    @Test fun oneToThreeStart() {
        for ((key, how) in mapOf('1' to 0x001, '2' to 0x101, '3' to 0x201)) {
            assertEquals(how, assertIs<Next.Start>(screen().pass(keys(key.code), 2)).how)
        }
        for (key in "45") {
            val screen = screen()
            screen.passes(2)
            assertSame(Next.Stay, screen.pass(keys(key.code), 2))
            screen.passes(1)
        }
    }

    @Test fun aClickInABoxIsItsKey() {
        for ((y, how) in mapOf(40 to 0x001, 68 to 0x101, 84 to 0x201)) {
            for (x in listOf(90, 98)) assertEquals(how, assertIs<Next.Start>(screen().pass(Input(clicks = listOf(x to y)), 2)).how)
            for (x in listOf(89, 99)) {
                val screen = screen()
                assertSame(Next.Stay, screen.pass(Input(clicks = listOf(x to y)), 2))
                assertEquals(0x9C2334, screen.clock)
            }
        }
        assertSame(Next.Stay, screen().pass(Input(clicks = listOf(94 to 104)), 2))
    }

    /** The game waits until the space bar is up, and its picture stands still. */
    @Test fun aHeldSpaceBarDoesNotStartTwice() {
        val screen = screen()
        screen.pass(keys('x'.code), 2)
        assertSame(Next.Stay, screen.pass(Input(listOf(Key.SPACE), setOf(Key.SPACE)), 2))
        val clock = screen.clock
        repeat(20) { assertSame(Next.Stay, screen.pass(held(Key.SPACE), 2)) }
        assertEquals(clock, screen.clock)
        assertIs<Next.Start>(screen.pass(Input(), 2))
    }

    @Test fun theOpeningStartsOver() {
        val screen = screen()
        screen.pass(keys('x'.code), 2)
        var passes = 0
        while (screen.clock > 0x400) {
            screen.passes(1)
            assertTrue(++passes < 1000)
        }
        assertEquals((0xA3C878 - 0x9C2334 + 1987) / 1988, passes)
        assertTrue(screen.shown.pixels.copyOfRange(Framebuffer.WIDTH * 168, 64_000).all { it.toInt() == 0 }, "the logo is still there")
    }

    @Test fun aHundredTimesThereAndBack() {
        var first: ByteArray? = null
        repeat(100) {
            val screen = screen()
            screen.passes(1)
            val here = screen.shown.pixels + screen.shown.palette.rgb
            assertContentEquals(first ?: here, here)
            first = here
            val how = assertIs<Next.Start>(screen.pass(keys('1'.code), 2)).how
            val scene = scene(how)
            assertSame(Next.Stay, scene.pass(Input(), 2))
            assertSame(Next.Leave, scene.pass(keys(Key.ESCAPE), 2))
        }
    }

    @Test fun twoStartKeysAtOnce() {
        for (second in listOf('2'.code, Key.ESCAPE)) {
            val screen = screen()
            assertEquals(1, assertIs<Next.Start>(screen.pass(keys('1'.code, second), 2)).how)
        }
        assertEquals(0x101, assertIs<Next.Start>(screen().pass(Input(listOf('2'.code), clicks = listOf(94 to 44)), 2)).how)
    }

    @Test fun aSceneIsThatOfItsStart() {
        for ((how, state) in mapOf(1 to 0x60, 0x101 to 0x60, 0x201 to 0x54)) {
            val scene = scene(how)
            scene.pass(Input(), 2)
            assertEquals(state, scene.world.state)
            assertEquals(1168800, scene.world.day)
            assertTrue(scene.shown.pixels.copyOfRange(0, 320 * 168).toSet().size > 5)
            assertTrue(scene.shown.pixels.copyOfRange(320 * 168, 64_000).all { it.toInt() == 0 })
        }
        assertEquals(setOf(1, 2, 3), listOf(1, 0x101, 0x201).map { it / 0x100 + 1 }.toSet())
    }

    @Test fun theKeysOfTheViews() {
        val scene = scene()
        for ((key, look) in mapOf(Key.F2 to Look.REAR, Key.F3 to Look.OUTSIDE, Key.F1 to Look.AHEAD)) {
            assertSame(Next.Stay, scene.pass(keys(key), 2))
            assertEquals(look, scene.world.look)
        }
    }

    /** The original's own rule, el2m03:26a3: a sixteenth of the time, more when the key is held longer. */
    @Test fun theCameraGoesAroundTheShip() {
        val scene = scene()
        scene.pass(held(Key.LEFT, Key.FARTHER), 2)
        assertEquals(0 to 0xFF40, scene.world.outsideAcross to scene.world.outsideDistance)
        scene.pass(keys(Key.F3), 2)
        scene.pass(held(Key.LEFT, Key.UP), 2)
        assertEquals(1988 / 16 to 0x200 + 1988 / 16, scene.world.outsideAcross to scene.world.outsideUp)
        scene.pass(held(Key.RIGHT, Key.DOWN), 2)
        assertEquals(0 to 0x200, scene.world.outsideAcross to scene.world.outsideUp)
        repeat(20) { scene.pass(held(Key.LEFT), 2) }
        assertTrue(scene.world.outsideAcross > 20 * 1988 / 16)
        scene.pass(held(Key.FARTHER), 2)
        val far = scene.world.outsideDistance
        assertTrue(far < 0xFF40)
        repeat(300) { scene.pass(held(Key.NEARER), 2) }
        val near = scene.world.outsideDistance.toShort().toInt()
        assertTrue(near in -0xC0..-1, "$near")
        repeat(3000) { scene.pass(held(Key.FARTHER), 2) }
        assertEquals(0x8000, scene.world.outsideDistance)
        scene.pass(Input(), 2)
        assertTrue(scene.shown.pixels.isNotEmpty())
    }

    /** The day goes on, and with it the planets: after an hour of passes nothing stands as it did. */
    @Test fun theBodiesMove() {
        val scene = scene(0x101)
        val before = scene.world.things.map { it.bytes.copyOf() }
        repeat(500) { scene.pass(Input(), 2) }
        val moved = scene.world.things.filter { it.flag != 0 && it.slot != scene.world.ship && !it.bytes.copyOf(0x44).contentEquals(before[it.slot].copyOf(0x44)) }
        assertTrue(moved.size > 40, "${moved.size}")
        assertNotEquals(0, scene.world.stamp and 0xFF)
        assertContentEquals(before[scene.world.ship].copyOf(0x12), scene.world.self.bytes.copyOf(0x12))
    }

    /** Midnight comes, and the number of a pass goes round at 256. */
    @Test fun theClockGoesPastMidnight() {
        val scene = scene()
        scene.world.clock = -1000
        repeat(300) { scene.pass(Input(), 2) }
        assertEquals(1168801, scene.world.day)
        assertEquals(-1000 + 300 * 1988, scene.world.clock)
    }
}
