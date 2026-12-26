package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.rules.careers.Roster
import dev.pelotasplus.frontier.rules.trade.Trade

/** Who wants to fly with us, or has a parcel (el2m12:3e63 to 442e). What the talk is about: star, text and marks, pay, kind, line, who. */
internal class Passages(private val counter: Counter, private val trade: Trade, private val roster: Roster) {
    private val state = counter.state
    private val talk = counter.words.talk

    val talks: Map<Int, Talk> = mapOf(
        PASSENGERS to Talk(::begins), PASSENGERS + 1 to Talk(::begins),
        0x9832 to Talk { row, _, _ -> agreed(row) },
        HOW_MANY to Talk { row, _, _ -> counter.answer(row, 0x9909, a = (kind and 0xFF shr 2) + 1) },
        // ORIGINAL BUG, 3f54: danger is only a number, so he can give another reason than the pay has.
        0x9834 to Talk { row, _, _ -> counter.answer(row, 0x9967 + (kind shr 9 and 0x1F), talk[STAR], talk[PAY], talk[WHO] - ANOTHER) },
        0x9835 to Talk { row, _, _ -> counter.answer(row, 0x9987 + (kind shr 9 and 0x0F), talk[STAR], talk[PAY], talk[WHO] - ANOTHER) },
        0x9837 to Talk { _, _, _ -> counter.tell(I_WANT, talk[STAR], talk[WHAT], talk[PAY], talk[WHO]) },
        0x9838 to Talk { row, _, _ -> permit(row) },
        0x9839 to Talk { row, _, _ -> more(row) },
        0x983A to Talk { row, _, _ -> now(row, isAll = false) },
        0x983B to Talk { row, _, _ -> now(row, isAll = true) },
    )

    private val kind get() = talk[KIND] and 0xFFFF

    /** Puts a mark on the talk; was it there already? */
    private fun mark(bit: Int): Boolean = (talk[WHAT] and bit != 0).also { talk[WHAT] = talk[WHAT] or bit }

    private fun begins(row: Row, isSecond: Boolean, n: Int) {
        for ((k, value) in intArrayOf(row.a, row.b, row.c, row.d).withIndex()) talk[k] = value
        counter.keep(LINE, row.line)
        talk[WHO] = row.who
        counter.keep(PLACE, counter.rows.place(n))
        counter.show(row.who, 0, Trading.TALK_TITLE)
        if (-state.dice.below(9) > state.career.reputation) {
            counter.tell(NOT_WITH_YOU, b = row.b, d = row.who)
            return counter.hangUp()
        }
        counter.tell(I_WANT, row.a, row.b, row.c, row.who)
        counter.rows.clear()
        for (text in 0x9832..Counter.HANG_UP) if (text != HOW_MANY || row.d and Roster.FOR_THE_FORCES == 0) counter.rows.add(text)
        counter.words.page = Desk.ANSWERS
    }

    /** el2m12:4044. */
    private fun permit(row: Row) {
        if (talk[STAR] !in NEED_A_PERMIT) return counter.answer(row, NONE_NEEDED)
        mark(PERMIT)
        counter.answer(row, HERE_IT_IS)
    }

    /** el2m12:40d3: a tenth, once, for the best name. */
    private fun more(row: Row) {
        val pay = talk[PAY]
        if (state.career.reputation < BEST_NAME) return counter.answer(row, NO_MORE, c = pay)
        if (mark(MORE)) return counter.answer(row, ENOUGH)
        talk[PAY] = (TENTH_MORE * (pay and 0xFFFF).toUInt() shr 15).toInt()
        counter.answer(row, A_BIT_MORE, c = talk[PAY])
    }

    /**
     * el2m12:414c and 41f4: half or all of it before the flight. What he decides follows from the star and from who he is, so asking again changes
     * nothing; only a better name does.
     */
    private fun now(row: Row, isAll: Boolean) {
        if (kind shr 8 and 0x1F == Roster.CANNOT_PAY) return counter.answer(row, NOT_NOW)
        if (mark(HALF_NOW)) return counter.answer(row, ENOUGH)
        val doubt = (if (isAll) 10 else 2) - state.career.reputation
        if ((isAll || doubt > 0) && Dice(talk[STAR], talk[WHO]).below(doubt and 0xFFFF) != 0) {
            talk[WHAT] = talk[WHAT] and HALF_NOW.inv()
            return counter.answer(row, NO_TRUST)
        }
        if (isAll) mark(ALL_NOW)
        counter.answer(row, if (isAll) ALL_OF_IT else HALF_OF_IT, c = talk[PAY])
    }

    /** el2m12:42da. */
    private fun agreed(row: Row) {
        if (roster.isFull) return counter.tell(NO_ROOM_IN_LIST)
        val hold = state.hold
        if (kind and Roster.FOR_THE_FORCES == 0) {
            val guests = (kind and 0xFF shr 2) + 1
            if ((hold.freeCabins - hold.passengers - guests).toShort() < 0) return counter.tell(NO_CABINS)
            hold.passengers += guests
        }
        val star = talk[STAR]
        if (talk[WHAT] and PERMIT != 0) NEED_A_PERMIT[star]?.let { state.career.permits = state.career.permits or (1 shl it) }
        var reply = AGREED
        if (talk[WHAT] and HALF_NOW != 0) {
            val isAll = talk[WHAT] and ALL_NOW != 0
            if (!isAll) talk[PAY] = talk[PAY] ushr 1
            trade.earn(10 * (talk[PAY] and 0xFFFF))
            if (isAll) talk[PAY] = 0
            reply = if (isAll) PAID_ALL else PAID_HALF
        }
        val pay = talk[PAY]
        counter.answer(row, reply, a = star, c = pay)
        counter.gone(talk[LINE] and 0xFFFF)
        roster.take(star, state.world.day + DAYS, pay, kind, talk[WHO])
        counter.hangUp()
    }

    private companion object {
        const val STAR = 0
        const val WHAT = 1
        const val PAY = 2
        const val KIND = 3
        const val LINE = 4
        const val WHO = 5
        const val PLACE = 6

        // Marks in the top byte of the second value.
        const val PERMIT = 0x1000_0000
        const val MORE = 0x2000_0000
        const val ALL_NOW = 0x4000_0000
        const val HALF_NOW = 1 shl 31

        const val PASSENGERS = 0x9819
        const val HOW_MANY = 0x9833
        const val BEST_NAME = 5
        const val TENTH_MORE = 0x8CCCu
        const val DAYS = 0x1C
        const val ANOTHER = 0x1234
        /** Stars where one may only go with a permit, and which bit that is. */
        val NEED_A_PERMIT = mapOf(0xA92DC602.toInt() to 0x0D, 0xA925C605.toInt() to 0x0C, 0xA925C682.toInt() to 0x0E)

        const val I_WANT = 0x9906
        const val NOT_WITH_YOU = 0x9907
        const val NO_MORE = 0x990A
        const val NOT_NOW = 0x990B
        const val HALF_OF_IT = 0x990C
        const val ALL_OF_IT = 0x990D
        const val NO_TRUST = 0x990E
        const val ENOUGH = 0x990F
        const val A_BIT_MORE = 0x9910
        const val NO_CABINS = 0x9911
        const val NO_ROOM_IN_LIST = 0x9912
        const val AGREED = 0x9913
        const val PAID_HALF = 0x9914
        const val PAID_ALL = 0x9915
        const val NONE_NEEDED = 0x9918
        const val HERE_IT_IS = 0x9919
    }
}
