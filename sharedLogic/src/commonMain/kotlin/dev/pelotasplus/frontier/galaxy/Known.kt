package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Program

/** What the original knows of a system's people (el2m06:00a3). */
class Known(
    val number: StarNumber,
    /** From 0, none registered, to 9, more than ten billion. */
    val people: Int,
    /** 0 where nobody has been. */
    val population: Int,
    val pirates: Int,
    val police: Int,
    val trade: Int,
    /** Loaded, and never used. */
    val unused: Int,
    val government: Int,
    val allegiance: Int,
    /** How hard life is there. */
    val hardship: Int,
    /** For each of the 31 goods: bits 0 to 2 how much, bit 3 whether it is sold, bit 7 whether it is forbidden. */
    val goods: IntArray,
    /** Ships about: two numbers of four bits. */
    val traffic: Int,
    val description: Int,
    val story: Int,
)

/** Kinds of system for which nothing is written, by their distance from Sol. */
internal const val DEFAULTS = 7

internal fun readKnown(program: Program): List<Known> {
    val image = program["el2m06"]
    val out = ArrayList<Known>()
    var at = 0xA3
    while (out.size < DEFAULTS || image.i32(at) != 0) {
        val rule = image.u8(at + 10)
        out.add(
            Known(
                StarNumber(image.i32(at)), image.u8(at + 4), image.u8(at + 5), image.u8(at + 6), image.u8(at + 7), image.u8(at + 8), image.u8(at + 9),
                rule and 63, rule shr 6, image.u8(at + 11), IntArray(31) { image.u8(at + 12 + it) }, image.u8(at + 43), image.u16(at + 44), image.u16(at + 46),
            ),
        )
        at += 48
    }
    return out
}
