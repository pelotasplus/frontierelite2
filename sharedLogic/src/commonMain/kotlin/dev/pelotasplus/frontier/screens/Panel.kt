package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.rules.ships.Reach
import dev.pelotasplus.frontier.rules.travel.TimeControl
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values

/** The panel below the view: time, buttons, the scanner or the weapons, and three needles (el2m04, el2m03:3de5 and 3f55). */
class Panel(private val state: State, private val write: Writer, private val scanner: Scanner, private val reach: Reach) {
    private val code = state.program["el2m04"]
    private val view = state.program["el2m03"]
    private val world = state.world
    private val cockpit = state.cockpit
    private val ink = code.u8(0xA8)

    /** All of it, as at the start of a flight and on coming back from a map (el2m03:0cf6, 0d60). */
    fun whole(on: Framebuffer) {
        write.picture(0x50, 0, TOP, on)
        write.picture(0x54, 0, TOP + 1, on)
        clock(on)
        date(on)
        world.titled = true
        middle(on)
        controls(on)
    }

    /** The same for each picture, whatever changed: in the middle is what stands there, a message when there is one. */
    fun again(said: Said?, on: Framebuffer) {
        write.picture(0x50, 0, TOP, on)
        write.picture(0x54, 0, TOP + 1, on)
        clock(on)
        when {
            said != null -> message(said, on)
            cockpit.areWeaponsShown -> {
                plain(on)
                arms(on)
            }
            else -> empty(on)
        }
        controls(on)
    }

    /** The button of the pace, or that of the pause. */
    fun pace(picture: Int, on: Framebuffer) = write.picture(picture, 0, PACES, on)

    /** The places of the weapons, while they are shown (el2m03:3f55). */
    fun arms(): List<Area> = List(8) { 7 - it }.filter { state.ship.u8(PYLONS + it) != 0 }
        .map { Area.around(view.u16(0x7B6 + 4 * it), view.u16(0x7B8 + 4 * it), FIRST_PYLON + it, 7) } + readAreas(view, 0x756)

    /** The panel beside a page of this [name]. What stands in the middle comes over it. */
    fun beside(name: Int, on: Framebuffer) {
        write.picture(0x50, 0, TOP, on)
        write.picture(0x54, 0, TOP + 1, on)
        viewButton(on)
        clock(on)
        empty(on)
        write.picture(0x51, 0x100, TOP, on)
        doing(name, on)
    }

    /** The middle without anything, for the scanner. */
    fun empty(on: Framebuffer) {
        write.picture(0x4E, 0x40, TOP, on)
        date(on)
    }

    /** An empty middle, for what is written there. */
    fun plain(on: Framebuffer) {
        write.picture(0x4F, 0x40, TOP, on)
        date(on)
    }

    /** The scanner's frame, or the weapons. */
    fun middle(on: Framebuffer) {
        val isArmed = cockpit.areWeaponsShown
        state.panel.isScannerOn = !isArmed
        write.picture(if (isArmed) 0x4F else 0x4E, 0x40, TOP, on)
        date(on)
        if (isArmed) arms(on)
    }

    /** Entries 3 and 10 of el2m04, each pass: the scanner, the needles, and once a second the clock. */
    fun pass(on: Framebuffer) {
        if (!world.titled) return
        if (state.panel.isScannerOn) scanner.draw(on)
        needles(on)
        if ((world.clock - state.time.thoughtAt).toUInt() < TimeControl.THINKS_EACH.toUInt()) return
        write.picture(0x53, 0, TOP + 1, on)
        clock(on)
        if (world.drawn < 0x80) needles(on)
    }

    /** el2m04:0282: fuel, the heat of the gun, and that of the hull. */
    fun needles(on: Framebuffer) {
        val ship = state.ship
        write.picture(0x55, 0xEA, TOP + 1, on)
        needle((ship.tank ushr 16) * code.u16(0xDD + 2 * ship.drive) ushr 8 and 0xFFFF, 0xFB, code.u8(0xAA), on)
        needle(ship.heat, 0x100, code.u8(0xA6), on)
        needle(cockpit.heat, 0x105, ink, on)
    }

    private fun needle(value: Int, x: Int, colour: Int, on: Framebuffer) {
        val across = value * 15 ushr 16
        val up = value * 10 ushr 16
        for (at in x..x + 1) on.line(at, 0xB1, at - across, 0xB1 - up, colour)
    }

    private fun clock(on: Framebuffer) = write.text(0x3010, Values(a = world.clock), 1, TOP + 1, on, ink, false)
    private fun date(on: Framebuffer) = write.text(0x300D, Values(a = world.day), 0x20, TOP + 1, on, ink, false)

    /** What the ship does, and below it the view or the page, by the number of its [name]. */
    fun doing(name: Int, on: Framebuffer) {
        val now = if (cockpit.isEngineOff) 0x8619 else when (world.state) {
            Doing.AUTOPILOT -> 0x8618
            Doing.IN_BERTH -> 0x8617
            Doing.BERTHED -> 0x8616
            Doing.LANDED -> 0x8615
            Doing.LIFTING -> 0x8614
            else -> 0x8613
        }
        write.text(0x861F, Values(a = now, b = name), 0x10B, TOP + 1, on, ink, false)
    }

