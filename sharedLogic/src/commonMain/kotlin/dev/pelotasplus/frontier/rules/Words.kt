package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields

/** What our ship carries, in tonnes. */
class Hold(data: Fields) {
    /** DS:20a7: of each of the 31 goods. */
    val goods = data.words(0x20A7, 31)
    /** DS:2097: how much there is room for, and DS:209b: how much is in. */
    var room by data.u16(0x2097)
    var used by data.u16(0x209B)
    var freeCabins by data.u16(0x2099)
    var passengers by data.u16(0x209D)

    fun add(good: Int, tonnes: Int) { goods[good] += tonnes }

    /** el2m03:0c7e. */
    fun empty(room: Int) {
        this.room = room
        used = 0
        passengers = 0
        freeCabins = 0
        goods.fill(0)
    }

    companion object {
        const val MEAT = 4
        const val FERTILIZER = 9
        const val ANIMALS = 11
        const val SLAVES = 12
        const val HYDROGEN = 19
        const val MILITARY_FUEL = 20
        const val RADIOACTIVE = 29
        const val RUBBISH = 30
    }
}

/** Where we are among the stars. */
class Here(data: Fields) {
    /** DS:208b: the number of the star, and of the three before it. */
    var star by data.i32(0x208B)
    var before by data.i32(0x20FD)
    var before2 by data.i32(0x20F9)
    var before3 by data.i32(0x20F5)
    /** DS:215d: the place, 65,536 to a square of the map. */
    var x by data.i32(0x215D)
    var y by data.i32(0x2161)
    var z by data.i32(0x2165)
    /** DS:2241: how many live here, as a power of two and more. */
    var people by data.s16(0x2241)
}

/** What the law has against us. */
class Law(data: Fields) {
    /** DS:4b63, in tenths of a credit. */
    var fine by data.i32(0x4B63)
    /** DS:201b: 0 once a wrong word of the manual was given, for good. */
    var trust by data.i32(0x201B)
    /** DS:0413: whether the police are to come, and DS:0414: whether they are out. */
    var isPoliceCalled by data.bit(0x413, 0)
    var policeOut by data.u8(0x414)
    /** DS:2243: whose system this is, and DS:5175: what each of the others still has against us. */
    var allegiance by data.u16(0x2243)
    val fines = data.longs(0x5175, 3)
}

/** DS:2056: what the player was told already, or is not to be told now. */
class Notes(data: Fields) {
    var isTankEmpty by data.bit(0x2056, 0)
    var isWarnedOfWheels by data.bit(0x2056, 1)
    var hasFired by data.bit(0x2056, 2)
    var hasAttacked by data.bit(0x2056, 3)
    /** A mining machine stands beside us. */
    var isMachineNear by data.bit(0x2056, 4)
    /** High enough for a jump. */
    var isHigh by data.bit(0x2056, 6)
    var isPushing by data.bit(0x2056, 7)
    /** DS:4651: somebody fights us. */
    var isInAFight by data.bit(0x4651, 1)
}

/** DS:2247: the places to dock at in this system. */
class PortList(private val bytes: ByteArray) {
    private val fields = Fields(bytes)
    var count by fields.u16(0x2247)

    fun at(n: Int) = FIRST + SIZE * n
    fun slot(n: Int) = bytes[at(n) + SLOT].toInt() and 0xFF

    companion object {
        const val SIZE = 0x1DA
        private const val FIRST = 0x224D
        private const val SLOT = 0x7C
    }
}

/** DS:4fe1: the contracts the player has. */
class Contracts(private val bytes: ByteArray) {
    private val fields = Fields(bytes)
    var count by fields.s16(0x4FE1)

    /** The registration of the ship it is about, the first word above the second. */
    fun plate(n: Int): Int = (0..3).fold(0) { sum, k -> sum or (bytes[at(n) + 6 + k].toInt() and 0xFF shl 8 * k) }

    fun end(n: Int, how: Int) { bytes[at(n) + 1] = how.toByte() }

    private fun at(n: Int) = FIRST + SIZE * n

    private companion object {
        const val FIRST = 0x4FE3
        const val SIZE = 0x2A
    }
}
