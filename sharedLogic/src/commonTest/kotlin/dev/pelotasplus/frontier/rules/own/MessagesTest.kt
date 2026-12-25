package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.texts.Values
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessagesTest {
    private val state = Made.state().also {
        it.law.trust = 0x7FFFFFFF
        it.time.plainStep = 0x1000
    }
    private val middle = Middle(state)
    private val messages = Messages(state, middle)

    /** Passes until another one is shown, or none. */
    private fun lasts(): Int {
        val now = messages.shown
        var passes = 0
        while (messages.shown == now) {
            messages.pass()
            passes++
        }
        return passes
    }

    /** One is shown and four wait, the sixth is dropped; with others behind it a message goes twice as fast. */
    @Test
    fun fiveMessagesAtOnce() {
        for (n in 1..6) state.say(n, values = Values(c = 10 * n), sender = byteArrayOf(n.toByte()))
        messages.put()
        for (n in 1..5) {
            assertEquals(n, messages.shown)
            assertEquals(10 * n, messages.message?.values?.c)
            assertContentEquals(byteArrayOf(n.toByte()), messages.message?.sender)
            // 2f54dh units of time, until they are below 0.
            assertEquals(if (n < 5) 24 else 48, lasts(), "message $n")
        }
        assertNull(messages.shown)
        assertEquals(true, state.panel.isScannerOn)
    }

    @Test
    fun nobodyHearsWhatIsSaidAfterTheEnd() {
        state.world.state = Doing.GONE
        state.say(1)
        messages.put()
        assertNull(messages.shown)
    }

    @Test
    fun theWeaponsHideAMessageAndItComesBack() {
        state.panel.openMap = 0
        state.say(7)
        messages.put()
        middle.weapons()
        assertNull(messages.shown)
        middle.scanner()
        assertEquals(7, messages.shown)
        assertEquals(false, state.panel.isScannerOn)
    }
}
