package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.model.high
import dev.pelotasplus.frontier.draw.model.turn
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers

/** A vector with each row of a matrix, twice the sum: from the axes of a thing to those around it. */
internal fun spread(axes: IntArray, x: Int, y: Int, z: Int) = IntArray(3) { k -> axes[3 * k] * x + axes[3 * k + 1] * y + axes[3 * k + 2] * z shl 1 }

internal fun spread(axes: IntArray, v: IntArray): IntArray = spread(axes, v[0], v[1], v[2]).also { for (k in 0..2) it[k] = it[k] shr 16 }

/** The other way round: along the own axes of a thing. */
internal fun turn(v: IntArray, axes: IntArray): IntArray = turn(v[0], v[1], v[2], axes)

internal operator fun LongArray.plus(b: LongArray) = LongArray(3) { this[it] + b[it] }
internal operator fun LongArray.minus(b: LongArray) = LongArray(3) { this[it] - b[it] }

private fun long(v: IntArray, shift: Int) = LongArray(3) { (v[it].toLong() shl 32) shr maxOf(0x30 - shift, 0) }

/** A place along the axes of [around], given along the axes that thing itself is given in: code2:4760. */
internal fun outwards(around: SpaceObject, place: LongArray): LongArray {
    val shift = fit(place[0], place[1], place[2])
    return long(spread(around.axes, s16((place[0] shr shift).toInt()), s16((place[1] shr shift).toInt()), s16((place[2] shr shift).toInt())), shift)
}

/** The other way round, code2:4b1f. */
internal fun inwards(around: SpaceObject, place: LongArray): LongArray {
    val shift = fit(place[0], place[1], place[2])
    val v = IntArray(3) { s16((place[it] shr shift).toInt()) }
    val m = around.axes
    return long(IntArray(3) { k -> v[0] * m[k] + v[1] * m[k + 3] + v[2] * m[k + 6] shl 1 }, shift)
}

/** Slot 00cc: where a thing is among the stars; kept in it for the rest of the pass. */
internal fun World.place(thing: SpaceObject): LongArray {
    val out = when {
        thing.parent == 0 -> thing.place
        thing.u8(0x13) == stamp and 0xFF -> return thing.places(0x14)
        else -> {
            val around = things[thing.parent]
            place(around) + if (thing.turns) outwards(around, thing.place) else thing.place
        }
    }
    thing.putPlaces(0x14, out)
    thing.put8(0x13, stamp)
    return out
}

/** Slot 00d0: how a thing lies among the stars that turns with the one around it. */
internal fun World.turned(thing: SpaceObject): IntArray {
    if (thing.u8(0x5C) != stamp and 0xFF) {
        val around = things[thing.parent].axes
        val own = thing.axes
        for (k in 0..2) thing.put16s(0x46 + 6 * k, turn(around[3 * k], around[3 * k + 1], around[3 * k + 2], own))
        thing.put8(0x5C, stamp)
    }
    return thing.s16s(0x46, 9)
}

/** Slot 00d4: the place of a thing from the camera. The [eye] knows its place among the stars already. */
internal fun World.near(thing: SpaceObject, eye: SpaceObject): LongArray = when {
    thing.parent == eye.parent && thing.turns == eye.turns -> thing.place - eye.place
    thing.parent != eye.parent && thing.u8(0x5D) == eye.parent -> LongArray(3) - eye.place
    else -> place(thing) - eye.places(0x14)
}

/** Slot 0318: two columns of a rotation turned into each other. */
internal fun Numbers.spin(axes: IntArray, one: Int, other: Int, angle: Int): IntArray {
    val s = sin(angle)
    val c = cos(angle)
    val out = axes.copyOf()
    for (k in 0..6 step 3) {
        val a = axes[k + one]
        val b = axes[k + other]
        out[k + one] = (b * s + a * c shl 1) shr 16
        out[k + other] = (b * c - a * s shl 1) shr 16
    }
    return out
}
