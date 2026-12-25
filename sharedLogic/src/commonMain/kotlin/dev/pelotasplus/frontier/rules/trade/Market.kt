package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import kotlin.math.abs

/** What the starports of a system trade in: prices, stock and ships for sale (el2m07). */
class Market(private val state: State, private val ports: Ports, private val boards: Boards, private val offers: Offers) {
    private val tables = state.program["el2m07"]
    private val dice = state.dice
    private val here = state.here

    /** DS:2249: the seed of the port that was made last. */
    private var lastSeed by state.data.i32(0x2249)

    /** A share of a value: the high word of twice the product. */
    private fun part(value: Int, table: Int, step: Int) = s16(value * tables.s16(table + 2 * step) shr 15)

    /** el2m07:0855: tenths of a credit for a tonne; below nought it costs who sells. */
    fun price(good: Int): Int {
        val code = ports.code(good)
        val apart = part(part(tables.s16(GOODS + 8 * good + 2), 0x261, here.people), 0x251, code and STEPS)
        var value = s16(tables.s16(GOODS + 8 * good) + if (code and MADE != 0) -apart else apart)
        if (code and Ports.ILLEGAL != 0) value = s16(2 * value)
        value = 2 * part(value, 0x275, here.hardship)
        if (value != s16(value)) value = 0x7FFF
        value = value * ((dice.raw() and 0x3FF) + 0x3E00) shr 14
        return if (value == s16(value)) value else 0x7FFF
    }

    /** el2m07:08c0: tonnes on sale. */
    fun stock(good: Int): Int {
        val code = ports.code(good)
        val apart = part(tables.s16(GOODS + 8 * good + 6), 0x251, code and STEPS)
        var value = part(s16(tables.s16(GOODS + 8 * good + 4) + if (code and MADE != 0) apart else -apart), 0x285, here.people)
        if (code and Ports.ILLEGAL != 0) value = (value and 0xFFFF) shr 3
        value = part(value, 0x299, here.hardship)
        val share = (dice.raw() and 0x3FFF) + 0x4000
        return maxOf(s16(value + (abs(value) * share shr 15)), 0)
    }

    /** el2m07:101a: half of the tries bring a ship. */
    private fun offerShip(port: Port, kind: Int) {
        val many = port.shipsForSale
        if (dice.raw() and 8 != 0 || many >= MOST_SHIPS) return
        val model = ports.chosen(kind)
        port.put16(SHIPS + 4 * many, model)
        port.put16(SHIPS + 4 * many + 2, ports.chance)
        port.shipsForSale = many + 1
    }

    /** Event 2, el2m07:155c. */
    fun arrive() {
        ports.list()
        ports.government()
        for (port in state.ports.all) {
            for (good in 0..<MANY) {
                val price = price(good)
                port.trades(good, price, stock(good))
            }
            boards.fill(port)
            val station = state.things[port.slot]
            lastSeed = station.i32(0x76).rotateLeft(16)
            if (station.traits and Trait.ON_THE_GROUND == 0) port.marks = port.marks or Port.IN_SPACE
            port.shipsForSale = 0
            repeat((state.ports.count - 1 shr 1) + 1) { offerShip(port, OF_PORT) }
            repeat(2 * here.pirates + 1) { offerShip(port, 0) }
            repeat(2 * here.trade + 1) { offerShip(port, Ports.TRADER) }
        }
        offers.arrive()
    }

    /** Event 0fh, el2m07:0e1a; in hyperspace nothing happens. Yesterday counts three times as much as what an arrival today would find. */
    fun newDay() {
        if (state.world.state == Doing.JUMPING) return
        offers.newDay()
        for (port in state.ports.all) {
            for (good in 0..<MANY) {
                val price = 3 * port.price(good) + price(good) shr 2
                port.trades(good, price, 3 * port.stock(good) + stock(good) shr 2)
            }
            boards.newDay(port)
            val many = s16(port.shipsForSale)
            val gone = dice.below(MOST_SHIPS)
            if (gone < many) {
                for (n in gone..<many) for (at in 0..2 step 2) port.put16(SHIPS + 4 * n + at, port.u16(SHIPS + 4 * (n + 1) + at))
                port.shipsForSale = many - 1
            }
            if (dice.below(9) < here.pirates) offerShip(port, 0)
            if (dice.below(9) < here.trade) offerShip(port, Ports.TRADER)
            if (dice.below(0x1B) < state.ports.count) offerShip(port, OF_PORT)
        }
    }

    internal companion object {
        private const val GOODS = 0x2A9
        const val MANY = 31
        private const val STEPS = 7
        private const val MADE = 8
        private const val SHIPS = 0x1A0
        private const val MOST_SHIPS = 0x0E
        private const val OF_PORT = 9
    }
}
