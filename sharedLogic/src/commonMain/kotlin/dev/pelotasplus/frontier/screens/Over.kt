package dev.pelotasplus.frontier.screens

import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.model.MIDDLE_X
import dev.pelotasplus.frontier.draw.model.MIDDLE_Y
import dev.pelotasplus.frontier.draw.model.Projection
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.model.turn
import dev.pelotasplus.frontier.draw.paint.Clip
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Look
import dev.pelotasplus.frontier.draw.view.near
import dev.pelotasplus.frontier.draw.view.place
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.s16
import dev.pelotasplus.frontier.rules.*
import dev.pelotasplus.frontier.screens.Writer.Companion.WHITE
import dev.pelotasplus.frontier.screens.Writer.Companion.part
import dev.pelotasplus.frontier.texts.Argument
import dev.pelotasplus.frontier.texts.Values
import kotlin.math.abs

/** What is written and drawn over the finished view (entry 4 of el2m03, 32e9). */
class Over(private val state: State, private val write: Writer) {
    private val code = state.program["el2m03"]
    private val world = state.world
    private val cockpit = state.cockpit
    private val numbers = state.numbers
    private val projection = Projection(state.program)
    private val clip = Clip()

    fun draw(on: Framebuffer) {
        target(on)
        val look = world.look
        if (look != Look.OUTSIDE) {
            if (state.ship.u8(GUNS + look) != 0) for (at in CROSS.indices step 4) on.line(CROSS[at], CROSS[at + 1], CROSS[at + 2], CROSS[at + 3], WHITE)
            if (look == Look.AHEAD) heading()?.let { (x, y) ->
                for (at in 0x1C1..<0x1E1 step 8) on.line(x + code.s16(at), y + code.s16(at + 2), x + code.s16(at + 4), y + code.s16(at + 6), WHITE)
            }
            if (look >= Look.LEFT) {
                write.text(0x8636, Values(a = 0xE10 * s16(world.turretAcross) shr 16, b = -0xE10 * s16(world.turretUp) shr 16), 0x0A, 0x4C, on)
            }
        }
        speed(on)
        if (cockpit.areNamesShown) names(on)
        ownState(on)
        scanned(on)
        cloud(on)
    }

    // ---------------------------------------------------------- where we fly to

    /** el2m03:330e: where the ship flies to, in the view ahead; null when that is behind it or too near to an edge. */
    private fun heading(): Pair<Int, Int>? {
        val (x, y, z) = state.ship.speed
        val shift = fit(x, y, z)
        val way = turn(s16(x shr shift), s16(y shr shift), s16(z shr shift), state.ship.axes)
        val ahead = s16(way[2] + 0xFF)
        if (ahead < 0x40) return null
        projection.of(way[0], way[1], ahead)
        val across = s16(projection.x + MIDDLE_X)
        val down = s16(MIDDLE_Y - projection.y)
        return if (across in 0x0E..0x131 && down in 0x0E..0x99) across to down else null
    }

    private fun speed(on: Framebuffer) {
        val (x, y, z) = state.ship.speed
        val shift = fit(x, y, z)
        val length = numbers.length(s16(x shr shift), s16(y shr shift), s16(z shr shift)).toLong() shl shift
        val around = state.ship.parent
        val height = cockpit.height
        val isNear = height >= 0 && height / 1000 <= HIGHEST
        // One text on: without what is set.
        val isFree = cockpit.isEngineOff || world.state == Doing.AUTOPILOT
        val number = (if (isNear) 0x8622 else 0x8620) + if (isFree) 1 else 0
        val name = if (around != 0) state.things[around].name else ByteArray(0)
        write.text(number, Values(cockpit.speedSet, minOf(length, 0x7FFFFFFF).toInt(), if (isNear) height / 1000 else null, Argument(0, name)), 2, 0x9E, on)
    }

    // ------------------------------------------------------------- the target

    /** el2m03:3839: from the thing to the ship; halving rounds down, so the other way round is not always the same. */
    private fun distance(thing: SpaceObject): Num {
        world.place(thing)
        val place = world.near(state.ship, thing)
        val shift = fit(place[0], place[1], place[2])
        fun part(n: Int) = s16((place[n] shr shift).toInt())
        return numbers.norm(Num(numbers.length(part(0), part(1), part(2)), shift))
    }

