package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.paint.Art
import dev.pelotasplus.frontier.draw.view.near
import dev.pelotasplus.frontier.draw.view.place
import dev.pelotasplus.frontier.draw.view.turned
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*

/** What stands on the scanner for one thing: its foot at [x], [y], and how far it is above that, or below. */
data class Mark(val x: Int, val y: Int, val height: Int, val colour: Int)

/** The scanner in the middle of the panel (el2m04:035d and 0434). */
class Scanner(private val state: State, private val art: Art) {
    private val code = state.program["el2m04"]
    private val world = state.world

    /** Everything in reach, 33.5 km along each axis, in the order in which it is drawn. */
    fun marks(): List<Mark> {
        val ship = state.ship
        if (ship.turns) world.turned(ship)
        world.place(ship)
        return state.things.indices.reversed().mapNotNull { n ->
            val thing = state.things[n]
            val isBeside = thing.parent == ship.parent && thing.number != ship.number
            if (thing.flag and SEEN != ALIVE || thing.traits and Trait.ON_THE_GROUND != 0 || !isBeside && thing.number != ship.parent) null
            else mark(ship, thing)
        }
    }

    private fun mark(ship: SpaceObject, thing: SpaceObject): Mark? {
        val place = world.near(thing, ship)
        val shift = fit(place[0], place[1], place[2])
        if (shift > FARTHEST) return null
        val isTurned = ship.turns && !thing.turns && thing.number != ship.parent
        val axes = if (isTurned) ship.s16s(TURNED, 9) else ship.axes
        val v = IntArray(3) { s16((place[it] shr shift).toInt()) }
        val (right, above, ahead) = List(3) { k -> s16((v[0] * axes[k] + v[1] * axes[k + 3] + v[2] * axes[k + 6] shl 1) shr 0x22 - maxOf(shift, NEAREST)) }
        val height = above shr 2
        val x = right + 0x4E and 0xFFFF
        val y = 0xB4 - (ahead shr 3)
        if (height !in -0x12..0x12 || x >= 0x9C || y !in 0xA9..LOWEST) return null
        return Mark(x + 0x52, y, height, colour(thing.model))
    }

    /** el2m04:06b8: by mass, for what flies. */
    private fun colour(model: Int): Int {
        val mass = if (state.isShip(model)) state.mass(model) else HEAVY
        return code.u8(if (mass >= HEAVY) 0xA4 else code.u16(0xB9 + (mass shr 3 and 0xFE)))
    }

    fun draw(on: Framebuffer) {
        art.picture(PICTURE)?.let { on.picture(it, 0x50, 0xA8) }
        for (mark in marks()) stalk(mark, on)
    }

    /** main:de8b: a foot, a stem two pixels wide, and two rows beside its end. */
    private fun stalk(mark: Mark, on: Framebuffer) {
        val tip = mark.y - mark.height
        val isUp = mark.height >= 0
        val end = if (isUp) tip - 1 to tip else tip to tip + 1
        fun part(left: Int, top: Int, bottom: Int) {
            // While the view is open it is painted over what stands out above the panel.
            val from = if (state.cockpit.isOpen) top else maxOf(top, 0xA8)
            val to = minOf(bottom, LOWEST)
            if (from <= to) on.box(left, left + 1, from, to, mark.colour, sparing = !isUp)
        }
        part(mark.x - 1, minOf(mark.y, end.first), maxOf(mark.y, end.second))
        part(mark.x + 1, end.first, end.second)
    }

    private companion object {
        const val PICTURE = 0x52
        const val SEEN = 0x28
        const val ALIVE = 8
        const val TURNED = 0x46
        const val FARTHEST = 0x0C
        const val NEAREST = 9
        const val HEAVY = 0x12C
        const val LOWEST = 0xC6
    }
}
