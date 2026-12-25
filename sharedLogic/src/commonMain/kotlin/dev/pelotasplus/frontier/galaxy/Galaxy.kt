package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.numbers.Dice
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Names
import dev.pelotasplus.frontier.texts.Texts
import kotlin.math.abs

/** Every star. Nothing of it is stored but a coarse picture of the galaxy and the stars near Sol; the rest is made from the square's numbers. */
class Galaxy(program: Program, private val numbers: Numbers, private val texts: Texts, private val names: Names) {
    private val map = program["el2m02"]
    private val cells = program["el2m19"]

    /** Squares with stars from a list. */
    val named: List<Square> = List(Names.SQUARES) { Square(map.u16(0xA2 + 4 * it), map.u16(0xA4 + 4 * it)) }

    /** What is known of systems: first the defaults by distance, then single systems. */
    val known: List<Known> = readKnown(program)
    private val byNumber = HashMap<Int, Known>().apply { for (one in known.drop(DEFAULTS)) if (one.number.bits !in this) put(one.number.bits, one) }

    val labels: List<MapLabel> = List(14) { i ->
        val at = 0x2056 + 8 * i
        MapLabel(map.u16(at), map.u16(at + 2), map.u16(at + 4), 0x8400 + map.u16(at + 6) / 2)
    }

    private val byName by lazy {
        val out = HashMap<String, StarNumber>()
        for (square in named) for (n in 0..<count(square)) {
            val name = names.star(square.x, square.y, n).decodeToString().trim().lowercase()
            if (name !in out) out[name] = StarNumber(square, n)
        }
        out
    }

    /** How full the galaxy is at a square, 16 bits (el2m02:3b34). A [zoom] above 1 smooths the grain. */
    fun density(x: Int, y: Int, zoom: Int = 1): Int {
        if (x !in 0..<SIZE || y !in 0..<SIZE) return 0
        val at = 0xA3 + (y shr 6) * 128 + (x shr 6)
        val here = cells.u8(at)
        val right = cells.u8(at + 1)
        val below = cells.u8(at + 128)
        val corner = cells.u8(at + 129)
        val u = (x and 63) shl 9
        val v = (y and 63) shl 9
        val both = u * v shr 15
        val sum = v * (below - here) + u * (right - here) + both * (corner - right - below + here)
        val value = low((2 * sum + (here shl 16)) shr 8)
        if (zoom > 18) return value
        var grain = map.u16(0x1B92 + (low(u + value) xor both shr 4 and 0xFE))
        // ORIGINAL BUG: the table of zooms ends at 17; at 18 the two bytes behind it are taken.
        if (zoom > 1) grain = 0xFFFF - (grain * map.u16(0x1C90 + 2 * (zoom - 1)) ushr 16)
        return value * grain ushr 16
    }

    /** The galactic map around a square, 320 by 168 colours in blocks of [size] by [size], before the labels (el2m02:360c). */
    fun picture(x: Int, y: Int, zoom: Int, size: Int = 1): ByteArray {
        val step = size * zoom
        val columns = 320 / size
        val rows = 168 / size
        val left = x - (step shr 1) + (160 / size - columns + 1) * step
        val top = y + (step shr 1) - (84 / size - rows + 1) * step
        val out = ByteArray(320 * 168)
        for (row in 0..<rows) for (column in 0..<columns) {
            val full = density(low(left + column * step), low(top - row * step), zoom)
            val colour = map.u8(0x217A + (full shr 9 and 0x7E)).toByte()
            val at = size * (320 * row + column)
            for (line in 0..<size) out.fill(colour, at + 320 * line, at + 320 * line + size)
        }
        return out
    }

    /** Whether the stars of a square come from a list. */
    fun isListed(square: Square) = names.listed(square.x, square.y) != null

    /** The model of what the star map shows of a listed square besides its stars, or 0. */
    fun landmark(square: Square): Int = named.indexOfLast { it == square }.let { if (it < 0) 0 else map.u16(0x1CF2 + 2 * it) }

    /** How many stars a square has. */
    fun count(square: Square): Int = names.listed(square.x, square.y)?.count() ?: minOf(density(square.x, square.y) shr 10, MOST)

