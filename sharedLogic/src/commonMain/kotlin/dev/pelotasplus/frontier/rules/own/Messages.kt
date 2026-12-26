package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.draw.view.World
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** The messages below the picture (el2m12): one is shown, four can wait. */
class Messages(private val state: State, private val middle: Middle) {
    private val panel = state.panel

    /** DS:4b0b: what is left of its time. */
    internal var left by state.data.i32(0x4B0B)
    /** DS:4b75: 28 for each that waits, and DS:4b77: their texts, each at the start of its 28 bytes. */
    private var waiting by state.data.u16(0x4B75)
    private val queue = state.data.words(WAIT, 5 * ONE / 2)
    /** The same as they were said: the first is shown. */
    private val kept = ArrayDeque<Said>()
    private val memory = state.world.data

    /** A message, or a line below a page, took the middle. Neither the scanner nor the weapons came after it. */
    private val isThere get() = !panel.isMessageHidden && !panel.isScannerOn && !state.cockpit.areWeaponsShown &&
        (panel.hasMessage || panel.owner == Middle.MESSAGES || panel.owner == Middle.VIEW)

    /** The number of the text that is shown. */
    val shown: Int? get() = panel.messageText.takeIf { isThere && it != 0 }

    /** The same with its values and who says it. */
    val message: Said? get() = shown?.let { number -> kept.firstOrNull()?.takeIf { it.text == number } ?: Said(number, false) }

    private fun show(what: Int) {
        left = LASTS
        panel.messageText = what
        middle.message()
    }

    private fun show(said: Said) {
        write(said, SHOWN)
        show(said.text)
    }

    // Three values, whether somebody speaks, and two more, or who that is and one more. Only a saved game needs them there.

    private fun put(at: Int, value: Int) = repeat(4) { memory[at + it] = (value shr 8 * it).toByte() }
    private fun get(at: Int) = (3 downTo 0).fold(0) { all, n -> all shl 8 or (memory[at + n].toInt() and 0xFF) }
    private fun named(name: ByteArray?): SpaceObject? = name?.let { state.things.firstOrNull { thing -> thing.flag != 0 && thing.name.contentEquals(name) } }

    private fun number(value: Argument?): Int = when {
        value == null -> 0
        value.number != 0 -> value.number
        else -> named(value.text)?.let { World.pointerTo(it.slot) + NAME } ?: 0
    }

    private fun write(said: Said, at: Int) {
        val values = said.values
        val isSpoken = said.kind >= 0 && said.kind and 1 == 0
        val last = if (isSpoken) named(said.sender)?.let { World.pointerTo(it.slot) } ?: 0 else number(values.d)
        for ((n, value) in intArrayOf(values.a ?: 0, values.b ?: 0, values.c ?: 0, said.kind, last, number(values.e)).withIndex()) put(at + 4 * n, value)
    }

    private fun read(text: Int, at: Int): Said {
        val kind = get(at + 12).toShort().toInt()
        val isSpoken = kind >= 0 && kind and 1 == 0
        val last = get(at + 16)
        val values = Values(get(at), get(at + 4), get(at + 8), if (isSpoken) null else state.argument(last), state.argument(get(at + 20)))
        return Said(text, false, values, if (isSpoken) state.argument(last + NAME).text ?: ByteArray(0) else null, kind = kind)
    }

    /** From a saved game: what was said there. */
    fun asLoaded() {
        isDistrusted = false
        kept.clear()
        state.said.clear()
        if (!panel.hasMessage) return
        kept.addLast(read(panel.messageText, SHOWN))
        for (at in 0..<waiting step ONE) kept.addLast(read(queue[at / 2] and 0xFFFF, WAIT + at + 4))
    }

    /** el2m12:0dec, and 0fc5 for a line below the page, which does not wait: what was said since the last time. */
    fun put() {
        while (true) {
            val said = state.said.removeFirstOrNull() ?: return
            if (!said.isHeard) continue
            if (said.isBelow) {
                if (kept.isEmpty()) kept.addLast(said) else kept[0] = said
                show(said)
            } else if (!panel.hasMessage) {
                panel.hasMessage = true
                kept.clear()
                kept.addLast(said)
                show(said)
            } else if (waiting < ONE * MOST) {
                queue[waiting / 2] = said.text
                write(said, WAIT + waiting + 4)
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
            memory.copyInto(memory, SHOWN, WAIT + 4, WAIT + ONE)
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
        const val WAIT = 0x4B77
        /** DS:4b13 to 4b2a: the values of the one that is shown. */
        const val SHOWN = 0x4B13
        const val NAME = 0xF6
        const val MOST = 4
    }
}
