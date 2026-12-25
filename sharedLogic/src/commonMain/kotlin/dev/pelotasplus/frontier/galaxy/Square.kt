package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.numbers.s16
import kotlin.jvm.JvmInline

/** A square of the star map; the galaxy has 8,192 by 8,192, 8 light years wide. */
data class Square(val x: Int, val y: Int)

/** Sol's, which the map calls 0, 0. */
val SOL_SQUARE = Square(5912, 5412)

/** The original's number of a star: its square, and which star of it. */
@JvmInline
value class StarNumber(val bits: Int) {
    constructor(square: Square, n: Int) : this((square.y shl 19) or (square.x shl 6) or n)

    val square: Square get() = Square(bits ushr 6 and 0x1FFF, bits ushr 19)
    val n: Int get() = bits and 63
}

/** A star as its square has it. The top bit of [kind] is set where the system was made by hand; [variant] has the companions in its low bits. */
class Star(val across: Int, val down: Int, val deep: Int, val kind: Int, val variant: Int, val mark: Int)

/** Where a star is: 65,536 to a square. */
class Place(val x: Int, val y: Int, val z: Int)

/** Everything the original tells about a star (el2m02:2537). [description] and [story] are numbers of texts. */
class Facts(
    val number: StarNumber,
    val name: ByteArray,
    val kind: Int,
    val variant: Int,
    val place: Place,
    val seed: Int,
    val mass: Int,
    val description: Int,
    val story: Int,
    val population: Int,
) {
    val companions: Int get() = variant and 7
}

/** A name of a region on the galactic map, seen from [zoom] on; [text] is the number of its text. */
class MapLabel(val zoom: Int, val x: Int, val y: Int, val text: Int)

internal fun s8(value: Int): Int = value.toByte().toInt()
internal fun low(value: Int): Int = value and 0xFFFF
internal fun signed(value: Int): Int = s16(value)
