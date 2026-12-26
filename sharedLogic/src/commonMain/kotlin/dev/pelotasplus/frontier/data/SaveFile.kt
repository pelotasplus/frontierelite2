package dev.pelotasplus.frontier.data

/**
 * A saved game of the original, taken apart: the table of [objects], the state of the [modules], which [events] each of them hears, the
 * [globals] DS:1fc1 to 55ca, and from the [stack] the name of the system and the line about its star.
 */
class SaveFile(val objects: ByteArray, val modules: ByteArray, val events: ByteArray, val globals: ByteArray, val stack: ByteArray) {
    init {
        require(parts.map { it.size } == PARTS.map { it.first }) { "A part has a wrong length." }
    }

    val parts get() = listOf(objects, modules, events, globals, stack)

    /** The file. A [padding] makes the length even: the original leaves there what it finds. What it could not read again is refused. */
    fun write(padding: Byte = 0): ByteArray {
        val body = Writer()
        for ((part, kind) in parts zip PARTS) if (kind.second) body.pack(part) else part.forEach(body::add)
        if (body.size % 2 != 0) body.add(padding)
        val plain = body.toByteArray()
        require(plain.size in SMALLEST - AROUND..LARGEST - AROUND) { "A saved game of ${plain.size} bytes can not be loaded." }
        val (coded, key) = crypt(plain, isPlain = true)
        return byteArrayOf(VERSION, 0) + coded + ByteArray(4) { (key ushr 8 * it).toByte() }
    }

    private class Writer {
        private var bytes = ByteArray(0x4000)
        var size = 0
            private set

        fun add(value: Byte) {
            if (size == bytes.size) bytes = bytes.copyOf(2 * size)
            bytes[size++] = value
        }

        /** Each zero is followed by the number of zeros behind it, 255 at most. */
        fun pack(part: ByteArray) {
            var at = 0
            while (at < part.size) {
                val value = part[at++]
                add(value)
                if (value != ZERO) continue
                // ORIGINAL BUG: for a single zero at the end no number is written, and the reader takes the first byte of what follows for it. Play never brings it about.
                require(at < part.size) { "The last byte is a zero alone." }
                var more = 0
                while (more < MOST_ZEROS && at < part.size && part[at] == ZERO) {
                    more++
                    at++
                }
                add(more.toByte())
            }
        }

        fun toByteArray() = bytes.copyOf(size)
    }

    companion object {
        private const val VERSION: Byte = 0x11
        private const val ZERO: Byte = 0
        private const val MOST_ZEROS = 255
        const val SMALLEST = 0x258
        const val LARGEST = 0xB84E
        /** The version before and the key behind. */
        private const val AROUND = 6
        private const val FIRST_KEY = 0x12345678 + LARGEST

        /** How long each part is, and whether its zeros are packed. */
        private val PARTS = listOf(0x80EE to true, 0x100 to false, 0x100 to false, 0x360A to true, 0x51 to true)

        /** Whether it begins like a save and could be as long; it may still be a damaged one. */
        fun isOne(data: ByteArray) = data.size in SMALLEST..LARGEST && data.size % 2 == 0 && data[0] == VERSION && data[1] == ZERO

        /** What is in a file; null when the original would refuse it, or write over its own memory. */
        fun read(data: ByteArray): SaveFile? {
            if (!isOne(data)) return null
            val (plain, key) = crypt(data.copyOfRange(2, data.size - 4), isPlain = false)
            if (key != Bytes(data).i32(data.size - 4)) return null
            var at = 0
            val parts = PARTS.map { (size, isPacked) ->
                val part = ByteArray(size)
                var filled = 0
                while (filled < size) {
                    if (at >= plain.size) return null
                    val value = plain[at++]
                    part[filled++] = value
                    if (!isPacked || value != ZERO) continue
                    if (at >= plain.size) return null
                    filled += plain[at++].toInt() and 0xFF
                    if (filled > size) return null
                }
                part
            }
            return SaveFile(parts[0], parts[1], parts[2], parts[3], parts[4])
        }

        /** Word by word with a key that runs on by what was plain; with it the key at the end, which is the checksum. */
        private fun crypt(data: ByteArray, isPlain: Boolean): Pair<ByteArray, Int> {
            val out = ByteArray(data.size)
            var key = FIRST_KEY
            for (at in data.indices step 2) {
                val word = (data[at].toInt() and 0xFF) or (data[at + 1].toInt() and 0xFF shl 8)
                val other = word xor (key and 0xFFFF)
                out[at] = other.toByte()
                out[at + 1] = (other shr 8).toByte()
                key = (key + (if (isPlain) word else other).toShort()).rotateLeft(1)
            }
            return out to key
        }
    }
}
