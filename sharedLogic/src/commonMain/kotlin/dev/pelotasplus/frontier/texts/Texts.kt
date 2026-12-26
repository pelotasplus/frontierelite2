package dev.pelotasplus.frontier.texts

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Program

class BadText(number: Int, why: String) : Exception("Text ${(number and 0xFFFF).toString(16)}: $why")

private const val AT = 0xFE
private const val TAB = 0xFD
private const val NUMBER = 0xFF

/** [count] texts by their places after [at]. */
internal fun readTable(image: Bytes, at: Int, count: Int): List<ByteArray> = List(count) { i ->
    val start = at + image.u16(at + 2 * i)
    var end = start
    while (image.u8(end) != 0) end += when (image.u8(end)) {
        NUMBER, AT -> 3
        TAB -> 2
        else -> 1
    }
    image.copy(start, end - start)
}

/** Every text of the original by its number, and the filling in of its gaps (main:e89d). */
class Texts(program: Program, private val names: Names) {
    private val main = program["main"]
    private val tables: Map<String, List<ByteArray>> = COUNTS.associate { (segment, at, count) ->
        "$segment:${at.toString(16).padStart(4, '0')}" to readTable(program[segment], at, count)
    }

    // The last text on a ship begins in one segment and ends in the next.
    private val onModels = readTable(Bytes(program["loader_data"].data + program["seg_214b"].data), 0x6AA, 111)
    private val inOpening = readTable(program["el2m08"], 0x1D8, 33)

    /** The numbers of all stored texts. */
    val numbers: List<Int> = (FIRST.flatMap { (first, table) -> tables.getValue(table).indices.map { first + it } } + onModels.indices.map { MODELS + it }).sorted()

    fun table(address: String): List<ByteArray> = tables.getValue(address)

    /** A text as it is stored, codes and gaps in it. */
    fun raw(number: Int, opening: Boolean = false): ByteArray {
        val (first, stored) = if (number in MODELS..<0x8000) MODELS to (if (opening) inOpening else onModels)
        else FIRST.lastOrNull { it.first <= number }?.let { it.first to tables.getValue(it.second) } ?: throw BadText(number, "no such text")
        return stored.getOrNull(number - first) ?: throw BadText(number, "no such text")
    }

    /** The text with its gaps filled. */
    fun expand(number: Int, values: Values = Values()): ByteArray = Filler(values).also { it.write(number, 0) }.made()

    /** Whether it can be filled with them. */
    internal fun isWhole(number: Int, values: Values): Boolean = try {
        expand(number, values)
        true
    } catch (_: BadText) {
        false
    }

    /** Nothing where the original prints what lies in its memory: a number that is no text, or a gap without a value. Only a strange saved game has such. */
    internal fun expandOrNone(number: Int, values: Values = Values()): ByteArray = try { expand(number, values) } catch (_: BadText) { ByteArray(0) }

    /** The same for a text that has no number. */
    internal fun fill(data: ByteArray, values: Values): ByteArray = Filler(values).also { it.copy(data, 0, 0) }.made()

    /** Puts line ends into a text so that no line is wider than [width] (main:ed63). */
    fun wrap(data: ByteArray, width: Int): ByteArray {
        if (width == 0) return data
        val out = data.copyOf()
        var left = width
        var i = 0
        while (i < out.size && out[i].toInt() != 0) {
            // The table of widths ends at 8dh; what stands behind it counts for the codes above.
            val step = main.u8(0xE80F + (out[i++].toInt() and 0xFF))
            if (step and 0x80 != 0) {
                left = width
                continue
            }
            left -= step
            if (left >= 0) continue
            i--
            while (i >= 0 && out[i].toInt() != 0x20) i--
            if (i < 0) break
            out[i] = 0x0D
            left = width
        }
        return out
    }

