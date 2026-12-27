package dev.pelotasplus.frontier.game

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.Zip

/**
 * A game that the app keeps by itself while it may be ended: what is [lasting], and the state as in a [save] of the original. It is no save: the
 * player never asked for it, and never sees it.
 */
class KeptGame(val lasting: ByteArray, val save: ByteArray) {
    /** A word, the [version], both lengths, a checksum of all the others, and both parts. */
    fun write(version: Int = VERSION): ByteArray {
        val head = listOf(WORD, version, lasting.size, save.size, 0)
        return signed(ByteArray(HEAD) { (head[it / 4] ushr 8 * (it % 4)).toByte() } + lasting + save)
    }

    companion object {
        const val VERSION = 1
        /** FE2K. */
        private const val WORD = 0x4B324546
        private const val CHECK = 16
        private const val HEAD = 20

        /** Null for anything but a whole one of this version. */
        fun read(data: ByteArray): KeptGame? {
            if (data.size < HEAD) return null
            val head = Bytes(data)
            val (first, second) = head.i32(8) to head.i32(12)
            if (head.i32(0) != WORD || head.i32(4) != VERSION || first < 0 || second < 0 || first.toLong() + second != data.size.toLong() - HEAD) return null
            if (checkOf(data) != head.i32(CHECK)) return null
            return KeptGame(head.copy(HEAD, first), head.copy(HEAD + first, second))
        }

        internal fun signed(data: ByteArray) = data.also {
            val check = checkOf(it)
            for (n in 0..3) it[CHECK + n] = (check ushr 8 * n).toByte()
        }

        private fun checkOf(data: ByteArray) = Zip.crc(data.copyOf().also { it.fill(0, CHECK, HEAD) })
    }
}
