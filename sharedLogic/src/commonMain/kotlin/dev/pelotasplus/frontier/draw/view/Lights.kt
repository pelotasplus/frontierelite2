package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.draw.model.fit
import dev.pelotasplus.frontier.draw.model.share
import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers

private const val SHADES = 0x121C
private const val DOUBLE_STAR = 0x20

/** main:0e6e: where the light comes from, along the axes of the [eye]. */
internal fun World.lights(eye: SpaceObject, numbers: Numbers, main: Bytes) {
    place(eye)
    val way = if (s16(lightDue - 1) < 0) sun(eye, numbers, main) else fixedLight
    light = turn(way, eye.axes)
    if (eye.turns) lightInside = turn(way, turned(eye))
}

/** main:0fc7: the way of the light from the nearest sun, and its eight steps. Without a sun slot 72h stands for one. */
private fun World.sun(eye: SpaceObject, numbers: Numbers, main: Bytes): IntArray {
    var number = eye.parent
    while (number != 0 && things[number].u8(0x118) and 8 == 0) number = things[number].parent
    var sun = things[if (number == 0) things.size - 1 else number]
    if (sun.model == DOUBLE_STAR) sun = things.getOrElse(sun.u8(0x5D) - 1) { sun }
    val far = place(eye) - sun.places(0x14)
    val shift = fit(far[0], far[1], far[2])
    var way = IntArray(3) { s16((far[it] shr shift).toInt()) }
    val size = numbers.length(way[0], way[1], way[2]) * 0x8101 ushr 16
    if (size != 0) way = IntArray(3) { share(way[it] shl 14, size) }
    shades = IntArray(8) { main.u16(SHADES + 16 * (sun.u8(0x118) and 7) + 2 * it) }
    return way
}