    private inner class Filler(private val values: Values) {
        private var out = ByteArray(64)
        private var size = 0

        /** What was written, without the zero at its end. */
        fun made(): ByteArray = out.copyOf(maxOf(size - 1, 0))

        private fun put(byte: Int) {
            if (size == out.size) out = out.copyOf(2 * size)
            out[size++] = byte.toByte()
        }

        private fun put(text: ByteArray) {
            for (b in text) put(b.toInt())
            put(0)
        }

        private fun put(text: String) = put(text.encodeToByteArray())

        fun copy(data: ByteArray, number: Int, level: Int) {
            fun byte(at: Int) = if (at < data.size) data[at].toInt() and 0xFF else 0
            var i = 0
            while (i < data.size) when (val code = byte(i++)) {
                NUMBER -> {
                    write(byte(i) shl 8 or byte(i + 1), level + 1)
                    // The zero of the inner text goes; where it wrote none, the byte before the gap does.
                    if (size == 0) throw BadText(number, "takes a byte before its start")
                    size--
                    i += 2
                }
                AT -> {
                    put(0x1F)
                    put(byte(i))
                    put(byte(i + 1))
                    i += 2
                }
                TAB -> {
                    put(0x1E)
                    put(byte(i++))
                }
                else -> put(code)
            }
            put(0)
        }

        fun write(number: Int, level: Int) {
            if (level > LEVELS) throw BadText(number, "more than $LEVELS levels")
            fun <T> needed(value: T?): T = value ?: throw BadText(number, "a value is missing")
            fun abc(from: Int) = needed(
                when (number - from) {
                    0 -> values.a
                    1 -> values.b
                    else -> values.c
                },
            )
            when (number) {
                0x3000 -> return
                in 0x3001..0x300C -> put(decimal(abc(number - (number - 0x3001) % 3), (number - 0x3001) / 3))
                in 0x300D..0x300F -> date(abc(0x300D), true)?.let { put(it) }
                in 0x3010..0x3012 -> put(time(abc(0x3010)))
                in 0x3013..0x3015 -> put(hex(abc(0x3013)))
                0x3016 -> copy(needed(values.d?.text), number, level)
                0x3017 -> copy(needed(values.e?.text), number, level)
                in 0x3018..0x301A -> write(abc(0x3018) and 0xFFFF, level + 1)
                0x301B -> write(needed(values.d).number and 0xFFFF, level + 1)
                0x301C -> write(needed(values.e).number and 0xFFFF, level + 1)
                0x301D -> put(decimal(needed(values.d).number, 0))
                0x301E -> put(decimal(needed(values.e).number, 0))
                in 0x301F..0x3021 -> abc(0x301F).let { put(if (it == 0) "-" else decimal(it, 0) + "t") }
                0x3022 -> {
                    val start = size
                    copy(needed(values.d?.text), number, level)
                    wrap(out.copyOfRange(start, size), NARROW).copyInto(out, start)
                }
                in 0x3023..0x3025 -> put(distance(abc(0x3023)))
                0x3026 -> date(needed(values.registers), false)?.let { put(it) }
                0x3027 -> date(needed(values.b), false)?.let { put(it) }
                0x3028 -> date(needed(values.c), false)?.let { put(it) }
                0x3029 -> date(needed(values.today), true)?.let { put(it) }
                0x8400 -> put(names.star(needed(values.c), needed(values.starY), needed(values.starN)))
                0x85FE, 0x85FF -> {
                    val packed = needed(values.a)
                    val x = packed ushr 6 and 0x1FFF
                    val y = packed ushr 19
                    put(if (number == 0x85FF) names.star(x, y, packed and 63) else " (${x - 5912},${y - 5412})".encodeToByteArray())
                }
                0x8E1F -> put(cargo(needed(values.cargo)))
                in 0x9200..<0x9400 -> put(names.of(number - 0x9200, needed(values.d).number))
                else -> copy(raw(number, values.opening), number, level)
            }
        }
    }

    private fun decimal(value: Int, places: Int): String {
        val digits = value.toLong().let { if (it < 0) -it else it }.toString().padStart(places + 1, '0')
        val cut = digits.length - places
        return (if (value < 0) "-" else "") + digits.take(cut) + (if (places > 0) "." + digits.drop(cut) else "")
    }

    /** Eight digits; the letters come from the font's narrow ones at 8bh. */
    private fun hex(value: Int) = ByteArray(8) { i -> (value ushr (28 - 4 * i) and 15).let { if (it < 10) 0x30 + it else 0x81 + it }.toByte() }

