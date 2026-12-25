package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.data.modelHead

/** What every new object gets from its model (main:0a79). */
internal fun takeModel(program: Program, it: SpaceObject, model: Int) {
    val head = program.modelHead(model)
    it.put16(0x5A, model)
    for ((at, size) in listOf(0x10A to head.radius, 0x110 to head.secondRadius)) {
        val value = (size.toLong() shl 48) shr (0x3F - (head.exponent + 7))
        it.put32(at, value.toInt())
        it.put16(at + 4, (value shr 32).toInt())
    }
    for (at in intArrayOf(0x11D, 0x13, 0xF6)) it.put8(at, 0)
    it.put8(0x118, head.flags)
    it.put8(0x5F, 0xFF)
    head.controls?.let { c -> takeControls(program, it, c) }
}

/** For the models that can be flown, and one asteroid (main:0b48). */
private fun takeControls(program: Program, it: SpaceObject, c: IntArray) {
    val back = signed(-c[1])
    it.put16s(0x92, intArrayOf(back, c[1], back, c[1], c[0], c[1]))
    it.put8(0xD5, if (back >= 0x1329) 2 else if (back >= 0xAA5) 1 else 0)
    it.put8(0xA7, c[2])
    it.put16(0xB8, c[3] shl 2)
    var value = c[4]
    val kind = c[10]
    if (kind and 0x8000 != 0) {
        it.put8(0xA6, kind)
        value -= program["main"].u16(low(kind shl 1))
    }
    it.put16(0xEA, value)
    it.put32(0xB4, 0)
}
