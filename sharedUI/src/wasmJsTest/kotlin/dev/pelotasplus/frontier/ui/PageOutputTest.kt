@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.frontier.ui

import dev.pelotasplus.frontier.audio.Card
import dev.pelotasplus.frontier.audio.Played
import kotlin.test.*

/** The page's output with a context that goes wrong after it was made. */
class PageOutputTest {
    private val ticks = Played(Card.ADLIB, IntArray(0), IntArray(20))

    @Test fun aContextThatFails() {
        var opened = 0
        val out = PageOutput { opened++; failing(1) }
        out.post(ticks)
        assertTrue(out.isOpen)
        out.render()
        assertFalse(out.isOpen, "The second piece of sound throws.")
        repeat(3) { out.render() }
        repeat(100) { out.post(ticks) }
        assertEquals(0, out.waiting)
        out.isResting = true
        out.isResting = false
        assertEquals(1, opened)
        // The button for the sound tries it again.
        out.tryAgain()
        assertEquals(2, opened)
        assertTrue(out.isOpen)
        out.tryAgain()
        assertEquals(2, opened, "It is open.")
    }

    @Test fun aContextThatDoesNotRest() {
        val out = PageOutput { failing(1000) }
        out.isResting = true
        assertFalse(out.isOpen)
        out.isResting = false
        out.render()
    }

    @Test fun noneAtAll() {
        var isThere = false
        val out = PageOutput { if (isThere) failing(1000) else null }
        out.post(ticks)
        out.render()
        assertEquals(0, out.waiting)
        isThere = true
        out.tryAgain()
        assertTrue(out.isOpen)
        out.render()
        assertTrue(out.isOpen)
    }
}

/** It gives so many pieces, then none; and it does not stand still when it is told to. */
private fun failing(pieces: Int): AudioContext = js("""({
    sampleRate: 48000, currentTime: 0, state: 'running', destination: {}, given: 0,
    createBuffer(channels, length) { if (this.given++ >= pieces) throw new Error('gone'); return { getChannelData: () => new Float32Array(length) } },
    createBufferSource() { return { connect() {}, start() {} } },
    resume() {}, suspend() { throw new Error('gone') }
})""")
