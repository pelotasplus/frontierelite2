package dev.pelotasplus.frontier.data

/** Numbers in [data], the low byte first. What lies outside is an [ImportException]: on Wasm an array overrun cannot be caught. */
class Bytes(val data: ByteArray) {
    val size get() = data.size

    private fun check(at: Int, size: Int) {
        if (at < 0 || size < 0 || at > data.size - size) throw ImportException("The file ends too early.")
    }

    fun u8(at: Int): Int {
        check(at, 1)
        return data[at].toInt() and 0xFF
    }

    fun s8(at: Int): Int = u8(at).toByte().toInt()
    fun u16(at: Int): Int = u8(at) or (u8(at + 1) shl 8)
    fun s16(at: Int): Int = u16(at).toShort().toInt()
    fun i32(at: Int): Int = u16(at) or (u16(at + 2) shl 16)

    fun copy(at: Int, size: Int): ByteArray {
        check(at, size)
        return data.copyOfRange(at, at + size)
    }

    fun untilZero(at: Int): ByteArray {
        var end = at
        while (u8(end) != 0) end++
        return copy(at, end - at)
    }
}
