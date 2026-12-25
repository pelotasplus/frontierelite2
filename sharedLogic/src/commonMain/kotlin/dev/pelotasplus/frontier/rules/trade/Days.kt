package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.texts.Values

/** Fees, fines and prison (el2m12, el2m16): what a port and its law want of us from day to day. */
class Days(private val state: State) {
    private val law = state.law

    /** DS:4b3d and 4b41: who is seen on the page of the prison. */
    private var face by state.data.i32(0x4B3D)
    private var faceKind by state.data.u16(0x4B41)

    private fun rate(rates: IntArray): Int = LEVELS.indexOfFirst { state.here.people < it }.let { rates[if (it < 0) rates.size - 1 else it] }

    /** Whether there was money for it. */
    private fun isPaid(fee: Int): Boolean {
        val money = state.career.money
        if (money.toUInt() < fee.toUInt()) return false
        state.career.money = money - fee
        return true
    }

    private fun letter(text: Int, fee: Int) = state.say(text, values = Values(c = fee), sender = state.world.station?.name)

    /** el2m12:07b5, event 5: the landing fee, or a fine as large. */
    fun docked() {
        val fee = rate(LANDING)
        if (isPaid(fee)) return letter(LANDING_PAID, fee)
        (law.fine + fee).let { if (it >= 0) law.fine = it }
        letter(LANDING_FINED, fee)
    }

    /** el2m12:082b, event 0fh: a night in a berth. Yes is prison, for an old fine. */
    fun newDay(): Boolean {
        if (state.world.state != Doing.BERTHED && state.world.state != Doing.IN_BERTH) return false
        if (law.fine != 0) return prison()
        val fee = rate(BERTH)
        if (isPaid(fee)) letter(BERTH_PAID, fee)
        else {
            law.fine += fee
            letter(BERTH_FINED, fee)
        }
        return false
    }

    /** el2m16:04c0, before a jump: each allegiance keeps its own fine. */
    fun fineStays() { law.fines[law.allegiance] = law.fine }

    /** el2m16:05f6, after it. */
    fun fineWaits() { law.fine = law.fines[law.allegiance] }

    /** el2m12:4596: the end of the game, one to nearly 31 years later. Always yes. */
    fun prison(): Boolean {
        state.normalSpeed()
        state.loop.hasNoPointer = true
        face = checkNotNull(state.world.station).i32(0x76).rotateLeft(10)
        faceKind = 0x3A
        state.world.day += state.dice.below(MOST_YEARS) + A_YEAR
        return true
    }

    private companion object {
        val LEVELS = intArrayOf(0xB3, 0xCC, 0xEE)
        val LANDING = intArrayOf(10, 20, 30, 40)
        val BERTH = intArrayOf(5, 10, 20, 30)
        const val LANDING_PAID = 0x993D
        const val LANDING_FINED = 0x993E
        const val BERTH_FINED = 0x993F
        const val BERTH_PAID = 0x9940
        const val MOST_YEARS = 0x2AC6
        const val A_YEAR = 0x16D
    }
}
