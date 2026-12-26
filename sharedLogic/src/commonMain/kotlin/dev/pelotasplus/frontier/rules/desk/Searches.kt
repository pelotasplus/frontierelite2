package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.rules.careers.Roster
import dev.pelotasplus.frontier.rules.trade.Ports
import dev.pelotasplus.frontier.rules.trade.Trade

/** Who looks for somebody (el2m12:30ed to 334c): he pays for the truth, and a lie costs our name. */
internal class Searches(private val counter: Counter, private val trade: Trade, private val roster: Roster, private val ports: Ports) {
    private val state = counter.state
    private val career = state.career
    private val talk = counter.words.talk

    val talks: Map<Int, Talk> = mapOf(
        FIRST to Talk(::begins), FIRST + 1 to Talk(::begins),
        HE_IS_HERE to Talk { row, _, _ -> handOver(row) },
        I_SAW_HIM to Talk { row, _, _ -> if (row.b == row.who) thanks(row, THAT_HELPS) else liar(row, CAN_NOT_BE) },
        HAS_AN_ADVERT to Talk { row, _, _ -> if (row.d == LEFT_LAST) thanks(row, I_CALL_HIM) else liar(row, HAS_NONE) },
        I_LOOK_OUT to Talk { row, _, _ -> counter.answer(row, THANK_YOU) },
    )

    private fun begins(row: Row, isSecond: Boolean, n: Int) {
        for ((k, value) in intArrayOf(row.a, row.b, row.c, row.d, row.line, row.who, counter.rows.place(n) or (DATA shl 16)).withIndex()) talk[k] = value
        counter.show(row.who.rotateLeft(28), 0, Trading.TALK_TITLE)
        if (career.reputation < 0) {
            counter.tell(NOT_TO_YOU, d = row.who)
            return counter.hangUp()
        }
        counter.tell(PLEASE_HELP, d = row.who)
        val rows = counter.rows
        rows.clear()
        var star = row.a
        var person = row.b
        fun add(text: Int) = rows.add(text, star, person, row.c, row.d, row.who)
        add(HE_IS_HERE)
        for ((k, before) in intArrayOf(state.here.before, state.here.before2, state.here.before3).withIndex()) {
            star = before
            person = ports.missing[k + 1]
            if (star == 0) break
            add(I_SAW_HIM)
        }
        for (text in intArrayOf(HAS_AN_ADVERT, I_LOOK_OUT, Counter.HANG_UP)) add(text)
        counter.words.page = Desk.ANSWERS
    }

    private fun liar(row: Row, reply: Int) {
        career.reputation--
        counter.answer(row, reply, d = talk[WHO])
        counter.hangUp()
    }

    private fun thanks(row: Row, reply: Int) {
        val pay = talk[PAY]
        counter.answer(row, reply, c = pay, d = talk[WHO])
        trade.earn(10 * (pay and 0xFFFF))
        counter.gone(talk[LINE])
        counter.hangUp()
    }

    /** el2m12:3268: he is in one of our cabins, and we give him away. */
    private fun handOver(row: Row) {
        val entry = roster.find(row.who)
        val kind = entry?.let { state.status.client(it).u16(Roster.KIND) }
        if (kind == null || kind and Roster.FOR_THE_FORCES != 0) return liar(row, NOT_ABOARD)
        state.hold.passengers -= (kind and 0xFF shr 2) + 1
        roster.remove(entry)
        career.reputation -= 8
        thanks(row, THERE_YOU_ARE)
    }

    private companion object {
        const val PAY = 2
        const val LINE = 4
        const val WHO = 5
        const val DATA = 0x1792
        const val FIRST = 0x981C
        const val HE_IS_HERE = 0x9846
        const val I_SAW_HIM = 0x9847
        const val HAS_AN_ADVERT = 0x9848
        const val I_LOOK_OUT = 0x9849
        /** What the advertisement of somebody has who left with another ship one jump ago. */
        const val LEFT_LAST = 1

        const val NOT_TO_YOU = 0x9908
        const val PLEASE_HELP = 0x992A
        const val THAT_HELPS = 0x992B
        const val THERE_YOU_ARE = 0x992C
        const val CAN_NOT_BE = 0x992D
        const val HAS_NONE = 0x992E
        const val NOT_ABOARD = 0x992F
        const val THANK_YOU = 0x9930
        const val I_CALL_HIM = 0x9931
    }
}
