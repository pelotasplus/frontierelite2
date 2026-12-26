package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*

/** What the forces want: the [text] says what kind it is, [what] and [person] who or what it is about. */
data class Offer(val text: Int, val star: Int, val date: Int, val pay: Int, val what: Int, val person: Int)

/** DS:43a7: six numbers each, and one behind the last that is 0. */
internal class OfferList(state: State) {
    val numbers = state.data.longs(0x43A7, 6 * MOST + 6)

    /** As those who read it take it: it ends where the lower half of a text is 0. */
    val all: List<Offer> get() = (0..MOST).takeWhile { numbers[6 * it] and 0xFFFF != 0 }.map { n -> numbers.let { Offer(it[6 * n] and 0xFFFF, it[6 * n + 1], it[6 * n + 2], it[6 * n + 3], it[6 * n + 4], it[6 * n + 5]) } }

    companion object {
        const val MOST = 25
        /** Of which text each kind says what it is about. */
        const val PARCEL = 0x9853
        const val PICTURE = 0x9854
        const val BOMB = 0x9855
        const val KILLING = 0x9856
        const val FIRST_PARCEL = 0x9957
        const val FIRST_BASE = 0x994F
        const val FIRST_ENEMY = 0x99A5
        val ABOUT = mapOf(PARCEL to (FIRST_PARCEL..<FIRST_PARCEL + 16), PICTURE to (FIRST_BASE..<FIRST_PARCEL), BOMB to (FIRST_BASE..<FIRST_PARCEL), KILLING to (FIRST_ENEMY..<FIRST_ENEMY + 8))
    }
}

/** What the forces of the two great powers offer (el2m07). */
class Offers(private val state: State, private val galaxy: Galaxy) {
    private val tables = state.program["el2m07"]
    private val dice = state.dice

    /** DS:43a1: how much the forces have here, and our standing with the side that is here and with the other. */
    private var chances by state.data.u16(0x43A1)
    private var ours by state.data.u16(0x43A3)
    private var theirs by state.data.u16(0x43A5)

    private val offered = OfferList(state)
    private val list = offered.numbers
    val all: List<Offer> get() = offered.all
    internal val isAny get() = list[0] != 0

    /** el2m12:3d14: it is taken, and those behind it move up. */
    fun remove(offer: Offer) {
        val first = all.indexOf(offer)
        if (first < 0) return
        for (n in first..<MOST) {
            for (k in 0..5) list[6 * n + k] = list[6 * (n + 1) + k]
            if (list[6 * n + 6] and 0xFFFF == 0) return
        }
    }

    private fun put(text: Int, star: StarNumber, date: Int, pay: Int, what: Int, person: Int) {
        val at = 6 * ((0..<MOST).firstOrNull { list[6 * it] == 0 } ?: return)
        // The upper halves of the first and the fifth number keep what they were.
        list[at] = list[at] and 0xFFFF.inv() or text
        list[at + 1] = star.bits
        list[at + 2] = date
        list[at + 3] = pay
        list[at + 4] = list[at + 4] and 0xFFFF.inv() or what
        list[at + 5] = person
        list[at + 6] = 0
    }

    /** el2m07:0d1d: a parcel to a system of the same side. */
    private fun parcel(kinds: Int, first: Int) {
        val sort = first + dice.below(kinds)
        val away = dice.below(3)
        val star = galaxy.near(StarNumber(state.here.star), away, dice) ?: return
        val there = galaxy.knownFor(star)
        if (there.people < Boards.FEWEST || there.allegiance != state.law.allegiance) return
        val person = dice.raw()
        val date = state.world.day + dice.below(0x0E) + 0x0A
        put(OfferList.PARCEL, star, date, 50 * (2 * away + sort + 3), OfferList.FIRST_PARCEL + sort, person)
    }

    /** el2m07:0bb0, 0c19, 0c81: near the capital of the other side. */
    private fun against(people: Int, pays: Int, first: Int, text: Int) {
        val capital = StarNumber(tables.i32(0x66F + 4 * state.law.allegiance))
        val star = galaxy.near(capital, dice.below(3), dice) ?: return
        if (galaxy.knownFor(star).people < people) return
        val person = dice.raw()
        val row = dice.second and 0x0E
        dice.raw()
        put(text, star, state.world.day + 0x0E + (dice.second and 0x3F), tables.u16(pays + row), first + (row shr 1), person)
    }

    /** el2m07:0b03: by our standing; the table has the places of the original's routines. */
    fun one() {
        val kind = tables.u16(0x59B + (dice.raw() and 0x1E))
        val standing = maxOf(ours - theirs, 0)
        when (kind) {
            0x0CE9 -> parcel(8, 0)
            0x0CF4 -> if (standing > 0x10) parcel(4, 8)
            0x0D0D -> if (standing > 0x51) parcel(4, 12)
            0x0BB0 -> if (standing > 0x100) against(3, 0x67B, OfferList.FIRST_ENEMY, OfferList.KILLING)
            0x0C19 -> if (standing > 0x271) against(1, 0x68B, OfferList.FIRST_BASE, OfferList.PICTURE)
            0x0C81 -> if (standing > 0x510) against(1, 0x69B, OfferList.FIRST_BASE, OfferList.BOMB)
            else -> error("No offer at ${kind.toString(16)}h")
        }
    }

    /** el2m07:0abb and el2m06:3f36: at arrival. */
    internal fun arrive() {
        list[0] = 0
        val known = galaxy.knownFor(StarNumber(state.here.star))
        val federation = known.traffic and 15
        val empire = known.traffic shr 4
        val isFederal = federation > empire || empire == federation && known.allegiance == Boards.FEDERATION
        val many = if (isFederal) federation else empire
        chances = 8 * many + 8
        ours = if (isFederal) state.career.forFederation else state.career.forEmpire
        theirs = if (isFederal) state.career.forEmpire else state.career.forFederation
        repeat(8 * many + 9) { one() }
    }

    /** The first with four days or less to its date goes. */
    private fun expire() {
        val first = (0..<MOST).takeWhile { list[6 * it] != 0 }.firstOrNull { (state.world.day + 4).toUInt() >= list[6 * it + 2].toUInt() } ?: return
        for (n in first..<MOST) {
            val more = list[6 * (n + 1)]
            for (k in 0..5) list[6 * n + k] = list[6 * (n + 1) + k]
            if (more == 0) return
        }
    }

    /** el2m07:0e1a. */
    fun newDay() {
        expire()
        repeat(3) { if (dice.below(0x19) <= chances) one() }
    }

    private companion object {
        const val MOST = OfferList.MOST
    }
}
