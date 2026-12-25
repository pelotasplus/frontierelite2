package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.rules.trade.Ports
import dev.pelotasplus.frontier.rules.trade.Trade

/** The stock market, and who deals with goods through the board (el2m12:446c, 277c, 3dc5). */
internal class Trading(private val counter: Counter, private val trade: Trade, private val ports: Ports, private val police: PoliceDesk) {
    private val state = counter.state
    private val words = counter.words
    private val rows = counter.rows

    val talks = mapOf(
        Desk.STOCK_MARKET to Talk { _, _, _ -> open(false, false, MARKET_TITLE, counter.seed(22)) },
        DEALER to Talk { row, _, _ -> open(true, row.b and 0xFF != 0, DEALER_TITLE, row.who) },
        A_GOOD to Talk(::trade),
        WANTED to Talk { row, _, _ -> buyer(row) },
        SELL to Talk { row, _, n -> sell(row, n) },
        Desk.MARKET to Talk { _, _, _ -> goods() },
    )

    private fun open(isForbidden: Boolean, isTrap: Boolean, title: Int, face: Int) {
        words.forbidden = if (isForbidden) FORBIDDEN else 0
        counter.show(face, 0, title)
        words.isTrap = isTrap
        goods()
    }

    /** el2m12:44b6. What is forbidden here only a dealer has. */
    private fun goods() {
        counter.tell(BUY_OR_SELL)
        rows.clear()
        val port = counter.record()
        for (good in 0..30) if (ports.code(good) and Ports.ILLEGAL == words.forbidden and Ports.ILLEGAL) {
            rows.add(A_GOOD, port.price(good), port.stock(good) and 0xFFFF, state.hold.goods[good] and 0xFFFF, who = GOODS + good, line = words.forbidden)
        }
        words.page = Desk.MARKET
    }

    /** el2m12:4832: one tonne, and one more for each 64 ticks that the button is down. */
    private fun trade(row: Row, isSale: Boolean, n: Int) {
        if (words.isTrap) return police.caught()
        words.isLoadNew = true
        val good = row.who - GOODS
        val many = (words.held shr 6) + 1
        val before = state.hold.goods[good]
        val said = trade.trade(counter.port, good, isSale, many)
        val change = state.hold.goods[good] - before
        rows.more(n, Rows.B, -change)
        rows.more(n, Rows.C, change)
        if (said != Trade.BUYING && said != Trade.SELLING || many == 1) counter.tell(said, a = row.who)
        words.page = Desk.MARKET
    }

    /** el2m12:3dc5: goods wanted. */
    private fun buyer(row: Row) {
        rows.clear()
        counter.show(row.who, 0, TALK_TITLE)
        val good = row.b - GOODS
        rows.add(SELL, state.hold.goods[good] and 0xFFFF, row.b, row.c, 2 * good)
        rows.add(Counter.HANG_UP)
        counter.tell(I_WANT, b = row.b, c = row.c, d = row.who)
        words.page = Desk.SERVICES
    }

    /** el2m12:3e0d. The advertisement stays, and he takes any number. */
    private fun sell(row: Row, n: Int) {
        val good = (row.d and 0xFFFF) / 2
        val hold = state.hold
        if (hold.goods[good] == 0) return counter.tell(Trade.NOT_HELD, a = row.b)
        words.isLoadNew = true
        trade.earn(row.c)
        hold.add(good, -1)
        hold.used--
        rows.more(n, Rows.A, -1)
        if (words.held == 0) counter.tell(Trade.SELLING, a = row.b)
        words.page = Desk.SERVICES
    }

    companion object {
        const val TALK_TITLE = 0x98C1
        const val A_GOOD = 0x9831
        private const val DEALER = 0x9828
        private const val WANTED = 0x9829
        private const val SELL = 0x983F
        private const val GOODS = 0x8E00
        private const val FORBIDDEN = 0x80
        private const val MARKET_TITLE = 0x98BF
        private const val DEALER_TITLE = 0x98C0
        private const val BUY_OR_SELL = 0x98C8
        private const val I_WANT = 0x9917
    }
}