    /** Null, and nothing is written, for a day after 262,144 years. */
    private fun date(day: Int, withYear: Boolean): String? {
        if (day.toUInt() >= (FOUR_YEARS shl 16).toUInt()) return null
        var year = day / FOUR_YEARS * 4
        var rest = day % FOUR_YEARS
        if (rest >= 366) {
            year += 1 + (rest - 366) / 365
            rest = (rest - 366) % 365
            if (rest >= 59) rest++
        }
        val packed = main.u16(0xE529 + 2 * rest)
        val month = main.copy(0xE4F9 + 4 * (packed shr 5), 3).decodeToString()
        return "${packed and 31}-$month" + if (withYear) "-$year" else ""
    }

    private fun time(value: Int): String {
        val seconds = (value.toUInt() / SECOND.toUInt()).toInt()
        fun two(n: Int) = n.toString().padStart(2, '0')
        return "${seconds / 3600}:${two(seconds / 60 % 60)}:${two(seconds % 60)}"
    }

    /** Up to 291 thousand km in tenths of a km, and then in hundredths of a million. */
    private fun distance(value: Int): String {
        if (value <= 0x4705D) return decimal(3 * value + (value shr 1) - (value shr 4), 1) + " km{"
        val quarter = value shr 9
        return decimal((value shr 7) + quarter - (quarter shr 3), 2) + " km|"
    }

    /** The hold as a list in two columns (el2m07). */
    private fun cargo(cargo: Cargo): ByteArray {
        val goods = tables.getValue("el2m07:00a3")
        val shown = cargo.amounts.indices.filter { cargo.hidden[it] >= 0 }
        var out = byteArrayOf(0x1F, 0x0F, 0x01)
        fun entry(item: Int, tab: Int) = goods[item] + byteArrayOf(0x1E, tab.toByte()) + decimal(cargo.amounts[item].toShort().toInt(), 1).encodeToByteArray()
        for (pair in shown.chunked(2)) {
            out += entry(pair[0], 0x2D)
            if (pair[0] == cargo.amounts.size - 1) break
            out += 0x1E
            // ORIGINAL BUG: with nothing left for the right column the line end takes the place of the tab's column.
            if (pair.size == 2) out += byteArrayOf(0x5A) + entry(pair[1], 0x7D)
            out += 0x0D
        }
        return out
    }

    private companion object {
        const val LEVELS = 16
        const val MODELS = 0x4000
        const val NARROW = 40
        const val FOUR_YEARS = 1461
        const val SECOND = 0xC22E
        val COUNTS = listOf(
            Triple("main", 0xE4DD, 2), Triple("el2m00", 0x241, 38), Triple("el2m02", 0x504, 261), Triple("el2m03", 0x255, 57),
            Triple("el2m05", 0xA3, 2), Triple("el2m07", 0xA3, 31), Triple("el2m09", 0xA3, 394), Triple("el2m10", 0xA3, 27),
            Triple("el2m14", 0x30B, 122), Triple("el2m15", 0xA3, 13), Triple("el2m17", 0x14E, 30), Triple("el2m18", 0xA3, 462),
        )
        val FIRST = listOf(
            0x0000 to "main:e4dd", 0x8000 to "el2m00:0241", 0x8401 to "el2m02:0504", 0x8600 to "el2m03:0255", 0x8A00 to "el2m05:00a3",
            0x8E00 to "el2m07:00a3", 0x9400 to "el2m10:00a3", 0x9800 to "el2m18:00a3", 0x9C00 to "el2m14:030b", 0x9E00 to "el2m15:00a3",
            0xA200 to "el2m17:014e", 0xA400 to "el2m18:00a3",
        )
    }
}

/** A text with its codes spelled out, as in exports/texts.json. */
fun plain(data: ByteArray): String {
    val out = StringBuilder()
    fun byte(at: Int) = if (at < data.size) data[at].toInt() and 0xFF else 0
    fun hex(value: Int) = value.toString(16).padStart(2, '0')
    var i = 0
    while (i < data.size) when (val code = byte(i++)) {
        NUMBER -> {
            out.append("<text ${hex(byte(i))}${hex(byte(i + 1))}>")
            i += 2
        }
        AT, 0x1F -> {
            out.append("<at ${2 * byte(i)},${byte(i + 1)}>")
            i += 2
        }
        TAB, 0x1E -> out.append("<x ${2 * byte(i++)}>")
        1 -> out.append("<colour ${byte(i++)}>")
        0x0D -> out.append("<line>")
        '<'.code -> out.append("<3c>")
        in 0x20..<0x7F -> out.append(code.toChar())
        else -> out.append("<${hex(code)}>")
    }
    return out.toString()
}
