package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.numbers.stepOf
import dev.pelotasplus.frontier.screens.Input
import dev.pelotasplus.frontier.screens.Key
import dev.pelotasplus.frontier.screens.Next
import dev.pelotasplus.frontier.screens.StartScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** What the opening does pass by pass with the player's keys and clicks. */
class ScreensTest {
    private val opening = Opening(Original.program, Recorded.scenery)

    private fun screen() = StartScreen(Original.program, Recorded.scenery, opening)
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

    /** The last game that was saved, and the list of all of them, are 4 and 5. */
    @Test fun oneToFiveStart() {
        for ((key, how) in mapOf('1' to 0x001, '2' to 0x101, '3' to 0x201, '4' to 0x501, '5' to 0x401)) {
            assertEquals(how, assertIs<Next.Start>(screen().pass(keys(key.code), 2)).how)
        }
    }

    @Test fun aClickInABoxIsItsKey() {
        for ((y, how) in mapOf(40 to 0x001, 68 to 0x101, 84 to 0x201, 104 to 0x501, 124 to 0x401)) {
            for (x in listOf(90, 98)) assertEquals(how, assertIs<Next.Start>(screen().pass(Input(clicks = listOf(x to y)), 2)).how)
            for (x in listOf(89, 99)) {
                val screen = screen()
                assertSame(Next.Stay, screen.pass(Input(clicks = listOf(x to y)), 2))
                assertEquals(0x9C2334, screen.clock)
            }
        }
        assertSame(Next.Stay, screen().pass(Input(clicks = listOf(94 to 130)), 2))
    }

    /** A finger goes for the words, or a little beside the box. Before they are seen only the boxes count, as in the original. */
    @Test fun aClickOnTheLineIsItsKeyToo() {
        fun shown() = screen().also { it.pass(keys('x'.code), 2) }
        for ((y, how) in mapOf(44 to 0x001, 64 to 0x101, 84 to 0x201, 104 to 0x501, 124 to 0x401)) {
            for ((x, by) in listOf(84 to 0, 125 to 0, 125 to -9, 125 to 9, 260 to 5, 104 to -9)) {
                assertEquals(how, assertIs<Next.Start>(shown().pass(Input(clicks = listOf(x to y + by)), 2)).how, "$x, ${y + by}")
            }
        }
        // Elsewhere it is any key still.
        for (place in listOf(125 to 20, 40 to 84, 125 to 160)) assertEquals(0x001, assertIs<Next.Start>(shown().pass(Input(clicks = listOf(place)), 2)).how)
    }

    /** The game waits until the space bar is up, and its picture stands still. */
    @Test fun aHeldSpaceBarDoesNotStartTwice() {
        val screen = screen()
        screen.pass(keys('x'.code), 2)
        assertSame(Next.Stay, screen.pass(Input(listOf(Key.SPACE), setOf(SPACE_BAR)), 2))
        val clock = screen.clock
        repeat(20) { assertSame(Next.Stay, screen.pass(held(SPACE_BAR), 2)) }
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

    @Test fun twoStartKeysAtOnce() {
        for (second in listOf('2'.code, Key.ESCAPE)) {
            val screen = screen()
            assertEquals(1, assertIs<Next.Start>(screen.pass(keys('1'.code, second), 2)).how)
        }
        assertEquals(0x101, assertIs<Next.Start>(screen().pass(Input(listOf('2'.code), clicks = listOf(94 to 44)), 2)).how)
    }

    private companion object {
        /** Its number on the keyboard. */
        const val SPACE_BAR = 0x39
    }
}
