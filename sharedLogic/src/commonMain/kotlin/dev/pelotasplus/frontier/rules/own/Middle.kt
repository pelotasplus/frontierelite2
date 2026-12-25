package dev.pelotasplus.frontier.rules.own

import dev.pelotasplus.frontier.rules.*

/** The middle of the panel (el2m04:014a): the scanner, or what one of two modules shows there, the weapons or a message. */
class Middle(private val state: State) {
    private val panel = state.panel

    /** Entry 7: a [module] shows something or goes away. Whoever was there before keeps the place and is told; when the other goes away it draws itself again. */
    fun ask(isShown: Boolean, module: Int) {
        val owner = panel.owner
        if (owner != 0 && owner != module) {
            if (isShown) isCovered(owner)
            else {
                panel.owner = 0
                if (comesBack(owner)) return
            }
        } else panel.owner = if (isShown) module else 0
        panel.isScannerOn = !isShown
    }

    private fun isCovered(module: Int) {
        when (module) {
            MESSAGES -> panel.isMessageHidden = true
            VIEW -> state.cockpit.areWeaponsShown = false
        }
    }

    /** Whether the module had something to show again. */
    private fun comesBack(module: Int): Boolean {
        when (module) {
            MAPS -> {
                if (panel.openMap == 0) return false
                panel.jumpChosen = 0
                panel.toChoose = 0xFF
            }
            MESSAGES -> if (panel.hasMessage) message() else return false
            else -> weapons()
        }
        return true
    }

    /** el2m12:0e8b: the message is drawn, unless we are gone. */
    internal fun message() {
        if (state.world.state == Doing.GONE) return
        panel.isMessageHidden = false
        ask(true, MESSAGES)
    }

    /** el2m03:3f55. */
    fun weapons() {
        ask(true, VIEW)
        state.cockpit.areWeaponsShown = true
    }

    /** el2m03:3f21. */
    fun scanner() {
        state.cockpit.areWeaponsShown = false
        ask(false, VIEW)
    }

    /** el2m03:3f43, when the view opens: as before. */
    fun asBefore() = if (state.cockpit.areWeaponsShown) weapons() else scanner()

    companion object {
        const val MAPS = 2
        const val VIEW = 3
        const val MESSAGES = 0x0C
    }
}
