package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.rules.trade.Boards
import dev.pelotasplus.frontier.rules.trade.Trade

/**
 * The bulletin board (el2m12:26c0), and who asks for a gift. UNTIL STEP 6: passengers, crew, missing persons, killings and the forces
 * are listed; to choose one does nothing.
 */
internal class Board(private val counter: Counter, private val trade: Trade) {
    private val state = counter.state
    private val words = counter.words
    private val rows = counter.rows

    val talks: Map<Int, Talk> = mapOf(FIRST_GIFT to Talk(::gifts), FIRST_GIFT + 1 to Talk(::gifts), A_GIFT to Talk { row, _, _ -> give(row) }) +
        (GOODBYES + Desk.BOARD).associateWith { Talk { _, _, _ -> adverts() } }

    private fun adverts() {
        rows.clear()
        words.first = words.firstAdvert
        counter.show(counter.seed(13), CLERK, BOARD_TITLE)
        val port = counter.record()
        val many = port.adverts.toShort()
        for (n in 0..<if (many.toInt() == 0) 0 else maxOf(many.toInt(), 1)) {
            val at = Boards.LIST + Boards.SIZE * n
            val text = port.u16(at)
            if (text != 0) rows.add(text, port.i32(at + 8), port.u16(at + 2), port.u16(at + 4), port.u16(at + 6), port.i32(at + 12), n)
        }
        counter.tell(if (many.toInt() != 0) THESE_ARE_PLACED else NONE_IS_PLACED)
        words.page = Desk.ADVERTS
    }

    /** el2m12:2797. */
    private fun gifts(row: Row, isSecond: Boolean, n: Int) {
        words.talk[0] = 2 * (row.text - 0x9800)
        for ((k, value) in intArrayOf(row.a, row.b, row.c, row.d, 0, row.who).withIndex()) words.talk[1 + k] = value
        rows.clear()
        counter.show(row.who, 0, Trading.TALK_TITLE)
        var sum = 1
        repeat(6) {
            rows.add(A_GIFT, row.a, row.b, sum, row.d)
            sum *= 10
        }
        rows.add(Counter.HANG_UP, row.a, row.b, MOST, row.d)
        counter.tell(PLEASE_GIVE, row.a, row.b, MOST, row.who)
        words.page = Desk.ANSWERS
    }

    /** el2m12:2893: 100 credits better the name by one, 1,000 make it the best. */
    private fun give(row: Row) {
        val sum = row.c
        if (!trade.pay(sum)) return counter.tell(YardTalk.NO_CASH)
        val career = state.career
        if (sum >= 10_000) career.reputation = BEST
        else if (sum >= 1000) {
            career.reputation++
            if (career.reputation > BEST) career.reputation = BEST
        }
        counter.answer(row, if (sum >= MOST) MANY_THANKS else THANKS, c = sum)
        words.page = Desk.ANSWERS
    }

    private companion object {
        const val CLERK = 0x1C
        const val BOARD_TITLE = 0x98BE
        const val THESE_ARE_PLACED = 0x98C6
        const val NONE_IS_PLACED = 0x98C7
        const val FIRST_GIFT = 0x982B
        const val A_GIFT = 0x986D
        const val PLEASE_GIVE = 0x99C8
        const val THANKS = 0x99C9
        const val MANY_THANKS = 0x99CA
        const val MOST = 100_000
        const val BEST = 5
        val GOODBYES = listOf(0x9836, 0x983C, 0x983D, Counter.HANG_UP)
    }
}
