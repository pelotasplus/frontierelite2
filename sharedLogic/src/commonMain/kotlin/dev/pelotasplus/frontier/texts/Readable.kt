package dev.pelotasplus.frontier.texts

/** The font's letters from 82h on. */
private const val LETTERS = "çéùîâôêüàòìABCDEF"

/** A character of the original's font as one of today. */
fun readable(code: Int): Char = when (code) {
    0x5E -> '°'
    in 0x82..<0x82 + LETTERS.length -> LETTERS[code - 0x82]
    in 0x20..0x7E -> code.toChar()
    else -> ' '
}

/** A text without its codes, for the app's own lists: places across become a space, places on the screen and line ends a new line. */
fun readable(data: ByteArray): String {
    val out = StringBuilder()
    var i = 0
    while (i < data.size) when (val code = data[i++].toInt() and 0xFF) {
        0x0D -> out.append('\n')
        1 -> i++
        0x1E, 0xFD -> {
            i++
            out.append(' ')
        }
        0x1F, 0xFE, 0xFF -> {
            i += 2
            out.append(' ')
        }
        else -> out.append(readable(code))
    }
    return out.toString()
}
