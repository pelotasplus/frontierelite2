package dev.pelotasplus.frontier.draw

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.ImportException

/** A picture of el2g.grf, drawn [dx], [dy] away from the place it is asked at. Where it is [seeThrough], colour 0 is not drawn. */
class Picture(
    val number: Int,
    val seeThrough: Boolean,
    val staysPacked: Boolean,
    val width: Int,
    val height: Int,
    val dx: Int,
    val dy: Int,
    val pixels: ByteArray,
)

private fun damaged(): Nothing = throw ImportException("The pictures in el2g.grf are damaged.")

/** All pictures of el2g.grf. */
fun readPictures(data: ByteArray): List<Picture> {
    val file = Bytes(data)
    val out = ArrayList<Picture>()
    var at = 0
    while (true) {
        val length = file.u16(at)
        if (length == 0) break
        val kind = file.u8(at + 2)
        if (kind > 3) damaged()
        val stays = kind and 2 != 0
        val height = file.u8(at + 3)
        val width = file.u16(at + 4)
        val start = at + 10
        val pixels = ByteArray(width * height)
        val used = unpack(file, start, if (stays) at + 2 + length else data.size, pixels)
        if (length != 8 + (if (stays) used else pixels.size)) damaged()
        out.add(Picture(out.size, kind and 1 != 0, stays, width, height, file.s16(at + 6), file.s16(at + 8), pixels))
        at = start + used
    }
    if (at + 2 != data.size) damaged()
    return out
}

/** Fills [out]; returns how many bytes it took. */
private fun unpack(file: Bytes, start: Int, end: Int, out: ByteArray): Int {
    var at = start
    var made = 0
    fun next() = if (at < end) file.u8(at++) else damaged()
    while (made < out.size) {
        val n = next()
        if (n == 0) damaged()
        val size = if (n < 0x80) n else 32 - (n shr 3)
        val back = if (n < 0x80) 0 else (n and 7) * 256 + next()
        if (size > out.size - made || back > made || n >= 0x80 && back == 0) damaged()
        repeat(size) { out[made] = if (back == 0) next().toByte() else out[made - back]; made++ }
    }
    return at - start
}
