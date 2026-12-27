package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.game.Lasting
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.files.SaveFolder
import dev.pelotasplus.frontier.screens.Hands
import dev.pelotasplus.frontier.screens.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What each screen of the game asks of hands without a keyboard. */
class HandsTest {
    private val Player.hands get() = screen.hands

    @Test fun ofTheViews() {
        val player = Player(0x201)
        assertEquals(Hands.FLIGHT, player.hands)
        player.launch().until("the flight") { player.doing == Doing.BY_HAND }
        assertEquals(Hands.FLIGHT, player.hands)
        assertEquals(Hands.FLIGHT, player.press(Key.F1).go().hands)
        assertEquals(Look.REAR, player.state.world.look)
        assertEquals(Hands.OUTSIDE, player.press(Key.F1).go().hands)
        for (turret in listOf(Look.LEFT, Look.RIGHT)) {
            player.state.world.look = turret
            assertEquals(Hands.FLIGHT, player.hands)
        }
        player.state.world.look = Look.AHEAD
        player.state.world.state = Doing.JUMPING
        assertEquals(Hands.FLIGHT, player.hands)
        // The time stands: all is as before.
        player.state.world.state = Doing.BY_HAND
        assertEquals(Hands.FLIGHT, player.press(Key.ESCAPE).hands)
    }

    @Test fun ofTheMaps() {
        val player = Player()
        assertEquals(Hands.STARS, player.press(Key.F2).go().hands)
        assertEquals(Hands.PAGE, player.press(0xF6).go().hands)
        assertEquals(Hands.STARS, player.press(0xF6).go().hands)
        assertEquals(Hands.GALAXY, player.press(0xFA).go().hands)
        assertEquals(Hands.ORBITS, player.press(Key.F1, Key.F2, Key.F2).go().hands)
    }

    @Test fun ofThePages() {
        val player = Player()
        for (row in "1234") {
            player.press(Key.F1, Key.F4)
            if (row != '1') player.press(row.code)
            assertEquals(Hands.PAGE, player.go().hands, "$row")
        }
        repeat(7) { assertEquals(Hands.PAGE, player.press(Key.F3).go().hands) }
        for (key in listOf(Key.ESCAPE, Key.ESCAPE, 0xF7, 0xF8, 0xF9)) player.press(key).go().also { if (it.state.files.mode != 0) assertEquals(Hands.PAGE, it.hands) }
        assertEquals(Hands.LETTERS, Player().asked().go().hands)
    }

    @Test fun ofTheFiles() {
        val player = Player(lasting = Lasting(SaveFolder(mapOf("BAD._01" to ByteArray(5000)))))
        player.press(Key.ESCAPE, Key.ESCAPE, 0xF8, 0xE0)
        assertEquals(Hands.WRITING, player.hands)
        assertEquals(Hands.PAGE, player.press(0x0D).hands)
        assertFalse(player.screen.isAsked)
        player.press(0xF9)
        val row = player.screen.game.rules.filing.rows.indexOfFirst { it.name == "BAD._01" }
        player.press(0x80 + row)
        assertEquals(Hands.ASKED, player.hands)
        assertTrue(player.screen.isAsked)
        assertEquals(Hands.PAGE, player.press('n'.code).hands)
        // A message only waits for a tap.
        player.press(0xF7, 0x80 + row)
        assertTrue(player.screen.isAnyTap)
        assertEquals(Hands.PAGE, player.hands)
        assertFalse(player.screen.isAsked)
    }

    @Test fun ofTheEnd() {
        val player = Player(0x201)
        player.press(Key.F2).crash()
        player.go(2)
        assertEquals(Doing.GONE, player.doing)
        assertEquals(Hands.NONE, player.hands)
        player.until("the stone") { player.screen.isAnyTap }
        assertEquals(Hands.NONE, player.hands)
        val prisoner = Player()
        prisoner.state.law.fine = 5000
        assertEquals(Hands.NONE, prisoner.press(Key.F4, '1'.code).hands)
    }
}
