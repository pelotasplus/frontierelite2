package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.rules.*

/** The messages below the picture (el2m12): one is shown, four can wait. */
class Messages(private val state: State, private val middle: Middle) {
    private val panel = state.panel

    /** DS:4b0b: what is left of its time. */
    internal var left by state.data.i32(0x4B0B)
    /** DS:4b75: 28 for each that waits, and DS:4b77: their texts, each at the start of its 28 bytes. */
    private var waiting by state.data.u16(0x4B75)
    private val queue = state.data.words(0x4B77, 5 * ONE / 2)
    /** With their values: the first is shown. */
    private val kept = ArrayDeque<Said>()

    /** The number of the text that is shown: a message, or a line below a page. */
    val shown: Int? get() = panel.messageText.takeIf { (panel.hasMessage || panel.owner == Middle.MESSAGES) && !panel.isMessageHidden && it != 0 }

    /** The same with its values and who says it. */
    val message: Said? get() = shown?.let { number -> kept.firstOrNull()?.takeIf { it.text == number } ?: Said(number, false) }

    private fun show(what: Int) {
        left = LASTS
        panel.messageText = what
        middle.message()
    }

    /** el2m12:0dec, and 0fc5 for a line below the page, which does not wait: what was said since the last time. */
    fun put() {
        while (true) {
            val said = state.said.removeFirstOrNull() ?: return
            if (!said.isHeard) continue
            if (said.isBelow) {
                if (kept.isEmpty()) kept.addLast(said) else kept[0] = said
                show(said.text)
            } else if (!panel.hasMessage) {
                panel.hasMessage = true
                kept.clear()
                kept.addLast(said)
                show(said.text)
            } else if (waiting < ONE * MOST) {
                queue[waiting / 2] = said.text
                waiting += ONE
                kept.addLast(said)
            }
        }
    }

    /** el2m12:11fd: each pass. It goes twice as fast when others wait. Yes: who has lost all trust is to be taken away now. */
    fun pass(): Boolean {
        put()
        if (!panel.hasMessage) return false
        if (state.law.isTrustLost) {
            isDistrusted = true
            state.law.fine++
        }
        left -= state.time.plainStep shl if (waiting != 0) 1 else 0
        if (left >= 0) return false
        if (waiting != 0) {
            kept.removeFirstOrNull()
            show(queue[0] and 0xFFFF)
            for (n in 0..<ONE / 2 * MOST) queue[n] = queue[n + ONE / 2]
            waiting -= ONE
            return false
        }
        kept.clear()
        panel.messageText = 0
        panel.hasMessage = false
        return ended()
    }

    private var isDistrusted = false

    /** el2m12:13c8: after the last message, and when the desk closes. Yes: who has lost all trust is to be taken away; by then the messages have made a fine. */
    fun ended(): Boolean {
        if (state.world.state == Doing.GONE || panel.isMessageHidden) return false
        if (isDistrusted) state.law.isBelieved = false else middle.ask(false, Middle.MESSAGES)
        return isDistrusted
    }

    /** Whether the list of what waits can be so long as it says. */
    internal val isWhole get() = waiting % ONE == 0 && waiting <= ONE * MOST

    private companion object {
        const val LASTS = 0x2F54D
        const val ONE = 0x1C
        const val MOST = 4
    }
}
