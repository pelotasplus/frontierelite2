package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.draw.model.turn
import dev.pelotasplus.frontier.galaxy.SpaceObject
import kotlin.reflect.KProperty

/** Names over the bytes of a thing, for the rules: `var SpaceObject.push by shorts(0x8C, 3)`. */
internal class U8Of(private val at: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = of.u8(at)
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: Int) = of.put8(at, value)
}

internal class U16Of(private val at: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = of.u16(at)
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: Int) = of.put16(at, value)
}

internal class S16Of(private val at: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = of.s16(at)
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: Int) = of.put16(at, value)
}

internal class I32Of(private val at: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = of.i32(at)
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: Int) = of.put32(at, value)
}

internal class I64Of(private val at: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = (of.i32(at + 4).toLong() shl 32) or of.i32(at).toUInt().toLong()
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: Long) {
        of.put32(at, value.toInt())
        of.put32(at + 4, (value shr 32).toInt())
    }
}

internal class ShortsOf(private val at: Int, private val count: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = of.s16s(at, count)
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: IntArray) = of.put16s(at, value)
}

internal class IntsOf(private val at: Int, private val count: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = IntArray(count) { of.i32(at + 4 * it) }
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: IntArray) = value.forEachIndexed { i, v -> of.put32(at + 4 * i, v) }
}

/** How often it still turns before its axes are made square. */
internal var SpaceObject.wear by U8Of(0x12)
/** For which pass the place among the stars, and the turn, were found; 0 for none. */
internal var SpaceObject.placedAt by U8Of(0x13)
internal var SpaceObject.turnedAt by U8Of(0x5C)
internal var SpaceObject.space by U8Of(0x44)
/** Not 0: along the axes of the thing around it, which turn. */
internal var SpaceObject.turning by U8Of(0x45)
internal var SpaceObject.puffs by U16Of(0x58)
internal var SpaceObject.kind by U16Of(0x5A)
internal var SpaceObject.number by U8Of(0x5D)
/** The module that moves it: 1 bodies, 3 the player, 11 other ships, 17 mining machines. */
internal var SpaceObject.mover by U8Of(0x5E)
/** The power of two of its distance from the eye. */
internal var SpaceObject.farness by S8Of(0x5F)
/** How many passes it sits out after each, and how many are left. */
internal var SpaceObject.rests by U8Of(0x60)
internal var SpaceObject.restsLeft by U8Of(0x61)
internal var SpaceObject.speed by IntsOf(0x62, 3)
/** How far its door is open, or its wheels are down: ffffh is all the way. */
internal var SpaceObject.door by U16Of(0x74)
/** The seed of its name, and of its looks. */
internal var SpaceObject.seed by I32Of(0x76)
/** The time it was moved to. */
internal var SpaceObject.time by I64Of(0x7E)
/** How far it still has to turn: nose up, roll, nose to the side. */
internal var SpaceObject.turnLeft by ShortsOf(0x86, 3)
internal var SpaceObject.push by ShortsOf(0x8C, 3)
/** What its engines can give: down and up for each axis. */
internal var SpaceObject.pushes by ShortsOf(0x92, 6)
/** What is fitted, a bit each, and what of it broke. */
internal var SpaceObject.fitted by I32Of(0x9E)
internal var SpaceObject.broken by I32Of(0xA2)
internal var SpaceObject.drive by U8Of(0xA6)
internal var SpaceObject.reachExponent by S16Of(0xB0)
internal var SpaceObject.shield by U16Of(0xB4)
internal var SpaceObject.shieldMost by U16Of(0xB6)
internal var SpaceObject.hull by U16Of(0xB8)
/** 16 bits of the speed below its own. */
internal var SpaceObject.fine by ShortsOf(0xC0, 3)
internal var SpaceObject.speedWanted by IntsOf(0xC6, 3)
/** What it flies to now, what it is at, and what it flies to in the end. */
internal var SpaceObject.goal by U8Of(0xD2)
internal var SpaceObject.order by U8Of(0xD3)
internal var SpaceObject.goalInTheEnd by U8Of(0xD4)
internal var SpaceObject.agility by S8Of(0xD5)
/** Beside the goal, in units of 1,024 mm. */
internal var SpaceObject.aim by ShortsOf(0xD6, 3)
/** The way to the goal, and the power of two it is to be taken with. */
internal var SpaceObject.way by ShortsOf(0xDC, 3)
internal var SpaceObject.wayExponent by S16Of(0xE2)
internal var SpaceObject.turnWanted by ShortsOf(0xE4, 3)
/** Who it belongs to: ffh the player, fbh hunted, and others. */
internal var SpaceObject.owner by U8Of(0xEC)
internal var SpaceObject.tank by I32Of(0xF2)
/** How long before its axes may change again. */
internal var SpaceObject.turningWait by U16Of(0x116)
internal var SpaceObject.traits by U8Of(0x118)
/** Clocks of 8 bits: to the next look for a nearer body, how long it smokes, and to the next look ahead. */
internal var SpaceObject.lookIn by U8Of(0x119)
internal var SpaceObject.smokes by U8Of(0x11A)
internal var SpaceObject.lookAheadIn by U8Of(0x11C)

internal class S8Of(private val at: Int) {
    operator fun getValue(of: SpaceObject, name: KProperty<*>) = of.u8(at).toByte().toInt()
    operator fun setValue(of: SpaceObject, name: KProperty<*>, value: Int) = of.put8(at, value)
}

/** Bits of [traits]. */
internal object Trait {
    const val STATION = 0x10
    const val ON_THE_GROUND = 0x20
    /** It is flown into. */
    const val INSIDE = 0x40
    /** It has sides, not only a radius. */
    const val HULL = 0x80
}

internal const val A_BODY = 1
internal const val ANOTHERS = 0x0B

/** The columns of the nine words that say how a thing lies. */
internal const val RIGHT = 0
internal const val UP = 1
internal const val AHEAD = 2

internal fun SpaceObject.column(n: Int) = IntArray(3) { s16(2 * n + 6 * it) }
internal fun SpaceObject.putColumn(n: Int, v: IntArray) = v.forEachIndexed { i, part -> put16(2 * n + 6 * i, part) }

/** Along its own right, up and ahead. */
internal fun SpaceObject.own(v: IntArray) = turn(v[0], v[1], v[2], axes)

internal fun dot(a: IntArray, b: IntArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
internal fun sum(a: IntArray, b: IntArray) = IntArray(3) { a[it] + b[it] }
internal fun difference(a: IntArray, b: IntArray) = IntArray(3) { a[it] - b[it] }