    /** el2m03:37ec. */
    private fun target(on: Framebuffer) {
        val number = world.target
        if (number == 0) return
        if (state.things[number].flag and ALIVE == 0) {
            world.target = 0
            return
        }
        val colour = world.colours.shade(world.targetEntry and 0xFF)
        val chosen = state.things[number]
        val thing = if (chosen.u8(TOO_FAR) != 0 && chosen.traits and Trait.STATION != 0) state.things[chosen.parent] else chosen
        val away = distance(thing)
        var x = thing.s16(ON_SCREEN)
        var y = thing.s16(ON_SCREEN + 2)
        val has = state.preferences
        if (world.look != Look.OUTSIDE && has.hasSquares && (has.hasSquaresOnShips || !state.isShip(thing.model))) {
            val wide = (-away.mantissa and 0x7FF shr 5) + 0x40
            for (size in intArrayOf(wide, wide shr 1, wide shr 2)) square(s16(x - 1), y, size, colour, on)
        }
        val isFar = away.exponent > KILOMETRES
        val value = if (isFar) away.mantissa * 0xEB54L shr (KILOMETRES + 0x18 - away.exponent and 0x3F) else away.mantissa * 0xD1D0L shr KILOMETRES - away.exponent
        var text = if (isFar) 0x8605 else 0x8604
        if (x in 0..<0x138 && y in 0..<0x9C) {
            x -= 4
            y -= 4
        }
        if (x !in -4..<0x134 || y !in 0..<0x98) {
            if (world.clock and 0x8000 != 0) return
            val side = when {
                x != -0x8000 -> (if (x > MIDDLE_X) 0x72F else 0x729) + if (y > MIDDLE_Y) 0x0C else 0
                thing.u8(TOO_FAR) != 0 -> 0x741
                else -> 0x723
            }
            text += code.u16(side) - 0x8604
            x = code.u16(side + 2)
            y = code.u16(side + 4)
        }
        write.text(text, Values(a = value.toInt()), x, y, on, colour, false)
    }

    /** el2m03:3cdb: a square about a point between the target and the middle of the view. */
    private fun square(atX: Int, atY: Int, size: Int, colour: Int, on: Framebuffer) {
        val rest = 0x7F - size
        val x = s16(atX * rest + MIDDLE_X * size ushr 7)
        val y = s16(atY * rest + MIDDLE_Y * size ushr 7)
        val left = s16(x - size)
        val right = s16(x + size)
        val top = s16(y - size)
        val bottom = s16(y + size)
        cut(left, top, right, top, colour, on)
        cut(right, top, right, s16(bottom + 1), colour, on)
        cut(right, bottom, left, bottom, colour, on)
        cut(left, bottom, left, top, colour, on)
    }

    private fun isInside(x: Int, y: Int) = x in 0..<Canvas.WIDTH && y in 0..<Canvas.HEIGHT

    /** main:c532: what of a line lies in the view. One whose second end had to be moved is drawn from that end. */
    private fun cut(x1: Int, y1: Int, x2: Int, y2: Int, colour: Int, on: Framebuffer) {
        var x = x1
        var y = y1
        if (!isInside(x, y)) {
            clip.move(x, y, x2, y2)
            x = clip.x
            y = clip.y
            if (!isInside(x, y)) return
        }
        if (isInside(x2, y2)) return on.line(x, y, x2, y2, colour)
        clip.move(x2, y2, x, y)
        if (isInside(clip.x, clip.y)) on.line(clip.x, clip.y, x, y, colour)
    }

