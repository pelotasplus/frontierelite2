package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.galaxy.StarSystem
import kotlin.reflect.KProperty

/** What our ship carries, in tonnes. */
class Hold(data: Fields) {
    /** DS:20a7: of each of the 31 goods. */
    val goods = data.words(0x20A7, 31)
    /** DS:2097: how much there is room for, and DS:209b: how much is in. */
    var room by data.u16(0x2097)
    var used by data.u16(0x209B)
    /** DS:2099: all of them, and DS:209d: how many are taken. */
    var cabins by data.u16(0x2099)
    var passengers by data.u16(0x209D)

    fun add(good: Int, tonnes: Int) { goods[good] += tonnes }

    /** el2m03:0c7e. */
    fun empty(room: Int) {
        this.room = room
        used = 0
        passengers = 0
        cabins = 0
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
    /** What is known of the people here, as [dev.pelotasplus.frontier.galaxy.Known] has it: DS:2239 how many, from 0 to 9, 2241 the same as finer steps, 223b how hard life is. */
    var people by data.u16(0x2239)
    var population by data.s16(0x2241)
    var hardship by data.u16(0x223B)
    var pirates by data.s16(0x223D)
    var trade by data.s16(0x223F)
    var police by data.s16(0x4613)
    /** DS:2131: the slot of the nearest settlement. */
    var town by data.u8(0x2131)
    /** DS:4615: how many stations are in space. */
    var stations by data.u16(0x4615)
}

/** What the maker of systems leaves behind: the counts of the system it made last. */
class SystemWords(private val data: Fields) {
    /** DS:2021: what its dice ended with. */
    val dice = data.longs(0x2021, 2)
    /** DS:204d: how many ports there are. */
    var ports by data.u8(COUNTS + SIZE - 2)
    /** DS:204e: how many of them are in space. */
    val stations by data.u8(COUNTS + SIZE - 1)

    /** DS:202d: some of the counts stay as they were, so the maker wants to know them. */
    fun kept(): ByteArray = data.bytes.copyOfRange(COUNTS, COUNTS + SIZE)

    fun keep(system: StarSystem) {
        system.state.copyInto(data.bytes, COUNTS)
        system.dice?.let { (a, b) ->
            dice[0] = a
            dice[1] = b
        }
    }

    private companion object {
        const val COUNTS = 0x202D
        const val SIZE = 34
    }
}

/** The star that is chosen for a jump. */
class Goal(data: Fields) {
    var star by data.i32(0x2189)
    /** DS:2169: its place, as in [Here]. */
    var x by data.i32(0x2169)
    var y by data.i32(0x216D)
    var z by data.i32(0x2171)
    /** DS:2179: how far it is, in hundredths of a light year, and DS:2195: how many tonnes of fuel that takes; the top bit when there are not so many. */
    var away by data.i32(0x2179)
    var needs by data.u16(0x2195)
    var variant by data.u8(0x2177)
    var kind by data.u8(0x2178)
    var seed by data.i32(0x2181)
    var mass by data.i32(0x2185)
    var description by data.u16(0x218D)
    var story by data.u16(0x218F)
    var population by data.u8(0x2192)
}

/** A jump that is on its way, and the map of the orbits after it. */
class Travel(data: Fields) {
    /** DS:53a1 and 2101: how far, and to which star. */
    var distance by data.u16(0x53A1)
    var towards by data.i32(0x2101)
    /** DS:2211 and 2204: how far the map of the orbits looks, and at which body. */
    var orbitMapAway by data.i32(0x2211)
    var orbitMapBody by data.u8(0x2204)
}

/** What the law has against us. */
class Law(data: Fields) {
    /** DS:4b63, in tenths of a credit. */
    var fine by data.i32(0x4B63)
    /** DS:201b: 0 once a wrong word of the manual was given, for good. */
    var trust by data.i32(0x201B)
    /** Two wrong letters, and too few right ones since. */
    val isTrustLost get() = trust.toUInt() <= 0x55553u
    /** DS:0413: whether the police are to come, and DS:0414: whether they are out. */
    var isPoliceCalled by data.bit(0x413, 0)
    var policeOut by data.u8(0x414)
    /** DS:2243: whose system this is, and DS:5175: what each of the others still has against us. */
    var allegiance by data.u16(0x2243)
    val fines = data.longs(0x5175, 3)
    /** DS:20e7: the points that each has noted against us. */
    val records = data.words(0x20E7, 3)
    /** DS:2016: the letter that the policeman waits for, 0 for none, and the word it is of. In the original that lies on the stack, and no save has it. */
    var letter by data.u8(0x2016)
    var question: Question? = null
    /** DS:219e: no once we are to be taken away for wrong letters; some advertisements are changed by it. */
    var isBelieved by data.flag(0x219E)
}

/** DS:2056: what the player was told already, or is not to be told now. */
class Notes(data: Fields) {
    var isTankEmpty by data.bit(0x2056, 0)
    var isWarnedOfWheels by data.bit(0x2056, 1)
    var hasFired by data.bit(0x2056, 2)
    var hasAttacked by data.bit(0x2056, 3)
    /** A mining machine stands beside us. */
    var isMachineNear by data.bit(0x2056, 4)
    /** DS:539b: which thing that is. */
    var machineNear by data.u8(0x539B)
    /** DS:5191: how many of our mining machines we carry. */
    var machinesAboard by data.u16(0x5191)
    /** High enough for a jump. */
    var isHigh by data.bit(0x2056, 6)
    var isPushing by data.bit(0x2056, 7)
    /** DS:4651: somebody fights us. */
    var isInAFight by data.bit(0x4651, 1)
}

/** DS:2247: the places to dock at in this system, 18 at most, and behind them one more record that all others share. */
class PortList(private val bytes: ByteArray) {
    var count by Fields(bytes).u16(0x2247)

