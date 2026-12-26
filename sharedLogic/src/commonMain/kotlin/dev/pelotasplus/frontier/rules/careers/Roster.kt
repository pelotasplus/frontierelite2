package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.Listed
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.travel.Traffic
import dev.pelotasplus.frontier.texts.Values

/** Passengers and parcels: a list of 59, each with its pay, what it is, its star, its day and who it is (el2m14). */
class Roster(private val state: State, private val traffic: Traffic, private val ranks: Ranks) {
    private val words = state.status
    private val career = state.career
    private val world = state.world
    private val tables = state.program["el2m14"]
    private val count get() = s16(words.clients)

    val isFull: Boolean get() = count >= MOST

    /** el2m14:186d, entry 7. The [extra] has the kind in its lower half; by the danger in the upper one others may set out after us at once. */
    fun take(star: Int, date: Int, pay: Int, extra: Int, seed: Int) {
        words.client(words.clients).let {
            it.put16(PAY, pay)
            it.put16(KIND, extra)
            it.put32(STAR, star)
            it.put32(DATE, date)
            it.put32(WHO, seed)
        }
        words.clients++
        val danger = DANGERS + 4 * (extra ushr 9 and 15)
        val chance = tables.u16(danger)
        if (chance != 0 && state.dice.raw() and 0xFFFF <= chance) {
            for (sort in HUNTERS[tables.u16(danger + 2)].orEmpty()) traffic.pursuer(sort, seed)
        }
    }

    fun remove(n: Int) {
        words.dropClient(n, count)
        words.clients--
    }

    /** The client who is this person, if there is one. */
    fun find(seed: Int): Int? = (0..<count).firstOrNull { words.client(it).i32(WHO) == seed }

    private fun isLate(client: Listed) = client.u8(MARKS) and REMINDED != 0
    private fun isForTheForces(client: Listed) = client.u8(MARKS) and MILITARY != 0
    private fun isHere(client: Listed) = client.i32(STAR) == state.here.star
    private fun isParcel(client: Listed) = client.u8(KIND) == A_PARCEL

    private fun says(text: Int, seed: Int) = state.say(text, values = Values(c = seed), sender = state.names.of(A_PERSON, seed))
    private fun listChanges() = state.events(CHANGED, state.ship)

    /** el2m14:23b0, each day: who has waited too long says so once, one of them a day. ORIGINAL BUG: then nobody hears that the list has changed. */
    fun remind() {
        if (world.state == Doing.JUMPING) return
        state.notes.hasFired = false
        state.notes.hasAttacked = false
        for (k in 0..<count) {
            val client = words.client(k)
            if (world.day.toUInt() <= client.i32(DATE).toUInt() || isLate(client)) continue
            client.put8(MARKS, client.u8(MARKS) or REMINDED)
            val seed = client.i32(WHO)
            if (seed == 0) return
            career.reputation -= 2
            if (isForTheForces(client)) return
            says(WAITS, seed)
            if (world.state == Doing.BERTHED || world.state == Doing.IN_BERTH) words.settleSoon()
            return
        }
        listChanges()
    }

    /** el2m14:2493: the first who is here, or who has had enough. No: there is none. */
    fun settleOne(): Boolean {
        for (k in 0..<count) {
            val client = words.client(k)
            if (isLate(client)) {
                if (!isForTheForces(client)) career.reputation -= 2 else if (!isHere(client)) continue
                tooLate(k)
            } else if (isHere(client)) arrives(k) else continue
            return true
        }
        return false
    }

    /**
     * el2m14:24bd to 25be. ORIGINAL BUGS: whose a military parcel was is read from the wrong byte, so the Federation is always the one that
     * minds; and of a passenger's cabins two too few become free.
     */
    private fun tooLate(k: Int) {
        val client = words.client(k)
        val seed = client.i32(WHO)
        if (seed == 0) {
            val side = if (client.u8(KIND) and 0x40 != 0) Ranks.EMPIRE else Ranks.FEDERATION
            ranks.promote(side, -3)
            ranks.from(side, NEVER_CAME)
        } else {
            if (!isParcel(client)) state.hold.passengers += 1 - (client.u8(KIND) shr 2)
            says(LEAVES, if (isParcel(client)) seed.rotateRight(8) else seed)
        }
        remove(k)
        listChanges()
    }

    /** el2m14:25c1. */
    private fun arrives(k: Int) {
        val client = words.client(k)
        val pay = client.u16(PAY)
        val extra = client.u16(KIND)
        val seed = client.i32(WHO)
        val isParcel = isParcel(client)
        val kind = extra and 0xFF
        remove(k)
        fun leaves() { if (!isParcel) state.hold.passengers -= (kind shr 2) + 1 }
        if (extra shr 8 and 0x1F == CANNOT_PAY) {
            leaves()
            says(NO_MONEY, seed)
        } else {
            career.money += 10 * pay
            if (seed != 0) {
                if (career.reputation < BEST_NAME) career.reputation++
                leaves()
                says(if (isParcel) THANKS_FOR_PARCEL else if (kind != 0) THANKS_FROM_ALL else THANKS, seed)
            } else {
                val side = if (extra and FOR_THE_EMPIRE != 0) Ranks.EMPIRE else Ranks.FEDERATION
                ranks.promote(side, 2, tables.u8((if (side == Ranks.EMPIRE) IMPERIAL_MEDALS else FEDERAL_MEDALS) + (extra shr 8 and 3)).toByte().toInt())
                ranks.from(side, WELL_DONE)
            }
        }
        listChanges()
    }

    companion object {
        private const val MOST = 0x3B

        /** The places in an entry. The kind is the number of cabins, less one, times 4, or [A_PARCEL]. */
        const val PAY = 0
        const val KIND = 2
        const val STAR = 4
        const val DATE = 8
        const val WHO = 12
        const val A_PARCEL = 0x1C
        /** The upper half of the kind, and its bits. */
        const val MARKS = 3
        private const val MILITARY = 0x20
        const val REMINDED = 0x80
        const val FOR_THE_FORCES = 0x2000
        const val FOR_THE_EMPIRE = 0x4000
        const val CANNOT_PAY = 0x12

        /** The list has changed. */
        internal const val CHANGED = 0x19
        internal const val A_PERSON = 3

        private const val BEST_NAME = 5
        private const val DANGERS = 0x1103
        private val HUNTERS = mapOf(0x18C5 to listOf(1), 0x18E4 to listOf(3, 3), 0x18FF to listOf(2, 2, 2), 0x192D to listOf(4))
        private const val FEDERAL_MEDALS = 0x11D1
        private const val IMPERIAL_MEDALS = 0x11D4
        private const val THANKS = 0x9C2E
        private const val THANKS_FROM_ALL = 0x9C2F
        private const val WELL_DONE = 0x9C30
        private const val THANKS_FOR_PARCEL = 0x9C31
        private const val NO_MONEY = 0x9C32
        private const val WAITS = 0x9C33
        private const val LEAVES = 0x9C34
        private const val NEVER_CAME = 0x9C35
    }
}
