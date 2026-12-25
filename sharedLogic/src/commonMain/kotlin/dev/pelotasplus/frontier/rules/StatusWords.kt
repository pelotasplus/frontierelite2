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

    /** DS:4c1d: a passenger or parcel, 0 to 59, and DS:50e3: a hand, 0 to 19. */
    fun client(n: Int) = Listed(bytes, 0x4C1D + 0x10 * n)
    fun hand(n: Int) = Listed(bytes, 0x50E3 + 6 * n)

    companion object {
        const val MOST_CLIENTS = 60
        const val MOST_HANDS = 20
    }
}

/** One entry of a list, by the places inside it. */
class Listed(bytes: ByteArray, private val start: Int) {
    private val all = Bytes(bytes)

    fun u8(at: Int) = all.u8(start + at)
    fun u16(at: Int) = all.u16(start + at)
    fun i32(at: Int) = all.i32(start + at)
    fun text(at: Int) = all.untilZero(start + at)
}