    fun at(n: Int) = Port(bytes, FIRST + SIZE * n)
    fun slot(n: Int) = at(n).slot

    /** All that are in the list. */
    val all get() = List(count) { at(it) }

    companion object {
        const val MOST = 18
        const val SIZE = 0x1DA
        const val FIRST = 0x224D
    }
}

/** One of them, a view of its bytes from [at] on. */
class Port(private val bytes: ByteArray, val at: Int) {
    // Behind what we keep of the original's memory is nothing. Only a count that is no count leads there.
    internal fun u8(place: Int) = if (at + place < bytes.size) bytes[at + place].toInt() and 0xFF else 0
    internal fun u16(place: Int) = u8(place) or (u8(place + 1) shl 8)
    internal fun i32(place: Int) = u16(place) or (u16(place + 2) shl 16)
    internal fun put8(place: Int, value: Int) { if (at + place < bytes.size) bytes[at + place] = value.toByte() }
    internal fun put16(place: Int, value: Int) { put8(place, value); put8(place + 1, value shr 8) }
    internal fun put32(place: Int, value: Int) { put16(place, value); put16(place + 2, value shr 16) }

    /** The thing it is. */
    var slot by Byte8(0x7C)
    /** Which of the rare advertisements it has already; and bit 4 in space. */
    var marks by Byte8(0x7D)
    var adverts by Word16(0x19E)
    var shipsForSale by Word16(0x1D8)

    fun stock(good: Int) = u16(4 * good).toShort().toInt()
    fun price(good: Int) = u16(4 * good + 2).toShort().toInt()
    fun trades(good: Int, price: Int, stock: Int) {
        put16(4 * good + 2, price)
        put16(4 * good, stock)
    }

    private class Byte8(private val place: Int) {
        operator fun getValue(of: Port, name: KProperty<*>) = of.u8(place)
        operator fun setValue(of: Port, name: KProperty<*>, value: Int) = of.put8(place, value)
    }

    private class Word16(private val place: Int) {
        operator fun getValue(of: Port, name: KProperty<*>) = of.u16(place)
        operator fun setValue(of: Port, name: KProperty<*>, value: Int) = of.put16(place, value)
    }

    companion object {
        const val IN_SPACE = 0x10
    }
}

/** DS:4fe1: the contracts the player has. */
class Contracts(private val bytes: ByteArray) {
    private val fields = Fields(bytes)
    var count by fields.s16(0x4FE1)

    /** The registration of the ship it is about, the first word above the second. */
    fun plate(n: Int): Int = (0..3).fold(0) { sum, k -> sum or (bytes[at(n) + 6 + k].toInt() and 0xFF shl 8 * k) }

    /** One of them, 0 to 5. */
    operator fun get(n: Int) = Listed(bytes, at(n))

    /** Whether it is to bomb this [base] of the system of this [star]. */
    fun wantsBombed(n: Int, star: Int, base: Int): Boolean {
        val at = at(n)
        return bytes[at].toInt() and 0x0F in TO_BOMB && (0..3).all { bytes[at + 2 + it] == (star ushr 8 * it).toByte() } && base != 0 && bytes[at + 0x0E] == base.toByte()
    }

    fun end(n: Int, how: Int) { bytes[at(n) + 1] = how.toByte() }

    /** It goes, and those behind it move up. */
    fun drop(n: Int) {
        count--
        Listed.drop(n, count, ::get, SIZE)
    }

    private fun at(n: Int) = FIRST + SIZE * n

    companion object {
        const val MOST = 6
        /** Where the name of the place is. */
        const val PLACE = 0x12
        private const val FIRST = 0x4FE3
        private val TO_BOMB = 5..6
        private const val SIZE = 0x2A
    }
}
