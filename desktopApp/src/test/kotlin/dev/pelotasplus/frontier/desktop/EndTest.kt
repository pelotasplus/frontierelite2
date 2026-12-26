package dev.pelotasplus.frontier.desktop

import dev.pelotasplus.frontier.audio.Played
import dev.pelotasplus.frontier.ui.SoundOutput
import kotlin.test.Test
import kotlin.test.assertEquals

class EndTest {
    /** By the window, Cmd-Q or a signal: all of them run the hooks. */
    @Test fun theDeviceIsGivenBack() {
        var closed = 0
        val sound = object : SoundOutput {
            override var isResting = false
            override fun post(played: Played) = Unit
            override fun close() { closed++ }
        }
        val hooks = ArrayList<Thread>()
        closesAtTheEnd(sound, hooks::add)
        assertEquals(0, closed)
        hooks.single().run()
        assertEquals(1, closed)
    }
}
