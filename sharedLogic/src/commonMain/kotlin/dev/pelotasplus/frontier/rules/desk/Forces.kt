package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.careers.Missions
import dev.pelotasplus.frontier.rules.careers.Ranks
import dev.pelotasplus.frontier.rules.careers.Roster
import dev.pelotasplus.frontier.rules.trade.Offer
import dev.pelotasplus.frontier.rules.trade.Offers

/** The headquarters of the Federation and of the Empire: parcels, killings, and bases to photograph or to bomb (el2m12:3378 to 3dc0). */
internal class Forces(
    private val counter: Counter, private val elsewhere: Elsewhere, private val killings: Killings, private val missions: Missions, private val roster: Roster,
    private val offers: Offers,
) {
    private val state = counter.state
    private val rows = counter.rows
    private val talk = counter.words.talk
    private val offered get() = killings.offered

    init { killings.isTaken = ::isTaken }

    val talks: Map<Int, Talk> = mapOf(
        FEDERAL to Talk { row, _, _ -> headquarters(row) }, FEDERAL + 1 to Talk { row, _, _ -> headquarters(row) },
        TO_THE_LIST to Talk { _, _, _ -> list() },
        A_PARCEL to Talk { row, _, n -> parcel(row, n) },
        A_PICTURE to Talk { row, _, n -> base(row, n) }, A_BOMB to Talk { row, _, n -> base(row, n) },
        A_KILLING to Talk { row, _, n -> killing(row, n) },
        I_DO_IT to Talk { row, _, _ -> agreed(row) },
        0x9859 to Talk { _, _, _ -> describe() },
        0x985E to Talk { row, _, _ -> danger(row) },
        WHERE to Talk { _, _, _ -> offered.let { counter.tell(IT_IS_ON, it.star, it.victim, it.pay, it.seed, elsewhere.name) } },
        0x9865 to Talk { row, _, _ -> offered.let { counter.answer(row, 0x9941, it.star, it.pay, it.seed) } },
        0x9866 to Talk { row, _, _ -> offered.let { counter.answer(row, 0x9942, it.star, it.pay, it.seed) } },
    ) + REPLIES.mapValues { (_, reply) -> Talk { row, _, _ -> counter.answer(row, reply) } }

    private fun headquarters(row: Row) {
        val isFederal = row.text == FEDERAL
        counter.words.side = if (isFederal) Ranks.FEDERATION else Ranks.EMPIRE
        if (isFederal) counter.show(counter.seed(8), 0x36, 0x98F1) else counter.show(counter.seed(15) and 1.inv(), 0x26, 0x98F2)
        list()
    }

    /** el2m12:33c2: what was made up for our rank. */
    private fun list() {
        val all = offers.all
        counter.tell(if (offers.isAny) THESE_ARE_LEFT else NONE_IS_LEFT)
        rows.clear()
        for (it in all) rows.add(it.text, it.star, it.date, it.pay, it.person, it.what)
        rows.add(Counter.HANG_UP)
        counter.words.page = Desk.OFFERS
    }

    private fun back() {
        rows.add(TO_THE_LIST)
        counter.words.page = Desk.ANSWERS
    }

    /** What the talk is about; null leaves what was there. */
    private fun begins(n: Int, vararg values: Int?) {
        talk[0] = rows[n].let { it.line shl 16 or it.text }
        for ((k, value) in values.withIndex()) if (value != null) talk[1 + k] = value
    }

    /** el2m12:3440: a photograph or a bomb. */
    private fun base(row: Row, n: Int) {
        begins(n, row.a, row.b, row.c, row.d, null, row.who)
        counter.tell(row.text, row.a, row.b, row.c, row.who)
        rows.clear()
        if (elsewhere.base(row.a, row.d) == null) return back()
        rows.add(I_DO_IT, 0, row.b, row.c, 0, row.who)
        val more = if (row.text == A_PICTURE) intArrayOf(0x9865) else intArrayOf(0x9866, 0x9867)
        for (text in more + WHERE + QUESTIONS) rows.add(text, row.a, row.b, row.c, row.d, row.who)
        back()
    }

    /** el2m12:390b: somebody dead, for a side. */
    private fun killing(row: Row, n: Int) {
        val victim = row.who - Killings.ENEMY
        begins(n, row.a, victim, row.c, row.b, null, row.d)
        rows.clear()
        if (elsewhere.port(row.a, row.d) == null) return back()
        killings.describe()
        killings.rows()
        for (text in QUESTIONS) rows.add(text, row.a, victim + Killings.VICTIM, row.c, row.b, row.d)
        back()
    }

    /** el2m12:3ad2. */
    private fun parcel(row: Row, n: Int) {
        begins(n, row.a, row.b, row.c, row.d, null, row.who)
        counter.tell(row.text, row.a, row.b, row.c, row.who)
        rows.clear()
        for (text in intArrayOf(I_DO_IT) + QUESTIONS) rows.add(text, row.a, row.b, row.c, row.d, row.who)
        back()
    }

    /** el2m12:3b5c. */
    private fun agreed(row: Row) {
        val it = offered
        if (it.text >= A_PICTURE) return agreedToBase(it)
        if (roster.isFull) return counter.tell(NO_ROOM_IN_LIST)
        counter.answer(row, AGREED, it.star, it.pay, it.seed)
        val what = it.seed and 0xFFFF
        val danger = (if (what >= SECRET) 1 else 0) + if (what >= VERY_SECRET) 1 else 0
        roster.take(it.star, it.victim, it.pay, Roster.FOR_THE_FORCES or (danger shl 8) or if (counter.words.side != Ranks.FEDERATION) Roster.FOR_THE_EMPIRE else 0, 0)
        isTaken(it)
    }

    /** el2m12:3671. The camera, or the bomb, is theirs. */
    private fun agreedToBase(it: Offered) {
        if (missions.isFull) return counter.tell(Killings.NO_MORE)
        val place = elsewhere.target ?: return
        val ship = state.ourShip ?: state.ship
        if (it.text == A_BOMB) {
            val hold = state.hold
            val pylon = (s16(state.flightWord(ship.model, PYLONS_OF_MODEL)) - 1 downTo 0).firstOrNull { ship.u8(PYLONS + it) == 0 }
            if (hold.used == hold.room || pylon == null) return counter.tell(NO_PLACE_FOR_IT, it.star, it.victim, it.pay, it.seed)
            hold.room--
            ship.put8(PYLONS + pylon, BOMB)
        } else {
            ship.fitted = ship.fitted or CAMERA
            ship.broken = ship.broken and CAMERA.inv()
        }
        val sort = ((it.seed and 0xFFFF) - FIRST_BASE shl 4) + 3 + 2 * (it.text - A_PICTURE) + state.law.allegiance - 1
        missions.take(sort, it.star, it.victim, it.date, it.pay, null, place.name)
        counter.tell(Killings.GOOD_LUCK, it.star, it.victim, it.pay, it.seed)
        isTaken(it)
    }

    /** el2m12:3d14: it goes out of the list. */
    private fun isTaken(it: Offered) {
        offers.remove(Offer(it.text, it.star, it.victim, it.pay, it.seed, it.date))
        rows.clear()
        back()
    }

    /** el2m12:3c51. */
    private fun describe() {
        val it = offered
        val isKilling = it.text == A_KILLING
        counter.tell(if (isKilling) Killings.IS_TO_DIE else it.text, it.star, it.victim + if (isKilling) Killings.VICTIM else 0, it.pay, it.seed)
    }

    /** el2m12:3c9c. */
    private fun danger(row: Row) {
        val it = offered
        val more = when (it.text) {
            A_KILLING -> 1
            A_PICTURE, A_BOMB -> 2
            else -> if (it.seed and 0xFFFF >= VERY_SECRET) 1 else 0
        }
        counter.answer(row, NO_DANGER + more, it.star, it.pay, it.seed)
    }

    companion object {
        const val A_KILLING = 0x9856
        private const val FEDERAL = 0x9826
        private const val A_PARCEL = 0x9853
        private const val A_PICTURE = 0x9854
        private const val A_BOMB = 0x9855
        private const val I_DO_IT = 0x9857
        private const val TO_THE_LIST = 0x985F
        private const val WHERE = 0x9864
        /** What can be asked of every offer. */
        private val QUESTIONS = IntArray(7) { 0x9858 + it }
        private val REPLIES = mapOf(0x9858 to 0x98F5, 0x985A to 0x98F5, 0x985B to 0x98F5, 0x985C to 0x98F6, 0x985D to 0x98F7, 0x9867 to 0x9943)

        /** From which parcel on it is dangerous, and very. */
        private const val SECRET = 0x995F
        private const val VERY_SECRET = 0x9963
        private const val FIRST_BASE = 0x994F
        private const val PYLONS_OF_MODEL = 0x12
        private const val PYLONS = 0xAC
        private const val BOMB = 0x85
        private const val CAMERA = 4

        private const val THESE_ARE_LEFT = 0x98F3
        private const val NONE_IS_LEFT = 0x98F4
        private const val NO_DANGER = 0x98F8
        private const val NO_PLACE_FOR_IT = 0x98E1
        private const val NO_ROOM_IN_LIST = 0x9912
        private const val AGREED = 0x9913
        private const val IT_IS_ON = 0x9944
    }
}
