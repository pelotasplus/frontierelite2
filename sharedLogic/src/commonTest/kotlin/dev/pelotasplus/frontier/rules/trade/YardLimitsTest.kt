package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.Made
import dev.pelotasplus.frontier.rules.Hold
import dev.pelotasplus.frontier.rules.Port
import dev.pelotasplus.frontier.rules.PortList
import dev.pelotasplus.frontier.rules.drive
import dev.pelotasplus.frontier.rules.own.Cargo
import dev.pelotasplus.frontier.rules.tank
import kotlin.test.Test
import kotlin.test.assertEquals

/** Market, yard and hold where there is just enough, or just too little. */
class YardLimitsTest {
    private val state = Made.state().also {
        it.ourShip = it.things[5]
        it.world.ship = 5
        it.things[5].put16(0x5A, Made.MODEL)
    }
    private val trade = Trade(state)
    private val yard = Yard(state, trade, Machines(state)) { }
    private val port = Port(state.world.data, PortList.FIRST)
    private val hold = state.hold

    private fun has(room: Int, used: Int, money: Int, price: Int, stock: Int) {
        hold.room = room
        hold.used = used
        hold.goods[GOOD] = used
        state.career.money = money
        port.trades(GOOD, price, stock)
    }

    private fun now() = listOf(hold.used, hold.goods[GOOD], state.career.money, port.stock(GOOD))

    @Test fun aFullHold() {
        has(room = 3, used = 3, money = 1000, price = 10, stock = 5)
        assertEquals(Trade.FULL, trade.trade(port, GOOD, isSale = false))
        assertEquals(listOf(3, 3, 1000, 5), now())
        hold.room = 4
        assertEquals(Trade.BUYING, trade.trade(port, GOOD, isSale = false))
        assertEquals(listOf(4, 4, 990, 4), now())
    }

    @Test fun justEnoughMoney() {
        has(room = 9, used = 0, money = 9, price = 10, stock = 5)
        assertEquals(Trade.TOO_DEAR, trade.trade(port, GOOD, isSale = false))
        state.career.money = 10
        assertEquals(Trade.BUYING, trade.trade(port, GOOD, isSale = false))
        assertEquals(listOf(1, 1, 0, 4), now())
        assertEquals(false, trade.pay(1))
        assertEquals(true, trade.pay(0))
    }

    /** Money has no sign: with more than 2,147,483,647 tenths everything can be paid. */
    @Test fun moreMoneyThanASignedNumberHolds() {
        has(room = 9, used = 0, money = Int.MIN_VALUE, price = 10, stock = 5)
        assertEquals(Trade.BUYING, trade.trade(port, GOOD, isSale = false))
        assertEquals(Int.MAX_VALUE - 9, state.career.money)
        assertEquals(true, trade.pay(Int.MAX_VALUE - 9))
        assertEquals(0, state.career.money)
    }

    @Test fun theLastTonne() {
        has(room = 9, used = 1, money = 0, price = 10, stock = 1)
        assertEquals(Trade.NOT_HELD, trade.trade(port, GOOD, isSale = true, many = 3))
        assertEquals(listOf(0, 0, 10, 2), now())
        state.career.money = 100
        assertEquals(Trade.NONE_IN_STOCK, trade.trade(port, GOOD, isSale = false, many = 3))
        assertEquals(listOf(2, 2, 80, 0), now())
    }

    /** Rubbish costs who sells it. */
    @Test fun aPriceBelowNought() {
        has(room = 9, used = 2, money = 10, price = -10, stock = 0)
        assertEquals(Trade.SELLING, trade.trade(port, GOOD, isSale = true))
        assertEquals(Trade.NO_CHARGE, trade.trade(port, GOOD, isSale = true))
        assertEquals(listOf(1, 1, 0, 1), now())
    }

    @Test fun nothingIsThrownOutThatIsNotThere() {
        state.world.state = 0
        hold.used = 0
        assertEquals(null, Cargo(state).refuel())
        assertEquals(0, hold.goods[Hold.HYDROGEN])
        assertEquals(null, Cargo(state).jettison(GOOD))
        assertEquals(0, hold.goods[GOOD])
    }

    @Test fun aTankIsFilledFromTheLastTonneWithoutADrive() {
        state.things[5].drive = 0
        state.things[5].tank = 0
        hold.used = 1
        hold.goods[Hold.HYDROGEN] = 1
        Cargo(state).refuel()
        assertEquals(listOf(0, 0, 0), listOf(hold.used, hold.goods[Hold.HYDROGEN], state.things[5].tank))
    }

    /** The original looks for them for ever. */
    @Test fun machinesAboardThatAreNotInTheList() {
        val machines = Machines(state)
        state.notes.machinesAboard = 2
        machines.noneLeft()
        machines.buy()
        machines.noneLeft()
        assertEquals(false, machines.sell())
    }

    @Test fun aSmallerShipLosesTheCargo() {
        has(room = 40, used = 40, money = 0, price = 10, stock = 5)
        state.world.station = state.things[9]
        yard.exchange(port, Made.MODEL, 7)
        assertEquals(0, hold.used)
        assertEquals(0, hold.goods[GOOD])
        assertEquals(true, hold.room >= 0)
    }

    private companion object {
        const val GOOD = 3
    }
}
