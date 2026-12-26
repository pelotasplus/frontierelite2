package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.rules.State

/** One row of a page, or of the radio: its text, four values for it, who it is about, and which line of a list it came from. */
class Row(val text: Int, val line: Int, val a: Int, val b: Int, val c: Int, val d: Int, val who: Int)

/** DS:46cf: the rows, 18h bytes each. Where the original leaves old bytes there is 0 here. */
class Rows(private val state: State) {
    val count get() = state.desk.many

    /** el2m12:0bfe. */
    fun clear() {
        text(0, 0)
        state.desk.many = 0
        state.desk.first = 0
    }

    /** el2m12:0d2e: one behind the others; more than 45 are dropped. */
    fun add(text: Int, a: Int = 0, b: Int = 0, c: Int = 0, d: Int = 0, who: Int = 0, line: Int = 0) {
        val n = (0..<MOST).firstOrNull { longs[LONGS * it] == 0 } ?: return
        text(n, text and 0xFFFF or (line shl 16))
        for ((k, value) in intArrayOf(a, b, c, d, who).withIndex()) longs[LONGS * n + 1 + k] = value
        text(n + 1, 0)
        state.desk.many++
    }

    operator fun get(n: Int) = Row(
        longs[LONGS * n] and 0xFFFF, longs[LONGS * n] ushr 16, longs[LONGS * n + A], longs[LONGS * n + B], longs[LONGS * n + C], longs[LONGS * n + 4], longs[LONGS * n + 5],
    )

    /** The row in this place; null behind the last. */
    fun at(n: Int): Row? = if (n in 0..<MOST && longs[LONGS * n] != 0) this[n] else null

    val all: List<Row> get() = (0..<MOST).takeWhile { longs[LONGS * it] != 0 }.map { this[it] }

    /** Where in the data segment a row begins. */
    internal fun place(n: Int) = FIRST + 4 * LONGS * n

    /** The number at place [k] of a row goes up. */
    internal fun more(n: Int, k: Int, by: Int) { longs[LONGS * n + k] += by }

    private fun text(n: Int, value: Int) { longs[LONGS * n] = value }

    /** The row behind the last has only a place for its text: there the time of the message begins. */
    private val longs = Fields(state.world.data).longs(FIRST, LONGS * MOST + 1)

    companion object {
        const val MOST = 45
        private const val FIRST = 0x46CF
        private const val LONGS = 6
        internal const val A = 1
        internal const val B = 2
        internal const val C = 3
    }
}
