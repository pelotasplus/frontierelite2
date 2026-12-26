package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.rules.Doing
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.desk.Desk
import dev.pelotasplus.frontier.rules.desk.Radio
import dev.pelotasplus.frontier.rules.own.Capsule
import dev.pelotasplus.frontier.rules.own.Jumps
import dev.pelotasplus.frontier.rules.ships.Reach
import dev.pelotasplus.frontier.rules.trade.Days
import dev.pelotasplus.frontier.rules.trade.Market
import dev.pelotasplus.frontier.rules.travel.Traffic

/** Slot 0048: something happened, and the modules hear of it in their order. */
class Events(
    private val state: State, private val reach: Reach, private val jumps: Jumps, private val market: Market, private val traffic: Traffic, private val days: Days,
    private val desk: Desk, private val radio: Radio, private val capsule: Capsule,
) {
    /** What the open page about ourselves shows has changed. */
    var changes: () -> Unit = {}

    /** Somebody was taken to prison. */
    var isOver = false

    fun send(number: Int, about: SpaceObject) {
        if (number == DOCKED) capsule.comesHome()
        when (number) {
            LOAD_CHANGED, TONNE_CAME, HIT -> reach.lookAgain()
            THROWN_OUT -> if (about === state.ship) reach.lookAgain()
            LEAVES -> with(state) {
                here.x = goal.x
                here.y = goal.y
                here.z = goal.z
                panel.toChoose = 0xFF
                goal.needs = 0
                goal.away = 0
            }
            TIME_IS_UP -> if (state.world.state == Doing.JUMPING) jumps.arrive()
            NEW_SYSTEM -> market.arrive()
            NEW_DAY -> market.newDay()
        }
        traffic.event(number)
        // UNTIL STEP 6: contracts, wages and mining machines hear of nothing. There are none.
        when (number) {
            DOCKED -> {
                desk.arrives()
                radio.close()
                days.docked()
                days.search()
            }
            NEW_DAY -> {
                if (days.newDay(desk::newNight)) isOver = true
                // el2m14:23b0: on another day a shot is a new offence. In a jump no day is noticed.
                if (state.world.state != Doing.JUMPING) {
                    state.notes.hasFired = false
                    state.notes.hasAttacked = false
                }
            }
            LIST_CHANGED -> desk.changes()
            LEAVES -> {
                state.law.policeOut = 0
                state.law.isPoliceCalled = false
            }
            THROWN_OUT -> state.offences(LITTER, null)
        }
        if (number == TONNE_CAME || number == HIT || number == LIST_CHANGED) changes()
    }

    companion object {
        const val LEAVES = 1
        const val NEW_SYSTEM = 2
        const val DOCKED = 5
        const val NEW_DAY = 0x0F
        const val NEW_WEEK = 0x10
        const val THROWN_OUT = 0x11
        const val LOAD_CHANGED = 0x12
        const val TIME_IS_UP = 0x15
        const val TONNE_CAME = 0x16
        const val HIT = 0x17
        const val LIST_CHANGED = 0x19
        private const val LITTER = 8
    }
}
