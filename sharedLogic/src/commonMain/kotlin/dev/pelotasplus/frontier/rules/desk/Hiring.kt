package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.rules.careers.Crew

/** Who wants to work on our ship (el2m12:2e3d to 30ec). */
internal class Hiring(private val counter: Counter, private val crew: Crew) {
    private val state = counter.state
    private val talk = counter.words.talk

    val talks: Map<Int, Talk> = (FIRST..FIRST + 3).associateWith { Talk(::begins) } + mapOf(
        // Nothing else asks for how much they know.
        0x9840 to Talk { row, _, _ -> counter.answer(row, if (talk[WHO] and 0x8000 != 0) 0x991F else 0x991E) },
        0x9841 to Talk { row, _, _ -> counter.answer(row, 0x9922 + (talk[WHO] and 0xFFFF shr 13)) },
    ) + WAGES.keys.associateWith { Talk { row, _, _ -> wage(row) } }

    /** Two of the four kinds do not come to a ship with a bad name. */
    private fun begins(row: Row, isSecond: Boolean, n: Int) {
        val rows = counter.rows
        val worst = WORST_NAME[row.text]
        if (worst != null && state.career.reputation < worst) {
            counter.hangUp()
            return counter.tell(NOT_WITH_YOU, d = row.who)
        }
        for ((k, value) in intArrayOf(row.line shl 16 or row.text, row.b, row.c, row.d, row.line, row.who).withIndex()) talk[k] = value
        counter.keep(PLACE, rows.place(n))
        rows.clear()
        counter.show(row.who, 0, Trading.TALK_TITLE)
        for (text in 0x9840..0x9845) rows.add(text)
        rows.add(Counter.HANG_UP)
        counter.tell(I_WANT_WORK, d = row.who)
        counter.words.page = Desk.ANSWERS
    }

    /** el2m12:2fd0 to 30ec: who asks for more says no, and can be asked again. */
    private fun wage(row: Row) {
        val (most, sum) = WAGES.getValue(row.text)
        talk[SUM] = sum
        val seed = talk[WHO]
        if (crew.isFull) return counter.tell(NO_ROOM)
        if (seed and 0xFFFF >= most) return counter.answer(row, TOO_LITTLE, c = sum)
        crew.hire(seed, sum)
        counter.answer(row, I_COME, c = sum)
        counter.gone(talk[LINE])
        counter.hangUp()
    }

    private companion object {
        const val SUM = 2
        const val LINE = 4
        const val WHO = 5
        const val PLACE = 6
        const val FIRST = 0x9822
        val WORST_NAME = mapOf(0x9822 to 0, 0x9823 to -9)
        /** For each offer who takes it, by the lower half of his number, and how much it is a week. */
        val WAGES = mapOf(0x9842 to (0xFFFF to 200), 0x9843 to (0xE000 to 150), 0x9844 to (0x6000 to 100), 0x9845 to (0x4000 to 50))
        const val I_WANT_WORK = 0x991A
        const val NOT_WITH_YOU = 0x991B
        const val I_COME = 0x991C
        const val TOO_LITTLE = 0x991D
        const val NO_ROOM = 0x9920
    }
}
