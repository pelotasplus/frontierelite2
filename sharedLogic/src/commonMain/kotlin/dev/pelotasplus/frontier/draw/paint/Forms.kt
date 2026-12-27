package dev.pelotasplus.frontier.draw.paint

/**
 * What a thing was made from, before anything was rounded to pixels: enough to draw it as fine as one likes. Places are x, y
 * and z before the camera, one after another, in parts of the original's unit: [FINER] bits more. They are not cut at the
 * edges of the view, nor where it begins before the eye. Who paints as the original does never looks at it.
 */
abstract class Form {
    companion object {
        const val FINER = 12
    }
}

/** A line, a surface whose corners go around, or the four points of a curve. */
class Corners(val places: LongArray) : Form()

/** A surface with an outline of any form. */
class Outline3D(val parts: List<Part>) : Form()

/** One piece of an outline: a line of two places, a curve of four, or a circle of a [radius] around one, whose axis is the [direction], 7fffh long. */
class Part(val kind: Int, val places: LongArray, val direction: IntArray? = null, val radius: Int = 0) {
    companion object {
        const val LINE = 0
        const val BEND = 1
        const val CIRCLE = 2
    }
}

/** A line that is [size] thick at its [thick] end and nothing at the other. */
class Spike(val thick: LongArray, val thin: LongArray, val size: Int) : Form()

/**
 * A ball, [across] wide at this [depth]; or one so near, [isNear], that its outline is wider than itself. [light] is where the
 * light comes from when it parts a bright half from a dark one.
 */
class Round(val middle: LongArray, val across: Int, val depth: Int, val isNear: Boolean, val light: IntArray?) : Form()

/** Many discs, [size] wide: on the screen when that [isFixed], else in space at the one [depth] that counts for all. */
class Rounds(val middles: LongArray, val size: Int, val depth: Int, val isFixed: Boolean) : Form()

/**
 * A tube from [one] to [two] along [axis], a direction of 7fffh. A [light] from beside parts what is seen of its side in two colours: the first is the one
 * at the edge that lies along [one] x [axis], as seen from the eye. [lids]: 1 for the end at [one], 2 for the other.
 * With [isWhole] the first colour has all of the side. [flat]: the same bits for ends that are drawn as if they faced us.
 */
class Tube(
    val one: LongArray, val two: LongArray, val axis: IntArray, val oneRadius: Int, val twoRadius: Int, val light: IntArray?, val lids: Int,
    val isWhole: Boolean = false, val flat: Int = 0,
) : Form()

/**
 * The place between [a] and [b] that is seen half way between them on the screen: nearer to the eye than the middle of the line.
 * When an end is nearer than [nearest], the half has no place, and gets that end's.
 */
internal fun half(a: LongArray, b: LongArray, nearest: Int): LongArray {
    val least = nearest.toLong() shl Form.FINER
    if (a[2] < least) return a.copyOf()
    if (b[2] < least) return b.copyOf()
    if (a[2] > b[2]) return half(b, a, nearest)
    // a + (b - a) * a.z / (a.z + b.z), from the nearer end; the depths are brought down so far that nothing passes 63 bits.
    var part = a[2]
    var whole = a[2] + b[2]
    while (part.countLeadingZeroBits() + whole.countLeadingZeroBits() < 66) {
        part = part shr 1
        whole = whole shr 1
    }
    return LongArray(3) { k ->
        val way = b[k] - a[k]
        a[k] + way / whole * part + way % whole * part / whole
    }
}
