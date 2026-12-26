package dev.pelotasplus.frontier.rules.trade

import dev.pelotasplus.frontier.galaxy.Galaxy
import dev.pelotasplus.frontier.galaxy.StarNumber
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*

/** The bulletin boards of the starports (el2m07). They show from step 4 on; they are made now, for they take dice at each arrival and each midnight. */
class Boards(private val state: State, private val galaxy: Galaxy, private val ports: Ports) {
    private val tables = state.program["el2m07"]
    private val dice = state.dice

    /** A random star near here, or null when there is none. */
    private fun near(away: Int): StarNumber? = galaxy.near(StarNumber(state.here.star), away, dice)

    /** el2m07:1506. What is null keeps the bytes that were there. */
    private fun put(port: Port, slot: Int, text: Int, word: Int? = null, pay: Int? = null, extra: Int? = null, seed: Int? = null, person: Int? = null) {
        val many = s16(port.adverts)
        if (many >= MOST) return
        port.adverts = many + 1
        val at = LIST + SIZE * slot
        port.put16(at, text)
        word?.let { port.put16(at + 2, it) }
        pay?.let { port.put16(at + 4, it) }
        extra?.let { port.put16(at + 6, it) }
        seed?.let { port.put32(at + 8, it) }
        person?.let { port.put32(at + 12, it) }
    }

    /** Sets a mark; whether it was set. */
    private fun isMarked(port: Port, mark: Int): Boolean = (port.marks and mark != 0).also { port.marks = port.marks or mark }

    private val isAnythingIllegal get() = (0..30).any { ports.code(it) and Ports.ILLEGAL != 0 }

    /** el2m07:12dc: who buys and sells what is forbidden; one a port, always the same person. */
    private fun dealer(port: Port, slot: Int) {
        if (isMarked(port, ILLEGAL_SOLD) || !isAnythingIllegal) return
        val who = state.things[port.slot].i32(0x76).rotateLeft(17)
        put(port, slot, DEALER, word = 0, seed = who, person = who)
    }

    /** el2m07:132b: the same text, but the police wrote it. */
    private fun trap(port: Port, slot: Int) {
        dice.raw()
        val who = dice.second
        if (isAnythingIllegal && !isMarked(port, ILLEGAL_TRAP)) put(port, slot, DEALER, word = 0xFFFF, seed = who, person = who)
    }

    /** el2m07:139f. */
    private fun forces(port: Port, slot: Int) {
        val side = state.law.allegiance
        if (side == FEDERATION && !isMarked(port, FEDERAL)) put(port, slot, FEDERAL_TEXT)
        else if (side == EMPIRE && !isMarked(port, IMPERIAL)) put(port, slot, IMPERIAL_TEXT)
    }

    /** el2m07:10b2: someone who left with another ship, the oldest first; forgotten also when nothing comes of it. */
    private fun remembered(port: Port, slot: Int) {
        val n = (3 downTo 0).firstOrNull { ports.missing[it] != 0 } ?: return
        val person = ports.missing[n]
        ports.missing[n] = 0
        missing(port, slot, person, if (n != 0) 2 else 1)
    }

    /** el2m07:118e. */
    private fun missing(port: Port, slot: Int, person: Int, extra: Int) {
        val star = near(1) ?: return
        put(port, slot, if (person < 0) 0x981D else 0x981C, 1, 40 * ((person and 3) + 2), extra, star.bits, person)
    }

    private class Away(val steps: Int, val star: StarNumber)

    /** Up to four tries for a star with people. */
    private fun somewhere(): Away? {
        repeat(4) {
            val steps = dice.below(3)
            val star = near(steps)
            if (star != null && galaxy.knownFor(star).people >= FEWEST) return Away(steps, star)
        }
        return null
    }

    /** el2m07:11ac: passengers and parcels. */
    private fun passage(port: Port, slot: Int) {
        val to = somewhere() ?: return
        val person = dice.raw()
        val sort = dice.second
        val row = sort and 0x1C
        val square = (sort and 0xFFFF).toUInt().let { (it * it shr 16).toInt() }
        val danger = (square.toUInt() * square.toUInt() shr 16).toInt() shr 3 and 0x1E00
        val isParcel = row == 0x1C
        var pay = tables.u16(0x3E1 + row + 2) * (to.steps + 3) + tables.u16(0x401 + (danger shr 8))
        if (danger shr 8 >= 0x10 && !isParcel) ports.missing[0] = person
        pay *= tables.u16(0x421 + 2 * ((person and 7) + state.here.hardship))
        put(
            port, slot, if (person and 0x1000 != 0) 0x981A else 0x9819, tables.u16(0x3E1 + row), pay, row + danger + if (isParcel) 0x2000 else 0,
            to.star.bits, person,
        )
    }

