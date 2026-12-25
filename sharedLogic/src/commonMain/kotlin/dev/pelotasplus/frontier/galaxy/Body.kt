package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.numbers.Num

/** One body of a system: names over the 64 bytes in which the original keeps it. */
class Body internal constructor(
    val bytes: ByteArray,
) {
    private val data = Bytes(bytes)
    private fun num(at: Int) = Num(data.s16(at), data.s16(at + 2))

    val mass: Num get() = num(0)

    /** Its name comes from it, and later its surface. */
    val seed: Int get() = data.i32(4)

    /** The place in the list, from 1, of what it goes around; 0 for nothing. */
    val parent: Int get() = data.u16(8)

    /** 0 the point between two stars, 46h a settlement on the ground; the text of a type is 8476h + type / 2. */
    val type: Int get() = data.u16(0x0A)
    val model: Int get() = data.u16(0x0C)

    /** How far it is from its parent, in mm. */
    val axis: Num get() = num(0x0E)

    /** Where in its orbit it starts; on the ground an angle. */
    val phase: Int get() = data.u16(0x12)

    /** Seconds for one orbit. */
    val period: Num get() = num(0x14)
    val light: Int get() = data.i32(0x18)
    val eccentricity: Int get() = data.u16(0x1C)
    val tilt: Int get() = data.u16(0x1E)

    /** In kelvin. */
    val temperature: Int get() = data.s16(0x20)
    val name: ByteArray get() = data.untilZero(0x22)

    /** 0 none, else 2 to the power of it - 1 turns a day. */
    val spin: Int get() = data.u8(0x3A)

    /** The tilt of the spin; for a settlement what its template says. */
    val lean: Int get() = data.u16(0x3E)

    internal companion object {
        const val SIZE = 64
        const val SETTLEMENT = 0x46
    }
}

/** The bodies around a star, each after its parent. [list] and [state] are the original's memory of it, [dice] what its dice ended with, if any were thrown. */
class StarSystem internal constructor(val list: ByteArray, val state: ByteArray, count: Int, val dice: IntArray?) {
    val bodies: List<Body> = List(count) { Body(list.copyOfRange(Body.SIZE * it, Body.SIZE * (it + 1))) }

    /** How many are neither settlements nor the point between two stars. */
    val majorBodies: Int get() = state[2].toInt() and 0xFF
}

/** Where a system comes from: what the galaxy says of its star. */
class Origin(val number: StarNumber, val seed: Int, val mass: Int, val population: Int, val companions: Int, val name: ByteArray)
