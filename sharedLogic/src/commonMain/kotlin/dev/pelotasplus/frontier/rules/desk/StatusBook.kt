package dev.pelotasplus.frontier.rules.desk

import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.Hold
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.drive
import dev.pelotasplus.frontier.rules.own.Cargo
import dev.pelotasplus.frontier.rules.trade.Machines

/** The pages about ourselves (el2m14, F3): which one is open, and what its rows do. [screen] opens a module. */
class StatusBook(private val state: State, private val cargo: Cargo, private val machines: Machines, private val screen: (Int) -> Unit) {
    private val words = state.status
    private val levels = state.program["el2m14"]
    val isOpen get() = words.isOpen
    val page get() = words.page

    /** el2m14:155a. The key opens the next page that has something to show. */
    fun open() {
        if (!words.isOpen) {
            screen(MODULE)
            words.isOpen = true
            val size = s16(state.flightWord((state.ourShip ?: state.ship).model, SIZE))
            for ((n, way) in PLACE.withIndex()) state.desk.shipPlace[n] = way * size
        }
        state.world.keepsView = true
        state.world.light = YardTalk.LIGHT
        state.world.shades = YardTalk.SHADES
        words.page = words.next
        var next = words.next
        do next = if (next >= MACHINES) THE_SHIP else next + 2 while (!hasSomething(next))
        words.next = next
    }

    /** el2m14:1398: another screen comes. */
    fun close() {
        words.isOpen = false
        words.next = words.page
    }

    private fun hasSomething(page: Int) = when (page) {
        THE_CREW -> state.cockpit.hands
        THE_HOLD -> state.hold.used
        CLIENTS -> words.clients
        CONTRACTS -> state.contracts.count
        MACHINES -> machines.count
        else -> 1
    } != 0

    /** el2m14:1935: a key while a page is open, 0 for none; each pass. No: it is for somebody else. */
    fun key(code: Int): Boolean {
        val page = words.page
        var isTaken = true
        when {
            // UNTIL STEP 6: a hand is sent away.
            page == THE_CREW && code in FIRST_ROW..<FIRST_ROW + HANDS -> Unit
            // UNTIL STEP 6: a machine becomes the target.
            page == MACHINES && code in FIRST_ROW..<FIRST_ROW + Machines.MOST -> Unit
            page != THE_CREW && page != MACHINES && code in FIRST_ROW..<FIRST_ROW + GOODS_SEEN ->
                held(code - FIRST_ROW)?.let {
                    cargo.jettison(it)
                    return true
                }
            code == FUEL -> {
                val isMilitary = (state.ourShip ?: state.ship).drive >= FIRST_MILITARY
                val had = state.hold.goods[if (isMilitary) Hold.MILITARY_FUEL else Hold.HYDROGEN]
                cargo.refuel()
                // In the pass that burns some the ship does not turn.
                if (had != 0) return true
            }
            else -> isTaken = false
        }
        if (page != CONTRACTS) {
            state.desk.shipAcross += state.time.plainStep ushr 3
            state.desk.shipUp += state.time.plainStep ushr 4
        }
        return isTaken
    }

    /** The good in this row of the hold. */
    private fun held(row: Int): Int? = (0..<state.hold.goods.size).filter { state.hold.goods[it] != 0 }.getOrNull(row)

    // --------------------------------------------------------- what is said of us

    /** el2m14:2dec: 0 harmless to 8 elite, by what was shot down. */
    val rating: Int get() = level(RATINGS, 9, state.career.score)

    /** 0 to 12, by the points with the forces of the Federation or of the Empire. */
    fun rank(points: Int): Int = (0..<RANKS_OF_EACH).firstOrNull { points >= levels.u16(RANKS + 2 * it) }?.let { RANKS_OF_EACH - 1 - it } ?: 0

    /** el2m14:2d93: what the Federation, the Empire and the others make of what is noted of us, from -1, clean, to 3. */
    val legal: List<Int> get() = listOf(2, 1, 0).map { level(OFFENDERS, 4, state.law.fines[it]) }

    private fun level(table: Int, count: Int, value: Int): Int =
        (0..<count).firstOrNull { value.toUInt() >= levels.i32(table + 4 * it).toUInt() }?.let { count - 1 - it } ?: -1

    companion object {
        const val MODULE = 0x0E
        const val THE_SHIP = 0
        const val OURSELVES = 2
        const val THE_CREW = 4
        const val THE_HOLD = 6
        const val CLIENTS = 8
        const val CONTRACTS = 0x0A
        const val MACHINES = 0x0C
        const val HANDS = 20

        private const val FIRST_ROW = 0x80
        private const val GOODS_SEEN = 26
        private const val FUEL = 0x66
        private const val FIRST_MILITARY = 0x0A
        private const val SIZE = 0x0C
        private val PLACE = intArrayOf(0x15F, 0x3E, 1000)
        private const val OFFENDERS = 0x1143
        private const val RATINGS = 0x1153
        private const val RANKS = 0x11B7
        private const val RANKS_OF_EACH = 13
    }
}
