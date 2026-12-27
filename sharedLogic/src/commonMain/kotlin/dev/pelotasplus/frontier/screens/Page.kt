package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.galaxy.Leftovers
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.State
import dev.pelotasplus.frontier.rules.own.Middle
import kotlin.math.abs

/** A place to click, borders included: the key that a click there stands for. */
class Area(val left: Int, val top: Int, val right: Int, val bottom: Int, val code: Int) {
    fun holds(x: Int, y: Int) = x in s16(left)..s16(right) && y in s16(top)..s16(bottom)

    companion object {
        /** main:d970: a box around a point. */
        fun around(x: Int, y: Int, code: Int, wide: Int, high: Int = wide) =
            Area(maxOf(s16(x - wide), 0), maxOf(s16(y - high), 0), x + wide and 0xFFFF, y + high and 0xFFFF, code)
    }
}

/** Slot 0078: the first one with this [code] goes. */
internal fun List<Area>.without(code: Int): List<Area> = indexOfFirst { it.code == code }.let { at -> if (at < 0) this else filterIndexed { n, _ -> n != at } }

/** Places of ten bytes each, up to ffffh. */
internal fun readAreas(data: Bytes, at: Int): List<Area> = generateSequence(at) { it + 10 }.takeWhile { data.u16(it) != 0xFFFF }
    .map { Area(data.u16(it), data.u16(it + 2), data.u16(it + 4), data.u16(it + 6), data.u16(it + 8)) }.toList()

/** What stands on the whole screen instead of the view from the ship. */
interface Page {
    fun open()
    fun close()

    /** One pass with a key, 0 for none. No: the key is for somebody else. */
    fun key(code: Int): Boolean
    fun draw(on: Framebuffer, leftovers: Leftovers = Leftovers.NONE)
    fun areas(): List<Area>

    /** Colours 80h to ffh of a flat page; null when it has those of the view. */
    val colours: ByteArray? get() = null
}

/** main:06ca: one screen at a time. The one before is told that it closes. */
class PageTurner(private val state: State) {
    private val closing = HashMap<Int, () -> Unit>()

    init {
        whenClosed(Middle.VIEW) {
            state.cockpit.scene = 0x7F
            state.cockpit.isLive = false
        }
    }

    fun whenClosed(module: Int, what: () -> Unit) { closing[module] = what }

    fun to(module: Int) {
        val before = state.panel.screen
        state.panel.screen = module
        closing[before]?.invoke()
    }
}

/** main:0d3b, slot 0004: those that stand on the screen, from the last one down. */
internal fun onTheScreen(things: Array<SpaceObject>): Sequence<SpaceObject> = (things.size - 1 downTo 0).asSequence().map { things[it] }.filter {
    it.flag and 0x28 == 8 && (it.screenY - 4 and 0xFFFF) < 0x9F && (it.screenX + 3 and 0xFFFF) < 0x13C
}

/** Where the nearest of them stands, when that is within a finger's reach, else the point itself; of equals the first, which a click takes too. */
internal fun Sequence<SpaceObject>.nearest(x: Int, y: Int): Pair<Int, Int> {
    fun SpaceObject.away() = abs(screenX - x) + abs(screenY - y)
    val near = filter { it.away() <= FINGER_IN_A_VIEW }.minByOrNull { it.away() } ?: return x to y
    return maxOf(near.screenX, 0) to near.screenY
}

private const val FINGER_IN_A_VIEW = 16

/** Where a thing was drawn last. */
internal val SpaceObject.screenX get() = s16(0x6E)
internal val SpaceObject.screenY get() = s16(0x70)
