package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Fields

/** What the pages about ourselves remember and show (el2m14). */
class StatusWords(data: Fields) {
    /** DS:040c: whether one is open. */
    private var openMark by data.u8(0x40C)
    var isOpen: Boolean
        get() = openMark != 0
        set(value) { openMark = if (value) 1 else 0 }
    /** DS:4fdd and 4c1c: the page that is seen, and the one that the key opens next. */
    var page by data.u8(0x4FDD)
    var next by data.u8(0x4C1C)
    /** DS:4bff: how many passengers and parcels there are, and DS:515b: the wages that are owed. */
    var clients by data.u16(0x4BFF)
    var wagesOwed by data.i32(0x515B)
    /** DS:516f: a bit for each kind of offence, for the others, the Empire and the Federation. */
    val offences = data.words(0x516F, 3)

    private val bytes = data.bytes

    /** DS:4c1d: a passenger or parcel, 0 to 58, and DS:50e3: a hand, 0 to 19. */
    fun client(n: Int) = Listed(bytes, 0x4C1D + 0x10 * n)
    fun hand(n: Int) = Listed(bytes, 0x50E3 + 6 * n)

    /** The entry [n] of [count] goes, and those behind it move up. */
    fun dropClient(n: Int, count: Int) = Listed.drop(n, count, ::client, 0x10)
    fun dropHand(n: Int, count: Int) = Listed.drop(n, count, ::hand, 6)

    /** DS:040b: whether we have arrived with clients or contracts that are still to be looked at, and DS:4c1b: how many calls until the next of them. */
    var isSettling by data.bit(0x40B, 0)
    var settlesIn by data.s8(0x4C1B)

    /** DS:4fde: the thing that was found last by the name in a contract. */
    var found by data.u8(0x4FDE)

    fun settleSoon() {
        isSettling = true
        settlesIn = BETWEEN_TWO
    }

    companion object {
        const val MOST_CLIENTS = 59
        const val MOST_HANDS = 20
        const val BETWEEN_TWO = 10
    }
}

/** One entry of a list, by the places inside it. */
class Listed(private val bytes: ByteArray, private val start: Int) {
    private val all = Bytes(bytes)

    fun u8(at: Int) = all.u8(start + at)
    fun u16(at: Int) = all.u16(start + at)
    fun i32(at: Int) = all.i32(start + at)
    fun text(at: Int) = all.untilZero(start + at)

    internal fun put8(at: Int, value: Int) { bytes[start + at] = value.toByte() }
    internal fun put16(at: Int, value: Int) { put8(at, value); put8(at + 1, value shr 8) }
    internal fun put32(at: Int, value: Int) { put16(at, value); put16(at + 2, value shr 16) }
    internal fun put(at: Int, value: ByteArray) { value.copyInto(bytes, start + at) }

    internal companion object {
        /** All [size] bytes of each entry behind [n] move one up; also of the one behind the last, as the original does it. */
        fun drop(n: Int, count: Int, entry: (Int) -> Listed, size: Int) {
            for (k in n..<count) entry(k + 1).let { from -> from.bytes.copyInto(from.bytes, entry(k).start, from.start, from.start + size) }
        }
    }
}
