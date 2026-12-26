package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.Made
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rows of a page where there are too many, or not enough. */
class RowsTest {
    private val state = Made.state()
    private val rows = Rows(state)

    @Test fun theFortySixthRowIsDropped() {
        rows.clear()
        repeat(46) { rows.add(0x9831, a = it) }
        assertEquals(45, rows.count)
        assertEquals(List(45) { it }, rows.all.map { it.a })
        rows.clear()
        assertEquals(emptyList(), rows.all)
    }

    @Test fun aRowThatIsNotThere() {
        val chosen = ArrayList<Int>()
        val desk = Desk(Counter(state), mapOf(0x9831 to Talk { _, _, n -> chosen += n }), { false }, { })
        rows.clear()
        repeat(3) { rows.add(0x9831) }
        state.desk.page = Desk.MARKET
        for (key in listOf(0x83, 0x8F, 0x9F, '4'.code)) desk.key(key)
        assertEquals(emptyList(), chosen)
        for (key in listOf(0x82, 0x92, '1'.code)) desk.key(key)
        assertEquals(listOf(2, 2, 0), chosen)
        // The page has just closed, or a click comes after its rows went.
        rows.clear()
        for (key in listOf(0x80, '1'.code)) desk.key(key)
        desk.choose(44, Desk.FIRST_WORD, 0)
        desk.choose(45, Desk.FIRST_WORD, 0)
        desk.choose(-1, Desk.FIRST_WORD, 0)
        assertEquals(3, chosen.size)
    }

    @Test fun theSecondWordAndTheButtonThatIsHeld() {
        val chosen = ArrayList<Boolean>()
        val desk = Desk(Counter(state), mapOf(0x9831 to Talk { _, isSecond, _ -> chosen += isSecond }), { false }, { })
        rows.clear()
        repeat(17) { rows.add(0x9831) }
        state.desk.page = Desk.MARKET
        desk.key(0x80)
        desk.key(0x90)
        desk.key('1'.code)
        desk.key('1'.code, 0xFFFF)
        assertEquals(listOf(false, true, false, true), chosen)
    }
}
