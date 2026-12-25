package dev.pelotasplus.frontier.data

/** Unpacks [size] bytes of deflate data (RFC 1951) that must fill [data] from [start] to [end]. */
internal class Inflate(private val data: ByteArray, start: Int, private val end: Int, size: Int) {
    private val out = ByteArray(size)
    private var made = 0
    private var at = start
    private var held = 0
    private var many = 0

    private fun broken(): Nothing = throw ImportException("The zip is damaged.")

    private fun bits(count: Int): Int {
        while (many < count) {
            if (at >= end) broken()
            held = held or ((data[at++].toInt() and 0xFF) shl many)
            many += 8
        }
        val value = held and ((1 shl count) - 1)
        held = held ushr count
        many -= count
        return value
    }

    /** Codes by their lengths: how many of each length, and the symbols in order. */
    private class Codes(lengths: IntArray) {
        val counts = IntArray(16)
        val symbols = IntArray(lengths.size)
        /** Codes left over; below 0 there are too many. */
        val spare: Int

        init {
            for (n in lengths) counts[n]++
            counts[0] = 0
            var left = 1
            for (n in 1..15) if (left >= 0) left = left * 2 - counts[n]
            spare = left
            val next = IntArray(16)
            for (n in 1 until 15) next[n + 1] = next[n] + counts[n]
            for ((symbol, n) in lengths.withIndex()) if (n > 0) symbols[next[n]++] = symbol
        }
    }

    private fun codes(lengths: IntArray): Codes {
        val codes = Codes(lengths)
        // A single code of one bit is allowed to leave the other unused.
        if (codes.spare < 0 || codes.spare > 0 && codes.counts.sum() > 1) broken()
        return codes
    }

    private fun symbol(codes: Codes): Int {
        var code = 0
        var first = 0
        var index = 0
        for (n in 1..15) {
            code = code or bits(1)
            val count = codes.counts[n]
            if (code - count < first) return codes.symbols[index + code - first]
            index += count
            first = first + count shl 1
            code = code shl 1
        }
        broken()
    }

    private fun put(value: Int) {
        if (made >= out.size) broken()
        out[made++] = value.toByte()
    }

    private fun stored() {
        held = 0
        many = 0
        if (end - at < 4) broken()
        val size = bits(16)
        if (bits(16) != size.inv() and 0xFFFF || size > end - at) broken()
        repeat(size) { put(data[at++].toInt()) }
    }

    private fun packed(letters: Codes, distances: Codes) {
        while (true) {
            val symbol = symbol(letters)
            if (symbol < 256) {
                put(symbol)
                continue
            }
            if (symbol == 256) return
            if (symbol > 285) broken()
            val length = LENGTHS[symbol - 257] + bits(LENGTH_BITS[symbol - 257])
            val way = symbol(distances)
            if (way > 29) broken()
            val back = WAYS[way] + bits(WAY_BITS[way])
            if (back > made) broken()
            repeat(length) { put(out[made - back].toInt()) }
        }
    }

    private fun ownCodes(): Pair<Codes, Codes> {
        val letters = bits(5) + 257
        val distances = bits(5) + 1
        val lengths = IntArray(19)
        repeat(bits(4) + 4) { lengths[ORDER[it]] = bits(3) }
        val codes = codes(lengths)
        val all = IntArray(letters + distances)
        var i = 0
        while (i < all.size) {
            val symbol = symbol(codes)
            if (symbol < 16) {
                all[i++] = symbol
                continue
            }
            if (symbol == 16 && i == 0) broken()
            val value = if (symbol == 16) all[i - 1] else 0
            val times = when (symbol) {
                16 -> 3 + bits(2)
                17 -> 3 + bits(3)
                else -> 11 + bits(7)
            }
            if (i + times > all.size) broken()
            repeat(times) { all[i++] = value }
        }
        return codes(all.copyOf(letters)) to codes(all.copyOfRange(letters, all.size))
    }

    fun unpack(): ByteArray {
        do {
            val last = bits(1) == 1
            when (bits(2)) {
                0 -> stored()
                1 -> packed(FIXED, FIXED_WAYS)
                2 -> ownCodes().let { packed(it.first, it.second) }
                else -> broken()
            }
        } while (!last)
        if (made != out.size || at != end) broken()
        return out
    }

    private companion object {
        val LENGTHS = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
        val LENGTH_BITS = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
        val WAYS = intArrayOf(
            1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577,
        )
        val WAY_BITS = IntArray(30) { if (it < 2) 0 else it / 2 - 1 }
        val ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)
        val FIXED = Codes(IntArray(288) { if (it < 144) 8 else if (it < 256) 9 else if (it < 280) 7 else 8 })
        val FIXED_WAYS = Codes(IntArray(30) { 5 })
    }
}
