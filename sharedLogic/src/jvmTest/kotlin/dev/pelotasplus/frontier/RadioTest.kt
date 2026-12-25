package dev.pelotasplus.frontier

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Talks by radio, as the game's own code had them. */
class RadioTest {
    private val performer = Performer()
    private val state = performer.state
    private val radio = performer.rules.radio

    private fun check(name: String, count: Int, threats: Int) {
        val set = Reference.calls(name, "step4")
        assertEquals(count, set.cases.size)
        val wrong = performer.wrong(set)
        assertTrue(wrong.isEmpty(), "${wrong.size} of $count\n" + wrong.take(8).joinToString("\n"))
        assertEquals(threats, performer.heldBack.size, "${performer.wanted}")
        assertEquals(0, performer.noted)
    }

    @Test fun everyWalkByRadio() = check("desk-radio", 716, 9)

    @Test fun everyWalkOnALimit() = check("counters-radio", 576, 0)

    private fun opened() {
        Reference.calls("counters-radio", "step4").let { set -> state.load(set.before(set.cases.first { "radio_passes" in it.args.toString() })) }
        state.cockpit.scene = 0xFF
        radio.open()
        assertTrue(radio.isOpen)
    }

    /** 54f42h units of the picture's time, whatever the pace; the pass in which they are below 0. */
    @Test fun closesByItself() {
        opened()
        state.time.plainStep = 0x7C4
        repeat(0x54F42 / 0x7C4) { radio.pass(0) }
        assertTrue(radio.isOpen)
        radio.pass(0)
        assertFalse(radio.isOpen)
    }

    @Test fun theKeyFiveStartsTheTimeAgain() {
        opened()
        state.time.plainStep = 0x54F42
        radio.pass(0)
        assertTrue(radio.pass('5'.code))
        radio.pass(0)
        assertTrue(radio.isOpen)
        assertFalse(radio.pass(0))
        assertFalse(radio.isOpen)
    }

    /** With another screen over the view it is closed at once. */
    @Test fun closesWithTheView() {
        opened()
        state.cockpit.scene = 0x7F
        radio.pass('1'.code)
        assertFalse(radio.isOpen)
    }
}
