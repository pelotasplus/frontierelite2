package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.texts.Values

/** The hands of our ship: who they are, and what they get each week, in tenths of a credit (el2m14). */
class Crew(private val state: State) {
    private val words = state.status
    private val cockpit = state.cockpit
    private val career = state.career
    private val count get() = s16(cockpit.hands)

    val isFull: Boolean get() = count >= s16(cockpit.handsWanted)

    fun hire(seed: Int, wage: Int) {
        words.hand(cockpit.hands).let {
            it.put32(0, seed)
            it.put16(WAGE, wage)
        }
        cockpit.hands++
    }

    /** el2m14:197d: only where one can walk away. Is he gone? */
    fun dismiss(n: Int): Boolean {
        if (state.world.state != Doing.BERTHED && state.world.state != Doing.IN_BERTH) {
            state.say(NOT_HERE)
            return false
        }
        val who = words.hand(n).i32(0)
        state.say(GOES, values = Values(c = who), sender = state.names.of(Roster.A_PERSON, who))
        words.dropHand(n, count)
        cockpit.hands--
        return true
    }

    /**
     * el2m14:1dfa, each week. What is not paid is owed, and is paid as soon as there is money at a pay day. ORIGINAL BUG, 1e68: money that is less
     * than the debt pays all of it.
     */
    fun payDay() {
        if (cockpit.hands == 0) return
        val due = (0..<cockpit.hands).sumOf { words.hand(it).u16(WAGE) }
        val money = career.money.toUInt()
        if (money < due.toUInt()) {
            career.money = 0
            words.wagesOwed += due - money.toInt()
        } else career.money -= due
        val owed = words.wagesOwed.toUInt()
        if (career.money != 0 && owed != 0u) {
            career.money = if (career.money.toUInt() > owed) career.money - owed.toInt() else 0
            words.wagesOwed = 0
        }
    }

    private companion object {
        const val WAGE = 4
        const val GOES = 0x9C19
        const val NOT_HERE = 0x9C1A
    }
}
