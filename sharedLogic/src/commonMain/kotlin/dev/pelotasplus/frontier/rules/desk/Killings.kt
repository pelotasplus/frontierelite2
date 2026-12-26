package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.rules.careers.Missions
import dev.pelotasplus.frontier.rules.trade.Ports
import dev.pelotasplus.frontier.texts.Argument

/** The contract that is talked about. For a base the forces fill it otherwise: the [victim] is the day, [date] a number, [seed] what it is. */
internal class Offered(val text: Int, val star: Int, val victim: Int, val pay: Int, val date: Int, val line: Int, val seed: Int)

/** Somebody wants somebody dead (el2m12:28e8 to 3d13). */
internal class Killings(private val counter: Counter, private val elsewhere: Elsewhere, private val missions: Missions, private val ports: Ports) {
    private val state = counter.state
    private val rows = counter.rows
    private val talk = counter.words.talk

    /** Who takes an offer of the forces out of their list. */
    lateinit var isTaken: (Offered) -> Unit

    val talks: Map<Int, Talk> = (0x981E..0x9821).associateWith { Talk { row, _, _ -> begins(row) } } + mapOf(
        FIRST_ROW to Talk { _, _, _ -> agreed() },
        FIRST_ROW + 1 to Talk { _, _, _ -> where(HE_IS_IN) },
        FIRST_ROW + 2 to Talk { _, _, _ -> ship() },
        FIRST_ROW + 3 to Talk { _, _, _ -> where(HE_LEAVES) },
    )

    val offered get() = Offered(talk[0] and 0xFFFF, talk[1], talk[2], talk[3], talk[4], talk[5], talk[6])

    /** el2m12:28e8: a private person. */
    private fun begins(row: Row) {
        val victim = row.b - VICTIM
        val date = (row.d and 0xFFFF) + YEAR_3200
        for ((k, value) in intArrayOf(row.line shl 16 or row.text, row.a, victim, row.c, date, row.line, row.who).withIndex()) talk[k] = value
        rows.clear()
        counter.show(row.who, 0, Trading.TALK_TITLE)
        fun last(text: Int) = rows.add(text, row.a, victim + VICTIM, row.c, date, row.who, row.line)
        if (((row.who and 0xFFFF shr 2) + 0x1000).toUInt() > state.career.score.toUInt() || elsewhere.port(row.a, row.who) == null) {
            counter.tell(NOT_FOR_YOU)
            rows.add(Counter.HANG_UP)
        } else {
            describe()
            rows()
            last(GOODBYE)
            last(Counter.HANG_UP)
        }
        counter.words.page = Desk.ANSWERS
    }

    fun describe() {
        val it = offered
        counter.tell(IS_TO_DIE, it.star, it.victim + VICTIM, it.pay, it.seed)
        counter.words.targetShip = ports.chosen(Ports.A_TARGET, it.seed)
    }

    fun rows() {
        val it = offered
        for (text in FIRST_ROW..FIRST_ROW + 3) rows.add(text, it.star, it.victim + VICTIM, it.pay, it.date, it.seed, it.line and 0xFFFF)
    }

    /** el2m12:2c26. */
    private fun agreed() {
        val it = offered
        if (missions.isFull) return counter.tell(NO_MORE)
        val isMilitary = it.text == Forces.A_KILLING
        val place = elsewhere.target ?: return
        missions.take((it.victim shl 4) + if (isMilitary) state.law.allegiance else 0, it.star, it.date, it.seed, it.pay, counter.words.targetShip, place.name)
        counter.tell(GOOD_LUCK, it.star, c = it.pay, d = it.seed)
        if (isMilitary) {
            talk[2] = it.date
            talk[4] = it.seed
            talk[6] = it.victim + ENEMY
            return isTaken(offered)
        }
        counter.gone(it.line)
        counter.hangUp()
    }

    private fun where(text: Int) = offered.let { counter.tell(text, it.star, it.seed, it.date, it.seed, elsewhere.name) }

    /** el2m12:2dbd. */
    private fun ship() {
        val it = offered
        val model = state.flightWord(counter.words.targetShip, NAME_OF_MODEL)
        counter.tell(HIS_SHIP, it.star, it.victim + VICTIM, it.pay and 0xFFFF.inv() or model, it.seed, Argument(0, state.names.of(PLATE, it.seed)))
    }

    companion object {
        const val VICTIM = 0x999D
        const val ENEMY = 0x99A5
        const val NO_MORE = 0x99B4
        const val GOOD_LUCK = 0x99B3
        const val IS_TO_DIE = 0x99AD
        private const val YEAR_3200 = 0x11D5A0
        private const val FIRST_ROW = 0x9860
        private const val GOODBYE = 0x983D
        private const val NAME_OF_MODEL = 0x0E
        private const val PLATE = 0x0F
        private const val NOT_FOR_YOU = 0x99AE
        private const val HE_IS_IN = 0x99AF
        private const val HIS_SHIP = 0x99B0
        private const val HE_LEAVES = 0x99B1
    }
}
