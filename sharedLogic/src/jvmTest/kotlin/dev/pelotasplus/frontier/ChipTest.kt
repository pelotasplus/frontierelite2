package dev.pelotasplus.frontier

import dev.pelotasplus.frontier.audio.Opl2
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

/** The chip against Nuked OPL3: every effect and every whole tune, some seventy million samples. */
class ChipTest {
    private fun ByteArray.sample(at: Int) = (this[2 * at].toInt() and 0xFF) or (this[2 * at + 1].toInt() shl 8)

    /** Null, or how it differs. */
    private fun differs(case: Case): String? {
        val writes = case.text("writes").chunked(10).map { Triple(it.take(6).toInt(16), it.substring(6, 8).toInt(16), it.drop(8).toInt(16)) }
        val first = case.int("first")
        val samples = case.bytes("samples")
        val sums = case.longs("sums")
        val chip = Opl2()
        val piece = ByteArray(2 * PIECE)
        var next = 0
        val end = case.int("end")
        for (at in 0..<end) {
            while (next < writes.size && writes[next].first <= at) writes[next++].let { (_, register, value) -> chip.set(register, value) }
            val ours = chip.next()
            val k = at - first
            if (k in 0..<samples.size / 2 && ours != samples.sample(k)) return "${case.name}: sample $at is $ours, not ${samples.sample(k)}"
            piece[2 * (at % PIECE)] = ours.toByte()
            piece[2 * (at % PIECE) + 1] = (ours shr 8).toByte()
            if (at % PIECE == PIECE - 1 || at == end - 1) {
                val sum = CRC32().apply { update(piece, 0, 2 * (at % PIECE + 1)) }.value
                if (sum != sums[at / PIECE]) return "${case.name}: samples ${at / PIECE * PIECE} to $at are others"
            }
        }
        return null
    }

    @Test fun everySample() {
        val cases = Reference.stream("chip", "step7").toList()
        assertEquals(44, cases.size)
        assertEquals(emptyList(), cases.parallelStream().map { differs(it) ?: "" }.toList().filter { it.isNotEmpty() })
    }

    private companion object {
        const val PIECE = 4096
    }
}