    /** el2m03:3de5: how the ship flies, the view, and the buttons on both sides. */
    fun controls(on: Framebuffer) {
        if (!cockpit.isOpen) return
        val now = world.state
        write.picture(0x51, 0x100, TOP, on)
        doing(VIEW_NAMES + world.look, on)
        needles(on)
        write.picture(0x2C, 0x100, BUTTONS, on)
        if (cockpit.areNamesShown) write.picture(0x2D, 0x130, BUTTONS, on)
        if (cockpit.areWheelsUp) write.picture(0x32, 0x120, BUTTONS, on)
        if (state.panel.jumpChosen != 0 && now <= Doing.CLEARED && state.notes.isHigh && reach.measure(state.ship, state.goal.away).isPossible) {
            write.picture(0x48, 0x110, BUTTONS, on)
        }
        viewButton(on)
        val flying = when {
            now == Doing.AUTOPILOT || now == Doing.LIFTING -> return
            now >= Doing.AT_REST -> if (cockpit.mayGo != 0) 0x31 else 0x49
            now >= Doing.IN_DOCK -> 0x30
            !cockpit.isEngineOff -> 0x2F
            world.target != 0 && state.ship.fitted ushr AUTOPILOT and 1 != 0 -> 0x2E
            else -> return
        }
        write.picture(flying, 0x100, BUTTONS, on)
    }

    /** The button of the view, on the left; it stays while a page is open. */
    fun viewButton(on: Framebuffer) = write.picture(
        when (world.look) {
            Look.AHEAD -> 0x33
            Look.REAR -> 0x34
            Look.OUTSIDE -> 0x35
            else -> 0x4A
        }, 0, BUTTONS, on,
    )

    /** el2m03:3f55: guns, missiles and what else is fitted, in place of the scanner. */
    fun arms(on: Framebuffer) {
        val ship = state.ship
        for (n in 7 downTo 0) {
            val kind = ship.u8(PYLONS + n)
            if (kind != 0) write.picture(view.u16(0x79E + 2 * (2 * (kind and 7) + (n and 1))), view.u16(0x7B6 + 4 * n) - 8, view.u16(0x7B8 + 4 * n) - 7, on)
        }
        val armed = cockpit.armed
        val kind = if (armed != 0) ship.u8(PYLONS - 1 + armed) else 0
        if (kind == 0) cockpit.armed = 0
        val name = if (kind != 0) 0x8629 + (kind and 7) else 0x8628
        write.text(0x8627, Values(a = name), 0x78, 0xAC, on, state.panel.ink(PanelWords.WEAPONS).toInt() and 0xFF, false, 0x64)
        write.picture(0x40, 0x60, 0xBA, on)
        if (kind != 0) write.picture(0x41, 0x90, BUTTONS, on)
        val fitted = ship.fitted
        if (fitted and 0x880000 != 0) write.picture(if (fitted and 0x800000 != 0) 0x43 else 0x42, 0x80, BUTTONS, on)
        for ((bit, number, x) in FITTED) if (fitted ushr bit and 1 != 0) write.picture(number, x, BUTTONS, on)
        if (state.notes.machinesAboard != 0 && world.state == Doing.LANDED) write.picture(0x4C, 0xC0, BUTTONS, on)
        if (state.notes.isMachineNear) write.picture(0x4D, 0xC0, BUTTONS, on)
    }

    /** el2m12:0e8b: what somebody says to us, in the middle of the panel. */
    fun message(said: Said, on: Framebuffer) {
        val inks = state.panel
        for (n in 0..2) inks.setTextInk(2 + n, inks.ink(PanelWords.RED + n))
        plain(on)
        val kind = said.kind
        val values = said.values
        fun ink(n: Int) = inks.ink(n).toInt() and 0xFF
        if (kind < 0) return write.text(said.text, values, 0x59, TOP + 2, on, ink(PanelWords.PLAIN), false, 0x92)
        write.picture(if ((values.c ?: 0) and 1 != 0) 0x69 else 0x68, 0x59, TOP + 1, on)
        when (kind and 6) {
            2 -> write.picture(0x6A, 0x58, TOP + 1, on)
            6 -> write.picture(0x6B, 0x58, TOP + 1, on)
        }
        val isNamed = kind and 1 != 0
        // ORIGINAL BUG: the number of the text takes the place of the lower half of its first value.
        val all = if (isNamed) values else Values((values.a ?: 0) and 0xFFFF.inv() or said.text, values.b, values.c, values.e, Argument(0, said.sender))
        write.text(if (isNamed) said.text else MESSAGE_FROM, all, 0x74, TOP + 2, on, ink(PanelWords.SPOKEN), false, 0x82)
    }

    companion object {
        const val TOP = 0xA8
        const val BUTTONS = 0xBC
        private const val PACES = 0xB3
        private const val FIRST_PYLON = 0x10
        const val VIEW_NAMES = 0x861A
        private const val MESSAGE_FROM = 0x9900
        private const val PYLONS = 0xAC
        private const val AUTOPILOT = 0x15
        /** A bit of what is fitted, its picture, and where that stands. */
        private val FITTED = listOf(
            Triple(0x16, 0x45, 0xB0), Triple(0x1B, 0x44, 0x70), Triple(0x1A, 0x46, 0xD0), Triple(0x18, 0x47, 0x60), Triple(0x02, 0x4B, 0xC0),
        )
    }
}