    /** The stars of a square in their order (el2m02:3c2f). */
    fun stars(square: Square): List<Star> {
        names.listed(square.x, square.y)?.let { listed ->
            return listed.map { i ->
                val at = 0x246 + 4 * i
                Star(map.s8(at + 3), map.s8(at + 2), map.s8(at + 1), map.u8(0x41A + 2 * i), map.u8(0x41B + 2 * i), map.u8(at))
            }
        }
        var a = (square.x shl 16) or square.y
        var b = (square.y shl 16) or square.x
        fun mix() {
            val sum = a + b
            a = a.rotateLeft(3) + sum
            b = sum.rotateLeft(5)
        }
        repeat(3) { mix() }
        return List(count(square)) {
            mix()
            val across = signed(a) shr 1
            Star(s8(across) shr 1, across shr 8, s8(a shr 16), map.u8(0x1CD2 + (b ushr 16 and 31)), map.u8(0x1CB2 + (b and 31)), 9)
        }
    }

    /** What the original tells of a star, or null where there is none. */
    fun facts(number: StarNumber): Facts? {
        val square = number.square
        val star = stars(square).getOrNull(number.n) ?: return null
        val deep = if (star.deep == -128) 128 else star.deep
        val place = Place(
            (square.x shl 16) or low((star.across shl 9) + 0x8000),
            (square.y shl 16) or low((star.down shl 9) + 0x8000),
            (deep shl 9) - (if (deep > 0) 511 else 0),
        )
        val seed = if (star.kind and 0x80 != 0) 0 else place.x + place.y.rotateLeft(16) - place.z
        val people = knownFor(number)
        return Facts(
            number, names.star(square.x, square.y, number.n), star.kind, star.variant, place, seed, mass(star.kind, star.variant), people.description, people.story, people.population,
        )
    }

    internal fun mass(kind: Int, variant: Int): Int {
        val limits = 0x1B5A + 2 * (kind and 0x7F)
        val least = map.i32(limits)
        return least + (map.i32(limits + 4) - least ushr 16) * ((variant and 0xF8) shl 8)
    }

    /** What the map calls a star of this kind, its companions first. */
    fun kindText(facts: Facts): ByteArray {
        val friends = if (facts.companions != 0) texts.raw(0x8498 + facts.companions) else ByteArray(0)
        return friends + texts.raw(0x8488 + (facts.kind and 0x7F) / 2)
    }

    /** el2m06:3eb9. */
    fun knownFor(number: StarNumber): Known = byNumber[number.bits] ?: known[default(number)]

    private fun default(number: StarNumber): Int {
        val add = number.n and 7
        fun square(gap: Int) = (abs(gap) + add) * (abs(gap) + add)
        // ORIGINAL BUG: only the low words of the squares are added, so rings of settled systems lie far out.
        val away = low(square(number.square.x - SOL_SQUARE.x) + square(number.square.y - SOL_SQUARE.y))
        return LIMITS.indexOfFirst { away >= it }.let { if (it < 0) LIMITS.size else it }
    }

    /** Hundredths of a light year between two places (el2m02:26bf). */
    fun distance(a: Place, b: Place): Int {
        var x = a.x - b.x shr 8
        var y = a.y - b.y shr 8
        var z = a.z - b.z shr 8
        var shift = 14
        while (x != signed(x) || y != signed(y) || z != signed(z)) {
            x = x shr 1
            y = y shr 1
            z = z shr 1
            shift--
        }
        return numbers.length(x, y, z) * 0xC8B4 ushr shift
    }

    /** A star by chance: of the same square, or with a [way] of 1 or 2 of one near it. Null where the throw meets none, or the star itself. */
    fun near(number: StarNumber, way: Int, dice: Dice): StarNumber? {
        var where = number.bits
        if (way != 0) where += map.s16((if (way == 1) 0x20C8 else 0x20E0) + 2 * dice.below(12)) shl 6
        where = where and 63.inv()
        val square = StarNumber(where).square
        val many = names.listed(square.x, square.y)?.count() ?: (density(square.x, square.y) shr 10)
        if (many == 0) return null
        return StarNumber(where + dice.below(many)).takeIf { it != number }
    }

    /** A star near Sol by its name. */
    fun find(name: String): StarNumber? = byName[name.trim().lowercase()]

    private companion object {
        const val SIZE = 8192
        const val MOST = 62
        val LIMITS = intArrayOf(8100, 225, 100, 49, 25, 9)
    }
}
