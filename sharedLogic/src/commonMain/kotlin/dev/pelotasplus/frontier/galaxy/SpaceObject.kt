package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Bytes

/** Anything in space: names over the 286 bytes in which the original keeps it, and in which a saved game holds it. */
class SpaceObject(val bytes: ByteArray, val slot: Int, var flag: Int) {
    init {
        require(bytes.size == SIZE)
    }

    internal val data = Bytes(bytes)

    val name: ByteArray get() = data.untilZero(0xF6)
    val model: Int get() = data.u16(0x5A)

    /** The slot of what it is counted from. */
    val parent: Int get() = data.u8(0x44)

    /** Where it is from its parent, in mm. */
    var x: Long by Place(0)
    var y: Long by Place(1)
    var z: Long by Place(2)

    /** Where on its orbit: a turn is 2 to the power 64. */
    var angle: Long
        get() = long(0x90, 0x94)
        internal set(value) {
            put32(0x90, value.toInt())
            put32(0x94, (value shr 32).toInt())
        }

    /** How fast the angle grows. */
    val rate: Int get() = data.i32(0x98)

    private fun long(low: Int, high: Int) = (data.i32(high).toLong() shl 32) or data.i32(low).toUInt().toLong()

    /** The low halves of the three numbers stand together, then the high ones. */
    private inner class Place(private val part: Int) {
        operator fun getValue(of: SpaceObject, property: kotlin.reflect.KProperty<*>) = long(0x2C + 4 * part, 0x38 + 4 * part)
        operator fun setValue(of: SpaceObject, property: kotlin.reflect.KProperty<*>, value: Long) {
            put32(0x2C + 4 * part, value.toInt())
            put32(0x38 + 4 * part, (value shr 32).toInt())
        }
    }

    /** Whether it keeps its place and turn along the axes of its parent, which turns. */
    internal val turns: Boolean get() = data.u8(0x45) != 0

    /** How it lies: its right, up and ahead are the columns. */
    internal val axes: IntArray get() = s16s(0, 9)
    internal val place: LongArray get() = longArrayOf(x, y, z)

    internal fun copy() = SpaceObject(bytes.copyOf(), slot, flag)
    internal fun s16s(at: Int, count: Int) = IntArray(count) { data.s16(at + 2 * it) }
    internal fun u8(at: Int) = data.u8(at)
    internal fun u16(at: Int) = data.u16(at)
    internal fun s16(at: Int) = data.s16(at)
    internal fun i32(at: Int) = data.i32(at)
    internal fun put8(at: Int, value: Int) { bytes[at] = value.toByte() }
    internal fun put16(at: Int, value: Int) { put8(at, value); put8(at + 1, value shr 8) }
    internal fun put32(at: Int, value: Int) { put16(at, value); put16(at + 2, value shr 16) }
    internal fun places(at: Int) = LongArray(3) { long(at + 4 * it, at + 12 + 4 * it) }
    internal fun putPlaces(at: Int, place: LongArray) = place.forEachIndexed { i, v ->
        put32(at + 4 * i, v.toInt())
        put32(at + 12 + 4 * i, (v shr 32).toInt())
    }
    internal fun put16s(at: Int, values: IntArray) = values.forEachIndexed { i, v -> put16(at + 2 * i, v) }

    companion object {
        const val SIZE = 286
    }
}
