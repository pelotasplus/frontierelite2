package dev.pelotasplus.frontier.rules.careers

import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.StatusWords

/** When which of our agreements is looked at (el2m14, entries 2 and 10). */
class Careers(private val roster: Roster, private val crew: Crew, private val missions: Missions, private val state: State) {
    private val words = state.status

    /** el2m14:1d80. */
    fun event(number: Int) {
        when (number) {
            A_NEW_SYSTEM -> missions.appear()
            DOCKED -> if (words.clients != 0 || state.contracts.count != 0) words.settleSoon()
            A_DAY -> roster.remind()
            A_WEEK -> crew.payDay()
        }
    }

    /** el2m14:2479, after docking: one thing after the other, with ten calls between two of them. */
    fun settle() {
        if (--words.settlesIn >= 0) return
        if (words.clients in 1..<0x8000) words.settlesIn = StatusWords.BETWEEN_TWO
        if (roster.settleOne()) return
        missions.settle()
        words.isSettling = false
    }

    private companion object {
        const val A_NEW_SYSTEM = 2
        const val DOCKED = 5
        const val A_DAY = 0x0F
        const val A_WEEK = 0x10
    }
}
