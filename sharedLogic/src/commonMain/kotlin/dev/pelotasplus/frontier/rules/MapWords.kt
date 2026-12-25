package dev.pelotasplus.frontier.rules

import dev.pelotasplus.frontier.data.Fields
import dev.pelotasplus.frontier.numbers.Num

/** Where the star map and the galactic map look, and what they show. */
class MapWords(data: Fields) {
    /** DS:2147 and 214b: the middle, 65,536 to a square, and DS:214f: from how far the stars are seen. */
    var x by data.i32(0x2147)
    var y by data.i32(0x214B)
    var away by data.i32(0x214F)
    /** DS:215b: the grid, the routes, the stalks and the names of regions, a bit each. */
    var shown by data.u16(0x215B)
    /** DS:2198: 1 while the switches for these stand in place of the buttons. */
    var isChoosing by data.u8(0x2198)
    /** DS:2199: how many squares are one point of the galactic map, and DS:2197: how many finer pictures of it are still to come. */
    var zoom by data.u16(0x2199)
    var coarseness by data.u8(0x2197)
    /** DS:202f: how many bodies the system has that was made last. */
    var majorBodies by data.u8(0x202F)

    companion object {
        /** For [PanelWords.openMap]. */
        const val STARS = 0xFFFF
        const val SYSTEM = 1
        const val GALAXY = 2
    }
}

/** The map of the orbits. */
class OrbitWords(data: Fields) {
    /** DS:03c4. */
    var open by data.u16(0x3C4)
    /** DS:2203. */
    var isTargeting by data.bit(0x2203, 0)
    var hasNoNames by data.bit(0x2203, 1)
    var hasNoOrbits by data.bit(0x2203, 2)
    var isChoosing by data.bit(0x2203, 3)
    /** It is the system we are in. */
    var isHere by data.bit(0x2203, 4)
    /** DS:21e3: the slot of what is in the middle. */
    var middle by data.u8(0x21E3)
    /** DS:2205 and 2207: how far away the camera is. */
    private var size by data.s16(0x2205)
    private var exponent by data.s16(0x2207)
    var away: Num
        get() = Num(size, exponent)
        set(value) {
            size = value.mantissa
            exponent = value.exponent
        }
    /** The same as one number, as [Travel.orbitMapAway] keeps it. */
    var awayBits: Int
        get() = (exponent shl 16) or (size and 0xFFFF)
        set(value) {
            size = value
            exponent = value shr 16
        }
    /** DS:2209: the time that is looked at. */
    var time by data.i64(0x2209)

    /** Another system is looked at than ours. */
    fun clear() {
        isTargeting = false
        hasNoNames = false
        hasNoOrbits = false
        isChoosing = false
        isHere = false
    }
}
