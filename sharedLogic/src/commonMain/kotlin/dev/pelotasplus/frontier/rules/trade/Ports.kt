package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.rules.*

/** The places to dock at, what is known of the people there, and which ships are common (el2m07). */
class Ports(private val state: State, private val galaxy: Galaxy) {
    private val tables = state.program["el2m07"]

    /** el2m07:0818: the stations and starports of the system; the nineteenth and later share a place. */
    fun list() {
        state.ports.count = 0
        for (thing in state.things.reversed()) {
            if (thing.flag == 0 || thing.flag and State.PASSING != 0 || thing.traits and Trait.STATION == 0) continue
            val many = state.ports.count
            if (many < PortList.MOST) state.ports.count = many + 1
            state.ports.at(many).slot = thing.slot
        }
    }

    /** DS:4603: people who left by ship and may be missed, the newest first. */
    internal val missing = state.data.longs(0x4603, 4)

    /** DS:2219: for each of the 31 goods bits 0 to 2 how much, 3 whether it is made here, 7 whether it is forbidden. */
    fun code(good: Int) = state.world.data[CODES + good].toInt() and 0xFF

    /** For each good, whether the top bit forbids it. */
    internal fun codes() = ByteArray(Market.MANY) { code(it).toByte() }

    /** el2m07:0949, first part. */
    fun government() {
        for (n in 3 downTo 1) missing[n] = missing[n - 1]
        missing[0] = 0
        val known = galaxy.knownFor(StarNumber(state.here.star))
        with(state.here) {
            population = known.population
            pirates = known.pirates
            police = known.police
            trade = known.trade
            people = known.people
            hardship = known.hardship
        }
        state.law.allegiance = known.allegiance
        known.goods.forEachIndexed { good, code -> state.world.data[CODES + good] = code.toByte() }
    }

    /** The low half of the chance that chose the ship last; it becomes its registration where ships are sold. */
    var chance = 0
        private set

    /**
     * el2m07:103c: a model for a kind of ship. For the kinds 0 and 1 the government chooses the row; for the target of a contract
     * it is always the same ship by its [seed].
     */
    fun chosen(kind: Int, seed: Int = 0): Int {
        val row = kind + if (kind < 2) 2 * state.law.allegiance else 0
        val count = tables.u16(KINDS + 4 * row)
        val table = tables.u16(KINDS + 2 + 4 * row)
        var first = state.dice.raw()
        var high = state.dice.second
        if (kind == A_TARGET) {
            first = seed
            high = seed ushr 16
        }
        chance = first and 0xFFFF
        val people = state.here.people
        if (kind == TRADER && people < 4) chance = (chance shr 1) + (people * ((high and 0xFFFF) shr 3) shr 16) and 0xFFFF
        return tables.u16(table + 2 * (count * chance ushr 16) and 0xFFFF)
    }

    internal companion object {
        const val TRADER = 1
        const val A_TARGET = 0x0C
        const val ILLEGAL = 0x80
        private const val CODES = 0x2219
        private const val KINDS = 0x567
    }
}
