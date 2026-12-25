package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.rules.Port
import dev.pelotasplus.frontier.rules.State

/** What the player buys and sells (el2m12:4832), and the money for everything else. It has no sign, in tenths of a credit. */
class Trade(private val state: State) {
    /** No, and nothing is taken, when there is less money than that. */
    fun pay(cost: Int): Boolean {
        val money = state.career.money
        if (cost.toUInt() > money.toUInt()) return false
        state.career.money = money - cost
        return true
    }

    fun earn(sum: Int) { state.career.money += sum }

    /** Tonnes one by one until something is missing; the text that says so, or that all went well. */
    fun trade(port: Port, good: Int, isSale: Boolean, many: Int = 1): Int {
        val price = port.price(good)
        val hold = state.hold
        repeat(many) {
            if (isSale) {
                if (hold.goods[good] == 0) return NOT_HELD
                if (price < 0 && -price > money) return NO_CHARGE
            } else {
                if (hold.used.toShort() >= hold.room.toShort()) return FULL
                if (port.stock(good) == 0) return NONE_IN_STOCK
                if (price > money) return TOO_DEAR
            }
            val way = if (isSale) 1 else -1
            earn(way * price)
            port.trades(good, price, port.stock(good) + way)
            hold.add(good, -way)
            hold.used -= way
        }
        return if (isSale) SELLING else BUYING
    }

    private val money get() = state.career.money.toUInt().toLong()

    companion object {
        const val TOO_DEAR = 0x98CA
        const val NO_CHARGE = 0x98CB
        const val FULL = 0x98CC
        const val NONE_IN_STOCK = 0x98CD
        const val NOT_HELD = 0x98CE
        const val BUYING = 0x98CF
        const val SELLING = 0x98D0
    }
}
