package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Guns

/** el2m03:1fd5: the trigger is asked once for each picture, whatever screen is open. */
class Trigger(private val state: State, private val guns: Guns) {
    private val isPulled get() =
        state.cockpit.isHeld(Cockpit.SPACE) || state.devices.isStickFiring || state.devices.isLeftDown && state.devices.isRightDown

    /** The gun of this view; from outside the one ahead. */
    fun pass() {
        if (state.loop.hasNoKeys || state.world.state == Doing.BERTHED || !isPulled) return
        guns.fire(state.ship, if (state.world.look == Look.OUTSIDE) 0 else state.world.look)
    }
}