    /** el2m07:135e: pays double for what the market has none of. */
    private fun wanted(port: Port, slot: Int) {
        var left = dice.below(0x0C)
        // It begins one good too far: what stands there is the port's own number, never 0.
        val good = (0x1F downTo 0).firstOrNull { port.u16(4 * it) == 0 && --left < 0 } ?: return
        val pay = 2 * port.price(good)
        if (pay == s16(pay)) put(port, slot, 0x9829, 0x8E00 + good, pay, person = dice.a)
    }

    /** el2m07:14e4. */
    private fun donations(port: Port, slot: Int) {
        val person = dice.raw()
        put(port, slot, 0x982B + (person shr 16 and 1), 0x99C0 + (person and 7), seed = dice.second, person = person)
    }

    /** el2m07:13cd: an assassination. */
    private fun removal(port: Port, slot: Int) {
        val to = somewhere() ?: return
        val person = dice.raw()
        val row = 0x6AB + (dice.second and 0x3C)
        val how = dice.raw()
        val date = state.world.day - EPOCH + 7 + (dice.second and 0x3F)
        put(port, slot, 0x981E + (how shr 16 and 3), 0x999D + tables.u16(row + 2), 1000 * to.steps + tables.u16(row), date, to.star.bits, person)
    }

    /** el2m07:14d0. */
    private fun crew(port: Port, slot: Int) {
        val person = dice.raw()
        put(port, slot, 0x9822 + (person shr 16 and 3), person = person)
    }

    /** el2m07:0923: one try for a new advertisement; the table has the places of the original's routines. */
    fun one(port: Port, slot: Int) = when (val maker = tables.u16(0x3A1 + (dice.raw() and 0x3E))) {
        0x12DC -> dealer(port, slot)
        0x132B -> trap(port, slot)
        0x139F -> forces(port, slot)
        0x10B2 -> remembered(port, slot)
        0x118E -> missing(port, slot, dice.raw(), 0)
        0x11AC -> passage(port, slot)
        0x135E -> wanted(port, slot)
        0x14E4 -> donations(port, slot)
        0x13CD -> removal(port, slot)
        0x14D0 -> crew(port, slot)
        else -> error("No advertisement at ${maker.toString(16)}h")
    }

    /** el2m07:0a09: at arrival, one try and four for each step of people. */
    internal fun fill(port: Port) {
        port.adverts = 0
        port.marks = 0
        repeat(4 * state.here.people + 1) { one(port, port.adverts) }
    }

    /** el2m07:0f30: on some days one goes, and with luck another comes in its place. When none comes the place stays with the text 0, and is still counted. */
    internal fun newDay(port: Port) {
        if (dice.below(7) >= state.here.people) return
        val many = port.adverts
        val slot = dice.below(many)
        val at = LIST + SIZE * slot
        val mark = when (port.u16(at)) {
            DEALER -> if (port.u16(at + 2) and 0x8000 != 0) ILLEGAL_TRAP else ILLEGAL_SOLD
            FEDERAL_TEXT -> FEDERAL
            IMPERIAL_TEXT -> IMPERIAL
            else -> 0
        }
        port.marks = port.marks and mark.inv()
        port.put16(at, 0)
        port.adverts = many - 1
        one(port, slot)
        port.adverts = many
    }

    internal companion object {
        const val EMPIRE = 1
        const val FEDERATION = 2
        const val FEWEST = 3
        /** The first day of the year 3200. */
        const val EPOCH = 0x11D5A0
        const val LIST = 0x7E
        const val SIZE = 0x10
        private const val MOST = 0x12
        private const val ILLEGAL_SOLD = 1
        private const val ILLEGAL_TRAP = 2
        private const val FEDERAL = 4
        private const val IMPERIAL = 8
        /** What an advertisement can be: from the first who wants to fly with us to the last who asks for a gift. */
        val OFFERS = 0x9819..0x982C
        private const val DEALER = 0x9828
        private const val FEDERAL_TEXT = 0x9826
        private const val IMPERIAL_TEXT = 0x9827
    }
}
