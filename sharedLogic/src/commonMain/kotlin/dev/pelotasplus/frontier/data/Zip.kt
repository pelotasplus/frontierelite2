package dev.pelotasplus.frontier.data

/** Zip files, stored or deflated. */
object Zip {
    private const val END = 0x06054B50
    private const val ENTRY = 0x02014B50
    private const val LOCAL = 0x04034B50

    private fun broken(): Nothing = throw ImportException("The zip is damaged.")

    private fun tooLarge(): Nothing = throw ImportException("The zip is too large to be the game.")

    /** The files by their paths, folders left out. */
    fun read(data: ByteArray): Map<String, ByteArray> {
        if (data.size > GameFiles.MOST) tooLarge()
        try {
            return entries(Bytes(data))
        } catch (e: ImportException) {
            throw if (e.message == "The file ends too early.") ImportException("The zip is damaged.") else e
        }
    }

    private fun entries(zip: Bytes): Map<String, ByteArray> {
        val end = (zip.size - 22 downTo maxOf(0, zip.size - 22 - 0xFFFF)).firstOrNull { zip.i32(it) == END && it + 22 + zip.u16(it + 20) == zip.size } ?: broken()
        val many = zip.u16(end + 10)
        var at = zip.i32(end + 16)
        if (zip.i32(end + 4) != 0 || zip.u16(end + 8) != many || at < 0 || at.toLong() + zip.i32(end + 12) != end.toLong()) broken()
        val out = LinkedHashMap<String, ByteArray>()
        var room = GameFiles.MOST
        repeat(many) {
            if (zip.i32(at) != ENTRY) broken()
            val packed = zip.i32(at + 20)
            val size = zip.i32(at + 24)
            if (size < 0 || size > room) tooLarge()
            room -= size
            val name = zip.copy(at + 46, zip.u16(at + 28)).decodeToString()
            if (zip.u16(at + 8) and 1 != 0) throw ImportException("The zip asks for a password.")
            if (!name.endsWith("/")) out[name] = content(zip, zip.i32(at + 42), zip.u16(at + 10), packed, size, zip.i32(at + 16))
            at += 46 + zip.u16(at + 28) + zip.u16(at + 30) + zip.u16(at + 32)
        }
        if (at != end) broken()
        return out
    }

    private fun content(zip: Bytes, at: Int, way: Int, packed: Int, size: Int, check: Int): ByteArray {
        if (zip.i32(at) != LOCAL) broken()
        val start = at + 30 + zip.u16(at + 26) + zip.u16(at + 28)
        if (packed < 0 || start > zip.size - packed) broken()
        val out = when (way) {
            0 -> if (packed == size) zip.copy(start, size) else broken()
            8 -> Inflate(zip.data, start, start + packed, size).unpack()
            else -> throw ImportException("The zip is packed in a way this app cannot read.")
        }
        if (crc(out) != check) broken()
        return out
    }

    private val TABLE = IntArray(256) { n -> (0 until 8).fold(n) { c, _ -> if (c and 1 != 0) c ushr 1 xor 0xEDB88320.toInt() else c ushr 1 } }

    /** The checksum of a zip, which other files may have too. */
    internal fun crc(data: ByteArray): Int = data.fold(-1) { c, b -> TABLE[c xor b.toInt() and 0xFF] xor (c ushr 8) }.inv()
}
