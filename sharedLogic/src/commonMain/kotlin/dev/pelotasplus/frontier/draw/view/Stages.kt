package dev.pelotasplus.frontier.draw.view

import dev.pelotasplus.frontier.draw.paint.s16
import dev.pelotasplus.frontier.galaxy.SpaceObject
import dev.pelotasplus.frontier.numbers.Numbers

private const val HALL = 0x120
private const val GATE = 0x122
private const val DOCK = 0x126
private const val CLOUDS = 0xBA
private const val WHOLE = 0xFFFF

/** One model of a docking or a start: how far, how it is turned, and how far its doors are, or -1. */
private class Scene(val model: Int, val distance: Int, val turn: Int, val doors: Int)

/** el2m03:2bb0 to 2d9d and 2f2d. */
private fun World.scenes(state: Int): List<Scene> {
    // el2m03:2b7b: what is left of the scene, never below 0.
    val t = maxOf(stageLeft - step, 0)
    val half = t shr 1 and WHOLE
    val quarter = t shr 2 and WHOLE
    val twice = t shl 1
    return when (state) {
        0x18 -> listOf(Scene(GATE, 0x30000, 0x8000, half))
        0x1C -> listOf(Scene(GATE, twice, 0x8000, 0))
        0x20 -> listOf(Scene(GATE, 0, quarter, quarter))
        0x24 -> listOf(Scene(GATE, 0, 0, half.inv() and WHOLE))
        0x28, 0x3C -> listOf(Scene(DOCK, 0, 0, WHOLE))
        0x2C -> listOf(Scene(DOCK, 0, 0, half), Scene(HALL, 0x2EA60, 0, -1))
        0x38 -> listOf(Scene(DOCK, 0, 0, half.inv() and WHOLE), Scene(HALL, 0x2EA60, 0, -1))
        0x30 -> listOf(Scene(HALL, twice, 0, twice and WHOLE))
        0x34 -> listOf(Scene(HALL, 0x2EA60 - twice, 0, twice and WHOLE))
        0x40 -> listOf(Scene(GATE, 0, 0, half))
        0x44 -> listOf(Scene(GATE, twice - 0x30000, 0, 0))
        else -> listOf(Scene(HALL, 0, 0, -1))
    }
}

/** A record on the stack: what the original does not write there keeps what was there. */
private fun standing(filling: Int, model: Int, z: Int, axes: IntArray) = SpaceObject(ByteArray(SpaceObject.SIZE) { filling.toByte() }, 0, 0).apply {
    put16s(0, axes)
    put32(0x14, 0)
    put32(0x18, 0)
    put32(0x1C, z)
    put16(0x5A, model)
}

internal fun ViewPass.docking(world: World, state: Int, numbers: Numbers, filling: Int) {
    val scenes = world.scenes(state)
    val station = world.station?.bytes ?: ByteArray(SpaceObject.SIZE)
    for (scene in scenes) {
        val record = standing(filling, scene.model, scene.distance, numbers.spun(0, scene.turn))
        station.copyInto(record.bytes, 0x76, 0x76, 0x7A)
        record.put8(0x7A, if (station[0x118].toInt() and 0x20 == 0) 1 else 0)
        if (scene.doors >= 0) record.put16(0x74, scene.doors)
        record.put16(0xF6, world.pad + 0x31 and 0xFF)
        if (scene.model == GATE) station.copyInto(record.bytes, 0xF6, 0xF6, 0x10A)
        ready(record, if (scene.model == scenes.last().model) Room.FOR_STAGE else Room.BEFORE_HALL)
    }
}

/** el2m03:2aaf: hyperspace, ahead or, from the rear window, behind. */
internal fun ViewPass.clouds(world: World, filling: Int) {
    val rear = world.look == Look.REAR
    // The original ends a jump before its way is used up.
    val left = maxOf(world.stageLeft - world.stepGone, 0)
    world.air = if (rear) 0x3B0303 else 0x03033B
    val record = standing(filling, CLOUDS, if (rear) world.jumpWhole - left else left, intArrayOf(0x7F00, 0, 0, 0, 0x7F00, 0, 0, 0, 0x7F00))
    record.put16(0x74, if (rear) WHOLE else 0)
    record.put16(0x7A, WHOLE)
    record.put16(0x7C, WHOLE)
    ready(record, Room.FOR_CLOUDS)
}

/** Whether the outside view may look up from under the ground. */
internal fun World.keepsAboveTheGround() {
    if (s16(outsideUp) < 0) outsideUp = 0
}
