package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.desk.Counter
import dev.pelotasplus.frontier.rules.desk.Radio
import dev.pelotasplus.frontier.rules.trade.Market
import dev.pelotasplus.frontier.texts.Cargo
import dev.pelotasplus.frontier.texts.Values

/** el2m12:116a: whom we can call, four at a time, over the view. Only the keys 1 to 5 choose, and in the app a finger. */
class RadioLines(private val state: State, private val write: Writer, private val radio: Radio, private val codes: () -> ByteArray) {
    fun draw(on: Framebuffer) {
        if (!radio.isOpen || radio.hasChosen) return
        val rows = radio.rows
        val first = state.desk.first
        var y = TOP
        for (n in first..<first + Radio.ROWS) {
            val row = rows.at(n) ?: return
            val name = (row.who and 0xFFFF.inv()) or (row.who + Counter.NAME and 0xFFFF)
            write.text(row.text, Values(row.a, row.b, row.c, state.argument(name), cargo = if (row.text == Radio.LISTING) market(name and 0xFFFF) else null), LEFT, y, on)
            y += STEP
        }
        if (rows.at(first + Radio.ROWS) != null) write.text(MORE, Values(), LEFT, y, on)
    }

    /** Where its rows stand, for fingers alone: each with the key that chooses it. The list of prices is no question. */
    fun places(): List<Area> {
        if (!radio.isOpen) return emptyList()
        val rows = radio.rows
        val first = state.desk.first
        val seen = (0..<Radio.ROWS).takeWhile { rows.at(first + it) != null }.filter { rows.at(first + it)?.text != Radio.LISTING }
        val all = if (rows.at(first + Radio.ROWS) != null) seen + Radio.ROWS else seen
        return all.map { n -> (TOP + STEP * n).let { Area(LEFT - BESIDE, it - BESIDE, RIGHT, it + STEP - BESIDE - 1, '1'.code + n) } }
    }

    /** el2m07:0701: the prices of a port, which stand behind the amounts, from this place in the memory on. */
    private fun market(at: Int): Cargo {
        val data = state.world.data
        fun word(place: Int) = s16((data[place].toInt() and 0xFF) or (data[place + 1].toInt() shl 8))
        return Cargo(IntArray(Market.MANY) { word(at + 4 * it + 2) }, codes())
    }

    private companion object {
        const val LEFT = 0x1E
        const val TOP = 0x14
        const val STEP = 0x1E
        const val BESIDE = 6
        const val RIGHT = 0x12C
        const val MORE = 0x98BA
    }
}