    /** el2m03:35d6: what the scanner tells of the target. */
    private fun scanned(on: Framebuffer) {
        val number = world.target
        val thing = state.things[number]
        if (!cockpit.isTargetScanned || !state.ship.has(SCANNER) || number == 0 || thing.model > LAST_SCANNED || !state.isShip(thing.model)) return
        val left = thing.shield
        val full = thing.shieldMost
        val hasShield = full != 0
        val values = Values(
            a = if (hasShield) part(100 * left, full) else null, b = if (hasShield) 100 * left ushr 6 else null, c = part(0xFA * thing.hull, state.mass(thing.model)),
            d = Argument(code.u16(0x7D6 + 2 * thing.drive)), e = Argument(state.flightWord(thing.model, 0x0E)),
        )
        write.text(if (hasShield) 0x8625 else 0x8626, values, 0xEB, 1, on)
        if (thing.has(0x18)) write.text(0x862F, values, 0xEB, 0x33, on)
        if (thing.has(0x1A)) write.text(0x9890, values, 0xEB, 0x3D, on)
        if (thing.owner == HUNTED && thing.bounty != 0 && world.clock and 0x8000 == 0) write.text(0x8634, Values(c = thing.bounty), 0xEB, 0x47, on)
    }

    private fun SpaceObject.has(bit: Int) = fitted ushr bit and 1 != 0

    /** el2m03:3756: of a cloud of hyperspace the star, the day and the mass of the ship. */
    private fun cloud(on: Framebuffer) {
        val number = world.target
        val thing = state.things[number]
        if (!cockpit.isCloudRead || !state.ship.has(CLOUD_READER) || number == 0 || thing.model != CLOUD) return
        // ORIGINAL BUG: the model is read from a wrong place, twice the number of the cloud + 0bah from the start of the segment.
        val model = state.wordOf(0, 2 * number + 0xBA - FIRST_THING)
        val kind = s16(thing.door)
        val values = Values(thing.nextStar, thing.i32(0x7E), thing.i32(0x82), Argument(s16(state.massOfAny(model))))
        write.text(if (kind < 0) 0x8631 else if (kind != 0) 0x8632 else 0x8630, values, 0xE1, 1, on)
    }

    // ------------------------------------------------------------------ names

    /** main:0d3b and el2m03:3acf. */
    private fun names(on: Framebuffer) {
        for (n in state.things.indices.reversed()) {
            val thing = state.things[n]
            if (thing.flag and SEEN != ALIVE) continue
            val atX = thing.s16(ON_SCREEN)
            val atY = thing.s16(ON_SCREEN + 2)
            if (atY - 4 and 0xFFFF >= 0x9F || atX + 3 and 0xFFFF >= 0x13C || thing.u8(TOO_FAR) != 0) continue
            val x = s16(atX + 3)
            val y = s16(atY - 4)
            if (thing.mover == A_BODY) {
                // Not beside the one that it goes around.
                if (thing.parent != 0) {
                    val near = state.things[thing.parent]
                    if (abs(s16(near.s16(ON_SCREEN) - x)) + abs(s16(near.s16(ON_SCREEN + 2) - y)) < 10) continue
                }
            } else if (thing.u8(FARNESS) > 0x11 || thing.model == CLOUD) continue
            write.text(thing.name, x + 1, y, on)
        }
    }

    private fun ownState(on: Framebuffer) {
        val ship = state.ship
        if (ship.shield != ship.shieldMost) write.text(0x8624, Values(a = part(100 * ship.shield, ship.shieldMost)), 2, 1, on)
        if (cockpit.hullShownFor != 0) write.text(0x8638, Values(a = part(0xFA * ship.hull, state.mass(ship.model))), 2, 0x0B, on)
    }

    private companion object {
        val CROSS = intArrayOf(0x91, 0x54, 0x99, 0x54, 0xAF, 0x54, 0xA7, 0x54, 0xA0, 0x45, 0xA0, 0x4D, 0xA0, 0x63, 0xA0, 0x5B)
        const val GUNS = 0xA8
        const val HIGHEST = 60_000
        const val ALIVE = 8
        const val SEEN = 0x28
        /** Set by the drawing: by how much a thing is too far to be seen, how far it is, and where it is on the screen. */
        const val TOO_FAR = 0x60
        const val FARNESS = 0x5F
        const val ON_SCREEN = 0x6E
        /** From exponent 1eh on in units of the Earth's orbit. */
        const val KILOMETRES = 0x1D
        const val SCANNER = 0x16
        const val CLOUD_READER = 0x18
        const val CLOUD = 0xBA
        const val LAST_SCANNED = 0x58
        const val HUNTED = 0xFB
        const val FIRST_THING = 0x78
    }
}
