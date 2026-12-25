package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.rules.trade.Trade

/** The sergeant in the port, for fines and bribes (el2m12:4624 to 47e7). */
internal class PoliceDesk(private val counter: Counter, private val trade: Trade) {
    private val state = counter.state
    private val law = state.law

    val talks: Map<Int, Talk> = mapOf(
        YardTalk.POLICE to Talk { _, _, _ -> if (law.fine != 0) sergeant(PAY..NOTHING, YOU_OWE, 0) else sergeant(NOTHING..NOTHING, WHAT_IS_IT, 0) },
        PAY to Talk { row, _, _ -> pay(row) },
        PAY + 1 to Talk { row, _, _ -> later(row) },
        PAY + 2 to Talk { row, _, _ -> deny(row) },
        PAY + 3 to Talk { row, _, _ -> counter.answer(row, NO_EXCUSE) },
    ) + BRIBES.keys.associateWith { Talk { row, _, _ -> bribe(row) } }

    /** el2m12:465d. A fine has a sign here: one that would be too large stays as it was. */
    private fun sergeant(offered: IntRange, words: Int, more: Int) {
        val fine = law.fine + more
        counter.show(counter.seed(12), POLICEMAN, wait = SHORT_WAIT)
        if (fine >= 0) law.fine = fine
        val station = counter.pointer(counter.here, Counter.NAME)
        counter.tell(words, c = fine, d = station)
        counter.rows.clear()
        for (text in offered) counter.rows.add(text, c = fine, who = station)
        counter.words.page = Desk.ANSWERS
    }

    /** el2m12:4624: the dealer was a policeman; 500 credits. */
    fun caught() {
        counter.words.title = Trading.TALK_TITLE
        state.offences(FORBIDDEN_TRADE, counter.here)
        sergeant(PAY..<NOTHING, YOU_OWE, 5000)
    }

    /** el2m12:46d9. */
    private fun pay(row: Row) {
        if (!trade.pay(law.fine)) return later(row)
        law.fine = 0
        counter.answer(row, PAID)
        counter.hangUp()
    }

    /** el2m12:46fa. */
    private fun later(row: Row) {
        counter.answer(row, SOON, c = law.fine)
        counter.hangUp()
    }

    /** el2m12:470e: 250 credits more. ORIGINAL BUG: he says the old sum. */
    private fun deny(row: Row) {
        val fine = law.fine + 2500
        if (fine < 0) return
        law.fine = fine
        counter.answer(row, NO_LIES)
    }

    /**
     * el2m12:4731 to 47e4: one chance in 20, 6 and 2. ORIGINAL BUG: the dice start from the place of the station's name in memory, so
     * the same station always gives the same answer.
     */
    private fun bribe(row: Row) {
        val (many, sum) = BRIBES.getValue(row.text)
        if (Dice(row.who, row.who.rotateLeft(16)).below(many) == 0) {
            if (!trade.pay(sum)) return counter.tell(YardTalk.NO_CASH, c = sum)
            law.fine = 0
            counter.answer(row, TAKEN, c = sum)
            return counter.hangUp()
        }
        val fine = law.fine + 20_000
        if (fine < 0) return
        law.fine = fine
        counter.answer(row, REFUSED, c = fine)
        state.offences(BRIBERY, counter.here)
    }

    private companion object {
        const val POLICEMAN = 0x3A
        const val SHORT_WAIT = 0x4000
        const val PAY = 0x984A
        const val NOTHING = 0x9851
        const val FORBIDDEN_TRADE = 5
        const val BRIBERY = 6
        /** One chance in so many, and how much is offered. */
        val BRIBES = mapOf(0x984E to (20 to 100), 0x984F to (6 to 500), 0x9850 to (2 to 2500))
        const val YOU_OWE = 0x9932
        const val PAID = 0x9933
        const val SOON = 0x9934
        const val NO_LIES = 0x9935
        const val NO_EXCUSE = 0x9936
        const val REFUSED = 0x9937
        const val TAKEN = 0x9938
        const val WHAT_IS_IT = 0x993C
    }
}
