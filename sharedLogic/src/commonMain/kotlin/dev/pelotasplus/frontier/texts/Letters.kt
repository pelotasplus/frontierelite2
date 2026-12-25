package dev.pelotasplus.frontier.texts

data class Letter(val code: Int, val x: Int, val y: Int, val colour: Int)

/**
 * The letters of a text at [x], [y] in the order they are drawn (main:e0c4, with a [shadow] e12b).
 * Codes in [data]: 1 a colour of [inks], 0dh a new line, 1eh a place across, 1fh a place. 0 ends it.
 */
fun letters(data: ByteArray, x: Int, y: Int, colour: Int, inks: ByteArray, font: Font, shadow: Boolean): List<Letter> {
    val out = ArrayList<Letter>()
    if (y >= 0xC0) return out
    fun byte(at: Int) = if (at < data.size) data[at].toInt() and 0xFF else 0
    var atX = x
    var atY = y
    var ink = colour
    var i = 0
    while (byte(i) != 0) {
        when (val code = byte(i++)) {
            in 0x20..<0xA0 -> if (atX and 0xFFFF < 0x13C) {
                if (shadow) out.add(Letter(code, atX + 1, atY + 1, 0))
                out.add(Letter(code, atX, atY, ink))
                if (atY < 0xBF) atX += font.step(code)
            }
            0x1F -> {
                atX = 2 * byte(i)
                atY = byte(i + 1)
                i += 2
            }
            0x1E -> atX = 2 * byte(i++)
            0x0D -> {
                atY += 10
                if (atY > 0xBF && !shadow) return out
                atX = x
            }
            1 -> ink = inks.getOrElse(byte(i++)) { 0 }.toInt() and 0xFF
        }
    }
    return out
}
